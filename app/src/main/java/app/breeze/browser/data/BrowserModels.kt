package app.breeze.browser.data

import androidx.compose.runtime.Immutable

enum class ToolbarStyle(val label: String, val description: String) {
    TOP(
        label = "Top Bar",
        description = "All controls anchored at the top"
    ),
    BOTTOM(
        label = "Bottom Bar",
        description = "All controls anchored at the bottom"
    ),
    BOTH(
        label = "Top + Bottom Split",
        description = "Search bar at top, navigation at bottom"
    )
}

@Immutable
data class BrowserProfile(
    val id: String,
    val label: String,
    val badge: String,
    val description: String,
    val accentHex: Long,
    val avatarId: String = "",
    val customDpPath: String = "",
    val isLocked: Boolean = false,
    val wallpaperPath: String = "",
    val wallpaperPreset: String = "none",
    val isDefault: Boolean = false
) {
    companion object {
        val PERSONAL = BrowserProfile(
            id = "personal",
            label = "Personal",
            badge = "P",
            description = "Everyday browsing, bookmarks & history",
            accentHex = 0xFF60A5FA,
            avatarId = "avatar_fox",
            wallpaperPreset = "none",
            isDefault = true
        )
        val WORK = BrowserProfile(
            id = "work",
            label = "Work",
            badge = "W",
            description = "Isolated tabs, sites & settings for work",
            accentHex = 0xFF34D399,
            avatarId = "avatar_astronaut",
            wallpaperPreset = "forest",
            isDefault = true
        )
        val STUDY = BrowserProfile(
            id = "study",
            label = "Study",
            badge = "S",
            description = "Focused research & distraction-free space",
            accentHex = 0xFFA78BFA,
            avatarId = "avatar_owl",
            wallpaperPreset = "lavender",
            isDefault = true
        )

        val GUEST = BrowserProfile(
            id = "breeze_guest_session",
            label = "Guest",
            badge = "G",
            description = "Temporary isolated session · cleared on exit",
            accentHex = 0xFF64748B,
            avatarId = "avatar_astronaut",
            wallpaperPreset = "none",
            isLocked = false,
            isDefault = false
        )

        val defaultProfiles: List<BrowserProfile> = listOf(PERSONAL)
    }

    val isGuest: Boolean
        get() = id == GUEST.id
}

@Immutable
data class ProfileAvatarOption(
    val id: String,
    val label: String
)

val DEFAULT_PROFILE_AVATARS: List<ProfileAvatarOption> = listOf(
    ProfileAvatarOption("avatar_fox", "Fox"),
    ProfileAvatarOption("avatar_cat", "Cat"),
    ProfileAvatarOption("avatar_owl", "Owl"),
    ProfileAvatarOption("avatar_astronaut", "Astro"),
    ProfileAvatarOption("avatar_robot", "Robot"),
    ProfileAvatarOption("avatar_mountain", "Peaks"),
    ProfileAvatarOption("avatar_coffee", "Coffee"),
    ProfileAvatarOption("avatar_leaf", "Leaf"),
    ProfileAvatarOption("avatar_camera", "Camera"),
    ProfileAvatarOption("avatar_music", "Music")
)

@Immutable
data class ProfileWallpaperPreset(
    val id: String,
    val label: String,
    val colors: List<Long>
)

val PROFILE_WALLPAPER_PRESETS: List<ProfileWallpaperPreset> = listOf(
    ProfileWallpaperPreset("none", "Default", emptyList()),
    ProfileWallpaperPreset("monochrome", "Monochrome B&W", listOf(0xFF121212, 0xFF2B2B2B, 0xFF0A0A0A)),
    ProfileWallpaperPreset("ocean", "Ocean", listOf(0xFF0F2942, 0xFF1D4E89, 0xFF0B192C)),
    ProfileWallpaperPreset("forest", "Forest", listOf(0xFF0B2E26, 0xFF166953, 0xFF0A1F1B)),
    ProfileWallpaperPreset("lavender", "Lavender", listOf(0xFF281B45, 0xFF563B8C, 0xFF1A1230)),
    ProfileWallpaperPreset("sunset", "Sunset", listOf(0xFF4A1D2F, 0xFF9E3A47, 0xFF2C1320)),
    ProfileWallpaperPreset("amber", "Amber", listOf(0xFF3E2712, 0xFF8C5319, 0xFF221509)),
    ProfileWallpaperPreset("aurora", "Aurora", listOf(0xFF0A2438, 0xFF125E66, 0xFF2E225B))
)

val PROFILE_ACCENT_COLORS: List<Long> = listOf(
    0xFF60A5FA,
    0xFF34D399,
    0xFFA78BFA,
    0xFFFB7185,
    0xFFFBBF24,
    0xFF38BDF8,
    0xFFF97316,
    0xFF4ADE80
)

