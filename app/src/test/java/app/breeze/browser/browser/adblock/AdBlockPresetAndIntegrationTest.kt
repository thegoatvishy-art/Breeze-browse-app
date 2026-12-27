package app.breeze.browser.browser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockPresetAndIntegrationTest {

    private fun req(
        url: String,
        docHost: String,
        type: ResourceType = ResourceType.SCRIPT,
        isMainFrame: Boolean = false,
        isRedirect: Boolean = false,
        isServiceWorker: Boolean = false,
        isDownload: Boolean = false
    ): FilterRequest {
        val host = DomainMatcher.extractHostFromUrl(url)
        val cleanDoc = DomainMatcher.canonicalHost(docHost)
        val reqReg = DomainMatcher.registrableDomain(host)
        val docReg = DomainMatcher.registrableDomain(cleanDoc)
        return FilterRequest(
            url = url,
            host = host,
            registrableDomain = reqReg,
            documentHost = cleanDoc,
            documentRegistrableDomain = docReg,
            resourceType = type,
            isThirdParty = DomainMatcher.isThirdParty(reqReg, docReg),
            isMainFrame = isMainFrame,
            isRedirect = isRedirect,
            isServiceWorker = isServiceWorker,
            isDownloadCandidate = isDownload
        )
    }

    @Test
    fun `normal preset is default and all four presets produce distinct behavior`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        assertEquals(AdBlockPreset.NORMAL, engine.currentPreset())

        val intrusiveAd = req("https://securepubads.g.doubleclick.net/tag/js/gpt.js", "news.example.com")
        val mediumTracker = req("https://static.hotjar.com/c/hotjar-123.js", "news.example.com")
        val aggressiveNuisance = req("https://cdn.onesignal.com/sdks/OneSignalSDK.js", "news.example.com")
        val aggressivePrebid = req("https://ads-cdn.partner.net/prebid-v8.js", "news.example.com")

        // 1. NORMAL: blocks intrusive ads, allows medium tracker & aggressive nuisance, no cosmetic CSS
        assertTrue(engine.shouldBlock(intrusiveAd))
        assertFalse(engine.shouldBlock(mediumTracker))
        assertFalse(engine.shouldBlock(aggressiveNuisance))
        assertFalse(engine.shouldBlock(aggressivePrebid))
        assertEquals("", engine.cosmeticCssForHost("news.example.com"))

        // 2. MEDIUM: blocks intrusive + medium tracker + compatible cosmetic CSS, allows aggressive nuisance
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.MEDIUM))
        assertEquals(AdBlockPreset.MEDIUM, engine.currentPreset())
        assertTrue(engine.shouldBlock(intrusiveAd))
        assertTrue(engine.shouldBlock(mediumTracker))
        assertFalse(engine.shouldBlock(aggressiveNuisance))
        assertFalse(engine.shouldBlock(aggressivePrebid))
        val mediumCss = engine.cosmeticCssForHost("news.example.com")
        assertTrue(mediumCss.contains("ins.adsbygoogle"))
        assertFalse(mediumCss.contains("#onetrust-banner-sdk"))

        // 3. AGGRESSIVE: blocks all three + extended cosmetic CSS + communicates breakage warning
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.AGGRESSIVE))
        assertEquals(AdBlockPreset.AGGRESSIVE, engine.currentPreset())
        assertNotNull(AdBlockPreset.AGGRESSIVE.breakageRiskNote)
        assertTrue(engine.shouldBlock(intrusiveAd))
        assertTrue(engine.shouldBlock(mediumTracker))
        assertTrue(engine.shouldBlock(aggressiveNuisance))
        assertTrue(engine.shouldBlock(aggressivePrebid))
        val aggressiveCss = engine.cosmeticCssForHost("news.example.com")
        assertTrue(aggressiveCss.contains("ins.adsbygoogle"))
        assertTrue(aggressiveCss.contains("#onetrust-banner-sdk"))

        // 4. CUSTOM: granular categories + custom subscription + allowlist + blocklist + per-site exceptions
        engine.updateConfiguration(
            AdBlockConfiguration(
                globalEnabled = true,
                preset = AdBlockPreset.CUSTOM,
                customConfig = AdBlockCustomConfig(
                    enabledCategories = setOf(
                        AdBlockSubscriptionCategory.INTRUSIVE_ADS,
                        AdBlockSubscriptionCategory.COSMETIC_COMPATIBLE
                    ),
                    allowlistRules = listOf("@@||safe-partner.doubleclick.net^"),
                    blocklistRules = listOf("||custom-ad.example^\$third-party"),
                    customSubscriptions = listOf(
                        AdBlockSubscriptionSource(
                            id = "sub1",
                            name = "Regional List",
                            enabled = true,
                            rulesText = "||regional-ads.example^\n! comment"
                        ),
                        AdBlockSubscriptionSource(
                            id = "sub2",
                            name = "Disabled List",
                            enabled = false,
                            rulesText = "||ignored-sub.example^"
                        )
                    )
                ),
                disabledPageHosts = setOf("my-portal.example")
            )
        )
        assertEquals(AdBlockPreset.CUSTOM, engine.currentPreset())
        assertTrue(engine.shouldBlock(intrusiveAd))
        assertFalse(engine.shouldBlock(mediumTracker)) // THIRD_PARTY_TRACKERS unchecked in Custom
        assertTrue(engine.shouldBlock(req("https://custom-ad.example/ad.js", "news.example.com")))
        assertTrue(engine.shouldBlock(req("https://regional-ads.example/banner.png", "news.example.com", ResourceType.IMAGE)))
        assertFalse(engine.shouldBlock(req("https://ignored-sub.example/ad.js", "news.example.com")))
        assertFalse(engine.shouldBlock(req("https://safe-partner.doubleclick.net/ok.js", "news.example.com")))
        assertFalse(engine.shouldBlock(req("https://securepubads.g.doubleclick.net/tag/js/gpt.js", "my-portal.example")))
        assertEquals("", engine.cosmeticCssForHost("my-portal.example"))
        assertTrue(engine.cosmeticCssForHost("news.example.com").contains("ins.adsbygoogle"))
    }

    @Test
    fun `government and banking portals are not permanently whitelisted yet experience zero false positives`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        listOf(AdBlockPreset.NORMAL, AdBlockPreset.MEDIUM, AdBlockPreset.AGGRESSIVE).forEach { preset ->
            engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = preset))

            // Proof that gov/bank sites are NOT blanket-whitelisted: an actual ad domain requested from a gov/bank page is STILL blocked!
            assertTrue(
                "Actual ad network should still be blocked on gov portal in $preset",
                engine.shouldBlock(req("https://doubleclick.net/pixel.js", "irs.gov"))
            )
            assertTrue(
                "Actual ad network should still be blocked on bank portal in $preset",
                engine.shouldBlock(req("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "sbi.co.in"))
            )

            // Essential portal assets remain allowed (zero false positives)
            assertFalse(engine.evaluateMainFrame(req("https://www.irs.gov/forms-pubs", "irs.gov", ResourceType.DOCUMENT, isMainFrame = true)).blocked)
            assertFalse(engine.shouldBlock(req("https://www.irs.gov/core/misc/drupal.js", "irs.gov", ResourceType.SCRIPT)))
            assertFalse(engine.shouldBlock(req("https://www.irs.gov/sites/default/files/f1040.pdf", "irs.gov", ResourceType.OTHER, isDownload = true)))
            assertFalse(engine.shouldBlock(req("https://retail.onlinesbi.sbi/sbijava/js/login.js", "retail.onlinesbi.sbi", ResourceType.SCRIPT)))
            assertFalse(engine.shouldBlock(req("https://api.chase.com/svc/rr/accounts/v1/summary", "secure.chase.com", ResourceType.XMLHTTPREQUEST)))
        }
    }

    @Test
    fun `main frame redirects service workers auth payments and downloads behave safely`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.AGGRESSIVE))

        // Main frame navigation allowed
        assertFalse(engine.evaluateMainFrame(req("https://en.wikipedia.org/wiki/Kotlin", "en.wikipedia.org", ResourceType.DOCUMENT, isMainFrame = true)).blocked)

        // Popunder redirect blocked
        val popRedirect = req("https://serve.popads.net/click?id=99", "stream.example.com", ResourceType.DOCUMENT, isMainFrame = true, isRedirect = true)
        assertTrue(engine.evaluateMainFrame(popRedirect).blocked)

        // Downloads always allowed
        assertFalse(engine.evaluateMainFrame(req("https://cdn.example.com/archive.zip?dl=1", "cdn.example.com", ResourceType.DOCUMENT, isMainFrame = true, isDownload = true)).blocked)
        assertFalse(engine.shouldBlock(req("https://doubleclick.net/file.pdf?download=1", "example.com", ResourceType.OTHER, isDownload = true)))

        // OAuth & Payment processors preserved even under Aggressive
        assertFalse(engine.shouldBlock(req("https://accounts.google.com/o/oauth2/v2/auth", "shop.example.com", ResourceType.SUBDOCUMENT)))
        assertFalse(engine.shouldBlock(req("https://js.stripe.com/v3/", "shop.example.com", ResourceType.SCRIPT)))
        assertFalse(engine.shouldBlock(req("https://checkout.razorpay.com/v1/checkout.js", "shop.example.com", ResourceType.SCRIPT)))
        assertFalse(engine.shouldBlock(req("https://www.paypal.com/sdk/js?client-id=abc", "shop.example.com", ResourceType.SCRIPT)))
        assertFalse(engine.shouldBlock(req("https://challenges.cloudflare.com/turnstile/v0/api.js", "bank.example.com", ResourceType.SCRIPT)))

        // ServiceWorker inspection blocks third-party ads and preserves first-party offline/API fetches
        val swAd = engine.evaluateServiceWorker(req("https://www.google-analytics.com/collect?v=1", "pwa.example.com", ResourceType.PING, isServiceWorker = true))
        val swApp = engine.evaluateServiceWorker(req("https://pwa.example.com/offline-shell.json", "pwa.example.com", ResourceType.XMLHTTPREQUEST, isServiceWorker = true))
        assertTrue(swAd.blocked)
        assertFalse(swApp.blocked)
        val stats = engine.stats()
        assertEquals(2L, stats.serviceWorkerInspected)
        assertEquals(1L, stats.serviceWorkerBlocked)
    }

    @Test
    fun `real world site scenario matrix records blocked allowed and zero false positives across presets`() {
        data class ScenarioCase(
            val siteName: String,
            val request: FilterRequest,
            val isEssentialResource: Boolean,
            val expectedMinPresetToBlock: AdBlockPreset? // null = must NEVER be blocked
        )

        val scenarios = listOf(
            // News site
            ScenarioCase("News", req("https://www.bbc.com/news", "bbc.com", ResourceType.DOCUMENT, isMainFrame = true), true, null),
            ScenarioCase("News", req("https://static.files.bbci.co.uk/core/bundle.js", "bbc.com", ResourceType.SCRIPT), true, null),
            ScenarioCase("News", req("https://ichef.bbci.co.uk/news/976/cpsprodpb/hero.jpg", "bbc.com", ResourceType.IMAGE), true, null),
            ScenarioCase("News", req("https://securepubads.g.doubleclick.net/tag/js/gpt.js", "bbc.com", ResourceType.SCRIPT), false, AdBlockPreset.NORMAL),
            ScenarioCase("News", req("https://cdn.taboola.com/libtrc/bbc/loader.js", "bbc.com", ResourceType.SCRIPT), false, AdBlockPreset.NORMAL),
            ScenarioCase("News", req("https://sb.scorecardresearch.com/beacon.js", "bbc.com", ResourceType.SCRIPT), false, AdBlockPreset.NORMAL),
            ScenarioCase("News", req("https://ads.yieldmo.com/ym.js", "bbc.com", ResourceType.SCRIPT), false, AdBlockPreset.MEDIUM),
            ScenarioCase("News", req("https://cdn.onesignal.com/sdks/OneSignalSDK.js", "bbc.com", ResourceType.SCRIPT), false, AdBlockPreset.AGGRESSIVE),

            // E-commerce + Auth + Payment
            ScenarioCase("E-commerce", req("https://shop.example.com/product/42", "shop.example.com", ResourceType.DOCUMENT, isMainFrame = true), true, null),
            ScenarioCase("E-commerce", req("https://cdn.shop.example.com/cart.js", "shop.example.com", ResourceType.SCRIPT), true, null),
            ScenarioCase("E-commerce", req("https://js.stripe.com/v3/", "shop.example.com", ResourceType.SCRIPT), true, null),
            ScenarioCase("E-commerce", req("https://checkout.razorpay.com/v1/checkout.js", "shop.example.com", ResourceType.SCRIPT), true, null),
            ScenarioCase("E-commerce", req("https://accounts.google.com/gsi/client", "shop.example.com", ResourceType.SCRIPT), true, null),
            ScenarioCase("E-commerce", req("https://static.criteo.net/js/ld/ld.js", "shop.example.com", ResourceType.SCRIPT), false, AdBlockPreset.NORMAL),
            ScenarioCase("E-commerce", req("https://static.hotjar.com/c/hotjar-999.js", "shop.example.com", ResourceType.SCRIPT), false, AdBlockPreset.MEDIUM),
            ScenarioCase("E-commerce", req("https://connect.facebook.net/en_US/fbevents.js", "shop.example.com", ResourceType.SCRIPT), false, AdBlockPreset.MEDIUM),
            ScenarioCase("E-commerce", req("https://widget.intercom.io/widget/abc", "shop.example.com", ResourceType.SCRIPT), false, AdBlockPreset.AGGRESSIVE),

            // Government & Banking portals + Downloads
            ScenarioCase("GovPortal", req("https://www.incometax.gov.in/iec/foportal/", "incometax.gov.in", ResourceType.DOCUMENT, isMainFrame = true), true, null),
            ScenarioCase("GovPortal", req("https://www.incometax.gov.in/iec/foportal/main.js", "incometax.gov.in", ResourceType.SCRIPT), true, null),
            ScenarioCase("GovPortal", req("https://www.incometax.gov.in/downloads/itr1.pdf", "incometax.gov.in", ResourceType.OTHER, isDownload = true), true, null),
            ScenarioCase("BankPortal", req("https://netbanking.hdfcbank.com/netbanking/", "netbanking.hdfcbank.com", ResourceType.DOCUMENT, isMainFrame = true), true, null),
            ScenarioCase("BankPortal", req("https://netbanking.hdfcbank.com/auth/otp.json", "netbanking.hdfcbank.com", ResourceType.XMLHTTPREQUEST), true, null),
            ScenarioCase("BankPortal", req("https://challenges.cloudflare.com/turnstile/v0/api.js", "netbanking.hdfcbank.com", ResourceType.SCRIPT), true, null),

            // Streaming / Popunder Redirect
            ScenarioCase("Streaming", req("https://serve.popads.net/pop?site=1", "video.example.org", ResourceType.DOCUMENT, isMainFrame = true, isRedirect = true), false, AdBlockPreset.NORMAL),
            ScenarioCase("Streaming", req("https://cdn.video.example.org/stream/playlist.m3u8", "video.example.org", ResourceType.MEDIA), true, null)
        )

        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        val order = mapOf(
            AdBlockPreset.NORMAL to 1,
            AdBlockPreset.MEDIUM to 2,
            AdBlockPreset.AGGRESSIVE to 3
        )

        listOf(AdBlockPreset.NORMAL, AdBlockPreset.MEDIUM, AdBlockPreset.AGGRESSIVE).forEach { preset ->
            engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = preset))
            var blocked = 0
            var allowed = 0
            var falsePositives = 0

            scenarios.forEach { case ->
                val res = if (case.request.isMainFrame) {
                    engine.evaluateMainFrame(case.request)
                } else {
                    engine.evaluate(case.request)
                }
                if (res.blocked) blocked++ else allowed++
                if (case.isEssentialResource && res.blocked) {
                    falsePositives++
                }
                val expected = case.expectedMinPresetToBlock
                if (expected == null) {
                    assertFalse("False positive on ${case.siteName} ${case.request.url} under $preset", res.blocked)
                } else if (order.getValue(preset) >= order.getValue(expected)) {
                    assertTrue("Expected block on ${case.siteName} ${case.request.url} under $preset", res.blocked)
                } else {
                    assertFalse("Did not expect block yet on ${case.siteName} ${case.request.url} under $preset", res.blocked)
                }
            }

            assertEquals("Zero false positives expected under $preset", 0, falsePositives)
            assertTrue("Expected requests blocked under $preset", blocked > 0)
            assertTrue("Expected essential requests allowed under $preset", allowed > 0)
        }
    }
}
