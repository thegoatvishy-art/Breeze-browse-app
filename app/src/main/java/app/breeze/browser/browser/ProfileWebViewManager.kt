package app.breeze.browser.browser

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * Manages genuine per-profile WebView isolation using AndroidX WebKit's ProfileStore
 * (cookies, localStorage, IndexedDB, cache, HTTP auth, and site permissions are completely
 * separated between profiles so different Google/web accounts stay signed in simultaneously).
 *
 * Gracefully falls back to per-profile cookie jar snapshotting on older WebView versions
 * that do not advertise MULTI_PROFILE support.
 */
object ProfileWebViewManager {

    private const val FALLBACK_COOKIE_PREFS = "breeze_profile_cookies_fallback"
    const val PRIVATE_PROFILE_ID = "breeze_private_session"
    private const val PRIVATE_WEBKIT_NAME = "breeze_profile_private_session"
    const val GUEST_PROFILE_ID = "breeze_guest_session"
    private const val GUEST_WEBKIT_NAME = "breeze_profile_guest_session"

    fun isMultiProfileSupported(): Boolean {
        return try {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        } catch (_: Throwable) {
            false
        }
    }

    private fun webkitProfileName(profileId: String, isIncognito: Boolean = false): String {
        if (profileId == GUEST_PROFILE_ID) return GUEST_WEBKIT_NAME
        if (isIncognito || profileId == PRIVATE_PROFILE_ID) return PRIVATE_WEBKIT_NAME
        val sanitized = profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        return if (sanitized == "personal") Profile.DEFAULT_PROFILE_NAME else "breeze_profile_$sanitized"
    }

    fun getOrCreateProfile(profileId: String, isIncognito: Boolean = false): Profile? {
        if (!isMultiProfileSupported()) return null
        return try {
            ProfileStore.getInstance().getOrCreateProfile(webkitProfileName(profileId, isIncognito))
        } catch (_: Throwable) {
            null
        }
    }

    fun attachProfile(webView: WebView, profileId: String, isIncognito: Boolean = false) {
        if (!isMultiProfileSupported()) return
        try {
            val targetName = webkitProfileName(profileId, isIncognito)
            WebViewCompat.setProfile(webView, targetName)
        } catch (_: Throwable) {
            // Fall back silently if system WebView rejected profile assignment.
        }
    }

    fun cookieManagerFor(profileId: String, isIncognito: Boolean = false): CookieManager {
        return getOrCreateProfile(profileId, isIncognito)?.let {
            try {
                it.cookieManager
            } catch (_: Throwable) {
                CookieManager.getInstance()
            }
        } ?: CookieManager.getInstance()
    }

    fun webStorageFor(profileId: String, isIncognito: Boolean = false): WebStorage {
        return getOrCreateProfile(profileId, isIncognito)?.let {
            try {
                it.webStorage
            } catch (_: Throwable) {
                WebStorage.getInstance()
            }
        } ?: WebStorage.getInstance()
    }

    /**
     * Tears down the isolated private-session Chromium Profile when MULTI_PROFILE is supported.
     * Returns true if isolated profile data was deleted, false if the device WebView shares the
     * default storage jar (caller should report this limitation honestly without wiping normal data).
     */
    fun deletePrivateSessionData(): Boolean {
        if (!isMultiProfileSupported()) return false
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
        if (!isMultiProfileSupported()) return false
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
        if (isMultiProfileSupported()) {
            try {
                val name = webkitProfileName(profileId, isIncognito = false)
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
        try {
            val prefs = context.getSharedPreferences(FALLBACK_COOKIE_PREFS, Context.MODE_PRIVATE)
            prefs.edit().remove("cookies_$profileId").apply()
        } catch (_: Exception) {}
    }

    /**
     * Used only when WebViewFeature.MULTI_PROFILE is unavailable on legacy devices.
     * Snapshots the departing profile's cookies for known hosts and swaps in the target's.
     */
    fun swapFallbackCookiesIfNeeded(
        context: Context,
        fromProfileId: String,
        toProfileId: String,
        knownHosts: Set<String>
    ) {
        if (isMultiProfileSupported() || fromProfileId == toProfileId) return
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
