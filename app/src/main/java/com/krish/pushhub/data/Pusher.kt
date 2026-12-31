package com.krish.pushhub.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pushes many files (single files, extracted ZIPs, whole folders) to one branch as ONE commit
 * using the Git Data API.
 *
 * To stay clear of GitHub's content-creation rate limits, text files are sent inline inside the
 * tree request (many files per request). Only binary and empty files need their own blob request.
 */
class Pusher(private val context: Context, private val api: GitHubApi) {

    data class Options(
        val owner: String,
        val repo: String,
        val branch: String,
        val message: String,
        val targetDir: String,
        val extractZips: Boolean,
        val keepRoot: Boolean,
        val exclude: String = "",
        /** Push to this new branch (created from [branch]) instead of [branch] itself. */
        val newBranch: String = "",
        /** Open a pull request from [newBranch] into [branch] after pushing. */
        val openPr: Boolean = false,
        val compressImages: Boolean = false,
        /** When not empty, everything is packed into one ZIP with this file name before upload. */
        val zipAllName: String = "",
        /** Paths (as shown in the preview) that were unticked and must not be pushed. */
        val excludePaths: Set<String> = emptySet(),
    )

    /** Blobs already created on GitHub in this session, so a retry after a failure doesn't send them again. */
    private val uploadedBlobs = HashSet<String>()
    private var dry = false
    private val previewSizes = HashMap<String, Long>()

    /** What a push would upload, without uploading anything: (path inside the repo target, size in bytes). */
    fun preview(items: List<Staged>, opt: Options): List<Pair<String, Long>> {
        val out = mutableListOf<Pair<String, Long>>()
        val skipped = mutableListOf<String>()
        val patterns = opt.exclude.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        dry = true
        previewSizes.clear()
        try {
            for (item in items) {
                val handler: (String, ByteArray) -> Unit = { p, b ->
                    if (!(patterns.isNotEmpty() && isExcluded(p, patterns))) {
                        out += p to (previewSizes[p] ?: b.size.toLong())
                    }
                }
                when {
                    item.kind == StagedKind.ZIP && opt.extractZips -> streamZip(item, opt.keepRoot, skipped, handler)
                    item.kind == StagedKind.FOLDER -> streamFolder(item, opt.keepRoot, skipped, handler)
                    else -> out += item.name to item.size
                }
            }
        } finally {
            dry = false
        }
        return out
    }

