package app.breeze.browser.webapp

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.WebStorage
import android.webkit.WebView
import app.breeze.browser.MainActivity
import app.breeze.browser.browser.ProfileWebViewManager
import app.breeze.browser.browser.privacy.SiteSecurityValidator
import java.io.File

/**
 * Actual Android OS integration for Installed Web Apps:
 * - Pinned launcher shortcuts with custom name, real bitmap/adaptive icon, and stable ID.
 * - Independent Recents task routing via [WebAppActivity] when [InstalledWebApp.standalone] is true.
 * - Browser-hosted web app launch via [MainActivity] when [InstalledWebApp.standalone] is false.
 * - Per-app isolated cache/storage measurement, clearing, and uninstall cleanup.
 */
object WebAppAndroidManager {

    const val ACTION_LAUNCH_WEBAPP = "app.breeze.browser.action.LAUNCH_WEBAPP"
    const val EXTRA_WEBAPP_ID = "app.breeze.browser.extra.WEBAPP_ID"
    const val EXTRA_WEBAPP_URL = "app.breeze.browser.extra.WEBAPP_URL"
    const val EXTRA_OPEN_APP_SETTINGS = "app.breeze.browser.extra.OPEN_APP_SETTINGS"

    private const val SHORTCUT_ID_PREFIX = "webapp_"
    private val mainHandler = Handler(Looper.getMainLooper())

    fun shortcutIdFor(appId: String): String = "$SHORTCUT_ID_PREFIX$appId"

    fun isIsolatedStorageSupported(): Boolean = ProfileWebViewManager.isMultiProfileSupported()

