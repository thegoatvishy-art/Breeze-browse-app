package app.breeze.browser.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.ui.components.computeMomentumTabSteps
import app.breeze.browser.ui.components.resolveClampedTargetTabIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TabPreviewAndMomentumTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        TabPreviewCache.clear(context, "personal")
        TabPreviewCache.awaitIoForTests()
        File(context.filesDir, "tab_previews").deleteRecursively()
    }

    @After
    fun tearDown() {
        TabPreviewCache.clear(context, "personal")
        TabPreviewCache.awaitIoForTests()
        File(context.filesDir, "tab_previews").deleteRecursively()
    }

    @Test
    fun normalTabPreviewPersistsToDiskAndRestoresAfterMemoryClear() {
        val bmp = Bitmap.createBitmap(120, 180, Bitmap.Config.RGB_565).apply {
            eraseColor(Color.rgb(32, 96, 210))
        }
        assertTrue(
            TabPreviewCache.persistBitmapSync(
                context = context,
                profileId = "personal",
                tabId = 101L,
                bitmap = bmp,
                isIncognito = false
            )
        )
        val previewFile = TabPreviewCache.previewFile(context, "personal", 101L)
        assertTrue(previewFile.exists())
        assertTrue(previewFile.length() > 100L)

        // Simulate app process kill / memory eviction (RAM cleared only)
        TabPreviewCache.clear()
        assertNull(TabPreviewCache.get(101L))

        val loaded = TabPreviewCache.preloadProfileSync(
            context = context,
            profileId = "personal",
            normalNonHomeTabIds = setOf(101L)
        )
        assertEquals(1, loaded)
        assertNotNull(TabPreviewCache.get(101L))
    }

    @Test
    fun incognitoPreviewNeverPersistsToDiskAndPurgesStaleFile() {
        val bmp = Bitmap.createBitmap(100, 140, Bitmap.Config.RGB_565).apply {
            eraseColor(Color.BLACK)
        }
        val file = TabPreviewCache.previewFile(context, "personal", 202L).apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        assertTrue(file.exists())

        val persisted = TabPreviewCache.persistBitmapSync(
            context = context,
            profileId = "personal",
            tabId = 202L,
            bitmap = bmp,
            isIncognito = true
        )
        assertFalse(persisted)
        assertFalse("Incognito preview must never remain on disk", file.exists())
    }

    @Test
    fun preloadProfileSyncRemovesOrphanAndTmpPreviewFiles() {
        val dir = TabPreviewCache.previewDir(context, "personal").apply { mkdirs() }
        val tmpFile = File(dir, "tab_99.jpg.tmp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val orphanFile = File(dir, "tab_777.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }

        val loaded = TabPreviewCache.preloadProfileSync(
            context = context,
            profileId = "personal",
            normalNonHomeTabIds = setOf(101L)
        )
        assertEquals(0, loaded)
        assertFalse(tmpFile.exists())
        assertFalse(orphanFile.exists())
    }

    @Test
    fun momentumTabStepsScaleSmoothlyWithVelocityRespectDeadzoneAndClampBounds() {
        val density = 3f
        val thresholdPx = 42f * density

        // Tiny accidental tap/jitter below deadzone -> 0 steps
        val jitter = computeMomentumTabSteps(
            totalDragPx = 8f * density,
            velocityXPxPerSec = 100f * density,
            swipeThresholdPx = thresholdPx,
            densityPxPerDp = density
        )
        assertEquals(0, jitter.direction)
        assertEquals(0, jitter.stepCount)

        // Gentle intentional drag right -> 1 tab backward (-1)
        val gentleRight = computeMomentumTabSteps(
            totalDragPx = 70f * density,
            velocityXPxPerSec = 320f * density,
            swipeThresholdPx = thresholdPx,
            densityPxPerDp = density
        )
        assertEquals(-1, gentleRight.direction)
        assertEquals(1, gentleRight.stepCount)

        // Fast left fling -> multiple tabs forward (+1, > 1 step)
        val fastLeft = computeMomentumTabSteps(
            totalDragPx = -180f * density,
            velocityXPxPerSec = -2400f * density,
            swipeThresholdPx = thresholdPx,
            densityPxPerDp = density
        )
        assertEquals(1, fastLeft.direction)
        assertTrue("Expected multi-tab step count for fast fling, got ${fastLeft.stepCount}", fastLeft.stepCount >= 3)

        // Clamping at boundaries without unexpected overflow
        assertEquals(0, resolveClampedTargetTabIndex(currentIndex = 1, direction = -1, steps = 5, tabCount = 8))
        assertEquals(7, resolveClampedTargetTabIndex(currentIndex = 5, direction = 1, steps = 6, tabCount = 8))
        assertEquals(4, resolveClampedTargetTabIndex(currentIndex = 2, direction = 1, steps = 2, tabCount = 8))
    }
}
