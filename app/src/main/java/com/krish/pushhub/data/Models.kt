package com.krish.pushhub.data

import android.net.Uri

data class User(val login: String)

data class Account(val login: String, val token: String)

data class Repo(
    val name: String,
    val fullName: String,
    val owner: String,
    val isPrivate: Boolean,
    val description: String,
    val defaultBranch: String,
    val language: String,
    val stars: Int,
    val pushedAt: String,
    val forks: Int = 0,
    val openIssues: Int = 0,
    val isFork: Boolean = false,
    val archived: Boolean = false,
    val htmlUrl: String = "",
    /** Whether you may push to this repository; null when GitHub didn't say. */
    val canPush: Boolean? = null,
)

data class Entry(val name: String, val path: String, val isDir: Boolean, val size: Long)

/** [text] is null when the file is binary or too large to preview. */
data class FileContent(val path: String, val sha: String, val text: String?, val size: Long)

data class CommitItem(val sha: String, val message: String, val author: String, val date: String)

data class Run(
    val id: Long,
    val name: String,
    val title: String,
    val status: String,
    val conclusion: String,
    val branch: String,
    val created: String,
    val url: String,
) {
    val inProgress: Boolean get() = status != "completed"
}

data class Workflow(val id: Long, val name: String, val path: String)

data class Step(val number: Int, val name: String, val status: String, val conclusion: String)

data class Job(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String,
    val steps: List<Step>,
)

data class ArtifactItem(
    val id: Long,
    val name: String,
    val size: Long,
    val expired: Boolean,
    val downloadUrl: String,
)

enum class StagedKind { FILE, ZIP, FOLDER }

data class Staged(val uri: Uri, val name: String, val size: Long, val kind: StagedKind)

data class PushResult(
    val commitSha: String,
    val files: Int,
    val skipped: List<String>,
    val branch: String = "",
    val prNumber: Int? = null,
)

// ---- issues, pull requests, notifications ---------------------------------

enum class ItemState { OPEN, CLOSED, MERGED, DRAFT, NOT_PLANNED }

data class Label(val name: String, val color: String)

data class WorkItem(
    val repo: String,
    val number: Int,
    val title: String,
    val isPr: Boolean,
    val state: ItemState,
    val author: String,
    val avatar: String,
    val comments: Int,
    val createdAt: String,
    val updatedAt: String,
    val labels: List<Label>,
    val assignees: List<String>,
    val body: String,
    val htmlUrl: String,
    val locked: Boolean,
)

data class Comment(
    val id: Long,
    val author: String,
    val avatar: String,
    val body: String,
    val createdAt: String,
    val association: String,
    val reactions: Map<String, Int> = emptyMap(),
)

data class WfInput(
    val name: String,
    val description: String,
    val default: String,
    val type: String,
    val options: List<String>,
    val required: Boolean,
)

data class BlameRange(val start: Int, val end: Int, val author: String, val message: String, val oid: String, val date: String)

data class TreeEntry(val path: String, val sha: String, val mode: String, val type: String)

data class Review(
    val id: Long,
    val author: String,
    val avatar: String,
    val state: String,
    val body: String,
    val submittedAt: String,
)

data class PullInfo(
    val headRef: String,
    val baseRef: String,
    val merged: Boolean,
    val mergeable: Boolean?,
    val mergeableState: String,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int,
    val commits: Int,
    val draft: Boolean,
    val headSha: String = "",
    val nodeId: String = "",
    val headRepo: String = "",
)

data class ItemDetail(
    val item: WorkItem,
    val comments: List<Comment>,
    val pull: PullInfo?,
    val reviews: List<Review>,
)

data class PrFile(
    val filename: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val patch: String,
)

