package app.breeze.browser

import app.breeze.browser.browser.MultiPartDownloader
import app.breeze.browser.browser.adblock.AdBlockCustomConfig
import app.breeze.browser.browser.adblock.BuiltInFilterLists
import app.breeze.browser.browser.adblock.FilterSubscriptionManager
import app.breeze.browser.data.BreezeSoundEffects
import app.breeze.browser.data.BreezeSoundEvent
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.CustomizationSubSection
import app.breeze.browser.data.DownloadItem
import app.breeze.browser.data.PROFILE_WALLPAPER_PRESETS
import app.breeze.browser.data.SoundSettingsState
import app.breeze.browser.data.ToolbarCustomizationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BreezeUpgradesTest {

    @Test
    fun soundSettingsDefaultsAndEventMapping() {
        val defaults = SoundSettingsState()
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.HOME_SWIPE_SEARCH, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.DOWNLOAD_COMPLETE, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.DOWNLOAD_START, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.PAGE_SWIPE_REFRESH, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAB_CLOSE, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAB_SWIPE, defaults))
        assertFalse(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAP, defaults))

        val tapEnabled = defaults.copy(tapSound = true, tabCloseSound = false)
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAP, tapEnabled))
        assertFalse(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAB_CLOSE, tapEnabled))
        assertTrue(CustomizationSubSection.entries.contains(CustomizationSubSection.SOUND))
    }

    @Test
    fun filterCatalogIsEnglishAndIndiaOrderedStrongestFirstAndDisabledByDefault() {
        val subs = FilterSubscriptionManager.defaultBuiltInSubscriptions()
        assertEquals(9, subs.size)
        assertEquals("builtin_easylist", subs.first().id)
        assertTrue(subs.all { !it.enabled })
        val ids = subs.map { it.id }
        assertTrue(ids.any { it.contains("indian", ignoreCase = true) || it.contains("india", ignoreCase = true) })
        assertFalse(ids.any { it.contains("german", ignoreCase = true) || it.contains("french", ignoreCase = true) || it.contains("china", ignoreCase = true) })
    }

    @Test
    fun monochromeWallpaperPresetExists() {
        assertTrue(PROFILE_WALLPAPER_PRESETS.any { it.id == "monochrome" })
    }

    @Test
    fun redirectPopupAlertEnabledByDefault() {
        assertTrue(AdBlockCustomConfig().redirectPopupAlertEnabled)
    }

    @Test
    fun downloadItemRefererAndPausedActiveState() {
        val item = DownloadItem(
            id = 42L,
            fileName = "sample.mp4",
            url = "https://example.com/sample.mp4",
            systemDownloadId = -1L,
            createdAt = 1L,
            mimeType = "video/mp4",
            status = DownloadItem.STATUS_PAUSED
        )
        assertEquals("", item.referer)
        assertFalse(item.isRunning)
        assertTrue(item.isActiveTabEntry)
    }

    @Test
    fun popunderRedirectHostListIsExpanded() {
        assertTrue(
            "Expected expanded popunder redirect host set, got ${BuiltInFilterLists.HIGH_CONFIDENCE_POPUNDER_REDIRECT_HOSTS.size}",
            BuiltInFilterLists.HIGH_CONFIDENCE_POPUNDER_REDIRECT_HOSTS.size >= 25
        )
    }

    @Test
    fun singleDefaultProfileHasNoPresetWallpaper() {
        assertEquals(1, BrowserProfile.defaultProfiles.size)
        assertEquals(BrowserProfile.PERSONAL.id, BrowserProfile.defaultProfiles.first().id)
        assertEquals("none", BrowserProfile.PERSONAL.wallpaperPreset)
    }

    @Test
    fun toolbarCustomizationAndParentTabDefaults() {
        val tc = ToolbarCustomizationState()
        assertFalse(tc.showNewTabIcon)
        assertFalse(tc.showReloadIcon)
        assertFalse(tc.showFavoriteIcon)

        val tab = BrowserTab(id = 1L)
        assertNull(tab.parentTabId)
        val child = BrowserTab(id = 2L, url = "https://letterboxd.com", parentTabId = tab.id)
        assertEquals(1L, child.parentTabId)
    }

    @Test
    fun soundEffectsSynthesizeNonEmptyWaveforms() {
        for (event in BreezeSoundEvent.entries) {
            val pcm = BreezeSoundEffects.synthesizeEvent(event)
            assertTrue("Expected non-empty PCM for $event", pcm.isNotEmpty())
            assertTrue("Expected audible peak for $event", pcm.any { kotlin.math.abs(it.toInt()) > 500 })
        }
    }

    @Test
    fun splitFileNameAndExtHandlesFilesUrlsAndMimeFallbacks() {
        val (base1, ext1) = MultiPartDownloader.splitFileNameAndExt("abc.mp3")
        assertEquals("abc", base1)
        assertEquals("mp3", ext1)

        val (base2, ext2) = MultiPartDownloader.splitFileNameAndExt(
            rawName = "",
            url = "https://cdn.example.com/videos/movie%20night.mkv?token=123#top",
            mimeType = ""
        )
        assertEquals("movie night", base2)
        assertEquals("mkv", ext2)

        val (base3, ext3) = MultiPartDownloader.splitFileNameAndExt(
            rawName = "cover_art",
            url = "https://cdn.example.com/media/12345",
            mimeType = "image/png"
        )
        assertEquals("cover_art", base3)
        assertEquals("png", ext3)

        val (base4, ext4) = MultiPartDownloader.splitFileNameAndExt(
            rawName = "episode",
            url = "https://cdn.example.com/stream",
            mimeType = "video/x-matroska"
        )
        assertEquals("episode", base4)
        assertEquals("mkv", ext4)

        val (base5, ext5) = MultiPartDownloader.splitFileNameAndExt(
            rawName = "song",
            url = "https://cdn.example.com/audio",
            mimeType = "audio/mpeg"
        )
        assertEquals("song", base5)
        assertEquals("mp3", ext5)
    }

    @Test
    fun configuredDefaultsMatchRequestedBreezeDefaults() {
        val downloadDefaults = app.breeze.browser.data.DownloadSettingsState()
        assertEquals(app.breeze.browser.data.DuplicatePolicy.ALWAYS_ASK, downloadDefaults.duplicatePolicy)
        assertTrue(downloadDefaults.grabberDisableImages)
        assertTrue(downloadDefaults.grabberDisableAudio)
        assertTrue(downloadDefaults.grabberDisableDocuments)
        assertTrue(downloadDefaults.grabberDisableFiles)

        val homeDefaults = app.breeze.browser.data.HomeCustomizationState()
        assertFalse(homeDefaults.showMicIcon)
        assertFalse(homeDefaults.showLensIcon)
        assertFalse(homeDefaults.showRecentActivity)
        assertEquals(app.breeze.browser.data.TileLayoutStyle.PILL, homeDefaults.shortcutsLayout)
        assertTrue(homeDefaults.shortcutsColored)
        assertEquals(
            listOf(
                app.breeze.browser.data.HomeShortcutId.DOWNLOADS,
                app.breeze.browser.data.HomeShortcutId.SETTINGS,
                app.breeze.browser.data.HomeShortcutId.INCOGNITO,
                app.breeze.browser.data.HomeShortcutId.VIDEO_PLAYER,
                app.breeze.browser.data.HomeShortcutId.BOOKMARKS
            ),
            homeDefaults.enabledShortcuts
        )

        assertEquals(1.0f, app.breeze.browser.ui.theme.ThemeTintMath.DEFAULT_INTENSITY, 0.0001f)
    }

    @Test
    fun mediaGrabberDefaultSettingsKeepOnlyVideoItems() {
        val items = listOfNotNull(
            MultiPartDownloader.buildMediaItem("https://cdn.example.com/clip.mp4", "clip.mp4", 2048L),
            MultiPartDownloader.buildMediaItem("https://cdn.example.com/track.mp3", "track.mp3", 1024L),
            MultiPartDownloader.buildMediaItem("https://cdn.example.com/photo.jpg", "photo.jpg", 512L),
            MultiPartDownloader.buildMediaItem("https://cdn.example.com/doc.pdf", "doc.pdf", 4096L),
            MultiPartDownloader.buildMediaItem("https://cdn.example.com/archive.zip", "archive.zip", 8192L)
        )
        val filtered = MultiPartDownloader.filterItems(items, app.breeze.browser.data.DownloadSettingsState())
        assertEquals(1, filtered.size)
        assertEquals(app.breeze.browser.data.GrabberCategory.VIDEO, filtered.first().category)
        assertEquals(".mp4", filtered.first().extension)
    }
}


