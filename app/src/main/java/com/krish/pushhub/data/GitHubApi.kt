package com.krish.pushhub.data

import android.net.Uri
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : Exception(message)

/** org.json returns the string "null" for JSON nulls with optString; this returns "" instead. */
fun JSONObject.str(name: String): String = if (isNull(name)) "" else optString(name, "")

private fun JSONObject.login(name: String): String = optJSONObject(name)?.str("login").orEmpty()

private fun JSONObject.avatar(name: String): String = optJSONObject(name)?.str("avatar_url").orEmpty()

fun encodePath(path: String): String = path.split("/").joinToString("/") { Uri.encode(it) }

/** Returns the text if [bytes] is valid UTF-8 without NUL characters, otherwise null (binary). */
fun decodeUtf8OrNull(bytes: ByteArray): String? {
    return try {
        val text = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
        if (text.indexOf('\u0000') >= 0) null else text
    } catch (e: CharacterCodingException) {
        null
    }
}

/** Thin blocking wrapper around the GitHub REST API. Call from a background thread. */
class GitHubApi {
    @Volatile
    var token: String? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val base = "https://api.github.com"

    private fun request(path: String): Request.Builder {
        val url = if (path.startsWith("http")) path else base + path
        require(url.startsWith("https://")) { "Only https addresses are allowed" }
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        // The token only ever goes to GitHub's own hosts, never to a link from a README or a redirect target.
        val host = url.toHttpUrl().host
        if (host == "api.github.com" || host == "uploads.github.com") {
            token?.let { builder.header("Authorization", "Bearer $it") }
        }
        return builder
    }