enum class SearchEngine(
    val label: String,
    val badge: String,
    val searchUrlTemplate: String,
    val homeUrl: String
) {
    GOOGLE(
        label = "Google",
        badge = "G",
        searchUrlTemplate = "https://www.google.com/search?q=%s",
        homeUrl = "https://www.google.com"
    ),
    BING(
        label = "Bing",
        badge = "Bi",
        searchUrlTemplate = "https://www.bing.com/search?q=%s",
        homeUrl = "https://www.bing.com"
    ),
    BRAVE(
        label = "Brave",
        badge = "Br",
        searchUrlTemplate = "https://search.brave.com/search?q=%s",
        homeUrl = "https://search.brave.com"
    ),
    STARTPAGE(
        label = "Startpage",
        badge = "Sp",
        searchUrlTemplate = "https://www.startpage.com/sp/search?query=%s",
        homeUrl = "https://www.startpage.com"
    ),
    DUCKDUCKGO(
        label = "DuckDuckGo",
        badge = "D",
        searchUrlTemplate = "https://duckduckgo.com/?q=%s",
        homeUrl = "https://duckduckgo.com"
    ),
    SEARXNG(
        label = "SearXNG",
        badge = "Sx",
        searchUrlTemplate = "https://searx.be/search?q=%s",
        homeUrl = "https://searx.be"
    ),
    BRAVE_SEARCH(
        label = "Brave Search",
        badge = "BS",
        searchUrlTemplate = "https://search.brave.com/search?q=%s",
        homeUrl = "https://search.brave.com"
    ),
    MOJEEK(
        label = "Mojeek",
        badge = "Mj",
        searchUrlTemplate = "https://www.mojeek.com/search?q=%s",
        homeUrl = "https://www.mojeek.com"
    ),
    YACY(
        label = "YaCy",
        badge = "Yc",
        searchUrlTemplate = "https://yacy.searchlab.eu/yacysearch.html?query=%s",
        homeUrl = "https://yacy.searchlab.eu"
    ),
    METAGER(
        label = "MetaGer",
        badge = "MG",
        searchUrlTemplate = "https://metager.org/meta/meta.ger3?eingabe=%s",
        homeUrl = "https://metager.org"
    ),
    QWANT(
        label = "Qwant",
        badge = "Qw",
        searchUrlTemplate = "https://www.qwant.com/?q=%s",
        homeUrl = "https://www.qwant.com"
    ),
    KAGI(
        label = "Kagi",
        badge = "Kg",
        searchUrlTemplate = "https://kagi.com/search?q=%s",
        homeUrl = "https://kagi.com"
    ),
    SWISSCOWS(
        label = "Swisscows",
        badge = "Sc",
        searchUrlTemplate = "https://swisscows.com/en/web?query=%s",
        homeUrl = "https://swisscows.com"
    ),
    ECOSIA(
        label = "Ecosia",
        badge = "E",
        searchUrlTemplate = "https://www.ecosia.org/search?q=%s",
        homeUrl = "https://www.ecosia.org"
    ),
    CUSTOM(
        label = "Custom",
        badge = "C",
        searchUrlTemplate = "",
        homeUrl = ""
    )
}

enum class SearchBarDisplayMode(val label: String, val description: String) {
    WEBSITE_NAME("Website Name", "Show the page title or site name"),
    WEBSITE_LINK("Website Link", "Show the website URL / domain")
}

enum class UserAgentMode(val label: String, val description: String) {
    MOBILE("Default Mobile", "Standard Android WebView mobile user agent"),
    DESKTOP("Desktop", "Request desktop version of websites"),
    CUSTOM("Custom", "Use a custom User-Agent string")
}

enum class BrowserShortcutAction(val id: String, val label: String, val defaultCombo: String) {
    ADDRESS_BAR("address_bar", "Focus address bar", "Ctrl+L"),
    NEW_TAB("new_tab", "New tab", "Ctrl+T"),
    NEW_INCOGNITO("new_incognito", "New incognito tab", "Ctrl+Shift+N"),
    CLOSE_TAB("close_tab", "Close tab", "Ctrl+W"),
    RELOAD("reload", "Reload page", "Ctrl+R"),
    FIND_IN_PAGE("find", "Find in page", "Ctrl+F"),
    HISTORY("history", "Open history", "Ctrl+H"),
    BOOKMARK("bookmark", "Bookmark page", "Ctrl+D"),
    BACK("back", "Go back", "Alt+Left"),
    FORWARD("forward", "Go forward", "Alt+Right")
}

val TOOLBAR_LONG_PRESS_OPTIONS: List<String> = listOf(
    "Tab manager",
    "New tab",
    "New incognito tab",
    "Reload page",
    "Copy link",
    "Share page",
    "Translate page",
    "Video player",
    "None"
)

enum class ToolbarIconId(val id: String, val label: String) {
    HOME("home", "Homepage"),
    GRABBER("grabber", "Media grabber"),
    DOWNLOADS("downloads", "Downloads"),
    TABS("tabs", "Tabs"),
    NEW_TAB("new_tab", "New tab"),
    MENU("menu", "More menu"),
    SAVE("save", "Save page"),
    FAVORITE("favorite", "Favorites"),
    HISTORY("history", "History"),
    RELOAD("reload", "Reload"),
    SECURITY("security", "Security"),
    BACK("back", "Back"),
    FORWARD("forward", "Forward")
}

enum class ToolbarQuickShortcut(val id: String, val label: String) {
    RELOAD_TAB("reload_tab", "Reload Tab"),
    NEW_INCOGNITO_TAB("new_incognito_tab", "New Incognito Tab"),
    NEW_TAB("new_tab", "New Tab"),
    OPEN_SETTINGS("open_settings", "Open Settings"),
    NIGHT_MODE("night_mode", "Night Mode"),
    COPY_CURRENT_LINK("copy_current_link", "Copy Current Link"),
    TRANSLATE_PAGE("translate_page", "Translate Page"),
    BLOCK_ELEMENTS("block_elements", "Block Elements"),
    GRABBER("grabber", "Grabber"),
    NONE("none", "None")
}

fun defaultToolbarLongPressShortcuts(): Map<ToolbarIconId, ToolbarQuickShortcut> =
    ToolbarIconId.entries.associateWith { ToolbarQuickShortcut.NONE }

fun resolveToolbarLongPressShortcut(
    assignments: Map<ToolbarIconId, ToolbarQuickShortcut>,
    icon: ToolbarIconId
): ToolbarQuickShortcut = assignments[icon] ?: ToolbarQuickShortcut.NONE

fun assignToolbarLongPressShortcut(
    assignments: Map<ToolbarIconId, ToolbarQuickShortcut>,
    icon: ToolbarIconId,
    shortcut: ToolbarQuickShortcut
): Map<ToolbarIconId, ToolbarQuickShortcut> {
    val updated = LinkedHashMap<ToolbarIconId, ToolbarQuickShortcut>(ToolbarIconId.entries.size)
    ToolbarIconId.entries.forEach { entry ->
        updated[entry] = if (entry == icon) shortcut else (assignments[entry] ?: ToolbarQuickShortcut.NONE)
    }
    return updated
}

fun serializeToolbarLongPressShortcuts(
    assignments: Map<ToolbarIconId, ToolbarQuickShortcut>
): Map<String, String> = buildMap {
    ToolbarIconId.entries.forEach { icon ->
        val shortcut = resolveToolbarLongPressShortcut(assignments, icon)
        put(icon.id, shortcut.id)
    }
}

fun deserializeToolbarLongPressShortcuts(
    raw: Map<String, String>
): Map<ToolbarIconId, ToolbarQuickShortcut> = ToolbarIconId.entries.associateWith { icon ->
    val shortcutId = raw[icon.id]
    ToolbarQuickShortcut.entries.firstOrNull { it.id == shortcutId } ?: ToolbarQuickShortcut.NONE
}

