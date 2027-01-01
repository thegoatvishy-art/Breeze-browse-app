package app.breeze.browser.browser.privacy

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.webkit.PermissionRequest
import android.webkit.WebStorage
import android.webkit.WebView
import app.breeze.browser.browser.BreezeWebViewFactory
import app.breeze.browser.browser.ProfileWebViewManager
import app.breeze.browser.browser.TabPreviewCache
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.HistoryItem
import app.breeze.browser.data.SiteConfig
import java.util.concurrent.atomic.AtomicInteger

/**
 * Centralized Android WebView adapter for Phase 3 Site Settings, All Sites Data,
 * async granular data clearing, site permission mapping, and private session teardown.
 *
 * Reuses [ProfileWebViewManager] exclusively — no duplicate CookieManager or WebStorage instances.
 */
object SiteSettingsManager {

    private val mainHandler = Handler(Looper.getMainLooper())

    fun isPrivateProfileIsolationSupported(): Boolean =
        ProfileWebViewManager.isMultiProfileSupported()

    /**
     * Loads and merges all known sites from WebStorage.getOrigins(), SiteConfigs,
     * Privacy overrides, History, and persisted SitePermissionRecords.
     *
     * Honesty rule: CookieManager exposes no enumeration/count API; we only report
     * a boolean [SiteEntrySummary.hasCookieHeader] when getCookie("https://$host") is non-blank.
     */
    fun loadAllSites(
        profileId: String,
        siteConfigs: Map<String, SiteConfig>,
        permissionRecords: List<SitePermissionRecord>,
        privacyOverrides: Map<String, SitePrivacyOverride>,
        history: List<HistoryItem>,
        onReady: (List<SiteEntrySummary>) -> Unit
    ) {
        val storage = ProfileWebViewManager.isolatedWebStorageOrNull(profileId, isIncognito = false)
        val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito = false)

        val storageByHost = HashMap<String, Pair<Long, Long>>()
        val permsByHost = permissionRecords.groupBy { SiteSecurityValidator.normalizeAndValidateHost(it.host) }
            .filterKeys { it.isNotEmpty() }

        val historyLastVisit = HashMap<String, Long>()
        history.forEach { item ->
            val h = SiteSecurityValidator.normalizeAndValidateHost(item.url)
            if (h.isNotEmpty()) {
                val prev = historyLastVisit[h] ?: 0L
                if (item.visitedAt > prev) historyLastVisit[h] = item.visitedAt
            }
        }

        val deliver: () -> Unit = {
            val allHosts = LinkedHashSet<String>()
            storageByHost.keys.forEach { allHosts.add(it) }
            siteConfigs.keys.map { SiteSecurityValidator.normalizeAndValidateHost(it) }
                .filter { it.isNotEmpty() }.forEach { allHosts.add(it) }
            permsByHost.keys.forEach { allHosts.add(it) }
            privacyOverrides.keys.map { SiteSecurityValidator.normalizeAndValidateHost(it) }
                .filter { it.isNotEmpty() }.forEach { allHosts.add(it) }
            historyLastVisit.keys.forEach { allHosts.add(it) }

            val entries = allHosts.map { host ->
                val usageQuota = storageByHost[host]
                val cfg = siteConfigs[host]
                val perms = permsByHost[host].orEmpty()
                val ov = privacyOverrides[host]
                val hasCookies = if (cm == null) false else try {
                    !cm.getCookie("https://$host").isNullOrBlank() ||
                        !cm.getCookie("http://$host").isNullOrBlank()
                } catch (_: Throwable) {
                    false
                }
                val hasOverrides = cfg != null && (
                    cfg.javascriptEnabled != null ||
                        cfg.adBlockEnabled != null ||
                        cfg.popupsAllowed != null ||
                        cfg.soundAllowed != null ||
                        cfg.autoDownloadsAllowed != null ||
                        cfg.desktopSite != null ||
                        cfg.thirdPartyCookiesAllowed != null ||
                        cfg.externalAppsAllowed != null
                    ) || (ov != null && (
                    ov.preset != null ||
                        ov.urlCleanerDisabled != null ||
                        ov.allowThirdPartyCookies != null ||
                        ov.allowHttp != null
                    ))
                val lastVisited = maxOf(
                    cfg?.lastVisitedMs ?: 0L,
                    historyLastVisit[host] ?: 0L,
                    perms.maxOfOrNull { it.lastVisitedMs } ?: 0L
                )
                SiteEntrySummary(
                    host = host,
                    origin = SiteSecurityValidator.originForHost(host),
                    hasStorageOrigin = usageQuota != null,
                    storageUsageBytes = usageQuota?.first ?: 0L,
                    storageQuotaBytes = usageQuota?.second ?: 0L,
                    hasCookieHeader = hasCookies,
                    permissions = perms.sortedBy { it.permission.title },
                    hasOverrides = hasOverrides,
                    lastVisitedMs = lastVisited
                )
            }.sortedBy { it.host }

            mainHandler.post { onReady(entries) }
        }

