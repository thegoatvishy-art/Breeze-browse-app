package app.breeze.browser.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight, reflection-free persistence backed by SharedPreferences + org.json.
 * Profiles (Personal, Work, Study) each have their own isolated SharedPreferences namespace.
 */
class BrowserStore(private val context: Context) {

    private val globalPrefs: SharedPreferences =
        context.getSharedPreferences(GLOBAL_PREFS_NAME, Context.MODE_PRIVATE)

    var activeProfile: BrowserProfile = loadActiveProfile()
        private set

    private var prefs: SharedPreferences = prefsFor(activeProfile)

    private fun prefsNameFor(profileId: String): String =
        if (profileId == BrowserProfile.PERSONAL.id) PERSONAL_PREFS_NAME
        else "breeze_browser_prefs_$profileId"

    private fun prefsFor(profile: BrowserProfile): SharedPreferences =
        context.getSharedPreferences(prefsNameFor(profile.id), Context.MODE_PRIVATE)

    fun loadProfiles(): List<BrowserProfile> {
        val raw = globalPrefs.getString(KEY_PROFILES_LIST, null)
        if (raw.isNullOrBlank()) {
            val defaults = BrowserProfile.defaultProfiles
            saveProfiles(defaults)
            return defaults
        }
        return try {
            val arr = JSONArray(raw)
            val parsed = buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    if (id.isEmpty()) continue
                    val label = o.optString("label", "Profile").ifBlank { "Profile" }
                    val rawPreset = if (o.has("wallpaperPreset")) o.optString("wallpaperPreset", "") else ""
                    val resolvedPreset = rawPreset.ifBlank {
                        when (id) {
                            BrowserProfile.PERSONAL.id -> "ocean"
                            BrowserProfile.WORK.id -> "forest"
                            BrowserProfile.STUDY.id -> "lavender"
                            else -> {
                                val nonEmpty = PROFILE_WALLPAPER_PRESETS.filter { it.id != "none" }
                                nonEmpty[i % nonEmpty.size].id
                            }
                        }
                    }
                    add(
                        BrowserProfile(
                            id = id,
                            label = label,
                            badge = o.optString("badge", label.take(1).uppercase()).ifBlank { "P" },
                            description = o.optString("description", "Isolated browsing profile"),
                            accentHex = o.optLong("accentHex", 0xFF60A5FA),
                            avatarId = o.optString("avatarId", ""),
                            customDpPath = o.optString("customDpPath", ""),
                            isLocked = o.optBoolean("isLocked", false),
                            wallpaperPath = o.optString("wallpaperPath", ""),
                            wallpaperPreset = resolvedPreset,
                            isDefault = o.optBoolean("isDefault", id == BrowserProfile.PERSONAL.id)
                        )
                    )
                }
            }
            parsed.ifEmpty { BrowserProfile.defaultProfiles }
        } catch (_: Exception) {
            BrowserProfile.defaultProfiles
        }
    }

    fun saveProfiles(profiles: List<BrowserProfile>) {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("label", p.label)
                    .put("badge", p.badge)
                    .put("description", p.description)
                    .put("accentHex", p.accentHex)
                    .put("avatarId", p.avatarId)
                    .put("customDpPath", p.customDpPath)
                    .put("isLocked", p.isLocked)
                    .put("wallpaperPath", p.wallpaperPath)
                    .put("wallpaperPreset", p.wallpaperPreset)
                    .put("isDefault", p.isDefault)
            )
        }
        globalPrefs.edit().putString(KEY_PROFILES_LIST, arr.toString()).apply()
        if (profiles.any { it.id == activeProfile.id }) {
            activeProfile = profiles.first { it.id == activeProfile.id }
        }
    }

    fun loadActiveProfile(): BrowserProfile {
        val profiles = loadProfiles()
        val raw = globalPrefs.getString(KEY_ACTIVE_PROFILE, BrowserProfile.PERSONAL.id)
        return profiles.firstOrNull { it.id == raw } ?: profiles.first()
    }

    fun switchProfile(profile: BrowserProfile) {
        activeProfile = profile
        globalPrefs.edit().putString(KEY_ACTIVE_PROFILE, profile.id).apply()
        prefs = prefsFor(profile)
    }

    fun deleteProfileStorage(profileId: String) {
        try {
            val prefsName = prefsNameFor(profileId)
            context.deleteSharedPreferences(prefsName)
        } catch (_: Exception) {
            try {
                context.getSharedPreferences(prefsNameFor(profileId), Context.MODE_PRIVATE)
                    .edit().clear().apply()
            } catch (_: Exception) {}
        }
        ProfileMediaHelper.deleteAllMediaForProfile(context, profileId)
    }

    fun loadOpenTabs(): List<BrowserTab> {
        val raw = prefs.getString(KEY_OPEN_TABS, null) ?: return emptyList()
        return parseJsonList(raw) { o ->
            val gid = if (o.isNull("groupId")) null else o.optString("groupId").takeIf { it.isNotBlank() }
            BrowserTab(
                id = o.optLong("id", nextId()),
                title = o.optString("title", "New tab"),
                url = o.optString("url", ""),
                isIncognito = o.optBoolean("isIncognito", false),
                desktopMode = o.optBoolean("desktopMode", false),
                pinned = o.optBoolean("pinned", false),
                groupId = gid
            )
        }
    }

    fun loadActiveTabId(): Long = prefs.getLong(KEY_ACTIVE_TAB_ID, -1L)

    fun saveOpenTabs(tabs: List<BrowserTab>, activeTabId: Long) {
        val arr = JSONArray()
        tabs.take(MAX_OPEN_TABS).forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("url", t.url)
                    .put("isIncognito", t.isIncognito)
                    .put("desktopMode", t.desktopMode)
                    .put("pinned", t.pinned)
                    .put("groupId", t.groupId ?: JSONObject.NULL)
            )
        }
        prefs.edit()
            .putString(KEY_OPEN_TABS, arr.toString())
            .putLong(KEY_ACTIVE_TAB_ID, activeTabId)
            .apply()
    }

    fun appendTabToProfile(targetProfileId: String, tab: BrowserTab): Boolean {
        return try {
            val targetPrefs = context.getSharedPreferences(prefsNameFor(targetProfileId), Context.MODE_PRIVATE)
            val raw = targetPrefs.getString(KEY_OPEN_TABS, null)
            val arr = if (!raw.isNullOrBlank()) JSONArray(raw) else JSONArray()
            val newId = nextId()
            arr.put(
                JSONObject()
                    .put("id", newId)
                    .put("title", tab.title.ifBlank { "New tab" })
                    .put("url", tab.url)
                    .put("isIncognito", tab.isIncognito)
                    .put("desktopMode", tab.desktopMode)
                    .put("pinned", false)
                    .put("groupId", JSONObject.NULL)
            )
            targetPrefs.edit()
                .putString(KEY_OPEN_TABS, arr.toString())
                .putLong(KEY_ACTIVE_TAB_ID, newId)
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadSitePermissions(): Map<String, Set<String>> {
        val raw = prefs.getString(KEY_SITE_PERMISSIONS, null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            buildMap {
                val keys = o.keys()
                while (keys.hasNext()) {
                    val host = keys.next()
                    val arr = o.optJSONArray(host) ?: continue
                    val perms = buildSet {
                        for (i in 0 until arr.length()) {
                            val p = arr.optString(i)
                            if (p.isNotBlank()) add(p)
                        }
                    }
                    if (perms.isNotEmpty()) put(host, perms)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveSitePermissions(perms: Map<String, Set<String>>) {
        val o = JSONObject()
        perms.forEach { (host, set) ->
            val arr = JSONArray()
            set.forEach { arr.put(it) }
            o.put(host, arr)
        }
        prefs.edit().putString(KEY_SITE_PERMISSIONS, o.toString()).apply()
    }

    fun loadToolbarStyle(): ToolbarStyle {
        val raw = prefs.getString(KEY_TOOLBAR_STYLE, ToolbarStyle.TOP.name)
        return ToolbarStyle.entries.firstOrNull { it.name == raw } ?: ToolbarStyle.TOP
    }

    fun saveToolbarStyle(style: ToolbarStyle) {
        prefs.edit().putString(KEY_TOOLBAR_STYLE, style.name).apply()
    }

    fun loadSearchEngine(): SearchEngine {
        val raw = prefs.getString(KEY_SEARCH_ENGINE, SearchEngine.GOOGLE.name)
        return SearchEngine.entries.firstOrNull { it.name == raw } ?: SearchEngine.GOOGLE
    }

    fun saveSearchEngine(engine: SearchEngine) {
        prefs.edit().putString(KEY_SEARCH_ENGINE, engine.name).apply()
    }

    fun loadThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun loadUseDynamicColor(): Boolean = prefs.getBoolean(KEY_USE_DYNAMIC_COLOR, true)
    fun saveUseDynamicColor(enabled: Boolean) { prefs.edit().putBoolean(KEY_USE_DYNAMIC_COLOR, enabled).apply() }

    fun loadColorPalette(): MaterialColorPalette {
        val raw = prefs.getString(KEY_COLOR_PALETTE, MaterialColorPalette.LAVENDER.name)
        return MaterialColorPalette.entries.firstOrNull { it.name == raw } ?: MaterialColorPalette.LAVENDER
    }
    fun saveColorPalette(palette: MaterialColorPalette) { prefs.edit().putString(KEY_COLOR_PALETTE, palette.name).apply() }

    fun loadForceDarkWeb(): Boolean = prefs.getBoolean(KEY_FORCE_DARK_WEB, false)
    fun saveForceDarkWeb(enabled: Boolean) { prefs.edit().putBoolean(KEY_FORCE_DARK_WEB, enabled).apply() }

    fun loadHttpsOnlyMode(): Boolean = prefs.getBoolean(KEY_HTTPS_ONLY, true)
    fun saveHttpsOnlyMode(enabled: Boolean) { prefs.edit().putBoolean(KEY_HTTPS_ONLY, enabled).apply() }

    fun loadJavaScriptEnabled(): Boolean = prefs.getBoolean(KEY_JS_ENABLED, true)
    fun saveJavaScriptEnabled(enabled: Boolean) { prefs.edit().putBoolean(KEY_JS_ENABLED, enabled).apply() }

    fun loadAdBlockEnabled(): Boolean = prefs.getBoolean(KEY_ADBLOCK_ENABLED, true)
    fun saveAdBlockEnabled(enabled: Boolean) { prefs.edit().putBoolean(KEY_ADBLOCK_ENABLED, enabled).apply() }

    fun loadBlockedAdsCount(): Long = prefs.getLong(KEY_BLOCKED_ADS_COUNT, 0L)
    fun saveBlockedAdsCount(count: Long) { prefs.edit().putLong(KEY_BLOCKED_ADS_COUNT, count.coerceAtLeast(0L)).apply() }

    fun loadDownloadSettings(): DownloadSettingsState {
        val raw = prefs.getString(KEY_DOWNLOAD_SETTINGS, null) ?: return DownloadSettingsState()
        return try {
            val o = JSONObject(raw)
            val dup = DuplicatePolicy.entries.firstOrNull { it.name == o.optString("duplicatePolicy") }
                ?: DuplicatePolicy.ADD_DUPLICATE
            val sort = GrabberSortOrder.entries.firstOrNull { it.name == o.optString("grabberSortOrder") }
                ?: GrabberSortOrder.QUALITY
            DownloadSettingsState(
                parallelParts = o.optInt("parallelParts", 8).coerceIn(1, 32),
                maxConcurrent = o.optInt("maxConcurrent", 3).coerceIn(1, 20),
                retryCount = o.optInt("retryCount", 3).coerceIn(0, 20),
                retryIntervalSec = o.optInt("retryIntervalSec", 5).coerceIn(1, 60),
                duplicatePolicy = dup,
                defaultScheduleHHMM = o.optString("defaultScheduleHHMM", "02:00"),
                speedLimitKBps = o.optInt("speedLimitKBps", 0).coerceAtLeast(0),
                wifiOnly = o.optBoolean("wifiOnly", false),
                autoResumeOnReconnect = o.optBoolean("autoResumeOnReconnect", true),
                downloadPath = o.optString("downloadPath", "/storage/emulated/0/Download/Breeze"),
                downloadTreeUri = o.optString("downloadTreeUri", ""),
                showProgressNotification = o.optBoolean("showProgressNotification", true),
                showLiveSpeedAndEta = o.optBoolean("showLiveSpeedAndEta", true),
                completeSoundEnabled = o.optBoolean("completeSoundEnabled", true),
                grabberDisableImages = o.optBoolean("grabberDisableImages", false),
                grabberDisableFiles = o.optBoolean("grabberDisableFiles", false),
                grabberDisableAudio = o.optBoolean("grabberDisableAudio", false),
                grabberDisableDocuments = o.optBoolean("grabberDisableDocuments", false),
                grabberSortOrder = sort,
                grabberAutoScanOnOpen = o.optBoolean("grabberAutoScanOnOpen", true),
                grabberAutoShowSnifferBadge = o.optBoolean("grabberAutoShowSnifferBadge", true)
            )
        } catch (_: Exception) {
            DownloadSettingsState()
        }
    }

    fun saveDownloadSettings(s: DownloadSettingsState) {
        val o = JSONObject()
            .put("parallelParts", s.parallelParts.coerceIn(1, 32))
            .put("maxConcurrent", s.maxConcurrent.coerceIn(1, 20))
            .put("retryCount", s.retryCount.coerceIn(0, 20))
            .put("retryIntervalSec", s.retryIntervalSec.coerceIn(1, 60))
            .put("duplicatePolicy", s.duplicatePolicy.name)
            .put("defaultScheduleHHMM", s.defaultScheduleHHMM)
            .put("speedLimitKBps", s.speedLimitKBps.coerceAtLeast(0))
            .put("wifiOnly", s.wifiOnly)
            .put("autoResumeOnReconnect", s.autoResumeOnReconnect)
            .put("downloadPath", s.downloadPath)
            .put("downloadTreeUri", s.downloadTreeUri)
            .put("showProgressNotification", s.showProgressNotification)
            .put("showLiveSpeedAndEta", s.showLiveSpeedAndEta)
            .put("completeSoundEnabled", s.completeSoundEnabled)
            .put("grabberDisableImages", s.grabberDisableImages)
            .put("grabberDisableFiles", s.grabberDisableFiles)
            .put("grabberDisableAudio", s.grabberDisableAudio)
            .put("grabberDisableDocuments", s.grabberDisableDocuments)
            .put("grabberSortOrder", s.grabberSortOrder.name)
            .put("grabberAutoScanOnOpen", s.grabberAutoScanOnOpen)
            .put("grabberAutoShowSnifferBadge", s.grabberAutoShowSnifferBadge)
        prefs.edit().putString(KEY_DOWNLOAD_SETTINGS, o.toString()).apply()
    }

    fun loadExtraSettings(): ExtraSettingsState {
        val raw = prefs.getString(KEY_EXTRA_SETTINGS, null) ?: return ExtraSettingsState()
        return try {
            val o = JSONObject(raw)
            val uaMode = UserAgentMode.entries.firstOrNull { it.name == o.optString("userAgentMode") }
                ?: UserAgentMode.MOBILE
            val displayMode = SearchBarDisplayMode.entries.firstOrNull { it.name == o.optString("searchBarDisplayMode") }
                ?: SearchBarDisplayMode.WEBSITE_LINK
            val defaults = defaultKeyboardShortcuts()
            val scObj = o.optJSONObject("keyboardShortcuts")
            val shortcuts = if (scObj != null) {
                defaults.toMutableMap().apply {
                    for (action in BrowserShortcutAction.entries) {
                        val v = scObj.optString(action.id)
                        if (v.isNotBlank()) put(action.id, v)
                    }
                }
            } else {
                defaults
            }
            ExtraSettingsState(
                language = o.optString("language", "English"),
                translateTargetLang = o.optString("translateTargetLang", "en"),
                fullPageTranslateEnabled = o.optBoolean("fullPageTranslateEnabled", true),
                selectedTextTranslateEnabled = o.optBoolean("selectedTextTranslateEnabled", true),
                userAgentMode = uaMode,
                customUserAgent = o.optString("customUserAgent", ""),
                backgroundPlayback = o.optBoolean("backgroundPlayback", true),
                videoAutoPlay = o.optBoolean("videoAutoPlay", true),
                videoLooping = o.optBoolean("videoLooping", false),
                videoMutedByDefault = o.optBoolean("videoMutedByDefault", false),
                videoShowControls = o.optBoolean("videoShowControls", true),
                videoPlaybackSpeed = o.optDouble("videoPlaybackSpeed", 1.0).toFloat().coerceIn(0.5f, 2.5f),
                videoKeepScreenOn = o.optBoolean("videoKeepScreenOn", true),
                builtInVideoPlayerForWebsites = o.optBoolean("builtInVideoPlayerForWebsites", true),
                searchBarDisplayMode = displayMode,
                customSearchName = o.optString("customSearchName", ""),
                customSearchUrlTemplate = o.optString("customSearchUrlTemplate", ""),
                customHomepage = o.optString("customHomepage", ""),
                defaultIncognito = o.optBoolean("defaultIncognito", false),
                systemFontScale = o.optInt("systemFontScale", 100).coerceIn(80, 140),
                dnsProvider = o.optString("dnsProvider", "System default"),
                appLockEnabled = o.optBoolean("appLockEnabled", false),
                autofillEnabled = o.optBoolean("autofillEnabled", true),
                dataSaverEnabled = o.optBoolean("dataSaverEnabled", false),
                reduceMedia = o.optBoolean("reduceMedia", false),
                blockVideo = o.optBoolean("blockVideo", false),
                disableAutoplay = o.optBoolean("disableAutoplay", false),
                blockWebFonts = o.optBoolean("blockWebFonts", false),
                reduceBackgroundData = o.optBoolean("reduceBackgroundData", false),
                volumeKeysScroll = o.optBoolean("volumeKeysScroll", false),
                edgeSwipeBackForward = o.optBoolean("edgeSwipeBackForward", false),
                swipeToSwitchTabs = o.optBoolean("swipeToSwitchTabs", true),
                swipeDownToSearchHome = o.optBoolean("swipeDownToSearchHome", true),
                longPressToolbarAction = o.optString("longPressToolbarAction", "Tab manager"),
                keyboardShortcuts = shortcuts,
                webDebuggingEnabled = o.optBoolean("webDebuggingEnabled", false),
                warnSslErrors = o.optBoolean("warnSslErrors", true)
            )
        } catch (_: Exception) {
            ExtraSettingsState()
        }
    }

    fun saveExtraSettings(s: ExtraSettingsState) {
        val scObj = JSONObject()
        s.keyboardShortcuts.forEach { (k, v) -> scObj.put(k, v) }
        val o = JSONObject()
            .put("language", s.language)
            .put("translateTargetLang", s.translateTargetLang)
            .put("fullPageTranslateEnabled", s.fullPageTranslateEnabled)
            .put("selectedTextTranslateEnabled", s.selectedTextTranslateEnabled)
            .put("userAgentMode", s.userAgentMode.name)
            .put("customUserAgent", s.customUserAgent)
            .put("backgroundPlayback", s.backgroundPlayback)
            .put("videoAutoPlay", s.videoAutoPlay)
            .put("videoLooping", s.videoLooping)
            .put("videoMutedByDefault", s.videoMutedByDefault)
            .put("videoShowControls", s.videoShowControls)
            .put("videoPlaybackSpeed", s.videoPlaybackSpeed.toDouble())
            .put("videoKeepScreenOn", s.videoKeepScreenOn)
            .put("builtInVideoPlayerForWebsites", s.builtInVideoPlayerForWebsites)
            .put("searchBarDisplayMode", s.searchBarDisplayMode.name)
            .put("customSearchName", s.customSearchName)
            .put("customSearchUrlTemplate", s.customSearchUrlTemplate)
            .put("customHomepage", s.customHomepage)
            .put("defaultIncognito", s.defaultIncognito)
            .put("systemFontScale", s.systemFontScale)
            .put("dnsProvider", s.dnsProvider)
            .put("appLockEnabled", s.appLockEnabled)
            .put("autofillEnabled", s.autofillEnabled)
            .put("dataSaverEnabled", s.dataSaverEnabled)
            .put("reduceMedia", s.reduceMedia)
            .put("blockVideo", s.blockVideo)
            .put("disableAutoplay", s.disableAutoplay)
            .put("blockWebFonts", s.blockWebFonts)
            .put("reduceBackgroundData", s.reduceBackgroundData)
            .put("volumeKeysScroll", s.volumeKeysScroll)
            .put("edgeSwipeBackForward", s.edgeSwipeBackForward)
            .put("swipeToSwitchTabs", s.swipeToSwitchTabs)
            .put("swipeDownToSearchHome", s.swipeDownToSearchHome)
            .put("longPressToolbarAction", s.longPressToolbarAction)
            .put("keyboardShortcuts", scObj)
            .put("webDebuggingEnabled", s.webDebuggingEnabled)
            .put("warnSslErrors", s.warnSslErrors)
        prefs.edit().putString(KEY_EXTRA_SETTINGS, o.toString()).apply()
    }

    fun loadCredentials(): List<SavedCredential> {
        val raw = prefs.getString(KEY_CREDENTIALS, null) ?: return emptyList()
        return parseJsonList(raw) { o ->
            SavedCredential(
                id = o.getString("id"),
                host = o.optString("host"),
                username = o.optString("username"),
                password = o.optString("password"),
                updatedAtMs = o.optLong("updatedAtMs", 0L)
            )
        }
    }

    fun saveCredentials(items: List<SavedCredential>) {
        val arr = JSONArray()
        items.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("host", c.host)
                    .put("username", c.username)
                    .put("password", c.password)
                    .put("updatedAtMs", c.updatedAtMs)
            )
        }
        prefs.edit().putString(KEY_CREDENTIALS, arr.toString()).apply()
    }

    fun loadUserScripts(): List<UserScriptEntry> {
        val raw = prefs.getString(KEY_USER_SCRIPTS, null) ?: return emptyList()
        return parseJsonList(raw) { o ->
            UserScriptEntry(
                id = o.getString("id"),
                name = o.optString("name"),
                matchPattern = o.optString("matchPattern", "*"),
                jsCode = o.optString("jsCode"),
                enabled = o.optBoolean("enabled", true)
            )
        }
    }

    fun saveUserScripts(items: List<UserScriptEntry>) {
        val arr = JSONArray()
        items.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("matchPattern", s.matchPattern)
                    .put("jsCode", s.jsCode)
                    .put("enabled", s.enabled)
            )
        }
        prefs.edit().putString(KEY_USER_SCRIPTS, arr.toString()).apply()
    }

    data class BackupImportPayload(
        val ok: Boolean,
        val tabs: List<BrowserTab>? = null,
        val tabGroups: List<TabGroup>? = null,
        val archivedTabs: List<ArchivedTabEntry>? = null,
        val archivedGroups: List<ArchivedTabGroup>? = null,
        val cookiesJson: JSONObject? = null,
        val storageJson: JSONObject? = null
    )

    fun exportBackupJson(
        selectedCategories: Set<BackupCategory> = BackupCategory.entries.toSet(),
        tabs: List<BrowserTab> = emptyList(),
        tabGroups: List<TabGroup> = emptyList(),
        archivedTabs: List<ArchivedTabEntry> = emptyList(),
        archivedGroups: List<ArchivedTabGroup> = emptyList(),
        cookiesJson: JSONObject = JSONObject(),
        storageJson: JSONObject = JSONObject()
    ): String {
        val root = JSONObject()
            .put("version", 2)
            .put("profile", activeProfile.id)

        if (BackupCategory.SETTINGS in selectedCategories) {
            root
                .put("toolbarStyle", loadToolbarStyle().name)
                .put("searchEngine", loadSearchEngine().name)
                .put("themeMode", loadThemeMode().name)
                .put("useDynamicColor", loadUseDynamicColor())
                .put("colorPalette", loadColorPalette().name)
                .put("forceDarkWeb", loadForceDarkWeb())
                .put("httpsOnlyMode", loadHttpsOnlyMode())
                .put("globalJsEnabled", loadJavaScriptEnabled())
                .put("adBlockEnabled", loadAdBlockEnabled())
                .put("textZoomPercent", loadTextZoomPercent())
                .put("globalDesktopMode", loadGlobalDesktopMode())
                .put("downloadSettings", JSONObject(prefs.getString(KEY_DOWNLOAD_SETTINGS, "{}") ?: "{}"))
                .put("extraSettings", JSONObject(prefs.getString(KEY_EXTRA_SETTINGS, "{}") ?: "{}"))
                .put("homeCustomization", JSONObject(prefs.getString(KEY_HOME_CUSTOM, "{}") ?: "{}"))
                .put("sideWindowCustomization", JSONObject(prefs.getString(KEY_SIDE_WINDOW_CUSTOM, "{}") ?: "{}"))
                .put("toolbarCustomization", JSONObject(prefs.getString(KEY_TOOLBAR_CUSTOM, "{}") ?: "{}"))
                .put("contextHiddenOptions", JSONArray(prefs.getString(KEY_CONTEXT_HIDDEN, "[]") ?: "[]"))
                .put("favorites", JSONArray(prefs.getString(KEY_FAVORITES, "[]") ?: "[]"))
                .put("bookmarks", JSONArray(prefs.getString(KEY_BOOKMARKS, "[]") ?: "[]"))
        }

        if (BackupCategory.TABS in selectedCategories) {
            val arr = JSONArray()
            tabs.forEach { t ->
                arr.put(
                    JSONObject()
                        .put("id", t.id)
                        .put("title", t.title)
                        .put("url", t.url)
                        .put("isIncognito", t.isIncognito)
                        .put("desktopMode", t.desktopMode)
                        .put("pinned", t.pinned)
                        .put("groupId", t.groupId ?: JSONObject.NULL)
                )
            }
            root.put("tabs", arr)
        }

        if (BackupCategory.TAB_GROUPS in selectedCategories) {
            val arr = JSONArray()
            tabGroups.forEach { g ->
                arr.put(
                    JSONObject()
                        .put("id", g.id)
                        .put("name", g.name)
                        .put("colorHex", g.colorHex)
                        .put("incognito", g.incognito)
                        .put("collapsed", g.collapsed)
                )
            }
            root.put("tabGroups", arr)
        }

        if (BackupCategory.ARCHIVED_TABS in selectedCategories) {
            val tArr = JSONArray()
            archivedTabs.forEach { tArr.put(encodeArchivedTab(it)) }
            root.put("archivedTabs", tArr)
            val gArr = JSONArray()
            archivedGroups.forEach { g ->
                val inner = JSONArray()
                g.tabs.forEach { inner.put(encodeArchivedTab(it)) }
                gArr.put(
                    JSONObject()
                        .put("id", g.id)
                        .put("name", g.name)
                        .put("colorHex", g.colorHex)
                        .put("incognito", g.incognito)
                        .put("archivedAtMs", g.archivedAtMs)
                        .put("tabs", inner)
                )
            }
            root.put("archivedGroups", gArr)
        }

        if (BackupCategory.AD_BLOCKER_RULES in selectedCategories) {
            root.put("customFilters", JSONArray(prefs.getString(KEY_CUSTOM_FILTERS, "[]") ?: "[]"))
        }

        if (BackupCategory.SITE_RULES in selectedCategories) {
            root.put("siteConfigs", JSONArray(prefs.getString(KEY_SITE_CONFIGS, "[]") ?: "[]"))
            root.put("blockedSites", JSONArray(prefs.getString(KEY_BLOCKED_SITES, "[]") ?: "[]"))
            root.put("dataSaverDisabledSites", JSONArray(prefs.getString(KEY_DATASAVER_DISABLED_SITES, "[]") ?: "[]"))
        }

        if (BackupCategory.BLOCKED_ELEMENTS in selectedCategories) {
            root.put("elementRules", JSONArray(prefs.getString(KEY_BLOCKED_ELEMENTS, "[]") ?: "[]"))
        }

        if (BackupCategory.COOKIES in selectedCategories) {
            root.put("cookies", cookiesJson)
        }

        if (BackupCategory.WEBSITE_STORAGE in selectedCategories) {
            root.put("websiteStorage", storageJson)
        }

        return root.toString(2)
    }

    fun inspectBackupCategories(raw: String): Set<BackupCategory>? {
        return try {
            val root = JSONObject(raw)
            buildSet {
                if (root.has("tabs")) add(BackupCategory.TABS)
                if (root.has("tabGroups")) add(BackupCategory.TAB_GROUPS)
                if (root.has("archivedTabs") || root.has("archivedGroups")) add(BackupCategory.ARCHIVED_TABS)
                if (root.has("customFilters")) add(BackupCategory.AD_BLOCKER_RULES)
                if (root.has("siteConfigs") || root.has("blockedSites") || root.has("dataSaverDisabledSites")) {
                    add(BackupCategory.SITE_RULES)
                }
                if (root.has("elementRules")) add(BackupCategory.BLOCKED_ELEMENTS)
                if (root.has("cookies")) add(BackupCategory.COOKIES)
                if (root.has("websiteStorage")) add(BackupCategory.WEBSITE_STORAGE)
                if (
                    root.has("toolbarStyle") || root.has("searchEngine") || root.has("themeMode") ||
                    root.has("downloadSettings") || root.has("extraSettings") || root.has("toolbarCustomization") ||
                    root.has("homeCustomization") || root.has("sideWindowCustomization") ||
                    root.has("favorites") || root.has("bookmarks")
                ) {
                    add(BackupCategory.SETTINGS)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun importBackupJson(
        raw: String,
        selectedCategories: Set<BackupCategory> = BackupCategory.entries.toSet()
    ): BackupImportPayload {
        return try {
            val root = JSONObject(raw)
            val editor = prefs.edit()

            if (BackupCategory.SETTINGS in selectedCategories) {
                root.optString("toolbarStyle").takeIf { it.isNotBlank() }?.let { editor.putString(KEY_TOOLBAR_STYLE, it) }
                root.optString("searchEngine").takeIf { it.isNotBlank() }?.let { editor.putString(KEY_SEARCH_ENGINE, it) }
                root.optString("themeMode").takeIf { it.isNotBlank() }?.let { editor.putString(KEY_THEME_MODE, it) }
                if (root.has("useDynamicColor")) editor.putBoolean(KEY_USE_DYNAMIC_COLOR, root.getBoolean("useDynamicColor"))
                root.optString("colorPalette").takeIf { it.isNotBlank() }?.let { editor.putString(KEY_COLOR_PALETTE, it) }
                if (root.has("forceDarkWeb")) editor.putBoolean(KEY_FORCE_DARK_WEB, root.getBoolean("forceDarkWeb"))
                if (root.has("httpsOnlyMode")) editor.putBoolean(KEY_HTTPS_ONLY, root.getBoolean("httpsOnlyMode"))
                if (root.has("globalJsEnabled")) editor.putBoolean(KEY_JS_ENABLED, root.getBoolean("globalJsEnabled"))
                if (root.has("adBlockEnabled")) editor.putBoolean(KEY_ADBLOCK_ENABLED, root.getBoolean("adBlockEnabled"))
                if (root.has("textZoomPercent")) editor.putInt(KEY_TEXT_ZOOM, root.getInt("textZoomPercent").coerceIn(50, 200))
                if (root.has("globalDesktopMode")) editor.putBoolean(KEY_GLOBAL_DESKTOP_MODE, root.getBoolean("globalDesktopMode"))
                root.optJSONObject("downloadSettings")?.let { editor.putString(KEY_DOWNLOAD_SETTINGS, it.toString()) }
                root.optJSONObject("extraSettings")?.let { editor.putString(KEY_EXTRA_SETTINGS, it.toString()) }
                root.optJSONObject("homeCustomization")?.let { editor.putString(KEY_HOME_CUSTOM, it.toString()) }
                root.optJSONObject("sideWindowCustomization")?.let { editor.putString(KEY_SIDE_WINDOW_CUSTOM, it.toString()) }
                root.optJSONObject("toolbarCustomization")?.let { editor.putString(KEY_TOOLBAR_CUSTOM, it.toString()) }
                root.optJSONArray("contextHiddenOptions")?.let { editor.putString(KEY_CONTEXT_HIDDEN, it.toString()) }
                root.optJSONArray("favorites")?.let { editor.putString(KEY_FAVORITES, it.toString()) }
                root.optJSONArray("bookmarks")?.let { editor.putString(KEY_BOOKMARKS, it.toString()) }
            }

            if (BackupCategory.AD_BLOCKER_RULES in selectedCategories) {
                root.optJSONArray("customFilters")?.let { editor.putString(KEY_CUSTOM_FILTERS, it.toString()) }
            }

            if (BackupCategory.SITE_RULES in selectedCategories) {
                root.optJSONArray("siteConfigs")?.let { editor.putString(KEY_SITE_CONFIGS, it.toString()) }
                root.optJSONArray("blockedSites")?.let { editor.putString(KEY_BLOCKED_SITES, it.toString()) }
                root.optJSONArray("dataSaverDisabledSites")?.let { editor.putString(KEY_DATASAVER_DISABLED_SITES, it.toString()) }
            }

            if (BackupCategory.BLOCKED_ELEMENTS in selectedCategories) {
                root.optJSONArray("elementRules")?.let { editor.putString(KEY_BLOCKED_ELEMENTS, it.toString()) }
            }

            val parsedTabs: List<BrowserTab>? = if (BackupCategory.TABS in selectedCategories && root.has("tabs")) {
                val arr = root.optJSONArray("tabs") ?: JSONArray()
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val gid = if (o.isNull("groupId")) null else o.optString("groupId").takeIf { it.isNotBlank() }
                        add(
                            BrowserTab(
                                id = nextId(),
                                title = o.optString("title", "New tab"),
                                url = o.optString("url", ""),
                                isIncognito = o.optBoolean("isIncognito", false),
                                desktopMode = o.optBoolean("desktopMode", false),
                                pinned = o.optBoolean("pinned", false),
                                groupId = gid
                            )
                        )
                    }
                }
            } else null

            val parsedTabGroups: List<TabGroup>? = if (BackupCategory.TAB_GROUPS in selectedCategories && root.has("tabGroups")) {
                val arr = root.optJSONArray("tabGroups") ?: JSONArray()
                val list = buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            TabGroup(
                                id = o.optString("id").ifBlank { "grp_${nextId()}" },
                                name = o.optString("name", "Group"),
                                colorHex = o.optLong("colorHex", 0xFF60A5FA),
                                incognito = o.optBoolean("incognito", false),
                                collapsed = o.optBoolean("collapsed", false)
                            )
                        )
                    }
                }
                editor.putString(KEY_TAB_GROUPS, arr.toString())
                list
            } else null

            val parsedArchivedTabs: List<ArchivedTabEntry>? = if (BackupCategory.ARCHIVED_TABS in selectedCategories && root.has("archivedTabs")) {
                val arr = root.optJSONArray("archivedTabs") ?: JSONArray()
                editor.putString(KEY_ARCHIVED_TABS, arr.toString())
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(parseArchivedTab(o))
                    }
                }
            } else null

            val parsedArchivedGroups: List<ArchivedTabGroup>? = if (BackupCategory.ARCHIVED_TABS in selectedCategories && root.has("archivedGroups")) {
                val arr = root.optJSONArray("archivedGroups") ?: JSONArray()
                editor.putString(KEY_ARCHIVED_GROUPS, arr.toString())
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val tArr = o.optJSONArray("tabs") ?: JSONArray()
                        val inner = buildList<ArchivedTabEntry>(tArr.length()) {
                            for (j in 0 until tArr.length()) {
                                val tObj = tArr.optJSONObject(j) ?: continue
                                add(parseArchivedTab(tObj))
                            }
                        }
                        add(
                            ArchivedTabGroup(
                                id = o.optString("id").ifBlank { "agrp_${nextId()}" },
                                name = o.optString("name", "Group"),
                                colorHex = o.optLong("colorHex", 0xFF60A5FA),
                                incognito = o.optBoolean("incognito", false),
                                tabs = inner,
                                archivedAtMs = o.optLong("archivedAtMs", 0L)
                            )
                        )
                    }
                }
            } else null

            val cookiesObj = if (BackupCategory.COOKIES in selectedCategories) root.optJSONObject("cookies") else null
            val storageObj = if (BackupCategory.WEBSITE_STORAGE in selectedCategories) root.optJSONObject("websiteStorage") else null

            editor.apply()
            BackupImportPayload(
                ok = true,
                tabs = parsedTabs,
                tabGroups = parsedTabGroups,
                archivedTabs = parsedArchivedTabs,
                archivedGroups = parsedArchivedGroups,
                cookiesJson = cookiesObj,
                storageJson = storageObj
            )
        } catch (_: Exception) {
            BackupImportPayload(ok = false)
        }
    }

    fun loadCustomFilterDomains(): List<String> {
        val raw = prefs.getString(KEY_CUSTOM_FILTERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val d = arr.optString(i).trim()
                    if (d.isNotEmpty()) add(d)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomFilterDomains(domains: List<String>) {
        val arr = JSONArray()
        domains.forEach { arr.put(it) }
        prefs.edit().putString(KEY_CUSTOM_FILTERS, arr.toString()).apply()
    }

    fun loadSiteConfigs(): Map<String, SiteConfig> {
        val raw = prefs.getString(KEY_SITE_CONFIGS, null) ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            buildMap(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val host = obj.optString("host").lowercase().trim()
                    if (host.isEmpty()) continue
                    val js = if (obj.has("js") && !obj.isNull("js")) obj.getBoolean("js") else null
                    val ab = if (obj.has("ab") && !obj.isNull("ab")) obj.getBoolean("ab") else null
                    put(host, SiteConfig(host = host, javascriptEnabled = js, adBlockEnabled = ab))
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveSiteConfigs(configs: Map<String, SiteConfig>) {
        val arr = JSONArray()
        configs.values.forEach { cfg ->
            val obj = JSONObject().put("host", cfg.host)
            if (cfg.javascriptEnabled != null) obj.put("js", cfg.javascriptEnabled)
            if (cfg.adBlockEnabled != null) obj.put("ab", cfg.adBlockEnabled)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_SITE_CONFIGS, arr.toString()).apply()
    }

    fun loadBlockedElementRules(): List<BlockedElementRule> {
        val raw = prefs.getString(KEY_BLOCKED_ELEMENTS, null) ?: return emptyList()
        return parseJsonList(raw) { obj ->
            BlockedElementRule(
                id = obj.getString("id"),
                host = obj.optString("host").lowercase(),
                cssSelector = obj.optString("cssSelector"),
                createdAtMs = obj.optLong("createdAtMs", 0L)
            )
        }.filter { it.host.isNotBlank() && it.cssSelector.isNotBlank() }
    }

    fun saveBlockedElementRules(rules: List<BlockedElementRule>) {
        val arr = JSONArray()
        rules.take(MAX_ELEMENT_RULES).forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("host", r.host)
                    .put("cssSelector", r.cssSelector)
                    .put("createdAtMs", r.createdAtMs)
            )
        }
        prefs.edit().putString(KEY_BLOCKED_ELEMENTS, arr.toString()).apply()
    }

    fun loadTabViewMode(): TabViewMode {
        val raw = prefs.getString(KEY_TAB_VIEW_MODE, TabViewMode.GRID.name)
        return TabViewMode.entries.firstOrNull { it.name == raw } ?: TabViewMode.GRID
    }
    fun saveTabViewMode(mode: TabViewMode) { prefs.edit().putString(KEY_TAB_VIEW_MODE, mode.name).apply() }

    fun loadTabSwitcherStyle(): TabSwitcherStyle {
        val raw = globalPrefs.getString(KEY_TAB_SWITCHER_STYLE, null)
            ?: prefs.getString(KEY_TAB_SWITCHER_STYLE, null)?.also { legacy ->
                globalPrefs.edit().putString(KEY_TAB_SWITCHER_STYLE, legacy).apply()
            }
            ?: TabSwitcherStyle.CLASSIC.name
        return TabSwitcherStyle.entries.firstOrNull { it.name == raw } ?: TabSwitcherStyle.CLASSIC
    }
    fun saveTabSwitcherStyle(style: TabSwitcherStyle) {
        globalPrefs.edit().putString(KEY_TAB_SWITCHER_STYLE, style.name).apply()
    }

    fun loadDownloadsViewMode(): DownloadsViewMode {
        val raw = prefs.getString(KEY_DOWNLOADS_VIEW_MODE, DownloadsViewMode.LIST.name)
        return DownloadsViewMode.entries.firstOrNull { it.name == raw } ?: DownloadsViewMode.LIST
    }
    fun saveDownloadsViewMode(mode: DownloadsViewMode) { prefs.edit().putString(KEY_DOWNLOADS_VIEW_MODE, mode.name).apply() }

    fun loadTextZoomPercent(): Int = prefs.getInt(KEY_TEXT_ZOOM, 100).coerceIn(50, 200)
    fun saveTextZoomPercent(percent: Int) { prefs.edit().putInt(KEY_TEXT_ZOOM, percent.coerceIn(50, 200)).apply() }

    fun loadGlobalDesktopMode(): Boolean = prefs.getBoolean(KEY_GLOBAL_DESKTOP_MODE, false)
    fun saveGlobalDesktopMode(enabled: Boolean) { prefs.edit().putBoolean(KEY_GLOBAL_DESKTOP_MODE, enabled).apply() }

    fun loadSavedPages(): List<SavedPageItem> {
        val raw = prefs.getString(KEY_SAVED_PAGES, null) ?: return emptyList()
        return parseJsonList(raw) { obj ->
            SavedPageItem(
                id = obj.getLong("id"),
                title = obj.optString("title", "Saved page"),
                url = obj.optString("url", ""),
                filePath = obj.optString("filePath", ""),
                sizeBytes = obj.optLong("sizeBytes", 0L),
                savedAtMs = obj.optLong("savedAtMs", 0L)
            )
        }
    }

    fun saveSavedPages(items: List<SavedPageItem>) {
        val array = JSONArray()
        items.take(MAX_SAVED_PAGES).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("url", item.url)
                    .put("filePath", item.filePath)
                    .put("sizeBytes", item.sizeBytes)
                    .put("savedAtMs", item.savedAtMs)
            )
        }
        prefs.edit().putString(KEY_SAVED_PAGES, array.toString()).apply()
    }

    fun loadTabGroups(): List<TabGroup> {
        val raw = prefs.getString(KEY_TAB_GROUPS, null) ?: return emptyList()
        return parseJsonList(raw) { obj ->
            TabGroup(
                id = obj.getString("id"),
                name = obj.getString("name"),
                colorHex = obj.optLong("colorHex", TAB_GROUP_COLORS.first().hex),
                incognito = obj.optBoolean("incognito", false),
                collapsed = obj.optBoolean("collapsed", false)
            )
        }
    }

    fun saveTabGroups(items: List<TabGroup>) {
        val array = JSONArray()
        items.forEach { group ->
            array.put(
                JSONObject()
                    .put("id", group.id)
                    .put("name", group.name)
                    .put("colorHex", group.colorHex)
                    .put("incognito", group.incognito)
                    .put("collapsed", group.collapsed)
            )
        }
        prefs.edit().putString(KEY_TAB_GROUPS, array.toString()).apply()
    }

    fun loadArchivedTabs(): List<ArchivedTabEntry> {
        val raw = prefs.getString(KEY_ARCHIVED_TABS, null) ?: return emptyList()
        return parseJsonList(raw) { obj -> parseArchivedTab(obj) }
    }

    fun saveArchivedTabs(items: List<ArchivedTabEntry>) {
        val array = JSONArray()
        items.take(MAX_ARCHIVED_ITEMS).forEach { array.put(encodeArchivedTab(it)) }
        prefs.edit().putString(KEY_ARCHIVED_TABS, array.toString()).apply()
    }

    fun loadArchivedGroups(): List<ArchivedTabGroup> {
        val raw = prefs.getString(KEY_ARCHIVED_GROUPS, null) ?: return emptyList()
        return parseJsonList(raw) { obj ->
            val tabsArray = obj.optJSONArray("tabs") ?: JSONArray()
            val tabs = buildList(tabsArray.length()) {
                for (i in 0 until tabsArray.length()) {
                    add(parseArchivedTab(tabsArray.getJSONObject(i)))
                }
            }
            ArchivedTabGroup(
                id = obj.getString("id"),
                name = obj.getString("name"),
                colorHex = obj.optLong("colorHex", TAB_GROUP_COLORS.first().hex),
                incognito = obj.optBoolean("incognito", false),
                tabs = tabs,
                archivedAtMs = obj.optLong("archivedAtMs", 0L)
            )
        }
    }

    fun saveArchivedGroups(items: List<ArchivedTabGroup>) {
        val array = JSONArray()
        items.take(MAX_ARCHIVED_GROUPS).forEach { group ->
            val tabsArray = JSONArray()
            group.tabs.forEach { tabsArray.put(encodeArchivedTab(it)) }
            array.put(
                JSONObject()
                    .put("id", group.id)
                    .put("name", group.name)
                    .put("colorHex", group.colorHex)
                    .put("incognito", group.incognito)
                    .put("tabs", tabsArray)
                    .put("archivedAtMs", group.archivedAtMs)
            )
        }
        prefs.edit().putString(KEY_ARCHIVED_GROUPS, array.toString()).apply()
    }

    fun loadFavorites(): List<FavoriteSite> {
        val raw = prefs.getString(KEY_FAVORITES, null) ?: return defaultFavorites()
        return parseJsonList(raw) { obj ->
            FavoriteSite(
                id = obj.getLong("id"),
                title = obj.getString("title"),
                url = obj.getString("url")
            )
        }.ifEmpty { defaultFavorites() }
    }

    fun saveFavorites(items: List<FavoriteSite>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("id", item.id).put("title", item.title).put("url", item.url))
        }
        prefs.edit().putString(KEY_FAVORITES, array.toString()).apply()
    }

    fun loadBookmarks(): List<BookmarkItem> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return parseJsonList(raw) { obj ->
            BookmarkItem(
                id = obj.getLong("id"),
                title = obj.getString("title"),
                url = obj.getString("url"),
                createdAt = obj.optLong("createdAt", 0L)
            )
        }
    }

    fun saveBookmarks(items: List<BookmarkItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("url", item.url)
                    .put("createdAt", item.createdAt)
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS, array.toString()).apply()
    }

    fun loadHistory(): List<HistoryItem> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return parseJsonList(raw) { obj ->
            HistoryItem(
                id = obj.getLong("id"),
                title = obj.getString("title"),
                url = obj.getString("url"),
                visitedAt = obj.optLong("visitedAt", 0L)
            )
        }
    }

    fun saveHistory(items: List<HistoryItem>) {
        val array = JSONArray()
        items.take(MAX_HISTORY_ITEMS).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("url", item.url)
                    .put("visitedAt", item.visitedAt)
            )
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    fun loadDownloads(): List<DownloadItem> {
        val raw = prefs.getString(KEY_DOWNLOADS, null) ?: return emptyList()
        return parseJsonList(raw) { obj ->
            val partsArr = obj.optJSONArray("partsProgress")
            val parts = if (partsArr != null) {
                buildList(partsArr.length()) {
                    for (i in 0 until partsArr.length()) {
                        add(partsArr.optDouble(i, 0.0).toFloat())
                    }
                }
            } else emptyList()
            DownloadItem(
                id = obj.getLong("id"),
                fileName = obj.getString("fileName"),
                url = obj.getString("url"),
                systemDownloadId = obj.optLong("systemDownloadId", -1L),
                createdAt = obj.optLong("createdAt", 0L),
                mimeType = obj.optString("mimeType", ""),
                status = obj.optString("status", DownloadItem.STATUS_COMPLETED),
                downloadedBytes = obj.optLong("downloadedBytes", 0L),
                totalBytes = obj.optLong("totalBytes", 0L),
                speedBytesPerSec = obj.optLong("speedBytesPerSec", 0L),
                filePath = obj.optString("filePath", "/storage/emulated/0/Download/Breeze"),
                scheduledAtMs = obj.optLong("scheduledAtMs", 0L),
                scheduleTime = obj.optString("scheduleTime", ""),
                partsProgress = parts,
                resumable = obj.optBoolean("resumable", true),
                customParts = obj.optInt("customParts", 8),
                retryLimit = obj.optInt("retryLimit", 3),
                speedLimitKBps = obj.optInt("speedLimitKBps", 0),
                fileExt = obj.optString("fileExt", "")
            )
        }
    }

    fun saveDownloads(items: List<DownloadItem>) {
        val array = JSONArray()
        items.take(MAX_DOWNLOAD_ITEMS).forEach { item ->
            val partsArr = JSONArray()
            item.partsProgress.forEach { partsArr.put(it.toDouble()) }
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("fileName", item.fileName)
                    .put("url", item.url)
                    .put("systemDownloadId", item.systemDownloadId)
                    .put("createdAt", item.createdAt)
                    .put("mimeType", item.mimeType)
                    .put("status", item.status)
                    .put("downloadedBytes", item.downloadedBytes)
                    .put("totalBytes", item.totalBytes)
                    .put("speedBytesPerSec", item.speedBytesPerSec)
                    .put("filePath", item.filePath)
                    .put("scheduledAtMs", item.scheduledAtMs)
                    .put("scheduleTime", item.scheduleTime)
                    .put("partsProgress", partsArr)
                    .put("resumable", item.resumable)
                    .put("customParts", item.customParts)
                    .put("retryLimit", item.retryLimit)
                    .put("speedLimitKBps", item.speedLimitKBps)
                    .put("fileExt", item.fileExt)
            )
        }
        prefs.edit().putString(KEY_DOWNLOADS, array.toString()).apply()
    }

    fun loadHomeCustomization(): HomeCustomizationState {
        val raw = prefs.getString(KEY_HOME_CUSTOM, null) ?: return HomeCustomizationState()
        return try {
            val o = JSONObject(raw)
            val sArr = o.optJSONArray("enabledShortcuts")
            val shortcuts = if (sArr != null) {
                buildList {
                    for (i in 0 until sArr.length()) {
                        HomeShortcutId.entries.firstOrNull { it.name == sArr.optString(i) }?.let(::add)
                    }
                }
            } else HomeCustomizationState().enabledShortcuts
            HomeCustomizationState(
                hideAppIcon = o.optBoolean("hideAppIcon", false),
                hideAppName = o.optBoolean("hideAppName", false),
                hideSearchBar = o.optBoolean("hideSearchBar", false),
                hideFavorites = o.optBoolean("hideFavorites", false),
                showDateTime = o.optBoolean("showDateTime", true),
                showMicIcon = o.optBoolean("showMicIcon", true),
                showLensIcon = o.optBoolean("showLensIcon", true),
                enabledShortcuts = shortcuts,
                shortcutsLayout = TileLayoutStyle.entries.firstOrNull { it.name == o.optString("shortcutsLayout") } ?: TileLayoutStyle.ROUND,
                shortcutsColored = o.optBoolean("shortcutsColored", false),
                favoritesLayout = TileLayoutStyle.entries.firstOrNull { it.name == o.optString("favoritesLayout") } ?: TileLayoutStyle.ROUND,
                favoritesColored = o.optBoolean("favoritesColored", false),
                favoriteIconStyle = FavoriteIconStyle.entries.firstOrNull { it.name == o.optString("favoriteIconStyle") } ?: FavoriteIconStyle.GENERIC_TEXT,
                showRecentActivity = o.optBoolean("showRecentActivity", true)
            )
        } catch (_: Exception) { HomeCustomizationState() }
    }

    fun saveHomeCustomization(s: HomeCustomizationState) {
        val arr = JSONArray()
        s.enabledShortcuts.forEach { arr.put(it.name) }
        val o = JSONObject()
            .put("hideAppIcon", s.hideAppIcon)
            .put("hideAppName", s.hideAppName)
            .put("hideSearchBar", s.hideSearchBar)
            .put("hideFavorites", s.hideFavorites)
            .put("showDateTime", s.showDateTime)
            .put("showMicIcon", s.showMicIcon)
            .put("showLensIcon", s.showLensIcon)
            .put("enabledShortcuts", arr)
            .put("shortcutsLayout", s.shortcutsLayout.name)
            .put("shortcutsColored", s.shortcutsColored)
            .put("favoritesLayout", s.favoritesLayout.name)
            .put("favoritesColored", s.favoritesColored)
            .put("favoriteIconStyle", s.favoriteIconStyle.name)
            .put("showRecentActivity", s.showRecentActivity)
        prefs.edit().putString(KEY_HOME_CUSTOM, o.toString()).apply()
    }

    fun loadHiddenContextOptions(): Set<ContextMenuOption> {
        val raw = prefs.getString(KEY_CONTEXT_HIDDEN, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    ContextMenuOption.entries.firstOrNull { it.name == arr.optString(i) }?.let(::add)
                }
            }
        } catch (_: Exception) { emptySet() }
    }

    fun saveHiddenContextOptions(hidden: Set<ContextMenuOption>) {
        val arr = JSONArray()
        hidden.forEach { arr.put(it.name) }
        prefs.edit().putString(KEY_CONTEXT_HIDDEN, arr.toString()).apply()
    }

    fun loadSideWindowCustomization(): SideWindowCustomizationState {
        val raw = prefs.getString(KEY_SIDE_WINDOW_CUSTOM, null) ?: return SideWindowCustomizationState()
        return try {
            val o = JSONObject(raw)
            val hArr = o.optJSONArray("hiddenOptions")
            val hidden = if (hArr != null) {
                buildSet {
                    for (i in 0 until hArr.length()) {
                        SideWindowOption.entries.firstOrNull { it.name == hArr.optString(i) }?.let(::add)
                    }
                }
            } else emptySet()
            val scArr = o.optJSONArray("topShortcuts")
            val shortcuts = if (scArr != null) {
                buildList {
                    for (i in 0 until scArr.length()) {
                        SideWindowShortcutId.entries.firstOrNull { it.name == scArr.optString(i) }?.let(::add)
                    }
                }.take(8)
            } else SideWindowCustomizationState().topShortcuts
            val layout = SideWindowShortcutLayout.entries.firstOrNull { it.name == o.optString("shortcutLayout") }
                ?: SideWindowShortcutLayout.MATERIAL
            SideWindowCustomizationState(hiddenOptions = hidden, topShortcuts = shortcuts, shortcutLayout = layout)
        } catch (_: Exception) { SideWindowCustomizationState() }
    }

    fun saveSideWindowCustomization(s: SideWindowCustomizationState) {
        val hArr = JSONArray(); s.hiddenOptions.forEach { hArr.put(it.name) }
        val scArr = JSONArray(); s.topShortcuts.take(8).forEach { scArr.put(it.name) }
        val o = JSONObject()
            .put("hiddenOptions", hArr)
            .put("topShortcuts", scArr)
            .put("shortcutLayout", s.shortcutLayout.name)
        prefs.edit().putString(KEY_SIDE_WINDOW_CUSTOM, o.toString()).apply()
    }

    fun loadToolbarCustomization(): ToolbarCustomizationState {
        val raw = prefs.getString(KEY_TOOLBAR_CUSTOM, null) ?: return ToolbarCustomizationState()
        return try {
            val o = JSONObject(raw)
            ToolbarCustomizationState(
                hideToolbarOnScroll = o.optBoolean("hideToolbarOnScroll", false),
                enableTabBar = o.optBoolean("enableTabBar", false),
                showDownloadIcon = o.optBoolean("showDownloadIcon", false),
                showBackForwardIcons = o.optBoolean("showBackForwardIcons", false),
                showSaveIcon = o.optBoolean("showSaveIcon", false),
                showHistoryIcon = o.optBoolean("showHistoryIcon", false)
            )
        } catch (_: Exception) { ToolbarCustomizationState() }
    }

    fun saveToolbarCustomization(s: ToolbarCustomizationState) {
        val o = JSONObject()
            .put("hideToolbarOnScroll", s.hideToolbarOnScroll)
            .put("enableTabBar", s.enableTabBar)
            .put("showDownloadIcon", s.showDownloadIcon)
            .put("showBackForwardIcons", s.showBackForwardIcons)
            .put("showSaveIcon", s.showSaveIcon)
            .put("showHistoryIcon", s.showHistoryIcon)
        prefs.edit().putString(KEY_TOOLBAR_CUSTOM, o.toString()).apply()
    }

    fun loadStringSet(keyName: String): Set<String> {
        val raw = prefs.getString(keyName, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
            }
        } catch (_: Exception) { emptySet() }
    }

    fun saveStringSet(keyName: String, values: Set<String>) {
        val arr = JSONArray(); values.forEach { arr.put(it) }
        prefs.edit().putString(keyName, arr.toString()).apply()
    }

    fun loadBlockedSites(): Set<String> = loadStringSet(KEY_BLOCKED_SITES)
    fun saveBlockedSites(sites: Set<String>) = saveStringSet(KEY_BLOCKED_SITES, sites)

    fun loadDataSaverDisabledSites(): Set<String> = loadStringSet(KEY_DATASAVER_DISABLED_SITES)
    fun saveDataSaverDisabledSites(sites: Set<String>) = saveStringSet(KEY_DATASAVER_DISABLED_SITES, sites)

    fun nextId(): Long {
        val next = globalPrefs.getLong(KEY_NEXT_ID, 200L) + 1L
        globalPrefs.edit().putLong(KEY_NEXT_ID, next).apply()
        return next
    }

    private fun parseArchivedTab(obj: JSONObject): ArchivedTabEntry = ArchivedTabEntry(
        id = obj.getString("id"),
        title = obj.optString("title", "Tab"),
        url = obj.optString("url", ""),
        isIncognito = obj.optBoolean("isIncognito", false),
        isDesktopMode = obj.optBoolean("isDesktopMode", false),
        archivedAtMs = obj.optLong("archivedAtMs", 0L)
    )

    private fun encodeArchivedTab(item: ArchivedTabEntry): JSONObject = JSONObject()
        .put("id", item.id)
        .put("title", item.title)
        .put("url", item.url)
        .put("isIncognito", item.isIncognito)
        .put("isDesktopMode", item.isDesktopMode)
        .put("archivedAtMs", item.archivedAtMs)

    private inline fun <T> parseJsonList(raw: String, mapper: (JSONObject) -> T): List<T> {
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    add(mapper(array.getJSONObject(i)))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun defaultFavorites(): List<FavoriteSite> = listOf(
        FavoriteSite(id = 1L, title = "Google", url = "https://www.google.com"),
        FavoriteSite(id = 2L, title = "YouTube", url = "https://m.youtube.com"),
        FavoriteSite(id = 3L, title = "Wikipedia", url = "https://en.m.wikipedia.org"),
        FavoriteSite(id = 4L, title = "GitHub", url = "https://github.com"),
        FavoriteSite(id = 5L, title = "Reddit", url = "https://www.reddit.com"),
        FavoriteSite(id = 6L, title = "News", url = "https://news.google.com")
    )

    private companion object {
        const val GLOBAL_PREFS_NAME = "breeze_browser_global"
        const val PERSONAL_PREFS_NAME = "breeze_browser_prefs"
        const val KEY_ACTIVE_PROFILE = "active_profile"
        const val KEY_PROFILES_LIST = "profiles_list"
        const val KEY_OPEN_TABS = "open_tabs"
        const val KEY_ACTIVE_TAB_ID = "active_tab_id"
        const val KEY_SITE_PERMISSIONS = "site_permissions"
        const val KEY_TOOLBAR_STYLE = "toolbar_style"
        const val KEY_SEARCH_ENGINE = "search_engine"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_USE_DYNAMIC_COLOR = "use_dynamic_color"
        const val KEY_COLOR_PALETTE = "color_palette"
        const val KEY_FORCE_DARK_WEB = "force_dark_web"
        const val KEY_HTTPS_ONLY = "https_only_mode"
        const val KEY_JS_ENABLED = "javascript_enabled"
        const val KEY_ADBLOCK_ENABLED = "adblock_enabled"
        const val KEY_BLOCKED_ADS_COUNT = "blocked_ads_count"
        const val KEY_DOWNLOAD_SETTINGS = "download_settings"
        const val KEY_EXTRA_SETTINGS = "extra_settings"
        const val KEY_HOME_CUSTOM = "home_customization"
        const val KEY_CONTEXT_HIDDEN = "context_hidden_options"
        const val KEY_SIDE_WINDOW_CUSTOM = "side_window_customization"
        const val KEY_TOOLBAR_CUSTOM = "toolbar_customization"
        const val KEY_BLOCKED_SITES = "blocked_open_sites"
        const val KEY_DATASAVER_DISABLED_SITES = "datasaver_disabled_sites"
        const val KEY_CREDENTIALS = "saved_credentials"
        const val KEY_USER_SCRIPTS = "user_scripts"
        const val KEY_CUSTOM_FILTERS = "custom_filter_domains"
        const val KEY_SITE_CONFIGS = "site_configs"
        const val KEY_BLOCKED_ELEMENTS = "blocked_element_rules"
        const val KEY_TAB_VIEW_MODE = "tab_view_mode"
        const val KEY_TAB_SWITCHER_STYLE = "tab_switcher_style"
        const val KEY_DOWNLOADS_VIEW_MODE = "downloads_view_mode"
        const val KEY_FAVORITES = "favorites"
        const val KEY_BOOKMARKS = "bookmarks"
        const val KEY_HISTORY = "history"
        const val KEY_DOWNLOADS = "downloads"
        const val KEY_TEXT_ZOOM = "text_zoom_percent"
        const val KEY_GLOBAL_DESKTOP_MODE = "global_desktop_mode"
        const val KEY_SAVED_PAGES = "saved_pages"
        const val KEY_TAB_GROUPS = "tab_groups"
        const val KEY_ARCHIVED_TABS = "archived_tabs"
        const val KEY_ARCHIVED_GROUPS = "archived_groups"
        const val KEY_NEXT_ID = "next_id"
        const val MAX_HISTORY_ITEMS = 120
        const val MAX_OPEN_TABS = 80
        const val MAX_DOWNLOAD_ITEMS = 120
        const val MAX_ARCHIVED_ITEMS = 100
        const val MAX_ARCHIVED_GROUPS = 40
        const val MAX_SAVED_PAGES = 60
        const val MAX_ELEMENT_RULES = 200
    }
}
