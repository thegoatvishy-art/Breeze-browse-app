package app.breeze.browser

import app.breeze.browser.data.BlockedElementRule
import app.breeze.browser.data.ElementPickerState
import app.breeze.browser.data.PickedElementBox
import app.breeze.browser.data.SecurityIconStatus
import app.breeze.browser.data.mergeUniqueBlockedElementRules
import app.breeze.browser.data.resolveSecurityIconStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityIconAndElementPickerTest {

    @Test
    fun resolveSecurityIconStatus_homeIsNeutral() {
        val status = resolveSecurityIconStatus(
            isHome = true,
            isHttps = true,
            mixedContentCount = 0,
            mixedContentBlockedCount = 0,
            sslWarningCount = 0,
            isProtectionActive = true
        )
        assertEquals(SecurityIconStatus.NEUTRAL, status)
    }

    @Test
    fun resolveSecurityIconStatus_cleanHttpsWithProtectionIsSecure() {
        val status = resolveSecurityIconStatus(
            isHome = false,
            isHttps = true,
            mixedContentCount = 0,
            mixedContentBlockedCount = 0,
            sslWarningCount = 0,
            isProtectionActive = true
        )
        assertEquals(SecurityIconStatus.SECURE, status)
    }

    @Test
    fun resolveSecurityIconStatus_httpIsInsecure() {
        val status = resolveSecurityIconStatus(
            isHome = false,
            isHttps = false,
            mixedContentCount = 0,
            mixedContentBlockedCount = 0,
            sslWarningCount = 0,
            isProtectionActive = true
        )
        assertEquals(SecurityIconStatus.INSECURE, status)
    }

    @Test
    fun resolveSecurityIconStatus_sslWarningIsInsecureEvenOnHttps() {
        val status = resolveSecurityIconStatus(
            isHome = false,
            isHttps = true,
            mixedContentCount = 0,
            mixedContentBlockedCount = 0,
            sslWarningCount = 1,
            isProtectionActive = true
        )
        assertEquals(SecurityIconStatus.INSECURE, status)
    }

    @Test
    fun resolveSecurityIconStatus_mixedContentOrPausedProtectionIsWarning() {
        assertEquals(
            SecurityIconStatus.WARNING,
            resolveSecurityIconStatus(
                isHome = false,
                isHttps = true,
                mixedContentCount = 2,
                mixedContentBlockedCount = 0,
                sslWarningCount = 0,
                isProtectionActive = true
            )
        )
        assertEquals(
            SecurityIconStatus.WARNING,
            resolveSecurityIconStatus(
                isHome = false,
                isHttps = true,
                mixedContentCount = 0,
                mixedContentBlockedCount = 1,
                sslWarningCount = 0,
                isProtectionActive = true
            )
        )
        assertEquals(
            SecurityIconStatus.WARNING,
            resolveSecurityIconStatus(
                isHome = false,
                isHttps = true,
                mixedContentCount = 0,
                mixedContentBlockedCount = 0,
                sslWarningCount = 0,
                isProtectionActive = false
            )
        )
    }

    @Test
    fun elementPickerState_emptyHasZeroSelection() {
        val state = ElementPickerState()
        assertEquals(0, state.selectedCount)
        assertTrue(state.selectedSelectors.isEmpty())
        assertTrue(state.displayBoxes.isEmpty())
    }

    @Test
    fun elementPickerState_singleFallbackUsesPrimaryFields() {
        val state = ElementPickerState(
            selector = "#banner",
            tagName = "div",
            left = 0.1f,
            top = 0.2f,
            width = 0.8f,
            height = 0.15f
        )
        assertEquals(1, state.selectedCount)
        assertEquals(listOf("#banner"), state.selectedSelectors)
        assertEquals(1, state.displayBoxes.size)
        assertEquals("#banner", state.displayBoxes.first().selector)
    }

    @Test
    fun elementPickerState_multiSelectionDeduplicatesSelectors() {
        val boxes = listOf(
            PickedElementBox("#ad-top", "div", 0f, 0f, 1f, 0.1f),
            PickedElementBox(".promo", "section", 0f, 0.4f, 1f, 0.2f),
            PickedElementBox("#ad-top", "div", 0f, 0f, 1f, 0.1f)
        )
        val state = ElementPickerState(selectedElements = boxes, canUndo = true, canRedo = false)
        assertEquals(3, state.selectedCount)
        assertEquals(listOf("#ad-top", ".promo"), state.selectedSelectors)
        assertEquals(3, state.displayBoxes.size)
    }

    @Test
    fun mergeUniqueBlockedElementRules_deduplicatesWithinBatchAndAgainstExistingHost() {
        var nextId = 1
        val existing = listOf(
            BlockedElementRule("el_0", "example.com", "#existing", 100L),
            BlockedElementRule("el_other", "other.com", "#new-a", 100L)
        )
        val (merged, addedCount) = mergeUniqueBlockedElementRules(
            existingRules = existing,
            host = "Example.COM",
            selectors = listOf("#existing", "#new-a", "   ", "#new-b", "#new-a"),
            nowMs = 200L,
            idProvider = { "el_${nextId++}" }
        )
        assertEquals(2, addedCount)
        assertEquals(4, merged.size)
        val exampleSelectors = merged.filter { it.host == "example.com" }.map { it.cssSelector }.toSet()
        assertEquals(setOf("#existing", "#new-a", "#new-b"), exampleSelectors)
        assertTrue(merged.any { it.host == "other.com" && it.cssSelector == "#new-a" })
    }
}
