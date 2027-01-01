package app.breeze.browser.data

import android.content.Context
import android.content.SharedPreferences
import app.breeze.browser.browser.adblock.AdBlockCustomConfig
import app.breeze.browser.browser.adblock.AdBlockPreset
import app.breeze.browser.browser.adblock.AdBlockSubscriptionCategory
import app.breeze.browser.browser.adblock.AdBlockSubscriptionSource
import app.breeze.browser.browser.adblock.FilterSubscriptionManager
import app.breeze.browser.browser.privacy.ClearDataSelection
import app.breeze.browser.browser.privacy.MixedContentPolicy
import app.breeze.browser.browser.privacy.PermissionDecision
import app.breeze.browser.browser.privacy.PrivacyPreset
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.ReferrerPolicyMode
import app.breeze.browser.browser.privacy.SitePermissionRecord
import app.breeze.browser.browser.privacy.SitePermissionType
import app.breeze.browser.browser.privacy.SitePrivacyOverride
import app.breeze.browser.browser.privacy.SiteSecurityValidator
import app.breeze.browser.browser.privacy.SiteSettingsPolicyConfig
import app.breeze.browser.browser.security.AndroidKeystoreVaultCrypto
import app.breeze.browser.browser.security.CredentialVaultCodec
import app.breeze.browser.browser.security.PasswordPinManager
import app.breeze.browser.browser.security.PasswordUnlockMethod
import app.breeze.browser.browser.security.PinVerificationResult
import app.breeze.browser.browser.security.VaultLoadResult
import app.breeze.browser.browser.security.VaultStatus
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight, reflection-free persistence backed by SharedPreferences + org.json.
 * Profiles (Personal, Work, Study) each have their own isolated SharedPreferences namespace.
 */
class BrowserStore(private val context: Context) {

    private val globalPrefs: SharedPreferences =
        context.getSharedPreferences(GLOBAL_PREFS_NAME, Context.MODE_PRIVATE)

    var activeProfile: BrowserProfile = BrowserProfile.PERSONAL
        private set

    private var prefs: SharedPreferences

    init {
        val loaded = loadActiveProfile()
        activeProfile = loaded
        prefs = prefsFor(loaded)
    }

    private fun prefsNameFor(profileId: String): String =
        if (profileId == BrowserProfile.PERSONAL.id) PERSONAL_PREFS_NAME
        else "breeze_browser_prefs_$profileId"

    private fun prefsFor(profile: BrowserProfile): SharedPreferences =
        context.getSharedPreferences(prefsNameFor(profile.id), Context.MODE_PRIVATE)

    fun loadProfiles(): List<BrowserProfile> {
        val raw = globalPrefs.getString(KEY_PROFILES_LIST, null)
        if (raw.isNullOrBlank()) {
            val defaults = BrowserProfile.defaultProfiles
            persistProfilesRaw(defaults)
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
                            BrowserProfile.PERSONAL.id -> "none"
                            BrowserProfile.WORK.id -> "forest"
                            BrowserProfile.STUDY.id -> "lavender"
                            else -> "none"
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

    private fun persistProfilesRaw(profiles: List<BrowserProfile>) {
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
    }

    fun saveProfiles(profiles: List<BrowserProfile>) {
        val regularOnly = profiles.filterNot { it.isGuest }
        persistProfilesRaw(regularOnly)
        val currentId = activeProfile.id
        if (!activeProfile.isGuest) {
            regularOnly.firstOrNull { it.id == currentId }?.let { activeProfile = it }
        }
    }

    fun loadActiveProfile(): BrowserProfile {
        val profiles = loadProfiles()
        val raw = globalPrefs.getString(KEY_ACTIVE_PROFILE, BrowserProfile.PERSONAL.id)
        return profiles.firstOrNull { it.id == raw } ?: profiles.first()
    }

    fun switchProfile(profile: BrowserProfile) {
        if (profile.isGuest) return
        activeProfile = profile
        globalPrefs.edit().putString(KEY_ACTIVE_PROFILE, profile.id).apply()
        prefs = prefsFor(profile)
    }

    /**
     * Switches BrowserStore's active prefs namespace to a disposable temporary SharedPreferences
     * file for an isolated Guest session WITHOUT modifying KEY_ACTIVE_PROFILE or any regular
     * profile data.
     */
    fun enterGuestMode(prefsName: String) {
        activeProfile = BrowserProfile.GUEST
        prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    }

    /**
     * Exits Guest mode and restores the specified regular profile's prefs without persisting
     * any Guest data.
     */
    fun exitGuestMode(restoreProfile: BrowserProfile) {
        activeProfile = restoreProfile
        prefs = prefsFor(restoreProfile)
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
        AndroidKeystoreVaultCrypto(vaultAliasForProfile(profileId)).deleteKey()
        ProfileMediaHelper.deleteAllMediaForProfile(context, profileId)
    }

    fun loadOpenTabs(): List<BrowserTab> {
        val raw = prefs.getString(KEY_OPEN_TABS, null) ?: return emptyList()
        return parseJsonList(raw) { o ->
            val gid = if (o.isNull("groupId")) null else o.optString("groupId").takeIf { it.isNotBlank() }
            val url = o.optString("url", "")
            val defaultProv = if (url.isBlank()) TabProvenance.HOME else TabProvenance.USER_ENTERED
            val prov = TabProvenance.entries.firstOrNull { it.name == o.optString("provenance") } ?: defaultProv
            val parentId = if (o.has("parentTabId") && !o.isNull("parentTabId")) o.optLong("parentTabId", -1L).takeIf { it > 0L } else null
            val openerId = if (o.has("openerTabId") && !o.isNull("openerTabId")) o.optLong("openerTabId", -1L).takeIf { it > 0L } else null
            BrowserTab(
                id = o.optLong("id", nextId()),
                title = o.optString("title", "New tab"),
                url = url,
                isIncognito = o.optBoolean("isIncognito", false),
                desktopMode = o.optBoolean("desktopMode", false),
                pinned = o.optBoolean("pinned", false),
                isLocked = o.optBoolean("isLocked", false),
                groupId = gid,
                parentTabId = parentId,
                provenance = prov,
                openerTabId = openerId,
                originSourceUrl = o.optString("originSourceUrl", ""),
                isUserGestureInitiated = o.optBoolean("isUserGestureInitiated", true),
                popupCreatedAtMs = o.optLong("popupCreatedAtMs", 0L),
                returnToOpenerOnClose = o.optBoolean("returnToOpenerOnClose", false)
            )
        }.filterNot { it.isIncognito }
    }

    fun loadActiveTabId(): Long = prefs.getLong(KEY_ACTIVE_TAB_ID, -1L)

    fun saveOpenTabs(tabs: List<BrowserTab>, activeTabId: Long) {
        val persistedTabs = tabs.filterNot { it.isIncognito }.take(MAX_OPEN_TABS)
        val arr = JSONArray()
        persistedTabs.forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("url", t.url)
                    .put("isIncognito", false)
                    .put("desktopMode", t.desktopMode)
                    .put("pinned", t.pinned)
                    .put("isLocked", t.isLocked)
                    .put("groupId", t.groupId ?: JSONObject.NULL)
                    .put("parentTabId", t.parentTabId ?: JSONObject.NULL)
                    .put("provenance", t.provenance.name)
                    .put("openerTabId", t.openerTabId ?: JSONObject.NULL)
                    .put("originSourceUrl", t.originSourceUrl)
                    .put("isUserGestureInitiated", t.isUserGestureInitiated)
                    .put("popupCreatedAtMs", t.popupCreatedAtMs)
                    .put("returnToOpenerOnClose", t.returnToOpenerOnClose)
            )
        }
        val persistedActiveId = when {
            persistedTabs.any { it.id == activeTabId } -> activeTabId
            persistedTabs.isNotEmpty() -> persistedTabs.first().id
            else -> -1L
        }
        prefs.edit()
            .putString(KEY_OPEN_TABS, arr.toString())
            .putLong(KEY_ACTIVE_TAB_ID, persistedActiveId)
            .apply()
    }