    private fun execute(req: Request): String {
        return client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val message = try {
                    JSONObject(body).str("message").ifEmpty { body }
                } catch (e: Exception) {
                    body
                }
                throw ApiException(resp.code, message.ifBlank { "HTTP ${resp.code}" })
            }
            body
        }
    }

    private fun get(path: String): String = execute(request(path).get().build())

    private fun getRaw(path: String): String =
        execute(request(path).header("Accept", "application/vnd.github.raw+json").get().build())

    private fun post(path: String, json: JSONObject): String =
        execute(request(path).post(json.toString().toRequestBody(jsonType)).build())

    private fun put(path: String, json: JSONObject): String =
        execute(request(path).put(json.toString().toRequestBody(jsonType)).build())

    private fun patch(path: String, json: JSONObject): String =
        execute(request(path).patch(json.toString().toRequestBody(jsonType)).build())

    private fun delete(path: String, json: JSONObject = JSONObject()): String =
        execute(request(path).delete(json.toString().toRequestBody(jsonType)).build())

    /** True when GET [path] answers 2xx and false when it answers 404 (used for "is starred" style checks). */
    private fun exists(path: String): Boolean = try {
        get(path)
        true
    } catch (e: ApiException) {
        if (e.code == 404) false else throw e
    }

    // ---- account & repos -------------------------------------------------

    fun getUser(): User = User(JSONObject(get("/user")).getString("login"))

    fun listRepos(): List<Repo> {
        val out = mutableListOf<Repo>()
        for (page in 1..5) {
            val arr = JSONArray(
                get("/user/repos?per_page=100&page=$page&sort=pushed&affiliation=owner,collaborator,organization_member")
            )
            for (i in 0 until arr.length()) out += parseRepo(arr.getJSONObject(i))
            if (arr.length() < 100) break
        }
        return out
    }

    fun listUserRepos(login: String): List<Repo> {
        val arr = JSONArray(get("/users/${Uri.encode(login)}/repos?per_page=100&sort=pushed"))
        return (0 until arr.length()).map { parseRepo(arr.getJSONObject(it)) }
    }

    fun listStarred(login: String): List<Repo> {
        val arr = JSONArray(get("/users/${Uri.encode(login)}/starred?per_page=100"))
        return (0 until arr.length()).map { parseRepo(arr.getJSONObject(it)) }
    }

    fun getRepo(fullName: String): Repo = parseRepo(JSONObject(get("/repos/$fullName")))

    fun createRepo(
        name: String,
        description: String,
        isPrivate: Boolean,
        gitignore: String = "",
        license: String = "",
        template: String = "",
    ): Repo {
        if (template.isNotBlank()) {
            val body = JSONObject().put("name", name).put("description", description).put("private", isPrivate)
            return parseRepo(JSONObject(post("/repos/${template.trim()}/generate", body)))
        }
        val body = JSONObject()
            .put("name", name)
            .put("description", description)
            .put("private", isPrivate)
            .put("auto_init", true)
        if (gitignore.isNotBlank()) body.put("gitignore_template", gitignore)
        if (license.isNotBlank()) body.put("license_template", license)
        return parseRepo(JSONObject(post("/user/repos", body)))
    }

    fun listGitignores(): List<String> {
        val arr = JSONArray(get("/gitignore/templates"))
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun listLicenses(): List<Pair<String, String>> {
        val arr = JSONArray(get("/licenses"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            o.str("key") to o.str("name")
        }
    }

    fun isStarred(owner: String, repo: String): Boolean = exists("/user/starred/$owner/$repo")

    fun setStarred(owner: String, repo: String, starred: Boolean) {
        if (starred) {
            execute(request("/user/starred/$owner/$repo").put("".toRequestBody(jsonType)).build())
        } else {
            execute(request("/user/starred/$owner/$repo").delete().build())
        }
    }

    fun forkRepo(owner: String, repo: String): Repo = parseRepo(JSONObject(post("/repos/$owner/$repo/forks", JSONObject())))

    /** The README as raw text, or null if the repository has none. */
    fun getReadme(owner: String, repo: String, ref: String, dir: String): String? {
        val path = if (dir.isEmpty()) "/repos/$owner/$repo/readme" else "/repos/$owner/$repo/readme/${encodePath(dir)}"
        return try {
            getRaw("$path?ref=${Uri.encode(ref)}")
        } catch (e: ApiException) {
            if (e.code == 404) null else throw e
        }
    }

    private fun parseRepo(o: JSONObject) = Repo(
        name = o.getString("name"),
        fullName = o.getString("full_name"),
        owner = o.getJSONObject("owner").getString("login"),
        isPrivate = o.optBoolean("private"),
        description = o.str("description"),
        defaultBranch = o.str("default_branch").ifEmpty { "main" },
        language = o.str("language"),
        stars = o.optInt("stargazers_count"),
        pushedAt = o.str("pushed_at"),
        forks = o.optInt("forks_count"),
        openIssues = o.optInt("open_issues_count"),
        isFork = o.optBoolean("fork"),
        archived = o.optBoolean("archived"),
        htmlUrl = o.str("html_url"),
        canPush = o.optJSONObject("permissions")?.let { it.optBoolean("push") || it.optBoolean("admin") || it.optBoolean("maintain") },
    )

    // ---- branches --------------------------------------------------------

    fun listBranches(owner: String, repo: String): List<String> {
        val arr = JSONArray(get("/repos/$owner/$repo/branches?per_page=100"))
        return (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }
    }

    /** Returns null when the branch (or the whole repo) has no commits yet. */
    fun getRefSha(owner: String, repo: String, branch: String): String? {
        return try {
            JSONObject(get("/repos/$owner/$repo/git/ref/heads/${encodePath(branch)}"))
                .getJSONObject("object")
                .getString("sha")
        } catch (e: ApiException) {
            if (e.code == 404 || e.code == 409) null else throw e
        }
    }

    fun createBranch(owner: String, repo: String, name: String, fromSha: String) {
        post(
            "/repos/$owner/$repo/git/refs",
            JSONObject().put("ref", "refs/heads/$name").put("sha", fromSha),
        )
    }

    // ---- contents (browse / edit single files) ---------------------------

    fun listDir(owner: String, repo: String, path: String, ref: String): List<Entry> {
        val p = if (path.isEmpty()) "" else "/" + encodePath(path)
        val arr = JSONArray(get("/repos/$owner/$repo/contents$p?ref=${Uri.encode(ref)}"))
        val list = (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Entry(
                name = o.getString("name"),
                path = o.getString("path"),
                isDir = o.getString("type") == "dir",
                size = o.optLong("size"),
            )
        }
        return list.sortedWith(compareBy({ !it.isDir }, { it.name.lowercase() }))
    }

    fun getFile(owner: String, repo: String, path: String, ref: String): FileContent {
        val o = JSONObject(get("/repos/$owner/$repo/contents/${encodePath(path)}?ref=${Uri.encode(ref)}"))
        val size = o.optLong("size")
        val sha = o.getString("sha")
        var text: String? = null
        if (size == 0L) {
            text = ""
        } else if (o.str("encoding") == "base64" && o.str("content").isNotEmpty()) {
            text = decodeUtf8OrNull(Base64.decode(o.getString("content"), Base64.DEFAULT))
        }
        return FileContent(path, sha, text, size)
    }

    /** Creates or updates one file. Pass [sha] when updating. Returns the API response. */
    fun putFile(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        message: String,
        bytes: ByteArray,
        sha: String?,
    ): JSONObject {
        val body = JSONObject()
            .put("message", message)
            .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
            .put("branch", branch)
        if (sha != null) body.put("sha", sha)
        return JSONObject(put("/repos/$owner/$repo/contents/${encodePath(path)}", body))
    }

    fun deleteFile(owner: String, repo: String, path: String, branch: String, message: String, sha: String) {
        delete(
            "/repos/$owner/$repo/contents/${encodePath(path)}",
            JSONObject().put("message", message).put("sha", sha).put("branch", branch),
        )
    }

    // ---- git data (multi-file commits) -----------------------------------

    fun getCommitTree(owner: String, repo: String, commitSha: String): String =
        JSONObject(get("/repos/$owner/$repo/git/commits/$commitSha")).getJSONObject("tree").getString("sha")

    fun createBlob(owner: String, repo: String, bytes: ByteArray): String {
        val body = JSONObject()
            .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
            .put("encoding", "base64")
        return JSONObject(post("/repos/$owner/$repo/git/blobs", body)).getString("sha")
    }

    fun createTree(owner: String, repo: String, baseTree: String, entries: JSONArray): String {
        val body = JSONObject().put("base_tree", baseTree).put("tree", entries)
        return JSONObject(post("/repos/$owner/$repo/git/trees", body)).getString("sha")
    }

    fun createCommit(owner: String, repo: String, message: String, tree: String, parent: String): String {
        val body = JSONObject()
            .put("message", message)
            .put("tree", tree)
            .put("parents", JSONArray().put(parent))
        return JSONObject(post("/repos/$owner/$repo/git/commits", body)).getString("sha")
    }

    fun updateRef(owner: String, repo: String, branch: String, sha: String) {
        patch("/repos/$owner/$repo/git/refs/heads/${encodePath(branch)}", JSONObject().put("sha", sha))
    }

    // ---- commits ---------------------------------------------------------

    fun listCommits(owner: String, repo: String, branch: String): List<CommitItem> {
        val arr = try {
            JSONArray(get("/repos/$owner/$repo/commits?sha=${Uri.encode(branch)}&per_page=40"))
        } catch (e: ApiException) {
            if (e.code == 409 || e.code == 404) return emptyList() else throw e
        }
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val c = o.getJSONObject("commit")
            val author = c.optJSONObject("author")
            CommitItem(
                sha = o.getString("sha"),
                message = c.str("message"),
                author = author?.str("name").orEmpty(),
                date = author?.str("date").orEmpty(),
            )
        }
    }

    // ---- actions ---------------------------------------------------------

    fun listRuns(owner: String, repo: String): List<Run> {
        val arr = JSONObject(get("/repos/$owner/$repo/actions/runs?per_page=25")).getJSONArray("workflow_runs")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Run(
                id = o.getLong("id"),
                name = o.str("name"),
                title = o.str("display_title").ifEmpty { o.str("name") },
                status = o.str("status"),
                conclusion = o.str("conclusion"),
                branch = o.str("head_branch"),
                created = o.str("created_at"),
                url = o.str("html_url"),
            )
        }
    }

    fun getRun(repo: String, runId: Long): Run {
        val o = JSONObject(get("/repos/$repo/actions/runs/$runId"))
        return Run(
            id = o.getLong("id"),
            name = o.str("name"),
            title = o.str("display_title").ifEmpty { o.str("name") },
            status = o.str("status"),
            conclusion = o.str("conclusion"),
            branch = o.str("head_branch"),
            created = o.str("created_at"),
            url = o.str("html_url"),
        )
    }

    fun listJobs(repo: String, runId: Long): List<Job> {
        val arr = JSONObject(get("/repos/$repo/actions/runs/$runId/jobs?per_page=50")).getJSONArray("jobs")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val stepsArr = o.optJSONArray("steps") ?: JSONArray()
            Job(
                id = o.getLong("id"),
                name = o.str("name"),
                status = o.str("status"),
                conclusion = o.str("conclusion"),
                steps = (0 until stepsArr.length()).map { s ->
                    val so = stepsArr.getJSONObject(s)
                    Step(so.optInt("number"), so.str("name"), so.str("status"), so.str("conclusion"))
                },
            )
        }
    }

    /** Plain-text log of one job. GitHub answers with a redirect that OkHttp follows. */
    fun getJobLog(repo: String, jobId: Long): String {
        val text = execute(request("/repos/$repo/actions/jobs/$jobId/logs").get().build())
        return if (text.length > 300_000) text.takeLast(300_000) else text
    }

    fun rerunRun(repo: String, runId: Long, failedOnly: Boolean) {
        post("/repos/$repo/actions/runs/$runId/" + if (failedOnly) "rerun-failed-jobs" else "rerun", JSONObject())
    }

    fun cancelRun(repo: String, runId: Long) {
        post("/repos/$repo/actions/runs/$runId/cancel", JSONObject())
    }

    fun listWorkflows(owner: String, repo: String): List<Workflow> {
        val arr = JSONObject(get("/repos/$owner/$repo/actions/workflows")).getJSONArray("workflows")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Workflow(o.getLong("id"), o.str("name"), o.str("path"))
        }
    }

    fun dispatch(owner: String, repo: String, workflowId: Long, ref: String) {
        post(
            "/repos/$owner/$repo/actions/workflows/$workflowId/dispatches",
            JSONObject().put("ref", ref),
        )
    }

    fun listArtifacts(owner: String, repo: String, runId: Long): List<ArtifactItem> {
        val arr = JSONObject(get("/repos/$owner/$repo/actions/runs/$runId/artifacts")).getJSONArray("artifacts")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ArtifactItem(
                id = o.getLong("id"),
                name = o.str("name"),
                size = o.optLong("size_in_bytes"),
                expired = o.optBoolean("expired"),
                downloadUrl = o.str("archive_download_url"),
            )
        }
    }

    /** Streams [url] to [dest]. OkHttp drops the auth header when the download redirects to another host. */
    /** Copies [input] to [dest], reporting (bytesSoFar, totalOrMinus1) at most every 100 ms. */
    private fun copyWithProgress(input: java.io.InputStream, dest: File, total: Long, onProgress: (Long, Long) -> Unit) {
        dest.outputStream().use { output ->
            val buf = ByteArray(32 * 1024)
            var done = 0L
            var last = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                output.write(buf, 0, n)
                done += n
                val now = System.currentTimeMillis()
                if (now - last > 100) {
                    last = now
                    onProgress(done, total)
                }
            }
            onProgress(done, total)
        }
    }

    fun download(url: String, dest: File, expectedSize: Long = -1, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        client.newCall(request(url).get().build()).execute().use { resp ->
            if (!resp.isSuccessful) throw ApiException(resp.code, "Download failed (HTTP ${resp.code})")
            val body = resp.body ?: throw ApiException(resp.code, "Empty download")
            val total = body.contentLength().takeIf { it > 0 } ?: expectedSize
            body.byteStream().use { input -> copyWithProgress(input, dest, total, onProgress) }
        }
    }

    fun deleteArtifact(repo: String, artifactId: Long) {
        delete("/repos/$repo/actions/artifacts/$artifactId")
    }

    // ---- notifications ---------------------------------------------------

    fun listNotifications(all: Boolean): List<Notification> {
        val arr = JSONArray(get("/notifications?all=$all&per_page=50"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val subject = o.getJSONObject("subject")
            Notification(
                id = o.getString("id"),
                unread = o.optBoolean("unread"),
                reason = o.str("reason"),
                title = subject.str("title"),
                type = subject.str("type"),
                repo = o.optJSONObject("repository")?.str("full_name").orEmpty(),
                subjectUrl = subject.str("url"),
                updatedAt = o.str("updated_at"),
            )
        }
    }

    fun markThreadRead(id: String) {
        patch("/notifications/threads/$id", JSONObject())
    }

    fun markThreadDone(id: String) {
        delete("/notifications/threads/$id")
    }

    fun markAllRead() {
        put("/notifications", JSONObject().put("read", true))
    }

    // ---- issues and pull requests ----------------------------------------

    private fun parseItem(o: JSONObject): WorkItem {
        val pr = o.optJSONObject("pull_request")
        val isPr = pr != null
        val merged = pr != null && pr.str("merged_at").isNotEmpty()
        val closed = o.str("state") == "closed"
        val state = when {
            merged -> ItemState.MERGED
            closed && !isPr && o.str("state_reason") == "not_planned" -> ItemState.NOT_PLANNED
            closed -> ItemState.CLOSED
            o.optBoolean("draft") -> ItemState.DRAFT
            else -> ItemState.OPEN
        }
        val labelsArr = o.optJSONArray("labels") ?: JSONArray()
        val labels = (0 until labelsArr.length()).mapNotNull {
            labelsArr.optJSONObject(it)?.let { l -> Label(l.str("name"), l.str("color")) }
        }
        val assigneesArr = o.optJSONArray("assignees") ?: JSONArray()
        val assignees = (0 until assigneesArr.length()).mapNotNull {
            assigneesArr.optJSONObject(it)?.str("login")
        }
        return WorkItem(
            repo = o.str("repository_url").substringAfter("/repos/", ""),
            number = o.optInt("number"),
            title = o.str("title"),
            isPr = isPr,
            state = state,
            author = o.login("user"),
            avatar = o.avatar("user"),
            comments = o.optInt("comments"),
            createdAt = o.str("created_at"),
            updatedAt = o.str("updated_at"),
            labels = labels,
            assignees = assignees,
            body = o.str("body"),
            htmlUrl = o.str("html_url"),
            locked = o.optBoolean("locked"),
        )
    }

    /** GitHub search syntax, e.g. "is:open is:pr assignee:@me". */
    fun searchItems(query: String): List<WorkItem> {
        val o = JSONObject(get("/search/issues?q=${Uri.encode(query)}&sort=updated&order=desc&per_page=50"))
        val arr = o.getJSONArray("items")
        return (0 until arr.length()).map { parseItem(arr.getJSONObject(it)) }
    }

    fun getItemDetail(repo: String, number: Int): ItemDetail {
        val item = parseItem(JSONObject(get("/repos/$repo/issues/$number")))
        val commentsArr = JSONArray(get("/repos/$repo/issues/$number/comments?per_page=100"))
        val comments = (0 until commentsArr.length()).map {
            val c = commentsArr.getJSONObject(it)
            Comment(
                id = c.optLong("id"),
                author = c.login("user"),
                avatar = c.avatar("user"),
                body = c.str("body"),
                createdAt = c.str("created_at"),
                association = c.str("author_association"),
                reactions = c.optJSONObject("reactions")?.let { r ->
                    listOf("+1", "-1", "laugh", "hooray", "confused", "heart", "rocket", "eyes")
                        .associateWith { k -> r.optInt(k) }.filterValues { v -> v > 0 }
                }.orEmpty(),
            )
        }
        var pull: PullInfo? = null
        var reviews: List<Review> = emptyList()
        if (item.isPr) {
            val p = JSONObject(get("/repos/$repo/pulls/$number"))
            pull = PullInfo(
                headRef = p.optJSONObject("head")?.str("ref").orEmpty(),
                baseRef = p.optJSONObject("base")?.str("ref").orEmpty(),
                merged = p.optBoolean("merged"),
                mergeable = if (p.isNull("mergeable")) null else p.optBoolean("mergeable"),
                mergeableState = p.str("mergeable_state"),
                additions = p.optInt("additions"),
                deletions = p.optInt("deletions"),
                changedFiles = p.optInt("changed_files"),
                commits = p.optInt("commits"),
                draft = p.optBoolean("draft"),
                headSha = p.optJSONObject("head")?.str("sha").orEmpty(),
                nodeId = p.str("node_id"),
                headRepo = p.optJSONObject("head")?.optJSONObject("repo")?.str("full_name").orEmpty(),
            )
            val rArr = JSONArray(get("/repos/$repo/pulls/$number/reviews?per_page=100"))
            reviews = (0 until rArr.length()).map {
                val r = rArr.getJSONObject(it)
                Review(
                    id = r.optLong("id"),
                    author = r.login("user"),
                    avatar = r.avatar("user"),
                    state = r.str("state"),
                    body = r.str("body"),
                    submittedAt = r.str("submitted_at"),
                )
            }.filter { it.state != "PENDING" }
        }
        return ItemDetail(item, comments, pull, reviews)
    }

    fun listPrFiles(repo: String, number: Int): List<PrFile> {
        val arr = JSONArray(get("/repos/$repo/pulls/$number/files?per_page=100"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            PrFile(
                filename = o.str("filename"),
                status = o.str("status"),
                additions = o.optInt("additions"),
                deletions = o.optInt("deletions"),
                patch = o.str("patch"),
            )
        }
    }

    fun addComment(repo: String, number: Int, body: String) {
        post("/repos/$repo/issues/$number/comments", JSONObject().put("body", body))
    }

    fun setItemState(repo: String, number: Int, open: Boolean, notPlanned: Boolean = false) {
        val body = JSONObject().put("state", if (open) "open" else "closed")
        if (!open && notPlanned) body.put("state_reason", "not_planned")
        patch("/repos/$repo/issues/$number", body)
    }

    fun mergePull(repo: String, number: Int, method: String) {
        put("/repos/$repo/pulls/$number/merge", JSONObject().put("merge_method", method))
    }

    /** [event] is APPROVE, REQUEST_CHANGES or COMMENT. */
    fun submitReview(repo: String, number: Int, event: String, body: String) {
        val json = JSONObject().put("event", event)
        if (body.isNotBlank()) json.put("body", body)
        post("/repos/$repo/pulls/$number/reviews", json)
    }

    fun createIssue(repo: String, title: String, body: String): Int {
        val json = JSONObject().put("title", title)
        if (body.isNotBlank()) json.put("body", body)
        return JSONObject(post("/repos/$repo/issues", json)).getInt("number")
    }

    fun createPull(repo: String, title: String, body: String, head: String, base: String): Int {
        val json = JSONObject().put("title", title).put("head", head).put("base", base)
        if (body.isNotBlank()) json.put("body", body)
        return JSONObject(post("/repos/$repo/pulls", json)).getInt("number")
    }

    // ---- search ----------------------------------------------------------

    fun searchRepos(query: String, sort: String = ""): List<Repo> {
        val s = if (sort.isEmpty()) "" else "&sort=$sort&order=desc"
        val o = JSONObject(get("/search/repositories?q=${Uri.encode(query)}$s&per_page=40"))
        val arr = o.getJSONArray("items")
        return (0 until arr.length()).map { parseRepo(arr.getJSONObject(it)) }
    }

    fun searchUsers(query: String): List<UserBrief> {
        val o = JSONObject(get("/search/users?q=${Uri.encode(query)}&per_page=40"))
        val arr = o.getJSONArray("items")
        return (0 until arr.length()).map {
            val u = arr.getJSONObject(it)
            UserBrief(u.str("login"), u.str("avatar_url"), u.str("type"))
        }
    }

    fun searchCode(query: String): List<CodeHit> {
        val o = JSONObject(get("/search/code?q=${Uri.encode(query)}&per_page=40"))
        val arr = o.getJSONArray("items")
        return (0 until arr.length()).map {
            val c = arr.getJSONObject(it)
            CodeHit(
                name = c.str("name"),
                path = c.str("path"),
                repo = c.optJSONObject("repository")?.str("full_name").orEmpty(),
                url = c.str("html_url"),
            )
        }
    }

    // ---- people ----------------------------------------------------------

    fun getProfile(login: String): UserProfile {
        val o = JSONObject(get("/users/${Uri.encode(login)}"))
        return UserProfile(
            login = o.str("login"),
            name = o.str("name"),
            bio = o.str("bio"),
            avatar = o.str("avatar_url"),
            followers = o.optInt("followers"),
            following = o.optInt("following"),
            publicRepos = o.optInt("public_repos"),
            publicGists = o.optInt("public_gists"),
            company = o.str("company"),
            location = o.str("location"),
            blog = o.str("blog"),
            createdAt = o.str("created_at"),
        )
    }

    fun isFollowing(login: String): Boolean = exists("/user/following/${Uri.encode(login)}")

    fun setFollowing(login: String, follow: Boolean) {
        if (follow) {
            execute(request("/user/following/${Uri.encode(login)}").put("".toRequestBody(jsonType)).build())
        } else {
            execute(request("/user/following/${Uri.encode(login)}").delete().build())
        }
    }

    fun getContributions(login: String): Contrib {
        val q = "query(\$login: String!) { user(login: \$login) { contributionsCollection { contributionCalendar { " +
            "totalContributions weeks { contributionDays { contributionCount contributionLevel date } } } } } }"
        val body = JSONObject().put("query", q).put("variables", JSONObject().put("login", login))
        val res = JSONObject(post("/graphql", body))
        val errors = res.optJSONArray("errors")
        if (errors != null && errors.length() > 0) {
            throw ApiException(200, errors.getJSONObject(0).str("message").ifEmpty { "GraphQL error" })
        }
        val cal = res.getJSONObject("data").getJSONObject("user")
            .getJSONObject("contributionsCollection").getJSONObject("contributionCalendar")
        val weeksArr = cal.getJSONArray("weeks")
        val weeks = (0 until weeksArr.length()).map { w ->
            val days = weeksArr.getJSONObject(w).getJSONArray("contributionDays")
            (0 until days.length()).map { d ->
                val day = days.getJSONObject(d)
                ContribDay(
                    date = day.str("date"),
                    count = day.optInt("contributionCount"),
                    level = when (day.str("contributionLevel")) {
                        "FIRST_QUARTILE" -> 1
                        "SECOND_QUARTILE" -> 2
                        "THIRD_QUARTILE" -> 3
                        "FOURTH_QUARTILE" -> 4
                        else -> 0
                    },
                )
            }
        }
        return Contrib(cal.optInt("totalContributions"), weeks)
    }

    // ---- gists -----------------------------------------------------------

    private fun parseGist(o: JSONObject): Gist {
        val filesObj = o.optJSONObject("files") ?: JSONObject()
        val files = filesObj.keys().asSequence().toList().map { key ->
            val f = filesObj.getJSONObject(key)
            GistFile(
                name = f.str("filename").ifEmpty { key },
                size = f.optLong("size"),
                language = f.str("language"),
                content = f.str("content"),
            )
        }
        return Gist(
            id = o.str("id"),
            description = o.str("description"),
            isPublic = o.optBoolean("public"),
            updatedAt = o.str("updated_at"),
            owner = o.login("owner"),
            files = files,
            htmlUrl = o.str("html_url"),
        )
    }

    fun listGists(login: String?): List<Gist> {
        val path = if (login == null) "/gists?per_page=50" else "/users/${Uri.encode(login)}/gists?per_page=50"
        val arr = JSONArray(get(path))
        return (0 until arr.length()).map { parseGist(arr.getJSONObject(it)) }
    }

    fun getGist(id: String): Gist = parseGist(JSONObject(get("/gists/$id")))

    fun createGist(description: String, isPublic: Boolean, fileName: String, content: String): Gist {
        val files = JSONObject().put(fileName, JSONObject().put("content", content))
        val body = JSONObject().put("description", description).put("public", isPublic).put("files", files)
        return parseGist(JSONObject(post("/gists", body)))
    }

    fun updateGistFile(id: String, fileName: String, content: String) {
        val files = JSONObject().put(fileName, JSONObject().put("content", content))
        patch("/gists/$id", JSONObject().put("files", files))
    }

    fun deleteGist(id: String) {
        delete("/gists/$id")
    }

    // ---- stargazers / watchers / forks ---------------------------------------

    private fun parseUsers(json: String): List<UserBrief> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map {
            val u = arr.getJSONObject(it)
            UserBrief(u.str("login"), u.str("avatar_url"), u.str("type"))
        }
    }

    fun listStargazers(repo: String, page: Int = 1): List<UserBrief> =
        parseUsers(get("/repos/$repo/stargazers?per_page=60&page=$page"))

    fun listWatchers(repo: String, page: Int = 1): List<UserBrief> =
        parseUsers(get("/repos/$repo/subscribers?per_page=60&page=$page"))

    /** Followers (or the accounts followed) of a user, up to 500 accounts. */
    fun listFollows(login: String, followers: Boolean): List<UserBrief> {
        val out = mutableListOf<UserBrief>()
        for (page in 1..5) {
            val batch = parseUsers(get("/users/$login/" + (if (followers) "followers" else "following") + "?per_page=100&page=$page"))
            out += batch
            if (batch.size < 100) break
        }
        return out
    }

    fun listForks(repo: String, page: Int = 1): List<Repo> {
        val arr = JSONArray(get("/repos/$repo/forks?per_page=40&sort=newest&page=$page"))
        return (0 until arr.length()).map { parseRepo(arr.getJSONObject(it)) }
    }

    // ---- releases --------------------------------------------------------

    private fun parseRelease(o: JSONObject): Release {
        val assets = o.optJSONArray("assets") ?: JSONArray()
        return Release(
            id = o.getLong("id"),
            tag = o.str("tag_name"),
            name = o.str("name"),
            body = o.str("body"),
            prerelease = o.optBoolean("prerelease"),
            draft = o.optBoolean("draft"),
            publishedAt = o.str("published_at").ifEmpty { o.str("created_at") },
            author = o.login("author"),
            assets = (0 until assets.length()).map {
                val a = assets.getJSONObject(it)
                ReleaseAsset(a.getLong("id"), a.str("name"), a.optLong("size"), a.optInt("download_count"))
            },
            htmlUrl = o.str("html_url"),
        )
    }

    fun listReleases(repo: String): List<Release> {
        val arr = JSONArray(get("/repos/$repo/releases?per_page=30"))
        return (0 until arr.length()).map { parseRelease(arr.getJSONObject(it)) }
    }

    fun latestRelease(repo: String): Release? = try {
        parseRelease(JSONObject(get("/repos/$repo/releases/latest")))
    } catch (e: ApiException) {
        if (e.code == 404) null else throw e
    }

    fun createRelease(repo: String, tag: String, name: String, body: String, target: String, prerelease: Boolean, draft: Boolean): Release {
        val json = JSONObject()
            .put("tag_name", tag)
            .put("name", name)
            .put("body", body)
            .put("prerelease", prerelease)
            .put("draft", draft)
        if (target.isNotBlank()) json.put("target_commitish", target)
        return parseRelease(JSONObject(post("/repos/$repo/releases", json)))
    }

    fun deleteRelease(repo: String, id: Long) {
        delete("/repos/$repo/releases/$id")
    }

    /** Uploads one file as a release asset. */
    fun uploadReleaseAsset(repo: String, releaseId: Long, name: String, bytes: ByteArray) {
        val url = "https://uploads.github.com/repos/$repo/releases/$releaseId/assets?name=${Uri.encode(name)}"
        val type = if (name.endsWith(".apk", true)) "application/vnd.android.package-archive" else "application/octet-stream"
        execute(request(url).post(bytes.toRequestBody(type.toMediaType())).build())
    }

    /** Streams a release asset to [dest]. The API answers with a redirect to the file. */
    fun downloadAsset(repo: String, assetId: Long, dest: File, expectedSize: Long = -1, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        val req = request("/repos/$repo/releases/assets/$assetId").header("Accept", "application/octet-stream").get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw ApiException(resp.code, "Download failed (HTTP ${resp.code})")
            val body = resp.body ?: throw ApiException(resp.code, "Empty download")
            val total = body.contentLength().takeIf { it > 0 } ?: expectedSize
            body.byteStream().use { input -> copyWithProgress(input, dest, total, onProgress) }
        }
    }

    // ---- repository settings, branches, tags -------------------------------

    fun updateRepo(
        repo: String,
        description: String? = null,
        homepage: String? = null,
        isPrivate: Boolean? = null,
        archived: Boolean? = null,
        defaultBranch: String? = null,
    ): Repo {
        val json = JSONObject()
        description?.let { json.put("description", it) }
        homepage?.let { json.put("homepage", it) }
        isPrivate?.let { json.put("private", it) }
        archived?.let { json.put("archived", it) }
        defaultBranch?.let { json.put("default_branch", it) }
        return parseRepo(JSONObject(patch("/repos/$repo", json)))
    }

    fun deleteRepo(repo: String) {
        delete("/repos/$repo")
    }

    fun getTopics(repo: String): List<String> {
        val arr = JSONObject(get("/repos/$repo/topics")).optJSONArray("names") ?: return emptyList()
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun setTopics(repo: String, topics: List<String>) {
        put("/repos/$repo/topics", JSONObject().put("names", JSONArray(topics)))
    }

    fun deleteBranch(repo: String, name: String) {
        delete("/repos/$repo/git/refs/heads/${encodePath(name)}")
    }

    fun renameBranch(repo: String, old: String, new: String) {
        post("/repos/$repo/branches/${encodePath(old)}/rename", JSONObject().put("new_name", new))
    }

    fun listTags(repo: String): List<Tag> {
        val arr = JSONArray(get("/repos/$repo/tags?per_page=50"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Tag(o.str("name"), o.optJSONObject("commit")?.str("sha").orEmpty())
        }
    }

    fun createTag(repo: String, name: String, sha: String) {
        post("/repos/$repo/git/refs", JSONObject().put("ref", "refs/tags/$name").put("sha", sha))
    }

    fun deleteTag(repo: String, name: String) {
        delete("/repos/$repo/git/refs/tags/${encodePath(name)}")
    }

    fun branchSha(repo: String, branch: String): String =
        JSONObject(get("/repos/$repo/git/ref/heads/${encodePath(branch)}")).getJSONObject("object").getString("sha")

    // ---- commits, compare, history, finder ---------------------------------

    private fun parseFiles(arr: JSONArray?): List<PrFile> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map {
            val f = arr.getJSONObject(it)
            PrFile(f.str("filename"), f.str("status"), f.optInt("additions"), f.optInt("deletions"), f.str("patch"))
        }
    }

    fun getCommit(repo: String, sha: String): CommitDetail {
        val o = JSONObject(get("/repos/$repo/commits/$sha"))
        val c = o.getJSONObject("commit")
        val stats = o.optJSONObject("stats")
        return CommitDetail(
            sha = o.str("sha"),
            message = c.str("message"),
            author = o.login("author").ifEmpty { c.optJSONObject("author")?.str("name").orEmpty() },
            date = c.optJSONObject("author")?.str("date").orEmpty(),
            additions = stats?.optInt("additions") ?: 0,
            deletions = stats?.optInt("deletions") ?: 0,
            files = parseFiles(o.optJSONArray("files")),
        )
    }

    fun compare(repo: String, base: String, head: String): Compare {
        val o = JSONObject(get("/repos/$repo/compare/${Uri.encode(base)}...${Uri.encode(head)}"))
        val cArr = o.optJSONArray("commits") ?: JSONArray()
        return Compare(
            status = o.str("status"),
            ahead = o.optInt("ahead_by"),
            behind = o.optInt("behind_by"),
            commits = (0 until cArr.length()).map {
                val c = cArr.getJSONObject(it)
                val commit = c.getJSONObject("commit")
                CommitItem(
                    c.str("sha"),
                    commit.str("message"),
                    commit.optJSONObject("author")?.str("name").orEmpty(),
                    commit.optJSONObject("author")?.str("date").orEmpty(),
                )
            },
            files = parseFiles(o.optJSONArray("files")),
        )
    }

    fun listFileHistory(repo: String, path: String, branch: String): List<CommitItem> {
        val arr = JSONArray(get("/repos/$repo/commits?sha=${Uri.encode(branch)}&path=${Uri.encode(path)}&per_page=30"))
        return (0 until arr.length()).map {
            val c = arr.getJSONObject(it)
            val commit = c.getJSONObject("commit")
            CommitItem(
                c.str("sha"),
                commit.str("message"),
                commit.optJSONObject("author")?.str("name").orEmpty(),
                commit.optJSONObject("author")?.str("date").orEmpty(),
            )
        }
    }

    /** Every file path on [branch] (blobs only). GitHub may truncate very large trees. */
    fun listTreePaths(repo: String, branch: String): List<String> {
        val o = JSONObject(get("/repos/$repo/git/trees/${Uri.encode(branch)}?recursive=1"))
        val arr = o.optJSONArray("tree") ?: return emptyList()
        return (0 until arr.length()).mapNotNull {
            val e = arr.getJSONObject(it)
            if (e.str("type") == "blob") e.str("path") else null
        }
    }

    // ---- actions extras ------------------------------------------------------

    fun listVariables(repo: String): List<Variable> {
        val arr = JSONObject(get("/repos/$repo/actions/variables?per_page=30")).optJSONArray("variables") ?: return emptyList()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Variable(o.str("name"), o.str("value"))
        }
    }

    fun saveVariable(repo: String, name: String, value: String, isNew: Boolean) {
        if (isNew) {
            post("/repos/$repo/actions/variables", JSONObject().put("name", name).put("value", value))
        } else {
            patch("/repos/$repo/actions/variables/${Uri.encode(name)}", JSONObject().put("name", name).put("value", value))
        }
    }

    fun deleteVariable(repo: String, name: String) {
        delete("/repos/$repo/actions/variables/${Uri.encode(name)}")
    }

    /** The workflow run behind a CI notification, found through its check suite id. */
    fun findRunByCheckSuite(repo: String, suiteId: Long): RunRef? {
        val arr = JSONObject(get("/repos/$repo/actions/runs?check_suite_id=$suiteId&per_page=1")).optJSONArray("workflow_runs")
        val o = arr?.optJSONObject(0) ?: return null
        return RunRef(o.getLong("id"), o.str("name"), o.str("path"), o.str("conclusion"), o.str("head_branch"))
    }

    // ---- insights, security -----------------------------------------------------

    fun getLanguages(repo: String): List<Pair<String, Long>> {
        val o = JSONObject(get("/repos/$repo/languages"))
        return o.keys().asSequence().map { it to o.optLong(it) }.sortedByDescending { it.second }.toList()
    }

    fun listContributors(repo: String): List<Contributor> {
        val text = get("/repos/$repo/contributors?per_page=30")
        if (text.isBlank()) return emptyList()
        val arr = JSONArray(text)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Contributor(o.str("login"), o.str("avatar_url"), o.optInt("contributions"))
        }
    }

    /** Needs push access to the repository; throws a 403 otherwise. */
    fun getTraffic(repo: String): Traffic {
        fun days(json: String, key: String): List<TrafficDay> {
            val arr = JSONObject(json).optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                TrafficDay(o.str("timestamp").take(10), o.optInt("count"), o.optInt("uniques"))
            }
        }
        return Traffic(days(get("/repos/$repo/traffic/views"), "views"), days(get("/repos/$repo/traffic/clones"), "clones"))
    }

    /** Dates (yyyy-MM-dd) on which people starred, oldest first. Reads up to 10 pages of 100. */
    fun starDates(repo: String): List<String> {
        val dates = ArrayList<String>()
        for (page in 1..10) {
            val req = request("/repos/$repo/stargazers?per_page=100&page=$page")
                .header("Accept", "application/vnd.github.star+json").get().build()
            val arr = JSONArray(execute(req))
            for (i in 0 until arr.length()) dates.add(arr.getJSONObject(i).str("starred_at").take(10))
            if (arr.length() < 100) break
        }
        return dates
    }

    fun listAlerts(repo: String): List<AlertItem> {
        val out = ArrayList<AlertItem>()
        try {
            val arr = JSONArray(get("/repos/$repo/dependabot/alerts?state=open&per_page=30"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val adv = o.optJSONObject("security_advisory")
                val pkg = o.optJSONObject("dependency")?.optJSONObject("package")?.str("name").orEmpty()
                out.add(AlertItem("Dependabot", (if (pkg.isNotEmpty()) "$pkg: " else "") + adv?.str("summary").orEmpty(),
                    adv?.str("severity").orEmpty(), o.str("state"), o.str("created_at")))
            }
        } catch (e: ApiException) {
            if (e.code != 403 && e.code != 404) throw e
        }
        try {
            val arr = JSONArray(get("/repos/$repo/secret-scanning/alerts?state=open&per_page=30"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(AlertItem("Secret", o.str("secret_type_display_name").ifEmpty { o.str("secret_type") }, "", o.str("state"), o.str("created_at")))
            }
        } catch (e: ApiException) {
            if (e.code != 403 && e.code != 404) throw e
        }
        return out
    }

    // ---- pull request extras --------------------------------------------------------

    fun listCheckRuns(repo: String, sha: String): List<CheckRun> {
        if (sha.isBlank()) return emptyList()
        val arr = JSONObject(get("/repos/$repo/commits/$sha/check-runs?per_page=30")).optJSONArray("check_runs") ?: return emptyList()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            CheckRun(o.str("name"), o.str("status"), o.str("conclusion"))
        }
    }

    fun updatePullBranch(repo: String, number: Int) {
        put("/repos/$repo/pulls/$number/update-branch", JSONObject())
    }

    fun requestReviewers(repo: String, number: Int, logins: List<String>) {
        post("/repos/$repo/pulls/$number/requested_reviewers", JSONObject().put("reviewers", JSONArray(logins)))
    }

    fun markReadyForReview(nodeId: String) {
        val q = "mutation(\$id: ID!) { markPullRequestReadyForReview(input: {pullRequestId: \$id}) { pullRequest { id } } }"
        val res = JSONObject(post("/graphql", JSONObject().put("query", q).put("variables", JSONObject().put("id", nodeId))))
        val errors = res.optJSONArray("errors")
        if (errors != null && errors.length() > 0) throw ApiException(200, errors.getJSONObject(0).str("message").ifEmpty { "GraphQL error" })
    }

    // ---- profile README ---------------------------------------------------------------

    /** README of "owner/name" as raw text, or null when that repository has none. */
    fun getRepoReadme(fullName: String): String? = try {
        getRaw("/repos/$fullName/readme")
    } catch (e: ApiException) {
        if (e.code == 404) null else throw e
    }

    // ---- moving, deleting, forking, blame ---------------------------------------------------

    fun listTreeEntries(repo: String, branch: String): List<TreeEntry> {
        val o = JSONObject(get("/repos/$repo/git/trees/${Uri.encode(branch)}?recursive=1"))
        val arr = o.optJSONArray("tree") ?: return emptyList()
        return (0 until arr.length()).map {
            val e = arr.getJSONObject(it)
            TreeEntry(e.str("path"), e.str("sha"), e.str("mode"), e.str("type"))
        }
    }

    /**
     * One commit that deletes some paths and moves others (a path may be a file or a whole folder).
     * [moves] maps the old path to the new path.
     */
    fun commitChanges(
        owner: String,
        repo: String,
        branch: String,
        message: String,
        deletes: Collection<String>,
        moves: Map<String, String>,
    ): String {
        val head = getRefSha(owner, repo, branch) ?: throw ApiException(404, "Branch $branch not found")
        val baseTree = getCommitTree(owner, repo, head)
        val arr = JSONArray()
        fun under(path: String, target: String) = path == target || path.startsWith("$target/")
        for (e in listTreeEntries("$owner/$repo", branch)) {
            if (e.type != "blob") continue
            val move = moves.entries.firstOrNull { under(e.path, it.key) }
            when {
                deletes.any { under(e.path, it) } ->
                    arr.put(JSONObject().put("path", e.path).put("mode", e.mode).put("type", "blob").put("sha", JSONObject.NULL))
                move != null -> {
                    arr.put(JSONObject().put("path", e.path).put("mode", e.mode).put("type", "blob").put("sha", JSONObject.NULL))
                    val dest = move.value.trim('/') + e.path.removePrefix(move.key)
                    arr.put(JSONObject().put("path", dest).put("mode", e.mode).put("type", "blob").put("sha", e.sha))
                }
            }
        }
        if (arr.length() == 0) throw ApiException(404, "Nothing to change")
        val tree = createTree(owner, repo, baseTree, arr)
        val commit = createCommit(owner, repo, message, tree, head)
        updateRef(owner, repo, branch, commit)
        return commit
    }

    fun downloadRepoZip(repo: String, ref: String, dest: File) {
        download("/repos/$repo/zipball/${Uri.encode(ref)}", dest)
    }

    /** Brings your fork's branch up to date with the original repository. */
    fun mergeUpstream(repo: String, branch: String): String =
        JSONObject(post("/repos/$repo/merge-upstream", JSONObject().put("branch", branch))).str("message")

    fun blame(repo: String, branch: String, path: String): List<BlameRange> {
        val owner = repo.substringBefore('/')
        val name = repo.substringAfter('/')
        val q = "query(\$o: String!, \$n: String!, \$e: String!, \$p: String!) { repository(owner: \$o, name: \$n) { " +
            "object(expression: \$e) { ... on Commit { blame(path: \$p) { ranges { startingLine endingLine " +
            "commit { abbreviatedOid messageHeadline committedDate author { name } } } } } } } }"
        val vars = JSONObject().put("o", owner).put("n", name).put("e", branch).put("p", path)
        val res = JSONObject(post("/graphql", JSONObject().put("query", q).put("variables", vars)))
        val errors = res.optJSONArray("errors")
        if (errors != null && errors.length() > 0) throw ApiException(200, errors.getJSONObject(0).str("message").ifEmpty { "GraphQL error" })
        val ranges = res.optJSONObject("data")?.optJSONObject("repository")?.optJSONObject("object")
            ?.optJSONObject("blame")?.optJSONArray("ranges") ?: return emptyList()
        return (0 until ranges.length()).map {
            val r = ranges.getJSONObject(it)
            val c = r.getJSONObject("commit")
            BlameRange(
                r.optInt("startingLine"), r.optInt("endingLine"),
                c.optJSONObject("author")?.str("name").orEmpty(), c.str("messageHeadline"),
                c.str("abbreviatedOid"), c.str("committedDate").take(10),
            )
        }
    }

    // ---- issue helpers ----------------------------------------------------------------------

    fun listLabels(repo: String): List<String> {
        val arr = JSONArray(get("/repos/$repo/labels?per_page=100"))
        return (0 until arr.length()).map { arr.getJSONObject(it).str("name") }
    }

    fun listAssignees(repo: String): List<String> {
        val arr = JSONArray(get("/repos/$repo/assignees?per_page=100"))
        return (0 until arr.length()).map { arr.getJSONObject(it).str("login") }
    }

    fun listMilestones(repo: String): List<Pair<Int, String>> {
        val arr = JSONArray(get("/repos/$repo/milestones?per_page=100"))
        return (0 until arr.length()).map { arr.getJSONObject(it).optInt("number") to arr.getJSONObject(it).str("title") }
    }

    /** Issue templates in .github/ISSUE_TEMPLATE: (file name, body without the front matter). */
    fun listIssueTemplates(repo: String, ref: String): List<Pair<String, String>> {
        val owner = repo.substringBefore('/')
        val name = repo.substringAfter('/')
        val files = try {
            listDir(owner, name, ".github/ISSUE_TEMPLATE", ref)
        } catch (e: ApiException) {
            return emptyList()
        }
        return files.filter { !it.isDir && it.name.endsWith(".md", true) }.take(10).mapNotNull { f ->
            val text = try { getFile(owner, name, f.path, ref).text } catch (e: ApiException) { null } ?: return@mapNotNull null
            var title = f.name.removeSuffix(".md")
            var body = text
            if (text.startsWith("---")) {
                val end = text.indexOf("\n---", 3)
                if (end > 0) {
                    Regex("^name:\\s*(.+)$", RegexOption.MULTILINE).find(text.substring(0, end))?.let { title = it.groupValues[1].trim().trim('"', '\'') }
                    body = text.substring(end + 4).trimStart('\n', '\r')
                }
            }
            title to body
        }
    }

    fun createIssueFull(repo: String, title: String, body: String, labels: List<String>, assignees: List<String>, milestone: Int?): Int {
        val json = JSONObject().put("title", title).put("body", body)
        if (labels.isNotEmpty()) json.put("labels", JSONArray(labels))
        if (assignees.isNotEmpty()) json.put("assignees", JSONArray(assignees))
        if (milestone != null) json.put("milestone", milestone)
        return JSONObject(post("/repos/$repo/issues", json)).getInt("number")
    }

    fun addReaction(repo: String, commentId: Long, content: String) {
        post("/repos/$repo/issues/comments/$commentId/reactions", JSONObject().put("content", content))
    }

    /** A comment on one line of a pull request's diff. [side] is "RIGHT" (new code) or "LEFT" (old code). */
    fun createReviewComment(repo: String, number: Int, commitSha: String, path: String, line: Int, side: String, body: String) {
        post(
            "/repos/$repo/pulls/$number/comments",
            JSONObject().put("body", body).put("commit_id", commitSha).put("path", path)
                .put("line", line).put("side", side),
        )
    }

    // ---- workflow inputs --------------------------------------------------------------------

    fun workflowInputs(owner: String, repo: String, path: String, ref: String): List<WfInput> {
        val text = try { getFile(owner, repo, path, ref).text } catch (e: ApiException) { null } ?: return emptyList()
        return parseDispatchInputs(text)
    }

    fun dispatchWithInputs(owner: String, repo: String, workflowId: Long, ref: String, inputs: Map<String, String>) {
        val body = JSONObject().put("ref", ref)
        if (inputs.isNotEmpty()) body.put("inputs", JSONObject(inputs))
        post("/repos/$owner/$repo/actions/workflows/$workflowId/dispatches", body)
    }
}

