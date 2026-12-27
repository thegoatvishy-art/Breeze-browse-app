package app.breeze.browser.ui.theme

import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTintMathTest {

    @Test
    fun zeroOrNegativeIntensityProducesZeroTint() {
        assertEquals(0f, ThemeTintMath.backgroundTintAlpha(0f, useDark = false, isAmoled = false), 0.0001f)
        assertEquals(0f, ThemeTintMath.backgroundTintAlpha(-0.5f, useDark = true, isAmoled = true), 0.0001f)
        assertEquals(0f, ThemeTintMath.surfaceTintAlpha(0f, useDark = true, isAmoled = false), 0.0001f)
    }

    @Test
    fun fullIntensityStaysSubtleAndBounded() {
        val lightBg = ThemeTintMath.backgroundTintAlpha(1f, useDark = false, isAmoled = false)
        val darkBg = ThemeTintMath.backgroundTintAlpha(1f, useDark = true, isAmoled = false)
        val amoledBg = ThemeTintMath.backgroundTintAlpha(1f, useDark = true, isAmoled = true)

        assertTrue(lightBg in 0.05f..0.12f)
        assertTrue(darkBg in 0.08f..0.16f)
        assertTrue(amoledBg in 0.05f..0.12f)
        assertTrue(amoledBg < darkBg)
    }

    @Test
    fun defaultIntensityProducesVisibleSubtleTint() {
        val light = ThemeTintMath.backgroundTintAlpha(ThemeTintMath.DEFAULT_INTENSITY, useDark = false, isAmoled = false)
        val dark = ThemeTintMath.backgroundTintAlpha(ThemeTintMath.DEFAULT_INTENSITY, useDark = true, isAmoled = false)
        assertTrue(light > 0.01f)
        assertTrue(dark > 0.01f)
    }

    @Test
    fun isSameSearchProviderGroupsBraveAliases() {
        assertTrue(UrlUtils.isSameSearchProvider(SearchEngine.BRAVE, SearchEngine.BRAVE_SEARCH))
        assertTrue(UrlUtils.isSameSearchProvider(SearchEngine.GOOGLE, SearchEngine.GOOGLE))
        assertFalse(UrlUtils.isSameSearchProvider(SearchEngine.GOOGLE, SearchEngine.BING))
    }

    @Test
    fun buildSearchUrlForEngineHandlesSpecialCharactersAndEmptyQuery() {
        val encoded = UrlUtils.buildSearchUrlForEngine("weather today & tomorrow", SearchEngine.GOOGLE)
        assertTrue(encoded.startsWith("https://www.google.com/search?q="))
        assertTrue(encoded.contains("weather"))
        assertEquals(SearchEngine.DUCKDUCKGO.homeUrl, UrlUtils.buildSearchUrlForEngine("   ", SearchEngine.DUCKDUCKGO))
    }
}