val TRANSLATE_LANGUAGES: List<Pair<String, String>> = listOf(
    "en" to "English",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "hi" to "Hindi",
    "ja" to "Japanese",
    "zh" to "Chinese",
    "ar" to "Arabic",
    "pt" to "Portuguese",
    "ru" to "Russian"
)

enum class ThemeMode(val label: String, val description: String) {
    SYSTEM("System default", "Follow device appearance"),
    LIGHT("Light", "Clean pure white (#FFFFFF)"),
    DARK("Dark", "Material dark gray surface"),
    AMOLED("AMOLED Black", "Pure pitch black (#000000)");

    fun nextThemeMode(): ThemeMode = when (this) {
        DARK -> LIGHT
        LIGHT -> AMOLED
        AMOLED -> SYSTEM
        SYSTEM -> DARK
    }

    val toastLabel: String
        get() = when (this) {
            DARK -> "Dark Mode"
            LIGHT -> "Light Mode"
            AMOLED -> "AMOLED Mode"
            SYSTEM -> "System Default"
        }

    val shortBadgeLabel: String
        get() = when (this) {
            DARK -> "Dark"
            LIGHT -> "Light"
            AMOLED -> "AMOLED"
            SYSTEM -> "System"
        }
}

enum class MaterialColorPalette(
    val label: String,
    val primaryDark: Long,
    val containerDark: Long,
    val surfaceDark: Long,
    val primaryLight: Long,
    val containerLight: Long,
    val surfaceLight: Long
) {
    LAVENDER("Lavender", 0xFF9EA4E8, 0xFF282A3D, 0xFF1B1B24, 0xFF4B63B8, 0xFFE4E8FA, 0xFFF6F7FD),
    OCEAN("Ocean", 0xFF7EC8FF, 0xFF17344A, 0xFF111A24, 0xFF0061A4, 0xFFD6EBFF, 0xFFF3F9FF),
    MINT("Mint", 0xFF6EE0B4, 0xFF14382D, 0xFF111D1A, 0xFF0D6F52, 0xFFD1F3E6, 0xFFF2FBF7),
    PEACH("Peach", 0xFFFFB593, 0xFF3F261C, 0xFF1F1613, 0xFF9E4520, 0xFFFFE4D8, 0xFFFFF7F3),
    ROSE("Rose", 0xFFFFAED2, 0xFF412134, 0xFF1E141A, 0xFF9C3466, 0xFFFFE0EF, 0xFFFFF5FA),
    CUSTOM("Custom", 0xFFC5A5FF, 0xFF33264D, 0xFF1A1524, 0xFF6750A4, 0xFFECE3FF, 0xFFFAF6FF)
}

enum class ActivePanel {
    NONE,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    SAVED_PAGES,
    SETTINGS,
    ABOUT
}

/**
 * Exact 14-item Settings structure requested by the user.
 */
enum class SettingsSection(val title: String, val subtitle: String) {
    PROFILES("Profiles", "Manage profile, profile theme, isolation, DP & more"),
    GENERAL("General", "Theme, language, translate & playback"),
    SEARCH("Search settings", "Search engine, homepage & incognito"),
    CUSTOMIZATION("Customization", "Dynamic colour, palettes, font & menus"),
    AD_BLOCKING("Ad blocking", "Built-in filters, lists & rules"),
    PASSWORDS("Password manager", "Saved logins & autofill entries"),
    DOWNLOADS("Downloads", "Parallel parts, speed limit, schedule & grabber"),
    PRIVACY("Privacy / Security", "HTTPS, DNS, app lock & autofill"),
    SITE_SETTINGS("Site settings", "All sites, permissions & cleanup"),
    BACKUP("Backup / Restore", "Export or import portable JSON"),
    DATA_SAVER("Data saver", "Reduce media, fonts & background data"),
    GESTURES("Gestures", "Swipes, toolbar holds & shortcuts"),
    ADVANCED("Advanced", "Zoom, debugging, SSL & user scripts"),
    ABOUT("About", "Updates, support, community & version")
}

enum class DuplicatePolicy(val label: String) {
    ALWAYS_ASK("Always ask"),
    OVERWRITE("Overwrite"),
    ADD_DUPLICATE("Add duplicate")
}

enum class GrabberSortOrder(val label: String) {
    QUALITY("Quality"),
    SIZE("File Size")
}

enum class GrabberCategory(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    AUDIO("Audio"),
    IMAGES("Images"),
    FILE("File"),
    DOCUMENTS("Documents")
}

enum class TabViewMode {
    GRID,
    LIST
}

enum class DownloadsViewMode {
    LIST,
    GRID
}

enum class DownloadCategory(val label: String, val shortLabel: String, val accentHex: Long, val bgAlpha: Float = 0.18f) {
    ALL("All", "ALL", 0xFF60A5FA),
    VIDEO("Videos", "VID", 0xFF3B82F6),
    AUDIO("Audio", "AUD", 0xFFA855F7),
    APP("Apps", "APK", 0xFF22C55E),
    ARCHIVE("Archives", "ZIP", 0xFFF59E0B),
    IMAGE("Images", "IMG", 0xFFEC4899),
    DOC("Documents", "DOC", 0xFFEF4444);

    companion object {
        fun detect(fileName: String, mimeType: String): DownloadCategory {
            val n = fileName.lowercase()
            val m = mimeType.lowercase()
            return when {
                m.startsWith("video/") || Regex("""\.(mp4|mkv|webm|mov|avi|flv|m4v|m3u8|ts)$""").containsMatchIn(n) -> VIDEO
                m.startsWith("audio/") || Regex("""\.(mp3|flac|wav|ogg|m4a|aac|opus)$""").containsMatchIn(n) -> AUDIO
                m.contains("android.package-archive") || Regex("""\.(apk|xapk|apks|ipa|exe|dmg|msi)$""").containsMatchIn(n) -> APP
                m.contains("zip") || m.contains("tar") || m.contains("rar") || Regex("""\.(zip|rar|7z|tar|gz|bz2|xz|iso)$""").containsMatchIn(n) -> ARCHIVE
                m.startsWith("image/") || Regex("""\.(jpg|jpeg|png|webp|gif|svg|bmp|heic|avif)$""").containsMatchIn(n) -> IMAGE
                else -> DOC
            }
        }
    }
}

