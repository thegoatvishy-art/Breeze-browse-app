package app.breeze.browser.browser

import androidx.compose.runtime.Immutable

enum class SplitPane {
    UPPER,
    LOWER
}

/**
 * Pure Kotlin state controller for two-tab Split Screen mode.
 * Reuses existing BrowserTab IDs inside BrowserStore/BreezeBrowserApp rather than
 * maintaining a separate tab list.
 */
@Immutable
data class SplitScreenState(
    val active: Boolean = false,
    val upperTabId: Long = INVALID_TAB_ID,
    val lowerTabId: Long = INVALID_TAB_ID,
    val dividerFraction: Float = DEFAULT_DIVIDER_FRACTION,
    val previousActiveTabId: Long = INVALID_TAB_ID,
    val focusedPane: SplitPane = SplitPane.UPPER,
    val controlsExpanded: Boolean = false
) {
    val focusedTabId: Long
        get() = when (focusedPane) {
            SplitPane.UPPER -> upperTabId
            SplitPane.LOWER -> lowerTabId
        }

    fun containsTab(tabId: Long): Boolean =
        active && (upperTabId == tabId || lowerTabId == tabId)

    fun paneForTab(tabId: Long): SplitPane? = when {
        !active -> null
        upperTabId == tabId -> SplitPane.UPPER
        lowerTabId == tabId -> SplitPane.LOWER
        else -> null
    }

    fun otherTabId(tabId: Long): Long? = when {
        !active -> null
        upperTabId == tabId -> lowerTabId
        lowerTabId == tabId -> upperTabId
        else -> null
    }

    fun activate(
        upperTabId: Long,
        lowerTabId: Long,
        previousActiveTabId: Long = upperTabId
    ): SplitScreenState {
        if (upperTabId == INVALID_TAB_ID || lowerTabId == INVALID_TAB_ID || upperTabId == lowerTabId) {
            return this
        }
        return SplitScreenState(
            active = true,
            upperTabId = upperTabId,
            lowerTabId = lowerTabId,
            dividerFraction = DEFAULT_DIVIDER_FRACTION,
            previousActiveTabId = previousActiveTabId,
            focusedPane = SplitPane.LOWER,
            controlsExpanded = false
        )
    }

    fun swap(): SplitScreenState {
        if (!active) return this
        val nextFocused = when (focusedPane) {
            SplitPane.UPPER -> SplitPane.LOWER
            SplitPane.LOWER -> SplitPane.UPPER
        }
        return copy(
            upperTabId = lowerTabId,
            lowerTabId = upperTabId,
            focusedPane = nextFocused
        )
    }

    fun updateDividerFraction(rawFraction: Float): SplitScreenState {
        if (!active || rawFraction.isNaN()) return this
        return copy(
            dividerFraction = rawFraction.coerceIn(MIN_DIVIDER_FRACTION, MAX_DIVIDER_FRACTION)
        )
    }

    fun focusPane(pane: SplitPane): SplitScreenState {
        if (!active) return this
        return if (focusedPane == pane) this else copy(focusedPane = pane)
    }

    fun focusTabIfPresent(tabId: Long): SplitScreenState {
        val pane = paneForTab(tabId) ?: return this
        return focusPane(pane)
    }

    fun toggleControls(): SplitScreenState {
        if (!active) return this
        return copy(controlsExpanded = !controlsExpanded)
    }

    fun hideControls(): SplitScreenState {
        if (!controlsExpanded) return this
        return copy(controlsExpanded = false)
    }

    /**
     * Closes split screen and returns the next state alongside the tab ID
     * that should become active in full-screen layout.
     */
    fun close(remainingTabIds: Set<Long>): Pair<SplitScreenState, Long?> {
        if (!active) return this to null
        val preferred = listOf(previousActiveTabId, upperTabId, lowerTabId)
            .firstOrNull { it != INVALID_TAB_ID && it in remainingTabIds }
            ?: remainingTabIds.firstOrNull()
        return SplitScreenState() to preferred
    }

    /**
     * Ensures split screen never references a closed tab ID.
     * Returns updated state and an optional active tab ID to restore if split screen closed.
     */
    fun handleTabClosed(
        closedTabId: Long,
        remainingTabIds: Set<Long>
    ): Pair<SplitScreenState, Long?> {
        if (!active) return this to null
        if (upperTabId != closedTabId && lowerTabId != closedTabId) {
            return this to null
        }
        val survivor = when (closedTabId) {
            upperTabId -> lowerTabId
            else -> upperTabId
        }
        val nextActive = survivor.takeIf { it in remainingTabIds }
            ?: previousActiveTabId.takeIf { it in remainingTabIds }
            ?: remainingTabIds.firstOrNull()
        return SplitScreenState() to nextActive
    }

    companion object {
        const val INVALID_TAB_ID = -1L
        const val DEFAULT_DIVIDER_FRACTION = 0.5f
        const val MIN_DIVIDER_FRACTION = 0.22f
        const val MAX_DIVIDER_FRACTION = 0.78f
    }
}
