package app.breeze.browser.browser

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.breeze.browser.data.CrashDiagnosticsLogger
import org.json.JSONObject
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages genuine per-profile WebView isolation using AndroidX WebKit's ProfileStore
 * (cookies, localStorage, IndexedDB, cache, HTTP auth, and site permissions are completely
 * separated between profiles so different Google/web accounts stay signed in simultaneously).
 *
 * Never silently falls back to shared normal-profile CookieManager or WebStorage for
 * Incognito, Guest, or failed non-default profile lookups.
 */
object ProfileWebViewManager {

    private const val TAG = "ProfileIsolation"
    private const val FALLBACK_COOKIE_PREFS = "breeze_profile_cookies_fallback"
    const val PRIVATE_PROFILE_ID = "breeze_private_session"
    private const val PRIVATE_WEBKIT_NAME = "breeze_profile_private_session"
    const val GUEST_PROFILE_ID = "breeze_guest_session"
    private const val GUEST_WEBKIT_NAME = "breeze_profile_guest_session"
    private const val PERSONAL_PROFILE_ID = "personal"

    data class ProfileAttachmentResult(
        val isolated: Boolean,
        val profileName: String?,
        val reason: String? = null
    )

    private val webViewIsolation: MutableMap<WebView, ProfileAttachmentResult> =
        Collections.synchronizedMap(WeakHashMap())
    private val cachedCookieManagers: ConcurrentHashMap<String, CookieManager> = ConcurrentHashMap()
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    internal fun isUiThread(): Boolean = runCatching {
        Looper.myLooper() == Looper.getMainLooper()
    }.getOrDefault(false)

    private fun postToUiThread(action: () -> Unit) {
        try {
            mainHandler.post(action)
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError(TAG, "Failed posting ProfileStore operation to UI thread", err)
        }
    }

    fun isMultiProfileSupported(): Boolean {
        return try {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        } catch (_: Throwable) {
            false
        }
    }

    internal fun isEphemeralProfile(profileId: String, isIncognito: Boolean): Boolean =
        isIncognito || profileId == PRIVATE_PROFILE_ID || profileId == GUEST_PROFILE_ID

    internal fun isDefaultProfile(profileId: String, isIncognito: Boolean): Boolean {
        if (isEphemeralProfile(profileId, isIncognito)) return false
        val sanitized = profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { PERSONAL_PROFILE_ID }
        return sanitized == PERSONAL_PROFILE_ID
    }

    private fun webkitProfileName(profileId: String, isIncognito: Boolean = false): String {
        if (profileId == GUEST_PROFILE_ID) return GUEST_WEBKIT_NAME
        if (isIncognito || profileId == PRIVATE_PROFILE_ID) return PRIVATE_WEBKIT_NAME
        val sanitized = profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { PERSONAL_PROFILE_ID }
        return if (sanitized == PERSONAL_PROFILE_ID) Profile.DEFAULT_PROFILE_NAME else "breeze_profile_$sanitized"
    }

    fun getOrCreateProfile(profileId: String, isIncognito: Boolean = false): Profile? {
        if (!isMultiProfileSupported()) return null
        if (!isUiThread()) {
            // Chromium ProfileStore is strictly UI-thread-only; never trigger ThreadUtils.assertOnUiThread().
            return null
        }
        return try {
            ProfileStore.getInstance().getOrCreateProfile(webkitProfileName(profileId, isIncognito))
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError(TAG, "getOrCreateProfile failed for $profileId (incognito=$isIncognito)", err)
            null
        }
    }

    fun attachProfile(
        webView: WebView,
        profileId: String,
        isIncognito: Boolean = false
    ): ProfileAttachmentResult {
        val targetName = webkitProfileName(profileId, isIncognito)
        if (!isMultiProfileSupported()) {
            val result = ProfileAttachmentResult(
                isolated = false,
                profileName = null,
                reason = "This device's WebView does not support separate browser profiles."
            )
            webViewIsolation[webView] = result
            return result
        }
        return try {
            WebViewCompat.setProfile(webView, targetName)
            runCatching {
                ProfileStore.getInstance().getOrCreateProfile(targetName).cookieManager
            }.getOrNull()?.let { cm ->
                cachedCookieManagers[targetName] = cm
            }
            val result = ProfileAttachmentResult(isolated = true, profileName = targetName, reason = null)
            webViewIsolation[webView] = result
            result
        } catch (err: Throwable) {
            cachedCookieManagers.remove(targetName)
            val msg = err.message ?: "WebView rejected profile assignment"
            CrashDiagnosticsLogger.logError(TAG, "setProfile failed for $targetName", err)
            Log.w(TAG, "setProfile failed for $targetName: $msg")
            val result = ProfileAttachmentResult(isolated = false, profileName = null, reason = msg)
            webViewIsolation[webView] = result
            result
        }
    }

