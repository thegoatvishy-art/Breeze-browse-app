package app.breeze.browser.data

/**
 * Pure-Kotlin tab lock and closing policy shared by BreezeBrowserApp and unit tests.
 * Guarantees locked tabs are never closed by individual close actions or Clear All Tabs.
 */
object TabLockPolicy {
    data class CloseResult(
        val remainingTabs: List<BrowserTab>,
        val closedTabIds: List<Long>,
        val nextActiveTabId: Long,
        val blockedByLock: Boolean
    )

    fun toggleLock(tabs: List<BrowserTab>, tabId: Long): List<BrowserTab> =
        tabs.map { if (it.id == tabId) it.copy(isLocked = !it.isLocked) else it }

    fun closeSingle(
        tabs: List<BrowserTab>,
        activeTabId: Long,
        tabId: Long
    ): CloseResult {
        val target = tabs.firstOrNull { it.id == tabId }
            ?: return CloseResult(tabs, emptyList(), activeTabId, blockedByLock = false)
        if (target.isLocked) {
            return CloseResult(tabs, emptyList(), activeTabId, blockedByLock = true)
        }
        val remaining = tabs.filterNot { it.id == tabId }
        val nextActive = when {
            remaining.isEmpty() -> -1L
            remaining.any { it.id == activeTabId } -> activeTabId
            else -> remaining.last().id
        }
        return CloseResult(remaining, listOf(tabId), nextActive, blockedByLock = false)
    }

    fun clearAllUnlocked(
        tabs: List<BrowserTab>,
        activeTabId: Long
    ): CloseResult {
        val remaining = tabs.filter { it.isLocked }
        val closedIds = tabs.filterNot { it.isLocked }.map { it.id }
        val nextActive = when {
            remaining.isEmpty() -> -1L
            remaining.any { it.id == activeTabId } -> activeTabId
            else -> remaining.last().id
        }
        return CloseResult(
            remainingTabs = remaining,
            closedTabIds = closedIds,
            nextActiveTabId = nextActive,
            blockedByLock = closedIds.isEmpty() && remaining.isNotEmpty()
        )
    }
}
