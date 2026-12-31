package app.breeze.browser.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.privacy.PrivacySubSection
import app.breeze.browser.ui.panels.SettingsSearchIndex
import app.breeze.browser.ui.theme.ColorPaletteEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserEnhancementsTest {

    private lateinit var context: Context
    private lateinit var store: BrowserStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = BrowserStore(context)
    }

    // --- Colour Palette & HSV Engine Tests ---

    @Test
    fun colorPaletteHasExactlyFivePredefinedAndOneCustom() {
        val entries = MaterialColorPalette.entries
        assertEquals(6, entries.size)
        val predefined = entries.filter { it != MaterialColorPalette.CUSTOM }
        assertEquals(5, predefined.size)
        assertTrue(entries.contains(MaterialColorPalette.CUSTOM))
    }

    @Test
    fun legacyVioletPaletteMapsSafelyToLavender() {
        val prefs = context.getSharedPreferences("breeze_browser_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("color_palette", "VIOLET").commit()
        assertEquals(MaterialColorPalette.LAVENDER, store.loadColorPalette())
    }

    @Test
    fun customAccentSeedPersistsAcrossReload() {
        val seed = 0xFF1E88E5L
        store.saveColorPalette(MaterialColorPalette.CUSTOM)
        store.saveCustomAccentSeed(seed)

        val reloaded = BrowserStore(context)
        assertEquals(MaterialColorPalette.CUSTOM, reloaded.loadColorPalette())
        assertEquals(seed, reloaded.loadCustomAccentSeed())
    }

    @Test
    fun hsvToArgbAndBackRoundTripAccurate() {
        val samples = listOf(0xFF4B63B8L, 0xFFE53935L, 0xFF00A86BL, 0xFFFF9800L, 0xFF6750A4L)
        for (argb in samples) {
            val hsv = ColorPaletteEngine.argbToHsv(argb)
            val rebuilt = ColorPaletteEngine.hsvToArgb(hsv.hue, hsv.saturation, hsv.value)
            val origR = (argb shr 16) and 0xFF
            val origG = (argb shr 8) and 0xFF
            val origB = argb and 0xFF
            val newR = (rebuilt shr 16) and 0xFF
            val newG = (rebuilt shr 8) and 0xFF
            val newB = rebuilt and 0xFF
            assertTrue("R drift too high for ${ColorPaletteEngine.argbToHex(argb)}", kotlin.math.abs(origR - newR) <= 2)
            assertTrue("G drift too high for ${ColorPaletteEngine.argbToHex(argb)}", kotlin.math.abs(origG - newG) <= 2)
            assertTrue("B drift too high for ${ColorPaletteEngine.argbToHex(argb)}", kotlin.math.abs(origB - newB) <= 2)
        }
    }

    @Test
    fun hexParsingValidatesStrictFormat() {
        assertEquals(0xFF4B63B8L, ColorPaletteEngine.parseHexToArgb("#4b63b8"))
        assertEquals(0xFF4B63B8L, ColorPaletteEngine.parseHexToArgb("4B63B8"))
        assertEquals("#4B63B8", ColorPaletteEngine.argbToHex(0xFF4B63B8L))
        assertNull(ColorPaletteEngine.parseHexToArgb("#12345"))
        assertNull(ColorPaletteEngine.parseHexToArgb("#GGGGGG"))
        assertNull(ColorPaletteEngine.parseHexToArgb(""))
        assertTrue(ColorPaletteEngine.isValidHex("#00FF88"))
        assertFalse(ColorPaletteEngine.isValidHex("not-a-color"))
    }

    @Test
    fun generatedTonalSchemesMaintainReadableContrast() {
        val seeds = listOf(0xFF6750A4L, 0xFF0061A4L, 0xFFFFEB3BL, 0xFF000000L, 0xFFFFFFFFL)
        for (seed in seeds) {
            val light = ColorPaletteEngine.generateScheme(seed, useDark = false)
            val dark = ColorPaletteEngine.generateScheme(seed, useDark = true)
            val amoled = ColorPaletteEngine.generateScheme(seed, useDark = true, usePureAmoled = true)

            assertTrue(ColorPaletteEngine.contrastRatio(light.primary, light.onPrimary) >= 4.5)
            assertTrue(ColorPaletteEngine.contrastRatio(light.primaryContainer, light.onPrimaryContainer) >= 4.5)
            assertTrue(ColorPaletteEngine.contrastRatio(dark.primary, dark.onPrimary) >= 4.5)
            assertTrue(ColorPaletteEngine.contrastRatio(dark.primaryContainer, dark.onPrimaryContainer) >= 4.5)
            assertEquals(0xFF000000L, amoled.background)
            assertEquals(0xFF000000L, amoled.surface)
        }
    }

    // --- Tab Lock & Persistence Tests ---

    @Test
    fun tabLockStatePersistsAcrossSaveAndLoad() {
        val t1 = BrowserTab(id = 1L, title = "Docs", url = "https://example.com/docs", isLocked = true)
        val t2 = BrowserTab(id = 2L, title = "News", url = "https://example.com/news", isLocked = false)
        store.saveOpenTabs(listOf(t1, t2), activeTabId = 1L)

        val loaded = BrowserStore(context).loadOpenTabs()
        assertEquals(2, loaded.size)
        assertTrue(loaded.first { it.id == 1L }.isLocked)
        assertFalse(loaded.first { it.id == 2L }.isLocked)
    }

    @Test
    fun lockedTabCannotBeClosedIndividuallyOrByClearAll() {
        val tabs = listOf(
            BrowserTab(id = 10L, title = "Locked", url = "https://a.example", isLocked = true),
            BrowserTab(id = 20L, title = "Open A", url = "https://b.example", isLocked = false),
            BrowserTab(id = 30L, title = "Open B", url = "https://c.example", isLocked = false)
        )

        val singleBlocked = TabLockPolicy.closeSingle(tabs, activeTabId = 10L, tabId = 10L)
        assertTrue(singleBlocked.blockedByLock)
        assertEquals(3, singleBlocked.remainingTabs.size)
        assertTrue(singleBlocked.closedTabIds.isEmpty())

        val clearResult = TabLockPolicy.clearAllUnlocked(tabs, activeTabId = 20L)
        assertFalse(clearResult.blockedByLock)
        assertEquals(listOf(10L), clearResult.remainingTabs.map { it.id })
        assertEquals(listOf(20L, 30L), clearResult.closedTabIds)
        assertEquals(10L, clearResult.nextActiveTabId)

        val unlocked = TabLockPolicy.toggleLock(clearResult.remainingTabs, 10L)
        assertFalse(unlocked.first().isLocked)
        val nowClosable = TabLockPolicy.closeSingle(unlocked, activeTabId = 10L, tabId = 10L)
        assertFalse(nowClosable.blockedByLock)
        assertTrue(nowClosable.remainingTabs.isEmpty())
    }

    @Test
    fun clearAllWhenAllTabsLockedReportsBlocked() {
        val tabs = listOf(
            BrowserTab(id = 1L, title = "Pinned 1", url = "https://a.example", isLocked = true),
            BrowserTab(id = 2L, title = "Pinned 2", url = "https://b.example", isLocked = true)
        )
        val res = TabLockPolicy.clearAllUnlocked(tabs, activeTabId = 1L)
        assertTrue(res.blockedByLock)
        assertEquals(2, res.remainingTabs.size)
        assertTrue(res.closedTabIds.isEmpty())
    }

    // --- Settings Search Index Tests ---

    @Test
    fun settingsSearchMatchesDarkThemeTabsAndSynonymsWithoutDuplicates() {
        val darkResults = SettingsSearchIndex.search("Dark")
        assertTrue("Expected results for 'Dark'", darkResults.isNotEmpty())
        assertTrue(darkResults.any { it.id == "gen_theme_mode" })
        val darkWebEntry = darkResults.firstOrNull { it.id == "cust_dark_web" }
        assertNotNull(darkWebEntry)
        assertEquals(CustomizationSubSection.SIDE_WINDOW, darkWebEntry?.customizationSub)
        assertEquals(darkResults.size, darkResults.map { it.id }.toSet().size)

        val lowerDarkResults = SettingsSearchIndex.search("dark")
        assertEquals(darkResults.map { it.id }, lowerDarkResults.map { it.id })

        val themeResults = SettingsSearchIndex.search("Theme")
        assertTrue(themeResults.any { it.section == SettingsSection.GENERAL })
        assertTrue(themeResults.any { it.id == "cust_color_palettes" })

        val tabsResults = SettingsSearchIndex.search("Tabs")
        assertTrue(tabsResults.any { it.customizationSub == CustomizationSubSection.TABS })

        val hsvResults = SettingsSearchIndex.search("hsv")
        assertNotNull(hsvResults.firstOrNull { it.id == "cust_color_palettes" })

        val trackingResults = SettingsSearchIndex.search("utm")
        assertTrue(trackingResults.any { it.privacySub == PrivacySubSection.TRACKING_PROTECTION })

        val blankResults = SettingsSearchIndex.search("   ")
        assertTrue(blankResults.isEmpty())
    }

    // --- Tab Pill Visibility & Icons Only Preference Tests ---

    @Test
    fun tabPillTogglesDefaultAndPersistAcrossReload() {
        val defaults = ExtraSettingsState()
        assertTrue(defaults.showClearAllInTabPill)
        assertTrue(defaults.tabPillIconsOnly)

        store.saveExtraSettings(
            defaults.copy(
                showClearAllInTabPill = false,
                tabPillIconsOnly = false
            )
        )

        val reloaded = BrowserStore(context).loadExtraSettings()
        assertFalse(reloaded.showClearAllInTabPill)
        assertFalse(reloaded.tabPillIconsOnly)
    }

    @Test
    fun settingsSearchFindsTabPillToggles() {
        val clearAllResults = SettingsSearchIndex.search("clear all")
        assertTrue(clearAllResults.any { it.id == "cust_tabs" })

        val iconsOnlyResults = SettingsSearchIndex.search("icons only")
        assertTrue(iconsOnlyResults.any { it.id == "cust_tabs" })
    }

    // --- 3-Dot Window Customization Visibility, Ranking & Persistence Tests ---

    @Test
    fun hidingAndRestoringShortcutPreservesExactRank() {
        val initial = SideWindowCustomizationState()
        val originalOrder = initial.topShortcuts
        val target = originalOrder[2] // RELOAD

        val hiddenState = initial.toggleShortcutVisibility(target, visible = false)
        assertEquals(originalOrder, hiddenState.topShortcuts)
        assertTrue(target in hiddenState.hiddenShortcuts)
        assertFalse(target in hiddenState.orderedVisibleShortcuts())
        assertEquals(originalOrder.size - 1, hiddenState.orderedVisibleShortcuts().size)

        val restoredState = hiddenState.toggleShortcutVisibility(target, visible = true)
        assertEquals(originalOrder, restoredState.topShortcuts)
        assertEquals(originalOrder, restoredState.orderedVisibleShortcuts())
        assertEquals(2, restoredState.orderedVisibleShortcuts().indexOf(target))
    }

    @Test
    fun sideWindowHiddenShortcutsAndOptionsPersistAcrossReload() {
        val customShortcutOrder = listOf(
            SideWindowShortcutId.INCOGNITO,
            SideWindowShortcutId.NEW_TAB,
            SideWindowShortcutId.DOWNLOAD,
            SideWindowShortcutId.BOOKMARK,
            SideWindowShortcutId.BACK,
            SideWindowShortcutId.FORWARD,
            SideWindowShortcutId.RELOAD,
            SideWindowShortcutId.SITE_INFO
        )
        val reorderedOptions = app.breeze.browser.ui.components.moveListItem(
            SideWindowOption.entries.toList(),
            fromIndex = 0,
            toIndex = 3
        )
        val saved = SideWindowCustomizationState(
            hiddenOptions = setOf(SideWindowOption.SHARE, SideWindowOption.EXIT),
            hiddenShortcuts = setOf(SideWindowShortcutId.DOWNLOAD, SideWindowShortcutId.FORWARD),
            optionOrder = reorderedOptions,
            topShortcuts = customShortcutOrder
        )
        store.saveSideWindowCustomization(saved)

        val reloaded = BrowserStore(context).loadSideWindowCustomization()
        assertEquals(customShortcutOrder, reloaded.topShortcuts)
        assertEquals(setOf(SideWindowShortcutId.DOWNLOAD, SideWindowShortcutId.FORWARD), reloaded.hiddenShortcuts)
        assertEquals(
            customShortcutOrder.filter { it !in saved.hiddenShortcuts },
            reloaded.orderedVisibleShortcuts()
        )
        assertEquals(reorderedOptions, reloaded.optionOrder)
        assertEquals(setOf(SideWindowOption.SHARE, SideWindowOption.EXIT), reloaded.hiddenOptions)
    }

    @Test
    fun reorderingOneSideWindowSectionDoesNotAffectTheOther() {
        val initial = SideWindowCustomizationState()
        val movedShortcuts = app.breeze.browser.ui.components.moveListItem(
            initial.topShortcuts,
            fromIndex = 0,
            toIndex = 4
        )
        val afterShortcutReorder = initial.withTopShortcutsOrder(movedShortcuts)
        assertEquals(initial.optionOrder, afterShortcutReorder.optionOrder)
        assertEquals(initial.hiddenOptions, afterShortcutReorder.hiddenOptions)

        val movedOptions = app.breeze.browser.ui.components.moveListItem(
            afterShortcutReorder.optionOrder,
            fromIndex = 1,
            toIndex = 5
        )
        val afterOptionReorder = afterShortcutReorder.withOptionOrder(movedOptions)
        assertEquals(movedShortcuts, afterOptionReorder.topShortcuts)
        assertEquals(afterShortcutReorder.hiddenShortcuts, afterOptionReorder.hiddenShortcuts)
    }

    @Test
    fun draggedTileClampsStrictlyWithinVisibleSectionBounds() {
        // Section completely visible from y = 400 to y = 900, tile height = 60
        val clampedAbove = app.breeze.browser.ui.components.clampDraggedTopToSectionBounds(
            desiredTopPx = 120f,
            draggedHeightPx = 60f,
            firstItemIndex = 0,
            firstItemTopPx = 400f,
            lastItemIndex = 7,
            lastItemBottomPx = 900f,
            sectionLastIndex = 7,
            viewportStartPx = 0,
            viewportEndPx = 1200
        )
        assertEquals(400f, clampedAbove, 0.01f)

        val clampedBelow = app.breeze.browser.ui.components.clampDraggedTopToSectionBounds(
            desiredTopPx = 1080f,
            draggedHeightPx = 60f,
            firstItemIndex = 0,
            firstItemTopPx = 400f,
            lastItemIndex = 7,
            lastItemBottomPx = 900f,
            sectionLastIndex = 7,
            viewportStartPx = 0,
            viewportEndPx = 1200
        )
        assertEquals(840f, clampedBelow, 0.01f)

        // Mid-section drag stays allowed up to viewport edges for auto-scrolling
        val clampedMidUp = app.breeze.browser.ui.components.clampDraggedTopToSectionBounds(
            desiredTopPx = -80f,
            draggedHeightPx = 60f,
            firstItemIndex = 3,
            firstItemTopPx = 0f,
            lastItemIndex = 12,
            lastItemBottomPx = 1200f,
            sectionLastIndex = 19,
            viewportStartPx = 0,
            viewportEndPx = 1200
        )
        assertEquals(0f, clampedMidUp, 0.01f)

        // Reaching last item of a long section hard-clamps before footer/next section
        val clampedEnd = app.breeze.browser.ui.components.clampDraggedTopToSectionBounds(
            desiredTopPx = 980f,
            draggedHeightPx = 60f,
            firstItemIndex = 11,
            firstItemTopPx = 0f,
            lastItemIndex = 19,
            lastItemBottomPx = 760f,
            sectionLastIndex = 19,
            viewportStartPx = 0,
            viewportEndPx = 1200
        )
        assertEquals(700f, clampedEnd, 0.01f)
    }

    @Test
    fun canAutoScrollSectionScrollsUpAndStopsAtSectionBoundaries() {
        // Dragging bottom item upward when items 0..10 are scrolled off-screen -> must allow scroll up
        assertTrue(
            app.breeze.browser.ui.components.canAutoScrollSection(
                scrollUp = true,
                canListScroll = true,
                firstSectionIdx = 11,
                firstSectionTopPx = 0f,
                lastSectionIdx = 19,
                lastSectionBottomPx = 1100f,
                sectionLastIndex = 19,
                viewportStartPx = 0,
                viewportEndPx = 1200
            )
        )

        // Item 0 is partially scrolled above viewport -> keep scrolling up until fully visible
        assertTrue(
            app.breeze.browser.ui.components.canAutoScrollSection(
                scrollUp = true,
                canListScroll = true,
                firstSectionIdx = 0,
                firstSectionTopPx = -40f,
                lastSectionIdx = 10,
                lastSectionBottomPx = 1150f,
                sectionLastIndex = 19,
                viewportStartPx = 0,
                viewportEndPx = 1200
            )
        )

        // Item 0 fully visible inside section -> stop auto-scrolling up (never drift into previous section)
        assertFalse(
            app.breeze.browser.ui.components.canAutoScrollSection(
                scrollUp = true,
                canListScroll = true,
                firstSectionIdx = 0,
                firstSectionTopPx = 120f,
                lastSectionIdx = 10,
                lastSectionBottomPx = 1150f,
                sectionLastIndex = 19,
                viewportStartPx = 0,
                viewportEndPx = 1200
            )
        )

        // Last item fully visible inside section -> stop auto-scrolling down
        assertFalse(
            app.breeze.browser.ui.components.canAutoScrollSection(
                scrollUp = false,
                canListScroll = true,
                firstSectionIdx = 10,
                firstSectionTopPx = 0f,
                lastSectionIdx = 19,
                lastSectionBottomPx = 950f,
                sectionLastIndex = 19,
                viewportStartPx = 0,
                viewportEndPx = 1200
            )
        )
    }
}