        if (storage == null) {
            deliver()
            return
        }
        try {
            storage.getOrigins { origins ->
                origins?.values?.forEach { raw ->
                    val origin = raw as? WebStorage.Origin ?: return@forEach
                    val h = SiteSecurityValidator.normalizeAndValidateHost(origin.origin.orEmpty())
                    if (h.isNotEmpty()) {
                        val prev = storageByHost[h]
                        val usage = origin.usage + (prev?.first ?: 0L)
                        val quota = maxOf(origin.quota, prev?.second ?: 0L)
                        storageByHost[h] = usage to quota
                    }
                }
                deliver()
            }
        } catch (_: Throwable) {
            deliver()
        }
    }

    fun loadOriginStorageUsage(
        host: String,
        profileId: String,
        isIncognito: Boolean = false,
        onReady: (hasOrigin: Boolean, usageBytes: Long) -> Unit
    ) {
        val norm = SiteSecurityValidator.normalizeAndValidateHost(host)
        if (norm.isEmpty()) {
            mainHandler.post { onReady(false, 0L) }
            return
        }
        try {
            val storage = ProfileWebViewManager.isolatedWebStorageOrNull(profileId, isIncognito = isIncognito)
                ?: run {
                    mainHandler.post { onReady(false, 0L) }
                    return
                }
            storage.getOrigins { origins ->
                var hasOrigin = false
                var totalBytes = 0L
                origins?.values?.forEach { raw ->
                    val origin = raw as? WebStorage.Origin ?: return@forEach
                    val h = SiteSecurityValidator.normalizeAndValidateHost(origin.origin.orEmpty())
                    if (h == norm) {
                        hasOrigin = true
                        totalBytes += origin.usage.coerceAtLeast(0L)
                    }
                }
                mainHandler.post { onReady(hasOrigin, totalBytes) }
            }
        } catch (_: Throwable) {
            mainHandler.post { onReady(false, 0L) }
        }
    }

    /**
     * Deletes WebStorage origin data for [host] and expires visible cookies on best-effort basis.
     * Never claims guaranteed deletion of HttpOnly or partitioned third-party cookies.
     */
    fun clearSiteData(
        host: String,
        profileId: String,
        isIncognito: Boolean = false,
        onComplete: (message: String) -> Unit
    ) {
        val norm = SiteSecurityValidator.normalizeAndValidateHost(host)
        if (norm.isEmpty()) {
            onComplete("Invalid site domain")
            return
        }
        try {
            val storage = ProfileWebViewManager.isolatedWebStorageOrNull(profileId, isIncognito = isIncognito)
            storage?.deleteOrigin("https://$norm")
            storage?.deleteOrigin("http://$norm")
            storage?.deleteOrigin("https://www.$norm")
            storage?.deleteOrigin("http://www.$norm")
        } catch (_: Throwable) {
            // Best-effort OEM WebView fallback
        }
        val expiredCount = expireVisibleCookiesBestEffort(norm, profileId, isIncognito = isIncognito)
        val msg = if (expiredCount > 0) {
            "Cleared storage & expired $expiredCount visible cookie${if (expiredCount == 1) "" else "s"} for $norm"
        } else {
            "Cleared site storage for $norm (WebView cannot enumerate hidden cookies)"
        }
        mainHandler.post { onComplete(msg) }
    }

    fun deleteCookiesBestEffort(
        host: String,
        profileId: String,
        isIncognito: Boolean = false,
        onComplete: (message: String) -> Unit
    ) {
        val norm = SiteSecurityValidator.normalizeAndValidateHost(host)
        if (norm.isEmpty()) {
            onComplete("Invalid site domain")
            return
        }
        val expiredCount = expireVisibleCookiesBestEffort(norm, profileId, isIncognito = isIncognito)
        val msg = if (expiredCount > 0) {
            "Expired $expiredCount visible cookie${if (expiredCount == 1) "" else "s"} for $norm"
        } else {
            "No visible cookies found for $norm (HttpOnly cookies require global wipe)"
        }
        mainHandler.post { onComplete(msg) }
    }

    private fun expireVisibleCookiesBestEffort(
        normHost: String,
        profileId: String,
        isIncognito: Boolean = false
    ): Int {
        val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito = isIncognito)
            ?: return 0
        val targets = listOf("https://$normHost", "http://$normHost", "https://www.$normHost", "http://www.$normHost")
        var expired = 0
        val seenNames = HashSet<String>()
        for (url in targets) {
            val raw = try { cm.getCookie(url) } catch (_: Throwable) { null } ?: continue
            raw.split(';').forEach { part ->
                val name = part.substringBefore('=').trim()
                if (name.isNotEmpty() && seenNames.add("$url|$name")) {
                    try {
                        cm.setCookie(url, "$name=; Max-Age=0; Path=/")
                        cm.setCookie(url, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
                        expired++
                    } catch (_: Throwable) {}
                }
            }
        }
        try { cm.flush() } catch (_: Throwable) {}
        return expired
    }

    /**
     * Granular async browsing data wipe.
     * Invokes [onComplete] ONLY after CookieManager.removeAllCookies callback and synchronous steps finish.
     */
    fun clearBrowsingDataAsync(
        context: Context,
        activeWebView: WebView?,
        profileId: String,
        selection: ClearDataSelection,
        onClearHistory: () -> Unit,
        onClearPermissions: () -> Unit,
        onComplete: (ClearDataResult) -> Unit,
        isIncognito: Boolean = false,
        onClearOpenTabs: () -> Unit = {}
    ) {
        if (!selection.anySelected) {
            mainHandler.post { onComplete(ClearDataResult(message = "Nothing selected")) }
            return
        }
        val pendingAsync = AtomicInteger(1) // guard until all synchronous launches enqueue
        var cookiesDone = false
        val finishOne: () -> Unit = {
            if (pendingAsync.decrementAndGet() == 0) {
                val clearedParts = buildList {
                    if (selection.history) add("history")
                    if (selection.openTabs) add("open tabs")
                    if (selection.cache) add("cache")
                    if (selection.cookies && cookiesDone) add("cookies")
                    if (selection.storage) add("site storage")
                    if (selection.permissions && !isIncognito) add("site permissions")
                }
                val msg = if (clearedParts.isEmpty()) {
                    "Selected data cleared"
                } else {
                    "Cleared ${clearedParts.joinToString(", ")}"
                }
                mainHandler.post {
                    onComplete(
                        ClearDataResult(
                            historyCleared = selection.history,
                            cacheCleared = selection.cache,
                            cookiesCleared = selection.cookies && cookiesDone,
                            storageCleared = selection.storage,
                            permissionsCleared = selection.permissions && !isIncognito,
                            openTabsCleared = selection.openTabs,
                            message = msg
                        )
                    )
                }
            }
        }

        if (selection.history) {
            try { activeWebView?.clearHistory() } catch (_: Throwable) {}
            if (!isIncognito) {
                onClearHistory()
            }
        }
        if (selection.openTabs) {
            onClearOpenTabs()
        }
        if (selection.cache) {
            try {
                activeWebView?.clearCache(true)
                // Never wipe the entire cacheDir (updates, sound effects, subtitles, other profiles).
                if (!isIncognito && ProfileWebViewManager.isDefaultProfile(profileId, isIncognito)) {
                    java.io.File(context.cacheDir, "favicons").deleteRecursively()
                }
            } catch (_: Throwable) {}
        }
        if (selection.storage) {
            try {
                activeWebView?.clearFormData()
                ProfileWebViewManager.isolatedWebStorageOrNull(profileId, isIncognito = isIncognito)?.deleteAllData()
            } catch (_: Throwable) {}
        }
        if (selection.permissions && !isIncognito) {
            onClearPermissions()
        }
        if (selection.cookies) {
            val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito = isIncognito)
            if (cm != null) {
                pendingAsync.incrementAndGet()
                try {
                    cm.removeAllCookies {
                        try { cm.flush() } catch (_: Throwable) {}
                        cookiesDone = true
                        finishOne()
                    }
                } catch (_: Throwable) {
                    finishOne()
                }
            }
        }
        finishOne()
    }

    /**
     * Explicit Private Session teardown:
     * destroys all private WebViews, removes cached tab previews, and deletes the isolated
     * Chromium Profile if supported by the device WebView.
     */
    fun endPrivateSession(
        privateWebViews: List<WebView>,
        privateTabIds: List<Long>,
        onComplete: (isolatedWipeSucceeded: Boolean, message: String) -> Unit
    ) {
        privateWebViews.forEach { BreezeWebViewFactory.destroySafely(it) }
        privateTabIds.forEach { TabPreviewCache.remove(it) }
        val isolated = ProfileWebViewManager.deletePrivateSessionData()
        val msg = if (isolated) {
            "Private session ended & isolated cookies/storage wiped"
        } else {
            "Private tabs closed. Note: this WebView version shares cookies with normal tabs (no MULTI_PROFILE)."
        }
        mainHandler.post { onComplete(isolated, msg) }
    }

    fun mapWebViewPermissionResources(request: PermissionRequest): List<SitePermissionType> {
        val resources = request.resources ?: return emptyList()
        return buildList {
            for (res in resources) {
                when (res) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> add(SitePermissionType.CAMERA)
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> add(SitePermissionType.MICROPHONE)
                    PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> add(SitePermissionType.PROTECTED_CONTENT)
                }
            }
        }.distinct()
    }

    fun androidRuntimePermissionsFor(types: List<SitePermissionType>): List<String> = buildList {
        if (SitePermissionType.CAMERA in types) add(android.Manifest.permission.CAMERA)
        if (SitePermissionType.MICROPHONE in types) add(android.Manifest.permission.RECORD_AUDIO)
        if (SitePermissionType.LOCATION in types) {
            add(android.Manifest.permission.ACCESS_FINE_LOCATION)
            add(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }.distinct()

    fun openAppSystemSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun formatStorageBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.ROOT, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(java.util.Locale.ROOT, "%.1f MB", mb)
    }

    fun buildMediaSoundGuardJs(soundAllowed: Boolean): String = """
        (function() {
          try {
            window.__breezeMuteSound = ${!soundAllowed};
            document.querySelectorAll('video, audio').forEach(function(m) {
              try {
                if (!${soundAllowed}) {
                  m.muted = true;
                  m.volume = 0;
                }
              } catch (e) {}
            });
            if (!window.__breezeSoundGuardInstalled) {
              window.__breezeSoundGuardInstalled = true;
              document.addEventListener('play', function(ev) {
                if (window.__breezeMuteSound && ev.target) {
                  try { ev.target.muted = true; ev.target.volume = 0; } catch (e) {}
                }
              }, true);
            }
          } catch (e) {}
        })();
    """.trimIndent()

    fun buildJsFeatureGuards(
        notificationsBlocked: Boolean,
        motionBlocked: Boolean,
        clipboardBlocked: Boolean
    ): String = """
        (function() {
          try {
            if ($notificationsBlocked && typeof window.Notification === 'function') {
              try {
                Object.defineProperty(window.Notification, 'permission', { get: function() { return 'denied'; }, configurable: true });
                window.Notification.requestPermission = function() { return Promise.resolve('denied'); };
              } catch (e) {}
            }
            if ($motionBlocked) {
              try {
                window.DeviceMotionEvent = undefined;
                window.DeviceOrientationEvent = undefined;
              } catch (e) {}
            }
            if ($clipboardBlocked && navigator.clipboard && navigator.clipboard.readText) {
              try {
                navigator.clipboard.readText = function() { return Promise.reject(new DOMException('Blocked by site settings', 'NotAllowedError')); };
              } catch (e) {}
            }
          } catch (e) {}
        })();
    """.trimIndent()

    fun originDisplayLabel(urlOrHost: String): String {
        val h = UrlUtils.canonicalHost(urlOrHost)
        return h.ifBlank { SiteSecurityValidator.normalizeAndValidateHost(urlOrHost) }
    }
}