@Immutable
data class DownloadSettingsState(
    val parallelParts: Int = 8,
    val maxConcurrent: Int = 3,
    val retryCount: Int = 3,
    val retryIntervalSec: Int = 5,
    val duplicatePolicy: DuplicatePolicy = DuplicatePolicy.ALWAYS_ASK,
    val defaultScheduleHHMM: String = "02:00",
    val speedLimitKBps: Int = 0, // 0 = infinite
    val wifiOnly: Boolean = false,
    val autoResumeOnReconnect: Boolean = true,
    val downloadPath: String = "/storage/emulated/0/Download",
    val downloadTreeUri: String = "",
    val showProgressNotification: Boolean = true,
    val showLiveSpeedAndEta: Boolean = true,
    val completeSoundEnabled: Boolean = true,
    val grabberDisableImages: Boolean = true,
    val grabberDisableFiles: Boolean = true,
    val grabberDisableAudio: Boolean = true,
    val grabberDisableDocuments: Boolean = true,
    val grabberSortOrder: GrabberSortOrder = GrabberSortOrder.QUALITY,
    val grabberAutoScanOnOpen: Boolean = true,
    val grabberAutoShowSnifferBadge: Boolean = true
)

@Immutable
data class ExtraSettingsState(
    val language: String = "English",
    val translateTargetLang: String = "en",
    val fullPageTranslateEnabled: Boolean = true,
    val selectedTextTranslateEnabled: Boolean = true,
    val userAgentMode: UserAgentMode = UserAgentMode.MOBILE,
    val customUserAgent: String = "",
    val backgroundPlayback: Boolean = true,
    val videoAutoPlay: Boolean = true,
    val videoLooping: Boolean = false,
    val videoMutedByDefault: Boolean = false,
    val videoShowControls: Boolean = true,
    val videoPlaybackSpeed: Float = 1.0f,
    val videoKeepScreenOn: Boolean = true,
    val builtInVideoPlayerForWebsites: Boolean = true,
    val preferredSubtitleLanguage: String = "en",
    val autoSelectSubtitles: Boolean = true,
    val searchBarDisplayMode: SearchBarDisplayMode = SearchBarDisplayMode.WEBSITE_LINK,
    val customSearchName: String = "",
    val customSearchUrlTemplate: String = "",
    val customHomepage: String = "",
    val defaultIncognito: Boolean = false,
    val showClearAllInTabPill: Boolean = true,
    val tabPillIconsOnly: Boolean = true,
    val systemFontScale: Int = 100,
    val dnsProvider: String = "System default",
    val appLockEnabled: Boolean = false,
    val incognitoKeyboardPrivacy: Boolean = true,
    val searchSuggestionsEnabled: Boolean = true,
    val recentHistorySuggestionsEnabled: Boolean = true,
    val autofillEnabled: Boolean = true,
    val autofillRequireBiometric: Boolean = true,
    val autofillSuggestionsEnabled: Boolean = true,
    val dataSaverEnabled: Boolean = false,
    val reduceMedia: Boolean = false,
    val blockVideo: Boolean = false,
    val disableAutoplay: Boolean = false,
    val blockWebFonts: Boolean = false,
    val reduceBackgroundData: Boolean = false,
    val volumeKeysScroll: Boolean = false,
    val edgeSwipeBackForward: Boolean = false,
    val swipeToSwitchTabs: Boolean = true,
    val searchBarSwipeAction: SearchBarSwipeAction = SearchBarSwipeAction.SWITCH_TAB,
    val swipeDownToSearchHome: Boolean = true,
    val searchEnginePillEnabled: Boolean = true,
    val searchEnginePillOrder: List<SearchEngine> = defaultSearchPillEngines(),
    val longPressToolbarAction: String = "Tab manager",
    val toolbarLongPressShortcuts: Map<ToolbarIconId, ToolbarQuickShortcut> = defaultToolbarLongPressShortcuts(),
    val keyboardShortcuts: Map<String, String> = defaultKeyboardShortcuts(),
    val webDebuggingEnabled: Boolean = false,
    val warnSslErrors: Boolean = true,
    val soundSettings: SoundSettingsState = SoundSettingsState()
)

@Immutable
data class SoundSettingsState(
    val homeSwipeSearchSound: Boolean = false,
    val downloadCompleteSound: Boolean = true,
    val downloadStartSound: Boolean = true,
    val pageSwipeRefreshSound: Boolean = true,
    val tabCloseSound: Boolean = true,
    val tabSwipeSound: Boolean = true,
    val tapSound: Boolean = false
)

fun defaultSearchPillEngines(): List<SearchEngine> = listOf(
    SearchEngine.BRAVE,
    SearchEngine.GOOGLE,
    SearchEngine.DUCKDUCKGO,
    SearchEngine.BING,
    SearchEngine.STARTPAGE,
    SearchEngine.ECOSIA
)

enum class SearchBarSwipeAction(val label: String, val description: String) {
    SWITCH_TAB("Switch Tab", "Swipe left or right on the search bar to switch tabs"),
    BACK_FORWARD("Go to Back and Next Page", "Swipe right for Back and swipe left for Next page")
}

fun defaultKeyboardShortcuts(): Map<String, String> =
    BrowserShortcutAction.entries.associate { it.id to it.defaultCombo }

@Immutable
data class SavedCredential(
    val id: String,
    val host: String,
    val username: String,
    val password: String,
    val updatedAtMs: Long
)

@Immutable
data class PasswordSaveRequest(
    val host: String,
    val username: String,
    val password: String
)

@Immutable
data class VideoPlaybackSession(
    val title: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val startPositionMs: Long = 0L,
    val initialDurationMs: Long = -1L,
    val qualityCandidates: List<MediaItem> = emptyList(),
    val fromWebsiteFullscreen: Boolean = false
)

@Immutable
data class UserScriptEntry(
    val id: String,
    val name: String,
    val matchPattern: String,
    val jsCode: String,
    val enabled: Boolean
)

@Immutable
data class TabGroupColor(val name: String, val hex: Long)

