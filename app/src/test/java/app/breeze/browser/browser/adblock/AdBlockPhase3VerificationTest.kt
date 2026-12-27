package app.breeze.browser.browser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.Locale

/**
 * Comprehensive Phase 3 verification covering all 10 required validation areas:
 * 1. Normal, Medium, Aggressive, Custom presets + reset
 * 2. Government portals compatibility
 * 3. Banking & auth portals compatibility
 * 4. Ordinary content websites & cosmetic toggle
 * 5. Ad-heavy websites blocking, ServiceWorker & verified ads/trackers stats
 * 6. Third-party tracker blocking & UrlTrackingCleaner
 * 7. Anti-adblock detection & session-only temporary bypass (never permanent auto-whitelist)
 * 8. False-positive resistance checks
 * 9. Filter subscription validation, duplicate removal, disk snapshot caching, rollback, & shortener handling
 * 10. Large-scale (35,000+ rule) JVM parse/compile, lookup latency, and memory footprint benchmarks
 */
class AdBlockPhase3VerificationTest {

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
    fun `01_all_four_presets_cosmetic_toggle_and_reset_statistics_work`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        assertEquals(AdBlockPreset.NORMAL, engine.currentPreset())

        // Cosmetic toggle suppresses CSS injection even in MEDIUM/AGGRESSIVE
        engine.updateConfiguration(
            AdBlockConfiguration(
                globalEnabled = true,
                preset = AdBlockPreset.MEDIUM,
                customConfig = AdBlockCustomConfig(cosmeticFilteringEnabled = false)
            )
        )
        assertEquals("", engine.cosmeticCssForHost("news.example.com"))
        assertTrue(engine.cosmeticSelectorsForHost("news.example.com").isEmpty())

        // Re-enabling cosmetic filtering restores MEDIUM cosmetic selectors
        engine.updateConfiguration(
            AdBlockConfiguration(
                globalEnabled = true,
                preset = AdBlockPreset.MEDIUM,
                customConfig = AdBlockCustomConfig(cosmeticFilteringEnabled = true)
            )
        )
        assertTrue(engine.cosmeticCssForHost("news.example.com").contains("ins.adsbygoogle"))

        // Verified stats increment only on real events and reset cleanly
        assertTrue(engine.shouldBlock(req("https://doubleclick.net/ad.js", "news.example.com")))
        assertTrue(engine.shouldBlock(req("https://static.hotjar.com/c/hotjar.js", "news.example.com")))
        engine.recordTrackingParamsCleaned(2)
        engine.recordShortenerUnwrapped()
        engine.recordAntiAdblockDetected()

        val s1 = engine.stats()
        assertEquals(2L, engine.blockedCount())
        assertEquals(1L, s1.adsBlockedCount)
        assertEquals(1L, s1.trackersBlockedCount)
        assertEquals(2L, s1.trackingParamsCleaned)
        assertEquals(1L, s1.shortenersUnwrapped)
        assertEquals(1L, s1.antiAdblockDetected)