    fun isolationStatusFor(webView: WebView): ProfileAttachmentResult? = webViewIsolation[webView]

    /**
     * Returns the CookieManager strictly scoped to [profileId]/[isIncognito].
     * Returns null when genuine isolation is unavailable (e.g., Incognito, Guest, or non-default
     * profile on a WebView without MULTI_PROFILE or when ProfileStore throws).
     * Never silently falls back to the shared normal-profile CookieManager for isolated contexts.
     */
    fun isolatedCookieManagerOrNull(
        profileId: String,
        isIncognito: Boolean = false,
        multiProfileSupported: Boolean = isMultiProfileSupported(),
        profileProvider: (String, Boolean) -> Profile? = ::getOrCreateProfile,
        defaultCookieManagerProvider: () -> CookieManager? = {
            try { CookieManager.getInstance() } catch (_: Throwable) { null }
        }
    ): CookieManager? {
        if (multiProfileSupported) {
            val targetName = webkitProfileName(profileId, isIncognito)
            // Background callers (downloads, media previews) may reuse an already-resolved isolated
            // CookieManager safely without invoking UI-thread-only ProfileStore APIs.
            if (!isUiThread()) {
                cachedCookieManagers[targetName]?.let { return it }
                return if (isDefaultProfile(profileId, isIncognito)) defaultCookieManagerProvider() else null
            }
            val profile = profileProvider(profileId, isIncognito)
            if (profile != null) {
                return try {
                    profile.cookieManager.also { cm ->
                        cachedCookieManagers[targetName] = cm
                    }
                } catch (err: Throwable) {
                    CrashDiagnosticsLogger.logError(TAG, "profile.cookieManager failed for $profileId", err)
                    if (isDefaultProfile(profileId, isIncognito)) defaultCookieManagerProvider() else null
                }
            }
            // Profile creation failed even though MULTI_PROFILE is advertised:
            // never fall back to shared cookies for Incognito, Guest, or non-default profiles.
            return if (isDefaultProfile(profileId, isIncognito)) defaultCookieManagerProvider() else null
        }
        return if (isDefaultProfile(profileId, isIncognito)) defaultCookieManagerProvider() else null
    }

    /**
     * Returns the WebStorage strictly scoped to [profileId]/[isIncognito].
     * Returns null when genuine isolation is unavailable for Incognito, Guest, or non-default profiles.
     */
    fun isolatedWebStorageOrNull(
        profileId: String,
        isIncognito: Boolean = false,
        multiProfileSupported: Boolean = isMultiProfileSupported(),
        profileProvider: (String, Boolean) -> Profile? = ::getOrCreateProfile,
        defaultWebStorageProvider: () -> WebStorage? = {
            try { WebStorage.getInstance() } catch (_: Throwable) { null }
        }
    ): WebStorage? {
        if (multiProfileSupported) {
            val profile = profileProvider(profileId, isIncognito)
            if (profile != null) {
                return try {
                    profile.webStorage
                } catch (err: Throwable) {
                    CrashDiagnosticsLogger.logError(TAG, "profile.webStorage failed for $profileId", err)
                    if (isDefaultProfile(profileId, isIncognito)) defaultWebStorageProvider() else null
                }
            }
            return if (isDefaultProfile(profileId, isIncognito)) defaultWebStorageProvider() else null
        }
        return if (isDefaultProfile(profileId, isIncognito)) defaultWebStorageProvider() else null
    }

    fun cookieManagerFor(profileId: String, isIncognito: Boolean = false): CookieManager {
        return isolatedCookieManagerOrNull(profileId, isIncognito)
            ?: throw IllegalStateException("Isolated cookie storage unavailable for profile=$profileId incognito=$isIncognito")
    }

    fun webStorageFor(profileId: String, isIncognito: Boolean = false): WebStorage {
        return isolatedWebStorageOrNull(profileId, isIncognito)
            ?: throw IllegalStateException("Isolated web storage unavailable for profile=$profileId incognito=$isIncognito")
    }

