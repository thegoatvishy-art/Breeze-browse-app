package app.breeze.browser.browser.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyPolicyEngineTest {

    @Test
    fun defaultConfigUsesBalancedPreset() {
        val engine = PrivacyPolicyEngine()
        val cfg = engine.currentConfig()
        assertEquals(PrivacyPreset.BALANCED, cfg.preset)
        assertTrue(cfg.urlCleanerEnabled)
        assertFalse(cfg.sendDntSignal)
        assertTrue(cfg.sendGpcSignal)
        assertFalse(cfg.blockThirdPartyCookies)
        assertEquals(MixedContentPolicy.COMPATIBILITY_ONLY, cfg.mixedContentPolicy)
        assertEquals(ReferrerPolicyMode.STRICT_ORIGIN_WHEN_CROSS_ORIGIN, cfg.referrerPolicy)
        assertTrue(cfg.safeBrowsingEnabled)
        assertFalse(cfg.blockWebViewPermissions)
        assertTrue(cfg.strictSslWarnings)
    }

    @Test
    fun presetsApplyExpectedPoliciesAndHeaders() {
        val engine = PrivacyPolicyEngine()

        engine.updateConfig(engine.currentConfig().withPreset(PrivacyPreset.BALANCED))
        val balancedHeaders = engine.buildNavigationHeaders("example.com", isIncognito = false)
        assertNull(balancedHeaders["DNT"])
        assertEquals("1", balancedHeaders["Sec-GPC"])

        engine.updateConfig(engine.currentConfig().withPreset(PrivacyPreset.STRICT))
        val strictPolicy = engine.effectivePolicyForHost("example.com", isIncognito = false)
        assertTrue(strictPolicy.blockThirdPartyCookies)
        assertEquals(MixedContentPolicy.BLOCK_ALL, strictPolicy.mixedContentPolicy)
        assertTrue(strictPolicy.blockWebViewPermissions)
        assertTrue(strictPolicy.sendDntSignal)
        assertTrue(strictPolicy.sendGpcSignal)
        val strictHeaders = engine.buildNavigationHeaders("example.com", isIncognito = false)
        assertEquals("1", strictHeaders["DNT"])
        assertEquals("1", strictHeaders["Sec-GPC"])

        engine.updateConfig(engine.currentConfig().withPreset(PrivacyPreset.MAXIMUM))
        val maxPolicy = engine.effectivePolicyForHost("example.com", isIncognito = false)
        assertEquals(ReferrerPolicyMode.NO_REFERRER, maxPolicy.referrerPolicy)
        assertEquals(MixedContentPolicy.BLOCK_ALL, maxPolicy.mixedContentPolicy)
        assertTrue(maxPolicy.blockThirdPartyCookies)
        assertTrue(maxPolicy.blockWebViewPermissions)
        assertTrue(maxPolicy.strictSslWarnings)
    }

    @Test
    fun perSiteOverridesAndIncognitoRulesWork() {
        val base = PrivacySettingsConfig().withPreset(PrivacyPreset.STRICT).copy(
            perSiteOverrides = mapOf(
                "shop.example" to SitePrivacyOverride(
                    host = "shop.example",
                    preset = PrivacyPreset.BALANCED,
                    allowThirdPartyCookies = true,
                    urlCleanerDisabled = true,
                    allowHttp = true
                )
            )
        )
        val engine = PrivacyPolicyEngine(base)

        // Subdomain inherits parent override
        val normalSite = engine.effectivePolicyForHost("www.checkout.shop.example", isIncognito = false)
        assertEquals(PrivacyPreset.BALANCED, normalSite.preset)
        assertFalse(normalSite.blockThirdPartyCookies)
        assertFalse(normalSite.urlCleanerEnabled)
        assertTrue(normalSite.allowHttp)

        // Incognito always forces 3P cookie blocking and permission blocking
        val incognitoSite = engine.effectivePolicyForHost("checkout.shop.example", isIncognito = true)
        assertTrue(incognitoSite.blockThirdPartyCookies)
        assertTrue(incognitoSite.blockWebViewPermissions)
        assertTrue(incognitoSite.strictSslWarnings)
    }

    @Test
    fun urlCleanerStripsTrackingParamsAndRespectsPerSiteExceptions() {
        val cfg = PrivacySettingsConfig(
            urlCleanerEnabled = true,
            urlCleanerExceptions = setOf("keep.example"),
            perSiteOverrides = mapOf(
                "exempt.example" to SitePrivacyOverride(host = "exempt.example", urlCleanerDisabled = true)
            )
        )
        val engine = PrivacyPolicyEngine(cfg)

        val cleaned = engine.cleanNavigationUrl(
            "https://news.example/article?id=42&utm_source=social&utm_medium=cpc&fbclid=ABC123&gclid=XYZ#top"
        )
        assertTrue(cleaned.changed)
        assertTrue(cleaned.cleanedUrl.contains("id=42"))
        assertTrue(cleaned.cleanedUrl.contains("#top"))
        assertFalse(cleaned.cleanedUrl.contains("utm_source"))
        assertFalse(cleaned.cleanedUrl.contains("fbclid"))
        assertFalse(cleaned.cleanedUrl.contains("gclid"))
        assertTrue(cleaned.removedParams.contains("utm_source"))
        assertTrue(cleaned.removedParams.contains("fbclid"))

        val excluded = engine.cleanNavigationUrl("https://www.keep.example/post?utm_source=mail&fbclid=1")
        assertFalse(excluded.changed)
        assertTrue(excluded.skippedByException)
        assertEquals("https://www.keep.example/post?utm_source=mail&fbclid=1", excluded.cleanedUrl)

        val overrideExempt = engine.cleanNavigationUrl("https://app.exempt.example/page?gclid=999")
        assertFalse(overrideExempt.changed)
        assertTrue(overrideExempt.skippedByException)
    }

    @Test
    fun urlCleanerPreservesAuthOAuthSessionPaymentAndCsrfUrls() {
        val engine = PrivacyPolicyEngine()
        val sensitiveUrls = listOf(
            "https://accounts.example/oauth/callback?code=abc123&state=xyz&utm_source=app",
            "https://app.example/auth/callback?nonce=12345&fbclid=dropme",
            "https://bank.example/session?sid=98765&gclid=111",
            "https://site.example/login?csrf_token=secret&utm_campaign=test",
            "https://site.example/reset-password?token=onetimetoken&utm_medium=email",
            "https://site.example/verify-email?token=verify123&mc_eid=abc",
            "https://api.example/resource?code_verifier=v123&utm_source=web",
            "https://files.example/doc.pdf?X-Amz-Signature=sig123&utm_source=share"
        )
        for (url in sensitiveUrls) {
            val outcome = engine.cleanNavigationUrl(url)
            assertFalse("Expected URL to remain unchanged: $url", outcome.changed)
            assertEquals(url, outcome.cleanedUrl)
        }
    }

    @Test
    fun httpsUpgradeUpgradesPublicHttpAndSkipsLocalPrivateAndExceptions() {
        val engine = PrivacyPolicyEngine(
            PrivacySettingsConfig(
                perSiteOverrides = mapOf(
                    "legacy.example" to SitePrivacyOverride(host = "legacy.example", allowHttp = true)
                )
            )
        )

        val publicUpgrade = engine.upgradeToHttpsIfNeeded("http://example.com/path?a=1", globalHttpsOnly = true)
        assertTrue(publicUpgrade.upgraded)
        assertEquals("https://example.com/path?a=1", publicUpgrade.resolvedUrl)

        val disabled = engine.upgradeToHttpsIfNeeded("http://example.com", globalHttpsOnly = false)
        assertFalse(disabled.upgraded)
        assertEquals("http://example.com", disabled.resolvedUrl)

        val localHosts = listOf(
            "http://localhost:8080/api",
            "http://127.0.0.1:3000",
            "http://[::1]:5000/test",
            "http://10.0.2.2:8000",
            "http://printer.local",
            "http://192.168.1.1/admin",
            "http://10.0.0.5/status",
            "http://172.16.4.1/router"
        )
        for (url in localHosts) {
            val res = engine.upgradeToHttpsIfNeeded(url, globalHttpsOnly = true)
            assertFalse("Expected local/private URL to be skipped: $url", res.upgraded)
            assertEquals("local_network", res.skippedReason)
        }

        val siteException = engine.upgradeToHttpsIfNeeded("http://legacy.example/portal", globalHttpsOnly = true)
        assertFalse(siteException.upgraded)
        assertEquals("site_exception", siteException.skippedReason)
    }

    @Test
    fun sslErrorsAreNeverBypassedForAnyErrorCode() {
        val engine = PrivacyPolicyEngine()
        val codes = listOf(
            PrivacyPolicyEngine.SSL_NOT_YET_VALID,
            PrivacyPolicyEngine.SSL_EXPIRED,
            PrivacyPolicyEngine.SSL_ID_MISMATCH,
            PrivacyPolicyEngine.SSL_UNTRUSTED,
            PrivacyPolicyEngine.SSL_DATE_INVALID,
            PrivacyPolicyEngine.SSL_INVALID,
            999
        )
        for (code in codes) {
            val decision = engine.evaluateSslErrorAction(code, "badssl.example")
            assertFalse("SSL error $code must never allow proceed", decision.allowProceed)
            assertTrue("SSL error $code must warn user", decision.shouldWarnUser)
            assertEquals("badssl.example", decision.host)
            assertTrue(decision.reason.isNotBlank())
        }
    }

    @Test
    fun statsAreTrackedSeparatelyAndResetCleanly() {
        val engine = PrivacyPolicyEngine()
        engine.recordParamsRemoved(3)
        engine.recordSignalsSent(2)
        engine.recordHttpsUpgrade()
        engine.recordSslErrorBlocked()

        val snap = engine.stats(trackersBlockedRef = 11L)
        assertEquals(11L, snap.trackersBlockedRef)
        assertEquals(3L, snap.paramsRemoved)
        assertEquals(2L, snap.signalsSent)
        assertEquals(1L, snap.httpsUpgrades)
        assertEquals(1L, snap.sslErrorsBlocked)

        engine.resetStats()
        val afterReset = engine.stats(trackersBlockedRef = 11L)
        assertEquals(11L, afterReset.trackersBlockedRef) // read-only ref from AdBlocker preserved
        assertEquals(0L, afterReset.paramsRemoved)
        assertEquals(0L, afterReset.signalsSent)
        assertEquals(0L, afterReset.httpsUpgrades)
        assertEquals(0L, afterReset.sslErrorsBlocked)
    }

    @Test
    fun capabilityMatrixHonestyChecksPass() {
        val matrix = PrivacyPolicyEngine().capabilityMatrix().associateBy { it.id }

        // Real enforced WebView/browser features
        val expectedActive = listOf(
            "tracker_blocking", "url_cleaner", "https_only",
            "mixed_content", "ssl_errors", "third_party_cookies",
            "site_permissions", "password_encryption"
        )
        for (id in expectedActive) {
            val item = matrix[id]
            assertNotNull("Missing capability $id", item)
            assertEquals("$id should be ACTIVE", PrivacySupportStatus.ACTIVE, item!!.status)
        }

        // Best-effort / provider-dependent features
        val expectedPartial = listOf(
            "dnt_gpc", "referrer_reduction", "safe_browsing",
            "cleartext_policy", "fp_client_hints", "profile_isolation"
        )
        for (id in expectedPartial) {
            val item = matrix[id]
            assertNotNull("Missing capability $id", item)
            assertEquals("$id should be PARTIAL", PrivacySupportStatus.PARTIAL, item!!.status)
        }

        // Unsupported on Android System WebView (must not pretend to be Active)
        val expectedUnavailable = listOf(
            "doh", "fp_webrtc", "fp_canvas", "fp_webgl",
            "fp_audio", "fp_fonts", "fp_screen", "fp_concurrency", "fp_locale"
        )
        for (id in expectedUnavailable) {
            val item = matrix[id]
            assertNotNull("Missing capability $id", item)
            assertEquals("$id should be UNAVAILABLE", PrivacySupportStatus.UNAVAILABLE, item!!.status)
        }
    }
}