data class Notification(
    val id: String,
    val unread: Boolean,
    val reason: String,
    val title: String,
    val type: String,
    val repo: String,
    val subjectUrl: String,
    val updatedAt: String,
) {
    /** Issue or pull request number taken from the subject URL, or null for other kinds. */
    val number: Int?
        get() = if (type == "Issue" || type == "PullRequest") subjectUrl.substringAfterLast('/').toIntOrNull() else null
}

// ---- people, search, gists --------------------------------------------------

data class UserBrief(val login: String, val avatar: String, val type: String)

data class UserProfile(
    val login: String,
    val name: String,
    val bio: String,
    val avatar: String,
    val followers: Int,
    val following: Int,
    val publicRepos: Int,
    val publicGists: Int,
    val company: String,
    val location: String,
    val blog: String,
    val createdAt: String,
)

data class CodeHit(val name: String, val path: String, val repo: String, val url: String)

data class ContribDay(val date: String, val count: Int, val level: Int)

data class Contrib(val total: Int, val weeks: List<List<ContribDay>>)

data class GistFile(val name: String, val size: Long, val language: String, val content: String)

data class Gist(
    val id: String,
    val description: String,
    val isPublic: Boolean,
    val updatedAt: String,
    val owner: String,
    val files: List<GistFile>,
    val htmlUrl: String,
)

// ---- releases, commits, insights, misc ---------------------------------------

data class ReleaseAsset(val id: Long, val name: String, val size: Long, val downloads: Int)

data class Release(
    val id: Long,
    val tag: String,
    val name: String,
    val body: String,
    val prerelease: Boolean,
    val draft: Boolean,
    val publishedAt: String,
    val author: String,
    val assets: List<ReleaseAsset>,
    val htmlUrl: String,
)

data class CommitDetail(
    val sha: String,
    val message: String,
    val author: String,
    val date: String,
    val additions: Int,
    val deletions: Int,
    val files: List<PrFile>,
)

data class Compare(val status: String, val ahead: Int, val behind: Int, val commits: List<CommitItem>, val files: List<PrFile>)

data class Tag(val name: String, val sha: String)

data class Variable(val name: String, val value: String)

data class Contributor(val login: String, val avatar: String, val commits: Int)

data class TrafficDay(val date: String, val count: Int, val uniques: Int)

data class Traffic(val views: List<TrafficDay>, val clones: List<TrafficDay>)

data class AlertItem(val kind: String, val title: String, val severity: String, val state: String, val createdAt: String)

data class CheckRun(val name: String, val status: String, val conclusion: String)

/** A workflow run found through its check suite, used to say which workflow file a notification is about. */
data class RunRef(val id: Long, val name: String, val path: String, val conclusion: String, val branch: String)

enum class CiOutcome { SUCCESS, FAILED, CANCELLED, OTHER }

/** What GitHub's CI notification titles say, e.g. "CI workflow run failed for main branch". */
data class CiInfo(val outcome: CiOutcome, val workflow: String, val branch: String)

fun parseCiTitle(title: String): CiInfo {
    val t = title.lowercase()
    val outcome = when {
        "fail" in t -> CiOutcome.FAILED
        "succe" in t -> CiOutcome.SUCCESS
        "cancel" in t -> CiOutcome.CANCELLED
        else -> CiOutcome.OTHER
    }
    val workflow = Regex("^(.*?)\\s+(?:workflow\\s+)?run\\b", RegexOption.IGNORE_CASE).find(title)?.groupValues?.get(1)?.trim().orEmpty()
    val branch = Regex("for\\s+(\\S+)\\s+branch", RegexOption.IGNORE_CASE).find(title)?.groupValues?.get(1).orEmpty()
    return CiInfo(outcome, workflow, branch)
}

/** True when this notification has not been updated for more than [days] days. 0 means never ignore. */
fun Notification.isOlderThan(days: Int): Boolean {
    if (days <= 0) return false
    val t = try {
        java.time.Instant.parse(updatedAt).toEpochMilli()
    } catch (e: Exception) {
        return false
    }
    return System.currentTimeMillis() - t > days * 86_400_000L
}
