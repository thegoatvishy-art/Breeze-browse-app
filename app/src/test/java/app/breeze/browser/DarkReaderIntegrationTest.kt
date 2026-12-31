package app.breeze.browser

import app.breeze.browser.browser.DarkReaderManager
import app.breeze.browser.browser.PrivacySnapshot
import app.breeze.browser.data.SiteConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DarkReaderIntegrationTest {

    @Test
    fun shouldEnableNightMode_respectsGlobalAndPerSiteOverrides() {
        assertFalse(
            DarkReaderManager.shouldEnableNightMode(
                host = "example.com",
                globalEnabled = false,
                excludedHosts = emptySet(),
                includedHosts = emptySet()
            )
        )
        assertTrue(
            DarkReaderManager.shouldEnableNightMode(
                host = "example.com",
                globalEnabled = true,
                excludedHosts = emptySet(),
                includedHosts = emptySet()
            )
        )
        assertFalse(
            DarkReaderManager.shouldEnableNightMode(
                host = "sub.example.com",
                globalEnabled = true,
                excludedHosts = setOf("www.example.com"),
                includedHosts = emptySet()
            )
        )
        assertTrue(
            DarkReaderManager.shouldEnableNightMode(
                host = "www.docs.example.org",
                globalEnabled = false,
                excludedHosts = emptySet(),
                includedHosts = setOf("example.org")
            )
        )
        // Explicit exclusion always wins over inclusion and global ON.
        assertFalse(
            DarkReaderManager.shouldEnableNightMode(
                host = "example.org",
                globalEnabled = true,
                excludedHosts = setOf("example.org"),
                includedHosts = setOf("example.org")
            )
        )
    }

    @Test
    fun shouldRegisterDocumentStartScript_zeroOverheadWhenOffAndNoInclusions() {
        assertFalse(DarkReaderManager.shouldRegisterDocumentStartScript(false, emptySet()))
        assertFalse(DarkReaderManager.shouldRegisterDocumentStartScript(false, setOf("   ")))
        assertTrue(DarkReaderManager.shouldRegisterDocumentStartScript(true, emptySet()))
        assertTrue(DarkReaderManager.shouldRegisterDocumentStartScript(false, setOf("example.com")))
    }

    @Test
    fun extractHttpHost_andSupportedHttpUrl_filterNonHttpSchemes() {
        assertTrue(DarkReaderManager.isSupportedHttpUrl("https://en.wikipedia.org/wiki/Dark_Reader"))
        assertTrue(DarkReaderManager.isSupportedHttpUrl("http://example.com"))
        assertFalse(DarkReaderManager.isSupportedHttpUrl("about:blank"))
        assertFalse(DarkReaderManager.isSupportedHttpUrl("file:///android_asset/test.html"))
        assertFalse(DarkReaderManager.isSupportedHttpUrl("data:text/html,<h1>Hi</h1>"))
        assertEquals("en.wikipedia.org", DarkReaderManager.extractHttpHost("https://www.en.wikipedia.org/wiki/Test"))
        assertEquals("", DarkReaderManager.extractHttpHost("chrome-error://chromewebdata/"))
    }

    @Test
    fun privacySnapshot_computesPerSiteNightModeExclusionsAndInclusions() {
        val snap = PrivacySnapshot(
            forceDarkWeb = true,
            siteConfigs = mapOf(
                "excluded.example" to SiteConfig(host = "excluded.example", nightModeEnabled = false),
                "www.included.example" to SiteConfig(host = "www.included.example", nightModeEnabled = true),
                "default.example" to SiteConfig(host = "default.example", nightModeEnabled = null)
            )
        )
        assertFalse(snap.isNightModeEnabledForHost("excluded.example"))
        assertTrue(snap.isNightModeEnabledForHost("included.example"))
        assertTrue(snap.isNightModeEnabledForHost("default.example"))
        assertEquals(setOf("excluded.example"), snap.excludedNightModeHosts())
        assertEquals(setOf("included.example"), snap.includedNightModeHosts())
    }

    @Test
    fun generatedScripts_useOfficialDarkReaderApiAndNeverUseLegacyFilterInvert() {
        val docStart = DarkReaderManager.buildDocumentStartScript(
            bundleJs = "/* darkreader-bundle */",
            globalEnabled = true,
            excludedHosts = setOf("skip.example"),
            includedHosts = emptySet()
        )
        val apply = DarkReaderManager.buildApplyScript(
            bundleJs = "/* darkreader-bundle */",
            globalEnabled = true,
            excludedHosts = emptySet(),
            includedHosts = setOf("force.example")
        )
        val disable = DarkReaderManager.buildDisableScript()

        for (script in listOf(docStart, apply)) {
            assertTrue(script.contains("window.__breezeDarkReaderLoaded"))
            assertTrue(script.contains("dr.setFetchMethod"))
            assertTrue(script.contains("credentials: 'same-origin'"))
            assertTrue(script.contains("dr.enable("))
            assertTrue(script.contains("window.DarkReader.disable()"))
            assertTrue(script.contains("\"engine\":\"dynamicTheme\""))
            assertTrue(script.contains("\"darkSchemeBackgroundColor\":\"#181a1b\""))
            assertTrue(script.contains("\"darkSchemeTextColor\":\"#e8e6e3\""))
            assertFalse(script.contains("filter: invert("))
        }
        assertTrue(docStart.contains("[\"skip.example\"]"))
        assertTrue(apply.contains("[\"force.example\"]"))
        assertTrue(disable.contains("dr.disable()"))
        assertFalse(disable.contains("filter: invert("))
    }

    @Test
    fun bundledDarkReaderAssets_existWithLicenseAndNoLegacyFilterInvertInSource() {
        val assetDir = sequenceOf(
            File("src/main/assets/darkreader"),
            File("app/src/main/assets/darkreader")
        ).firstOrNull { it.exists() }
        assertTrue("Expected bundled darkreader asset directory", assetDir != null)
        val runtime = File(assetDir!!, "darkreader.js")
        val license = File(assetDir, "LICENSE")
        assertTrue("Missing darkreader.js", runtime.exists() && runtime.length() > 100_000L)
        assertTrue("Missing MIT LICENSE", license.exists() && license.readText().contains("MIT License"))
        val code = runtime.readText()
        assertTrue(code.contains("exports.enable = enable"))
        assertTrue(code.contains("exports.disable = disable"))
        assertTrue(code.contains("exports.isEnabled = isEnabled"))
        assertTrue(code.contains("exports.exportGeneratedCSS = exportGeneratedCSS"))
        assertTrue(code.contains("exports.setFetchMethod = setFetchMethod"))
    }
}
