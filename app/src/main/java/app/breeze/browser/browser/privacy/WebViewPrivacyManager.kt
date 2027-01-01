package app.breeze.browser.browser.privacy

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.breeze.browser.browser.AdBlocker
import app.breeze.browser.browser.ProfileWebViewManager
import java.util.Collections
import java.util.WeakHashMap

/**
 * Thin Android System WebView adapter around [PrivacyPolicyEngine].
 * Reuses existing [ProfileWebViewManager] and reads tracker counts read-only from [AdBlocker].
 */
object WebViewPrivacyManager {

    val engine: PrivacyPolicyEngine = PrivacyPolicyEngine()

    private val referrerScriptHandlers: MutableMap<WebView, ScriptHandler> =
        Collections.synchronizedMap(WeakHashMap())
    private val referrerScriptSignatures: MutableMap<WebView, String> =
        Collections.synchronizedMap(WeakHashMap())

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
            ProfileWebViewManager.isolatedCookieManagerOrNull(profileId, isIncognito)?.apply {
                setAcceptCookie(!isIncognito || ProfileWebViewManager.isMultiProfileSupported())
                setAcceptThirdPartyCookies(webView, allowThirdPartyCookies)
            }
        } catch (_: Throwable) {
            // Best-effort CookieManager update.
        }

        syncReferrerPolicyScript(webView, host, isIncognito)
    }

    /**
     * Installs or updates a document-start referrer policy script so the configured policy
     * applies before early stylesheets/scripts/images are fetched.
     * Returns true if document-start script injection is active on [webView].
     */
    fun syncReferrerPolicyScript(webView: WebView, host: String, isIncognito: Boolean): Boolean {
        val supported = try {
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        } catch (_: Throwable) {
            false
        }
        if (!supported) return false
        val policy = engine.effectivePolicyForHost(host, isIncognito)
        val signature = policy.referrerPolicy.metaValue
        if (referrerScriptSignatures[webView] == signature && referrerScriptHandlers.containsKey(webView)) {
            return true
        }
        detachReferrerPolicyScript(webView)
        return try {
            val handler = WebViewCompat.addDocumentStartJavaScript(
                webView,
                engine.buildDocumentStartReferrerJs(policy.referrerPolicy),
                setOf("https://*", "http://*")
            )
            referrerScriptHandlers[webView] = handler
            referrerScriptSignatures[webView] = signature
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun detachReferrerPolicyScript(webView: WebView) {
        referrerScriptSignatures.remove(webView)
        val existing = referrerScriptHandlers.remove(webView)
        try {
            existing?.remove()
        } catch (_: Throwable) {
            // WebView may already be destroyed.
        }
    }

    fun applyReferrerPolicyJs(webView: WebView, host: String, isIncognito: Boolean) {
        if (!webView.settings.javaScriptEnabled) return
        // Avoid injecting conflicting/duplicate policy JS when document-start script is already active.
        if (referrerScriptHandlers.containsKey(webView)) {
            syncReferrerPolicyScript(webView, host, isIncognito)
            return
        }
        val policy = engine.effectivePolicyForHost(host, isIncognito)
        webView.evaluateJavascript(engine.buildReferrerMetaJs(policy.referrerPolicy), null)
    }

    fun readStatsSnapshot(): PrivacyStatsSnapshot {
        val abStats = try {
            AdBlocker.stats()
        } catch (_: Throwable) {
            null
        }
        return engine.statsWithRefs(
            trackersBlockedRef = abStats?.trackersBlockedCount ?: 0L,
            adsBlockedRef = abStats?.adsBlockedCount ?: 0L
        )
    }

    fun isSafeBrowsingSupported(): Boolean = try {
        WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)
    } catch (_: Throwable) {
        false
    }

    fun isSafeBrowsingHitSupported(): Boolean = try {
        WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_HIT)
    } catch (_: Throwable) {
        false
    }

    fun isDocumentStartScriptSupported(): Boolean = try {
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    } catch (_: Throwable) {
        false
    }

    fun readDashboardMetrics(
        config: PrivacySettingsConfig = engine.currentConfig(),
        httpsOnlyMode: Boolean = true,
        adBlockEnabled: Boolean = true,
        safeBrowsingSupported: Boolean = isSafeBrowsingSupported(),
        recentLimit: Int = 20,
        topDomainsLimit: Int = 10
    ): PrivacyDashboardMetrics {
        val snapshot = readStatsSnapshot()
        val abEvents = try {
            AdBlocker.recentBlockedEvents(recentLimit)
        } catch (_: Throwable) {
            emptyList()
        }.map { ev ->
            BlockedRequestEntry(
                domain = ev.domain,
                category = if (ev.trafficClass == app.breeze.browser.browser.adblock.RuleTrafficClass.TRACKER) {
                    BlockedRequestCategory.TRACKER
                } else {
                    BlockedRequestCategory.AD
                },
                timestampMs = ev.timestampMs,
                detail = if (ev.trafficClass == app.breeze.browser.browser.adblock.RuleTrafficClass.TRACKER) {
                    "Tracker blocked"
                } else {
                    "Ad blocked"
                }
            )
        }
        val policyEvents = engine.recentPolicyEvents(recentLimit)
        val mergedRecent = (abEvents + policyEvents)
            .sortedByDescending { it.timestampMs }
            .take(recentLimit)

        val mergedDomains = HashMap<String, Pair<Long, BlockedRequestCategory>>()
        try {
            AdBlocker.topBlockedDomains(50).forEach { stat ->
                val cat = if (stat.trafficClass == app.breeze.browser.browser.adblock.RuleTrafficClass.TRACKER) {
                    BlockedRequestCategory.TRACKER
                } else {
                    BlockedRequestCategory.AD
                }
                mergedDomains[stat.domain] = stat.count to cat
            }
        } catch (_: Throwable) {}

        engine.policyDomainCounts().forEach { (domain, countAndCat) ->
            val prev = mergedDomains[domain]
            if (prev == null) {
                mergedDomains[domain] = countAndCat
            } else {
                val primary = if (countAndCat.second == BlockedRequestCategory.THREAT ||
                    prev.second == BlockedRequestCategory.THREAT
                ) {
                    BlockedRequestCategory.THREAT
                } else if (countAndCat.first >= prev.first) {
                    countAndCat.second
                } else {
                    prev.second
                }
                mergedDomains[domain] = (prev.first + countAndCat.first) to primary
            }
        }
        val topDomains = mergedDomains.entries
            .map { (domain, pair) ->
                BlockedDomainSummary(
                    domain = domain,
                    count = pair.first,
                    primaryCategory = pair.second
                )
            }
            .sortedByDescending { it.count }
            .take(topDomainsLimit)

        // Deterministic score derived strictly from active real protections (no fake metrics).
        var score = 0f
        if (httpsOnlyMode) score += 0.20f
        if (config.blockThirdPartyCookies) score += 0.20f
        if (config.safeBrowsingEnabled && safeBrowsingSupported) score += 0.15f
        else if (config.safeBrowsingEnabled) score += 0.08f
        if (config.urlCleanerEnabled) score += 0.12f
        if (adBlockEnabled) score += 0.15f
        if (config.mixedContentPolicy == MixedContentPolicy.BLOCK_ALL) score += 0.08f
        if (config.referrerPolicy == ReferrerPolicyMode.NO_REFERRER) score += 0.05f
        else if (config.referrerPolicy == ReferrerPolicyMode.STRICT_ORIGIN_WHEN_CROSS_ORIGIN) score += 0.03f
        if (config.sendGpcSignal || config.sendDntSignal) score += 0.05f
        val clampedScore = score.coerceIn(0f, 1f)
        val statusLabel = when {
            clampedScore >= 0.85f -> "Strong Protection"
            clampedScore >= 0.60f -> "Good Protection"
            clampedScore >= 0.35f -> "Basic Protection"
            else -> "Minimal Protection"
        }

        return PrivacyDashboardMetrics(
            popupsRedirectsBlocked = snapshot.popupsRedirectsBlocked,
            trackersBlocked = snapshot.trackersBlockedRef,
            threatsBlocked = snapshot.threatsBlocked,
            adsBlocked = snapshot.adsBlockedRef,
            recentBlockedRequests = mergedRecent,
            topBlockedDomains = topDomains,
            protectionScore = clampedScore,
            protectionStatusLabel = statusLabel
        )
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
