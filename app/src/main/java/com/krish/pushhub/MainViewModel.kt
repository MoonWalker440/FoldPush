package com.krish.pushhub

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.krish.pushhub.data.isOlderThan
import com.krish.pushhub.data.Account
import com.krish.pushhub.data.ApiException
import com.krish.pushhub.data.ArtifactItem
import com.krish.pushhub.data.CommitItem
import com.krish.pushhub.data.Entry
import com.krish.pushhub.data.FileContent
import com.krish.pushhub.data.GitHubApi
import com.krish.pushhub.data.PushResult
import com.krish.pushhub.data.ReleaseAsset
import com.krish.pushhub.data.Pusher
import com.krish.pushhub.data.Repo
import com.krish.pushhub.data.Run
import com.krish.pushhub.data.Settings
import com.krish.pushhub.data.SettingsStore
import com.krish.pushhub.data.Staged
import com.krish.pushhub.data.StagedKind
import com.krish.pushhub.data.TabId
import com.krish.pushhub.data.TokenStore
import com.krish.pushhub.data.Workflow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.UnknownHostException
import java.util.zip.ZipInputStream

fun errorText(e: Exception): String = when {
    e is ApiException && e.code == 401 -> "GitHub rejected the token (401). Sign out and sign in again."
    e is ApiException && e.code == 403 -> "Forbidden (403): ${e.message}"
    e is ApiException && e.code == 404 -> "Not found (404). It may not exist or your token can't see it."
    e is UnknownHostException -> "No internet connection"
    else -> e.message ?: e.javaClass.simpleName
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val store = TokenStore(app)
    private val settingsStore = SettingsStore(app)
    private val bookmarkStore = com.krish.pushhub.data.BookmarkStore(app)
    val bookmarks = mutableStateListOf<com.krish.pushhub.data.Bookmark>().apply { addAll(bookmarkStore.load()) }
    /** A file to open as soon as the next repository has loaded (used by bookmarks). */
    var pendingOpenPath: String? = null
    val api = GitHubApi()
    val ai by lazy { com.krish.pushhub.ui.AiChat(getApplication<Application>()) }
    private val pusher = Pusher(app, api)
    private val io = Dispatchers.IO

    val snackbar = SnackbarHostState()

    // ---- settings --------------------------------------------------------

    var settings by mutableStateOf(settingsStore.load())
        private set

    fun updateSettings(s: Settings) {
        settings = s
        settingsStore.save(s)
        if (mainTab !in s.tabs) mainTab = s.tabs.first()
        Notifier.schedule(getApplication())
    }

    /** True while the app lock is showing. Starts locked when the lock is on. */
    var locked by mutableStateOf(settings.appLock)

    // ---- accounts --------------------------------------------------------

    /** Login of the active account, or null when nobody is signed in. */
    var user by mutableStateOf<String?>(null)
        private set
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var signingIn by mutableStateOf(false)
        private set

    // ---- navigation ------------------------------------------------------

    var mainTab by mutableStateOf(settings.tabs.first())
        private set
    val stack = mutableStateListOf<Route>()
    var unread by mutableStateOf(0)
        private set

    private var pendingLink: Route? = null
    private var fetchingRepo: String? = null

    fun navigate(r: Route) {
        if (stack.lastOrNull() != r) stack.add(r)
    }

    /** Replaces the top screen (used after creating something so Back doesn't return to the form). */
    fun replaceTop(r: Route) {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        stack.add(r)
    }

    fun back(): Boolean {
        if (stack.isEmpty()) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun selectMainTab(t: TabId) {
        stack.clear()
        mainTab = t
    }

    fun openLink(route: Route) {
        if (user == null) pendingLink = route else navigate(route)
    }

    // ---- repos list ------------------------------------------------------

    var repos by mutableStateOf<List<Repo>>(emptyList())
        private set
    var reposLoading by mutableStateOf(false)
        private set
    var repoQuery by mutableStateOf("")

    // ---- open repo -------------------------------------------------------

    var currentRepo by mutableStateOf<Repo?>(null)
        private set
    var repoError by mutableStateOf<String?>(null)
        private set
    var branch by mutableStateOf("")
        private set
    var branches by mutableStateOf<List<String>>(emptyList())
        private set
    var repoTab by mutableStateOf(RepoTab.CODE)
        private set
    var starred by mutableStateOf<Boolean?>(null)
        private set

    // code tab
    var dirPath by mutableStateOf("")
        private set
    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set
    var codeLoading by mutableStateOf(false)
        private set
    var file by mutableStateOf<FileContent?>(null)
        private set
    var newFileMode by mutableStateOf(false)
        private set
    var fileBusy by mutableStateOf(false)
        private set

    // commits tab
    var commits by mutableStateOf<List<CommitItem>>(emptyList())
        private set
    var commitsLoading by mutableStateOf(false)
        private set

    // actions tab
    var runs by mutableStateOf<List<Run>>(emptyList())
        private set
    var runsLoading by mutableStateOf(false)
        private set
    var workflows by mutableStateOf<List<Workflow>>(emptyList())
        private set
    var artifacts by mutableStateOf<List<ArtifactItem>>(emptyList())
        private set
    var artifactsLoading by mutableStateOf(false)
        private set
    var downloading by mutableStateOf<Long?>(null)
        private set

    /** 0..1 while a download runs, or -1 when the size isn't known. */
    var downloadProgress by mutableStateOf(-1f)
        private set

    private fun reportProgress(done: Long, total: Long) {
        downloadProgress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f
    }

    // upload tab
    val staged = mutableStateListOf<Staged>()
    var commitMessage by mutableStateOf("Add files via FoldPush")
    var targetDir by mutableStateOf("")
    var extractZips by mutableStateOf(false)
    var keepRoot by mutableStateOf(true)
    var newBranchName by mutableStateOf("")
    var openPr by mutableStateOf(false)
    var compressImages by mutableStateOf(false)
    var zipAll by mutableStateOf(false)
    var zipName by mutableStateOf("upload.zip")
    val unticked = androidx.compose.runtime.mutableStateListOf<String>()
    var previewList by mutableStateOf<List<Pair<String, Long>>?>(null)
        private set
    var previewing by mutableStateOf(false)
        private set
    var pushFiles by mutableStateOf(0)
        private set
    var pushBytes by mutableStateOf(0L)
        private set
    var pushSpeed by mutableStateOf(0L)
        private set
    var lastPushFailed by mutableStateOf(false)
        private set
    private val presetStore = com.krish.pushhub.data.PresetStore(app)
    var presets by mutableStateOf(presetStore.load())
        private set

    fun savePreset(name: String) {
        val p = com.krish.pushhub.data.UploadPreset(
            name.trim(), branch, targetDir, extractZips, keepRoot, commitMessage, newBranchName, openPr, compressImages,
        )
        presets = presets.filter { it.name != p.name } + p
        presetStore.save(presets)
    }

    fun deletePreset(p: com.krish.pushhub.data.UploadPreset) {
        presets = presets - p
        presetStore.save(presets)
    }

    fun applyPreset(p: com.krish.pushhub.data.UploadPreset) {
        if (p.branch.isNotBlank() && p.branch != branch && branches.contains(p.branch)) selectBranch(p.branch)
        targetDir = p.targetDir
        extractZips = p.extractZips
        keepRoot = p.keepRoot
        if (p.message.isNotBlank()) commitMessage = p.message
        newBranchName = p.newBranch
        openPr = p.openPr
        compressImages = p.compressImages
    }

    fun renameStaged(item: Staged, newName: String) {
        val n = newName.trim().trim('/')
        if (n.isEmpty()) return
        val i = staged.indexOf(item)
        if (i >= 0) {
            staged[i] = item.copy(name = n)
            previewList = null
        }
    }

    private fun buildOptions(r: Repo) = Pusher.Options(
        owner = r.owner,
        repo = r.name,
        branch = branch,
        message = commitMessage.trim().ifEmpty { "Add files via FoldPush" },
        targetDir = targetDir,
        extractZips = extractZips,
        keepRoot = keepRoot,
        exclude = settings.pushExclude,
        newBranch = newBranchName.trim(),
        openPr = openPr && newBranchName.isNotBlank(),
        compressImages = compressImages,
        zipAllName = if (zipAll) zipName.trim().ifEmpty { "upload.zip" } else "",
        excludePaths = unticked.toSet(),
    )

    /** Lists the files that would be pushed, so single ones can be unticked. */
    fun loadPreview() {
        val r = currentRepo ?: return
        if (staged.isEmpty()) return
        previewing = true
        viewModelScope.launch {
            try {
                val list = withContext(io) { pusher.preview(staged.toList(), buildOptions(r).copy(excludePaths = emptySet())) }
                previewList = list
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
            } finally {
                previewing = false
            }
        }
    }

    fun closePreview() {
        previewList = null
    }

    var pushing by mutableStateOf(false)
        private set
    var pushStatus by mutableStateOf("")
        private set
    var lastPush by mutableStateOf<PushResult?>(null)
        private set

    @Volatile
    private var cancelRequested = false

    init {
        accounts = store.accounts
        val active = store.active
        if (active != null) {
            activate(active)
        } else {
            val legacy = store.legacyToken
            if (!legacy.isNullOrBlank()) signIn(legacy)
        }
    }

    // ---- helpers ---------------------------------------------------------

    fun toast(msg: String) {
        viewModelScope.launch { snackbar.showSnackbar(msg) }
    }

    fun report(e: Exception) {
        toast(errorText(e))
    }

    /**
     * Shows [message] with an Undo button. If it isn't undone, [commit] runs on a background thread
     * once the message goes away. [onUndo] puts the UI back as it was.
     */
    fun undoable(message: String, onUndo: () -> Unit, onDone: () -> Unit = {}, commit: () -> Unit) {
        viewModelScope.launch {
            val result = snackbar.showSnackbar(
                message = message,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onUndo()
            } else {
                try {
                    withContext(io) { commit() }
                    onDone()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    onUndo()
                    report(e)
                }
            }
        }
    }

    /** Runs [block] on a background thread, then [done] on the main thread. Errors become a message. */
    fun <T> background(block: () -> T, done: (T) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val v = withContext(io) { block() }
                done(v)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
            }
        }
    }

    private fun launchLoading(
        setLoading: (Boolean) -> Unit,
        quiet: Boolean = false,
        block: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            setLoading(true)
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!quiet) report(e)
            } finally {
                setLoading(false)
            }
        }
    }

    private fun launchSafe(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
            }
        }
    }

    // ---- sign in / accounts ----------------------------------------------

    private fun resetSession() {
        com.krish.pushhub.ui.LoaderCache.clear()
        stack.clear()
        repos = emptyList()
        currentRepo = null
        file = null
        newFileMode = false
        entries = emptyList()
        dirPath = ""
        unread = 0
        mainTab = settings.tabs.first()
    }

    private fun activate(account: Account) {
        api.token = account.token
        user = account.login
        resetSession()
        loadRepos()
        refreshUnread()
        pendingLink?.let {
            navigate(it)
            pendingLink = null
        }
    }

    fun signIn(raw: String) {
        val t = raw.trim()
        if (t.isEmpty()) {
            toast("Paste a token first")
            return
        }
        signingIn = true
        viewModelScope.launch {
            val previous = api.token
            try {
                api.token = t
                val u = withContext(io) { api.getUser() }
                val account = Account(u.login, t)
                store.upsert(account)
                store.clearLegacy()
                accounts = store.accounts
                activate(account)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                api.token = previous
                report(e)
            } finally {
                signingIn = false
            }
        }
    }

    fun switchAccount(login: String) {
        val a = accounts.firstOrNull { it.login == login } ?: return
        if (a.login == user) return
        store.setActive(login)
        activate(a)
    }

    /** Signs out of the active account; another saved account takes over if there is one. */
    fun signOut() {
        val login = user ?: return
        store.remove(login)
        accounts = store.accounts
        val next = store.active
        if (next != null) {
            activate(next)
        } else {
            api.token = null
            user = null
            resetSession()
            staged.clear()
        }
    }

    // ---- inbox badge -----------------------------------------------------

    fun refreshUnread() {
        viewModelScope.launch {
            try {
                unread = withContext(io) { api.listNotifications(false).count { !it.isOlderThan(settings.ignoreOlderDays) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The badge is optional; stay quiet.
            }
        }
    }

    fun updateUnread(n: Int) {
        unread = n
    }

    // ---- repos -----------------------------------------------------------

    fun loadRepos() {
        launchLoading({ reposLoading = it }) {
            repos = withContext(io) { api.listRepos() }
        }
    }

    fun reloadBranches() = loadBranches()

    fun createRepo(
        name: String,
        description: String,
        isPrivate: Boolean,
        gitignore: String = "",
        license: String = "",
        template: String = "",
    ) {
        if (name.isBlank()) {
            toast("Repository name can't be empty")
            return
        }
        launchLoading({ reposLoading = it }) {
            val r = withContext(io) { api.createRepo(name.trim(), description.trim(), isPrivate, gitignore, license, template.trim()) }
            repos = listOf(r) + repos
            toast("Created ${r.fullName}")
        }
    }

    /** Makes [fullName] the active repository (fetching it if it isn't in the list yet). */
    fun ensureRepo(fullName: String, initialTab: RepoTab?) {
        if (currentRepo?.fullName.equals(fullName, ignoreCase = true)) {
            if (initialTab != null && initialTab != RepoTab.CODE) selectRepoTab(initialTab)
            return
        }
        repoError = null
        currentRepo = null
        val tab = initialTab ?: RepoTab.CODE
        val known = repos.firstOrNull { it.fullName.equals(fullName, ignoreCase = true) }
        if (known != null) {
            openRepo(known, tab)
            return
        }
        if (fetchingRepo.equals(fullName, ignoreCase = true)) return
        fetchingRepo = fullName
        viewModelScope.launch {
            try {
                val r = withContext(io) { api.getRepo(fullName) }
                openRepo(r, tab)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                repoError = errorText(e)
            } finally {
                fetchingRepo = null
            }
        }
    }

    private fun openRepo(r: Repo, initialTab: RepoTab) {
        currentRepo = r
        branch = r.defaultBranch
        branches = listOf(r.defaultBranch)
        repoTab = when {
            initialTab != RepoTab.CODE -> initialTab
            staged.isNotEmpty() -> RepoTab.UPLOAD
            else -> RepoTab.CODE
        }
        dirPath = ""
        entries = emptyList()
        file = null
        newFileMode = false
        commits = emptyList()
        runs = emptyList()
        workflows = emptyList()
        lastPush = null
        starred = null
        loadBranches()
        loadDir("")
        pendingOpenPath?.let { p ->
            pendingOpenPath = null
            openFile(Entry(p.substringAfterLast('/'), p, false, 0))
        }
        launchSafe {
            val s = withContext(io) { api.isStarred(r.owner, r.name) }
            if (currentRepo?.fullName == r.fullName) starred = s
        }
        selectRepoTab(repoTab)
    }

    fun toggleStar() {
        val r = currentRepo ?: return
        val want = !(starred ?: false)
        starred = want
        launchSafe {
            try {
                withContext(io) { api.setStarred(r.owner, r.name, want) }
            } catch (e: Exception) {
                starred = !want
                throw e
            }
        }
    }

    fun forkRepo() {
        val r = currentRepo ?: return
        background({ api.forkRepo(r.owner, r.name) }) { forked ->
            toast("Forked to ${forked.fullName}")
            repos = listOf(forked) + repos
        }
    }

    fun createIssue(repo: String, title: String, body: String) {
        if (title.isBlank()) {
            toast("Add a title first")
            return
        }
        background({ api.createIssue(repo, title.trim(), body)  }) { n ->
            replaceTop(Route.Item(repo, n, false))
        }
    }

    fun createPull(repo: String, title: String, body: String, head: String, base: String) {
        if (title.isBlank()) {
            toast("Add a title first")
            return
        }
        background({ api.createPull(repo, title.trim(), body, head, base) }) { n ->
            navigate(Route.Item(repo, n, true))
        }
    }

    fun selectRepoTab(t: RepoTab) {
        repoTab = t
        when (t) {
            RepoTab.COMMITS -> loadCommits()
            RepoTab.ACTIONS -> {
                loadRuns()
                loadWorkflows()
            }
            else -> Unit
        }
    }

    // ---- branches --------------------------------------------------------

    private fun loadBranches() {
        val r = currentRepo ?: return
        launchSafe {
            val list = withContext(io) { api.listBranches(r.owner, r.name) }
            if (currentRepo?.fullName == r.fullName && list.isNotEmpty()) branches = list
        }
    }

    fun selectBranch(b: String) {
        if (b == branch) return
        branch = b
        dirPath = ""
        commits = emptyList()
        loadDir("")
        if (repoTab == RepoTab.COMMITS) loadCommits()
        if (repoTab == RepoTab.ACTIONS) loadRuns()
    }

    fun createBranch(name: String) {
        val r = currentRepo ?: return
        val n = name.trim()
        if (n.isEmpty()) return
        launchSafe {
            withContext(io) {
                val sha = api.getRefSha(r.owner, r.name, branch)
                    ?: throw IllegalStateException("Push a first commit before creating branches")
                api.createBranch(r.owner, r.name, n, sha)
            }
            branches = (branches + n).distinct()
            toast("Created branch $n")
            selectBranch(n)
        }
    }

    // ---- code ------------------------------------------------------------

    fun loadDir(path: String) {
        val r = currentRepo ?: return
        val b = branch
        launchLoading({ codeLoading = it }) {
            val list = try {
                withContext(io) { api.listDir(r.owner, r.name, path, b) }
            } catch (e: ApiException) {
                if (e.code == 404 || e.code == 409) emptyList() else throw e
            }
            entries = list
            dirPath = path
        }
    }

    fun goUp() = loadDir(dirPath.substringBeforeLast('/', ""))

    fun openFile(e: Entry) {
        val r = currentRepo ?: return
        launchLoading({ codeLoading = it }) {
            val f = withContext(io) { api.getFile(r.owner, r.name, e.path, branch) }
            file = f
            newFileMode = false
        }
    }

    fun closeFile() {
        file = null
        newFileMode = false
    }

    fun startNewFile() {
        newFileMode = true
        file = FileContent("", "", "", 0)
    }

    fun saveFile(newName: String, text: String, message: String) {
        val r = currentRepo ?: return
        val f = file ?: return
        val isNew = newFileMode
        val path: String
        if (isNew) {
            val n = newName.trim().trim('/')
            if (n.isEmpty()) {
                toast("Enter a file name")
                return
            }
            path = if (dirPath.isEmpty()) n else "$dirPath/$n"
        } else {
            path = f.path
        }
        launchLoading({ fileBusy = it }) {
            withContext(io) {
                api.putFile(r.owner, r.name, path, branch, message, text.toByteArray(), if (isNew) null else f.sha)
            }
            toast(if (isNew) "Created $path" else "Committed changes to $path")
            closeFile()
            loadDir(dirPath)
        }
    }

    fun deleteFile(message: String) {
        val r = currentRepo ?: return
        val f = file ?: return
        launchLoading({ fileBusy = it }) {
            withContext(io) { api.deleteFile(r.owner, r.name, f.path, branch, message, f.sha) }
            toast("Deleted ${f.path}")
            closeFile()
            loadDir(dirPath)
        }
    }

    // ---- commits ---------------------------------------------------------

    fun loadCommits() {
        val r = currentRepo ?: return
        val b = branch
        launchLoading({ commitsLoading = it }) {
            val list = withContext(io) { api.listCommits(r.owner, r.name, b) }
            if (currentRepo?.fullName == r.fullName && branch == b) commits = list
        }
    }

    // ---- actions ---------------------------------------------------------

    fun loadRuns(silent: Boolean = false) {
        val r = currentRepo ?: return
        launchLoading({ if (!silent) runsLoading = it }, quiet = silent) {
            val list = withContext(io) { api.listRuns(r.owner, r.name) }
            if (currentRepo?.fullName == r.fullName) runs = list
        }
    }

    fun loadWorkflows() {
        val r = currentRepo ?: return
        launchLoading({ }, quiet = true) {
            val list = withContext(io) { api.listWorkflows(r.owner, r.name) }
            if (currentRepo?.fullName == r.fullName) workflows = list
        }
    }

    /** Reads the workflow's `workflow_dispatch` inputs; [done] gets an empty list when it has none. */
    fun loadWorkflowInputs(w: Workflow, done: (List<com.krish.pushhub.data.WfInput>) -> Unit) {
        val r = currentRepo ?: return
        val b = branch
        background({ try { api.workflowInputs(r.owner, r.name, w.path, b) } catch (e: Exception) { emptyList() } }, done)
    }

    fun dispatchWorkflow(w: Workflow, inputs: Map<String, String> = emptyMap()) {
        val r = currentRepo ?: return
        val b = branch
        launchLoading({ runsLoading = it }) {
            withContext(io) {
                if (inputs.isEmpty()) api.dispatch(r.owner, r.name, w.id, b)
                else api.dispatchWithInputs(r.owner, r.name, w.id, b, inputs)
            }
            toast("Started \"${w.name}\" on $b")
            delay(3000)
            val list = withContext(io) { api.listRuns(r.owner, r.name) }
            if (currentRepo?.fullName == r.fullName) runs = list
        }
    }

    fun loadArtifacts(repo: String, runId: Long) {
        val (owner, name) = repo.split('/').let { it[0] to it.getOrElse(1) { "" } }
        artifacts = emptyList()
        launchLoading({ artifactsLoading = it }) {
            artifacts = withContext(io) { api.listArtifacts(owner, name, runId) }
        }
    }

    fun deleteArtifact(repo: String, a: ArtifactItem) {
        background({ api.deleteArtifact(repo, a.id) }) {
            artifacts = artifacts.filter { it.id != a.id }
            toast("Deleted ${a.name}")
        }
    }

    private data class Saved(val uri: Uri, val isApk: Boolean, val name: String)

    /** Downloads an Actions artifact; if it contains an APK, saves it to Downloads and offers to install. */
    fun downloadArtifact(a: ArtifactItem) {
        if (a.expired) {
            toast("This artifact has expired")
            return
        }
        val ctx = getApplication<Application>()
        downloadProgress = 0f
        launchLoading({ downloading = if (it) a.id else null }) {
            val saved = withContext(io) {
                val zip = File(ctx.cacheDir, "artifact-${a.id}.zip")
                try {
                    api.download(a.downloadUrl, zip, a.size, ::reportProgress)
                    saveArtifact(ctx, a, zip)
                } finally {
                    zip.delete()
                }
            }
            offerInstall(ctx, saved)
        }
    }

    /** Downloads a release asset to Downloads and, for an APK, opens the installer. */
    fun downloadReleaseAsset(repo: String, a: ReleaseAsset) {
        val ctx = getApplication<Application>()
        downloadProgress = 0f
        launchLoading({ downloading = if (it) a.id else null }) {
            val saved = withContext(io) {
                val tmp = File(ctx.cacheDir, "asset-${a.id}")
                try {
                    api.downloadAsset(repo, a.id, tmp, a.size, ::reportProgress)
                    val isApk = a.name.endsWith(".apk", ignoreCase = true)
                    val mime = if (isApk) "application/vnd.android.package-archive" else "application/octet-stream"
                    val uri = insertDownload(ctx, a.name, mime) { out -> tmp.inputStream().use { it.copyTo(out) } }
                    Saved(uri, isApk, a.name)
                } finally {
                    tmp.delete()
                }
            }
            offerInstall(ctx, saved)
        }
    }

    private fun offerInstall(ctx: Context, saved: Saved) {
        if (!saved.isApk) {
            toast("Saved ${saved.name} to Downloads")
            return
        }
        toast("Saved ${saved.name} to Downloads")
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(saved.uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast("Saved to Downloads. Open the APK from your Files app to install it.")
        } catch (e: SecurityException) {
            toast("Saved to Downloads. Open the APK from your Files app to install it.")
        }
    }

    private fun saveArtifact(ctx: Context, a: ArtifactItem, zip: File): Saved {
        ZipInputStream(BufferedInputStream(zip.inputStream())).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                if (!e.isDirectory && e.name.endsWith(".apk", ignoreCase = true)) {
                    val name = e.name.substringAfterLast('/')
                    val uri = insertDownload(ctx, name, "application/vnd.android.package-archive") { out ->
                        zin.copyTo(out)
                    }
                    return Saved(uri, true, name)
                }
                e = zin.nextEntry
            }
        }
        val name = "${a.name}.zip"
        val uri = insertDownload(ctx, name, "application/zip") { out ->
            zip.inputStream().use { it.copyTo(out) }
        }
        return Saved(uri, false, name)
    }

    private fun insertDownload(ctx: Context, name: String, mime: String, write: (OutputStream) -> Unit): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val resolver = ctx.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Couldn't create a file in Downloads")
        val out = resolver.openOutputStream(uri) ?: throw IOException("Couldn't write to Downloads")
        out.use { write(it) }
        return uri
    }

    // ---- upload / staging ------------------------------------------------

    fun stageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val described = withContext(io) { uris.map { describe(it) } }
            var added = 0
            for (s in described) {
                if (staged.none { it.uri == s.uri }) {
                    staged.add(s)
                    added++
                }
            }
            if (added > 0) {
                toast(
                    if (currentRepo == null) "$added item(s) staged. Open a repository to push them."
                    else "$added item(s) staged"
                )
                val def = settings.defaultRepo
                if (def.contains('/') && user != null && currentRepo?.fullName != def) {
                    navigate(Route.Repo(def, RepoTab.UPLOAD))
                }
            }
        }
    }

    fun stageFolder(uri: Uri) {
        if (staged.any { it.uri == uri }) return
        val name = DocumentFile.fromTreeUri(getApplication(), uri)?.name ?: "folder"
        staged.add(Staged(uri, name, 0, StagedKind.FOLDER))
    }

    fun unstage(item: Staged) {
        staged.remove(item)
        previewList = null
        unticked.clear()
    }

    private fun describe(uri: Uri): Staged {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size = -1L
        getApplication<Application>().contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        val kind = if (name.endsWith(".zip", ignoreCase = true)) StagedKind.ZIP else StagedKind.FILE
        return Staged(uri, name, size, kind)
    }

    /** Creates an empty folder in the repo (Git needs a file, so it gets a .gitkeep). */
    fun createRepoFolder(path: String, done: () -> Unit) {
        val r = currentRepo ?: return
        val clean = path.trim().trim('/')
        if (clean.isEmpty()) return
        background({
            api.putFile(r.owner, r.name, "$clean/.gitkeep", branch, "Create folder $clean", ByteArray(0), null)
        }) {
            toast("Folder created")
            loadDir(dirPath)
            done()
        }
    }

    fun startPush() {
        val r = currentRepo ?: return
        if (staged.isEmpty() || pushing) return
        val items = staged.toList()
        val opt = buildOptions(r)
        cancelRequested = false
        pushing = true
        pushStatus = "Starting…"
        lastPush = null
        lastPushFailed = false
        pushFiles = 0
        pushBytes = 0L
        pushSpeed = 0L
        val started = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                val res = withContext(io) {
                    pusher.push(items, opt, { cancelRequested }, { msg -> pushStatus = msg }) { f, b ->
                        pushFiles = f
                        pushBytes = b
                        val secs = (System.currentTimeMillis() - started) / 1000.0
                        if (secs > 0.5) pushSpeed = (b / secs).toLong()
                    }
                }
                lastPush = res
                staged.clear()
                unticked.clear()
                previewList = null
                toast("Pushed ${res.files} file(s)")
                commits = emptyList()
                loadDir(dirPath)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastPushFailed = true
                report(e)
            } finally {
                pushing = false
                pushStatus = ""
            }
        }
    }

    fun cancelPush() {
        cancelRequested = true
    }

    // ---- selecting, moving, deleting, ZIP download, fork --------------------------------------

    val selected = androidx.compose.runtime.mutableStateListOf<String>()

    fun toggleSelect(path: String) {
        if (!selected.remove(path)) selected.add(path)
    }

    fun clearSelection() = selected.clear()

    fun deleteSelected() {
        val r = currentRepo ?: return
        val paths = selected.toList()
        if (paths.isEmpty()) return
        background({
            api.commitChanges(r.owner, r.name, branch, "Delete ${paths.size} item(s) via FoldPush", paths, emptyMap())
        }) {
            selected.clear()
            commits = emptyList()
            toast("Deleted ${paths.size} item(s)")
            loadDir(dirPath)
        }
    }

    /** One selected item: [target] is its new full path. Several: [target] is the folder they move into. */
    fun moveSelected(target: String) {
        val r = currentRepo ?: return
        val paths = selected.toList()
        val clean = target.trim().trim('/')
        if (paths.isEmpty() || clean.isEmpty() && paths.size == 1) return
        val moves = if (paths.size == 1) mapOf(paths[0] to clean)
        else paths.associateWith { (if (clean.isEmpty()) "" else "$clean/") + it.substringAfterLast('/') }
        background({
            api.commitChanges(r.owner, r.name, branch, "Move ${paths.size} item(s) via FoldPush", emptyList(), moves)
        }) {
            selected.clear()
            commits = emptyList()
            toast("Moved ${paths.size} item(s)")
            loadDir(dirPath)
        }
    }

    var zipDownloading by mutableStateOf(false)
        private set

    fun downloadRepoZip() {
        val r = currentRepo ?: return
        val ctx = getApplication<Application>()
        launchLoading({ zipDownloading = it }) {
            val name = withContext(io) {
                val tmp = File(ctx.cacheDir, "repo-${r.name}.zip")
                try {
                    api.downloadRepoZip(r.fullName, branch, tmp)
                    val fileName = "${r.name}-$branch.zip"
                    insertDownload(ctx, fileName, "application/zip") { out -> tmp.inputStream().use { it.copyTo(out) } }
                    fileName
                } finally {
                    tmp.delete()
                }
            }
            toast("Saved $name to Downloads")
        }
    }

    fun forkCurrentRepo() {
        val r = currentRepo ?: return
        background({ api.forkRepo(r.owner, r.name) }) { fork ->
            toast("Forked to ${fork.fullName}")
            navigate(Route.Repo(fork.fullName))
        }
    }

    fun syncFork() {
        val r = currentRepo ?: return
        background({ api.mergeUpstream(r.fullName, branch) }) { msg ->
            toast(msg.ifBlank { "Fork is up to date" })
            commits = emptyList()
            loadDir(dirPath)
        }
    }

    // ---- bookmarks ----------------------------------------------------------------------------

    fun isBookmarked(repo: String, path: String) = bookmarks.any { it.repo == repo && it.path == path }

    fun toggleBookmark(repo: String, branch: String, path: String) {
        val existing = bookmarks.firstOrNull { it.repo == repo && it.path == path }
        if (existing != null) bookmarks.remove(existing) else bookmarks.add(0, com.krish.pushhub.data.Bookmark(repo, branch, path))
        bookmarkStore.save(bookmarks.toList())
    }

    fun openBookmark(b: com.krish.pushhub.data.Bookmark) {
        if (currentRepo?.fullName.equals(b.repo, ignoreCase = true)) {
            back()
            openFile(Entry(b.path.substringAfterLast('/'), b.path, false, 0))
        } else {
            pendingOpenPath = b.path
            back()
            navigate(Route.Repo(b.repo))
        }
    }

    // ---- drafts (unsent comments / issues survive restarts) ----------------------------------

    private val draftPrefs = app.getSharedPreferences("foldpush_drafts", Context.MODE_PRIVATE)

    fun draft(key: String): String = draftPrefs.getString(key, "").orEmpty()

    fun saveDraft(key: String, text: String) {
        draftPrefs.edit().apply { if (text.isBlank()) remove(key) else putString(key, text) }.apply()
    }
}
