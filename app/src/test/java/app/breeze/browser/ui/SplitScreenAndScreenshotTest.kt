package app.breeze.browser.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.SplitPane
import app.breeze.browser.browser.SplitScreenState
import app.breeze.browser.browser.screenshot.LongScreenshotCropBounds
import app.breeze.browser.browser.screenshot.LongScreenshotEngine
import app.breeze.browser.data.BrowserStore
import app.breeze.browser.data.SideWindowCustomizationState
import app.breeze.browser.data.SideWindowOption
import app.breeze.browser.data.SideWindowShortcutId
import kotlinx.coroutines.runBlocking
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SplitScreenAndScreenshotTest {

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

    // --- Step 1: Customizable 3-dot window tiles ---

    @Test
    fun customizationIncludesSplitScreenAndLongScreenshotDefaults() {
        val defaults = SideWindowCustomizationState()
        val visibleOptions = SideWindowOption.orderedVisibleOptions(
            order = defaults.optionOrder,
            hiddenOptions = defaults.hiddenOptions
        )

        assertTrue(SideWindowOption.SPLIT_SCREEN in visibleOptions)
        assertTrue(SideWindowOption.LONG_SCREENSHOT in visibleOptions)
        assertTrue(SideWindowOption.SPLIT_SCREEN.isToggleOption)
        assertFalse(SideWindowOption.LONG_SCREENSHOT.isToggleOption)

        // New shortcuts are available in "Add shortcuts" without displacing the 8 defaults.
        assertEquals(8, defaults.topShortcuts.size)
        assertFalse(SideWindowShortcutId.SPLIT_SCREEN in defaults.topShortcuts)
        assertFalse(SideWindowShortcutId.LONG_SCREENSHOT in defaults.topShortcuts)
        assertTrue(SideWindowShortcutId.SPLIT_SCREEN in SideWindowShortcutId.entries)
        assertTrue(SideWindowShortcutId.LONG_SCREENSHOT in SideWindowShortcutId.entries)
    }

    @Test
    fun customizationPersistsVisibilityAndReorderingForNewTiles() {
        val initial = SideWindowCustomizationState()

        // Hide one default shortcut to open a slot and add Split Screen shortcut.
        val withShortcut = initial
            .toggleShortcutVisibility(SideWindowShortcutId.INCOGNITO, visible = false)
            .addShortcut(SideWindowShortcutId.SPLIT_SCREEN)
            .withOptionOrder(
                listOf(SideWindowOption.LONG_SCREENSHOT, SideWindowOption.SPLIT_SCREEN) +
                    SideWindowOption.entries.filter {
                        it != SideWindowOption.LONG_SCREENSHOT && it != SideWindowOption.SPLIT_SCREEN
                    }
            )
            .copy(hiddenOptions = setOf(SideWindowOption.EXIT))

        store.saveSideWindowCustomization(withShortcut)
        val reloaded = store.loadSideWindowCustomization()

        val visibleShortcuts = reloaded.orderedVisibleShortcuts()
        assertTrue(SideWindowShortcutId.SPLIT_SCREEN in visibleShortcuts)
        assertFalse(SideWindowShortcutId.INCOGNITO in visibleShortcuts)

        val visibleOptions = SideWindowOption.orderedVisibleOptions(
            order = reloaded.optionOrder,
            hiddenOptions = reloaded.hiddenOptions
        )
        assertEquals(SideWindowOption.LONG_SCREENSHOT, visibleOptions[0])
        assertEquals(SideWindowOption.SPLIT_SCREEN, visibleOptions[1])
        assertFalse(SideWindowOption.EXIT in visibleOptions)

        // Reset restores defaults cleanly.
        val reset = reloaded.resetOptionsToDefault().resetShortcutsToDefault()
        assertTrue(SideWindowOption.EXIT !in reset.hiddenOptions)
        assertEquals(8, reset.orderedVisibleShortcuts().size)
    }

    // --- Step 2: Two-tab Split Screen state ---

    @Test
    fun splitScreenActivatesSwapsResizesAndClosesCleanly() {
        val idle = SplitScreenState()
        val active = idle.activate(upperTabId = 10L, lowerTabId = 20L, previousActiveTabId = 10L)

        assertTrue(active.active)
        assertEquals(10L, active.upperTabId)
        assertEquals(20L, active.lowerTabId)
        assertEquals(10L, active.previousActiveTabId)
        assertEquals(SplitScreenState.DEFAULT_DIVIDER_FRACTION, active.dividerFraction, 0.001f)

        // Divider clamping handles out-of-range and NaN safely.
        assertEquals(SplitScreenState.MIN_DIVIDER_FRACTION, active.updateDividerFraction(0.01f).dividerFraction, 0.001f)
        assertEquals(SplitScreenState.MAX_DIVIDER_FRACTION, active.updateDividerFraction(0.99f).dividerFraction, 0.001f)
        assertEquals(0.62f, active.updateDividerFraction(0.62f).dividerFraction, 0.001f)
        assertEquals(0.5f, active.updateDividerFraction(Float.NaN).dividerFraction, 0.001f)

        // Swap exchanges panes and follows focus to the same tab ID.
        val focusedUpper = active.focusPane(SplitPane.UPPER)
        assertEquals(10L, focusedUpper.focusedTabId)
        val swapped = focusedUpper.swap()
        assertEquals(20L, swapped.upperTabId)
        assertEquals(10L, swapped.lowerTabId)
        assertEquals(SplitPane.LOWER, swapped.focusedPane)
        assertEquals(10L, swapped.focusedTabId)

        // Controls toggle & hide work smoothly.
        assertTrue(swapped.toggleControls().controlsExpanded)
        assertFalse(swapped.toggleControls().hideControls().controlsExpanded)

        // Closing returns to previous active tab ID.
        val (closed, restoreTabId) = swapped.close(setOf(10L, 20L))
        assertFalse(closed.active)
        assertEquals(10L, restoreTabId)
    }

    @Test
    fun splitScreenHandlesClosingPaneAndUnrelatedTabsSafely() {
        val active = SplitScreenState().activate(upperTabId = 1L, lowerTabId = 2L, previousActiveTabId = 1L)

        // Closing an unrelated tab leaves split screen intact.
        val (unchanged, nextUnrelated) = active.handleTabClosed(99L, setOf(1L, 2L))
        assertTrue(unchanged.active)
        assertNull(nextUnrelated)

        // Closing upper pane exits split and restores surviving lower tab.
        val (afterClose, survivor) = active.handleTabClosed(1L, setOf(2L))
        assertFalse(afterClose.active)
        assertEquals(2L, survivor)
    }

    // --- Step 3: Long Screenshot capture layout, crop, save & share ---

    @Test
    fun captureLayoutClampsHeightAndDownscalesWithinPixelBudget() {
        val normal = LongScreenshotEngine.computeSafeCaptureLayout(1080, 3200)
        assertEquals(1080, normal.outputWidthPx)
        assertEquals(3200, normal.outputHeightPx)
        assertEquals(1f, normal.scale, 0.001f)
        assertFalse(normal.wasTruncated)

        val ultraTall = LongScreenshotEngine.computeSafeCaptureLayout(
            sourceWidthPx = 1080,
            sourceHeightPx = 30_000,
            maxHeightPx = 14_000,
            maxTotalPixels = 12_000_000L
        )
        assertTrue(ultraTall.wasTruncated)
        assertEquals(14_000, ultraTall.sourceHeightPx)
        assertTrue(ultraTall.outputWidthPx.toLong() * ultraTall.outputHeightPx.toLong() <= 12_500_000L)
        assertTrue(ultraTall.scale < 1f)
    }

    @Test
    fun cropBoundsEnforceMinimumSpanAndCropBitmapAccurately() {
        val initial = LongScreenshotCropBounds()
        assertFalse(initial.isCropped)

        val adjusted = initial.updateTop(0.25f).updateBottom(0.75f)
        assertTrue(adjusted.isCropped)
        val rect = adjusted.computePixelRect(bitmapWidth = 200, bitmapHeight = 1000)
        assertEquals(0, rect.left)
        assertEquals(250, rect.top)
        assertEquals(200, rect.width)
        assertEquals(500, rect.height)

        // Cannot cross handles below MIN_SPAN_FRACTION or produce invalid values on NaN.
        val clampedTop = adjusted.updateTop(0.95f)
        assertTrue(clampedTop.bottomFraction - clampedTop.topFraction >= LongScreenshotCropBounds.MIN_SPAN_FRACTION - 0.001f)
        val clampedBottom = adjusted.updateBottom(0.05f)
        assertTrue(clampedBottom.bottomFraction - clampedBottom.topFraction >= LongScreenshotCropBounds.MIN_SPAN_FRACTION - 0.001f)
        assertEquals(adjusted, adjusted.updateTop(Float.NaN).updateBottom(Float.NaN))

        val src = Bitmap.createBitmap(120, 400, Bitmap.Config.ARGB_8888)
        val cropped = LongScreenshotEngine.cropBitmap(src, LongScreenshotCropBounds(0.25f, 0.75f))
        assertEquals(120, cropped.width)
        assertEquals(200, cropped.height)
        src.recycle()
        cropped.recycle()
    }

    @Test
    fun screenshotFileNameSanitizationAndCacheCleanupWork() {
        val name = LongScreenshotEngine.buildScreenshotFileName("News: Top / Stories?! *2027*", 1_700_000_000_000L)
        assertTrue(name.startsWith("Breeze_News_Top_Stories_2027_"))
        assertTrue(name.endsWith(".png"))
        assertFalse(name.contains("/"))
        assertFalse(name.contains(":"))

        val fallback = LongScreenshotEngine.buildScreenshotFileName("   !!!   ", 1_700_000_000_000L)
        assertTrue(fallback.startsWith("Breeze_page_"))

        val tempDir = File(context.cacheDir, "screenshots_test").apply { mkdirs() }
        val stale = File(tempDir, "old.png").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            setLastModified(1_000L)
        }
        val fresh = File(tempDir, "new.png").apply {
            writeBytes(byteArrayOf(4, 5, 6))
            setLastModified(100_000L)
        }
        LongScreenshotEngine.cleanupOldShareCacheFiles(tempDir, nowMs = 150_000L, maxAgeMs = 100_000L)
        assertFalse(stale.exists())
        assertTrue(fresh.exists())
        tempDir.deleteRecursively()
    }

    @Test
    fun prepareShareScreenshotUriCreatesValidFileInCache() = runBlocking {
        val bmp = Bitmap.createBitmap(80, 160, Bitmap.Config.ARGB_8888)
        val result = LongScreenshotEngine.prepareShareScreenshotUri(context, bmp, "Example Article")
        bmp.recycle()
        assertTrue("Expected share URI success, got ${result.exceptionOrNull()}", result.isSuccess)
        val uri = result.getOrNull()
        assertNotNull(uri)
        assertEquals("content", uri?.scheme)
        assertTrue(uri?.toString()?.contains("fileprovider") == true)
    }

    @Test
    fun publicDownloadsHelperRoutesDefaultAndLegacyDefaultToMainDownloadsFolder() {
        val helper = app.breeze.browser.browser.PublicMediaStorageHelper
        assertEquals("Download", helper.resolveDownloadRelativePath(""))
        assertEquals("Download", helper.resolveDownloadRelativePath("/storage/emulated/0/Download"))
        assertEquals("Download", helper.resolveDownloadRelativePath("/storage/emulated/0/Download/"))
        assertEquals("Download", helper.resolveDownloadRelativePath("/storage/emulated/0/Download/Breeze"))
        assertEquals("Download/Videos", helper.resolveDownloadRelativePath("/storage/emulated/0/Download/Videos"))
        assertEquals("Download", helper.resolveDownloadRelativePath("/storage/emulated/0/Download/../Secret"))

        assertEquals("Downloads", helper.formatDownloadDisplayLocation("Download"))
        assertEquals("Downloads/Videos", helper.formatDownloadDisplayLocation("Download/Videos"))
        assertFalse(helper.needsLegacyWritePermission(context))

        val tmpDir = File(context.cacheDir, "pub_dl_test").apply { mkdirs() }
        File(tmpDir, "clip.mp4").writeText("a")
        val unique = helper.resolveUniquePublicFile(tmpDir, "clip.mp4")
        assertEquals("clip (1).mp4", unique.name)
        tmpDir.deleteRecursively()
    }
}
