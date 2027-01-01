package app.breeze.browser.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.breeze.browser.browser.ProfileWebViewManager
import java.io.File
import java.util.UUID

/**
 * Manages temporary isolated Guest sessions similar to desktop Chrome Guest Mode.
 * - Creates a dedicated temp directory with a marker file inside app-private filesDir.
 * - Tracks temporary SharedPreferences names (`breeze_guest_prefs_<id>`) so Guest writes never
 *   touch regular profile storage.
 * - Cleans up on explicit Exit Guest AND detects/cleans abandoned sessions on next app launch
 *   (e.g. after force-stop or process crash). Never touches regular profiles or shared downloads.
 */
object GuestSessionManager {

    const val GUEST_PROFILE_ID = "breeze_guest_session"
    const val GUEST_DIR_PREFIX = "guest_session_"
    const val GUEST_PREFS_PREFIX = "breeze_guest_prefs_"
    const val MARKER_FILE_NAME = "session.marker"

    @Volatile
    private var activeSessionId: String? = null

    data class GuestSessionHandle(
        val sessionId: String,
        val directory: File,
        val prefsName: String
    )

    fun startSession(filesDir: File): GuestSessionHandle {
        val sessionId = UUID.randomUUID().toString().replace("-", "").take(16)
        activeSessionId = sessionId
        val dir = File(filesDir, "$GUEST_DIR_PREFIX$sessionId")
        if (!dir.exists()) dir.mkdirs()
        val marker = File(dir, MARKER_FILE_NAME)
        runCatching {
            marker.writeText("guest=$sessionId\ncreatedAt=${System.currentTimeMillis()}\n", Charsets.UTF_8)
        }
        return GuestSessionHandle(
            sessionId = sessionId,
            directory = dir,
            prefsName = "$GUEST_PREFS_PREFIX$sessionId"
        )
    }

    fun startSession(context: Context): GuestSessionHandle {
        return startSession(context.filesDir)
    }

    fun endSession(filesDir: File, handle: GuestSessionHandle?): Boolean {
        if (handle == null) return true
        if (activeSessionId == handle.sessionId) activeSessionId = null
        return deleteGuestDirectory(filesDir, handle.directory)
    }

    fun endSession(context: Context, handle: GuestSessionHandle?): Boolean {
        if (handle == null) return true
        if (activeSessionId == handle.sessionId) activeSessionId = null
        val dirDeleted = deleteGuestDirectory(context.filesDir, handle.directory)
        val prefsDeleted = deleteGuestPrefs(context, handle.prefsName)
        runCatching { ProfileWebViewManager.deleteGuestSessionData() }
        return dirDeleted && prefsDeleted
    }

    /**
     * Scans filesDir and shared_prefs for abandoned Guest session directories/prefs left behind by
     * crashes or force-closes and removes them cleanly without touching any regular profile data.
     * Returns the count of abandoned guest directories removed.
     */
    fun cleanupAbandonedDirectories(filesDir: File): Int {
        if (!filesDir.isDirectory) return 0
        val children = filesDir.listFiles() ?: return 0
        var removed = 0
        for (child in children) {
            if (child.isDirectory && child.name.startsWith(GUEST_DIR_PREFIX)) {
                if (deleteGuestDirectory(filesDir, child)) {
                    removed++
                }
            }
        }
        return removed
    }

    fun cleanupAbandonedSessions(context: Context): Int {
        val dirsRemoved = cleanupAbandonedDirectories(context.filesDir)
        val prefsRemoved = cleanupAbandonedPrefs(context)
        runCatching { ProfileWebViewManager.deleteGuestSessionData() }
        return dirsRemoved + prefsRemoved
    }

    /**
     * Defers abandoned Guest session and Chromium profile cleanup off the main thread during cold
     * launch so WebView provider initialization never delays the splash icon or first frame.
     */
    fun cleanupAbandonedSessionsAsync(context: Context) {
        val app = context.applicationContext ?: context
        Thread({
            val skipId = activeSessionId
            var foundAbandoned = false
            val filesDir = app.filesDir
            if (filesDir.isDirectory) {
                filesDir.listFiles()?.forEach { child ->
                    if (child.isDirectory &&
                        child.name.startsWith(GUEST_DIR_PREFIX) &&
                        (skipId == null || child.name != "$GUEST_DIR_PREFIX$skipId")
                    ) {
                        if (deleteGuestDirectory(filesDir, child)) {
                            foundAbandoned = true
                        }
                    }
                }
            }
            if (cleanupAbandonedPrefs(app, skipSessionId = skipId) > 0) {
                foundAbandoned = true
            }
            // Chromium ProfileStore is UI-thread-only; defer deletion to an idle main-thread turn
            // and skip WebView initialization completely when no abandoned Guest data existed.
            if (foundAbandoned && activeSessionId == null) {
                runCatching {
                    Handler(Looper.getMainLooper()).post {
                        runCatching {
                            Looper.myQueue().addIdleHandler {
                                if (activeSessionId == null) {
                                    runCatching { ProfileWebViewManager.deleteGuestSessionData() }
                                }
                                false
                            }
                        }.onFailure {
                            if (activeSessionId == null) {
                                runCatching { ProfileWebViewManager.deleteGuestSessionData() }
                            }
                        }
                    }
                }
            }
        }, "breeze-guest-cleanup").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }.start()
    }

    private fun deleteGuestDirectory(filesDir: File, targetDir: File): Boolean {
        return runCatching {
            val canonicalRoot = filesDir.canonicalFile
            val canonicalTarget = targetDir.canonicalFile
            if (canonicalTarget.parentFile != canonicalRoot || !canonicalTarget.name.startsWith(GUEST_DIR_PREFIX)) {
                return false
            }
            if (!canonicalTarget.exists()) return true
            canonicalTarget.deleteRecursively()
        }.getOrDefault(false)
    }

    private fun deleteGuestPrefs(context: Context, prefsName: String): Boolean {
        if (!prefsName.startsWith(GUEST_PREFS_PREFIX)) return false
        return runCatching {
            context.deleteSharedPreferences(prefsName)
        }.recoverCatching {
            context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
        }.getOrDefault(false)
    }

    private fun cleanupAbandonedPrefs(context: Context, skipSessionId: String? = null): Int {
        val sharedPrefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
        if (!sharedPrefsDir.isDirectory) return 0
        val files = sharedPrefsDir.listFiles() ?: return 0
        var removed = 0
        for (file in files) {
            val name = file.name
            if (name.startsWith(GUEST_PREFS_PREFIX) && name.endsWith(".xml")) {
                val prefsName = name.removeSuffix(".xml")
                if (skipSessionId != null && prefsName == "$GUEST_PREFS_PREFIX$skipSessionId") {
                    continue
                }
                if (deleteGuestPrefs(context, prefsName)) removed++
            }
        }
        return removed
    }
}
