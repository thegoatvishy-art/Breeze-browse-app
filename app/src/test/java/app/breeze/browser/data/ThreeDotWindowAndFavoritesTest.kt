package app.breeze.browser.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThreeDotWindowAndFavoritesTest {

    private lateinit var context: Context
    private lateinit var store: BrowserStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("breeze_browser_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        store = BrowserStore(context)
    }

    @Test
    fun selectableShortcutShapesContainExactSixRequestedShapes() {
        val shapes = SideWindowShortcutLayout.selectableShapes
        assertEquals(
            listOf(
                SideWindowShortcutLayout.PILL,
                SideWindowShortcutLayout.SQUARE,
                SideWindowShortcutLayout.MATERIAL,
                SideWindowShortcutLayout.ROUND,
                SideWindowShortcutLayout.SQUIRCLE,
                SideWindowShortcutLayout.NONE
            ),
            shapes
        )
        assertEquals(SideWindowShortcutLayout.PILL, SideWindowShortcutLayout.COLORED.effectiveShape)
    }

    @Test
    fun shortcutShapeAndColoredToggleUpdateIndependently() {
        val initial = SideWindowCustomizationState()
        assertEquals(SideWindowShortcutLayout.PILL, initial.effectiveShortcutShape)
        assertTrue(initial.isShortcutsColored)

        val roundColored = initial.withShortcutShape(SideWindowShortcutLayout.ROUND)
        assertEquals(SideWindowShortcutLayout.ROUND, roundColored.effectiveShortcutShape)
        assertTrue(roundColored.isShortcutsColored)

        val roundPlain = roundColored.withShortcutsColored(false)
        assertEquals(SideWindowShortcutLayout.ROUND, roundPlain.effectiveShortcutShape)
        assertFalse(roundPlain.isShortcutsColored)

        val noneColored = roundPlain.withShortcutsColored(true).withShortcutShape(SideWindowShortcutLayout.NONE)
        assertEquals(SideWindowShortcutLayout.NONE, noneColored.effectiveShortcutShape)
        assertTrue(noneColored.isShortcutsColored)

        val pillPlain = initial.withShortcutsColored(false)
        assertEquals(SideWindowShortcutLayout.PILL, pillPlain.shortcutLayout)
        assertFalse(pillPlain.isShortcutsColored)

        store.saveSideWindowCustomization(roundPlain)
        val loaded = store.loadSideWindowCustomization()
        assertEquals(SideWindowShortcutLayout.ROUND, loaded.effectiveShortcutShape)
        assertFalse(loaded.isShortcutsColored)
    }

    @Test
    fun optionOrderAndVisibilityAreCompletelyIndependentAndPersistSeparately() {
        val initial = SideWindowCustomizationState()
        val withHidden = initial
            .toggleOptionVisibility(SideWindowOption.SHARE, visible = false)
            .toggleOptionVisibility(SideWindowOption.AD_BLOCKER, visible = false)

        // Hiding does not alter ranking
        assertEquals(SideWindowOption.entries.toList(), withHidden.optionOrder)
        assertEquals(setOf(SideWindowOption.SHARE, SideWindowOption.AD_BLOCKER), withHidden.hiddenOptions)

        // Drag-reordering a hidden or visible option never alters visibility
        val shareIdx = withHidden.optionOrder.indexOf(SideWindowOption.SHARE)
        var draggedOrder = app.breeze.browser.ui.components.moveListItem(withHidden.optionOrder, shareIdx, shareIdx - 2)
        val adIdx = draggedOrder.indexOf(SideWindowOption.AD_BLOCKER)
        draggedOrder = app.breeze.browser.ui.components.moveListItem(draggedOrder, adIdx, 1)
        val reordered = withHidden.withOptionOrder(draggedOrder)

        assertEquals(setOf(SideWindowOption.SHARE, SideWindowOption.AD_BLOCKER), reordered.hiddenOptions)
        assertTrue(reordered.optionOrder.indexOf(SideWindowOption.SHARE) < initial.optionOrder.indexOf(SideWindowOption.SHARE))
        assertEquals(1, reordered.optionOrder.indexOf(SideWindowOption.AD_BLOCKER))

        // Persist and reload both independently
        store.saveSideWindowCustomization(reordered)
        val reloaded = store.loadSideWindowCustomization()
        assertEquals(reordered.optionOrder, reloaded.optionOrder)
        assertEquals(reordered.hiddenOptions, reloaded.hiddenOptions)

        // Ordered visible options respect exact saved ranking and exclude hidden entries
        val visible = SideWindowOption.orderedVisibleOptions(reordered.optionOrder, reordered.hiddenOptions)
        assertFalse(SideWindowOption.SHARE in visible)
        assertFalse(SideWindowOption.AD_BLOCKER in visible)
        assertEquals(SideWindowOption.entries.size - 2, visible.size)

        // Restoring a hidden option puts it back at its saved rank without moving anything else
        val restored = reloaded.toggleOptionVisibility(SideWindowOption.SHARE, visible = true)
        assertEquals(reordered.optionOrder, restored.optionOrder)
        assertEquals(setOf(SideWindowOption.AD_BLOCKER), restored.hiddenOptions)
        val visibleAfterRestore = SideWindowOption.orderedVisibleOptions(restored.optionOrder, restored.hiddenOptions)
        val shareRank = restored.optionOrder.indexOf(SideWindowOption.SHARE)
        assertEquals(restored.optionOrder.take(shareRank).count { it !in restored.hiddenOptions }, visibleAfterRestore.indexOf(SideWindowOption.SHARE))

        // Shortcuts drag-reorder deduplicates and persists independently of window options
        val reorderedShortcuts = app.breeze.browser.ui.components.moveListItem(restored.topShortcuts, 0, 3)
        val withShortcuts = restored.withTopShortcutsOrder(reorderedShortcuts + reorderedShortcuts.first())
        store.saveSideWindowCustomization(withShortcuts)
        val reloadedWithShortcuts = store.loadSideWindowCustomization()
        assertEquals(reorderedShortcuts, reloadedWithShortcuts.topShortcuts)
        assertEquals(restored.optionOrder, reloadedWithShortcuts.optionOrder)
        assertEquals(restored.hiddenOptions, reloadedWithShortcuts.hiddenOptions)
    }

    @Test
    fun dragSwapTargetDetectionRespectsMidpointHysteresisAndMultiSlotMoves() {
        val bounds = listOf(
            0 to (0 to 100),
            1 to (100 to 100),
            2 to (200 to 100),
            3 to (300 to 100)
        )
        // Sitting slightly past the midpoint (150) inside hysteresis (158) does not flicker swap
        assertEquals(
            null,
            app.breeze.browser.ui.components.findSwapTargetIndex(draggedIndex = 0, draggedCenterY = 154f, sectionItemBounds = bounds)
        )
        // Moving clearly past midpoint triggers swap to index 1
        assertEquals(
            1,
            app.breeze.browser.ui.components.findSwapTargetIndex(draggedIndex = 0, draggedCenterY = 165f, sectionItemBounds = bounds)
        )
        // Dragging rapidly multiple positions down selects furthest crossed index
        assertEquals(
            3,
            app.breeze.browser.ui.components.findSwapTargetIndex(draggedIndex = 0, draggedCenterY = 370f, sectionItemBounds = bounds)
        )
        // Dragging upward cleanly detects target above
        assertEquals(
            0,
            app.breeze.browser.ui.components.findSwapTargetIndex(draggedIndex = 2, draggedCenterY = 35f, sectionItemBounds = bounds)
        )
    }

    @Test
    fun dragSwapTargetReachesExactFirstAndLastPositionsEvenWhenClampedOrTaller() {
        val bounds = (0..8).map { idx -> idx to (200 + idx * 100 to 100) } // y = 200..1100

        // 9th tile (index 8) dragged to top boundary (index 0): reaches 0 at exact alignment (rawTop = 200, center = 250)
        assertEquals(
            0,
            app.breeze.browser.ui.components.findSwapTargetIndex(
                draggedIndex = 1,
                draggedCenterY = 250f,
                sectionItemBounds = bounds,
                sectionLastIndex = 8,
                draggedTopPx = 200f,
                draggedBottomPx = 300f
            )
        )
        // Taller hidden tile (124px) clamped at top edge (rawTop = 200, center = 262) still reaches index 0
        assertEquals(
            0,
            app.breeze.browser.ui.components.findSwapTargetIndex(
                draggedIndex = 1,
                draggedCenterY = 262f,
                sectionItemBounds = bounds,
                sectionLastIndex = 8,
                draggedTopPx = 200f,
                draggedBottomPx = 324f
            )
        )
        // 1st tile (index 0) dragged to bottom boundary (index 8): reaches 8 at exact alignment (rawTop = 1000, center = 1050)
        assertEquals(
            8,
            app.breeze.browser.ui.components.findSwapTargetIndex(
                draggedIndex = 7,
                draggedCenterY = 1050f,
                sectionItemBounds = bounds,
                sectionLastIndex = 8,
                draggedTopPx = 1000f,
                draggedBottomPx = 1100f
            )
        )
        // Taller hidden tile (124px) clamped at bottom edge (rawTop = 976, bottom = 1100, center = 1038) still reaches index 8
        assertEquals(
            8,
            app.breeze.browser.ui.components.findSwapTargetIndex(
                draggedIndex = 7,
                draggedCenterY = 1038f,
                sectionItemBounds = bounds,
                sectionLastIndex = 8,
                draggedTopPx = 976f,
                draggedBottomPx = 1100f
            )
        )
        // Interior slot hysteresis remains active so dragging doesn't flicker between middle rows
        assertEquals(
            null,
            app.breeze.browser.ui.components.findSwapTargetIndex(
                draggedIndex = 0,
                draggedCenterY = 354f,
                sectionItemBounds = bounds,
                sectionLastIndex = 8,
                draggedTopPx = 304f,
                draggedBottomPx = 404f
            )
        )
        // Moving from 8th -> 1st via moveListItem puts item at index 0 cleanly
        val nineItems = (1..9).toList()
        assertEquals(listOf(9, 1, 2, 3, 4, 5, 6, 7, 8), app.breeze.browser.ui.components.moveListItem(nineItems, 8, 0))
        // Moving from 1st -> last via moveListItem puts item at index 8 cleanly
        assertEquals(listOf(2, 3, 4, 5, 6, 7, 8, 9, 1), app.breeze.browser.ui.components.moveListItem(nineItems, 0, 8))
    }

    @Test
    fun edgeAutoScrollScalesByProximityAndStopsOutsideEdgeZoneOrAtBounds() {
        // Middle of viewport -> no scroll
        assertEquals(
            0f,
            app.breeze.browser.ui.components.computeEdgeAutoScrollPx(
                draggedTopPx = 400f, draggedBottomPx = 480f,
                viewportStartPx = 0, viewportEndPx = 1000,
                edgeZonePx = 100f, maxSpeedPxPerFrame = 20f,
                canScrollBackward = true, canScrollForward = true
            ),
            0.001f
        )
        // Near bottom edge -> faster positive scroll the closer it gets
        val slowDown = app.breeze.browser.ui.components.computeEdgeAutoScrollPx(
            draggedTopPx = 840f, draggedBottomPx = 920f,
            viewportStartPx = 0, viewportEndPx = 1000,
            edgeZonePx = 100f, maxSpeedPxPerFrame = 20f,
            canScrollBackward = true, canScrollForward = true
        )
        val fastDown = app.breeze.browser.ui.components.computeEdgeAutoScrollPx(
            draggedTopPx = 920f, draggedBottomPx = 1000f,
            viewportStartPx = 0, viewportEndPx = 1000,
            edgeZonePx = 100f, maxSpeedPxPerFrame = 20f,
            canScrollBackward = true, canScrollForward = true
        )
        assertTrue(slowDown > 0f && fastDown > slowDown)
        // Disabled at end boundary
        assertEquals(
            0f,
            app.breeze.browser.ui.components.computeEdgeAutoScrollPx(
                draggedTopPx = 920f, draggedBottomPx = 1000f,
                viewportStartPx = 0, viewportEndPx = 1000,
                edgeZonePx = 100f, maxSpeedPxPerFrame = 20f,
                canScrollBackward = true, canScrollForward = false
            ),
            0.001f
        )
        // Near top edge -> negative scroll
        val upScroll = app.breeze.browser.ui.components.computeEdgeAutoScrollPx(
            draggedTopPx = 10f, draggedBottomPx = 90f,
            viewportStartPx = 0, viewportEndPx = 1000,
            edgeZonePx = 100f, maxSpeedPxPerFrame = 20f,
            canScrollBackward = true, canScrollForward = true
        )
        assertTrue(upScroll < 0f)
    }

    @Test
    fun legacySideWindowJsonNormalizesPartialOrderAndColoredDefault() {
        val prefs = context.getSharedPreferences("breeze_browser_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("side_window_defaults_v2", true)
            .putBoolean("side_window_back_shortcut_v3", true)
            .putString(
                "side_window_customization",
                """{"hiddenOptions":["EXIT"],"optionOrder":["SHARE","SHARE","UNKNOWN_ITEM"],"shortcutLayout":"SQUIRCLE"}"""
            )
            .commit()

        val loaded = store.loadSideWindowCustomization()
        assertEquals(setOf(SideWindowOption.EXIT), loaded.hiddenOptions)
        assertEquals(SideWindowOption.SHARE, loaded.optionOrder.first())
        assertEquals(SideWindowOption.entries.size, loaded.optionOrder.size)
        assertEquals(SideWindowOption.entries.toSet(), loaded.optionOrder.toSet())
        assertEquals(SideWindowShortcutLayout.SQUIRCLE, loaded.effectiveShortcutShape)
        assertFalse(loaded.isShortcutsColored)
    }

    @Test
    fun favoritesHiddenShapeIsSingleSourceOfTruthAndMigratesLegacyFlag() {
        val prefs = context.getSharedPreferences("breeze_browser_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString(
                "home_customization",
                """{"hideFavorites":true,"favoritesLayout":"ROUND"}"""
            )
            .commit()

        val migrated = store.loadHomeCustomization()
        assertEquals(TileLayoutStyle.HIDDEN, migrated.favoritesLayout)
        assertTrue(migrated.hideFavorites)

        // Switching shape away from HIDDEN restores favorites cleanly
        val shownAgain = migrated.copy(favoritesLayout = TileLayoutStyle.SQUIRCLE, hideFavorites = false)
        store.saveHomeCustomization(shownAgain)
        val loadedShown = store.loadHomeCustomization()
        assertEquals(TileLayoutStyle.SQUIRCLE, loadedShown.favoritesLayout)
        assertFalse(loadedShown.hideFavorites)

        // Saving favoritesLayout = HIDDEN syncs legacy hideFavorites flag
        store.saveHomeCustomization(loadedShown.copy(favoritesLayout = TileLayoutStyle.HIDDEN, hideFavorites = false))
        val loadedHidden = store.loadHomeCustomization()
        assertEquals(TileLayoutStyle.HIDDEN, loadedHidden.favoritesLayout)
        assertTrue(loadedHidden.hideFavorites)
    }

    @Test
    fun visibleReorderingAddShortcutAndPerSectionResetsPreserveInvariants() {
        val initial = SideWindowCustomizationState()

        // Hide BACK (index 0) and RELOAD (index 2) from shortcuts
        val withHiddenShortcuts = initial
            .toggleShortcutVisibility(SideWindowShortcutId.BACK, visible = false)
            .toggleShortcutVisibility(SideWindowShortcutId.RELOAD, visible = false)
        val visibleShortcuts = withHiddenShortcuts.topShortcuts.filter { it !in withHiddenShortcuts.hiddenShortcuts }
        val movedShortcuts = app.breeze.browser.ui.components.moveListItem(visibleShortcuts, 0, visibleShortcuts.lastIndex)
        val afterShortcutReorder = withHiddenShortcuts.withVisibleShortcutsOrder(movedShortcuts)

        // Hidden shortcuts keep their original slots
        assertEquals(SideWindowShortcutId.BACK, afterShortcutReorder.topShortcuts[0])
        assertEquals(SideWindowShortcutId.RELOAD, afterShortcutReorder.topShortcuts[2])
        assertEquals(setOf(SideWindowShortcutId.BACK, SideWindowShortcutId.RELOAD), afterShortcutReorder.hiddenShortcuts)

        // Adding a hidden shortcut restores it at its saved slot
        val restoredBack = afterShortcutReorder.addShortcut(SideWindowShortcutId.BACK)
        assertEquals(SideWindowShortcutId.BACK, restoredBack.topShortcuts[0])
        assertFalse(SideWindowShortcutId.BACK in restoredBack.hiddenShortcuts)

        // Adding an unadded shortcut while one slot is hidden keeps max 8 and drops the hidden slot
        val addedHistory = restoredBack.addShortcut(SideWindowShortcutId.HISTORY)
        assertEquals(8, addedHistory.topShortcuts.size)
        assertEquals(8, addedHistory.orderedVisibleShortcuts().size)
        assertTrue(SideWindowShortcutId.HISTORY in addedHistory.orderedVisibleShortcuts())
        assertFalse(SideWindowShortcutId.RELOAD in addedHistory.topShortcuts)

        // Adding beyond 8 visible is ignored
        assertEquals(addedHistory, addedHistory.addShortcut(SideWindowShortcutId.READER))

        // Reordering visible options keeps hidden options at their saved rank
        val withHiddenOpt = addedHistory
            .toggleOptionVisibility(SideWindowOption.DARK_LIGHT_MODE, visible = false)
        val hiddenOptIdx = withHiddenOpt.optionOrder.indexOf(SideWindowOption.DARK_LIGHT_MODE)
        val visibleOpts = withHiddenOpt.optionOrder.filter { it !in withHiddenOpt.hiddenOptions }
        val movedOpts = app.breeze.browser.ui.components.moveListItem(visibleOpts, 0, 3)
        val afterOptReorder = withHiddenOpt.withVisibleOptionsOrder(movedOpts)
        assertEquals(hiddenOptIdx, afterOptReorder.optionOrder.indexOf(SideWindowOption.DARK_LIGHT_MODE))
        assertEquals(setOf(SideWindowOption.DARK_LIGHT_MODE), afterOptReorder.hiddenOptions)

        // Reset shortcuts only touches shortcuts section
        val changedAll = afterOptReorder
            .withShortcutShape(SideWindowShortcutLayout.ROUND)
            .withShortcutsColored(false)
        val shortcutsReset = changedAll.resetShortcutsToDefault()
        assertEquals(initial.topShortcuts, shortcutsReset.topShortcuts)
        assertTrue(shortcutsReset.hiddenShortcuts.isEmpty())
        assertEquals(initial.shortcutLayout, shortcutsReset.shortcutLayout)
        assertEquals(initial.shortcutsColored, shortcutsReset.shortcutsColored)
        assertEquals(afterOptReorder.optionOrder, shortcutsReset.optionOrder)
        assertEquals(afterOptReorder.hiddenOptions, shortcutsReset.hiddenOptions)

        // Reset options only touches options section
        val optionsReset = changedAll.resetOptionsToDefault()
        assertEquals(initial.optionOrder, optionsReset.optionOrder)
        assertTrue(optionsReset.hiddenOptions.isEmpty())
        assertEquals(changedAll.topShortcuts, optionsReset.topShortcuts)
        assertEquals(changedAll.shortcutLayout, optionsReset.shortcutLayout)
        assertEquals(changedAll.shortcutsColored, optionsReset.shortcutsColored)
    }

    @Test
    fun sideWindowSizeDefaultsV4MigrationResetsHeightAndBottomOffsetOnce() {
        val prefs = context.getSharedPreferences("breeze_browser_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("side_window_defaults_v2", true)
            .putBoolean("side_window_back_shortcut_v3", true)
            .remove("side_window_size_defaults_v4")
            .putString(
                "side_window_customization",
                """{"windowHeightPercent":0.42,"bottomOffsetPercent":0.33}"""
            )
            .commit()

        val migrated = store.loadSideWindowCustomization()
        assertEquals(1.0f, migrated.windowHeightPercent, 0.0001f)
        assertEquals(0.0f, migrated.bottomOffsetPercent, 0.0001f)
    }
}
