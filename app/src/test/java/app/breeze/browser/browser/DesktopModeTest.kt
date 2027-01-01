package app.breeze.browser.browser

import app.breeze.browser.data.SideWindowOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopModeTest {

    @Test
    fun desktopModeMenuOptionUsesDesktopModeLabelOnly() {
        assertEquals("Desktop Mode", SideWindowOption.DESKTOP_MODE.label)
        assertFalse(SideWindowOption.DESKTOP_MODE.label.contains("mobile", ignoreCase = true))
        assertTrue(SideWindowOption.DESKTOP_MODE.isToggleOption)
    }

    @Test
    fun buildDesktopUserAgentMatchesInstalledChromiumMajorVersion() {
        val mobileUa134 =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/134.0.6998.108 Mobile Safari/537.36"
        val desktopUa134 = BreezeWebViewFactory.buildDesktopUserAgent(mobileUa134)

        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
            desktopUa134
        )
        assertFalse(desktopUa134.contains("Android"))
        assertFalse(desktopUa134.contains("Mobile"))

        val mobileUa128 =
            "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.6613.99 Mobile Safari/537.36"
        assertTrue(BreezeWebViewFactory.buildDesktopUserAgent(mobileUa128).contains("Chrome/128.0.0.0"))
    }

    @Test
    fun buildDesktopUserAgentFallsBackWhenChromeVersionMissing() {
        val expected =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        assertEquals(expected, BreezeWebViewFactory.buildDesktopUserAgent(""))
        assertEquals(expected, BreezeWebViewFactory.buildDesktopUserAgent("CustomBrowser/1.0"))
    }

    @Test
    fun desktopViewportScriptEnforcesDesktopWidthAndGuardsMutationLoops() {
        val js = BreezeWebViewFactory.DESKTOP_VIEWPORT_JS
        assertTrue(js.contains("width=1280, user-scalable=yes"))
        assertTrue(js.contains("window.__breezeDesktopModeActive = true"))
        assertTrue(js.contains("data-breeze-orig-viewport"))
        assertTrue(js.contains("cur !== DESKTOP_CONTENT"))
        assertTrue(js.contains("MutationObserver"))
        assertTrue(js.contains("DOMContentLoaded"))
    }
}
