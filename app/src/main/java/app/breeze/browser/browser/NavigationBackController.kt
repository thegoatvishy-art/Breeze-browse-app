package app.breeze.browser.browser

import app.breeze.browser.browser.adblock.BuiltInFilterLists
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.TabProvenance
import java.net.URI
import java.util.Locale

data class TabHistoryEntry(
    val url: String,
    val host: String = canonicalNavigationHost(url),
    val isRedirectHop: Boolean = false,
    val isSpaEntry: Boolean = false
)

data class BackHistorySnapshot(
    val currentIndex: Int,
    val entries: List<TabHistoryEntry>
) {
    val canGoBack: Boolean
        get() = currentIndex > 0 && entries.isNotEmpty()
}

sealed class BackNavigationAction {
    data class GoBackInWebView(
        val steps: Int,
        val targetUrl: String,
        val skippedRedirectUrls: List<String> = emptyList()
    ) : BackNavigationAction()

    data class ClosePopupAndRestoreOpener(
        val popupTabId: Long,
        val openerTabId: Long
    ) : BackNavigationAction()

    data class CloseOrphanedPopup(
        val popupTabId: Long,
        val fallbackTabId: Long?
    ) : BackNavigationAction()

    data class ReturnToParentTab(
        val childTabId: Long,
        val parentTabId: Long
    ) : BackNavigationAction()

    data object GoHome : BackNavigationAction()
    data object NoOpAtRootHome : BackNavigationAction()
}

/**
 * Per-tab redirect-chain, popup landing, SPA history, and bounce-protection tracker.
 * Runs in pure Kotlin (unit-testable on JVM without WebView).
 */
