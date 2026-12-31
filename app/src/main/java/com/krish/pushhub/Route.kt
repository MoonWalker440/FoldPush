package com.krish.pushhub

import android.net.Uri

enum class RepoTab(val label: String) {
    CODE("Code"),
    ISSUES("Issues"),
    PULLS("Pull requests"),
    COMMITS("Commits"),
    ACTIONS("Actions"),
    UPLOAD("Upload"),
}

enum class PeopleKind(val title: String) { STARGAZERS("Stargazers"), WATCHERS("Watchers"), FORKS("Forks") }

/** Screens that sit on top of the tab shell. The VM keeps them in a simple back stack. */
sealed interface Route {
    data class Repo(val fullName: String, val initialTab: RepoTab = RepoTab.CODE) : Route
    data class Item(val repo: String, val number: Int, val isPr: Boolean) : Route
    data class PrFiles(val repo: String, val number: Int) : Route
    data class NewIssue(val repo: String) : Route
    data class UserProfile(val login: String) : Route
    data class UserRepos(val login: String, val starred: Boolean) : Route
    data class RunDetail(val repo: String, val runId: Long) : Route
    data class JobLog(val repo: String, val jobId: Long, val name: String) : Route
    data class RepoPeople(val repo: String, val kind: PeopleKind) : Route
    data class Follows(val login: String, val followers: Boolean) : Route
    data class Releases(val repo: String) : Route
    data class CommitView(val repo: String, val sha: String) : Route
    data class CompareView(val repo: String, val base: String, val head: String) : Route
    data class FileHistory(val repo: String, val path: String, val branch: String) : Route
    data class Insights(val repo: String) : Route
    data class Security(val repo: String) : Route
    data class Variables(val repo: String) : Route
    data class Branches(val repo: String) : Route
    data class RepoSettings(val repo: String) : Route
    data class FindInRepo(val repo: String, val branch: String) : Route
    /** AI assistant. [repo] is the GitHub repository it should work on, if any. */
    data class Ai(val repo: String? = null, val prompt: String = "") : Route
    data object Bookmarks : Route
    data class Blame(val repo: String, val branch: String, val path: String) : Route
    data object GistList : Route
    data class GistView(val id: String) : Route
    data object NewGist : Route
    data object SettingsPage : Route
    data object AddAccount : Route
}

/** Turns a github.com link into the matching in-app screen, or null if the app can't show it. */
fun parseGitHubLink(raw: String): Route? {
    val uri = try {
        Uri.parse(raw.trim())
    } catch (e: Exception) {
        return null
    }
    val host = uri.host?.lowercase() ?: return null
    if (host != "github.com" && host != "www.github.com") return null
    val parts = uri.pathSegments.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    val first = parts[0]
    if (first in RESERVED) return null
    if (parts.size == 1) return Route.UserProfile(first)
    val repo = parts[1].removeSuffix(".git")
    val full = "$first/$repo"
    if (parts.size >= 4) {
        val n = parts[3].toIntOrNull()
        when (parts[2]) {
            "issues" -> if (n != null) return Route.Item(full, n, false)
            "pull" -> if (n != null) {
                return if (parts.size >= 5 && parts[4] == "files") Route.PrFiles(full, n) else Route.Item(full, n, true)
            }
            "commit" -> return Route.CommitView(full, parts[3])
            "actions" -> if (parts[3] == "runs" && parts.size >= 5) {
                parts[4].toLongOrNull()?.let { return Route.RunDetail(full, it) }
            }
        }
    }
    if (parts.size == 3) {
        when (parts[2]) {
            "issues" -> return Route.Repo(full, RepoTab.ISSUES)
            "pulls" -> return Route.Repo(full, RepoTab.PULLS)
            "actions" -> return Route.Repo(full, RepoTab.ACTIONS)
            "commits" -> return Route.Repo(full, RepoTab.COMMITS)
            "releases" -> return Route.Releases(full)
        }
    }
    return Route.Repo(full)
}

private val RESERVED = setOf(
    "settings", "notifications", "login", "logout", "signup", "explore", "marketplace", "topics",
    "trending", "sponsors", "orgs", "organizations", "features", "pricing", "about", "search",
    "issues", "pulls", "new", "codespaces", "collections", "events", "apps", "enterprise",
)
