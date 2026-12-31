package app.breeze.browser

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import app.breeze.browser.browser.TabPreviewCache
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.data.FaviconLoader
import app.breeze.browser.data.GuestSessionManager
import app.breeze.browser.data.MediaPreviewLoader

/**
 * Installs crash/diagnostic logging (including API 30+ ApplicationExitInfo inspection for native
 * crashes/SIGSEGV/ANR/OOM), configures low-RAM cache budgets, trims memory caches on pressure,
 * and cleans up any abandoned Guest session data before any Activity starts.
 */
class BreezeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashDiagnosticsLogger.install(this, deferDiskWork = true)
        GuestSessionManager.cleanupAbandonedSessionsAsync(this)
        val isLowRam = runCatching {
            (getSystemService(ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
        }.getOrDefault(false)
        FaviconLoader.configureForLowRam(isLowRam)
        MediaPreviewLoader.configureForLowRam(isLowRam)
        TabPreviewCache.configureForLowRam(isLowRam)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                FaviconLoader.trimMemory(clearAll = true)
                MediaPreviewLoader.trimMemory(clearAll = true)
                TabPreviewCache.trimMemory(clearAll = true)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
                level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                FaviconLoader.trimMemory(clearAll = false)
                MediaPreviewLoader.trimMemory(clearAll = false)
                TabPreviewCache.trimMemory(clearAll = false)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        FaviconLoader.trimMemory(clearAll = true)
        MediaPreviewLoader.trimMemory(clearAll = true)
        TabPreviewCache.trimMemory(clearAll = true)
    }
}
