package app.breeze.browser.ui.panels

import app.breeze.browser.browser.privacy.PrivacySubSection
import app.breeze.browser.browser.privacy.SiteSettingsSubSection
import app.breeze.browser.data.CustomizationSubSection
import app.breeze.browser.data.SettingsSection

/**
 * Pure-Kotlin comprehensive search index for Breeze Browser Settings.
 * Covers every settings page, sub-section, individual setting title, description,
 * category, and synonym so searches like "Dark", "Theme", "Tabs", "Palette",
 * "Voice", "Lock", or partial words always resolve cleanly without duplicates.
 */
data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val section: SettingsSection,
    val customizationSub: CustomizationSubSection? = null,
    val privacySub: PrivacySubSection? = null,
    val siteSub: SiteSettingsSubSection? = null,
    val keywords: List<String> = emptyList(),
    val opensDonate: Boolean = false
) {
    val categoryLabel: String
        get() = when {
            customizationSub != null -> "${section.title} · ${customizationSub.title}"
            privacySub != null -> "${section.title} · ${privacySub.title}"
            siteSub != null -> "${section.title} · ${siteSub.title}"
            else -> section.title
        }
}

object SettingsSearchIndex {

    val allEntries: List<SettingsSearchEntry> = listOf(
        // --- Profiles ---
        SettingsSearchEntry(
            id = "sec_profiles",
            title = "Profiles",
            subtitle = "Manage profiles, isolation, profile theme, avatar & lock",
            section = SettingsSection.PROFILES,
            keywords = listOf("profile", "account", "guest", "avatar", "dp", "picture", "isolation", "separate", "switch", "biometric", "lock profile", "wallpaper")
        ),

        // --- General & Theme ---
        SettingsSearchEntry(
            id = "sec_general",
            title = "General",
            subtitle = "Theme mode, language, translate, playback & text size",
            section = SettingsSection.GENERAL,
            keywords = listOf("general", "app", "language", "locale", "preferences", "defaults", "startup")
        ),
        SettingsSearchEntry(
            id = "gen_theme_mode",
            title = "App Theme (Light, Dark, AMOLED, System)",
            subtitle = "Switch between System Default, Light, Dark, and pure black AMOLED mode",
            section = SettingsSection.GENERAL,
            keywords = listOf("theme", "dark", "dark mode", "light", "light mode", "amoled", "black", "pure black", "system", "system default", "night", "appearance", "color scheme", "colour scheme")
        ),
        SettingsSearchEntry(
            id = "gen_text_size",
            title = "Text Size & Page Zoom",
            subtitle = "Adjust default webpage font scaling and readability",
            section = SettingsSection.GENERAL,
            keywords = listOf("text", "font", "size", "zoom", "scale", "readability", "accessibility", "large", "small")
        ),
        SettingsSearchEntry(
            id = "gen_translate",
            title = "Translate Page",
            subtitle = "Webpage translation language and automatic translation options",
            section = SettingsSection.GENERAL,
            keywords = listOf("translate", "translation", "language", "english", "hindi", "foreign", "auto translate")
        ),
        SettingsSearchEntry(
            id = "gen_desktop",
            title = "Desktop Mode",
            subtitle = "Request desktop site layout by default across tabs",
            section = SettingsSection.GENERAL,
            keywords = listOf("desktop", "mobile", "user agent", "pc", "site layout", "wide")
        ),
        SettingsSearchEntry(
            id = "gen_saved_pages",
            title = "Saved Pages",
            subtitle = "Offline snapshots and saved web articles",
            section = SettingsSection.GENERAL,
            keywords = listOf("saved", "offline", "reading list", "archive", "snapshot", "mht", "pages")
        ),
        SettingsSearchEntry(
            id = "gen_playback",
            title = "Background Media Playback",
            subtitle = "Control audio and video playback behavior in background",
            section = SettingsSection.GENERAL,
            keywords = listOf("video", "audio", "music", "media", "background", "playback", "picture in picture", "pip")
        ),

        // --- Search ---
        SettingsSearchEntry(
            id = "sec_search",
            title = "Search Settings",
            subtitle = "Default search engine, custom URL, homepage & incognito",
            section = SettingsSection.SEARCH,
            keywords = listOf("search", "engine", "google", "duckduckgo", "bing", "brave", "yahoo", "ecosia", "custom search", "homepage", "omnibox", "address bar", "voice", "mic", "microphone")
        ),
        SettingsSearchEntry(
            id = "search_suggestions",
            title = "Search Suggestions & Voice Search",
            subtitle = "Live suggestions, trending queries, and voice input",
            section = SettingsSection.SEARCH,
            keywords = listOf("suggestions", "autocomplete", "history", "trending", "voice", "mic", "speech")
        ),

        // --- Customization ---
        SettingsSearchEntry(
            id = "sec_customization",
            title = "Customization",
            subtitle = "Dynamic colour, palettes, custom HSV picker, menus & toolbar",
            section = SettingsSection.CUSTOMIZATION,
            keywords = listOf("customization", "customize", "custom", "style", "look", "design", "ui", "appearance")
        ),
        SettingsSearchEntry(
            id = "cust_dynamic_color",
            title = "Dynamic Material You",
            subtitle = "Adapt app accents and subtle background tint to your wallpaper",
            section = SettingsSection.CUSTOMIZATION,
            keywords = listOf("dynamic", "material you", "monet", "wallpaper", "tint", "background tint", "intensity", "accent", "color", "colour")
        ),
        SettingsSearchEntry(
            id = "cust_color_palettes",
            title = "Colour Palettes & Custom Picker",
            subtitle = "Choose from 5 predefined palettes or make a custom HSV palette",
            section = SettingsSection.CUSTOMIZATION,
            keywords = listOf("palette", "palettes", "color", "colour", "accent", "custom", "hsv", "hex", "picker", "lavender", "ocean", "mint", "peach", "rose", "theme", "hue", "saturation")
        ),
        SettingsSearchEntry(
            id = "cust_dark_web",
            title = "Night Mode for Websites (Dark Reader)",
            subtitle = "Toggle directly from the 3-dot window (manage visibility & order here)",
            section = SettingsSection.CUSTOMIZATION,
            customizationSub = CustomizationSubSection.SIDE_WINDOW,
            keywords = listOf("dark", "dark mode", "dark reader", "night", "night mode", "website dark", "web dark", "dynamic theme", "invert", "amoled", "theme")
        ),
        SettingsSearchEntry(
            id = "cust_home_page",
            title = "Home Page Setting",
            subtitle = "Wallpaper, Mic & Lens buttons, shortcuts, favorites & activity",
            section = SettingsSection.CUSTOMIZATION,
            customizationSub = CustomizationSubSection.HOME_PAGE,
            keywords = listOf("home", "homepage", "new tab", "wallpaper", "logo", "app name", "mic", "voice", "lens", "camera", "shortcuts", "favorites", "favourites", "tiles", "shape", "recent", "activity", "hide shortcuts")
        ),
        SettingsSearchEntry(
            id = "cust_tabs",
            title = "Tabs UI Setting",
            subtitle = "Tab switcher layout, card gestures, incognito default & group filters",
            section = SettingsSection.CUSTOMIZATION,
            customizationSub = CustomizationSubSection.TABS,
            keywords = listOf("tab", "tabs", "switcher", "recent style", "grid", "list", "swipe", "close", "clear", "clear all", "icons only", "icon only", "lock", "group", "groups", "incognito", "default incognito", "pill")
        ),
        SettingsSearchEntry(
            id = "cust_context_menu",
            title = "Context Menu Setting",
            subtitle = "Show or hide long-press menu options on links, images & text",
            section = SettingsSection.CUSTOMIZATION,
            customizationSub = CustomizationSubSection.CONTEXT_MENU,
            keywords = listOf("context", "long press", "menu", "link", "image", "copy", "share", "open in new tab")
        ),
        SettingsSearchEntry(
            id = "cust_side_window",
            title = "Three-dot Window / Side Window",
            subtitle = "Shortcut shapes, visibility toggles & drag-and-drop option order",
            section = SettingsSection.CUSTOMIZATION,
            customizationSub = CustomizationSubSection.SIDE_WINDOW,
            keywords = listOf("three dot", "3 dot", "side window", "window", "menu", "shortcut", "shortcuts", "shape", "pill", "square", "round", "squircle", "reorder", "drag", "rank", "hide", "show", "options", "theme")
        ),
        SettingsSearchEntry(
            id = "cust_toolbar",
            title = "Toolbar Setting",
            subtitle = "Top, Bottom, or Split toolbar layout, auto-hide on scroll & icon bar",
            section = SettingsSection.CUSTOMIZATION,
            customizationSub = CustomizationSubSection.TOOLBAR,
            keywords = listOf("toolbar", "top bar", "bottom bar", "split", "address bar", "search bar", "auto hide", "scroll", "tab bar", "compact", "navigation", "icons", "homepage", "grabber")
        ),
        SettingsSearchEntry(
            id = "cust_sound",
            title = "Sound Effects",
            subtitle = "Swipe, refresh, tab, download & tap sound feedback",
            section = SettingsSection.CUSTOMIZATION,
            customizationSub = CustomizationSubSection.SOUND,
            keywords = listOf("sound", "audio", "sfx", "click", "tap", "swipe", "refresh", "feedback", "haptic", "vibration", "mute")
        ),

        // --- Ad Blocking ---
        SettingsSearchEntry(
            id = "sec_adblock",
            title = "Ad Blocking",
            subtitle = "Built-in blocker, presets, filter lists, subscriptions & element rules",
            section = SettingsSection.AD_BLOCKING,
            keywords = listOf("ad", "ads", "adblock", "ad blocker", "blocker", "filter", "easylist", "ublock", "popup", "popups", "banner", "element", "picker", "cosmetic", "custom rules", "subscription")
        ),

        // --- Passwords ---
        SettingsSearchEntry(
            id = "sec_passwords",
            title = "Password Manager",
            subtitle = "All passwords, custom PIN or phone lock, autofill, Android service & CSV",
            section = SettingsSection.PASSWORDS,
            keywords = listOf(
                "password", "passwords", "login", "logins", "autofill", "vault",
                "credential", "username", "security", "key", "save password",
                "biometric", "fingerprint", "pin", "browser pin", "custom pin",
                "unlock method", "suggestions", "android autofill",
                "import", "export", "csv", "delete all"
            )
        ),

        // --- Downloads ---
        SettingsSearchEntry(
            id = "sec_downloads",
            title = "Downloads",
            subtitle = "Download folder, parallel parts, speed limit, schedule & media grabber",
            section = SettingsSection.DOWNLOADS,
            keywords = listOf("download", "downloads", "folder", "path", "storage", "parallel", "threads", "speed", "limit", "wifi", "schedule", "grabber", "video download", "media", "duplicate", "overwrite")
        ),

        // --- Privacy / Security ---
        SettingsSearchEntry(
            id = "sec_privacy",
            title = "Privacy & Security",
            subtitle = "Dashboard, presets, cookies, safe browsing, app lock & exit cleanup",
            section = SettingsSection.PRIVACY,
            keywords = listOf("privacy", "security", "safe", "protection", "lock", "app lock", "clear data", "browsing data", "cookies", "dns", "doh", "https", "ssl", "incognito keyboard", "search suggestions", "history suggestions", "external app", "clear on exit")
        ),
        SettingsSearchEntry(
            id = "priv_dashboard",
            title = "Privacy Dashboard",
            subtitle = "Popups, trackers, threats, ads blocked & top domains",
            section = SettingsSection.PRIVACY,
            privacySub = PrivacySubSection.PRIVACY_DASHBOARD,
            keywords = listOf("dashboard", "stats", "popups", "redirects", "trackers", "threats", "ads", "top domains", "recent blocked")
        ),
        SettingsSearchEntry(
            id = "priv_protection",
            title = "Privacy Level Presets",
            subtitle = "Balanced, Strict & Maximum presets",
            section = SettingsSection.PRIVACY,
            privacySub = PrivacySubSection.PRIVACY_LEVEL,
            keywords = listOf("protection", "balanced", "strict", "maximum", "preset", "shield", "security", "privacy level")
        ),
        SettingsSearchEntry(
            id = "priv_tracking",
            title = "Tracking Protection",
            subtitle = "URL cleaner, Do Not Track (DNT), GPC signals & tracker status",
            section = SettingsSection.PRIVACY,
            privacySub = PrivacySubSection.TRACKING_PROTECTION,
            keywords = listOf("tracker", "tracking", "utm", "url cleaner", "dnt", "do not track", "gpc", "analytics", "telemetry")
        ),
        SettingsSearchEntry(
            id = "priv_fingerprint",
            title = "Fingerprinting & Network",
            subtitle = "Cookies, JS, HTTPS-Only, Safe Browsing, keyboard & referrer",
            section = SettingsSection.PRIVACY,
            privacySub = PrivacySubSection.FINGERPRINTING_NETWORK,
            keywords = listOf("fingerprint", "fingerprinting", "network", "https", "http", "mixed content", "referrer", "ssl", "tls", "incognito keyboard", "external app", "clear on exit", "suggestions")
        ),
        SettingsSearchEntry(
            id = "priv_compat",
            title = "WebView Compatibility",
            subtitle = "Supported controls, Private DNS & engine limits",
            section = SettingsSection.PRIVACY,
            privacySub = PrivacySubSection.WEBVIEW_COMPATIBILITY,
            keywords = listOf("compatibility", "webview", "doh", "private dns", "webrtc", "canvas", "mixed content", "limits")
        ),
        SettingsSearchEntry(
            id = "priv_connections",
            title = "Connections, Cookies & App Lock",
            subtitle = "Third-party cookies, app lock, clear data on exit & vault",
            section = SettingsSection.PRIVACY,
            privacySub = PrivacySubSection.CONNECTIONS_DATA,
            keywords = listOf("cookie", "cookies", "third party", "app lock", "pin", "biometric", "fingerprint lock", "clear history", "cache", "delete data", "wipe")
        ),

        // --- Site Settings ---
        SettingsSearchEntry(
            id = "sec_site_settings",
            title = "Site Settings",
            subtitle = "All sites, permissions, content controls & cleanup",
            section = SettingsSection.SITE_SETTINGS,
            keywords = listOf("site", "sites", "website", "permissions", "javascript", "js", "popup", "notifications", "installed apps", "pwa", "web app")
        ),
        SettingsSearchEntry(
            id = "site_all",
            title = "All Sites & Overrides",
            subtitle = "Search stored sites, inspect permissions & per-site rules",
            section = SettingsSection.SITE_SETTINGS,
            siteSub = SiteSettingsSubSection.ALL_SITES,
            keywords = listOf("all sites", "domains", "stored sites", "per site", "override", "data usage")
        ),
        SettingsSearchEntry(
            id = "site_content",
            title = "Content Settings",
            subtitle = "JavaScript, cookies, pop-ups, auto-play sound & ads",
            section = SettingsSection.SITE_SETTINGS,
            siteSub = SiteSettingsSubSection.CONTENT_SETTINGS,
            keywords = listOf("javascript", "js", "cookies", "popup", "pop-up", "sound", "autoplay", "ads", "images", "content")
        ),
        SettingsSearchEntry(
            id = "site_permissions",
            title = "Site Permissions",
            subtitle = "Location, camera, microphone, notifications & external apps",
            section = SettingsSection.SITE_SETTINGS,
            siteSub = SiteSettingsSubSection.PERMISSIONS,
            keywords = listOf("permission", "permissions", "location", "gps", "camera", "microphone", "mic", "notifications", "external app", "download permission")
        ),
        SettingsSearchEntry(
            id = "site_cleanup",
            title = "Site Behavior & Cleanup",
            subtitle = "Desktop mode, Clear on Exit & unused permissions cleanup",
            section = SettingsSection.SITE_SETTINGS,
            siteSub = SiteSettingsSubSection.BEHAVIOR_CLEANUP,
            keywords = listOf("clear on exit", "cleanup", "unused", "exit", "auto clear", "behavior")
        ),

        // --- Backup / Restore ---
        SettingsSearchEntry(
            id = "sec_backup",
            title = "Backup & Restore",
            subtitle = "Export or import settings, bookmarks, tabs, filters & rules as JSON",
            section = SettingsSection.BACKUP,
            keywords = listOf("backup", "restore", "export", "import", "json", "sync", "save settings", "transfer", "migration")
        ),

        // --- Data Saver ---
        SettingsSearchEntry(
            id = "sec_data_saver",
            title = "Data Saver",
            subtitle = "Reduce image, video, font & background data usage",
            section = SettingsSection.DATA_SAVER,
            keywords = listOf("data", "data saver", "saver", "bandwidth", "meter", "metered", "lite", "images", "fonts", "mobile data")
        ),

        // --- Gestures ---
        SettingsSearchEntry(
            id = "sec_gestures",
            title = "Gestures & Toolbar Holds",
            subtitle = "Swipe gestures, pull to refresh & long-press toolbar quick shortcuts",
            section = SettingsSection.GESTURES,
            keywords = listOf("gesture", "gestures", "swipe", "long press", "hold", "toolbar hold", "quick shortcut", "shortcut", "back swipe", "pull to refresh")
        ),

        // --- Advanced ---
        SettingsSearchEntry(
            id = "sec_advanced",
            title = "Advanced Settings",
            subtitle = "Zoom, debugging, SSL warnings, user scripts & developer options",
            section = SettingsSection.ADVANCED,
            keywords = listOf("advanced", "developer", "debug", "debugging", "devtools", "console", "ssl", "certificate", "userscript", "script", "tampermonkey", "zoom", "experimental", "flags")
        ),

        // --- About ---
        SettingsSearchEntry(
            id = "sec_about",
            title = "About Breeze Browser",
            subtitle = "Version info, check for updates, support & community",
            section = SettingsSection.ABOUT,
            keywords = listOf("about", "version", "update", "updates", "changelog", "github", "telegram", "community", "license", "breeze", "info")
        ),

        // --- Donate ---
        SettingsSearchEntry(
            id = "sec_donate",
            title = "Support / Donate",
            subtitle = "Support Breeze Browser development",
            section = SettingsSection.ABOUT,
            keywords = listOf("donate", "donation", "support", "coffee", "upi", "tip", "sponsor"),
            opensDonate = true
        )
    )