class TabRedirectTracker(
    val tabId: Long,
    val provenance: TabProvenance = TabProvenance.USER_ENTERED,
    val openerTabId: Long? = null,
    private val createdAtMs: Long = 0L
) {
    data class NavigationHopRecord(
        val url: String,
        val host: String,
        val startedAtMs: Long,
        var committedAtMs: Long = 0L,
        var isRedirectHop: Boolean = false,
        var hasUserGesture: Boolean = false,
        var isSpaEntry: Boolean = false
    )

    private val hops = ArrayList<NavigationHopRecord>(16)
    private val redirectUrls = LinkedHashSet<String>()
    private val suppressedAutoBounceUrls = HashMap<String, Long>()

    private var lastTouchAtMs: Long = 0L
    private var lastConsumedTouchAtMs: Long = -1L
    private var lastCommittedAtMs: Long = 0L
    private var lastCommittedHost: String = ""
    private var hasDeliberatePostSettleNavigation: Boolean = false

    fun onUserTouch(nowMs: Long) {
        lastTouchAtMs = nowMs
    }

    fun hasRecentUserTouch(nowMs: Long, windowMs: Long = USER_GESTURE_WINDOW_MS): Boolean {
        return lastTouchAtMs > 0L && (nowMs - lastTouchAtMs) in 0L..windowMs
    }

    fun recordSuppressedBounceTargets(urls: List<String>, nowMs: Long, ttlMs: Long = BOUNCE_SUPPRESS_TTL_MS) {
        val expiry = nowMs + ttlMs
        urls.forEach { raw ->
            val norm = normalizeUrlKey(raw)
            if (norm.isNotEmpty()) {
                suppressedAutoBounceUrls[norm] = expiry
            }
        }
    }

    fun shouldSuppressAutoBounce(url: String, hasUserGesture: Boolean, nowMs: Long): Boolean {
        if (hasUserGesture || hasRecentUserTouch(nowMs, 900L)) return false
        val norm = normalizeUrlKey(url)
        val expiry = suppressedAutoBounceUrls[norm] ?: return false
        if (nowMs <= expiry) return true
        suppressedAutoBounceUrls.remove(norm)
        return false
    }

    fun onNavigationStarting(
        url: String,
        isRedirect: Boolean,
        hasUserGesture: Boolean,
        isKnownAdOrShortener: Boolean,
        nowMs: Long
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty() || cleanUrl.startsWith("about:")) return
        val host = canonicalNavigationHost(cleanUrl)
        val previous = hops.lastOrNull()
        val hasFreshUnconsumedTouch = lastTouchAtMs > lastConsumedTouchAtMs &&
            hasRecentUserTouch(nowMs)
        val hasFreshTouchAfterPrevious = previous == null ||
            lastTouchAtMs > previous.startedAtMs ||
            (hasUserGesture && (nowMs - previous.startedAtMs) > REDIRECT_BOUNCE_WINDOW_MS)
        val effectiveGesture = !isRedirect && (
            hasFreshUnconsumedTouch ||
                (hasUserGesture && hasFreshTouchAfterPrevious)
            )
        if (effectiveGesture && lastTouchAtMs > 0L) {
            lastConsumedTouchAtMs = lastTouchAtMs
        }

        val rapidCrossHostBounce = previous != null &&
            previous.host.isNotEmpty() &&
            host.isNotEmpty() &&
            !sameRegistrableSite(previous.host, host) &&
            (nowMs - previous.startedAtMs) in 0L..REDIRECT_BOUNCE_WINDOW_MS &&
            !effectiveGesture

        val isTrapHop = isRedirect || isKnownAdOrShortener || rapidCrossHostBounce
        if (isTrapHop) {
            redirectUrls.add(normalizeUrlKey(cleanUrl))
            // If the previous hop bounced away before settling (< 2.4s) without another user touch after it started,
            // it was an intermediate hop in this redirect chain rather than a settled destination page.
            if (previous != null &&
                hops.size >= 2 &&
                (nowMs - previous.startedAtMs) in 0L..REDIRECT_BOUNCE_WINDOW_MS &&
                lastTouchAtMs <= previous.startedAtMs
            ) {
                previous.isRedirectHop = true
                redirectUrls.add(normalizeUrlKey(previous.url))
            }
        }

        if (provenance == TabProvenance.POPUP_WINDOW &&
            !isTrapHop &&
            effectiveGesture &&
            createdAtMs > 0L &&
            (nowMs - createdAtMs) >= SETTLE_WINDOW_MS &&
            hops.isNotEmpty()
        ) {
            hasDeliberatePostSettleNavigation = true
        }

        hops.add(
            NavigationHopRecord(
                url = cleanUrl,
                host = host,
                startedAtMs = nowMs,
                isRedirectHop = isTrapHop,
                hasUserGesture = effectiveGesture
            )
        )
        if (hops.size > MAX_TRACKED_HOPS) {
            hops.removeAt(0)
        }
    }

    fun onPageCommitted(url: String, isSpaUpdate: Boolean, nowMs: Long) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty() || cleanUrl.startsWith("about:")) return
        val host = canonicalNavigationHost(cleanUrl)

        val existing = hops.lastOrNull { normalizeUrlKey(it.url) == normalizeUrlKey(cleanUrl) }
        if (existing != null) {
            existing.committedAtMs = nowMs
            if (isSpaUpdate) existing.isSpaEntry = true
        } else {
            val previous = hops.lastOrNull()
            val hasFreshTouch = lastTouchAtMs > lastConsumedTouchAtMs && hasRecentUserTouch(nowMs)
            val rapidClientRedirect = previous != null &&
                !isSpaUpdate &&
                lastCommittedAtMs > 0L &&
                (nowMs - lastCommittedAtMs) in 0L..REDIRECT_BOUNCE_WINDOW_MS &&
                !hasFreshTouch &&
                host.isNotEmpty() &&
                lastCommittedHost.isNotEmpty() &&
                !sameRegistrableSite(lastCommittedHost, host)

            val isKnownAd = isKnownAdRedirectHost(host)
            val isTrap = rapidClientRedirect || isKnownAd
            if (rapidClientRedirect && previous != null && hops.size >= 2) {
                previous.isRedirectHop = true
                redirectUrls.add(normalizeUrlKey(previous.url))
            }
            if (isTrap) {
                redirectUrls.add(normalizeUrlKey(cleanUrl))
            }
            val spaGesture = isSpaUpdate && hasRecentUserTouch(nowMs)
            if (spaGesture && lastTouchAtMs > 0L) {
                lastConsumedTouchAtMs = lastTouchAtMs
            }
            if (provenance == TabProvenance.POPUP_WINDOW &&
                spaGesture &&
                createdAtMs > 0L &&
                (nowMs - createdAtMs) >= SETTLE_WINDOW_MS
            ) {
                hasDeliberatePostSettleNavigation = true
            }
            hops.add(
                NavigationHopRecord(
                    url = cleanUrl,
                    host = host,
                    startedAtMs = nowMs,
                    committedAtMs = nowMs,
                    isRedirectHop = isTrap,
                    hasUserGesture = hasFreshTouch || spaGesture,
                    isSpaEntry = isSpaUpdate
                )
            )
            if (hops.size > MAX_TRACKED_HOPS) {
                hops.removeAt(0)
            }
        }
        lastCommittedAtMs = nowMs
        if (host.isNotEmpty()) lastCommittedHost = host
    }

    fun isUrlMarkedRedirectHop(url: String): Boolean {
        val norm = normalizeUrlKey(url)
        if (norm.isEmpty()) return false
        if (norm in redirectUrls) return true
        val host = canonicalNavigationHost(url)
        return isKnownAdRedirectHost(host)
    }

    fun hasUserSettledBeyondInitialPopupChain(snapshot: BackHistorySnapshot): Boolean {
        if (!hasDeliberatePostSettleNavigation) return false
        // Must have at least 2 distinct non-redirect entries to step back inside the popup itself
        val safeIndices = (0 until snapshot.currentIndex).filter { idx ->
            val entry = snapshot.entries.getOrNull(idx) ?: return@filter false
            !entry.isRedirectHop && !isUrlMarkedRedirectHop(entry.url)
        }
        return safeIndices.isNotEmpty()
    }

    fun onNavigatedBackTo(targetUrl: String, nowMs: Long) {
        val norm = normalizeUrlKey(targetUrl)
        val idx = hops.indexOfLast { normalizeUrlKey(it.url) == norm }
        if (idx >= 0 && idx < hops.lastIndex) {
            val dropped = hops.subList(idx + 1, hops.size).map { it.url }
            recordSuppressedBounceTargets(dropped, nowMs)
        }
    }

    companion object {
        const val USER_GESTURE_WINDOW_MS = 2500L
        const val REDIRECT_BOUNCE_WINDOW_MS = 2400L
        const val SETTLE_WINDOW_MS = 2500L
        const val BOUNCE_SUPPRESS_TTL_MS = 4000L
        private const val MAX_TRACKED_HOPS = 64
    }
}

