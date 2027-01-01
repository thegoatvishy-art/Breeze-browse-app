package app.breeze.browser.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.BreezeWebViewFactory
import app.breeze.browser.browser.ProfileWebViewManager
import app.breeze.browser.browser.adblock.AdBlockSubscriptionSource
import app.breeze.browser.browser.adblock.FilterSubscriptionManager
import app.breeze.browser.browser.privacy.ClearDataSelection
import app.breeze.browser.browser.privacy.PrivacyPolicyEngine
import app.breeze.browser.browser.privacy.PrivacyPreset
import app.breeze.browser.browser.privacy.PrivacySettingsConfig
import app.breeze.browser.browser.privacy.ReferrerPolicyMode
import app.breeze.browser.browser.privacy.SiteSettingsManager
import app.breeze.browser.data.AppUpdater
import app.breeze.browser.data.FaviconLoader
import app.breeze.browser.data.GuestSessionManager
import app.breeze.browser.player.SubtitleEngine
import app.breeze.browser.webapp.InstalledWebApp
import app.breeze.browser.webapp.WebAppRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper
import java.io.File
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Phase2EnginePrivacyNetworkTest {

    // --- 1. Service Worker multi-tab & profile isolation ---

    @Test
    fun serviceWorkerRegistry_attributesByVerifiedHeaderAndBlocksCrossContextLeakage() {
        val reg = BreezeWebViewFactory.ServiceWorkerRequestRegistry

        assertEquals(
            "news.example.com",
            reg.extractVerifiedHost(mapOf("Referer" to "https://www.news.example.com/article/1"))
        )
        assertEquals(
            "app.example.org",
            reg.extractVerifiedHost(mapOf("Origin" to "https://app.example.org"))
        )
        assertEquals("", reg.extractVerifiedHost(emptyMap()))
        assertEquals("", reg.extractVerifiedHost(null))

        val newsTicks = AtomicInteger(0)
        val shopTicks = AtomicInteger(0)
        val newsEntry = BreezeWebViewFactory.ServiceWorkerRequestRegistry.Entry("personal", false, AtomicReference("news.example.com")) { newsTicks.incrementAndGet() }
        val shopEntry = BreezeWebViewFactory.ServiceWorkerRequestRegistry.Entry("personal", false, AtomicReference("shop.example.com")) { shopTicks.incrementAndGet() }

        // Independent multi-tab reporting
        reg.resolveMatchingCallbacks(listOf(newsEntry, shopEntry), "news.example.com").forEach { it() }
        assertEquals(1, newsTicks.get())
        assertEquals(0, shopTicks.get())

        reg.resolveMatchingCallbacks(listOf(newsEntry, shopEntry), "shop.example.com").forEach { it() }
        assertEquals(1, newsTicks.get())
        assertEquals(1, shopTicks.get())

        // No fallback when documentHost is blank or unmatched
        assertTrue(reg.resolveMatchingCallbacks(listOf(newsEntry, shopEntry), "").isEmpty())
        assertTrue(reg.resolveMatchingCallbacks(listOf(newsEntry, shopEntry), "other.example.net").isEmpty())

        // Conflicting contexts (Normal vs Incognito on the exact same host) do NOT cross-report
        val incogTicks = AtomicInteger(0)
        val incogNewsEntry = BreezeWebViewFactory.ServiceWorkerRequestRegistry.Entry("personal", true, AtomicReference("news.example.com")) { incogTicks.incrementAndGet() }
        val ambiguous = reg.resolveMatchingCallbacks(listOf(newsEntry, incogNewsEntry), "news.example.com")
        assertTrue(ambiguous.isEmpty())

        // Conflicting profiles (Personal vs Work on the exact same host) do NOT cross-report
        val workNewsEntry = BreezeWebViewFactory.ServiceWorkerRequestRegistry.Entry("work", false, AtomicReference("news.example.com")) { incogTicks.incrementAndGet() }
        assertTrue(reg.resolveMatchingCallbacks(listOf(newsEntry, workNewsEntry), "news.example.com").isEmpty())
    }

    // --- 2. Privacy headers & strictness-aware document-start referrer policy ---

    @Test
    fun privacyPolicyEngine_emitsSignalsOnlyForWebSchemesAndPreservesStricterReferrer() {
        val strictEngine = PrivacyPolicyEngine(PrivacySettingsConfig().withPreset(PrivacyPreset.STRICT))

        val httpsHeaders = strictEngine.buildNavigationHeadersForUrl("https://example.com/page", isIncognito = false)
        assertEquals("1", httpsHeaders["DNT"])
        assertEquals("1", httpsHeaders["Sec-GPC"])

        val httpHeaders = strictEngine.buildNavigationHeadersForUrl("http://example.com/page", isIncognito = false)
        assertEquals("1", httpHeaders["DNT"])
        assertEquals("1", httpHeaders["Sec-GPC"])

        assertTrue(strictEngine.buildNavigationHeadersForUrl("about:blank", false).isEmpty())
        assertTrue(strictEngine.buildNavigationHeadersForUrl("javascript:alert(1)", false).isEmpty())
        assertTrue(strictEngine.buildNavigationHeadersForUrl("file:///sdcard/test.html", false).isEmpty())

        // Strictness ordering ensures user policy never weakens a stricter site meta referrer
        assertTrue(strictEngine.referrerStrictnessRank("no-referrer") > strictEngine.referrerStrictnessRank("same-origin"))
        assertTrue(strictEngine.referrerStrictnessRank("same-origin") > strictEngine.referrerStrictnessRank("strict-origin"))
        assertTrue(
            strictEngine.referrerStrictnessRank("strict-origin") >
                strictEngine.referrerStrictnessRank("strict-origin-when-cross-origin")
        )
        assertTrue(
            strictEngine.referrerStrictnessRank("strict-origin-when-cross-origin") >
                strictEngine.referrerStrictnessRank("no-referrer-when-downgrade")
        )

        val docStartJs = strictEngine.buildDocumentStartReferrerJs(ReferrerPolicyMode.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)
        assertTrue(docStartJs.contains("__breezeReferrerPolicyValue"))
        assertTrue(docStartJs.contains("strictestExistingRank >= desiredRank"))
        assertTrue(docStartJs.contains("DOMContentLoaded"))
    }

    // --- 3. Filter subscription HTTPS enforcement, redirects & validation ---

    @Test
    fun filterSubscriptions_requireHttpsRejectDowngradesAndValidateContent() {
        // Every built-in filter list must be valid HTTPS
        val builtIns = FilterSubscriptionManager.defaultBuiltInSubscriptions()
        assertTrue(builtIns.isNotEmpty())
        assertTrue(builtIns.all { FilterSubscriptionManager.isValidSubscriptionUrl(it.url) })

        assertFalse(FilterSubscriptionManager.isValidSubscriptionUrl("http://easylist.to/easylist/easylist.txt"))
        assertFalse(FilterSubscriptionManager.isValidSubscriptionUrl("ftp://example.com/list.txt"))
        assertFalse(FilterSubscriptionManager.isValidSubscriptionUrl("https://user:pass@example.com/list.txt"))
        assertFalse(FilterSubscriptionManager.isValidSubscriptionUrl("https://example.com/list.txt\r\nX-Bad: 1"))
        assertTrue(FilterSubscriptionManager.isValidSubscriptionUrl("https://example.com/list.txt"))

        // Redirect validation allows HTTPS->HTTPS and blocks HTTPS->HTTP downgrade or malformed Location
        assertEquals(
            "https://cdn.example.org/rules.txt",
            FilterSubscriptionManager.resolveAndValidateRedirect(
                "https://example.com/list.txt",
                "https://cdn.example.org/rules.txt"
            )
        )
        var downgradeRejected = false
        try {
            FilterSubscriptionManager.resolveAndValidateRedirect(
                "https://example.com/list.txt",
                "http://cdn.example.org/rules.txt"
            )
        } catch (_: SecurityException) {
            downgradeRejected = true
        }
        assertTrue(downgradeRejected)

        var badLocRejected = false
        try {
            FilterSubscriptionManager.resolveAndValidateRedirect("https://example.com/list.txt", "  ")
        } catch (_: IllegalStateException) {
            badLocRejected = true
        }
        assertTrue(badLocRejected)

        // Content validation rejects binary null bytes and oversized lists safely
        assertTrue(
            FilterSubscriptionManager.validateAndNormalizeFilterText("||ads.example^\u0000")
                is FilterSubscriptionManager.ValidationResult.Invalid
        )
        val oversized = "a".repeat(FilterSubscriptionManager.MAX_SUBSCRIPTION_BYTES + 16)
        assertTrue(
            FilterSubscriptionManager.validateAndNormalizeFilterText(oversized)
                is FilterSubscriptionManager.ValidationResult.Invalid
        )

        // Existing HTTP custom subscription is preserved in cache but rejected on update
        val tempDir = createTempDirectory("breeze_sub_https_test").toFile()
        try {
            val cache = FilterSubscriptionManager.SnapshotFileCache(tempDir)
            cache.saveSnapshot("user_http", listOf("||old-ad.example^"))
            val outcome = FilterSubscriptionManager.updateSubscription(
                subscription = AdBlockSubscriptionSource(
                    id = "user_http",
                    name = "Old HTTP List",
                    enabled = true,
                    url = "http://insecure.example/list.txt",
                    isBuiltIn = false
                ),
                cache = cache
            )
            assertFalse(outcome.updated)
            assertTrue(outcome.error?.contains("HTTPS", ignoreCase = true) == true)
            assertEquals(listOf("||old-ad.example^"), outcome.cachedRules)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // --- 4. PWA origin, scope, manifest, and launch intent validation ---

    @Test
    fun pwaRules_enforceExactOriginScopeAndRejectSpoofedLaunchUrls() {
        val app = InstalledWebApp(
            id = "docs_1234abcd",
            url = "https://example.com/app/",
            startUrl = "https://example.com/app/home",
            scope = "/app/",
            originHost = "example.com",
            name = "Example App"
        )

        assertTrue(app.isSameAppNavigation("https://example.com/app/settings"))
        assertTrue(app.isSameAppNavigation("https://example.com:443/app/home"))
        // Reject scheme downgrade, port mismatch, foreign host, and scope traversal
        assertFalse(app.isSameAppNavigation("http://example.com/app/home"))
        assertFalse(app.isSameAppNavigation("https://example.com:8443/app/home"))
        assertFalse(app.isSameAppNavigation("https://evil.example/app/home"))
        assertFalse(app.isSameAppNavigation("https://example.com/other/page"))
        assertFalse(app.isSameAppNavigation("https://example.com/app/../admin"))

        // Safe launch URL override falls back to startUrl when attacker supplies untrusted URL
        assertEquals(
            "https://example.com/app/inbox",
            WebAppRules.resolveSafeLaunchUrl(app, "https://example.com/app/inbox")
        )
        assertEquals(
            app.startUrl,
            WebAppRules.resolveSafeLaunchUrl(app, "https://phish.example/login")
        )
        assertEquals(
            app.startUrl,
            WebAppRules.resolveSafeLaunchUrl(app, "http://example.com/app/home")
        )
        assertEquals(
            app.startUrl,
            WebAppRules.resolveSafeLaunchUrl(app, "https://user:pass@example.com/app/home")
        )

        // App ID validation
        assertTrue(WebAppRules.isValidAppId("docs_1234abcd"))
        assertFalse(WebAppRules.isValidAppId("../etc/passwd"))
        assertFalse(WebAppRules.isValidAppId(""))
        assertFalse(WebAppRules.isValidAppId("a".repeat(80)))

        // Manifest start_url cannot downgrade scheme or switch port
        val downgradedManifest = """
            {"name":"Spoof","start_url":"http://example.com/app/home","scope":"/app/"}
        """.trimIndent()
        val parsed = WebAppRules.parseManifestJson(
            manifestJson = downgradedManifest,
            manifestUrl = "https://example.com/manifest.json",
            pageUrl = "https://example.com/app/home",
            fallbackTitle = "Example",
            fallbackHost = "example.com"
        )
        assertNotNull(parsed)
        assertEquals("https://example.com/app/home", parsed!!.startUrl)

        val portSwitchManifest = """
            {"name":"Port","start_url":"https://example.com:8443/app/","scope":"https://example.com:8443/app/"}
        """.trimIndent()
        val parsedPort = WebAppRules.parseManifestJson(
            manifestJson = portSwitchManifest,
            manifestUrl = "https://example.com/manifest.json",
            pageUrl = "https://example.com/app/",
            fallbackTitle = "Example",
            fallbackHost = "example.com"
        )
        assertNotNull(parsedPort)
        assertEquals("https://example.com/app/", parsedPort!!.startUrl)
        assertEquals("", parsedPort.scope)
    }

    // --- 5. Data cleanup scoping & preserving unrelated app/profile data ---

    @Test
    fun clearBrowsingData_preservesSharedAppCachesAndSkipsNormalWipeInIncognito() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updatesFile = File(context.cacheDir, "updates/pending.apk").apply {
            parentFile?.mkdirs()
            writeText("apk")
        }
        val sfxFile = File(context.cacheDir, "breeze_sfx/tap.wav").apply {
            parentFile?.mkdirs()
            writeText("wav")
        }
        val subFile = File(context.cacheDir, "breeze_subtitles/en.srt").apply {
            parentFile?.mkdirs()
            writeText("srt")
        }
        val faviconFile = File(context.cacheDir, "favicons/site.png").apply {
            parentFile?.mkdirs()
            writeText("png")
        }

        // Incognito clear must NOT wipe normal history, permissions, updates, sfx, subtitles, or favicons
        var historyCleared = false
        var permsCleared = false
        SiteSettingsManager.clearBrowsingDataAsync(
            context = context,
            activeWebView = null,
            profileId = "personal",
            selection = ClearDataSelection(history = true, cache = true, cookies = false, storage = false, permissions = true),
            onClearHistory = { historyCleared = true },
            onClearPermissions = { permsCleared = true },
            onComplete = {},
            isIncognito = true
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(historyCleared)
        assertFalse(permsCleared)
        assertTrue(updatesFile.exists())
        assertTrue(sfxFile.exists())
        assertTrue(subFile.exists())
        assertTrue(faviconFile.exists())

        // Normal default-profile cache clear removes favicons while preserving updates, sfx, and subtitles
        SiteSettingsManager.clearBrowsingDataAsync(
            context = context,
            activeWebView = null,
            profileId = "personal",
            selection = ClearDataSelection(history = false, cache = true, cookies = false, storage = false, permissions = false),
            onClearHistory = {},
            onClearPermissions = {},
            onComplete = {},
            isIncognito = false
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(updatesFile.exists())
        assertTrue(sfxFile.exists())
        assertTrue(subFile.exists())
        assertFalse(faviconFile.exists())
    }

    @Test
    fun guestCleanupAndLegacyCookieSwap_neverTouchNormalData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val normalMarker = File(context.filesDir, "normal_profile_marker.txt").apply {
            writeText("keep-me")
        }
        val handle = GuestSessionManager.startSession(context)
        val guestData = File(handle.directory, "temp.txt").apply { writeText("guest-only") }
        assertTrue(guestData.exists())

        // Legacy fallback cookie swap must refuse ephemeral profiles without writing prefs
        ProfileWebViewManager.swapFallbackCookiesIfNeeded(
            context,
            fromProfileId = ProfileWebViewManager.GUEST_PROFILE_ID,
            toProfileId = "personal",
            knownHosts = setOf("example.com")
        )
        ProfileWebViewManager.swapFallbackCookiesIfNeeded(
            context,
            fromProfileId = ProfileWebViewManager.PRIVATE_PROFILE_ID,
            toProfileId = "personal",
            knownHosts = setOf("example.com")
        )
        val fallbackPrefs = context.getSharedPreferences("breeze_profile_cookies_fallback", Context.MODE_PRIVATE)
        assertFalse(fallbackPrefs.contains("cookies_${ProfileWebViewManager.GUEST_PROFILE_ID}"))
        assertFalse(fallbackPrefs.contains("cookies_${ProfileWebViewManager.PRIVATE_PROFILE_ID}"))

        assertTrue(GuestSessionManager.endSession(context, handle))
        assertFalse(handle.directory.exists())
        assertTrue(normalMarker.exists())
        normalMarker.delete()
    }

    // --- 6. Network handling & redirect credential safety ---

    @Test
    fun networkRedirects_blockHttpsDowngradesAndStripCrossOriginCredentials() {
        // Favicon loader preserves intentional HTTP websites & HTTPS upgrades, blocks HTTPS->HTTP downgrade
        assertTrue(FaviconLoader.isSafeRedirect("http://legacy.example/icon.ico", "http://legacy.example/new.ico"))
        assertTrue(FaviconLoader.isSafeRedirect("http://legacy.example/icon.ico", "https://legacy.example/icon.ico"))
        assertFalse(FaviconLoader.isSafeRedirect("https://secure.example/icon.ico", "http://secure.example/icon.ico"))
        assertFalse(FaviconLoader.isSafeRedirect("https://secure.example/icon.ico", "file:///etc/passwd"))

        // App updater remains strictly HTTPS-only on trusted hosts
        assertTrue(AppUpdater.isTrustedUpdateUrl("https://api.github.com/repos/example/breeze/releases/latest"))
        assertFalse(AppUpdater.isTrustedUpdateUrl("http://api.github.com/repos/example/breeze/releases/latest"))
        assertFalse(AppUpdater.isTrustedUpdateUrl("https://evil.example/update.apk"))

        // Subtitle fetch strips Cookie, Authorization, and Proxy-Authorization on cross-port (cross-origin) redirect
        val capturedCookie = AtomicReference<String?>(null)
        val capturedAuth = AtomicReference<String?>(null)
        val capturedProxyAuth = AtomicReference<String?>(null)

        val targetServer = ServerSocket(0)
        val sourceServer = ServerSocket(0)

        val targetThread = thread(start = true) {
            targetServer.use { srv ->
                srv.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader(StandardCharsets.UTF_8)
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val lower = line.lowercase()
                        when {
                            lower.startsWith("cookie:") -> capturedCookie.set(line.substringAfter(':').trim())
                            lower.startsWith("authorization:") -> capturedAuth.set(line.substringAfter(':').trim())
                            lower.startsWith("proxy-authorization:") -> capturedProxyAuth.set(line.substringAfter(':').trim())
                        }
                    }
                    val vtt = "WEBVTT\n\n00:00:00.000 --> 00:00:02.000\nHello\n"
                    val bytes = vtt.toByteArray(StandardCharsets.UTF_8)
                    val out = sock.getOutputStream()
                    out.write(
                        ("HTTP/1.1 200 OK\r\nContent-Type: text/vtt; charset=utf-8\r\n" +
                            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n")
                            .toByteArray(StandardCharsets.UTF_8)
                    )
                    out.write(bytes)
                    out.flush()
                }
            }
        }

        val sourceThread = thread(start = true) {
            sourceServer.use { srv ->
                srv.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader(StandardCharsets.UTF_8)
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val loc = "http://127.0.0.1:${targetServer.localPort}/sub.vtt"
                    val out = sock.getOutputStream()
                    out.write(
                        "HTTP/1.1 302 Found\r\nLocation: $loc\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            .toByteArray(StandardCharsets.UTF_8)
                    )
                    out.flush()
                }
            }
        }

        val res = SubtitleEngine.fetchRemoteSubtitlePayload(
            url = "http://127.0.0.1:${sourceServer.localPort}/start.vtt",
            headers = mapOf(
                "Cookie" to "sid=SECRET",
                "Authorization" to "Bearer SECRET_TOKEN",
                "Proxy-Authorization" to "Basic SECRET_PROXY"
            )
        )
        targetThread.join(3000)
        sourceThread.join(3000)
        assertTrue(res.isSuccess)
        assertNull("Cookie must not cross origin port boundary", capturedCookie.get())
        assertNull("Authorization must not cross origin port boundary", capturedAuth.get())
        assertNull("Proxy-Authorization must not cross origin port boundary", capturedProxyAuth.get())
    }
}
