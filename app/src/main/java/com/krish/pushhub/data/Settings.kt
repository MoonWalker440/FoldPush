package com.krish.pushhub.data

import android.content.Context

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class Palette(val label: String) {
    GITHUB("GitHub"),
    GREEN("FoldPush green"),
    DYNAMIC("Material You"),
}

enum class NavKind(val label: String) { BAR("Bottom bar"), DRAWER("Side drawer") }

enum class TextScale(val label: String, val factor: Float) {
    SMALL("Small", 0.9f),
    DEFAULT("Default", 1f),
    LARGE("Large", 1.15f),
    XLARGE("Extra large", 1.3f),
}

enum class TabId(val label: String) {
    INBOX("Inbox"),
    WORK("Work"),
    REPOS("Repos"),
    EXPLORE("Explore"),
    YOU("You"),
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val palette: Palette = Palette.GITHUB,
    val nav: NavKind = NavKind.BAR,
    val tabs: List<TabId> = TabId.values().toList(),
    val amoled: Boolean = false,
    val textScale: TextScale = TextScale.DEFAULT,
    val compact: Boolean = false,
    /** Notifications not updated for this many days are ignored. 0 = never ignore. */
    val ignoreOlderDays: Int = 0,
    val bgNotifications: Boolean = false,
    /** "owner/name" of the repository whose README is shown on your profile. Blank = your "login/login" repo. */
    val profileReadmeRepo: String = "",
    val pinned: Set<String> = emptySet(),
    val appLock: Boolean = false,
    /** "owner/name" whose releases are checked for FoldPush updates. */
    val updateRepo: String = "",
    /** Patterns skipped when pushing folders and ZIPs, one per line (name, folder/ or *.ext). */
    val pushExclude: String = "",
    /** Files shared into the app go straight to this repository's Upload tab when set. */
    val defaultRepo: String = "",
)

/** Plain (non-secret) preferences: theme, colours and the tab layout. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("pushhub_settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val saved = prefs.getString("tabs", null)
            ?.split(',')
            ?.mapNotNull { name -> TabId.values().firstOrNull { it.name == name } }
            ?.distinct()
            .orEmpty()
        val tabs = (if (saved.isEmpty()) TabId.values().toList() else saved).let {
            // "You" holds settings and accounts, so it can never be hidden.
            if (TabId.YOU in it) it else it + TabId.YOU
        }
        return Settings(
            theme = enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM),
            palette = enumOr(prefs.getString("palette", null), Palette.GITHUB),
            nav = enumOr(prefs.getString("nav", null), NavKind.BAR),
            tabs = tabs,
            amoled = prefs.getBoolean("amoled", false),
            textScale = enumOr(prefs.getString("textScale", null), TextScale.DEFAULT),
            compact = prefs.getBoolean("compact", false),
            ignoreOlderDays = prefs.getInt("ignoreOlderDays", 0),
            bgNotifications = prefs.getBoolean("bgNotifications", false),
            profileReadmeRepo = prefs.getString("profileReadmeRepo", "").orEmpty(),
            pinned = prefs.getString("pinned", "").orEmpty().split(',').filter { it.isNotBlank() }.toSet(),
            appLock = prefs.getBoolean("appLock", false),
            updateRepo = prefs.getString("updateRepo", "").orEmpty(),
            pushExclude = prefs.getString("pushExclude", "").orEmpty(),
            defaultRepo = prefs.getString("defaultRepo", "").orEmpty(),
        )
    }

    fun save(s: Settings) {
        prefs.edit()
            .putString("theme", s.theme.name)
            .putString("palette", s.palette.name)
            .putString("nav", s.nav.name)
            .putString("tabs", s.tabs.joinToString(",") { it.name })
            .putBoolean("amoled", s.amoled)
            .putString("textScale", s.textScale.name)
            .putBoolean("compact", s.compact)
            .putInt("ignoreOlderDays", s.ignoreOlderDays)
            .putBoolean("bgNotifications", s.bgNotifications)
            .putString("profileReadmeRepo", s.profileReadmeRepo.trim())
            .putString("pinned", s.pinned.joinToString(","))
            .putBoolean("appLock", s.appLock)
            .putString("updateRepo", s.updateRepo.trim())
            .putString("pushExclude", s.pushExclude)
            .putString("defaultRepo", s.defaultRepo.trim())
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback
}