    /**
     * Tears down the isolated private-session Chromium Profile when MULTI_PROFILE is supported.
     * Returns true if isolated profile data was deleted, false if the device WebView shares the
     * default storage jar (caller should report this limitation honestly without wiping normal data).
     */
    fun deletePrivateSessionData(): Boolean {
        cachedCookieManagers.remove(PRIVATE_WEBKIT_NAME)
        if (!isMultiProfileSupported()) return false
        if (!isUiThread()) {
            postToUiThread { deletePrivateSessionData() }
            return true
        }
        return try {
            val store = ProfileStore.getInstance()
            if (store.allProfileNames.contains(PRIVATE_WEBKIT_NAME)) {
                store.deleteProfile(PRIVATE_WEBKIT_NAME)
            }
            true
        } catch (_: Throwable) {
            // Fallback best-effort clear on the private profile instance itself.
            try {
                getOrCreateProfile(PRIVATE_PROFILE_ID, isIncognito = true)?.let { p ->
                    p.cookieManager.removeAllCookies(null)
                    p.cookieManager.flush()
                    p.webStorage.deleteAllData()
                }
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    /**
     * Tears down the isolated Guest-session Chromium Profile (distinct from Incognito and all
     * regular profiles). Returns true if isolated Guest profile data was removed.
     */
    fun deleteGuestSessionData(): Boolean {
        cachedCookieManagers.remove(GUEST_WEBKIT_NAME)
        if (!isMultiProfileSupported()) return false
        if (!isUiThread()) {
            postToUiThread { deleteGuestSessionData() }
            return true
        }
        return try {
            val store = ProfileStore.getInstance()
            if (store.allProfileNames.contains(GUEST_WEBKIT_NAME)) {
                store.deleteProfile(GUEST_WEBKIT_NAME)
            }
            true
        } catch (_: Throwable) {
            try {
                getOrCreateProfile(GUEST_PROFILE_ID, isIncognito = false)?.let { p ->
                    p.cookieManager.removeAllCookies(null)
                    p.cookieManager.flush()
                    p.webStorage.deleteAllData()
                }
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun deleteProfileData(context: Context, profileId: String) {
        if (profileId == GUEST_PROFILE_ID) {
            deleteGuestSessionData()
            return
        }
        if (profileId == PRIVATE_PROFILE_ID) {
            deletePrivateSessionData()
            return
        }
        val name = webkitProfileName(profileId, isIncognito = false)
        cachedCookieManagers.remove(name)
        if (isMultiProfileSupported()) {
            val cleanupAction: () -> Unit = {
                try {
                    if (name != Profile.DEFAULT_PROFILE_NAME) {
                        ProfileStore.getInstance().deleteProfile(name)
                    } else {
                        cookieManagerFor(profileId).removeAllCookies(null)
                        cookieManagerFor(profileId).flush()
                        webStorageFor(profileId).deleteAllData()
                    }
                } catch (_: Exception) {
                    // Best-effort cleanup.
                }
            }
            if (isUiThread()) cleanupAction() else postToUiThread(cleanupAction)
        }
        try {
            val prefs = context.getSharedPreferences(FALLBACK_COOKIE_PREFS, Context.MODE_PRIVATE)
            prefs.edit().remove("cookies_$profileId").apply()
        } catch (_: Exception) {}
    }

    /**
     * Used only when WebViewFeature.MULTI_PROFILE is unavailable on legacy devices.
     * Snapshots the departing profile's cookies for known hosts and swaps in the target's.
     * Never persists or swaps cookies for ephemeral (Incognito / Guest) sessions.
     */
    fun swapFallbackCookiesIfNeeded(
        context: Context,
        fromProfileId: String,
        toProfileId: String,
        knownHosts: Set<String>
    ) {
        if (isMultiProfileSupported() || fromProfileId == toProfileId) return
        if (isEphemeralProfile(fromProfileId, false) || isEphemeralProfile(toProfileId, false)) return
        val prefs = context.getSharedPreferences(FALLBACK_COOKIE_PREFS, Context.MODE_PRIVATE)
        val cm = try { CookieManager.getInstance() } catch (_: Exception) { return }
        try {
            val outgoing = JSONObject()
            knownHosts.filter { it.isNotBlank() }.take(100).forEach { host ->
                val url = if (host.startsWith("http")) host else "https://$host"
                val c = cm.getCookie(url)
                if (!c.isNullOrBlank()) outgoing.put(url, c)
            }
            prefs.edit().putString("cookies_$fromProfileId", outgoing.toString()).apply()
        } catch (_: Exception) {}

        try {
            cm.removeAllCookies {
                try {
                    WebStorage.getInstance().deleteAllData()
                    val raw = prefs.getString("cookies_$toProfileId", null)
                    if (!raw.isNullOrBlank()) {
                        val incoming = JSONObject(raw)
                        val keys = incoming.keys()
                        while (keys.hasNext()) {
                            val url = keys.next()
                            val cookieHeader = incoming.optString(url)
                            cookieHeader.split(';').forEach { part ->
                                val t = part.trim()
                                if (t.isNotEmpty()) cm.setCookie(url, t)
                            }
                        }
                    }
                    cm.flush()
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }
}
