package app.breeze.browser

import app.breeze.browser.data.ExtraSettingsState
import app.breeze.browser.data.ToolbarIconId
import app.breeze.browser.data.ToolbarQuickShortcut
import app.breeze.browser.data.assignToolbarLongPressShortcut
import app.breeze.browser.data.defaultToolbarLongPressShortcuts
import app.breeze.browser.data.deserializeToolbarLongPressShortcuts
import app.breeze.browser.data.resolveToolbarLongPressShortcut
import app.breeze.browser.data.serializeToolbarLongPressShortcuts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolbarLongPressShortcutsTest {

    @Test
    fun allToolbarIconsAndQuickShortcutsHaveUniqueIdsAndLabels() {
        val iconIds = ToolbarIconId.entries.map { it.id }
        assertEquals(13, iconIds.size)
        assertEquals(iconIds.size, iconIds.toSet().size)
        assertTrue(ToolbarIconId.entries.all { it.label.isNotBlank() })

        val expectedIcons = setOf(
            ToolbarIconId.HOME,
            ToolbarIconId.GRABBER,
            ToolbarIconId.DOWNLOADS,
            ToolbarIconId.TABS,
            ToolbarIconId.NEW_TAB,
            ToolbarIconId.MENU,
            ToolbarIconId.SAVE,
            ToolbarIconId.FAVORITE,
            ToolbarIconId.HISTORY,
            ToolbarIconId.RELOAD,
            ToolbarIconId.SECURITY,
            ToolbarIconId.BACK,
            ToolbarIconId.FORWARD
        )
        assertEquals(expectedIcons, ToolbarIconId.entries.toSet())

        val shortcutIds = ToolbarQuickShortcut.entries.map { it.id }
        assertEquals(10, shortcutIds.size)
        assertEquals(shortcutIds.size, shortcutIds.toSet().size)
        assertTrue(ToolbarQuickShortcut.entries.all { it.label.isNotBlank() })

        val expectedShortcuts = setOf(
            ToolbarQuickShortcut.RELOAD_TAB,
            ToolbarQuickShortcut.NEW_INCOGNITO_TAB,
            ToolbarQuickShortcut.NEW_TAB,
            ToolbarQuickShortcut.OPEN_SETTINGS,
            ToolbarQuickShortcut.NIGHT_MODE,
            ToolbarQuickShortcut.COPY_CURRENT_LINK,
            ToolbarQuickShortcut.TRANSLATE_PAGE,
            ToolbarQuickShortcut.BLOCK_ELEMENTS,
            ToolbarQuickShortcut.GRABBER,
            ToolbarQuickShortcut.NONE
        )
        assertEquals(expectedShortcuts, ToolbarQuickShortcut.entries.toSet())
    }

    @Test
    fun defaultsDisableLongPressForEveryToolbarIcon() {
        val defaults = defaultToolbarLongPressShortcuts()
        assertEquals(ToolbarIconId.entries.size, defaults.size)
        ToolbarIconId.entries.forEach { icon ->
            assertEquals(ToolbarQuickShortcut.NONE, resolveToolbarLongPressShortcut(defaults, icon))
        }
        assertEquals(defaults, ExtraSettingsState().toolbarLongPressShortcuts)
    }

    @Test
    fun assigningShortcutIsIndependentPerIconAndNoneDisablesOnlyTarget() {
        var map = defaultToolbarLongPressShortcuts()
        map = assignToolbarLongPressShortcut(map, ToolbarIconId.HOME, ToolbarQuickShortcut.NEW_INCOGNITO_TAB)
        map = assignToolbarLongPressShortcut(map, ToolbarIconId.GRABBER, ToolbarQuickShortcut.COPY_CURRENT_LINK)
        map = assignToolbarLongPressShortcut(map, ToolbarIconId.SAVE, ToolbarQuickShortcut.NIGHT_MODE)
        map = assignToolbarLongPressShortcut(map, ToolbarIconId.MENU, ToolbarQuickShortcut.OPEN_SETTINGS)

        assertEquals(ToolbarQuickShortcut.NEW_INCOGNITO_TAB, resolveToolbarLongPressShortcut(map, ToolbarIconId.HOME))
        assertEquals(ToolbarQuickShortcut.COPY_CURRENT_LINK, resolveToolbarLongPressShortcut(map, ToolbarIconId.GRABBER))
        assertEquals(ToolbarQuickShortcut.NIGHT_MODE, resolveToolbarLongPressShortcut(map, ToolbarIconId.SAVE))
        assertEquals(ToolbarQuickShortcut.OPEN_SETTINGS, resolveToolbarLongPressShortcut(map, ToolbarIconId.MENU))
        assertEquals(ToolbarQuickShortcut.NONE, resolveToolbarLongPressShortcut(map, ToolbarIconId.DOWNLOADS))
        assertEquals(ToolbarQuickShortcut.NONE, resolveToolbarLongPressShortcut(map, ToolbarIconId.TABS))

        // Disable HOME only; all others must remain intact.
        map = assignToolbarLongPressShortcut(map, ToolbarIconId.HOME, ToolbarQuickShortcut.NONE)
        assertEquals(ToolbarQuickShortcut.NONE, resolveToolbarLongPressShortcut(map, ToolbarIconId.HOME))
        assertEquals(ToolbarQuickShortcut.COPY_CURRENT_LINK, resolveToolbarLongPressShortcut(map, ToolbarIconId.GRABBER))
        assertEquals(ToolbarQuickShortcut.NIGHT_MODE, resolveToolbarLongPressShortcut(map, ToolbarIconId.SAVE))
        assertEquals(ToolbarQuickShortcut.OPEN_SETTINGS, resolveToolbarLongPressShortcut(map, ToolbarIconId.MENU))
    }

    @Test
    fun serializationRoundTripsAllAssignmentsAndHandlesUnknownKeys() {
        var original = defaultToolbarLongPressShortcuts()
        ToolbarIconId.entries.forEachIndexed { idx, icon ->
            val shortcut = ToolbarQuickShortcut.entries[idx % ToolbarQuickShortcut.entries.size]
            original = assignToolbarLongPressShortcut(original, icon, shortcut)
        }

        val encoded = serializeToolbarLongPressShortcuts(original)
        val decoded = deserializeToolbarLongPressShortcuts(encoded)
        assertEquals(original, decoded)

        // Unknown shortcut id and missing keys must safely default to NONE.
        val corrupted = mapOf(
            ToolbarIconId.HOME.id to "non_existent_shortcut",
            ToolbarIconId.TABS.id to ToolbarQuickShortcut.BLOCK_ELEMENTS.id,
            "removed_icon" to ToolbarQuickShortcut.RELOAD_TAB.id
        )
        val recovered = deserializeToolbarLongPressShortcuts(corrupted)
        assertEquals(ToolbarIconId.entries.size, recovered.size)
        assertEquals(ToolbarQuickShortcut.NONE, recovered[ToolbarIconId.HOME])
        assertEquals(ToolbarQuickShortcut.BLOCK_ELEMENTS, recovered[ToolbarIconId.TABS])
        assertEquals(ToolbarQuickShortcut.NONE, recovered[ToolbarIconId.FORWARD])
    }

    @Test
    fun hiddenToolbarIconsKeepTheirAssignmentsWhenUpdated() {
        val map = assignToolbarLongPressShortcut(
            defaultToolbarLongPressShortcuts(),
            ToolbarIconId.HISTORY,
            ToolbarQuickShortcut.TRANSLATE_PAGE
        )
        val afterOtherUpdate = assignToolbarLongPressShortcut(
            map,
            ToolbarIconId.BACK,
            ToolbarQuickShortcut.RELOAD_TAB
        )
        assertEquals(ToolbarQuickShortcut.TRANSLATE_PAGE, resolveToolbarLongPressShortcut(afterOtherUpdate, ToolbarIconId.HISTORY))
        assertEquals(ToolbarQuickShortcut.RELOAD_TAB, resolveToolbarLongPressShortcut(afterOtherUpdate, ToolbarIconId.BACK))
    }
}
