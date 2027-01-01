package app.breeze.browser.browser

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import app.breeze.browser.browser.adblock.AdBlockConfiguration
import app.breeze.browser.browser.adblock.AdBlockEngine
import app.breeze.browser.browser.adblock.AdBlockPreset
import app.breeze.browser.browser.adblock.BrowserBlockerCapabilities
import app.breeze.browser.browser.adblock.BrowserInterceptOutcome
import app.breeze.browser.browser.adblock.FilterListStats
import app.breeze.browser.browser.adblock.FilterMatchResult
import app.breeze.browser.browser.adblock.KotlinAdBlockEngine
import app.breeze.browser.browser.adblock.WebViewAdBlockAdapter

import app.breeze.browser.browser.adblock.AdBlockBlockedEvent
import app.breeze.browser.browser.adblock.AdBlockDomainStat
import app.breeze.browser.browser.adblock.LinkShortenerHandler
import app.breeze.browser.browser.adblock.SiteBlockCounts
import app.breeze.browser.browser.adblock.UrlTrackingCleaner

/**
 * Single-instance facade exposing Breeze's Kotlin-based ad-blocking core ([KotlinAdBlockEngine])
 * and WebView integration adapter ([WebViewAdBlockAdapter]).
 *
 * No duplicate filtering engine: all calls delegate directly to [engine] and [adapter].
 */
object AdBlocker {

    val engine: AdBlockEngine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
    private val adapter = WebViewAdBlockAdapter(engine)

    fun updateSnapshot(
        globalEnabled: Boolean,
        customDomains: List<String>,
        disabledPageHosts: Set<String>,
        initialCount: Long? = null
    ) {
        engine.updateSnapshot(
            globalEnabled = globalEnabled,
            rules = customDomains,
            disabledPageHosts = disabledPageHosts,
            initialBlockedCount = initialCount
        )
    }

    fun updateSnapshotAsync(
        globalEnabled: Boolean,
        customDomains: Collection<String>,
        disabledPageHosts: Collection<String>,
        initialCount: Long? = null
    ) {
        engine.updateSnapshotAsync(
            globalEnabled = globalEnabled,
            rules = customDomains,
            disabledPageHosts = disabledPageHosts,
            initialBlockedCount = initialCount
        )
    }

    fun updateConfiguration(config: AdBlockConfiguration) {
        engine.updateConfiguration(config)
    }

    fun updateConfigurationAsync(config: AdBlockConfiguration) {
        engine.updateConfigurationAsync(config)
    }

    fun currentConfiguration(): AdBlockConfiguration = engine.currentConfiguration()

    fun currentPreset(): AdBlockPreset = engine.currentPreset()

    fun capabilities(): BrowserBlockerCapabilities = adapter.capabilities()

    fun blockedCount(): Long = engine.blockedCount()

    fun stats(): FilterListStats = engine.stats()

    fun siteBlockCountsForHost(host: String): SiteBlockCounts = engine.siteBlockCountsForHost(host)

    fun recentBlockedEvents(limit: Int = 25): List<AdBlockBlockedEvent> = engine.recentBlockedEvents(limit)

    fun topBlockedDomains(limit: Int = 10): List<AdBlockDomainStat> = engine.topBlockedDomains(limit)

    fun normalizeFilterDomain(line: String): String? = engine.normalizeFilterDomain(line)

    fun recordTrackingParamsCleaned(count: Int) = engine.recordTrackingParamsCleaned(count)

    fun recordShortenerUnwrapped() = engine.recordShortenerUnwrapped()

    fun recordAntiAdblockDetected() = engine.recordAntiAdblockDetected()

    fun resetVerifiedStats() = engine.resetVerifiedStats()

    fun cleanTrackingParameters(rawUrl: String): UrlTrackingCleaner.CleanResult =
        UrlTrackingCleaner.clean(rawUrl)

    fun evaluateShortenerRedirect(rawUrl: String): LinkShortenerHandler.ShortenerEvaluation =
        LinkShortenerHandler.evaluate(rawUrl)

    fun intercept(request: WebResourceRequest, pageHost: String): WebResourceResponse? {
        return adapter.intercept(request, pageHost)
    }

    fun interceptMainFrame(
        request: WebResourceRequest,
        pageHost: String
    ): BrowserInterceptOutcome<WebResourceResponse> {
        return adapter.interceptMainFrame(request, pageHost)
    }

    fun interceptServiceWorker(
        request: WebResourceRequest,
        fallbackPageHost: String
    ): BrowserInterceptOutcome<WebResourceResponse> {
        return adapter.interceptServiceWorker(request, fallbackPageHost)
    }

    fun shouldBlockNavigationRedirect(
        uri: Uri,
        pageHost: String,
        isRedirect: Boolean
    ): FilterMatchResult {
        return adapter.shouldBlockNavigationRedirect(uri, pageHost, isRedirect)
    }

    fun cosmeticCssForHost(host: String): String = adapter.cosmeticCssForHost(host)

    fun shouldBlock(requestUri: Uri, pageHost: String): Boolean {
        return adapter.shouldBlock(requestUri, pageHost)
    }

    fun emptyResponse(): WebResourceResponse = adapter.emptyResponse()
}