    fun appendTabToProfile(targetProfileId: String, tab: BrowserTab): Boolean {
        if (tab.isIncognito) return false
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
                    .put("isIncognito", false)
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

    fun loadSitePermissionRecords(): List<SitePermissionRecord> {
        val raw = prefs.getString(KEY_SITE_PERMISSION_RECORDS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val host = SiteSecurityValidator.normalizeAndValidateHost(o.optString("host"))
                    val type = SitePermissionType.fromId(o.optString("permission")) ?: continue
                    val decision = PermissionDecision.entries.firstOrNull { it.name == o.optString("decision") }
                        ?: continue
                    if (host.isNotEmpty()) {
                        add(
                            SitePermissionRecord(
                                host = host,
                                permission = type,
                                decision = decision,
                                lastVisitedMs = o.optLong("lastVisitedMs", 0L),
                                updatedAtMs = o.optLong("updatedAtMs", 0L)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSitePermissionRecords(records: List<SitePermissionRecord>) {
        val arr = JSONArray()
        records.forEach { rec ->
            val host = SiteSecurityValidator.normalizeAndValidateHost(rec.host)
            if (host.isEmpty()) return@forEach
            arr.put(
                JSONObject()
                    .put("host", host)
                    .put("permission", rec.permission.id)
                    .put("decision", rec.decision.name)
                    .put("lastVisitedMs", rec.lastVisitedMs)
                    .put("updatedAtMs", rec.updatedAtMs)
            )
        }
        prefs.edit().putString(KEY_SITE_PERMISSION_RECORDS, arr.toString()).apply()
    }

    fun loadSiteSettingsPolicy(): SiteSettingsPolicyConfig {
        val raw = prefs.getString(KEY_SITE_SETTINGS_POLICY, null) ?: return SiteSettingsPolicyConfig()
        return try {
            val o = JSONObject(raw)
            val defaultsObj = o.optJSONObject("permissionDefaults")
            val permDefaults = SitePermissionType.entries.associateWith { type ->
                val rawDecision = defaultsObj?.optString(type.id)
                PermissionDecision.entries.firstOrNull { it.name == rawDecision } ?: type.defaultDecision
            }
            val coe = o.optJSONObject("clearOnExit")
            val clearOnExit = if (coe != null) {
                ClearDataSelection(
                    history = coe.optBoolean("history", false),
                    cache = coe.optBoolean("cache", false),
                    cookies = coe.optBoolean("cookies", false),
                    storage = coe.optBoolean("storage", false),
                    permissions = coe.optBoolean("permissions", false),
                    openTabs = coe.optBoolean("openTabs", false)
                )
            } else ClearDataSelection()
            SiteSettingsPolicyConfig(
                popupsAllowedDefault = o.optBoolean("popupsAllowedDefault", false),
                soundAllowedDefault = o.optBoolean("soundAllowedDefault", true),
                permissionDefaults = permDefaults,
                autoRemoveUnusedPermissions = o.optBoolean("autoRemoveUnusedPermissions", true),
                unusedPermissionDays = o.optInt("unusedPermissionDays", 60).coerceIn(7, 365),
                clearOnExitEnabled = o.optBoolean("clearOnExitEnabled", false),
                clearOnExit = clearOnExit,
                warnSuspiciousDownloads = o.optBoolean("warnSuspiciousDownloads", true)
            )
        } catch (_: Exception) {
            SiteSettingsPolicyConfig()
        }
    }

    fun saveSiteSettingsPolicy(policy: SiteSettingsPolicyConfig) {
        val defaultsObj = JSONObject()
        policy.permissionDefaults.forEach { (type, decision) ->
            defaultsObj.put(type.id, decision.name)
        }
        val coeObj = JSONObject()
            .put("history", policy.clearOnExit.history)
            .put("cache", policy.clearOnExit.cache)
            .put("cookies", policy.clearOnExit.cookies)
            .put("storage", policy.clearOnExit.storage)
            .put("permissions", policy.clearOnExit.permissions)
            .put("openTabs", policy.clearOnExit.openTabs)
        val o = JSONObject()
            .put("popupsAllowedDefault", policy.popupsAllowedDefault)
            .put("soundAllowedDefault", policy.soundAllowedDefault)
            .put("permissionDefaults", defaultsObj)
            .put("autoRemoveUnusedPermissions", policy.autoRemoveUnusedPermissions)
            .put("unusedPermissionDays", policy.unusedPermissionDays.coerceIn(7, 365))
            .put("clearOnExitEnabled", policy.clearOnExitEnabled)
            .put("clearOnExit", coeObj)
            .put("warnSuspiciousDownloads", policy.warnSuspiciousDownloads)
        prefs.edit().putString(KEY_SITE_SETTINGS_POLICY, o.toString()).apply()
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

    fun loadDynamicBgTintEnabled(): Boolean = prefs.getBoolean(KEY_DYNAMIC_BG_TINT_ENABLED, true)
    fun saveDynamicBgTintEnabled(enabled: Boolean) { prefs.edit().putBoolean(KEY_DYNAMIC_BG_TINT_ENABLED, enabled).apply() }

    fun loadDynamicBgTintIntensity(): Float =
        prefs.getFloat(KEY_DYNAMIC_BG_TINT_INTENSITY, 1.0f).coerceIn(0f, 1f)
    fun saveDynamicBgTintIntensity(intensity: Float) {
        prefs.edit().putFloat(KEY_DYNAMIC_BG_TINT_INTENSITY, intensity.coerceIn(0f, 1f)).apply()
    }

    fun loadColorPalette(): MaterialColorPalette {
        val raw = prefs.getString(KEY_COLOR_PALETTE, MaterialColorPalette.LAVENDER.name)
        if (raw == "VIOLET") return MaterialColorPalette.LAVENDER
        return MaterialColorPalette.entries.firstOrNull { it.name == raw } ?: MaterialColorPalette.LAVENDER
    }
    fun saveColorPalette(palette: MaterialColorPalette) { prefs.edit().putString(KEY_COLOR_PALETTE, palette.name).apply() }

    fun loadCustomAccentSeed(): Long =
        prefs.getLong(KEY_CUSTOM_ACCENT_SEED, app.breeze.browser.ui.theme.ColorPaletteEngine.DEFAULT_CUSTOM_SEED_ARGB) or (0xFFL shl 24)
    fun saveCustomAccentSeed(argb: Long) {
        val opaque = (0xFFL shl 24) or (argb and 0xFFFFFFL)
        prefs.edit().putLong(KEY_CUSTOM_ACCENT_SEED, opaque).apply()
    }

    fun loadForceDarkWeb(): Boolean = prefs.getBoolean(KEY_FORCE_DARK_WEB, false)
    fun saveForceDarkWeb(enabled: Boolean) { prefs.edit().putBoolean(KEY_FORCE_DARK_WEB, enabled).apply() }

    fun loadHttpsOnlyMode(): Boolean = prefs.getBoolean(KEY_HTTPS_ONLY, true)
    fun saveHttpsOnlyMode(enabled: Boolean) { prefs.edit().putBoolean(KEY_HTTPS_ONLY, enabled).apply() }

    fun loadJavaScriptEnabled(): Boolean = prefs.getBoolean(KEY_JS_ENABLED, true)
    fun saveJavaScriptEnabled(enabled: Boolean) { prefs.edit().putBoolean(KEY_JS_ENABLED, enabled).apply() }

    fun loadPrivacyConfig(): PrivacySettingsConfig {
        val raw = prefs.getString(KEY_PRIVACY_CONFIG, null)
            ?: return PrivacySettingsConfig().withPreset(PrivacyPreset.STRICT)
        return try {
            val o = JSONObject(raw)
            val preset = PrivacyPreset.entries.firstOrNull { it.name == o.optString("preset") }
                ?: PrivacyPreset.STRICT
            val mixed = MixedContentPolicy.entries.firstOrNull { it.name == o.optString("mixedContentPolicy") }
                ?: MixedContentPolicy.BLOCK_ALL
            val refPolicy = ReferrerPolicyMode.entries.firstOrNull { it.name == o.optString("referrerPolicy") }
                ?: ReferrerPolicyMode.STRICT_ORIGIN_WHEN_CROSS_ORIGIN
            val exArr = o.optJSONArray("urlCleanerExceptions")
            val exceptions = if (exArr != null) {
                buildSet {
                    for (i in 0 until exArr.length()) {
                        exArr.optString(i).trim().lowercase().removePrefix("www.")
                            .takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            } else emptySet()
            val ovArr = o.optJSONArray("perSiteOverrides")
            val overrides = if (ovArr != null) {
                buildMap {
                    for (i in 0 until ovArr.length()) {
                        val so = ovArr.optJSONObject(i) ?: continue
                        val host = so.optString("host").trim().lowercase().removePrefix("www.")
                        if (host.isEmpty()) continue
                        val sitePreset = so.optString("preset").takeIf { it.isNotBlank() }?.let { rawP ->
                            PrivacyPreset.entries.firstOrNull { it.name == rawP }
                        }
                        put(
                            host,
                            SitePrivacyOverride(
                                host = host,
                                preset = sitePreset,
                                urlCleanerDisabled = if (so.has("urlCleanerDisabled") && !so.isNull("urlCleanerDisabled")) so.getBoolean("urlCleanerDisabled") else null,
                                allowThirdPartyCookies = if (so.has("allowThirdPartyCookies") && !so.isNull("allowThirdPartyCookies")) so.getBoolean("allowThirdPartyCookies") else null,
                                allowHttp = if (so.has("allowHttp") && !so.isNull("allowHttp")) so.getBoolean("allowHttp") else null
                            )
                        )
                    }
                }
            } else emptyMap()
            PrivacySettingsConfig(
                preset = preset,
                urlCleanerEnabled = o.optBoolean("urlCleanerEnabled", true),
                urlCleanerExceptions = exceptions,
                sendDntSignal = o.optBoolean("sendDntSignal", true),
                sendGpcSignal = o.optBoolean("sendGpcSignal", true),
                blockThirdPartyCookies = o.optBoolean("blockThirdPartyCookies", true),
                mixedContentPolicy = mixed,
                referrerPolicy = refPolicy,
                safeBrowsingEnabled = o.optBoolean("safeBrowsingEnabled", true),
                blockWebViewPermissions = o.optBoolean("blockWebViewPermissions", true),
                strictSslWarnings = true,
                perSiteOverrides = overrides
            )
        } catch (_: Exception) {
            PrivacySettingsConfig().withPreset(PrivacyPreset.STRICT)
        }
    }

    fun savePrivacyConfig(config: PrivacySettingsConfig) {
        val exArr = JSONArray().apply {
            config.urlCleanerExceptions.forEach { put(it) }
        }
        val ovArr = JSONArray().apply {
            config.perSiteOverrides.values.forEach { ov ->
                val so = JSONObject().put("host", ov.host)
                ov.preset?.let { so.put("preset", it.name) }
                ov.urlCleanerDisabled?.let { so.put("urlCleanerDisabled", it) }
                ov.allowThirdPartyCookies?.let { so.put("allowThirdPartyCookies", it) }
                ov.allowHttp?.let { so.put("allowHttp", it) }
                put(so)
            }
        }
        val o = JSONObject()
            .put("preset", config.preset.name)
            .put("urlCleanerEnabled", config.urlCleanerEnabled)
            .put("urlCleanerExceptions", exArr)
            .put("sendDntSignal", config.sendDntSignal)
            .put("sendGpcSignal", config.sendGpcSignal)
            .put("blockThirdPartyCookies", config.blockThirdPartyCookies)
            .put("mixedContentPolicy", config.mixedContentPolicy.name)
            .put("referrerPolicy", config.referrerPolicy.name)
            .put("safeBrowsingEnabled", config.safeBrowsingEnabled)
            .put("blockWebViewPermissions", config.blockWebViewPermissions)
            .put("perSiteOverrides", ovArr)
        prefs.edit().putString(KEY_PRIVACY_CONFIG, o.toString()).apply()
    }

    fun loadAdBlockEnabled(): Boolean = prefs.getBoolean(KEY_ADBLOCK_ENABLED, true)
    fun saveAdBlockEnabled(enabled: Boolean) { prefs.edit().putBoolean(KEY_ADBLOCK_ENABLED, enabled).apply() }

    fun loadAdBlockPreset(): AdBlockPreset {
        val raw = prefs.getString(KEY_ADBLOCK_PRESET, AdBlockPreset.AGGRESSIVE.name)
        return AdBlockPreset.entries.firstOrNull { it.name == raw } ?: AdBlockPreset.AGGRESSIVE
    }

    fun saveAdBlockPreset(preset: AdBlockPreset) {
        prefs.edit().putString(KEY_ADBLOCK_PRESET, preset.name).apply()
    }

    fun loadPreviousAdBlockPreset(): AdBlockPreset? {
        val raw = prefs.getString(KEY_PREVIOUS_ADBLOCK_PRESET, null) ?: return null
        return AdBlockPreset.entries.firstOrNull { it.name == raw }
    }

    fun savePreviousAdBlockPreset(preset: AdBlockPreset?) {
        prefs.edit().apply {
            if (preset == null) remove(KEY_PREVIOUS_ADBLOCK_PRESET)
            else putString(KEY_PREVIOUS_ADBLOCK_PRESET, preset.name)
        }.apply()
    }

    fun loadAdBlockCustomConfig(): AdBlockCustomConfig {
        val raw = prefs.getString(KEY_ADBLOCK_CUSTOM_CONFIG, null) ?: return AdBlockCustomConfig()
        return parseAdBlockCustomConfig(raw)
    }

    fun saveAdBlockCustomConfig(config: AdBlockCustomConfig) {
        prefs.edit().putString(KEY_ADBLOCK_CUSTOM_CONFIG, encodeAdBlockCustomConfig(config).toString()).apply()
    }

    private fun parseAdBlockCustomConfig(raw: String): AdBlockCustomConfig {
        return try {
            val o = JSONObject(raw)
            val catArr = o.optJSONArray("enabledCategories")
            val cats = if (catArr != null) {
                buildSet {
                    for (i in 0 until catArr.length()) {
                        val name = catArr.optString(i)
                        AdBlockSubscriptionCategory.entries.firstOrNull { it.name == name }?.let(::add)
                    }
                }
            } else {
                AdBlockSubscriptionCategory.defaultCustomCategories()
            }
            val allowArr = o.optJSONArray("allowlistRules")
            val allowList = if (allowArr != null) {
                buildList(allowArr.length()) {
                    for (i in 0 until allowArr.length()) {
                        allowArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            } else emptyList()

            val blockArr = o.optJSONArray("blocklistRules")
            val blockList = if (blockArr != null) {
                buildList(blockArr.length()) {
                    for (i in 0 until blockArr.length()) {
                        blockArr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            } else emptyList()

            val subsArr = o.optJSONArray("customSubscriptions")
            val subs = if (subsArr != null) {
                buildList(subsArr.length()) {
                    for (i in 0 until subsArr.length()) {
                        val so = subsArr.optJSONObject(i) ?: continue
                        val id = so.optString("id").trim()
                        val name = so.optString("name").trim()
                        if (id.isEmpty() || name.isEmpty()) continue
                        add(
                            AdBlockSubscriptionSource(
                                id = id,
                                name = name,
                                enabled = so.optBoolean("enabled", true),
                                rulesText = so.optString("rulesText", "")
                            )
                        )
                    }
                }
            } else emptyList()

            AdBlockCustomConfig(
                enabledCategories = cats,
                allowlistRules = allowList,
                blocklistRules = blockList,
                customSubscriptions = subs,
                cosmeticFilteringEnabled = o.optBoolean("cosmeticFilteringEnabled", true),
                trackingParamCleaningEnabled = o.optBoolean("trackingParamCleaningEnabled", true),
                shortenerUnwrapEnabled = o.optBoolean("shortenerUnwrapEnabled", true),
                antiAdblockDetectionEnabled = o.optBoolean("antiAdblockDetectionEnabled", true),
                redirectPopupAlertEnabled = o.optBoolean("redirectPopupAlertEnabled", true),
                autoUpdateSubscriptions = o.optBoolean("autoUpdateSubscriptions", true),
                lastAutoUpdateCheckMs = o.optLong("lastAutoUpdateCheckMs", 0L)
            )
        } catch (_: Exception) {
            AdBlockCustomConfig()
        }
    }

    private fun encodeAdBlockCustomConfig(config: AdBlockCustomConfig): JSONObject {
        val catArr = JSONArray().apply {
            config.enabledCategories.forEach { put(it.name) }
        }
        val allowArr = JSONArray().apply {
            config.allowlistRules.forEach { put(it) }
        }
        val blockArr = JSONArray().apply {
            config.blocklistRules.forEach { put(it) }
        }
        val subsArr = JSONArray().apply {
            config.customSubscriptions.forEach { s ->
                put(
                    JSONObject()
                        .put("id", s.id)
                        .put("name", s.name)
                        .put("enabled", s.enabled)
                        .put("rulesText", s.rulesText)
                )
            }
        }
        return JSONObject()
            .put("enabledCategories", catArr)
            .put("allowlistRules", allowArr)
            .put("blocklistRules", blockArr)
            .put("customSubscriptions", subsArr)
            .put("cosmeticFilteringEnabled", config.cosmeticFilteringEnabled)
            .put("trackingParamCleaningEnabled", config.trackingParamCleaningEnabled)
            .put("shortenerUnwrapEnabled", config.shortenerUnwrapEnabled)
            .put("antiAdblockDetectionEnabled", config.antiAdblockDetectionEnabled)
            .put("redirectPopupAlertEnabled", config.redirectPopupAlertEnabled)
            .put("autoUpdateSubscriptions", config.autoUpdateSubscriptions)
            .put("lastAutoUpdateCheckMs", config.lastAutoUpdateCheckMs)
    }

    fun loadRemoteSubscriptions(): List<AdBlockSubscriptionSource> {
        val builtIns = FilterSubscriptionManager.defaultBuiltInSubscriptions()
        val raw = prefs.getString(KEY_ADBLOCK_REMOTE_SUBS, null) ?: return builtIns
        return try {
            val arr = JSONArray(raw)
            val savedById = LinkedHashMap<String, AdBlockSubscriptionSource>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val name = o.optString("name").trim()
                if (id.isEmpty() || name.isEmpty()) continue
                savedById[id] = AdBlockSubscriptionSource(
                    id = id,
                    name = name,
                    enabled = o.optBoolean("enabled", true),
                    url = o.optString("url", ""),
                    isBuiltIn = o.optBoolean("isBuiltIn", false),
                    regionLabel = o.optString("regionLabel", "Custom"),
                    lastUpdatedMs = o.optLong("lastUpdatedMs", 0L),
                    previousUpdatedMs = o.optLong("previousUpdatedMs", 0L),
                    validRuleCount = o.optInt("validRuleCount", 0),
                    unsupportedRuleCount = o.optInt("unsupportedRuleCount", 0),
                    duplicateRemovedCount = o.optInt("duplicateRemovedCount", 0),
                    lastError = o.optString("lastError", "").takeIf { it.isNotBlank() },
                    hasRollbackSnapshot = o.optBoolean("hasRollbackSnapshot", false)
                )
            }
            val merged = ArrayList<AdBlockSubscriptionSource>(builtIns.size + savedById.size)
            for (b in builtIns) {
                val saved = savedById.remove(b.id)
                merged.add(
                    if (saved != null) {
                        b.copy(
                            enabled = saved.enabled,
                            lastUpdatedMs = saved.lastUpdatedMs,
                            previousUpdatedMs = saved.previousUpdatedMs,
                            validRuleCount = saved.validRuleCount,
                            unsupportedRuleCount = saved.unsupportedRuleCount,
                            duplicateRemovedCount = saved.duplicateRemovedCount,
                            lastError = saved.lastError,
                            hasRollbackSnapshot = saved.hasRollbackSnapshot
                        )
                    } else {
                        b
                    }
                )
            }
            savedById.values.filter { !it.isBuiltIn }.forEach { merged.add(it) }
            merged
        } catch (_: Exception) {
            builtIns
        }
    }

    fun saveRemoteSubscriptions(subs: List<AdBlockSubscriptionSource>) {
        val arr = JSONArray()
        subs.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("enabled", s.enabled)
                    .put("url", s.url)
                    .put("isBuiltIn", s.isBuiltIn)
                    .put("regionLabel", s.regionLabel)
                    .put("lastUpdatedMs", s.lastUpdatedMs)
                    .put("previousUpdatedMs", s.previousUpdatedMs)
                    .put("validRuleCount", s.validRuleCount)
                    .put("unsupportedRuleCount", s.unsupportedRuleCount)
                    .put("duplicateRemovedCount", s.duplicateRemovedCount)
                    .put("lastError", s.lastError.orEmpty())
                    .put("hasRollbackSnapshot", s.hasRollbackSnapshot)
            )
        }
        prefs.edit().putString(KEY_ADBLOCK_REMOTE_SUBS, arr.toString()).apply()
    }

    fun resetAdBlockConfiguration() {
        saveAdBlockEnabled(true)
        saveAdBlockPreset(AdBlockPreset.AGGRESSIVE)
        savePreviousAdBlockPreset(null)
        saveAdBlockCustomConfig(AdBlockCustomConfig())
        saveCustomFilterDomains(emptyList())
        saveRemoteSubscriptions(FilterSubscriptionManager.defaultBuiltInSubscriptions())
        val currentSites = loadSiteConfigs().mapValues { (_, cfg) ->
            cfg.copy(adBlockEnabled = null)
        }.filterValues { it.javascriptEnabled != null }
        saveSiteConfigs(currentSites)
        saveBlockedAdsCount(0L)
    }

    fun loadBlockedAdsCount(): Long = prefs.getLong(KEY_BLOCKED_ADS_COUNT, 0L)
    fun saveBlockedAdsCount(count: Long) { prefs.edit().putLong(KEY_BLOCKED_ADS_COUNT, count.coerceAtLeast(0L)).apply() }

    fun loadDownloadSettings(): DownloadSettingsState {
        val raw = prefs.getString(KEY_DOWNLOAD_SETTINGS, null) ?: return DownloadSettingsState()
        return try {
            val o = JSONObject(raw)
            val dup = DuplicatePolicy.entries.firstOrNull { it.name == o.optString("duplicatePolicy") }
                ?: DuplicatePolicy.ALWAYS_ASK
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
                downloadPath = o.optString("downloadPath", "/storage/emulated/0/Download"),
                downloadTreeUri = o.optString("downloadTreeUri", ""),
                showProgressNotification = o.optBoolean("showProgressNotification", true),
                showLiveSpeedAndEta = o.optBoolean("showLiveSpeedAndEta", true),
                completeSoundEnabled = o.optBoolean("completeSoundEnabled", true),
                grabberDisableImages = o.optBoolean("grabberDisableImages", true),
                grabberDisableFiles = o.optBoolean("grabberDisableFiles", true),
                grabberDisableAudio = o.optBoolean("grabberDisableAudio", true),
                grabberDisableDocuments = o.optBoolean("grabberDisableDocuments", true),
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
                preferredSubtitleLanguage = o.optString("preferredSubtitleLanguage", "en").ifBlank { "en" },
                autoSelectSubtitles = o.optBoolean("autoSelectSubtitles", true),
                searchBarDisplayMode = displayMode,
                customSearchName = o.optString("customSearchName", ""),
                customSearchUrlTemplate = o.optString("customSearchUrlTemplate", ""),
                customHomepage = o.optString("customHomepage", ""),
                defaultIncognito = o.optBoolean("defaultIncognito", false),
                showClearAllInTabPill = o.optBoolean("showClearAllInTabPill", true),
                tabPillIconsOnly = o.optBoolean("tabPillIconsOnly", true),
                systemFontScale = o.optInt("systemFontScale", 100).coerceIn(80, 140),
                dnsProvider = o.optString("dnsProvider", "System default"),
                appLockEnabled = o.optBoolean("appLockEnabled", false),
                incognitoKeyboardPrivacy = o.optBoolean("incognitoKeyboardPrivacy", true),
                searchSuggestionsEnabled = o.optBoolean("searchSuggestionsEnabled", true),
                recentHistorySuggestionsEnabled = o.optBoolean("recentHistorySuggestionsEnabled", true),
                autofillEnabled = o.optBoolean("autofillEnabled", true),
                autofillRequireBiometric = o.optBoolean("autofillRequireBiometric", true),
                autofillSuggestionsEnabled = o.optBoolean("autofillSuggestionsEnabled", true),
                dataSaverEnabled = o.optBoolean("dataSaverEnabled", false),
                reduceMedia = o.optBoolean("reduceMedia", false),
                blockVideo = o.optBoolean("blockVideo", false),
                disableAutoplay = o.optBoolean("disableAutoplay", false),
                blockWebFonts = o.optBoolean("blockWebFonts", false),
                reduceBackgroundData = o.optBoolean("reduceBackgroundData", false),
                volumeKeysScroll = o.optBoolean("volumeKeysScroll", false),
                edgeSwipeBackForward = o.optBoolean("edgeSwipeBackForward", false),
                swipeToSwitchTabs = o.optBoolean("swipeToSwitchTabs", true),
                searchBarSwipeAction = SearchBarSwipeAction.entries.firstOrNull {
                    it.name == o.optString("searchBarSwipeAction")
                } ?: SearchBarSwipeAction.SWITCH_TAB,
                swipeDownToSearchHome = o.optBoolean("swipeDownToSearchHome", true),
                searchEnginePillEnabled = o.optBoolean("searchEnginePillEnabled", true),
                searchEnginePillOrder = o.optJSONArray("searchEnginePillOrder")?.let { arr ->
                    buildList {
                        for (i in 0 until arr.length()) {
                            val name = arr.optString(i)
                            val engine = SearchEngine.entries.firstOrNull { it.name == name }
                            if (engine != null && engine !in this) add(engine)
                        }
                    }
                } ?: defaultSearchPillEngines(),
                longPressToolbarAction = o.optString("longPressToolbarAction", "Tab manager"),
                toolbarLongPressShortcuts = o.optJSONObject("toolbarLongPressShortcuts")?.let { mapObj ->
                    val raw = buildMap<String, String> {
                        val keys = mapObj.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            put(key, mapObj.optString(key, ToolbarQuickShortcut.NONE.id))
                        }
                    }
                    deserializeToolbarLongPressShortcuts(raw)
                } ?: defaultToolbarLongPressShortcuts(),
                keyboardShortcuts = shortcuts,
                webDebuggingEnabled = o.optBoolean("webDebuggingEnabled", false),
                warnSslErrors = o.optBoolean("warnSslErrors", true),
                soundSettings = o.optJSONObject("soundSettings")?.let { so ->
                    val migratedHomeOff = prefs.getBoolean("sound_home_swipe_default_off_v1", false)
                    val loadedHomeSwipe = if (!migratedHomeOff) {
                        prefs.edit().putBoolean("sound_home_swipe_default_off_v1", true).apply()
                        false
                    } else {
                        so.optBoolean("homeSwipeSearchSound", false)
                    }
                    SoundSettingsState(
                        homeSwipeSearchSound = loadedHomeSwipe,
                        downloadCompleteSound = so.optBoolean("downloadCompleteSound", true),
                        downloadStartSound = so.optBoolean("downloadStartSound", true),
                        pageSwipeRefreshSound = so.optBoolean("pageSwipeRefreshSound", true),
                        tabCloseSound = so.optBoolean("tabCloseSound", true),
                        tabSwipeSound = so.optBoolean("tabSwipeSound", true),
                        tapSound = so.optBoolean("tapSound", false)
                    )
                } ?: run {
                    if (!prefs.getBoolean("sound_home_swipe_default_off_v1", false)) {
                        prefs.edit().putBoolean("sound_home_swipe_default_off_v1", true).apply()
                    }
                    SoundSettingsState()
                }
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
            .put("preferredSubtitleLanguage", s.preferredSubtitleLanguage)
            .put("autoSelectSubtitles", s.autoSelectSubtitles)
            .put("searchBarDisplayMode", s.searchBarDisplayMode.name)
            .put("customSearchName", s.customSearchName)
            .put("customSearchUrlTemplate", s.customSearchUrlTemplate)
            .put("customHomepage", s.customHomepage)
            .put("defaultIncognito", s.defaultIncognito)
            .put("showClearAllInTabPill", s.showClearAllInTabPill)
            .put("tabPillIconsOnly", s.tabPillIconsOnly)
            .put("systemFontScale", s.systemFontScale)
            .put("dnsProvider", s.dnsProvider)
            .put("appLockEnabled", s.appLockEnabled)
            .put("incognitoKeyboardPrivacy", s.incognitoKeyboardPrivacy)
            .put("searchSuggestionsEnabled", s.searchSuggestionsEnabled)
            .put("recentHistorySuggestionsEnabled", s.recentHistorySuggestionsEnabled)
            .put("autofillEnabled", s.autofillEnabled)
            .put("autofillRequireBiometric", s.autofillRequireBiometric)
            .put("autofillSuggestionsEnabled", s.autofillSuggestionsEnabled)
            .put("dataSaverEnabled", s.dataSaverEnabled)
            .put("reduceMedia", s.reduceMedia)
            .put("blockVideo", s.blockVideo)
            .put("disableAutoplay", s.disableAutoplay)
            .put("blockWebFonts", s.blockWebFonts)
            .put("reduceBackgroundData", s.reduceBackgroundData)
            .put("volumeKeysScroll", s.volumeKeysScroll)
            .put("edgeSwipeBackForward", s.edgeSwipeBackForward)
            .put("swipeToSwitchTabs", s.swipeToSwitchTabs)
            .put("searchBarSwipeAction", s.searchBarSwipeAction.name)
            .put("swipeDownToSearchHome", s.swipeDownToSearchHome)
            .put("searchEnginePillEnabled", s.searchEnginePillEnabled)
            .put("searchEnginePillOrder", org.json.JSONArray(s.searchEnginePillOrder.map { it.name }))
            .put("longPressToolbarAction", s.longPressToolbarAction)
            .put(
                "toolbarLongPressShortcuts",
                JSONObject().apply {
                    serializeToolbarLongPressShortcuts(s.toolbarLongPressShortcuts).forEach { (k, v) ->
                        put(k, v)
                    }
                }
            )
            .put("keyboardShortcuts", scObj)
            .put("webDebuggingEnabled", s.webDebuggingEnabled)
            .put("warnSslErrors", s.warnSslErrors)
            .put(
                "soundSettings",
                JSONObject()
                    .put("homeSwipeSearchSound", s.soundSettings.homeSwipeSearchSound)
                    .put("downloadCompleteSound", s.soundSettings.downloadCompleteSound)
                    .put("downloadStartSound", s.soundSettings.downloadStartSound)
                    .put("pageSwipeRefreshSound", s.soundSettings.pageSwipeRefreshSound)
                    .put("tabCloseSound", s.soundSettings.tabCloseSound)
                    .put("tabSwipeSound", s.soundSettings.tabSwipeSound)
                    .put("tapSound", s.soundSettings.tapSound)
            )
        prefs.edit().putString(KEY_EXTRA_SETTINGS, o.toString()).apply()
    }

    var lastVaultStatus: VaultStatus = VaultStatus.EMPTY
        private set
    var lastVaultError: String? = null
        private set

    private fun vaultAliasForProfile(profileId: String): String =
        "breeze_pw_vault_${profileId.ifBlank { BrowserProfile.PERSONAL.id }}"

    private fun vaultCryptoForActiveProfile(): AndroidKeystoreVaultCrypto =
        AndroidKeystoreVaultCrypto(vaultAliasForProfile(activeProfile.id))

    fun loadCredentialsWithStatus(): VaultLoadResult {
        return try {
            val result = CredentialVaultCodec.loadAndMigrate(
                encryptedRaw = prefs.getString(KEY_CREDENTIALS_ENC, null),
                legacyPlaintextRaw = prefs.getString(KEY_CREDENTIALS, null),
                crypto = vaultCryptoForActiveProfile(),
                writeEncrypted = { cipher ->
                    prefs.edit().putString(KEY_CREDENTIALS_ENC, cipher).commit()
                },
                readBackEncrypted = {
                    prefs.getString(KEY_CREDENTIALS_ENC, null)
                },
                removeLegacy = {
                    prefs.edit().remove(KEY_CREDENTIALS).commit()
                }
            )
            lastVaultStatus = result.status
            lastVaultError = result.errorMessage
            result
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("Vault", "Failed loading credentials vault on startup", err)
            lastVaultStatus = VaultStatus.MIGRATION_FAILED
            lastVaultError = err.message ?: "Unable to access device keystore"
            VaultLoadResult(
                credentials = emptyList(),
                status = VaultStatus.MIGRATION_FAILED,
                errorMessage = lastVaultError
            )
        }
    }

    fun loadCredentials(): List<SavedCredential> = loadCredentialsWithStatus().credentials

    fun saveCredentials(items: List<SavedCredential>): VaultStatus {
        val status = CredentialVaultCodec.saveEncrypted(
            items = items,
            crypto = vaultCryptoForActiveProfile(),
            writeEncrypted = { cipher ->
                prefs.edit().putString(KEY_CREDENTIALS_ENC, cipher).commit()
            },
            readBackEncrypted = {
                prefs.getString(KEY_CREDENTIALS_ENC, null)
            }
        )
        if (status == VaultStatus.ENCRYPTED || status == VaultStatus.EMPTY) {
            if (prefs.contains(KEY_CREDENTIALS)) {
                prefs.edit().remove(KEY_CREDENTIALS).commit()
            }
            lastVaultError = null
        } else if (status == VaultStatus.KEY_INVALIDATED) {
            lastVaultError = "Device security key invalidated. Reset vault key to save passwords."
        } else {
            lastVaultError = "Could not verify encrypted password write."
        }
        lastVaultStatus = status
        return status
    }

    fun resetInvalidatedCredentialVault(): Boolean {
        val recreated = vaultCryptoForActiveProfile().recreateKey()
        if (!recreated) return false
        prefs.edit().remove(KEY_CREDENTIALS_ENC).remove(KEY_CREDENTIALS).commit()
        lastVaultStatus = VaultStatus.EMPTY
        lastVaultError = null
        return true
    }

    fun loadPasswordUnlockMethod(): PasswordUnlockMethod {
        val raw = prefs.getString(KEY_PW_UNLOCK_METHOD, null)
        val parsed = PasswordUnlockMethod.entries.firstOrNull { it.name == raw } ?: PasswordUnlockMethod.NONE
        return if (parsed == PasswordUnlockMethod.CUSTOM_PIN && !hasCustomPasswordPin()) {
            PasswordUnlockMethod.NONE
        } else {
            parsed
        }
    }

    fun savePasswordUnlockMethod(method: PasswordUnlockMethod) {
        if (method == PasswordUnlockMethod.CUSTOM_PIN && !hasCustomPasswordPin()) return
        prefs.edit().putString(KEY_PW_UNLOCK_METHOD, method.name).commit()
    }

    fun hasCustomPasswordPin(): Boolean =
        !prefs.getString(KEY_PW_PIN_HASH, null).isNullOrBlank()

    fun loadCustomPasswordPinLength(): Int =
        prefs.getInt(KEY_PW_PIN_LENGTH, PasswordPinManager.MIN_PIN_LENGTH)
            .coerceIn(PasswordPinManager.MIN_PIN_LENGTH, PasswordPinManager.MAX_PIN_LENGTH)

    fun setCustomPasswordPin(
        pin: String,
        iterations: Int = PasswordPinManager.DEFAULT_ITERATIONS
    ): Boolean {
        if (!PasswordPinManager.isValidPinFormat(pin)) return false
        val encodedHash = try {
            PasswordPinManager.hashPin(pin, iterations = iterations)
        } catch (_: Exception) {
            return false
        }
        return prefs.edit()
            .putString(KEY_PW_PIN_HASH, encodedHash)
            .putInt(KEY_PW_PIN_LENGTH, pin.length)
            .putString(KEY_PW_UNLOCK_METHOD, PasswordUnlockMethod.CUSTOM_PIN.name)
            .putInt(KEY_PW_PIN_FAILED_ATTEMPTS, 0)
            .putLong(KEY_PW_PIN_LOCKOUT_UNTIL, 0L)
            .commit()
    }

    fun clearCustomPasswordPin() {
        prefs.edit()
            .remove(KEY_PW_PIN_HASH)
            .remove(KEY_PW_PIN_LENGTH)
            .putInt(KEY_PW_PIN_FAILED_ATTEMPTS, 0)
            .putLong(KEY_PW_PIN_LOCKOUT_UNTIL, 0L)
            .commit()
    }

    fun getPasswordPinLockoutRemainingMs(nowMs: Long = System.currentTimeMillis()): Long {
        val untilMs = prefs.getLong(KEY_PW_PIN_LOCKOUT_UNTIL, 0L)
        return (untilMs - nowMs).coerceAtLeast(0L)
    }

    fun verifyCustomPasswordPin(
        pin: String,
        nowMs: Long = System.currentTimeMillis()
    ): PinVerificationResult {
        val activeLockout = getPasswordPinLockoutRemainingMs(nowMs)
        val currentAttempts = prefs.getInt(KEY_PW_PIN_FAILED_ATTEMPTS, 0)
        if (activeLockout > 0L) {
            return PinVerificationResult(
                success = false,
                failedAttempts = currentAttempts,
                remainingAttemptsBeforeLockout = 0,
                lockoutRemainingMs = activeLockout,
                errorMessage = "Too many attempts. Try again in ${PasswordPinManager.formatLockoutCountdown(activeLockout)}."
            )
        }
        val storedHash = prefs.getString(KEY_PW_PIN_HASH, null).orEmpty()
        if (storedHash.isBlank()) {
            return PinVerificationResult(
                success = false,
                failedAttempts = 0,
                remainingAttemptsBeforeLockout = PasswordPinManager.FIRST_LOCKOUT_ATTEMPTS,
                lockoutRemainingMs = 0L,
                errorMessage = "No browser PIN is set up yet."
            )
        }
        val matched = PasswordPinManager.verifyPinHash(pin, storedHash)
        if (matched) {
            prefs.edit()
                .putInt(KEY_PW_PIN_FAILED_ATTEMPTS, 0)
                .putLong(KEY_PW_PIN_LOCKOUT_UNTIL, 0L)
                .commit()
            return PinVerificationResult(success = true)
        }

        val nextAttempts = currentAttempts + 1
        val lockoutMs = PasswordPinManager.computeLockoutDurationMs(nextAttempts)
        val nextLockoutUntil = if (lockoutMs > 0L) nowMs + lockoutMs else 0L
        prefs.edit()
            .putInt(KEY_PW_PIN_FAILED_ATTEMPTS, nextAttempts)
            .putLong(KEY_PW_PIN_LOCKOUT_UNTIL, nextLockoutUntil)
            .commit()

        val remaining = PasswordPinManager.remainingAttemptsBeforeLockout(nextAttempts)
        val message = if (lockoutMs > 0L) {
            "Incorrect PIN. Locked for ${PasswordPinManager.formatLockoutCountdown(lockoutMs)}."
        } else {
            "Incorrect PIN. $remaining ${if (remaining == 1) "try" else "tries"} left before cooldown."
        }
        return PinVerificationResult(
            success = false,
            failedAttempts = nextAttempts,
            remainingAttemptsBeforeLockout = remaining,
            lockoutRemainingMs = lockoutMs,
            errorMessage = message
        )
    }

    fun loadLastCleanupMs(): Long = prefs.getLong(KEY_LAST_CLEANUP_MS, 0L)

    fun saveLastCleanupMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_CLEANUP_MS, timestampMs).apply()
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
                .put("dynamicBgTintEnabled", loadDynamicBgTintEnabled())
                .put("dynamicBgTintIntensity", loadDynamicBgTintIntensity().toDouble())
                .put("colorPalette", loadColorPalette().name)
                .put("customAccentSeed", loadCustomAccentSeed())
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
            tabs.filterNot { it.isIncognito }.forEach { t ->
                arr.put(
                    JSONObject()
                        .put("id", t.id)
                        .put("title", t.title)
                        .put("url", t.url)
                        .put("isIncognito", false)
                        .put("desktopMode", t.desktopMode)
                        .put("pinned", t.pinned)
                        .put("isLocked", t.isLocked)
                        .put("groupId", t.groupId ?: JSONObject.NULL)
                )
            }
            root.put("tabs", arr)
        }

        if (BackupCategory.TAB_GROUPS in selectedCategories) {
            val arr = JSONArray()
            tabGroups.filterNot { it.incognito }.forEach { g ->
                arr.put(
                    JSONObject()
                        .put("id", g.id)
                        .put("name", g.name)
                        .put("colorHex", g.colorHex)
                        .put("incognito", false)
                        .put("collapsed", g.collapsed)
                )
            }
            root.put("tabGroups", arr)
        }

        if (BackupCategory.ARCHIVED_TABS in selectedCategories) {
            val tArr = JSONArray()
            archivedTabs.filterNot { it.isIncognito }.forEach { tArr.put(encodeArchivedTab(it)) }
            root.put("archivedTabs", tArr)
            val gArr = JSONArray()
            archivedGroups.filterNot { it.incognito }.forEach { g ->
                val inner = JSONArray()
                g.tabs.filterNot { it.isIncognito }.forEach { inner.put(encodeArchivedTab(it)) }
                if (inner.length() > 0) {
                    gArr.put(
                        JSONObject()
                            .put("id", g.id)
                            .put("name", g.name)
                            .put("colorHex", g.colorHex)
                            .put("incognito", false)
                            .put("archivedAtMs", g.archivedAtMs)
                            .put("tabs", inner)
                    )
                }
            }
            root.put("archivedGroups", gArr)
        }

        if (BackupCategory.AD_BLOCKER_RULES in selectedCategories) {
            root.put("customFilters", JSONArray(prefs.getString(KEY_CUSTOM_FILTERS, "[]") ?: "[]"))
            root.put("adBlockPreset", loadAdBlockPreset().name)
            loadPreviousAdBlockPreset()?.let { root.put("previousAdBlockPreset", it.name) }
            root.put("adBlockCustomConfig", encodeAdBlockCustomConfig(loadAdBlockCustomConfig()))
            root.put("adBlockRemoteSubs", JSONArray(prefs.getString(KEY_ADBLOCK_REMOTE_SUBS, "[]") ?: "[]"))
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
                if (root.has("customFilters") || root.has("adBlockPreset") || root.has("adBlockCustomConfig")) {
                    add(BackupCategory.AD_BLOCKER_RULES)
                }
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
                if (root.has("dynamicBgTintEnabled")) editor.putBoolean(KEY_DYNAMIC_BG_TINT_ENABLED, root.getBoolean("dynamicBgTintEnabled"))
                if (root.has("dynamicBgTintIntensity")) editor.putFloat(KEY_DYNAMIC_BG_TINT_INTENSITY, root.optDouble("dynamicBgTintIntensity", 1.0).toFloat().coerceIn(0f, 1f))
                root.optString("colorPalette").takeIf { it.isNotBlank() }?.let { editor.putString(KEY_COLOR_PALETTE, if (it == "VIOLET") MaterialColorPalette.LAVENDER.name else it) }
                if (root.has("customAccentSeed")) editor.putLong(KEY_CUSTOM_ACCENT_SEED, (0xFFL shl 24) or (root.optLong("customAccentSeed") and 0xFFFFFFL))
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
                root.optString("adBlockPreset").takeIf { it.isNotBlank() }?.let { rawPreset ->
                    if (AdBlockPreset.entries.any { it.name == rawPreset }) {
                        editor.putString(KEY_ADBLOCK_PRESET, rawPreset)
                    }
                }
                root.optString("previousAdBlockPreset").takeIf { it.isNotBlank() }?.let { rawPrev ->
                    if (AdBlockPreset.entries.any { it.name == rawPrev }) {
                        editor.putString(KEY_PREVIOUS_ADBLOCK_PRESET, rawPrev)
                    }
                }
                root.optJSONObject("adBlockCustomConfig")?.let {
                    editor.putString(KEY_ADBLOCK_CUSTOM_CONFIG, it.toString())
                }
                root.optJSONArray("adBlockRemoteSubs")?.let {
                    editor.putString(KEY_ADBLOCK_REMOTE_SUBS, it.toString())
                }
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
                        if (o.optBoolean("isIncognito", false)) continue
                        val gid = if (o.isNull("groupId")) null else o.optString("groupId").takeIf { it.isNotBlank() }
                        add(
                            BrowserTab(
                                id = nextId(),
                                title = o.optString("title", "New tab"),
                                url = o.optString("url", ""),
                                isIncognito = false,
                                desktopMode = o.optBoolean("desktopMode", false),
                                pinned = o.optBoolean("pinned", false),
                                isLocked = o.optBoolean("isLocked", false),
                                groupId = gid
                            )
                        )
                    }
                }
            } else null

            val parsedTabGroups: List<TabGroup>? = if (BackupCategory.TAB_GROUPS in selectedCategories && root.has("tabGroups")) {
                val arr = root.optJSONArray("tabGroups") ?: JSONArray()
                val sanitizedArr = JSONArray()
                val list = buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        if (o.optBoolean("incognito", false)) continue
                        sanitizedArr.put(o)
                        add(
                            TabGroup(
                                id = o.optString("id").ifBlank { "grp_${nextId()}" },
                                name = o.optString("name", "Group"),
                                colorHex = o.optLong("colorHex", 0xFF60A5FA),
                                incognito = false,
                                collapsed = o.optBoolean("collapsed", false)
                            )
                        )
                    }
                }
                editor.putString(KEY_TAB_GROUPS, sanitizedArr.toString())
                list
            } else null

            val parsedArchivedTabs: List<ArchivedTabEntry>? = if (BackupCategory.ARCHIVED_TABS in selectedCategories && root.has("archivedTabs")) {
                val arr = root.optJSONArray("archivedTabs") ?: JSONArray()
                val sanitizedArr = JSONArray()
                val list = buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        if (o.optBoolean("isIncognito", false)) continue
                        sanitizedArr.put(o)
                        add(parseArchivedTab(o))
                    }
                }
                editor.putString(KEY_ARCHIVED_TABS, sanitizedArr.toString())
                list
            } else null

            val parsedArchivedGroups: List<ArchivedTabGroup>? = if (BackupCategory.ARCHIVED_TABS in selectedCategories && root.has("archivedGroups")) {
                val arr = root.optJSONArray("archivedGroups") ?: JSONArray()
                val sanitizedArr = JSONArray()
                val list = buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        if (o.optBoolean("incognito", false)) continue
                        val tArr = o.optJSONArray("tabs") ?: JSONArray()
                        val sanitizedTabs = JSONArray()
                        val inner = buildList<ArchivedTabEntry>(tArr.length()) {
                            for (j in 0 until tArr.length()) {
                                val tObj = tArr.optJSONObject(j) ?: continue
                                if (tObj.optBoolean("isIncognito", false)) continue
                                sanitizedTabs.put(tObj)
                                add(parseArchivedTab(tObj))
                            }
                        }
                        if (inner.isEmpty()) continue
                        sanitizedArr.put(
                            JSONObject()
                                .put("id", o.optString("id").ifBlank { "agrp_${nextId()}" })
                                .put("name", o.optString("name", "Group"))
                                .put("colorHex", o.optLong("colorHex", 0xFF60A5FA))
                                .put("incognito", false)
                                .put("archivedAtMs", o.optLong("archivedAtMs", 0L))
                                .put("tabs", sanitizedTabs)
                        )
                        add(
                            ArchivedTabGroup(
                                id = o.optString("id").ifBlank { "agrp_${nextId()}" },
                                name = o.optString("name", "Group"),
                                colorHex = o.optLong("colorHex", 0xFF60A5FA),
                                incognito = false,
                                tabs = inner,
                                archivedAtMs = o.optLong("archivedAtMs", 0L)
                            )
                        )
                    }
                }
                editor.putString(KEY_ARCHIVED_GROUPS, sanitizedArr.toString())
                list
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
                    put(
                        host,
                        SiteConfig(
                            host = host,
                            javascriptEnabled = if (obj.has("js") && !obj.isNull("js")) obj.getBoolean("js") else null,
                            adBlockEnabled = if (obj.has("ab") && !obj.isNull("ab")) obj.getBoolean("ab") else null,
                            popupsAllowed = if (obj.has("popups") && !obj.isNull("popups")) obj.getBoolean("popups") else null,
                            soundAllowed = if (obj.has("sound") && !obj.isNull("sound")) obj.getBoolean("sound") else null,
                            autoDownloadsAllowed = if (obj.has("autoDl") && !obj.isNull("autoDl")) obj.getBoolean("autoDl") else null,
                            desktopSite = if (obj.has("desktop") && !obj.isNull("desktop")) obj.getBoolean("desktop") else null,
                            thirdPartyCookiesAllowed = if (obj.has("cookies3p") && !obj.isNull("cookies3p")) obj.getBoolean("cookies3p") else null,
                            externalAppsAllowed = if (obj.has("extApps") && !obj.isNull("extApps")) obj.getBoolean("extApps") else null,
                            nightModeEnabled = if (obj.has("nightMode") && !obj.isNull("nightMode")) obj.getBoolean("nightMode") else null,
                            lastVisitedMs = obj.optLong("lastVisitedMs", 0L)
                        )
                    )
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
            if (cfg.popupsAllowed != null) obj.put("popups", cfg.popupsAllowed)
            if (cfg.soundAllowed != null) obj.put("sound", cfg.soundAllowed)
            if (cfg.autoDownloadsAllowed != null) obj.put("autoDl", cfg.autoDownloadsAllowed)
            if (cfg.desktopSite != null) obj.put("desktop", cfg.desktopSite)
            if (cfg.thirdPartyCookiesAllowed != null) obj.put("cookies3p", cfg.thirdPartyCookiesAllowed)
            if (cfg.externalAppsAllowed != null) obj.put("extApps", cfg.externalAppsAllowed)
            if (cfg.nightModeEnabled != null) obj.put("nightMode", cfg.nightModeEnabled)
            if (cfg.lastVisitedMs > 0L) obj.put("lastVisitedMs", cfg.lastVisitedMs)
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

    fun loadTabSwitcherStyle(): TabSwitcherStyle = TabSwitcherStyle.RECENT_STYLE
    fun saveTabSwitcherStyle(style: TabSwitcherStyle) {
        globalPrefs.edit().putString(KEY_TAB_SWITCHER_STYLE, TabSwitcherStyle.RECENT_STYLE.name).apply()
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
        }.filterNot { it.incognito }
    }

