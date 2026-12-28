package app.breeze.browser.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.BreezeWebViewFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UiThemeAndTranslateTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("breeze_browser_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun themeModeCyclesInExactFourModeOrderWithRequiredLabels() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.DARK.nextThemeMode())
        assertEquals(ThemeMode.AMOLED, ThemeMode.LIGHT.nextThemeMode())
        assertEquals(ThemeMode.SYSTEM, ThemeMode.AMOLED.nextThemeMode())
        assertEquals(ThemeMode.DARK, ThemeMode.SYSTEM.nextThemeMode())

        assertEquals("Dark Mode", ThemeMode.DARK.toastLabel)
        assertEquals("Light Mode", ThemeMode.LIGHT.toastLabel)
        assertEquals("AMOLED Mode", ThemeMode.AMOLED.toastLabel)
        assertEquals("System Default", ThemeMode.SYSTEM.toastLabel)

        assertEquals("Dark", ThemeMode.DARK.shortBadgeLabel)
        assertEquals("Light", ThemeMode.LIGHT.shortBadgeLabel)
        assertEquals("AMOLED", ThemeMode.AMOLED.shortBadgeLabel)
        assertEquals("System", ThemeMode.SYSTEM.shortBadgeLabel)

        val visited = generateSequence(ThemeMode.DARK) { it.nextThemeMode() }.take(4).toSet()
        assertEquals(ThemeMode.entries.toSet(), visited)
    }

    @Test
    fun browserStorePersistsAllFourThemeModesAndProfileWallpaper() {
        val store = BrowserStore(context)
        for (mode in listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.AMOLED, ThemeMode.SYSTEM)) {
            store.saveThemeMode(mode)
            assertEquals(mode, store.loadThemeMode())
        }

        val initialProfiles = store.loadProfiles()
        val updated = initialProfiles.mapIndexed { idx, profile ->
            if (idx == 0) profile.copy(wallpaperPath = "/data/user/0/app/files/wp.jpg", wallpaperPreset = "custom")
            else profile
        }
        store.saveProfiles(updated)

        val reloaded = store.loadProfiles().first()
        assertEquals("/data/user/0/app/files/wp.jpg", reloaded.wallpaperPath)
        assertEquals("custom", reloaded.wallpaperPreset)
    }

    @Test
    fun translateUrlRoundTripDetectsAndRestoresOriginalUrl() {
        val original = "https://example.com/articles/hello-world?page=2&lang=fr"
        val translated = BreezeWebViewFactory.buildTranslateUrl(original, "en")

        assertTrue(BreezeWebViewFactory.isTranslatedPageUrl(translated))
        assertEquals(original, BreezeWebViewFactory.extractOriginalUrlFromTranslate(translated))
    }

    @Test
    fun translateGoogProxyUrlDecodesHostAndStripsTrackingParams() {
        val proxyUrl = "https://my--cool-example-com.translate.goog/docs/guide?foo=bar&_x_tr_sl=auto&_x_tr_tl=en&_x_tr_hl=en#intro"
        assertTrue(BreezeWebViewFactory.isTranslatedPageUrl(proxyUrl))
        assertEquals(
            "https://my-cool.example.com/docs/guide?foo=bar#intro",
            BreezeWebViewFactory.extractOriginalUrlFromTranslate(proxyUrl)
        )
    }

    @Test
    fun nonTranslateUrlsReturnFalseAndNullOriginal() {
        assertFalse(BreezeWebViewFactory.isTranslatedPageUrl("https://www.reddit.com/r/android"))
        assertNull(BreezeWebViewFactory.extractOriginalUrlFromTranslate("https://www.reddit.com/r/android"))
        assertFalse(BreezeWebViewFactory.isTranslatedPageUrl("https://translate.google.com/?sl=auto&tl=en&text=hi"))
        assertFalse(BreezeWebViewFactory.isTranslatedPageUrl(""))
    }

    @Test
    fun translatePageIsGroupedAsToggleOptionInSideWindow() {
        assertTrue(SideWindowOption.TRANSLATE_PAGE.isToggleOption)
        val (toggles, actions) = SideWindowOption.entries.partition { it.isToggleOption }
        assertTrue(SideWindowOption.TRANSLATE_PAGE in toggles)
        assertFalse(SideWindowOption.TRANSLATE_PAGE in actions)
    }

    @Test
    fun themeSyncHelperSynchronizesLightDarkAndIncognitoChrome() {
        assertFalse(
            app.breeze.browser.ui.theme.ThemeSyncHelper.resolveEffectiveDarkTheme(
                baseIsDark = false,
                isIncognitoChromeActive = false
            )
        )
        assertTrue(
            app.breeze.browser.ui.theme.ThemeSyncHelper.resolveEffectiveDarkTheme(
                baseIsDark = true,
                isIncognitoChromeActive = false
            )
        )
        assertTrue(
            app.breeze.browser.ui.theme.ThemeSyncHelper.resolveEffectiveDarkTheme(
                baseIsDark = false,
                isIncognitoChromeActive = true
            )
        )
        assertTrue(
            app.breeze.browser.ui.theme.ThemeSyncHelper.resolveEffectiveDarkTheme(
                baseIsDark = true,
                isIncognitoChromeActive = true
            )
        )
    }
}

