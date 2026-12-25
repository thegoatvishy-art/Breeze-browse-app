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

    fun isMultiProfileSupported(): Boolean {
        return try {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        } catch (_: Exception) {
            false
        }
    }

    private fun webkitProfileName(profileId: String): String {
        val sanitized = profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        return if (sanitized == "personal") Profile.DEFAULT_PROFILE_NAME else "breeze_profile_$sanitized"
    }

    fun getOrCreateProfile(profileId: String): Profile? {
        if (!isMultiProfileSupported()) return null
        return try {
            ProfileStore.getInstance().getOrCreateProfile(webkitProfileName(profileId))
        } catch (_: Exception) {
            null
        }
    }

    fun attachProfile(webView: WebView, profileId: String) {
        if (!isMultiProfileSupported()) return
        try {
            val targetName = webkitProfileName(profileId)
            WebViewCompat.setProfile(webView, targetName)
        } catch (_: Exception) {
            // Fall back silently if system WebView rejected profile assignment.
        }
    }

    fun cookieManagerFor(profileId: String): CookieManager {
        return getOrCreateProfile(profileId)?.let {
            try {
                it.cookieManager
            } catch (_: Exception) {
                CookieManager.getInstance()
            }
        } ?: CookieManager.getInstance()
    }

    fun webStorageFor(profileId: String): WebStorage {
        return getOrCreateProfile(profileId)?.let {
            try {
                it.webStorage
            } catch (_: Exception) {
                WebStorage.getInstance()
            }
        } ?: WebStorage.getInstance()
    }

    fun deleteProfileData(context: Context, profileId: String) {
        if (isMultiProfileSupported()) {
            try {
                val name = webkitProfileName(profileId)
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