object BackNavigationController {

    fun resolveBackAction(
        activeTab: BrowserTab,
        allTabs: List<BrowserTab>,
        history: BackHistorySnapshot,
        tracker: TabRedirectTracker? = null
    ): BackNavigationAction {
        if (activeTab.isHome) {
            return BackNavigationAction.NoOpAtRootHome
        }

        val effectiveOpenerId = activeTab.openerTabId ?: activeTab.parentTabId
        val openerExists = effectiveOpenerId != null &&
            effectiveOpenerId != activeTab.id &&
            allTabs.any { it.id == effectiveOpenerId }

        val entries = history.entries
        val currentIdx = history.currentIndex.coerceAtMost(entries.lastIndex)

        fun isHopSkipped(entry: TabHistoryEntry): Boolean {
            if (entry.url.isBlank() || entry.url.startsWith("about:")) return true
            if (entry.isRedirectHop) return true
            if (isKnownAdRedirectHost(entry.host)) return true
            return tracker?.isUrlMarkedRedirectHop(entry.url) == true
        }

        fun findPreviousSafeIndex(): Pair<Int, List<String>>? {
            if (currentIdx <= 0 || entries.isEmpty()) return null
            val skipped = ArrayList<String>()
            var probe = currentIdx - 1
            while (probe >= 0) {
                val candidate = entries[probe]
                if (!isHopSkipped(candidate)) {
                    return probe to skipped
                }
                if (candidate.url.isNotBlank()) skipped.add(candidate.url)
                probe--
            }
            return null
        }

        // Case 1: Popup / target="_blank" / window.open() child tab
        if (activeTab.provenance == TabProvenance.POPUP_WINDOW) {
            val allowInternalBackInPopup = tracker?.hasUserSettledBeyondInitialPopupChain(history) == true
            val safeTarget = if (allowInternalBackInPopup) findPreviousSafeIndex() else null
            if (safeTarget != null) {
                val (targetIdx, skipped) = safeTarget
                return BackNavigationAction.GoBackInWebView(
                    steps = (currentIdx - targetIdx).coerceAtLeast(1),
                    targetUrl = entries[targetIdx].url,
                    skippedRedirectUrls = skipped
                )
            }
            // If opener tab was manually closed (Scenario G), allow safe internal back if present
            if (!openerExists) {
                val orphanSafe = findPreviousSafeIndex()
                if (orphanSafe != null) {
                    val (targetIdx, skipped) = orphanSafe
                    return BackNavigationAction.GoBackInWebView(
                        steps = (currentIdx - targetIdx).coerceAtLeast(1),
                        targetUrl = entries[targetIdx].url,
                        skippedRedirectUrls = skipped
                    )
                }
                val fallbackId = resolveFallbackTabId(closedTabId = activeTab.id, allTabs = allTabs)
                return BackNavigationAction.CloseOrphanedPopup(
                    popupTabId = activeTab.id,
                    fallbackTabId = fallbackId
                )
            }
            return BackNavigationAction.ClosePopupAndRestoreOpener(
                popupTabId = activeTab.id,
                openerTabId = effectiveOpenerId!!
            )
        }

        // Case 2: Standard tab or deliberate context-menu tab (walk back skipping redirect traps)
        val safeTarget = findPreviousSafeIndex()
        if (safeTarget != null) {
            val (targetIdx, skipped) = safeTarget
            return BackNavigationAction.GoBackInWebView(
                steps = (currentIdx - targetIdx).coerceAtLeast(1),
                targetUrl = entries[targetIdx].url,
                skippedRedirectUrls = skipped
            )
        }

        // Case 3: No safe earlier WebView history exists (e.g. opened at root or all prior entries were redirect hops)
        if (activeTab.provenance == TabProvenance.CONTEXT_MENU_TAB && openerExists) {
            return BackNavigationAction.ReturnToParentTab(
                childTabId = activeTab.id,
                parentTabId = effectiveOpenerId!!
            )
        }

        return BackNavigationAction.GoHome
    }