    private fun gitBlobSha(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-1")
        md.update("blob ${bytes.size}\u0000".toByteArray())
        md.update(bytes)
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Scales big photos down (longest side 2048 px) and re-encodes them; keeps the original if that isn't smaller. */
    private fun compress(path: String, bytes: ByteArray): ByteArray {
        val lower = path.lowercase()
        val jpeg = lower.endsWith(".jpg") || lower.endsWith(".jpeg")
        val png = lower.endsWith(".png")
        if ((!jpeg && !png) || bytes.size < 300 * 1024) return bytes
        return try {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2048) sample *= 2
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return bytes
            val longest = maxOf(bmp.width, bmp.height)
            val scaled = if (longest > 2048) {
                val f = 2048f / longest
                android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true)
            } else bmp
            val out = ByteArrayOutputStream()
            if (jpeg) scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
            else scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            val result = out.toByteArray()
            if (result.size < bytes.size) result else bytes
        } catch (e: Throwable) {
            bytes
        }
    }

    private class Cancelled : Exception("Push cancelled")

    fun push(
        items: List<Staged>,
        opt: Options,
        shouldCancel: () -> Boolean,
        onProgress: (String) -> Unit,
        onStats: (files: Int, bytes: Long) -> Unit = { _, _ -> },
    ): PushResult {
        val owner = opt.owner
        val repo = opt.repo
        var branch = opt.branch
        var sentBytes = 0L

        if (opt.newBranch.isNotBlank()) {
            val nb = opt.newBranch.trim()
            onProgress("Creating branch $nb…")
            val base = api.getRefSha(owner, repo, opt.branch)
                ?: throw IllegalStateException("The branch ${opt.branch} has no commits yet, so a new branch can't be made from it")
            if (api.getRefSha(owner, repo, nb) == null) api.createBranch(owner, repo, nb, base)
            branch = nb
        }

        onProgress("Checking $branch…")
        var parent: String? = api.getRefSha(owner, repo, branch)
        var tree: String? = parent?.let { api.getCommitTree(owner, repo, it) }

        var batch = JSONArray()
        var batchBytes = 0L
        var files = 0
        var dirty = false
        val seen = HashSet<String>()
        val skipped = mutableListOf<String>()

        fun flush() {
            if (batch.length() == 0) return
            onProgress("Writing tree… ($files files so far)")
            tree = api.createTree(owner, repo, tree!!, batch)
            batch = JSONArray()
            batchBytes = 0L
            dirty = true
        }

        val patterns = opt.exclude.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

        fun acceptReal(rawPath: String, bytes: ByteArray) {
            if (shouldCancel()) throw Cancelled()
            val path = cleanPath(joinPath(opt.targetDir, rawPath))
            if (path == null) {
                skipped += "$rawPath (invalid path)"
                return
            }
            if (!seen.add(path)) {
                skipped += "$path (duplicate)"
                return
            }

            if (parent == null) {
                // Empty repository: blobs can't be created yet, so the first file goes through the
                // Contents API, which creates the branch and the initial commit.
                onProgress("Creating first commit…")
                val res = api.putFile(owner, repo, path, branch, opt.message, bytes, null)
                val commit = res.getJSONObject("commit")
                parent = commit.getString("sha")
                tree = commit.getJSONObject("tree").getString("sha")
                files++
                sentBytes += bytes.size
                onStats(files, sentBytes)
                onProgress("Uploaded $files files…")
                return
            }

            val text = if (bytes.isEmpty()) null else decodeUtf8OrNull(bytes)
            val entry = JSONObject().put("path", path).put("mode", "100644").put("type", "blob")
            if (text != null) {
                entry.put("content", text)
                batchBytes += bytes.size
            } else {
                val local = gitBlobSha(bytes)
                if (local in uploadedBlobs) {
                    entry.put("sha", local)
                } else {
                    val sha = api.createBlob(owner, repo, bytes)
                    uploadedBlobs += sha
                    entry.put("sha", sha)
                }
            }
            batch.put(entry)
            files++
            sentBytes += bytes.size
            onStats(files, sentBytes)
            if (batch.length() >= 200 || batchBytes >= 4_000_000) flush()
            onProgress("Uploaded $files files…")
        }

        // Optional: pack everything into one ZIP made on the phone.
        val zipTmp: File? = if (opt.zipAllName.isNotBlank()) File.createTempFile("foldpush", ".zip", context.cacheDir) else null
        val zipOut: ZipOutputStream? = zipTmp?.let { ZipOutputStream(FileOutputStream(it)) }

        fun accept(rawPath: String, bytes: ByteArray) {
            if (patterns.isNotEmpty() && isExcluded(rawPath, patterns)) return
            if (rawPath in opt.excludePaths) return
            val data = if (opt.compressImages) compress(rawPath, bytes) else bytes
            val z = zipOut
            if (z != null) {
                val name = cleanPath(rawPath)
                if (name == null) {
                    skipped += "$rawPath (invalid path)"
                    return
                }
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
                files++
                onProgress("Packing $files files…")
            } else {
                acceptReal(rawPath, data)
            }
        }

        for (item in items) {
            if (shouldCancel()) throw Cancelled()
            when {
                item.kind == StagedKind.ZIP && opt.extractZips ->
                    streamZip(item, opt.keepRoot, skipped) { p, b -> accept(p, b) }

                item.kind == StagedKind.FOLDER ->
                    streamFolder(item, opt.keepRoot, skipped) { p, b -> accept(p, b) }

                else -> {
                    val bytes = readUri(item.uri)
                    if (bytes == null) skipped += "${item.name} (over 30 MB)" else accept(item.name, bytes)
                }
            }
        }
        if (zipOut != null && zipTmp != null) {
            zipOut.close()
            val packed = zipTmp.readBytes()
            zipTmp.delete()
            val n = files
            files = 0
            if (n == 0) throw IllegalStateException("Nothing to pack: no usable files were found")
            if (packed.size > MAX_FILE) throw IllegalStateException("The ZIP would be over 30 MB. Untick some files or split the upload")
            val name = opt.zipAllName.trim().let { if (it.endsWith(".zip", true)) it else "$it.zip" }
            acceptReal(name, packed)
        }
        flush()

        if (parent == null) throw IllegalStateException("Nothing to push: no usable files were found")

        if (dirty) {
            onProgress("Creating commit…")
            val commit = api.createCommit(owner, repo, opt.message, tree!!, parent!!)
            api.updateRef(owner, repo, branch, commit)
            parent = commit
        }
        var pr: Int? = null
        if (opt.openPr && branch != opt.branch) {
            onProgress("Opening pull request…")
            pr = runCatching { api.createPull("$owner/$repo", opt.message, "Pushed from FoldPush.", branch, opt.branch) }.getOrNull()
        }
        return PushResult(parent!!, files, skipped, branch, pr)
    }

    // ---- sources ---------------------------------------------------------

    private fun streamZip(
        item: Staged,
        keepRoot: Boolean,
        skipped: MutableList<String>,
        handler: (String, ByteArray) -> Unit,
    ) {
        // Pass 1: is everything inside a single top-level folder?
        var root: String? = null
        var sameRoot = true
        openStream(item.uri).use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zin ->
                var e = zin.nextEntry
                while (e != null) {
                    val name = normalize(e.name)
                    if (!e.isDirectory && !isJunk(name)) {
                        if (!name.contains('/')) {
                            sameRoot = false
                        } else {
                            val top = name.substringBefore('/')
                            if (root == null) root = top else if (root != top) sameRoot = false
                        }
                    }
                    e = zin.nextEntry
                }
            }
        }
        val strip = !keepRoot && sameRoot && root != null

        // Pass 2: read the files.
        openStream(item.uri).use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zin ->
                var e = zin.nextEntry
                while (e != null) {
                    var name = normalize(e.name)
                    if (!e.isDirectory && !isJunk(name)) {
                        if (strip) name = name.substringAfter('/')
                        val bytes = readLimited(zin)
                        if (bytes == null) skipped += "$name (over 30 MB)" else handler(name, bytes)
                    }
                    e = zin.nextEntry
                }
            }
        }
    }

    private fun streamFolder(
        item: Staged,
        keepRoot: Boolean,
        skipped: MutableList<String>,
        handler: (String, ByteArray) -> Unit,
    ) {
        val root = DocumentFile.fromTreeUri(context, item.uri)
            ?: throw IOException("Can't open folder ${item.name}")
        val prefix = if (keepRoot) item.name else ""
        val count = walk(root, prefix, skipped, handler)
        if (count == 0 && prefix.isNotEmpty()) handler("$prefix/.gitkeep", ByteArray(0))
    }

    private fun walk(
        dir: DocumentFile,
        prefix: String,
        skipped: MutableList<String>,
        handler: (String, ByteArray) -> Unit,
    ): Int {
        var count = 0
        for (child in dir.listFiles()) {
            val name = child.name ?: continue
            val path = if (prefix.isEmpty()) name else "$prefix/$name"
            if (child.isDirectory) {
                if (name != ".git") {
                    val n = walk(child, path, skipped, handler)
                    // Git can't store an empty folder, so keep it with a .gitkeep file.
                    if (n == 0) {
                        handler("$path/.gitkeep", ByteArray(0))
                        count++
                    }
                    count += n
                }
            } else if (child.isFile && name !in IGNORED_NAMES) {
                if (child.length() > MAX_FILE) {
                    skipped += "$path (over 30 MB)"
                } else {
                    val bytes = if (dry) {
                        previewSizes[path] = child.length()
                        ByteArray(0)
                    } else readUri(child.uri)
                    if (bytes == null) skipped += "$path (over 30 MB)" else {
                        handler(path, bytes)
                        count++
                    }
                }
            }
        }
        return count
    }

    // ---- helpers ---------------------------------------------------------

    private fun openStream(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")

    /** Returns null if the content is larger than [MAX_FILE]. */
    private fun readUri(uri: Uri): ByteArray? = openStream(uri).use { readLimited(it) }

    private fun readLimited(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_FILE) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun normalize(name: String): String = name.replace('\\', '/').trimStart('/')

    private fun isJunk(name: String): Boolean {
        val parts = name.split('/')
        return parts.any { it == "__MACOSX" || it == ".git" } || parts.last() in IGNORED_NAMES
    }

    private fun joinPath(dir: String, path: String): String {
        val d = dir.trim().trim('/')
        return if (d.isEmpty()) path else "$d/$path"
    }

    private fun cleanPath(raw: String): String? {
        val parts = raw.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." || it == ".git" }) return null
        return parts.joinToString("/")
    }

    private companion object {
        const val MAX_FILE = 30L * 1024 * 1024
        val IGNORED_NAMES = setOf(".DS_Store", "Thumbs.db")
    }

    /** Name, "folder/", "*.ext" and "path/to/file" patterns, matched against the path inside the ZIP or folder. */
    private fun isExcluded(path: String, patterns: List<String>): Boolean {
        val segs = path.split('/')
        return patterns.any { p ->
            when {
                p.endsWith("/") -> segs.dropLast(1).contains(p.trimEnd('/'))
                p.startsWith("*.") -> path.endsWith(p.removePrefix("*"), ignoreCase = true)
                p.contains('/') -> path == p || path.startsWith("$p/")
                else -> segs.contains(p)
            }
        }
    }
}