val TAB_GROUP_COLORS: List<TabGroupColor> = listOf(
    TabGroupColor("Slate Blue", 0xFF60A5FA),
    TabGroupColor("Muted Cyan", 0xFF22D3EE),
    TabGroupColor("Sage Green", 0xFF34D399),
    TabGroupColor("Warm Sand", 0xFFFBBF24),
    TabGroupColor("Soft Rose", 0xFFFB7185),
    TabGroupColor("Dusty Violet", 0xFFA78BFA)
)

@Immutable
data class TabGroup(
    val id: String,
    val name: String,
    val colorHex: Long,
    val incognito: Boolean,
    val collapsed: Boolean = false
)

@Immutable
data class ArchivedTabEntry(
    val id: String,
    val title: String,
    val url: String,
    val isIncognito: Boolean,
    val isDesktopMode: Boolean,
    val archivedAtMs: Long
)

@Immutable
data class ArchivedTabGroup(
    val id: String,
    val name: String,
    val colorHex: Long,
    val incognito: Boolean,
    val tabs: List<ArchivedTabEntry>,
    val archivedAtMs: Long
)

enum class TabProvenance {
    HOME,
    USER_ENTERED,
    CONTEXT_MENU_TAB,
    POPUP_WINDOW
}

@Immutable
data class BrowserTab(
    val id: Long,
    val title: String = "New tab",
    val url: String = "",
    val isIncognito: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val desktopMode: Boolean = false,
    val pinned: Boolean = false,
    val isLocked: Boolean = false,
    val groupId: String? = null,
    val parentTabId: Long? = null,
    val provenance: TabProvenance = if (url.isBlank()) TabProvenance.HOME else TabProvenance.USER_ENTERED,
    val openerTabId: Long? = null,
    val originSourceUrl: String = "",
    val isUserGestureInitiated: Boolean = true,
    val popupCreatedAtMs: Long = 0L,
    val returnToOpenerOnClose: Boolean = false
) {
    val isHome: Boolean get() = url.isBlank()
    val isPopupChild: Boolean get() = provenance == TabProvenance.POPUP_WINDOW
}

@Immutable
data class FavoriteSite(
    val id: Long,
    val title: String,
    val url: String
)

@Immutable
data class BookmarkItem(
    val id: Long,
    val title: String,
    val url: String,
    val createdAt: Long
)

@Immutable
data class HistoryItem(
    val id: Long,
    val title: String,
    val url: String,
    val visitedAt: Long
)

enum class ResumeSupportState(val label: String, val compactLabel: String) {
    SUPPORTED("Resume Supported", "Resumable"),
    UNSUPPORTED("No Resume Supported", "No Resume"),
    UNKNOWN("Resume Unknown", "Unknown")
}

@Immutable
data class DownloadItem(
    val id: Long,
    val fileName: String,
    val url: String,
    val systemDownloadId: Long = -1L,
    val createdAt: Long,
    val mimeType: String = "",
    val status: String = STATUS_DOWNLOADING,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val filePath: String = "/storage/emulated/0/Download",
    val scheduledAtMs: Long = 0L,
    val scheduleTime: String = "",
    val partsProgress: List<Float> = emptyList(),
    val resumable: Boolean = true,
    val resumeState: ResumeSupportState = if (resumable) ResumeSupportState.UNKNOWN else ResumeSupportState.UNSUPPORTED,
    val customParts: Int = 8,
    val activeParts: Int = 0,
    val retryLimit: Int = 3,
    val speedLimitKBps: Int = 0,
    val fileExt: String = "",
    val referer: String = "",
    val etag: String = "",
    val lastModified: String = "",
    val lastError: String = "",
    val tempFilePath: String = ""
) {
    val effectiveResumeState: ResumeSupportState
        get() = resumeState

    val isScheduled: Boolean
        get() = status.startsWith(STATUS_SCHEDULED) || (status == STATUS_QUEUED && scheduledAtMs > 0L)

    val isCompleted: Boolean
        get() = status == STATUS_COMPLETED

    val isRunning: Boolean
        get() = status == STATUS_DOWNLOADING || status == STATUS_QUEUED

    val isActiveTabEntry: Boolean
        get() = !isCompleted && !isScheduled && status != STATUS_CANCELLED

    val displayName: String
        get() {
            val cleanBase = fileName.trim().ifBlank { "download" }
            val cleanExt = fileExt.trim().removePrefix(".").lowercase()
            return if (cleanExt.isNotBlank() && !cleanBase.lowercase().endsWith(".$cleanExt")) {
                "$cleanBase.$cleanExt"
            } else {
                cleanBase
            }
        }

    val category: DownloadCategory
        get() = DownloadCategory.detect(displayName, mimeType)

    companion object {
        const val STATUS_DOWNLOADING = "Downloading"
        const val STATUS_PAUSED = "Paused"
        const val STATUS_QUEUED = "Queued"
        const val STATUS_SCHEDULED = "Scheduled"
        const val STATUS_COMPLETED = "Completed"
        const val STATUS_FAILED = "Failed"
        const val STATUS_CANCELLED = "Cancelled"
    }
}

@Immutable
data class NewDownloadDraft(
    val url: String = "",
    val fileName: String = "",
    val fileExt: String = "",
    val estBytes: Long = 0L,
    val mimeType: String = "",
    val referer: String = "",
    val userAgent: String = "",
    val cookies: String = "",
    val profileId: String = "personal",
    val isIncognito: Boolean = false
)

@Immutable
data class MediaItem(
    val url: String,
    val type: String,
    val label: String,
    val extension: String = "",
    val sizeBytes: Long = 0L,
    val qualityRank: Int = 0,
    val category: GrabberCategory = GrabberCategory.FILE
)

@Immutable
data class SavedPageItem(
    val id: Long,
    val title: String,
    val url: String,
    val filePath: String,
    val sizeBytes: Long,
    val savedAtMs: Long
)

@Immutable
data class ReaderArticle(
    val title: String,
    val byline: String,
    val host: String,
    val paragraphs: List<String>
)

@Immutable
data class SiteConfig(
    val host: String,
    val javascriptEnabled: Boolean? = null,
    val adBlockEnabled: Boolean? = null,
    val popupsAllowed: Boolean? = null,
    val soundAllowed: Boolean? = null,
    val autoDownloadsAllowed: Boolean? = null,
    val desktopSite: Boolean? = null,
    val thirdPartyCookiesAllowed: Boolean? = null,
    val externalAppsAllowed: Boolean? = null,
    val nightModeEnabled: Boolean? = null,
    val lastVisitedMs: Long = 0L
)

