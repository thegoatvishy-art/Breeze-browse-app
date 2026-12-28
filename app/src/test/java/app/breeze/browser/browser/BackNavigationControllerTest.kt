package app.breeze.browser.browser

import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.TabProvenance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackNavigationControllerTest {

    @Test
    fun scenarioA_sameTabAdRedirect_backRestoresOriginalPageAndSuppressesBounce() {
        val redditTab = BrowserTab(
            id = 10L,
            url = "https://letterboxd.com/ad-landing",
            provenance = TabProvenance.USER_ENTERED
        )
        val tracker = TabRedirectTracker(tabId = 10L, provenance = TabProvenance.USER_ENTERED, createdAtMs = 1_000L)
        tracker.onUserTouch(5_000L)
        tracker.onNavigationStarting("https://www.reddit.com/r/movies", isRedirect = false, hasUserGesture = true, isKnownAdOrShortener = false, nowMs = 5_050L)
        tracker.onPageCommitted("https://www.reddit.com/r/movies", isSpaUpdate = false, nowMs = 5_500L)

        // User taps button -> immediate non-gestured ad redirect to ad network -> letterboxd
        tracker.onUserTouch(10_000L)
        tracker.onNavigationStarting("https://popads.net/click?x=1", isRedirect = true, hasUserGesture = false, isKnownAdOrShortener = true, nowMs = 10_200L)
        tracker.onNavigationStarting("https://letterboxd.com/ad-landing", isRedirect = true, hasUserGesture = false, isKnownAdOrShortener = false, nowMs = 10_500L)
        tracker.onPageCommitted("https://letterboxd.com/ad-landing", isSpaUpdate = false, nowMs = 10_900L)

        val history = BackHistorySnapshot(
            currentIndex = 2,
            entries = listOf(
                TabHistoryEntry(url = "https://www.reddit.com/r/movies"),
                TabHistoryEntry(url = "https://popads.net/click?x=1", isRedirectHop = tracker.isUrlMarkedRedirectHop("https://popads.net/click?x=1")),
                TabHistoryEntry(url = "https://letterboxd.com/ad-landing")
            )
        )

        val action = BackNavigationController.resolveBackAction(
            activeTab = redditTab,
            allTabs = listOf(redditTab),
            history = history,
            tracker = tracker
        )

        assertTrue("Expected GoBackInWebView, got $action", action is BackNavigationAction.GoBackInWebView)
        val goBack = action as BackNavigationAction.GoBackInWebView
        assertEquals(2, goBack.steps)
        assertEquals("https://www.reddit.com/r/movies", goBack.targetUrl)

        // Once backed out, immediate automatic re-redirect to Letterboxd should be suppressed cleanly
        tracker.onNavigatedBackTo(goBack.targetUrl, nowMs = 12_000L)
        assertTrue(tracker.shouldSuppressAutoBounce("https://letterboxd.com/ad-landing", hasUserGesture = false, nowMs = 12_500L))
        // Deliberate user click later is NOT suppressed
        assertFalse(tracker.shouldSuppressAutoBounce("https://letterboxd.com/ad-landing", hasUserGesture = true, nowMs = 12_500L))
    }

    @Test
    fun scenarioB_targetBlankPopupTab_backClosesPopupAndRestoresOpener() {
        val redditTab = BrowserTab(id = 1L, url = "https://www.reddit.com/r/android")
        val popupTab = BrowserTab(
            id = 2L,
            url = "https://letterboxd.com/film/dune",
            parentTabId = 1L,
            openerTabId = 1L,
            provenance = TabProvenance.POPUP_WINDOW,
            originSourceUrl = redditTab.url,
            popupCreatedAtMs = 20_000L,
            returnToOpenerOnClose = true
        )
        val tracker = TabRedirectTracker(
            tabId = 2L,
            provenance = TabProvenance.POPUP_WINDOW,
            openerTabId = 1L,
            createdAtMs = 20_000L
        )
        val snapshot = BackHistorySnapshot(
            currentIndex = 0,
            entries = listOf(TabHistoryEntry(url = "https://letterboxd.com/film/dune"))
        )

        val action = BackNavigationController.resolveBackAction(
            activeTab = popupTab,
            allTabs = listOf(redditTab, popupTab),
            history = snapshot,
            tracker = tracker
        )

        assertEquals(
            BackNavigationAction.ClosePopupAndRestoreOpener(popupTabId = 2L, openerTabId = 1L),
            action
        )
    }

    @Test
    fun scenarioC_windowOpenFromAboutBlank_backClosesPopupAndRestoresOpener() {
        val redditTab = BrowserTab(id = 100L, url = "https://www.reddit.com")
        val popupTab = BrowserTab(
            id = 101L,
            url = "https://promo.partner.example/offer",
            parentTabId = 100L,
            openerTabId = 100L,
            provenance = TabProvenance.POPUP_WINDOW,
            originSourceUrl = redditTab.url,
            popupCreatedAtMs = 1_000L,
            returnToOpenerOnClose = true
        )
        val tracker = TabRedirectTracker(
            tabId = 101L,
            provenance = TabProvenance.POPUP_WINDOW,
            openerTabId = 100L,
            createdAtMs = 1_000L
        )
        tracker.onNavigationStarting("about:blank", isRedirect = false, hasUserGesture = true, isKnownAdOrShortener = false, nowMs = 1_050L)
        tracker.onNavigationStarting("https://promo.partner.example/offer", isRedirect = true, hasUserGesture = false, isKnownAdOrShortener = false, nowMs = 1_200L)
        tracker.onPageCommitted("https://promo.partner.example/offer", isSpaUpdate = false, nowMs = 1_500L)

        // Even if WebView keeps about:blank at index 0, popup Back must close popup & return to opener
        val snapshot = BackHistorySnapshot(
            currentIndex = 1,
            entries = listOf(
                TabHistoryEntry(url = "about:blank"),
                TabHistoryEntry(url = "https://promo.partner.example/offer")
            )
        )

        val action = BackNavigationController.resolveBackAction(
            activeTab = popupTab,
            allTabs = listOf(redditTab, popupTab),
            history = snapshot,
            tracker = tracker
        )

        assertEquals(
            BackNavigationAction.ClosePopupAndRestoreOpener(popupTabId = 101L, openerTabId = 100L),
            action
        )
    }

    @Test
    fun scenarioD_multiHopSameTabRedirectChain_singleBackReturnsToOriginSite() {
        val tab = BrowserTab(id = 5L, url = "https://landing.spam.test/final")
        val tracker = TabRedirectTracker(tabId = 5L, provenance = TabProvenance.USER_ENTERED, createdAtMs = 1_000L)
        // User sits on Site A
        tracker.onUserTouch(5_000L)
        tracker.onNavigationStarting("https://site-a.example/article", isRedirect = false, hasUserGesture = true, isKnownAdOrShortener = false, nowMs = 5_100L)
        tracker.onPageCommitted("https://site-a.example/article", isSpaUpdate = false, nowMs = 5_600L)

        // Rapid multi-hop client/server bounce through hop1 -> hop2 -> final without user settling
        tracker.onUserTouch(10_000L)
        tracker.onNavigationStarting("https://hop1.tracker.test/a", isRedirect = false, hasUserGesture = false, isKnownAdOrShortener = false, nowMs = 10_200L)
        tracker.onPageCommitted("https://hop1.tracker.test/a", isSpaUpdate = false, nowMs = 10_500L)
        tracker.onNavigationStarting("https://hop2.clk.test/b", isRedirect = false, hasUserGesture = false, isKnownAdOrShortener = false, nowMs = 10_900L)
        tracker.onPageCommitted("https://hop2.clk.test/b", isSpaUpdate = false, nowMs = 11_100L)
        tracker.onNavigationStarting("https://landing.spam.test/final", isRedirect = true, hasUserGesture = false, isKnownAdOrShortener = false, nowMs = 11_400L)
        tracker.onPageCommitted("https://landing.spam.test/final", isSpaUpdate = false, nowMs = 11_800L)

        val entries = listOf(
            "https://site-a.example/article",
            "https://hop1.tracker.test/a",
            "https://hop2.clk.test/b",
            "https://landing.spam.test/final"
        ).map { u -> TabHistoryEntry(url = u, isRedirectHop = tracker.isUrlMarkedRedirectHop(u)) }

        val action = BackNavigationController.resolveBackAction(
            activeTab = tab,
            allTabs = listOf(tab),
            history = BackHistorySnapshot(currentIndex = 3, entries = entries),
            tracker = tracker
        )

        assertTrue(action is BackNavigationAction.GoBackInWebView)
        val goBack = action as BackNavigationAction.GoBackInWebView
        assertEquals(3, goBack.steps)
        assertEquals("https://site-a.example/article", goBack.targetUrl)
    }

    @Test
    fun scenarioE_popupWithInternalRedirectChain_backClosesPopupAndRestoresReddit() {
        val reddit = BrowserTab(id = 10L, url = "https://www.reddit.com/r/all")
        val popup = BrowserTab(
            id = 11L,
            url = "https://letterboxd.com/promo",
            parentTabId = 10L,
            openerTabId = 10L,
            provenance = TabProvenance.POPUP_WINDOW,
            popupCreatedAtMs = 10_000L,
            returnToOpenerOnClose = true
        )
        val tracker = TabRedirectTracker(
            tabId = 11L,
            provenance = TabProvenance.POPUP_WINDOW,
            openerTabId = 10L,
            createdAtMs = 10_000L
        )
        tracker.onNavigationStarting("https://adtrack.network/r", isRedirect = true, hasUserGesture = false, isKnownAdOrShortener = true, nowMs = 10_100L)
        tracker.onPageCommitted("https://adtrack.network/r", isSpaUpdate = false, nowMs = 10_400L)
        tracker.onNavigationStarting("https://bit.ly/xyz", isRedirect = true, hasUserGesture = false, isKnownAdOrShortener = true, nowMs = 10_700L)
        tracker.onPageCommitted("https://bit.ly/xyz", isSpaUpdate = false, nowMs = 11_000L)
        tracker.onNavigationStarting("https://letterboxd.com/promo", isRedirect = true, hasUserGesture = false, isKnownAdOrShortener = false, nowMs = 11_300L)
        tracker.onPageCommitted("https://letterboxd.com/promo", isSpaUpdate = false, nowMs = 11_600L)

        val entries = listOf(
            "https://adtrack.network/r",
            "https://bit.ly/xyz",
            "https://letterboxd.com/promo"
        ).map { TabHistoryEntry(url = it, isRedirectHop = tracker.isUrlMarkedRedirectHop(it)) }

        val action = BackNavigationController.resolveBackAction(
            activeTab = popup,
            allTabs = listOf(reddit, popup),
            history = BackHistorySnapshot(currentIndex = 2, entries = entries),
            tracker = tracker
        )

        assertEquals(
            BackNavigationAction.ClosePopupAndRestoreOpener(popupTabId = 11L, openerTabId = 10L),
            action
        )
    }

    @Test
    fun scenarioF_manualClosePopupTab_activatesOpenerTabNotUnrelatedFirstTab() {
        val newsTab = BrowserTab(id = 1L, url = "https://news.ycombinator.com")
        val redditTab = BrowserTab(id = 2L, url = "https://www.reddit.com")
        val popupTab = BrowserTab(
            id = 3L,
            url = "https://letterboxd.com",
            parentTabId = 2L,
            openerTabId = 2L,
            provenance = TabProvenance.POPUP_WINDOW,
            returnToOpenerOnClose = true
        )

        val nextTabId = BackNavigationController.resolveTabToActivateAfterClosing(
            closedTab = popupTab,
            wasActive = true,
            remainingTabs = listOf(newsTab, redditTab),
            currentActiveTabId = popupTab.id
        )

        assertEquals(2L, nextTabId)
    }

    @Test
    fun scenarioG_openerManuallyClosed_popupHandlesOrphanedBackSafely() {
        val newsTab = BrowserTab(id = 1L, url = "https://news.ycombinator.com")
        val popupNoHistory = BrowserTab(
            id = 3L,
            url = "https://letterboxd.com",
            parentTabId = 2L, // Reddit tab (id 2) was already closed
            openerTabId = 2L,
            provenance = TabProvenance.POPUP_WINDOW,
            returnToOpenerOnClose = true
        )
        val tracker = TabRedirectTracker(tabId = 3L, provenance = TabProvenance.POPUP_WINDOW, openerTabId = 2L, createdAtMs = 1_000L)

        // When popup has no safe internal back history, orphaned popup closes to valid fallback tab cleanly
        val orphanAction = BackNavigationController.resolveBackAction(
            activeTab = popupNoHistory,
            allTabs = listOf(newsTab, popupNoHistory),
            history = BackHistorySnapshot(currentIndex = 0, entries = listOf(TabHistoryEntry("https://letterboxd.com"))),
            tracker = tracker
        )
        assertEquals(
            BackNavigationAction.CloseOrphanedPopup(popupTabId = 3L, fallbackTabId = 1L),
            orphanAction
        )

        // When popup DOES have safe internal history after opener closed, user can still step back inside popup
        val popupMultiStep = BackHistorySnapshot(
            currentIndex = 1,
            entries = listOf(
                TabHistoryEntry("https://letterboxd.com"),
                TabHistoryEntry("https://letterboxd.com/film/parasite")
            )
        )
        val stepBackAction = BackNavigationController.resolveBackAction(
            activeTab = popupNoHistory,
            allTabs = listOf(newsTab, popupNoHistory),
            history = popupMultiStep,
            tracker = tracker
        )
        assertTrue(stepBackAction is BackNavigationAction.GoBackInWebView)
        assertEquals("https://letterboxd.com", (stepBackAction as BackNavigationAction.GoBackInWebView).targetUrl)
    }

    @Test
    fun scenarioH_multipleSequentialPopupsFromSameParent_backClosesEachBackToParent() {
        val reddit = BrowserTab(id = 10L, url = "https://www.reddit.com")
        val popup1 = BrowserTab(
            id = 20L,
            url = "https://ad1.example",
            parentTabId = 10L,
            openerTabId = 10L,
            provenance = TabProvenance.POPUP_WINDOW,
            returnToOpenerOnClose = true
        )
        val popup2 = BrowserTab(
            id = 21L,
            url = "https://ad2.example",
            parentTabId = 10L,
            openerTabId = 10L,
            provenance = TabProvenance.POPUP_WINDOW,
            returnToOpenerOnClose = true
        )

        val action2 = BackNavigationController.resolveBackAction(
            activeTab = popup2,
            allTabs = listOf(reddit, popup1, popup2),
            history = BackHistorySnapshot(0, listOf(TabHistoryEntry("https://ad2.example"))),
            tracker = null
        )
        assertEquals(BackNavigationAction.ClosePopupAndRestoreOpener(21L, 10L), action2)

        val action1 = BackNavigationController.resolveBackAction(
            activeTab = popup1,
            allTabs = listOf(reddit, popup1),
            history = BackHistorySnapshot(0, listOf(TabHistoryEntry("https://ad1.example"))),
            tracker = null
        )
        assertEquals(BackNavigationAction.ClosePopupAndRestoreOpener(20L, 10L), action1)
    }

    @Test
    fun scenarioI_normalLinkNavigation_stepsBackNormallyWithoutClosingTab() {
        val tab = BrowserTab(id = 30L, url = "https://site-b.example/details", provenance = TabProvenance.USER_ENTERED)
        val tracker = TabRedirectTracker(tabId = 30L, provenance = TabProvenance.USER_ENTERED, createdAtMs = 1_000L)

        // User loads Site A, reads for 5 seconds, taps link deliberately -> Site B
        tracker.onUserTouch(5_000L)
        tracker.onNavigationStarting("https://site-a.example", isRedirect = false, hasUserGesture = true, isKnownAdOrShortener = false, nowMs = 5_020L)
        tracker.onPageCommitted("https://site-a.example", isSpaUpdate = false, nowMs = 5_400L)

        tracker.onUserTouch(12_000L)
        tracker.onNavigationStarting("https://site-b.example/details", isRedirect = false, hasUserGesture = true, isKnownAdOrShortener = false, nowMs = 12_050L)
        tracker.onPageCommitted("https://site-b.example/details", isSpaUpdate = false, nowMs = 12_500L)

        val snapshot = BackHistorySnapshot(
            currentIndex = 1,
            entries = listOf(
                TabHistoryEntry("https://site-a.example"),
                TabHistoryEntry("https://site-b.example/details")
            )
        )
        val action = BackNavigationController.resolveBackAction(tab, listOf(tab), snapshot, tracker)
        assertEquals(
            BackNavigationAction.GoBackInWebView(steps = 1, targetUrl = "https://site-a.example", skippedRedirectUrls = emptyList()),
            action
        )
    }

    @Test
    fun scenarioJ_spaNavigationPushState_backMovesInsideSpaBeforeExitingPage() {
        val tab = BrowserTab(id = 40L, url = "https://www.reddit.com/r/kotlin/comments/123", provenance = TabProvenance.USER_ENTERED)
        val tracker = TabRedirectTracker(tabId = 40L, provenance = TabProvenance.USER_ENTERED, createdAtMs = 1_000L)

        tracker.onUserTouch(5_000L)
        tracker.onNavigationStarting("https://www.reddit.com/r/kotlin", isRedirect = false, hasUserGesture = true, isKnownAdOrShortener = false, nowMs = 5_020L)
        tracker.onPageCommitted("https://www.reddit.com/r/kotlin", isSpaUpdate = false, nowMs = 5_600L)

        // SPA pushState after touching feed item
        tracker.onUserTouch(9_000L)
        tracker.onPageCommitted("https://www.reddit.com/r/kotlin/comments/123", isSpaUpdate = true, nowMs = 9_150L)

        val snapshot = BackHistorySnapshot(
            currentIndex = 1,
            entries = listOf(
                TabHistoryEntry("https://www.reddit.com/r/kotlin"),
                TabHistoryEntry("https://www.reddit.com/r/kotlin/comments/123", isSpaEntry = true)
            )
        )
        val action = BackNavigationController.resolveBackAction(tab, listOf(tab), snapshot, tracker)
        assertEquals(
            BackNavigationAction.GoBackInWebView(steps = 1, targetUrl = "https://www.reddit.com/r/kotlin"),
            action
        )
    }

    @Test
    fun scenarioK_deliberateBrowsingInsidePopup_backNavigatesPopupThenClosesToOpener() {
        val reddit = BrowserTab(id = 50L, url = "https://www.reddit.com")
        val popup = BrowserTab(
            id = 51L,
            url = "https://article.publisher.com/page2",
            parentTabId = 50L,
            openerTabId = 50L,
            provenance = TabProvenance.POPUP_WINDOW,
            popupCreatedAtMs = 10_000L,
            returnToOpenerOnClose = true
        )
        val tracker = TabRedirectTracker(
            tabId = 51L,
            provenance = TabProvenance.POPUP_WINDOW,
            openerTabId = 50L,
            createdAtMs = 10_000L
        )
        // Initial popup land
        tracker.onPageCommitted("https://article.publisher.com/page1", isSpaUpdate = false, nowMs = 10_300L)
        // User settles (> 2.5s) and deliberately taps link to page 2 inside popup
        tracker.onUserTouch(16_000L)
        tracker.onNavigationStarting("https://article.publisher.com/page2", isRedirect = false, hasUserGesture = true, isKnownAdOrShortener = false, nowMs = 16_050L)
        tracker.onPageCommitted("https://article.publisher.com/page2", isSpaUpdate = false, nowMs = 16_400L)

        // Press Back #1: goes back inside popup to page 1
        val snapAtPage2 = BackHistorySnapshot(
            currentIndex = 1,
            entries = listOf(
                TabHistoryEntry("https://article.publisher.com/page1"),
                TabHistoryEntry("https://article.publisher.com/page2")
            )
        )
        val firstBack = BackNavigationController.resolveBackAction(popup, listOf(reddit, popup), snapAtPage2, tracker)
        assertEquals(
            BackNavigationAction.GoBackInWebView(steps = 1, targetUrl = "https://article.publisher.com/page1"),
            firstBack
        )

        // Press Back #2 at popup landing page: closes popup and restores Reddit
        val snapAtPage1 = BackHistorySnapshot(
            currentIndex = 0,
            entries = listOf(
                TabHistoryEntry("https://article.publisher.com/page1"),
                TabHistoryEntry("https://article.publisher.com/page2")
            )
        )
        val secondBack = BackNavigationController.resolveBackAction(popup, listOf(reddit, popup), snapAtPage1, tracker)
        assertEquals(BackNavigationAction.ClosePopupAndRestoreOpener(51L, 50L), secondBack)
    }

    @Test
    fun scenarioL_switchToUnrelatedTabAndReturnToPopup_provenanceStillRestoresOpener() {
        val reddit = BrowserTab(id = 60L, url = "https://www.reddit.com/r/technology")
        val wikipedia = BrowserTab(id = 61L, url = "https://en.wikipedia.org/wiki/Android")
        val popup = BrowserTab(
            id = 62L,
            url = "https://letterboxd.com/film/interstellar",
            parentTabId = 60L,
            openerTabId = 60L,
            provenance = TabProvenance.POPUP_WINDOW,
            originSourceUrl = reddit.url,
            popupCreatedAtMs = 30_000L,
            returnToOpenerOnClose = true
        )
        val tracker = TabRedirectTracker(
            tabId = 62L,
            provenance = TabProvenance.POPUP_WINDOW,
            openerTabId = 60L,
            createdAtMs = 30_000L
        )
        val tabs = listOf(reddit, wikipedia, popup)

        // Even though Wikipedia sits between Reddit and Popup, Back from Popup MUST return to Reddit (id 60), NOT Wikipedia (id 61)
        val action = BackNavigationController.resolveBackAction(
            activeTab = popup,
            allTabs = tabs,
            history = BackHistorySnapshot(0, listOf(TabHistoryEntry(popup.url))),
            tracker = tracker
        )
        assertEquals(BackNavigationAction.ClosePopupAndRestoreOpener(62L, 60L), action)
    }

    @Test
    fun userEnteredNewTabAndHomeTabBehavior_remainsCleanAndUnrelatedToOpenerClosure() {
        val reddit = BrowserTab(id = 70L, url = "https://www.reddit.com")
        val userSearchTab = BrowserTab(
            id = 71L,
            url = "https://www.wikipedia.org",
            parentTabId = null,
            openerTabId = null,
            provenance = TabProvenance.USER_ENTERED
        )
        val action = BackNavigationController.resolveBackAction(
            activeTab = userSearchTab,
            allTabs = listOf(reddit, userSearchTab),
            history = BackHistorySnapshot(0, listOf(TabHistoryEntry("https://www.wikipedia.org"))),
            tracker = null
        )
        // Deliberately opened standalone tab goes Home rather than closing into Reddit
        assertEquals(BackNavigationAction.GoHome, action)

        val homeTab = BrowserTab(id = 72L, url = "", provenance = TabProvenance.HOME)
        assertEquals(
            BackNavigationAction.NoOpAtRootHome,
            BackNavigationController.resolveBackAction(homeTab, listOf(reddit, homeTab), BackHistorySnapshot(-1, emptyList()), null)
        )
    }
}
