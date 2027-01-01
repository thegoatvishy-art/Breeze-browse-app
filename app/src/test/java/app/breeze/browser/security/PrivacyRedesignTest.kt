package app.breeze.browser.security

import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.AdBlocker
import app.breeze.browser.browser.adblock.FilterRequest
import app.breeze.browser.browser.adblock.KotlinAdBlockEngine
import app.breeze.browser.browser.adblock.ResourceType
import app.breeze.browser.browser.adblock.RuleTrafficClass
import app.breeze.browser.browser.privacy.BlockedRequestCategory
import app.breeze.browser.browser.privacy.ClearDataSelection
import app.breeze.browser.browser.privacy.PermissionDecision
import app.breeze.browser.browser.privacy.PrivacyPolicyEngine
import app.breeze.browser.browser.privacy.PrivacyPreset
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.PrivacySubSection
import app.breeze.browser.browser.privacy.ReferrerPolicyMode
import app.breeze.browser.browser.privacy.SitePermissionType
import app.breeze.browser.browser.privacy.SiteSettingsPolicyConfig
import app.breeze.browser.browser.privacy.WebViewPrivacyManager
import app.breeze.browser.data.BrowserStore
import app.breeze.browser.data.ExtraSettingsState
import app.breeze.browser.ui.panels.SettingsSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrivacyRedesignTest {

    @Before
    fun setUp() {
        WebViewPrivacyManager.engine.resetStats()
        AdBlocker.resetVerifiedStats()
    }

    @Test
    fun dashboardStatsStartAtZeroWithNoFakeData() {
        val metrics = WebViewPrivacyManager.readDashboardMetrics(
            config = PrivacySettingsConfig().withPreset(PrivacyPreset.BALANCED),
            httpsOnlyMode = true,
            adBlockEnabled = true
        )
        assertEquals(0L, metrics.popupsRedirectsBlocked)
        assertEquals(0L, metrics.trackersBlocked)
        assertEquals(0L, metrics.threatsBlocked)
        assertEquals(0L, metrics.adsBlocked)
        assertEquals(0L, metrics.totalBlocked)
        assertTrue(metrics.recentBlockedRequests.isEmpty())
        assertTrue(metrics.topBlockedDomains.isEmpty())
    }

    @Test
    fun policyEngineRecordsRealPopupsRedirectsAndThreatsAndResetsCleanly() {
        val engine = PrivacyPolicyEngine()
        engine.recordPopupOrRedirectBlocked("popup.example.com", "Popup blocked")
        engine.recordPopupOrRedirectBlocked("popup.example.com", "Redirect blocked")
        engine.recordSslErrorBlocked("expired.example.net", "Certificate has expired.")
        engine.recordSafeBrowsingThreatBlocked("phish.badsite.test", "Safe Browsing threat")

        val snap = engine.statsWithRefs(trackersBlockedRef = 5L, adsBlockedRef = 7L)
        assertEquals(2L, snap.popupsRedirectsBlocked)
        assertEquals(2L, snap.threatsBlocked)
        assertEquals(1L, snap.sslErrorsBlocked)
        assertEquals(5L, snap.trackersBlockedRef)
        assertEquals(7L, snap.adsBlockedRef)

        val recent = engine.recentPolicyEvents(10)
        assertEquals(4, recent.size)
        assertEquals("phish.badsite.test", recent.first().domain)
        assertEquals(BlockedRequestCategory.THREAT, recent.first().category)

        val counts = engine.policyDomainCounts()
        assertEquals(2L, counts["popup.example.com"]?.first)
        assertEquals(BlockedRequestCategory.POPUP_REDIRECT, counts["popup.example.com"]?.second)
        assertEquals(1L, counts["expired.example.net"]?.first)
        assertEquals(BlockedRequestCategory.THREAT, counts["expired.example.net"]?.second)

        engine.resetStats()
        val afterReset = engine.statsWithRefs()
        assertEquals(0L, afterReset.popupsRedirectsBlocked)
        assertEquals(0L, afterReset.threatsBlocked)
        assertTrue(engine.recentPolicyEvents().isEmpty())
        assertTrue(engine.policyDomainCounts().isEmpty())
    }

    @Test
    fun adBlockEngineRecordsRealBlockedDomainsAndEvents() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        engine.updateSnapshot(
            globalEnabled = true,
            rules = listOf("||ads.example.com^", "||tracker.analytics.test^"),
            disabledPageHosts = emptySet()
        )
        val req1 = FilterRequest(
            url = "https://ads.example.com/banner.js",
            host = "ads.example.com",
            registrableDomain = "example.com",
            documentHost = "news.org",
            documentRegistrableDomain = "news.org",
            resourceType = ResourceType.SCRIPT,
            isThirdParty = true
        )
        val req2 = FilterRequest(
            url = "https://ads.example.com/pixel.png",
            host = "ads.example.com",
            registrableDomain = "example.com",
            documentHost = "news.org",
            documentRegistrableDomain = "news.org",
            resourceType = ResourceType.IMAGE,
            isThirdParty = true
        )
        assertTrue(engine.evaluate(req1).blocked)
        assertTrue(engine.evaluate(req2).blocked)

        val top = engine.topBlockedDomains(5)
        assertEquals(1, top.size)
        assertEquals("ads.example.com", top[0].domain)
        assertEquals(2L, top[0].count)

        val recent = engine.recentBlockedEvents(5)
        assertEquals(2, recent.size)
        assertEquals("ads.example.com", recent[0].domain)
        assertTrue(recent[0].trafficClass == RuleTrafficClass.AD || recent[0].trafficClass == RuleTrafficClass.TRACKER)

        engine.resetVerifiedStats()
        assertTrue(engine.topBlockedDomains(5).isEmpty())
        assertTrue(engine.recentBlockedEvents(5).isEmpty())
    }

    @Test
    fun storePersistsClearOnExitMasterToggleOpenTabsAndExternalAppPolicy() {
        val store = BrowserStore(ApplicationProvider.getApplicationContext())
        val initial = SiteSettingsPolicyConfig()
        assertFalse(initial.clearOnExitEnabled)
        assertFalse(initial.clearOnExit.openTabs)
        assertEquals(PermissionDecision.ASK, initial.defaultFor(SitePermissionType.EXTERNAL_APPS))

        val saved = initial
            .copy(
                clearOnExitEnabled = true,
                clearOnExit = ClearDataSelection(history = true, openTabs = true, cache = false, cookies = true, storage = true)
            )
            .withDefault(SitePermissionType.EXTERNAL_APPS, PermissionDecision.BLOCK)
        store.saveSiteSettingsPolicy(saved)

        val loaded = store.loadSiteSettingsPolicy()
        assertTrue(loaded.clearOnExitEnabled)
        assertTrue(loaded.clearOnExit.history)
        assertTrue(loaded.clearOnExit.openTabs)
        assertFalse(loaded.clearOnExit.cache)
        assertTrue(loaded.clearOnExit.cookies)
        assertTrue(loaded.clearOnExit.storage)
        assertEquals(PermissionDecision.BLOCK, loaded.defaultFor(SitePermissionType.EXTERNAL_APPS))
    }

    @Test
    fun storePersistsPrivateInputAndSuggestionToggles() {
        val store = BrowserStore(ApplicationProvider.getApplicationContext())
        val defaultState = ExtraSettingsState()
        assertTrue(defaultState.incognitoKeyboardPrivacy)
        assertTrue(defaultState.searchSuggestionsEnabled)
        assertTrue(defaultState.recentHistorySuggestionsEnabled)

        val updated = defaultState.copy(
            incognitoKeyboardPrivacy = false,
            searchSuggestionsEnabled = false,
            recentHistorySuggestionsEnabled = false
        )
        store.saveExtraSettings(updated)

        val loaded = store.loadExtraSettings()
        assertFalse(loaded.incognitoKeyboardPrivacy)
        assertFalse(loaded.searchSuggestionsEnabled)
        assertFalse(loaded.recentHistorySuggestionsEnabled)
    }

    @Test
    fun presetsAndReferrerPolicyPersistAndScoreIncreasesWithStrongerProtection() {
        val store = BrowserStore(ApplicationProvider.getApplicationContext())
        val balanced = PrivacySettingsConfig().withPreset(PrivacyPreset.BALANCED)
        val maximum = PrivacySettingsConfig().withPreset(PrivacyPreset.MAXIMUM)
        store.savePrivacyConfig(maximum)
        val loaded = store.loadPrivacyConfig()
        assertEquals(PrivacyPreset.MAXIMUM, loaded.preset)
        assertEquals(ReferrerPolicyMode.NO_REFERRER, loaded.referrerPolicy)
        assertTrue(loaded.blockThirdPartyCookies)

        val balancedScore = WebViewPrivacyManager.readDashboardMetrics(
            config = balanced,
            httpsOnlyMode = false,
            adBlockEnabled = false
        ).protectionScore
        val maxScore = WebViewPrivacyManager.readDashboardMetrics(
            config = maximum,
            httpsOnlyMode = true,
            adBlockEnabled = true
        ).protectionScore
        assertTrue(maxScore > balancedScore)
    }

    @Test
    fun searchIndexFindsPrivacyDashboardAndWebViewCompatibility() {
        val dash = SettingsSearchIndex.search("Privacy Dashboard")
        assertTrue(dash.any { it.privacySub == PrivacySubSection.PRIVACY_DASHBOARD })

        val compat = SettingsSearchIndex.search("WebView Compatibility")
        assertTrue(compat.any { it.privacySub == PrivacySubSection.WEBVIEW_COMPATIBILITY })

        val tracking = SettingsSearchIndex.search("url cleaner")
        assertTrue(tracking.any { it.privacySub == PrivacySubSection.TRACKING_PROTECTION })
    }
}