    fun saveTabGroups(items: List<TabGroup>) {
        val array = JSONArray()
        items.filterNot { it.incognito }.forEach { group ->
            array.put(
                JSONObject()
                    .put("id", group.id)
                    .put("name", group.name)
                    .put("colorHex", group.colorHex)
                    .put("incognito", false)
                    .put("collapsed", group.collapsed)
            )
        }
        prefs.edit().putString(KEY_TAB_GROUPS, array.toString()).apply()
    }

    fun loadArchivedTabs(): List<ArchivedTabEntry> {
        val raw = prefs.getString(KEY_ARCHIVED_TABS, null) ?: return emptyList()
        return parseJsonList(raw) { obj -> parseArchivedTab(obj) }.filterNot { it.isIncognito }
    }

    fun saveArchivedTabs(items: List<ArchivedTabEntry>) {
        val array = JSONArray()
        items.filterNot { it.isIncognito }.take(MAX_ARCHIVED_ITEMS).forEach { array.put(encodeArchivedTab(it)) }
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
            }.filterNot { it.isIncognito }
            ArchivedTabGroup(
                id = obj.getString("id"),
                name = obj.getString("name"),
                colorHex = obj.optLong("colorHex", TAB_GROUP_COLORS.first().hex),
                incognito = obj.optBoolean("incognito", false),
                tabs = tabs,
                archivedAtMs = obj.optLong("archivedAtMs", 0L)
            )
        }.filterNot { it.incognito || it.tabs.isEmpty() }
    }

    fun saveArchivedGroups(items: List<ArchivedTabGroup>) {
        val array = JSONArray()
        items.filterNot { it.incognito }.take(MAX_ARCHIVED_GROUPS).forEach { group ->
            val nonPrivateTabs = group.tabs.filterNot { it.isIncognito }
            if (nonPrivateTabs.isEmpty()) return@forEach
            val tabsArray = JSONArray()
            nonPrivateTabs.forEach { tabsArray.put(encodeArchivedTab(it)) }
            array.put(
                JSONObject()
                    .put("id", group.id)
                    .put("name", group.name)
                    .put("colorHex", group.colorHex)
                    .put("incognito", false)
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
            val legacyResumable = obj.optBoolean("resumable", true)
            val resumeStateRaw = obj.optString("resumeState", "")
            val parsedResumeState = ResumeSupportState.entries.firstOrNull { it.name == resumeStateRaw }
                ?: if (obj.has("resumable")) {
                    if (legacyResumable) ResumeSupportState.UNKNOWN else ResumeSupportState.UNSUPPORTED
                } else {
                    ResumeSupportState.UNKNOWN
                }
            val rawStatus = obj.optString("status", DownloadItem.STATUS_COMPLETED)
            // After process death/restart, previously running/queued downloads become Paused so they can resume cleanly.
            val restoredStatus = if (rawStatus == DownloadItem.STATUS_DOWNLOADING || rawStatus == DownloadItem.STATUS_QUEUED) {
                DownloadItem.STATUS_PAUSED
            } else rawStatus
            DownloadItem(
                id = obj.getLong("id"),
                fileName = obj.getString("fileName"),
                url = obj.getString("url"),
                systemDownloadId = obj.optLong("systemDownloadId", -1L),
                createdAt = obj.optLong("createdAt", 0L),
                mimeType = obj.optString("mimeType", ""),
                status = restoredStatus,
                downloadedBytes = obj.optLong("downloadedBytes", 0L),
                totalBytes = obj.optLong("totalBytes", 0L),
                speedBytesPerSec = 0L,
                filePath = obj.optString("filePath", "/storage/emulated/0/Download"),
                scheduledAtMs = obj.optLong("scheduledAtMs", 0L),
                scheduleTime = obj.optString("scheduleTime", ""),
                partsProgress = parts,
                resumable = parsedResumeState == ResumeSupportState.SUPPORTED,
                resumeState = parsedResumeState,
                customParts = obj.optInt("customParts", 8),
                activeParts = obj.optInt("activeParts", 0),
                retryLimit = obj.optInt("retryLimit", 3),
                speedLimitKBps = obj.optInt("speedLimitKBps", 0),
                fileExt = obj.optString("fileExt", ""),
                referer = obj.optString("referer", ""),
                etag = obj.optString("etag", ""),
                lastModified = obj.optString("lastModified", ""),
                lastError = obj.optString("lastError", ""),
                tempFilePath = obj.optString("tempFilePath", "")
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
                    .put("resumable", item.resumeState == ResumeSupportState.SUPPORTED)
                    .put("resumeState", item.resumeState.name)
                    .put("customParts", item.customParts)
                    .put("activeParts", item.activeParts)
                    .put("retryLimit", item.retryLimit)
                    .put("speedLimitKBps", item.speedLimitKBps)
                    .put("fileExt", item.fileExt)
                    .put("referer", item.referer)
                    .put("etag", item.etag)
                    .put("lastModified", item.lastModified)
                    .put("lastError", item.lastError)
                    .put("tempFilePath", item.tempFilePath)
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
            val rawHideFavorites = o.optBoolean("hideFavorites", false)
            val rawFavoritesLayout = TileLayoutStyle.entries.firstOrNull { it.name == o.optString("favoritesLayout") } ?: TileLayoutStyle.ROUND
            val normalizedFavoritesLayout = if (rawHideFavorites) TileLayoutStyle.HIDDEN else rawFavoritesLayout
            HomeCustomizationState(
                hideAppIcon = o.optBoolean("hideAppIcon", false),
                hideAppName = o.optBoolean("hideAppName", false),
                hideSearchBar = o.optBoolean("hideSearchBar", false),
                hideFavorites = normalizedFavoritesLayout == TileLayoutStyle.HIDDEN,
                showDateTime = o.optBoolean("showDateTime", true),
                showMicIcon = o.optBoolean("showMicIcon", false),
                showLensIcon = o.optBoolean("showLensIcon", false),
                enabledShortcuts = shortcuts,
                shortcutsLayout = TileLayoutStyle.entries.firstOrNull { it.name == o.optString("shortcutsLayout") } ?: TileLayoutStyle.PILL,
                shortcutsColored = o.optBoolean("shortcutsColored", true),
                favoritesLayout = normalizedFavoritesLayout,
                favoritesColored = o.optBoolean("favoritesColored", false),
                favoriteIconStyle = FavoriteIconStyle.entries.firstOrNull { it.name == o.optString("favoriteIconStyle") } ?: FavoriteIconStyle.GENERIC_TEXT,
                showRecentActivity = o.optBoolean("showRecentActivity", false),
                showThemeAndEditPill = o.optBoolean("showThemeAndEditPill", true)
            )
        } catch (_: Exception) { HomeCustomizationState() }
    }

    fun saveHomeCustomization(s: HomeCustomizationState) {
        val arr = JSONArray()
        s.enabledShortcuts.forEach { arr.put(it.name) }
        val isFavoritesHidden = s.favoritesLayout == TileLayoutStyle.HIDDEN
        val o = JSONObject()
            .put("hideAppIcon", s.hideAppIcon)
            .put("hideAppName", s.hideAppName)
            .put("hideSearchBar", s.hideSearchBar)
            .put("hideFavorites", isFavoritesHidden)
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
            .put("showThemeAndEditPill", s.showThemeAndEditPill)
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
        val raw = prefs.getString(KEY_SIDE_WINDOW_CUSTOM, null) ?: run {
            prefs.edit()
                .putBoolean("side_window_defaults_v2", true)
                .putBoolean("side_window_size_defaults_v4", true)
                .apply()
            return SideWindowCustomizationState()
        }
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
            val ordArr = o.optJSONArray("optionOrder")
            val optionOrder = if (ordArr != null) {
                SideWindowOption.normalizeOptionOrder(
                    buildList {
                        for (i in 0 until ordArr.length()) {
                            SideWindowOption.entries.firstOrNull { it.name == ordArr.optString(i) }?.let(::add)
                        }
                    }
                )
            } else SideWindowOption.entries.toList()
            val scArr = o.optJSONArray("topShortcuts")
            var shortcuts = if (scArr != null) {
                buildList {
                    for (i in 0 until scArr.length()) {
                        SideWindowShortcutId.entries.firstOrNull { it.name == scArr.optString(i) }?.let(::add)
                    }
                }.take(8)
            } else SideWindowCustomizationState().topShortcuts
            val hScArr = o.optJSONArray("hiddenShortcuts")
            val hiddenShortcuts = if (hScArr != null) {
                buildSet {
                    for (i in 0 until hScArr.length()) {
                        SideWindowShortcutId.entries.firstOrNull { it.name == hScArr.optString(i) }?.let(::add)
                    }
                }.intersect(shortcuts.toSet())
            } else emptySet()
            var layout = SideWindowShortcutLayout.entries.firstOrNull { it.name == o.optString("shortcutLayout") }
                ?: SideWindowShortcutLayout.COLORED
            var heightPct = o.optDouble("windowHeightPercent", 1.0).toFloat().coerceIn(0f, 1f)
            var bottomOffsetPct = o.optDouble("bottomOffsetPercent", 0.0).toFloat().coerceIn(0f, 1f)
            var migrated = false
            if (!prefs.getBoolean("side_window_defaults_v2", false)) {
                if (layout == SideWindowShortcutLayout.MATERIAL) {
                    layout = SideWindowShortcutLayout.COLORED
                    migrated = true
                }
                if (kotlin.math.abs(heightPct - 0.65f) < 0.01f) {
                    heightPct = 1.0f
                    migrated = true
                }
                prefs.edit().putBoolean("side_window_defaults_v2", true).apply()
            }
            val shortcutsColored = if (o.has("shortcutsColored")) {
                o.optBoolean("shortcutsColored", layout == SideWindowShortcutLayout.COLORED)
            } else {
                layout == SideWindowShortcutLayout.COLORED
            }
            if (!prefs.getBoolean("side_window_back_shortcut_v3", false)) {
                if (SideWindowShortcutId.BACK !in shortcuts) {
                    val mutable = shortcuts.toMutableList()
                    val fwdIdx = mutable.indexOf(SideWindowShortcutId.FORWARD)
                    val insertIdx = if (fwdIdx >= 0) fwdIdx else 0
                    if (mutable.size >= 8) {
                        mutable.removeAt(mutable.lastIndex)
                    }
                    mutable.add(insertIdx, SideWindowShortcutId.BACK)
                    shortcuts = mutable.take(8)
                    migrated = true
                }
                prefs.edit().putBoolean("side_window_back_shortcut_v3", true).apply()
            }
            if (!prefs.getBoolean("side_window_size_defaults_v4", false)) {
                if (kotlin.math.abs(heightPct - 1.0f) > 0.001f || kotlin.math.abs(bottomOffsetPct - 0.0f) > 0.001f) {
                    heightPct = 1.0f
                    bottomOffsetPct = 0.0f
                    migrated = true
                }
                prefs.edit().putBoolean("side_window_size_defaults_v4", true).apply()
            }
            val loaded = SideWindowCustomizationState(
                hiddenOptions = hidden,
                hiddenShortcuts = hiddenShortcuts.intersect(shortcuts.toSet()),
                optionOrder = optionOrder,
                topShortcuts = shortcuts,
                shortcutLayout = layout,
                shortcutsColored = shortcutsColored,
                windowHeightPercent = heightPct,
                bottomOffsetPercent = bottomOffsetPct
            )
            if (migrated) saveSideWindowCustomization(loaded)
            loaded
        } catch (_: Exception) { SideWindowCustomizationState() }
    }

    fun saveSideWindowCustomization(s: SideWindowCustomizationState) {
        val hArr = JSONArray(); s.hiddenOptions.forEach { hArr.put(it.name) }
        val ordArr = JSONArray(); SideWindowOption.normalizeOptionOrder(s.optionOrder).forEach { ordArr.put(it.name) }
        val normalizedShortcuts = s.topShortcuts.take(8)
        val scArr = JSONArray(); normalizedShortcuts.forEach { scArr.put(it.name) }
        val hScArr = JSONArray()
        s.hiddenShortcuts.intersect(normalizedShortcuts.toSet()).forEach { hScArr.put(it.name) }
        val o = JSONObject()
            .put("hiddenOptions", hArr)
            .put("hiddenShortcuts", hScArr)
            .put("optionOrder", ordArr)
            .put("topShortcuts", scArr)
            .put("shortcutLayout", s.shortcutLayout.name)
            .put("shortcutsColored", s.shortcutsColored)
            .put("windowHeightPercent", s.windowHeightPercent.coerceIn(0f, 1f).toDouble())
            .put("bottomOffsetPercent", s.bottomOffsetPercent.coerceIn(0f, 1f).toDouble())
        prefs.edit()
            .putBoolean("side_window_defaults_v2", true)
            .putBoolean("side_window_back_shortcut_v3", true)
            .putBoolean("side_window_size_defaults_v4", true)
            .putString(KEY_SIDE_WINDOW_CUSTOM, o.toString())
            .apply()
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
                showHistoryIcon = o.optBoolean("showHistoryIcon", false),
                showNewTabIcon = o.optBoolean("showNewTabIcon", false),
                showReloadIcon = o.optBoolean("showReloadIcon", false),
                showFavoriteIcon = o.optBoolean("showFavoriteIcon", false),
                showMediaGrabberIcon = o.optBoolean("showMediaGrabberIcon", true)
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
            .put("showNewTabIcon", s.showNewTabIcon)
            .put("showReloadIcon", s.showReloadIcon)
            .put("showFavoriteIcon", s.showFavoriteIcon)
            .put("showMediaGrabberIcon", s.showMediaGrabberIcon)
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
        FavoriteSite(id = 1L, title = "YouTube", url = "https://m.youtube.com"),
        FavoriteSite(id = 2L, title = "My GitHub", url = "https://github.com/thegoatvishy-art"),
        FavoriteSite(id = 3L, title = "News", url = "https://news.google.com")
    )

    private companion object {
        const val GLOBAL_PREFS_NAME = "breeze_browser_global"
        const val PERSONAL_PREFS_NAME = "breeze_browser_prefs"
        const val KEY_ACTIVE_PROFILE = "active_profile"
        const val KEY_PROFILES_LIST = "profiles_list"
        const val KEY_OPEN_TABS = "open_tabs"
        const val KEY_ACTIVE_TAB_ID = "active_tab_id"
        const val KEY_SITE_PERMISSIONS = "site_permissions"
        const val KEY_SITE_PERMISSION_RECORDS = "site_permission_records_v3"
        const val KEY_SITE_SETTINGS_POLICY = "site_settings_policy_v3"
        const val KEY_TOOLBAR_STYLE = "toolbar_style"
        const val KEY_SEARCH_ENGINE = "search_engine"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_USE_DYNAMIC_COLOR = "use_dynamic_color"
        const val KEY_DYNAMIC_BG_TINT_ENABLED = "dynamic_bg_tint_enabled"
        const val KEY_DYNAMIC_BG_TINT_INTENSITY = "dynamic_bg_tint_intensity"
        const val KEY_COLOR_PALETTE = "color_palette"
        const val KEY_CUSTOM_ACCENT_SEED = "custom_accent_seed"
        const val KEY_FORCE_DARK_WEB = "force_dark_web"
        const val KEY_HTTPS_ONLY = "https_only_mode"
        const val KEY_JS_ENABLED = "javascript_enabled"
        const val KEY_PRIVACY_CONFIG = "privacy_settings_config"
        const val KEY_ADBLOCK_ENABLED = "adblock_enabled"
        const val KEY_ADBLOCK_PRESET = "adblock_preset"
        const val KEY_PREVIOUS_ADBLOCK_PRESET = "previous_adblock_preset"
        const val KEY_ADBLOCK_CUSTOM_CONFIG = "adblock_custom_config"
        const val KEY_ADBLOCK_REMOTE_SUBS = "adblock_remote_subscriptions"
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
        const val KEY_CREDENTIALS_ENC = "saved_credentials_v2_enc"
        const val KEY_PW_UNLOCK_METHOD = "password_vault_unlock_method_v1"
        const val KEY_PW_PIN_HASH = "password_vault_pin_hash_v1"
        const val KEY_PW_PIN_LENGTH = "password_vault_pin_length_v1"
        const val KEY_PW_PIN_FAILED_ATTEMPTS = "password_vault_pin_failed_attempts_v1"
        const val KEY_PW_PIN_LOCKOUT_UNTIL = "password_vault_pin_lockout_until_v1"
        const val KEY_LAST_CLEANUP_MS = "last_privacy_cleanup_ms"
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
