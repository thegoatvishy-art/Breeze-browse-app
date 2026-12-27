package app.breeze.browser.browser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockEngineTest {

    private fun makeRequest(
        url: String,
        documentHost: String = "news.example.com",
        resourceType: ResourceType = ResourceType.SCRIPT
    ): FilterRequest {
        val reqHost = DomainMatcher.extractHostFromUrl(url)
        val docHost = DomainMatcher.canonicalHost(documentHost)
        val reqReg = DomainMatcher.registrableDomain(reqHost)
        val docReg = DomainMatcher.registrableDomain(docHost)
        return FilterRequest(
            url = url,
            host = reqHost,
            registrableDomain = reqReg,
            documentHost = docHost,
            documentRegistrableDomain = docReg,
            resourceType = resourceType,
            isThirdParty = DomainMatcher.isThirdParty(reqReg, docReg)
        )
    }

    @Test
    fun `domain anchor and subdomain matching work`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        engine.updateSnapshot(
            globalEnabled = true,
            rules = listOf("||doubleclick.net^", "0.0.0.0 tracker.test.org"),
            disabledPageHosts = emptySet()
        )

        assertTrue(engine.shouldBlock(makeRequest("https://doubleclick.net/ad.js")))
        assertTrue(engine.shouldBlock(makeRequest("https://securepubads.g.doubleclick.net/tag/js/gpt.js")))
        assertTrue(engine.shouldBlock(makeRequest("https://sub.tracker.test.org/pixel.gif", resourceType = ResourceType.IMAGE)))
        assertFalse(engine.shouldBlock(makeRequest("https://notdoubleclick.net/app.js")))
    }

    @Test
    fun `easyList wildcard separator and anchors match accurately`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        engine.updateSnapshot(
            globalEnabled = true,
            rules = listOf(
                "/ads/*/banner.png",
                "|https://cdn.evil.com/pop",
                ".tracking.js|",
                "||ads.example.org/v1^"
            ),
            disabledPageHosts = emptySet()
        )

        assertTrue(engine.shouldBlock(makeRequest("https://site.com/ads/top/banner.png", resourceType = ResourceType.IMAGE)))
        assertFalse(engine.shouldBlock(makeRequest("https://site.com/content/top/banner.png", resourceType = ResourceType.IMAGE)))
        assertTrue(engine.shouldBlock(makeRequest("https://cdn.evil.com/pop.js")))
        assertFalse(engine.shouldBlock(makeRequest("https://other.com/?ref=https://cdn.evil.com/pop")))
        assertTrue(engine.shouldBlock(makeRequest("https://site.com/a.tracking.js")))
        assertFalse(engine.shouldBlock(makeRequest("https://site.com/a.tracking.js?v=2")))
        assertTrue(engine.shouldBlock(makeRequest("https://sub.ads.example.org/v1?x=1")))
        assertFalse(engine.shouldBlock(makeRequest("https://sub.ads.example.org/v10")))
    }

    @Test
    fun `third party and multi part public suffix detection`() {
        assertEquals("bbc.co.uk", DomainMatcher.registrableDomain("news.bbc.co.uk"))
        assertEquals("site.com", DomainMatcher.registrableDomain("www.cdn.site.com"))
        assertEquals("192.168.1.1", DomainMatcher.registrableDomain("192.168.1.1"))

        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        engine.updateSnapshot(
            globalEnabled = true,
            rules = listOf(
                "||metrics.example.co.uk^\$third-party",
                "||only-first.example.co.uk^\$~third-party"
            ),
            disabledPageHosts = emptySet()
        )

        // Same registrable domain (first-party) on .co.uk should NOT trigger $third-party
        assertFalse(engine.shouldBlock(makeRequest("https://metrics.example.co.uk/t.js", documentHost = "www.example.co.uk")))
        // Different site SHOULD trigger $third-party
        assertTrue(engine.shouldBlock(makeRequest("https://metrics.example.co.uk/t.js", documentHost = "other.co.uk")))

        // ~third-party matches first-party only
        assertTrue(engine.shouldBlock(makeRequest("https://only-first.example.co.uk/a.js", documentHost = "blog.example.co.uk")))
        assertFalse(engine.shouldBlock(makeRequest("https://only-first.example.co.uk/a.js", documentHost = "other.co.uk")))
    }

    @Test
    fun `resource type matching and negation`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        engine.updateSnapshot(
            globalEnabled = true,
            rules = listOf(
                "||cdn.ads.test^\$script,subdocument",
                "||media.ads.test^\$~image"
            ),
            disabledPageHosts = emptySet()
        )

        assertTrue(engine.shouldBlock(makeRequest("https://cdn.ads.test/a.js", resourceType = ResourceType.SCRIPT)))
        assertTrue(engine.shouldBlock(makeRequest("https://cdn.ads.test/frame.html", resourceType = ResourceType.SUBDOCUMENT)))
        assertFalse(engine.shouldBlock(makeRequest("https://cdn.ads.test/logo.png", resourceType = ResourceType.IMAGE)))

        assertFalse(engine.shouldBlock(makeRequest("https://media.ads.test/pic.png", resourceType = ResourceType.IMAGE)))
        assertTrue(engine.shouldBlock(makeRequest("https://media.ads.test/v.mp4", resourceType = ResourceType.MEDIA)))
    }

    @Test
    fun `domain option include and exclude sets`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        engine.updateSnapshot(
            globalEnabled = true,
            rules = listOf(
                "||promo.example.net^\$domain=alpha.com|~sub.alpha.com|beta.org"
            ),
            disabledPageHosts = emptySet()
        )

        assertTrue(engine.shouldBlock(makeRequest("https://promo.example.net/x.js", documentHost = "alpha.com")))
        assertTrue(engine.shouldBlock(makeRequest("https://promo.example.net/x.js", documentHost = "news.beta.org")))
        assertFalse(engine.shouldBlock(makeRequest("https://promo.example.net/x.js", documentHost = "sub.alpha.com")))
        assertFalse(engine.shouldBlock(makeRequest("https://promo.example.net/x.js", documentHost = "gamma.io")))
    }

    @Test
    fun `exception allow rules and important priority order`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        engine.updateSnapshot(
            globalEnabled = true,
            rules = listOf(
                "||ads.example.com^",
                "@@||safe.ads.example.com^",
                "||override.ads.example.com^\$important",
                "@@||override.ads.example.com^",
                "@@||trusted.site^\$document"
            ),
            disabledPageHosts = setOf("allowlisted.site")
        )

        // Normal block
        val normalRes = engine.evaluate(makeRequest("https://banner.ads.example.com/ad.js"))
        assertTrue(normalRes.blocked)
        assertEquals("network_block", normalRes.reason)

        // @@ exception overrides normal block
        val allowRes = engine.evaluate(makeRequest("https://safe.ads.example.com/ok.js"))
        assertFalse(allowRes.blocked)
        assertEquals("exception_allow", allowRes.reason)

        // $important block overrides @@ exception
        val impRes = engine.evaluate(makeRequest("https://override.ads.example.com/bad.js"))
        assertTrue(impRes.blocked)
        assertEquals("important_block", impRes.reason)

        // $document exception disables blocking on that host
        val docRes = engine.evaluate(makeRequest("https://override.ads.example.com/bad.js", documentHost = "trusted.site"))
        assertFalse(docRes.blocked)
        assertEquals("document_exception", docRes.reason)

        // disabledPageHosts disables blocking on that host
        val disabledRes = engine.evaluate(makeRequest("https://banner.ads.example.com/ad.js", documentHost = "allowlisted.site"))
        assertFalse(disabledRes.blocked)
        assertEquals("site_disabled", disabledRes.reason)
    }

    @Test
    fun `decision cache returns cached hit and resets on snapshot update`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        engine.updateSnapshot(
            globalEnabled = true,
            rules = listOf("||track.example.com^"),
            disabledPageHosts = emptySet()
        )
        val req = makeRequest("https://track.example.com/beacon")

        val first = engine.evaluate(req)
        assertTrue(first.blocked)
        assertFalse(first.fromCache)

        val second = engine.evaluate(req)
        assertTrue(second.blocked)
        assertTrue(second.fromCache)

        // Swap snapshot disabling blocker -> cached decision must not leak!
        engine.updateSnapshot(
            globalEnabled = false,
            rules = listOf("||track.example.com^"),
            disabledPageHosts = emptySet()
        )
        val afterSwap = engine.evaluate(req)
        assertFalse(afterSwap.blocked)
        assertEquals("global_disabled", afterSwap.reason)
    }

    @Test
    fun `regex rule compiles safely and unsupported rules are classified honestly`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = false)
        val mixedRules = listOf(
            "! Comment line",
            "[Adblock Plus 2.0]",
            "example.com##.ad-banner",
            "example.com#@#.ad-banner",
            "example.com#?#.banner:-abp-contains(Ad)",
            "example.com##+js(abort-on-property-read, ads)",
            "example.com\$\$script[tag-content=\"ads\"]",
            "||evil.test/ad.js\$redirect=noopjs",
            "||evil.test/ad.js\$removeparam=utm_source",
            "||evil.test/ad.js\$header=set-cookie",
            "/[invalid(regex/",
            "/\\/track\\/[0-9]+\\.js/"
        )
        engine.updateSnapshot(globalEnabled = true, rules = mixedRules, disabledPageHosts = emptySet())

        // Valid regex rule works
        assertTrue(engine.shouldBlock(makeRequest("https://site.com/track/12345.js")))
        assertFalse(engine.shouldBlock(makeRequest("https://site.com/track/abc.js")))

        val stats = engine.stats()
        assertEquals(1, stats.compiledBlockRules)
        assertEquals(1, stats.unsupportedByReason[UnsupportedRuleReason.COSMETIC_HIDING])
        assertEquals(1, stats.unsupportedByReason[UnsupportedRuleReason.COSMETIC_EXCEPTION])
        assertEquals(1, stats.unsupportedByReason[UnsupportedRuleReason.EXTENDED_CSS])
        assertEquals(1, stats.unsupportedByReason[UnsupportedRuleReason.SCRIPTLET_INJECTION])
        assertEquals(1, stats.unsupportedByReason[UnsupportedRuleReason.HTML_FILTERING])
        assertEquals(1, stats.unsupportedByReason[UnsupportedRuleReason.HEADER_MODIFICATION])
        assertEquals(1, stats.unsupportedByReason[UnsupportedRuleReason.INVALID_REGEX])
        assertEquals(2, stats.unsupportedByReason[UnsupportedRuleReason.UNSUPPORTED_OPTION])

        val parsedInvalid = FilterRuleParser.parse("example.com##.banner")
        assertTrue(parsedInvalid is ParsedRuleResult.Unsupported)
        assertNotNull(engine.normalizeFilterDomain("||Ads.Example.COM^"))
        assertEquals("ads.example.com", engine.normalizeFilterDomain("||Ads.Example.COM^"))
    }

    @Test
    fun `builtin default rules block known EasyList and EasyPrivacy trackers`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        assertTrue(engine.shouldBlock(makeRequest("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", documentHost = "blog.example.com")))
        assertTrue(engine.shouldBlock(makeRequest("https://www.google-analytics.com/analytics.js", documentHost = "blog.example.com")))
        assertTrue(engine.shouldBlock(makeRequest("https://analytics.tiktok.com/i18n/pixel/events.js", documentHost = "shop.example.com")))
        assertTrue(engine.shouldBlock(makeRequest("https://connect.facebook.net/signals/config/123", documentHost = "shop.example.com")))
        assertFalse(engine.shouldBlock(makeRequest("https://blog.example.com/static/app.js", documentHost = "blog.example.com")))
    }
}