@Immutable
data class BlockedElementRule(
    val id: String,
    val host: String,
    val cssSelector: String,
    val createdAtMs: Long
)

enum class SecurityIconStatus {
    NEUTRAL,
    SECURE,
    WARNING,
    INSECURE
}

fun resolveSecurityIconStatus(
    isHome: Boolean,
    isHttps: Boolean,
    mixedContentCount: Int,
    mixedContentBlockedCount: Int,
    sslWarningCount: Int,
    isProtectionActive: Boolean
): SecurityIconStatus = when {
    isHome -> SecurityIconStatus.NEUTRAL
    !isHttps || sslWarningCount > 0 -> SecurityIconStatus.INSECURE
    mixedContentCount > 0 || mixedContentBlockedCount > 0 || !isProtectionActive -> SecurityIconStatus.WARNING
    else -> SecurityIconStatus.SECURE
}

@Immutable
data class PickedElementBox(
    val selector: String,
    val tagName: String,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

@Immutable
data class ElementPickerState(
    val selector: String = "",
    val tagName: String = "",
    val depthIndex: Int = 0,
    val maxDepth: Int = 0,
    val left: Float = 0f,
    val top: Float = 0f,
    val width: Float = 0f,
    val height: Float = 0f,
    val isPreviewHidden: Boolean = false,
    val selectedElements: List<PickedElementBox> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false
) {
    val selectedCount: Int
        get() = if (selectedElements.isNotEmpty()) selectedElements.size else if (selector.isNotBlank()) 1 else 0

    val selectedSelectors: List<String>
        get() = if (selectedElements.isNotEmpty()) {
            selectedElements.map { it.selector }.filter { it.isNotBlank() }.distinct()
        } else if (selector.isNotBlank()) {
            listOf(selector)
        } else {
            emptyList()
        }

    val displayBoxes: List<PickedElementBox>
        get() = if (selectedElements.isNotEmpty()) {
            selectedElements
        } else if (selector.isNotBlank()) {
            listOf(PickedElementBox(selector, tagName, left, top, width, height))
        } else {
            emptyList()
        }
}

fun mergeUniqueBlockedElementRules(
    existingRules: List<BlockedElementRule>,
    host: String,
    selectors: List<String>,
    nowMs: Long,
    idProvider: () -> String
): Pair<List<BlockedElementRule>, Int> {
    val cleanHost = host.trim().lowercase()
    if (cleanHost.isEmpty()) return existingRules to 0
    val existingForHost = existingRules
        .filter { it.host.equals(cleanHost, ignoreCase = true) }
        .map { it.cssSelector.trim() }
        .toMutableSet()
    val toPrepend = mutableListOf<BlockedElementRule>()
    selectors.forEach { raw ->
        val sel = raw.trim()
        if (sel.isNotEmpty() && existingForHost.add(sel)) {
            toPrepend.add(
                BlockedElementRule(
                    id = idProvider(),
                    host = cleanHost,
                    cssSelector = sel,
                    createdAtMs = nowMs
                )
            )
        }
    }
    return if (toPrepend.isEmpty()) {
        existingRules to 0
    } else {
        (toPrepend.asReversed() + existingRules) to toPrepend.size
    }
}

enum class TabSwitcherStyle(val label: String, val description: String) {
    CLASSIC("Classic", "Legacy tab grid"),
    RECENT_STYLE("Recent Style UI", "Full-card preview carousel with swipe up to close")
}

enum class CustomizationSubSection(val title: String, val subtitle: String) {
    HOME_PAGE("Home Page Setting", "App icon/name, Mic & Lens, shortcuts, favorites & activity"),
    TABS("Tabs", "Recent Style card gestures, group filters & tips"),
    CONTEXT_MENU("Context Menu Setting", "Toggle long-press options on links, images & elements"),
    SIDE_WINDOW("Side Window Setting", "Show/hide menu options & customize 8 shortcut slots"),
    TOOLBAR("Toolbar Setting", "Top/Bottom/Split layout, auto-hide on scroll & tab bar"),
    SOUND("Sound", "Swipe, refresh, tab, download & tap sound effects")
}

enum class PasswordSubSection(val title: String, val subtitle: String) {
    ALL_PASSWORDS("All Passwords", "View, search, edit and manage saved logins"),
    PASSWORD_SETTINGS("Password Settings", "Autofill behavior, Android service & CSV backup")
}

enum class TileLayoutStyle(val label: String) {
    PILL("Pill Shape"),
    ROUND("Round Shape"),
    SQUIRCLE("Squircle"),
    COLORED("Colored"),
    NONE("No layout"),
    HIDDEN("Hide shortcuts")
}

enum class HomeShortcutId(val label: String) {
    DOWNLOADS("Downloads"),
    VIDEO_PLAYER("Video Player"),
    SETTINGS("Settings"),
    BOOKMARKS("Bookmarks"),
    HISTORY("History"),
    INCOGNITO("Incognito"),
    SAVED_PAGES("Saved Pages"),
    AD_BLOCKER("Ad Blocker"),
    NEW_TAB("New Tab")
}

enum class FavoriteIconStyle(val label: String) {
    GENERIC_TEXT("Generic Icon Text"),
    WEBSITE_ICON("Website Icon")
}

@Immutable
data class HomeCustomizationState(
    val hideAppIcon: Boolean = false,
    val hideAppName: Boolean = false,
    val hideSearchBar: Boolean = false,
    val hideFavorites: Boolean = false,
    val showDateTime: Boolean = true,
    val showMicIcon: Boolean = false,
    val showLensIcon: Boolean = false,
    val enabledShortcuts: List<HomeShortcutId> = listOf(
        HomeShortcutId.DOWNLOADS,
        HomeShortcutId.SETTINGS,
        HomeShortcutId.INCOGNITO,
        HomeShortcutId.VIDEO_PLAYER,
        HomeShortcutId.BOOKMARKS
    ),
    val shortcutsLayout: TileLayoutStyle = TileLayoutStyle.PILL,
    val shortcutsColored: Boolean = true,
    val favoritesLayout: TileLayoutStyle = TileLayoutStyle.ROUND,
    val favoritesColored: Boolean = false,
    val favoriteIconStyle: FavoriteIconStyle = FavoriteIconStyle.GENERIC_TEXT,
    val showRecentActivity: Boolean = false,
    val showThemeAndEditPill: Boolean = true
)

enum class ContextMenuOption(val label: String) {
    OPEN_IN_NEW_TAB_GROUP("Open in new tab group"),
    OPEN_IN_BACKGROUND("Open in new tab in background"),
    OPEN_IN_INCOGNITO("Open in incognito mode"),
    BLOCK_ELEMENTS("Block elements"),
    DOWNLOAD_IMAGE("Download image"),
    SAVE_IMAGE("Save image"),
    SAVE_PAGE("Save page"),
    SHARE_LINK("Share link"),
    COPY_LINK_TEXT("Copy link text"),
    COPY_LINK_ADDRESS("Copy link address"),
    OPEN_IN_NEW_TAB("Open in new tab"),
    PREVIEW_PAGE("Preview page")
}

enum class SideWindowOption(val label: String, val isToggleOption: Boolean) {
    // Ring-toggle options (grouped together directly under shortcuts)
    AD_BLOCKER("Ad blocker", isToggleOption = true),
    DESKTOP_MODE("Desktop / Mobile mode", isToggleOption = true),
    DARK_LIGHT_MODE("Dark / Light mode", isToggleOption = true),
    NIGHT_MODE("Night mode", isToggleOption = true),
    FULL_SCREEN("Full screen", isToggleOption = true),
    READER_MODE("Reader mode", isToggleOption = true),
    BUILT_IN_VIDEO_PLAYER("Built-in video player", isToggleOption = true),
    DATA_SAVER("Data saver", isToggleOption = true),
    BLOCK_SITE_OPENING("Block this site from opening", isToggleOption = true),
    DISABLE_DATA_SAVER_SITE("Disable data saver for this site", isToggleOption = true),
    TRANSLATE_PAGE("Translate page", isToggleOption = true),
    SPLIT_SCREEN("Split screen", isToggleOption = true),

    // Standard action options (grouped cleanly below toggles)
    LONG_SCREENSHOT("Long screenshot", isToggleOption = false),
    FIND_IN_PAGE("Find in page", isToggleOption = false),
    BOOKMARKS("Bookmarks", isToggleOption = false),
    CREATE_FAVORITE("Create favorite", isToggleOption = false),
    TEXT_SIZE("Text size", isToggleOption = false),
    ORIENTATION("Orientation", isToggleOption = false),
    SHARE("Share", isToggleOption = false),
    BLOCK_ELEMENTS("Block elements", isToggleOption = false),
    INSTALL_AS_APP("Install as app", isToggleOption = false),
    OPEN_IN_APP("Open in app", isToggleOption = false),
    EXIT("Exit", isToggleOption = false);

    companion object {
        fun normalizeOptionOrder(order: List<SideWindowOption>): List<SideWindowOption> {
            val seen = LinkedHashSet<SideWindowOption>()
            order.forEach { seen.add(it) }
            entries.forEach { seen.add(it) }
            return seen.toList()
        }

        fun orderedVisibleOptions(
            order: List<SideWindowOption>,
            hiddenOptions: Set<SideWindowOption>
        ): List<SideWindowOption> = normalizeOptionOrder(order).filter { it !in hiddenOptions }

        fun partitionVisibleOptions(
            hiddenOptions: Set<SideWindowOption>
        ): Pair<List<SideWindowOption>, List<SideWindowOption>> {
            val visible = entries.filter { it !in hiddenOptions }
            return visible.filter { it.isToggleOption } to visible.filter { !it.isToggleOption }
        }
    }
}

enum class SideWindowShortcutId(val label: String) {
    BACK("Back"),
    FORWARD("Forward"),
    RELOAD("Reload"),
    BOOKMARK("Bookmark"),
    DOWNLOAD("Download"),
    SITE_INFO("Info"),
    NEW_TAB("New tab"),
    INCOGNITO("Incognito"),
    HISTORY("History"),
    SAVED_PAGES("Saved"),
    FIND("Find"),
    SHARE("Share"),
    READER("Reader"),
    SPLIT_SCREEN("Split"),
    LONG_SCREENSHOT("Screenshot")
}

enum class SideWindowShortcutLayout(val label: String, val shortLabel: String) {
    COLORED("Colored Pill", "Pill"),
    PILL("Pill", "Pill"),
    SQUARE("Square", "Square"),
    MATERIAL("Material", "Material"),
    ROUND("Round", "Round"),
    SQUIRCLE("Circular Squircle", "Squircle"),
    NONE("None (no layout)", "None");

    val effectiveShape: SideWindowShortcutLayout
        get() = if (this == COLORED) PILL else this

    companion object {
        val selectableShapes: List<SideWindowShortcutLayout> = listOf(
            PILL,
            SQUARE,
            MATERIAL,
            ROUND,
            SQUIRCLE,
            NONE
        )
    }
}

@Immutable
data class SideWindowCustomizationState(
    val hiddenOptions: Set<SideWindowOption> = emptySet(),
    val hiddenShortcuts: Set<SideWindowShortcutId> = emptySet(),
    val optionOrder: List<SideWindowOption> = SideWindowOption.entries.toList(),
    val topShortcuts: List<SideWindowShortcutId> = listOf(
        SideWindowShortcutId.BACK,
        SideWindowShortcutId.FORWARD,
        SideWindowShortcutId.RELOAD,
        SideWindowShortcutId.BOOKMARK,
        SideWindowShortcutId.DOWNLOAD,
        SideWindowShortcutId.SITE_INFO,
        SideWindowShortcutId.NEW_TAB,
        SideWindowShortcutId.INCOGNITO
    ),
    val shortcutLayout: SideWindowShortcutLayout = SideWindowShortcutLayout.COLORED,
    val shortcutsColored: Boolean = true,
    val windowHeightPercent: Float = 1.0f,
    val bottomOffsetPercent: Float = 0.0f
) {
    val effectiveShortcutShape: SideWindowShortcutLayout
        get() = shortcutLayout.effectiveShape

    val isShortcutsColored: Boolean
        get() = shortcutsColored || shortcutLayout == SideWindowShortcutLayout.COLORED

    fun withOptionOrder(newOrder: List<SideWindowOption>): SideWindowCustomizationState {
        return copy(optionOrder = SideWindowOption.normalizeOptionOrder(newOrder))
    }

    fun withTopShortcutsOrder(newOrder: List<SideWindowShortcutId>): SideWindowCustomizationState {
        val seen = LinkedHashSet<SideWindowShortcutId>()
        newOrder.forEach { seen.add(it) }
        val normalized = seen.toList().take(8)
        return copy(
            topShortcuts = normalized,
            hiddenShortcuts = hiddenShortcuts.intersect(normalized.toSet())
        )
    }

    fun withVisibleShortcutsOrder(reorderedVisible: List<SideWindowShortcutId>): SideWindowCustomizationState {
        val visibleItems = topShortcuts.filter { it !in hiddenShortcuts }
        if (reorderedVisible.size != visibleItems.size || reorderedVisible.toSet() != visibleItems.toSet()) {
            return this
        }
        val iter = reorderedVisible.iterator()
        val merged = topShortcuts.map { item ->
            if (item !in hiddenShortcuts && iter.hasNext()) iter.next() else item
        }
        return withTopShortcutsOrder(merged)
    }

    fun addShortcut(shortcut: SideWindowShortcutId): SideWindowCustomizationState {
        if (shortcut in topShortcuts) {
            return if (shortcut in hiddenShortcuts) {
                toggleShortcutVisibility(shortcut, visible = true)
            } else {
                this
            }
        }
        val visibleCount = topShortcuts.count { it !in hiddenShortcuts }
        if (visibleCount >= 8) return this
        val updated = topShortcuts.toMutableList()
        while (updated.size >= 8) {
            val hiddenIdx = updated.indexOfLast { it in hiddenShortcuts }
            if (hiddenIdx >= 0) {
                updated.removeAt(hiddenIdx)
            } else {
                return this
            }
        }
        updated.add(shortcut)
        val remainingSet = updated.toSet()
        return copy(
            topShortcuts = updated,
            hiddenShortcuts = hiddenShortcuts.intersect(remainingSet) - shortcut
        )
    }

    fun withVisibleOptionsOrder(reorderedVisible: List<SideWindowOption>): SideWindowCustomizationState {
        val normalized = SideWindowOption.normalizeOptionOrder(optionOrder)
        val visibleItems = normalized.filter { it !in hiddenOptions }
        if (reorderedVisible.size != visibleItems.size || reorderedVisible.toSet() != visibleItems.toSet()) {
            return this
        }
        val iter = reorderedVisible.iterator()
        val merged = normalized.map { item ->
            if (item !in hiddenOptions && iter.hasNext()) iter.next() else item
        }
        return copy(optionOrder = merged)
    }

    fun resetShortcutsToDefault(): SideWindowCustomizationState {
        val defaults = SideWindowCustomizationState()
        return copy(
            topShortcuts = defaults.topShortcuts,
            hiddenShortcuts = emptySet(),
            shortcutLayout = defaults.shortcutLayout,
            shortcutsColored = defaults.shortcutsColored
        )
    }

    fun resetOptionsToDefault(): SideWindowCustomizationState {
        val defaults = SideWindowCustomizationState()
        return copy(
            optionOrder = defaults.optionOrder,
            hiddenOptions = emptySet()
        )
    }

    fun toggleShortcutVisibility(shortcut: SideWindowShortcutId, visible: Boolean): SideWindowCustomizationState {
        val updatedHidden = if (visible) hiddenShortcuts - shortcut else hiddenShortcuts + shortcut
        return copy(hiddenShortcuts = updatedHidden)
    }

    fun orderedVisibleShortcuts(): List<SideWindowShortcutId> {
        return topShortcuts.filter { it !in hiddenShortcuts }.take(8)
    }

    fun toggleOptionVisibility(option: SideWindowOption, visible: Boolean): SideWindowCustomizationState {
        val updatedHidden = if (visible) hiddenOptions - option else hiddenOptions + option
        return copy(hiddenOptions = updatedHidden)
    }

    fun withShortcutShape(shape: SideWindowShortcutLayout): SideWindowCustomizationState {
        val normalizedShape = shape.effectiveShape
        val keepColored = isShortcutsColored
        val nextLayout = if (normalizedShape == SideWindowShortcutLayout.PILL && keepColored) {
            SideWindowShortcutLayout.COLORED
        } else {
            normalizedShape
        }
        return copy(
            shortcutLayout = nextLayout,
            shortcutsColored = keepColored
        )
    }

    fun withShortcutsColored(colored: Boolean): SideWindowCustomizationState {
        val nextLayout = if (!colored && shortcutLayout == SideWindowShortcutLayout.COLORED) {
            SideWindowShortcutLayout.PILL
        } else {
            shortcutLayout
        }
        return copy(
            shortcutsColored = colored,
            shortcutLayout = nextLayout
        )
    }
}

@Immutable
data class ToolbarCustomizationState(
    val hideToolbarOnScroll: Boolean = false,
    val enableTabBar: Boolean = false,
    val showDownloadIcon: Boolean = false,
    val showBackForwardIcons: Boolean = false,
    val showSaveIcon: Boolean = false,
    val showHistoryIcon: Boolean = false,
    val showNewTabIcon: Boolean = false,
    val showReloadIcon: Boolean = false,
    val showFavoriteIcon: Boolean = false,
    val showMediaGrabberIcon: Boolean = true
)

enum class BackupCategory(val label: String, val description: String) {
    TABS("Tabs", "Open tabs and their URLs"),
    TAB_GROUPS("Tab Groups", "Group names, colors, and states"),
    ARCHIVED_TABS("Archived Tabs / Groups", "Previously archived tabs and groups"),
    AD_BLOCKER_RULES("Ad Blocker Rules", "Custom domain filter rules"),
    SITE_RULES("Site Rules (Deny List / Allow List)", "Blocked sites, data saver exceptions, and per-site configs"),
    BLOCKED_ELEMENTS("Blocked Elements", "Per-site CSS element hiding rules"),
    COOKIES("Cookies", "Saved browser cookies for visited sites"),
    WEBSITE_STORAGE("Website Storage", "Local storage data captured from open sites"),
    SETTINGS("Settings Configuration", "Theme, search engine, toolbar, downloads & preferences")
}

@Immutable
data class WebContextHitTarget(
    val linkUrl: String = "",
    val imageUrl: String = "",
    val linkText: String = "",
    val isImage: Boolean = false,
    val isLink: Boolean = false
)
