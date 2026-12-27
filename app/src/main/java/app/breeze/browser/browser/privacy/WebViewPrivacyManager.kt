package app.breeze.browser.browser.privacy

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import app.breeze.browser.browser.AdBlocker
import app.breeze.browser.browser.ProfileWebViewManager

/**
 * Thin Android System WebView adapter around [PrivacyPolicyEngine].
 * Reuses existing [ProfileWebViewManager] and reads tracker counts read-only from [AdBlocker].
 */
object WebViewPrivacyManager {

    val engine: PrivacyPolicyEngine = PrivacyPolicyEngine()

    fun updateConfig(config: PrivacySettingsConfig) {
        engine.updateConfig(config)
    }

    fun applyWebViewSettings(
        webView: WebView,
        profileId: String,
        isIncognito: Boolean,
        host: String,
        siteThirdPartyCookiesOverride: Boolean? = null
    ) {
        val policy = engine.effectivePolicyForHost(host, isIncognito)
        val allowThirdPartyCookies = when {
            isIncognito -> false
            siteThirdPartyCookiesOverride != null -> siteThirdPartyCookiesOverride
            else -> !policy.blockThirdPartyCookies
        }
        try {
            webView.settings.mixedContentMode = when (policy.mixedContentPolicy) {
                MixedContentPolicy.BLOCK_ALL -> WebSettings.MIXED_CONTENT_NEVER_ALLOW
                MixedContentPolicy.COMPATIBILITY_ONLY -> WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            webView.settings.allowFileAccess = false
            // Restrict content:// access under Strict / Maximum unless explicitly needed
            webView.settings.allowContentAccess = !isIncognito && policy.preset == PrivacyPreset.BALANCED
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                WebSettingsCompat.setSafeBrowsingEnabled(webView.settings, policy.safeBrowsingEnabled)
            }
        } catch (_: Throwable) {
            // Gracefully ignore OEM WebView quirks.
        }

        try {
            ProfileWebViewManager.cookieManagerFor(profileId, isIncognito).apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webView, allowThirdPartyCookies)
            }
        } catch (_: Throwable) {
            // Best-effort CookieManager update.
        }
    }

    fun applyReferrerPolicyJs(webView: WebView, host: String, isIncognito: Boolean) {
        if (!webView.settings.javaScriptEnabled) return
        val policy = engine.effectivePolicyForHost(host, isIncognito)
        webView.evaluateJavascript(engine.buildReferrerMetaJs(policy.referrerPolicy), null)
    }

    fun readStatsSnapshot(): PrivacyStatsSnapshot {
        val trackerRef = try {
            AdBlocker.stats().trackersBlockedCount
        } catch (_: Throwable) {
            0L
        }
        return engine.stats(trackersBlockedRef = trackerRef)
    }

    fun openSystemPrivateDnsSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            } catch (_: Throwable) {
                false
            }
        }
    }
}