    /**
     * Case-insensitive partial-word search across titles, subtitles, categories, and keywords.
     * Supports multi-token queries (every token must match at least one field), deduplicates
     * entries by id, and ranks exact/title matches ahead of keyword-only matches.
     */
    fun search(query: String): List<SettingsSearchEntry> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        val tokens = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()

        return allEntries
            .distinctBy { it.id }
            .mapNotNull { entry ->
                val titleLower = entry.title.lowercase()
                val subtitleLower = entry.subtitle.lowercase()
                val categoryLower = entry.categoryLabel.lowercase()
                val keywordLower = entry.keywords.map { it.lowercase() }

                val allMatch = tokens.all { token ->
                    titleLower.contains(token) ||
                        subtitleLower.contains(token) ||
                        categoryLower.contains(token) ||
                        keywordLower.any { it.contains(token) }
                }
                if (!allMatch) return@mapNotNull null

                var score = 0
                if (titleLower == normalized) score += 100
                if (titleLower.startsWith(normalized)) score += 60
                if (titleLower.contains(normalized)) score += 40
                if (keywordLower.any { it == normalized }) score += 50
                if (keywordLower.any { it.startsWith(normalized) }) score += 25
                if (categoryLower.contains(normalized)) score += 20
                if (subtitleLower.contains(normalized)) score += 12
                tokens.forEach { t ->
                    if (titleLower.contains(t)) score += 8
                    if (keywordLower.any { it.contains(t) }) score += 5
                }
                entry to score
            }
            .sortedWith(compareByDescending<Pair<SettingsSearchEntry, Int>> { it.second }.thenBy { it.first.title })
            .map { it.first }
    }
}