    /**
     * Builds the launch intent for an installed web app.
     * - Standalone ON -> dedicated [WebAppActivity] document task (unique `breeze-webapp://<id>` data URI)
     *   so Android displays it as its own Recents entry alongside other installed apps.
     * - Standalone OFF -> [MainActivity] with [ACTION_LAUNCH_WEBAPP] so it opens within the browser task
     *   while still honoring Full Screen, Open Other Sites Separately, and Isolation.
     */
    fun buildLaunchIntent(context: Context, app: InstalledWebApp): Intent {
        val targetClass = if (app.standalone) WebAppActivity::class.java else MainActivity::class.java
        return Intent(context, targetClass).apply {
            action = ACTION_LAUNCH_WEBAPP
            setPackage(context.packageName)
            data = Uri.parse("breeze-webapp://${app.id}")
            putExtra(EXTRA_WEBAPP_ID, app.id)
            putExtra(EXTRA_WEBAPP_URL, app.startUrl.ifBlank { app.url })
            if (app.standalone) {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS
                )
            } else {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
    }

    fun launchApp(context: Context, app: InstalledWebApp): Boolean {
        return try {
            WebAppStore.touchLaunched(context, app.id)
            context.startActivity(buildLaunchIntent(context, app))
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openInBrowser(context: Context, url: String): Boolean {
        val clean = url.trim()
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
                setPackage(context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Loads the persisted bitmap for [app] or generates a crisp monogram fallback bitmap. */
    fun loadAppBitmap(app: InstalledWebApp, maxPx: Int = 256): Bitmap {
        val path = app.iconPath?.takeIf { it.isNotBlank() } ?: app.detectedIconPath
        if (!path.isNullOrBlank()) {
            val file = File(path)
            if (file.exists() && file.length() > 0L) {
                val decoded = runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    var sample = 1
                    while (opts.outWidth / sample > maxPx || opts.outHeight / sample > maxPx) {
                        sample *= 2
                    }
                    BitmapFactory.decodeFile(
                        file.absolutePath,
                        BitmapFactory.Options().apply { inSampleSize = sample }
                    )
                }.getOrNull()
                if (decoded != null) return decoded
            }
        }
        return WebAppManifestInspector.generateFallbackIconBitmap(
            name = app.effectiveName,
            themeColorHex = app.themeColorHex,
            sizePx = maxPx.coerceAtLeast(192)
        )
    }

    private fun buildShortcutInfo(context: Context, app: InstalledWebApp): ShortcutInfo {
        val label = app.effectiveName
        val bitmap = loadAppBitmap(app, maxPx = 256)
        val icon = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Icon.createWithBitmap(bitmap)
        } else {
            Icon.createWithBitmap(bitmap)
        }
        return ShortcutInfo.Builder(context, shortcutIdFor(app.id))
            .setShortLabel(WebAppRules.shortLabel(label))
            .setLongLabel(label.take(48))
            .setIcon(icon)
            .setIntent(buildLaunchIntent(context, app))
            .build()
    }

    enum class ShortcutOutcome {
        REQUESTED,
        UPDATED,
        UNSUPPORTED,
        FAILED
    }

    /**
     * Pins a new launcher shortcut or updates an already-pinned shortcut for [app].
     * Returns an honest status enum reflecting the launcher's capabilities.
     */
    fun pinOrUpdateShortcut(
        context: Context,
        app: InstalledWebApp,
        updateOnlyIfPinned: Boolean = false
    ): ShortcutOutcome {
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return ShortcutOutcome.UNSUPPORTED
        val id = shortcutIdFor(app.id)
        return try {
            val info = buildShortcutInfo(context, app)
            val alreadyPinned = runCatching { sm.pinnedShortcuts.any { it.id == id } }.getOrDefault(false)
            if (alreadyPinned) {
                sm.enableShortcuts(listOf(id))
                val updated = sm.updateShortcuts(listOf(info))
                if (updated) ShortcutOutcome.UPDATED else ShortcutOutcome.FAILED
            } else if (updateOnlyIfPinned) {
                ShortcutOutcome.UPDATED
            } else if (sm.isRequestPinShortcutSupported) {
                val ok = sm.requestPinShortcut(info, null)
                if (ok) ShortcutOutcome.REQUESTED else ShortcutOutcome.FAILED
            } else {
                ShortcutOutcome.UNSUPPORTED
            }
        } catch (_: Throwable) {
            ShortcutOutcome.FAILED
        }
    }

    fun isShortcutPinned(context: Context, appId: String): Boolean {
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return false
        val id = shortcutIdFor(appId)
        return runCatching { sm.pinnedShortcuts.any { it.id == id } }.getOrDefault(false)
    }

    /**
     * Updates Android Recents card title, icon, and accent bar color for [activity] so
     * Standalone apps appear with their own identity in the Recents overview.
     */
    fun applyTaskDescription(activity: android.app.Activity, app: InstalledWebApp) {
        val label = app.effectiveName
        val bitmap = loadAppBitmap(app, maxPx = 192)
        val primaryColor = app.themeColorHex?.let { runCatching { Color.parseColor(it) }.getOrNull() }
            ?: Color.parseColor("#181A1B")
        runCatching {
            val desc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ActivityManager.TaskDescription.Builder()
                    .setLabel(label)
                    .setPrimaryColor(primaryColor)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                ActivityManager.TaskDescription(label, bitmap, primaryColor)
            }
            activity.setTaskDescription(desc)
        }
    }

    /**
     * Measures storage used by [app].
     * - For isolated apps on MULTI_PROFILE WebViews, sums every origin inside that app's dedicated
     *   Chromium Profile plus its local icon files.
     * - For shared-profile apps, reports only origins matching [app.originHost] plus local icons.
     */
    fun measureAppStorage(
        context: Context,
        app: InstalledWebApp,
        onReady: (totalBytes: Long, isPerAppIsolated: Boolean) -> Unit
    ) {
        val localFilesBytes = WebAppStore.dirSizeBytes(WebAppStore.appDir(context, app.id))
        val actuallyIsolated = app.isolatedData && isIsolatedStorageSupported()
        val storage = ProfileWebViewManager.isolatedWebStorageOrNull(app.effectiveProfileId, isIncognito = false)
        val targetHost = InstalledWebApp.normalizeHost(app.originHost)
        if (storage == null) {
            mainHandler.post { onReady(localFilesBytes, actuallyIsolated) }
            return
        }
        try {
            storage.getOrigins { origins ->
                var webBytes = 0L
                origins?.values?.forEach { raw ->
                    val origin = raw as? WebStorage.Origin ?: return@forEach
                    if (actuallyIsolated) {
                        webBytes += origin.usage.coerceAtLeast(0L)
                    } else {
                        val originHost = SiteSecurityValidator.normalizeAndValidateHost(origin.origin.orEmpty())
                        if (originHost == targetHost) {
                            webBytes += origin.usage.coerceAtLeast(0L)
                        }
                    }
                }
                mainHandler.post { onReady(localFilesBytes + webBytes, actuallyIsolated) }
            }
        } catch (_: Throwable) {
            mainHandler.post { onReady(localFilesBytes, actuallyIsolated) }
        }
    }

    /**
     * Clears HTTP cache for [app]. When [app] runs in an isolated WebView instance, calls
     * `clearCache(true)` on that WebView. Note: Android WebView does not expose a per-profile
     * headless disk-cache wipe API without an attached WebView instance.
     */
    fun clearAppCache(
        context: Context,
        app: InstalledWebApp,
        activeWebView: WebView?
    ): String {
        return if (activeWebView != null && (app.isolatedData && isIsolatedStorageSupported())) {
            runCatching { activeWebView.clearCache(true) }
            "Cache cleared for ${app.effectiveName}"
        } else if (activeWebView != null) {
            runCatching { activeWebView.clearCache(false) }
            "Cleared in-memory cache for ${app.effectiveName}"
        } else if (app.isolatedData && isIsolatedStorageSupported()) {
            "Open ${app.effectiveName} once to clear its WebView cache (or use Clear app data)"
        } else {
            "Shared WebView cache cannot be isolated per site without affecting the browser"
        }
    }

    /**
     * Clears ONLY this installed app's data:
     * - When isolated + MULTI_PROFILE supported: deletes the app's entire Chromium Profile
     *   (cookies, LocalStorage, IndexedDB, cache, permissions) and its isolated history without
     *   touching any other app or normal browser data.
     * - When non-isolated (or legacy WebView): deletes only this app's origin storage and visible
     *   cookies on a best-effort basis without wiping normal browser tabs/history.
     */
    fun clearAppData(
        context: Context,
        app: InstalledWebApp,
        activeWebView: WebView? = null,
        onComplete: (message: String) -> Unit
    ) {
        val actuallyIsolated = app.isolatedData && isIsolatedStorageSupported()
        WebAppStore.clearIsolatedHistory(context, app.id)
        if (actuallyIsolated) {
            runCatching { activeWebView?.clearCache(true) }
            runCatching { activeWebView?.clearHistory() }
            runCatching { ProfileWebViewManager.deleteProfileData(context, app.effectiveProfileId) }
            mainHandler.post {
                onComplete("Cleared isolated cookies, storage, cache, and history for ${app.effectiveName}")
            }
        } else {
            val host = InstalledWebApp.normalizeHost(app.originHost)
            val storage = ProfileWebViewManager.isolatedWebStorageOrNull(app.effectiveProfileId, isIncognito = false)
            runCatching {
                storage?.deleteOrigin("https://$host")
                storage?.deleteOrigin("http://$host")
                storage?.deleteOrigin("https://www.$host")
                storage?.deleteOrigin("http://www.$host")
            }
            val cm = ProfileWebViewManager.isolatedCookieManagerOrNull(app.effectiveProfileId, isIncognito = false)
            if (cm != null) {
                runCatching {
                    for (u in listOf("https://$host", "http://$host", "https://www.$host", "http://www.$host")) {
                        val raw = cm.getCookie(u) ?: continue
                        raw.split(';').forEach { part ->
                            val name = part.substringBefore('=').trim()
                            if (name.isNotEmpty()) {
                                cm.setCookie(u, "$name=; Max-Age=0; Path=/")
                                cm.setCookie(u, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
                            }
                        }
                    }
                    cm.flush()
                }
            }
            mainHandler.post {
                onComplete(
                    if (app.isolatedData) {
                        "Cleared origin storage & visible cookies for ${app.effectiveName} (this WebView lacks Multi-Profile isolation)"
                    } else {
                        "Cleared origin storage & visible cookies for ${app.effectiveName}"
                    }
                )
            }
        }
    }

    /**
     * Uninstalls [app]: disables its pinned Home Screen shortcut (Android does not allow apps to
     * silently delete user-pinned launcher icons), removes dynamic shortcuts, clears isolated
     * profile data & history, deletes persisted icons, and removes it from [WebAppStore].
     */
    fun uninstallApp(
        context: Context,
        app: InstalledWebApp,
        activeWebView: WebView? = null,
        onComplete: (List<InstalledWebApp>, String) -> Unit
    ) {
        val id = shortcutIdFor(app.id)
        var hadPinned = false
        runCatching {
            val sm = context.getSystemService(ShortcutManager::class.java)
            if (sm != null) {
                hadPinned = sm.pinnedShortcuts.any { it.id == id }
                sm.removeDynamicShortcuts(listOf(id))
                if (hadPinned) {
                    sm.disableShortcuts(listOf(id), "${app.effectiveName} was uninstalled")
                }
            }
        }
        clearAppData(context, app, activeWebView) {
            val remaining = WebAppStore.delete(context, app.id)
            val note = if (hadPinned) {
                "Uninstalled ${app.effectiveName}. Home Screen icon disabled (remove manually from launcher)."
            } else {
                "Uninstalled ${app.effectiveName}."
            }
            mainHandler.post { onComplete(remaining, note) }
        }
    }
}
