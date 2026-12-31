package app.breeze.browser.webapp

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebAppSystemTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun parseManifestJson_extractsNameScopeThemeAndRanksBestIcon() {
        val manifest = """
            {
              "name": "Example News Full Name",
              "short_name": "ExNews",
              "start_url": "/app/?source=pwa",
              "scope": "/app/",
              "theme_color": "#0F172A",
              "background_color": "#ffffff",
              "icons": [
                { "src": "/tiny.png", "sizes": "32x32", "type": "image/png" },
                { "src": "/vector.svg", "sizes": "any", "type": "image/svg+xml" },
                { "src": "/icon-192.png", "sizes": "192x192", "type": "image/png", "purpose": "any maskable" },
                { "src": "/icon-512.png", "sizes": "512x512", "type": "image/png" }
              ]
            }
        """.trimIndent()

        val parsed = WebAppRules.parseManifestJson(
            manifestJson = manifest,
            manifestUrl = "https://news.example.com/manifest.webmanifest",
            pageUrl = "https://news.example.com/app/home",
            fallbackTitle = "Fallback Title",
            fallbackHost = "news.example.com"
        )
        assertNotNull(parsed)
        assertTrue(parsed!!.hasValidManifest)
        assertEquals("ExNews", parsed.preferredName)
        assertEquals("https://news.example.com/app/?source=pwa", parsed.startUrl)
        assertEquals("/app/", parsed.scope)
        assertEquals("#0F172A", parsed.themeColorHex)
        assertEquals("https://news.example.com/icon-192.png", parsed.icons.first().url)
        assertTrue(parsed.icons.last().url.endsWith("vector.svg") || parsed.icons.last().url.endsWith("tiny.png"))
    }

    @Test
    fun parseManifestJson_blocksCrossOriginStartUrlAndHandlesMalformedJson() {
        val evilManifest = """
            {
              "name": "Spoof",
              "start_url": "https://evil.example.net/phish",
              "scope": "https://evil.example.net/"
            }
        """.trimIndent()
        val parsed = WebAppRules.parseManifestJson(
            manifestJson = evilManifest,
            manifestUrl = "https://bank.example.com/manifest.json",
            pageUrl = "https://bank.example.com/login",
            fallbackTitle = "Bank",
            fallbackHost = "bank.example.com"
        )
        assertNotNull(parsed)
        assertEquals("https://bank.example.com/login", parsed!!.startUrl)
        assertEquals("", parsed.scope)
        assertNull(WebAppRules.parseManifestJson("<html>not json</html>", "https://a.test/m.json", "https://a.test/", "A", "a.test"))
    }

    @Test
    fun navigationScopeAndExternalSeparation_preventsSpoofingAndRespectsToggle() {
        val app = InstalledWebApp(
            id = "docs_1",
            url = "https://docs.example.com/guide/",
            startUrl = "https://docs.example.com/guide/",
            scope = "/guide/",
            originHost = "docs.example.com",
            name = "Docs",
            openExternalSeparately = true
        )
        assertTrue(app.isSameAppNavigation("https://docs.example.com/guide/getting-started"))
        assertTrue(app.isSameAppNavigation("https://www.docs.example.com/guide"))
        assertFalse(app.isSameAppNavigation("https://docs.example.com/blog/post"))
        assertFalse(app.isSameAppNavigation("https://docs.example.com.evil.com/guide/"))
        assertTrue(app.shouldOpenSeparately("https://other.example.org/page"))
        assertTrue(app.shouldOpenSeparately("https://docs.example.com/blog/post"))
        assertFalse(app.shouldOpenSeparately("https://docs.example.com/guide/intro"))
        assertFalse(app.shouldOpenSeparately("about:blank"))

        val disabled = app.copy(openExternalSeparately = false)
        assertFalse(disabled.shouldOpenSeparately("https://other.example.org/page"))
    }

    @Test
    fun effectiveNameAndIsolationProfileIds_areIndependentAcrossMultipleApps() {
        val appA = InstalledWebApp(
            id = WebAppRules.stableAppId("https://mail.example.com/"),
            url = "https://mail.example.com/",
            originHost = "mail.example.com",
            name = "Web Mail",
            detectedName = "Web Mail",
            customName = "Work Mail",
            isolatedData = true
        )
        val appB = InstalledWebApp(
            id = WebAppRules.stableAppId("https://chat.example.com/"),
            url = "https://chat.example.com/",
            originHost = "chat.example.com",
            name = "Chat",
            detectedName = "Chat",
            isolatedData = true
        )
        val appShared = appB.copy(id = "shared_app", isolatedData = false)

        assertEquals("Work Mail", appA.effectiveName)
        assertEquals("Chat", appB.effectiveName)
        assertNotEquals(appA.effectiveProfileId, appB.effectiveProfileId)
        assertTrue(appA.effectiveProfileId.startsWith(InstalledWebApp.ISOLATED_PROFILE_PREFIX))
        assertNotEquals("personal", appA.effectiveProfileId)
        assertEquals("personal", appShared.effectiveProfileId)
    }

    @Test
    fun webAppStore_persistsMultipleAppsCustomOverridesPermissionsAndIsolatedHistory() {
        val app1 = InstalledWebApp(
            id = "app_one",
            url = "https://one.example.com/",
            startUrl = "https://one.example.com/",
            scope = "/",
            originHost = "one.example.com",
            name = "One Custom",
            detectedName = "One Original",
            customName = "One Custom",
            customIconSelected = true,
            fullScreen = false,
            standalone = true,
            openExternalSeparately = true,
            isolatedData = true,
            perAppPermissions = mapOf("camera" to "ALLOW", "location" to "BLOCK"),
            installedAtMs = 1000L
        )
        val app2 = InstalledWebApp(
            id = "app_two",
            url = "https://two.example.com/",
            originHost = "two.example.com",
            name = "Two",
            isolatedData = false,
            standalone = false
        )
        WebAppStore.saveAll(context, listOf(app1, app2))
        WebAppStore.recordIsolatedHistory(context, app1.id, "One Page", "https://one.example.com/page")

        val reloaded = WebAppStore.loadAll(context)
        assertEquals(2, reloaded.size)
        val r1 = WebAppStore.getById(context, "app_one")!!
        assertEquals("One Custom", r1.effectiveName)
        assertEquals("One Original", r1.detectedName)
        assertTrue(r1.customIconSelected)
        assertFalse(r1.fullScreen)
        assertTrue(r1.standalone)
        assertTrue(r1.isolatedData)
        assertEquals("ALLOW", r1.perAppPermissions["camera"])
        assertEquals("BLOCK", r1.perAppPermissions["location"])
        assertEquals(1, WebAppStore.loadIsolatedHistory(context, app1.id).size)
        assertEquals(0, WebAppStore.loadIsolatedHistory(context, app2.id).size)

        // Deleting app1 leaves app2 untouched.
        WebAppStore.delete(context, app1.id)
        val remaining = WebAppStore.loadAll(context)
        assertEquals(1, remaining.size)
        assertEquals("app_two", remaining.first().id)
        assertTrue(WebAppStore.loadIsolatedHistory(context, app1.id).isEmpty())
    }

    @Test
    fun buildLaunchIntent_routesStandaloneToWebAppActivityAndNonStandaloneToMainActivity() {
        val standaloneApp = InstalledWebApp(
            id = "standalone_1",
            url = "https://a.example.com/",
            originHost = "a.example.com",
            name = "A",
            standalone = true
        )
        val browserHostedApp = standaloneApp.copy(id = "hosted_1", standalone = false)

        val standaloneIntent = WebAppAndroidManager.buildLaunchIntent(context, standaloneApp)
        assertEquals(WebAppActivity::class.java.name, standaloneIntent.component?.className)
        assertEquals("breeze-webapp://standalone_1", standaloneIntent.dataString)
        assertTrue((standaloneIntent.flags and Intent.FLAG_ACTIVITY_NEW_DOCUMENT) != 0)
        assertEquals("standalone_1", standaloneIntent.getStringExtra(WebAppAndroidManager.EXTRA_WEBAPP_ID))

        val hostedIntent = WebAppAndroidManager.buildLaunchIntent(context, browserHostedApp)
        assertEquals(MainActivity::class.java.name, hostedIntent.component?.className)
        assertEquals(WebAppAndroidManager.ACTION_LAUNCH_WEBAPP, hostedIntent.action)
        assertEquals("hosted_1", hostedIntent.getStringExtra(WebAppAndroidManager.EXTRA_WEBAPP_ID))
    }

    @Test
    fun extractAppIdFromDataUri_acceptsValidAndRejectsInvalid() {
        assertEquals("my_app_1234", WebAppRules.extractAppIdFromDataUri("breeze-webapp://my_app_1234"))
        assertNull(WebAppRules.extractAppIdFromDataUri("https://example.com/"))
        assertNull(WebAppRules.extractAppIdFromDataUri("breeze-webapp://../../etc/passwd"))
        assertNull(WebAppRules.extractAppIdFromDataUri("breeze-webapp://"))
    }
}