    /**
     * Chooses which tab becomes active when closing [closedTab].
     * Restores the originating opener tab if closing a popup/child tab whose opener still exists.
     */
    fun resolveTabToActivateAfterClosing(
        closedTab: BrowserTab?,
        wasActive: Boolean,
        remainingTabs: List<BrowserTab>,
        currentActiveTabId: Long
    ): Long? {
        if (remainingTabs.isEmpty()) return null
        if (!wasActive && remainingTabs.any { it.id == currentActiveTabId }) {
            return currentActiveTabId
        }
        if (closedTab != null) {
            val preferredOpenerId = closedTab.openerTabId ?: closedTab.parentTabId
            val shouldRestoreOpener = closedTab.provenance == TabProvenance.POPUP_WINDOW ||
                closedTab.returnToOpenerOnClose
            if (shouldRestoreOpener && preferredOpenerId != null) {
                val opener = remainingTabs.firstOrNull { it.id == preferredOpenerId }
                if (opener != null) return opener.id
            }
            // Fallback to parentTabId if present
            if (preferredOpenerId != null) {
                val parent = remainingTabs.firstOrNull { it.id == preferredOpenerId }
                if (parent != null) return parent.id
            }
        }
        return remainingTabs.firstOrNull { it.id == currentActiveTabId }?.id
            ?: remainingTabs.first().id
    }

    private fun resolveFallbackTabId(closedTabId: Long, allTabs: List<BrowserTab>): Long? {
        val remaining = allTabs.filter { it.id != closedTabId }
        if (remaining.isEmpty()) return null
        val closedIdx = allTabs.indexOfFirst { it.id == closedTabId }
        return if (closedIdx > 0) {
            allTabs.getOrNull(closedIdx - 1)?.id ?: remaining.first().id
        } else {
            remaining.first().id
        }
    }
}

internal fun canonicalNavigationHost(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return ""
    val host = try {
        URI(trimmed).host
    } catch (_: Exception) {
        null
    }.orEmpty().lowercase(Locale.ROOT).removePrefix("www.")
    return host
}

internal fun normalizeUrlKey(url: String): String {
    val t = url.trim()
    if (t.isEmpty()) return ""
    return t.substringBefore('#').trimEnd('/')
}

internal fun sameRegistrableSite(hostA: String, hostB: String): Boolean {
    if (hostA.isBlank() || hostB.isBlank()) return false
    if (hostA == hostB) return true
    return hostA.endsWith(".$hostB") || hostB.endsWith(".$hostA") ||
        registrableBase(hostA) == registrableBase(hostB)
}

private fun registrableBase(host: String): String {
    val parts = host.split('.').filter { it.isNotBlank() }
    return if (parts.size >= 2) parts.takeLast(2).joinToString(".") else host
}

internal fun isKnownAdRedirectHost(host: String): Boolean {
    if (host.isBlank()) return false
    return BuiltInFilterLists.HIGH_CONFIDENCE_POPUNDER_REDIRECT_HOSTS.any { blocked ->
        host == blocked || host.endsWith(".$blocked")
    }
}