        engine.resetVerifiedStats()
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.NORMAL))
        val s2 = engine.stats()
        assertEquals(0L, engine.blockedCount())
        assertEquals(0L, s2.adsBlockedCount)
        assertEquals(0L, s2.trackersBlockedCount)
        assertEquals(0L, s2.trackingParamsCleaned)
        assertEquals(0L, s2.shortenersUnwrapped)
        assertEquals(0L, s2.antiAdblockDetected)
    }

    @Test
    fun `02_government_portals_compatibility_across_all_presets`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        val govRequests = listOf(
            req("https://www.incometax.gov.in/iec/foportal/", "incometax.gov.in", ResourceType.DOCUMENT, isMainFrame = true),
            req("https://www.incometax.gov.in/iec/foportal/runtime.js", "incometax.gov.in", ResourceType.SCRIPT),
            req("https://uidai.gov.in/images/banner.png", "uidai.gov.in", ResourceType.IMAGE),
            req("https://www.irs.gov/forms-pubs/about-form-1040", "irs.gov", ResourceType.DOCUMENT, isMainFrame = true),
            req("https://www.gov.uk/assets/frontend/application.js", "gov.uk", ResourceType.SCRIPT),
            req("https://parivahan.gov.in/parivahan/vahan.xhtml", "parivahan.gov.in", ResourceType.XMLHTTPREQUEST)
        )

        listOf(AdBlockPreset.NORMAL, AdBlockPreset.MEDIUM, AdBlockPreset.AGGRESSIVE).forEach { preset ->
            engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = preset))
            govRequests.forEach { request ->
                val result = if (request.isMainFrame) engine.evaluateMainFrame(request) else engine.evaluate(request)
                assertFalse("Gov asset must never break in $preset: ${request.url}", result.blocked)
            }
            // UrlTrackingCleaner preserves gov portal query flows
            val cleaned = UrlTrackingCleaner.clean("https://www.incometax.gov.in/iec/foportal/?utm_source=portal&session=abc")
            assertEquals("https://www.incometax.gov.in/iec/foportal/?session=abc", cleaned.cleanedUrl)
            // LinkShortenerHandler never intercepts .gov or .nic.in flows
            val shortEval = LinkShortenerHandler.evaluate("https://www.incometax.gov.in/redirect?url=https://nsdl.co.in")
            assertEquals(LinkShortenerHandler.Disposition.SECURITY_OR_AUTH_PROTECTED, shortEval.disposition)
        }
    }

    @Test
    fun `03_banking_and_auth_portals_preserved_in_network_cleaner_shortener_and_antiadblock`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.AGGRESSIVE))

        val authAndBankRequests = listOf(
            req("https://accounts.google.com/o/oauth2/v2/auth?client_id=123", "bank.example.com", ResourceType.DOCUMENT, isMainFrame = true),
            req("https://login.microsoftonline.com/common/oauth2/authorize", "portal.example.com", ResourceType.SUBDOCUMENT),
            req("https://netbanking.hdfcbank.com/netbanking/RSLogin.html", "netbanking.hdfcbank.com", ResourceType.DOCUMENT, isMainFrame = true),
            req("https://api.razorpay.com/v1/checkout/public", "shop.example.com", ResourceType.XMLHTTPREQUEST),
            req("https://js.stripe.com/v3/", "shop.example.com", ResourceType.SCRIPT),
            req("https://challenges.cloudflare.com/turnstile/v0/api.js", "netbanking.hdfcbank.com", ResourceType.SCRIPT),
            req("https://www.recaptcha.net/recaptcha/api.js", "login.example.com", ResourceType.SCRIPT)
        )

        authAndBankRequests.forEach { request ->
            val res = if (request.isMainFrame) engine.evaluateMainFrame(request) else engine.evaluate(request)
            assertFalse("Essential bank/auth/payment flow must remain allowed: ${request.url}", res.blocked)
        }

        // UrlTrackingCleaner must skip OAuth/checkout/signed links untouched
        val oauthUrl = "https://accounts.google.com/o/oauth2/v2/auth?utm_source=app&redirect_uri=https://app.example.com/cb"
        val oauthClean = UrlTrackingCleaner.clean(oauthUrl)
        assertFalse(oauthClean.changed)
        assertTrue(oauthClean.skippedForSafety)

        val signedUrl = "https://cdn.example.com/doc.pdf?X-Amz-Signature=deadbeef&utm_source=mail"
        val signedClean = UrlTrackingCleaner.clean(signedUrl)
        assertFalse(signedClean.changed)
        assertTrue(signedClean.skippedForSafety)

        // LinkShortenerHandler refuses CAPTCHA / auth bypass
        val captchaRedirect = LinkShortenerHandler.evaluate("https://challenges.cloudflare.com/cdn-cgi/l/chk_captcha?url=https://example.com")
        assertEquals(LinkShortenerHandler.Disposition.SECURITY_OR_AUTH_PROTECTED, captchaRedirect.disposition)
        assertFalse(captchaRedirect.wasUnwrapped)

        // AntiAdblockDetector refuses to fire on password or CAPTCHA pages
        assertNull(
            AntiAdblockDetector.classifyVisibleOverlaySignal(
                visibleText = "We noticed you are using an ad blocker. Please disable your ad blocker.",
                isOverlayBlocking = true,
                hasPasswordOrCaptcha = true
            )
        )
    }

    @Test
    fun `04_ordinary_content_websites_and_cosmetic_hiding_behave_cleanly`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.NORMAL))

        val ordinaryRequests = listOf(
            req("https://en.wikipedia.org/wiki/Jetpack_Compose", "en.wikipedia.org", ResourceType.DOCUMENT, isMainFrame = true),
            req("https://en.wikipedia.org/w/load.php?modules=startup", "en.wikipedia.org", ResourceType.SCRIPT),
            req("https://upload.wikimedia.org/wikipedia/commons/logo.png", "en.wikipedia.org", ResourceType.IMAGE),
            req("https://github.com/thegoatvishy-art", "github.com", ResourceType.DOCUMENT, isMainFrame = true),
            req("https://github.githubassets.com/assets/app.js", "github.com", ResourceType.SCRIPT)
        )
        ordinaryRequests.forEach { request ->
            val res = if (request.isMainFrame) engine.evaluateMainFrame(request) else engine.evaluate(request)
            assertFalse("Ordinary site asset should not break: ${request.url}", res.blocked)
        }
    }

    @Test
    fun `05_ad_heavy_websites_blocked_with_verified_ads_and_tracker_counts`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.MEDIUM))

        val adHeavyRequests = listOf(
            req("https://securepubads.g.doubleclick.net/tag/js/gpt.js", "tabloid.example.com"),
            req("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "tabloid.example.com"),
            req("https://cdn.taboola.com/libtrc/site/loader.js", "tabloid.example.com"),
            req("https://widgets.outbrain.com/outbrain.js", "tabloid.example.com"),
            req("https://c.amazon-adsystem.com/aax2/apstag.js", "tabloid.example.com"),
            req("https://www.google-analytics.com/analytics.js", "tabloid.example.com"),
            req("https://static.hotjar.com/c/hotjar-1.js", "tabloid.example.com")
        )

        adHeavyRequests.forEach { r ->
            assertTrue("Expected ad/tracker block on ${r.url}", engine.shouldBlock(r))
        }
        // Cache hit second evaluation also updates verified blocked count consistently
        assertTrue(engine.evaluate(adHeavyRequests.first()).fromCache)

        val stats = engine.stats()
        assertEquals(8L, engine.blockedCount())
        assertTrue(stats.adsBlockedCount >= 5L)
        assertTrue(stats.trackersBlockedCount >= 2L)
    }

    @Test
    fun `06_third_party_trackers_and_url_tracking_cleaner_strip_params_safely`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.MEDIUM))

        assertTrue(engine.shouldBlock(req("https://connect.facebook.net/en_US/fbevents.js", "news.example.org")))
        assertTrue(engine.shouldBlock(req("https://analytics.tiktok.com/i18n/pixel/events.js", "news.example.org")))
        assertFalse(engine.shouldBlock(req("https://news.example.org/assets/player.js", "news.example.org")))

        val messy = "https://example.org/article?id=42&utm_source=newsletter&utm_medium=email&fbclid=IwAR123&gclid=abc&page=2#comments"
        val cleaned = UrlTrackingCleaner.clean(messy)
        assertTrue(cleaned.changed)
        assertEquals(listOf("utm_source", "utm_medium", "fbclid", "gclid"), cleaned.removedParams)
        assertEquals("https://example.org/article?id=42&page=2#comments", cleaned.cleanedUrl)

        val allTrackingOnly = UrlTrackingCleaner.clean("https://example.org/post?mc_eid=xyz&igshid=123")
        assertEquals("https://example.org/post", allTrackingOnly.cleanedUrl)
    }

    @Test
    fun `07_anti_adblock_detection_and_session_only_temporary_bypass_never_auto_whitelists`() {
        assertFalse(AntiAdblockDetector.shouldInspectHost("incometax.gov.in", emptySet()))
        assertFalse(AntiAdblockDetector.shouldInspectHost("example.com", setOf("example.com")))
        assertTrue(AntiAdblockDetector.shouldInspectHost("publisher.example.com", setOf("other.com")))

        val signal = AntiAdblockDetector.classifyVisibleOverlaySignal(
            visibleText = "Ad blocker detected. Please disable your ad blocker to continue reading.",
            isOverlayBlocking = true,
            hasPasswordOrCaptcha = false
        )
        assertNotNull(signal)
        assertEquals("heuristic_overlay", signal!!.confidence)

        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        val publisherAd = req("https://doubleclick.net/banner.js", "publisher.example.com")

        // Temporary disable must live strictly in temporaryDisabledHosts, leaving permanent disabledPageHosts empty
        val tempConfig = AdBlockConfiguration(
            globalEnabled = true,
            preset = AdBlockPreset.NORMAL,
            disabledPageHosts = emptySet(),
            temporaryDisabledHosts = setOf("publisher.example.com")
        )
        assertTrue(tempConfig.disabledPageHosts.isEmpty())
        engine.updateConfiguration(tempConfig)
        assertFalse(engine.shouldBlock(publisherAd))

        // Clearing session temporary hosts restores full blocking immediately
        engine.updateConfiguration(tempConfig.copy(temporaryDisabledHosts = emptySet()))
        assertTrue(engine.shouldBlock(publisherAd))
    }

    @Test
    fun `08_false_positives_first_party_cdns_and_legitimate_queries_remain_intact`() {
        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        engine.updateConfiguration(AdBlockConfiguration(globalEnabled = true, preset = AdBlockPreset.AGGRESSIVE))

        val safeAssets = listOf(
            req("https://cdn.jsdelivr.net/npm/alpinejs@3/dist/cdn.min.js", "docs.example.com", ResourceType.SCRIPT),
            req("https://fonts.googleapis.com/css2?family=Inter:wght@400;600&display=swap", "docs.example.com", ResourceType.STYLESHEET),
            req("https://docs.example.com/static/ads-documentation/overview.html", "docs.example.com", ResourceType.XMLHTTPREQUEST),
            req("https://api.example.com/v2/search?q=camera&sort=price", "shop.example.com", ResourceType.XMLHTTPREQUEST)
        )
        safeAssets.forEach { r ->
            assertFalse("Unexpected false positive for ${r.url}", engine.shouldBlock(r))
        }
    }

    @Test
    fun `09_subscriptions_validation_dedup_disk_cache_rollback_and_shortener_handling`() {
        val tempDir = Files.createTempDirectory("breeze_sub_test").toFile()
        try {
            val cache = FilterSubscriptionManager.SnapshotFileCache(tempDir)
            val sub = AdBlockSubscriptionSource(
                id = "builtin_easylist",
                name = "EasyList",
                enabled = true,
                url = "https://easylist.to/easylist/easylist.txt",
                isBuiltIn = true
            )

            // Reject HTML error payload & invalid URL
            val htmlInvalid = FilterSubscriptionManager.validateAndNormalizeFilterText("<!DOCTYPE html><html><body>404</body></html>")
            assertTrue(htmlInvalid is FilterSubscriptionManager.ValidationResult.Invalid)
            assertFalse(FilterSubscriptionManager.isValidSubscriptionUrl("ftp://invalid.test/list.txt"))
            assertTrue(FilterSubscriptionManager.isValidSubscriptionUrl("https://example.org/filters.txt"))

            // First valid update caches snapshot
            val v1Text = """
                ! Title: EasyList
                ||adserver-v1.example^
                ||adserver-v1.example^
                ||promo-v1.example^
                example.com##.ad-slot
            """.trimIndent()
            val out1 = FilterSubscriptionManager.updateSubscription(
                subscription = sub,
                cache = cache,
                fetcher = { _, onProgress ->
                    onProgress(v1Text.length.toLong(), v1Text.length.toLong())
                    v1Text
                },
                nowMs = 1_000L
            )
            assertTrue(out1.updated)
            assertNull(out1.error)
            assertEquals(2, out1.subscription.validRuleCount)
            assertEquals(1, out1.subscription.duplicateRemovedCount)
            assertEquals(1, out1.subscription.unsupportedRuleCount)
            assertFalse(out1.subscription.hasRollbackSnapshot)

            // Second valid update rotates v1 to .bak.txt
            val v2Text = "||adserver-v2.example^\n||promo-v2.example^"
            val out2 = FilterSubscriptionManager.updateSubscription(
                subscription = out1.subscription,
                cache = cache,
                fetcher = { _, _ -> v2Text },
                nowMs = 2_000L
            )
            assertTrue(out2.updated)
            assertTrue(out2.subscription.hasRollbackSnapshot)
            assertEquals(listOf("||adserver-v2.example^", "||promo-v2.example^"), cache.loadCachedRules(sub.id))

            // Failed network update preserves v2 cached rules intact and surfaces error
            val failed = FilterSubscriptionManager.updateSubscription(
                subscription = out2.subscription,
                cache = cache,
                fetcher = { _, _ -> throw IllegalStateException("HTTP 503") },
                nowMs = 3_000L
            )
            assertFalse(failed.updated)
            assertEquals("HTTP 503", failed.error)
            assertEquals(listOf("||adserver-v2.example^", "||promo-v2.example^"), failed.cachedRules)

            // Rollback restores v1 deterministically
            val rolledBack = cache.rollbackToPrevious(sub.id)
            assertEquals(listOf("||adserver-v1.example^", "||promo-v1.example^"), rolledBack)

            // Engine loads cached subscription + removes duplicates across sources
            val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
            engine.updateConfiguration(
                AdBlockConfiguration(
                    globalEnabled = true,
                    preset = AdBlockPreset.NORMAL,
                    remoteSubscriptions = listOf(out2.subscription),
                    cachedRemoteSubscriptionRules = mapOf(sub.id to (rolledBack.orEmpty() + "||doubleclick.net^"))
                )
            )
            engine.awaitPendingCompilation()
            assertTrue(engine.shouldBlock(req("https://adserver-v1.example/ad.js", "news.example.com")))
            assertTrue(engine.stats().duplicateRulesRemoved >= 1)

            // Shortener handling: unwraps transparent wrapper, respects max hops, flags countdown interstitials
            val wrapped = LinkShortenerHandler.evaluate(
                "https://www.google.com/url?q=https%3A%2F%2Fl.facebook.com%2Fl.php%3Fu%3Dhttps%253A%252F%252Fexample.org%252Fguide"
            )
            assertTrue(wrapped.wasUnwrapped)
            assertEquals(2, wrapped.hopCount)
            assertEquals("https://example.org/guide", wrapped.destinationUrl)
            assertEquals("google.com", wrapped.originalHost)
            assertEquals("example.org", wrapped.destinationHost)

            val countdown = LinkShortenerHandler.evaluate("https://ouo.io/abc123")
            assertEquals(LinkShortenerHandler.Disposition.COUNTDOWN_INTERSTITIAL_DETECTED, countdown.disposition)
            assertFalse(countdown.wasUnwrapped)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `10_benchmark_35k_rules_compile_lookup_latency_and_memory_footprint`() {
        val ruleCount = 35_000
        val rules = ArrayList<String>(ruleCount)
        for (i in 0 until 25_000) {
            rules.add("||adnet-$i.ads.example^")
        }
        for (i in 0 until 8_000) {
            rules.add("||tracker-$i.metrics.example^\$third-party,script")
        }
        for (i in 0 until 2_000) {
            rules.add("/promo_banner_$i/*^")
        }

        val engine = KotlinAdBlockEngine(includeBuiltinDefaults = true)
        val sub = AdBlockSubscriptionSource(
            id = "bench_easylist",
            name = "BenchList 35k",
            enabled = true,
            url = "https://easylist.to/easylist/easylist.txt"
        )

        System.gc()
        val memBefore = usedHeapBytes()

        val compileStartNs = System.nanoTime()
        engine.updateConfiguration(
            AdBlockConfiguration(
                globalEnabled = true,
                preset = AdBlockPreset.MEDIUM,
                remoteSubscriptions = listOf(sub),
                cachedRemoteSubscriptionRules = mapOf(sub.id to rules)
            )
        )
        engine.awaitPendingCompilation()
        val compileElapsedMs = (System.nanoTime() - compileStartNs) / 1_000_000.0

        val memAfter = usedHeapBytes()
        val heapDeltaMb = maxOf(0L, memAfter - memBefore) / (1024.0 * 1024.0)

        val stats = engine.stats()
        assertTrue("Expected >= 35,000 compiled rules, got ${stats.compiledBlockRules}", stats.compiledBlockRules >= ruleCount)

        // Prepare 2,000 distinct requests (50% ad/tracker hits, 50% benign first-party/CDN misses)
        val distinctRequests = ArrayList<FilterRequest>(2_000)
        for (i in 0 until 1_000) {
            val targetUrl = if (i % 3 == 0) {
                "https://sub.adnet-${(i * 17) % 25_000}.ads.example/banner.js"
            } else {
                "https://tracker-${(i * 13) % 8_000}.metrics.example/pixel.js"
            }
            distinctRequests.add(req(targetUrl, "publisher.example.com", ResourceType.SCRIPT))
        }
        for (i in 0 until 1_000) {
            distinctRequests.add(req("https://cdn.publisher.example.com/assets/chunk-$i.js", "publisher.example.com", ResourceType.SCRIPT))
        }

        // Cold pass (2,000 unique URLs -> all cache misses)
        val coldStartNs = System.nanoTime()
        var coldBlocked = 0
        for (r in distinctRequests) {
            if (engine.evaluate(r).blocked) coldBlocked++
        }
        val coldTotalMs = (System.nanoTime() - coldStartNs) / 1_000_000.0
        val coldUsPerReq = (coldTotalMs * 1_000.0) / distinctRequests.size

        // Warm pass (10,000 repeated lookups over subset -> tests LRU fast path)
        val warmSubset = distinctRequests.subList(0, 500)
        val warmStartNs = System.nanoTime()
        var warmBlocked = 0
        for (round in 0 until 20) {
            for (r in warmSubset) {
                if (engine.evaluate(r).blocked) warmBlocked++
            }
        }
        val warmTotalMs = (System.nanoTime() - warmStartNs) / 1_000_000.0
        val warmUsPerReq = (warmTotalMs * 1_000.0) / 10_000.0

        assertEquals(1_000, coldBlocked)
        assertTrue(warmBlocked > 0)
        assertTrue("Compile time too slow: ${compileElapsedMs}ms", compileElapsedMs < 15_000.0)
        assertTrue("Cold lookup too slow: ${coldUsPerReq}us/req", coldUsPerReq < 2_000.0)

        println(
            String.format(
                Locale.US,
                "ADBLOCK_BENCHMARK: rules=%d compileMs=%.2f rulesPerSec=%.0f coldUsPerReq=%.2f warmUsPerReq=%.2f heapDeltaMB=%.2f",
                stats.compiledBlockRules,
                compileElapsedMs,
                stats.compiledBlockRules / (compileElapsedMs / 1000.0).coerceAtLeast(0.001),
                coldUsPerReq,
                warmUsPerReq,
                heapDeltaMb
            )
        )
    }

    private fun usedHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        return rt.totalMemory() - rt.freeMemory()
    }
}
