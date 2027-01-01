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
        assertFalse(BreezeSoundEffects.isEnabled(BreezeSoundEvent.HOME_SWIPE_SEARCH, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.DOWNLOAD_COMPLETE, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.DOWNLOAD_START, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.PAGE_SWIPE_REFRESH, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAB_CLOSE, defaults))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAB_SWIPE, defaults))
        assertFalse(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAP, defaults))

        val tapEnabled = defaults.copy(tapSound = true, tabCloseSound = false, homeSwipeSearchSound = true)
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAP, tapEnabled))
        assertTrue(BreezeSoundEffects.isEnabled(BreezeSoundEvent.HOME_SWIPE_SEARCH, tapEnabled))
        assertFalse(BreezeSoundEffects.isEnabled(BreezeSoundEvent.TAB_CLOSE, tapEnabled))
        assertTrue(CustomizationSubSection.entries.contains(CustomizationSubSection.SOUND))
    }

    @Test
    fun sideWindowDefaultShortcutsIncludeBackBeforeForward() {
        val defaults = app.breeze.browser.data.SideWindowCustomizationState()
        val backIdx = defaults.topShortcuts.indexOf(app.breeze.browser.data.SideWindowShortcutId.BACK)
        val forwardIdx = defaults.topShortcuts.indexOf(app.breeze.browser.data.SideWindowShortcutId.FORWARD)
        assertTrue("Expected BACK shortcut in default topShortcuts", backIdx >= 0)
        assertTrue("Expected BACK before FORWARD", backIdx < forwardIdx)
        assertEquals(8, defaults.topShortcuts.size)
    }

    @Test
    fun kotlinAdBlockEngineTracksPerHostBlockCounts() {
        val engine = app.breeze.browser.browser.adblock.KotlinAdBlockEngine()
        val initial = engine.siteBlockCountsForHost("example.com")
        assertEquals(0L, initial.adsBlocked)
        assertEquals(0L, initial.trackersBlocked)
        assertEquals(0L, initial.totalBlocked)
    }

    @Test
    fun filterCatalogIsEnglishAndIndiaOrderedStrongestFirstAndEnabledByDefault() {
        val subs = FilterSubscriptionManager.defaultBuiltInSubscriptions()
        assertEquals(9, subs.size)
        assertEquals("builtin_easylist", subs.first().id)
        assertTrue(subs.all { it.enabled })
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
        assertTrue(tc.showMediaGrabberIcon)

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

    @Test
    fun sideWindowDefaultsAreFullHeightAndColoredPillAndTogglesAreContiguouslyGrouped() {
        val defaults = app.breeze.browser.data.SideWindowCustomizationState()
        assertEquals(1.0f, defaults.windowHeightPercent, 0.0001f)
        assertEquals(app.breeze.browser.data.SideWindowShortcutLayout.COLORED, defaults.shortcutLayout)

        val (toggles, actions) = app.breeze.browser.data.SideWindowOption.partitionVisibleOptions(emptySet())
        assertEquals(12, toggles.size)
        assertEquals(11, actions.size)
        assertTrue(app.breeze.browser.data.SideWindowOption.DARK_LIGHT_MODE in toggles)
        assertTrue(app.breeze.browser.data.SideWindowOption.NIGHT_MODE in toggles)
        assertTrue(app.breeze.browser.data.SideWindowOption.TRANSLATE_PAGE in toggles)
        assertTrue(app.breeze.browser.data.SideWindowOption.SPLIT_SCREEN in toggles)
        assertTrue(app.breeze.browser.data.SideWindowOption.LONG_SCREENSHOT in actions)
        assertTrue(toggles.all { it.isToggleOption })
        assertTrue(actions.none { it.isToggleOption })

        // Verify enum declaration itself also places all toggles before all actions
        val all = app.breeze.browser.data.SideWindowOption.entries
        val firstActionIdx = all.indexOfFirst { !it.isToggleOption }
        val lastToggleIdx = all.indexOfLast { it.isToggleOption }
        assertTrue(lastToggleIdx in 0 until firstActionIdx)
    }

    @Test
    fun mediaPreviewLoaderRecognizesRasterImagesAndRejectsNonImageItems() {
        val jpgItem = app.breeze.browser.data.MediaItem(
            url = "https://cdn.example.com/photo.jpg",
            type = "image",
            label = "photo",
            extension = ".jpg",
            category = app.breeze.browser.data.GrabberCategory.IMAGES
        )
        val extensionlessImage = app.breeze.browser.data.MediaItem(
            url = "https://lh3.googleusercontent.com/p/AF1QipN_test=w320-h161",
            type = "Image",
            label = "320x161 image",
            extension = "",
            category = app.breeze.browser.data.GrabberCategory.IMAGES
        )
        val mp4Item = app.breeze.browser.data.MediaItem(
            url = "https://cdn.example.com/video.mp4",
            type = "video",
            label = "video",
            extension = ".mp4",
            category = app.breeze.browser.data.GrabberCategory.VIDEO
        )
        val dataImg = app.breeze.browser.data.MediaItem(
            url = "data:image/png;base64,AAAA",
            type = "file",
            label = "inline",
            extension = "",
            category = app.breeze.browser.data.GrabberCategory.FILE
        )
        assertTrue(app.breeze.browser.data.MediaPreviewLoader.isRasterImageMedia(jpgItem))
        assertTrue(app.breeze.browser.data.MediaPreviewLoader.isRasterImageMedia(extensionlessImage))
        assertFalse(app.breeze.browser.data.MediaPreviewLoader.isRasterImageMedia(mp4Item))
        assertTrue(app.breeze.browser.data.MediaPreviewLoader.isRasterImageMedia(dataImg))
    }

    @Test
    fun mediaGrabberKindHintClassifiesExtensionlessImagesAsImages() {
        val newsImg = MultiPartDownloader.buildMediaItem(
            url = "https://lh3.googleusercontent.com/proxy/abc123=w320-h168",
            label = "320x168 image",
            sizeBytes = 0L,
            kindHint = "image"
        )!!
        assertEquals(app.breeze.browser.data.GrabberCategory.IMAGES, newsImg.category)
        assertEquals("Image", newsImg.type)
        assertTrue(app.breeze.browser.data.MediaPreviewLoader.isRasterImageMedia(newsImg))

        val queryImg = MultiPartDownloader.buildMediaItem(
            url = "https://images.example.com/photo?fm=webp&w=800",
            label = "photo",
            sizeBytes = 0L
        )!!
        assertEquals(app.breeze.browser.data.GrabberCategory.IMAGES, queryImg.category)
        assertEquals(".webp", queryImg.extension)
    }

    @Test
    fun guessFileNameAndSplitIgnoreBinPlaceholdersAndParseHeadersAndMagicBytes() {
        val rfc5987Name = MultiPartDownloader.guessFileName(
            url = "https://cdn.example.com/dl/998877",
            contentDisposition = "attachment; filename*=UTF-8''My%20Movie%202026.mkv",
            mimeType = "application/octet-stream"
        )
        assertEquals("My Movie 2026.mkv", rfc5987Name)

        val s3SignedName = MultiPartDownloader.guessFileName(
            url = "https://cdn.example.com/obj/42?response-content-disposition=attachment%3B%20filename%3D%22episode01.mp4%22&X-Amz-Signature=abc",
            contentDisposition = null,
            mimeType = "application/octet-stream"
        )
        assertEquals("episode01.mp4", s3SignedName)

        val (cleanedBase, cleanedExt) = MultiPartDownloader.splitFileNameAndExt(
            rawName = "downloadfile.bin",
            url = "https://cdn.example.com/video/clip_hd.mp4?token=1",
            mimeType = "application/octet-stream"
        )
        assertEquals("clip_hd", cleanedBase)
        assertEquals("mp4", cleanedExt)

        val (explicitBinBase, explicitBinExt) = MultiPartDownloader.splitFileNameAndExt(
            rawName = "",
            url = "https://cdn.example.com/firmware.bin",
            mimeType = "application/octet-stream"
        )
        assertEquals("firmware", explicitBinBase)
        assertEquals("bin", explicitBinExt)

        val mp4Header = byteArrayOf(0x00, 0x00, 0x00, 0x20, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte())
        assertEquals("mp4", MultiPartDownloader.detectExtensionFromMagicBytes(mp4Header))

        val mkvHeader = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x9F.toByte(), 0x42, 0x82.toByte(), 0x88.toByte(), 'm'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'r'.code.toByte(), 'o'.code.toByte(), 's'.code.toByte(), 'k'.code.toByte(), 'a'.code.toByte())
        assertEquals("mkv", MultiPartDownloader.detectExtensionFromMagicBytes(mkvHeader))
    }
}