/** Small reader for the `workflow_dispatch: inputs:` block of a workflow file. */
fun parseDispatchInputs(yaml: String): List<WfInput> {
    val lines = yaml.lines()
    fun indent(l: String) = l.length - l.trimStart().length
    val start = lines.indexOfFirst { it.trim().startsWith("workflow_dispatch") }
    if (start < 0) return emptyList()
    val baseIndent = indent(lines[start])
    var i = start + 1
    while (i < lines.size && (lines[i].isBlank() || lines[i].trim().startsWith("#"))) i++
    if (i >= lines.size || indent(lines[i]) <= baseIndent || !lines[i].trim().startsWith("inputs:")) return emptyList()
    val inputsIndent = indent(lines[i])
    i++
    val result = mutableListOf<WfInput>()
    var nameIndent = -1
    var cur: MutableMap<String, String>? = null
    var curName = ""
    var options = mutableListOf<String>()
    var inOptions = false
    fun flush() {
        val c = cur ?: return
        result += WfInput(
            curName, c["description"].orEmpty(), c["default"].orEmpty(), c["type"].orEmpty().ifEmpty { "string" },
            options.toList(), c["required"] == "true",
        )
        cur = null
        options = mutableListOf()
        inOptions = false
    }
    fun clean(v: String) = v.trim().trim('"', '\'')
    while (i < lines.size) {
        val l = lines[i]
        i++
        if (l.isBlank() || l.trim().startsWith("#")) continue
        val ind = indent(l)
        if (ind <= inputsIndent) break
        if (nameIndent < 0) nameIndent = ind
        val t = l.trim()
        if (ind == nameIndent && t.endsWith(":")) {
            flush()
            curName = t.removeSuffix(":").trim().trim('"', '\'')
            cur = mutableMapOf()
            continue
        }
        val c = cur ?: continue
        if (t.startsWith("- ") && inOptions) {
            options += clean(t.removePrefix("- "))
            continue
        }
        val key = t.substringBefore(':').trim()
        val value = t.substringAfter(':', "").trim()
        inOptions = false
        when {
            key == "options" && value.startsWith("[") ->
                options += value.trim('[', ']').split(',').map { clean(it) }.filter { it.isNotEmpty() }
            key == "options" -> inOptions = true
            else -> c[key] = clean(value)
        }
    }
    flush()
    return result
}
