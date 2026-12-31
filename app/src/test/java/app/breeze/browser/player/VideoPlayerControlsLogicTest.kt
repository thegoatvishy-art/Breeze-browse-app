package app.breeze.browser.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlayerControlsLogicTest {

    // ---- Aspect Ratio & Viewport Scaling ----

    @Test
    fun `fit preserves original 16_9 ratio in portrait and landscape`() {
        val portrait = VideoAspectRatioMath.computeViewportLayout(
            containerW = 1080f,
            containerH = 2400f,
            videoWidth = 1920,
            videoHeight = 1080,
            pixelWidthHeightRatio = 1f,
            aspectRatioMode = AspectRatioMode.FIT,
            zoomState = ZoomState()
        )
        assertEquals(1080f, portrait.surfaceWidthPx, 0.5f)
        assertEquals(607.5f, portrait.surfaceHeightPx, 0.5f)
        assertEquals(1f, portrait.scaleX, 0.01f)
        assertEquals(1f, portrait.scaleY, 0.01f)

        val landscape = VideoAspectRatioMath.computeViewportLayout(
            containerW = 2400f,
            containerH = 1080f,
            videoWidth = 1920,
            videoHeight = 1080,
            pixelWidthHeightRatio = 1f,
            aspectRatioMode = AspectRatioMode.FIT,
            zoomState = ZoomState()
        )
        assertEquals(1920f, landscape.surfaceWidthPx, 0.5f)
        assertEquals(1080f, landscape.surfaceHeightPx, 0.5f)
        assertEquals(1f, landscape.scaleX, 0.01f)
        assertEquals(1f, landscape.scaleY, 0.01f)
    }

    @Test
    fun `stretch fills container distorting scales independently`() {
        val portrait = VideoAspectRatioMath.computeViewportLayout(
            containerW = 1080f,
            containerH = 2160f,
            videoWidth = 1920,
            videoHeight = 1080,
            pixelWidthHeightRatio = 1f,
            aspectRatioMode = AspectRatioMode.STRETCH,
            zoomState = ZoomState()
        )
        val renderedW = portrait.surfaceWidthPx * portrait.scaleX
        val renderedH = portrait.surfaceHeightPx * portrait.scaleY
        assertEquals(1080f, renderedW, 1f)
        assertEquals(2160f, renderedH, 1f)
    }

    @Test
    fun `fill covers entire viewport while keeping uniform aspect ratio`() {
        val landscape = VideoAspectRatioMath.computeViewportLayout(
            containerW = 2400f,
            containerH = 1080f,
            videoWidth = 1920,
            videoHeight = 1080,
            pixelWidthHeightRatio = 1f,
            aspectRatioMode = AspectRatioMode.FILL,
            zoomState = ZoomState()
        )
        val renderedW = landscape.surfaceWidthPx * landscape.scaleX
        val renderedH = landscape.surfaceHeightPx * landscape.scaleY
        assertEquals(2400f, renderedW, 1f)
        assertEquals(1350f, renderedH, 1f)
        assertEquals(landscape.scaleX, landscape.scaleY, 0.01f)
    }

    @Test
    fun `explicit 16_9, 4_3, and 21_9 presets transform rendered dimensions immediately`() {
        val videoW = 1280
        val videoH = 960 // natural 4:3
        val containerW = 2000f
        val containerH = 1000f

        val ratio16x9 = VideoAspectRatioMath.computeViewportLayout(
            containerW, containerH, videoW, videoH, 1f, AspectRatioMode.RATIO_16_9, ZoomState()
        )
        assertEquals(
            16f / 9f,
            (ratio16x9.surfaceWidthPx * ratio16x9.scaleX) / (ratio16x9.surfaceHeightPx * ratio16x9.scaleY),
            0.02f
        )

        val ratio4x3 = VideoAspectRatioMath.computeViewportLayout(
            containerW, containerH, videoW, videoH, 1f, AspectRatioMode.RATIO_4_3, ZoomState()
        )
        assertEquals(
            4f / 3f,
            (ratio4x3.surfaceWidthPx * ratio4x3.scaleX) / (ratio4x3.surfaceHeightPx * ratio4x3.scaleY),
            0.02f
        )

        val ratio21x9 = VideoAspectRatioMath.computeViewportLayout(
            containerW, containerH, videoW, videoH, 1f, AspectRatioMode.RATIO_21_9, ZoomState()
        )
        assertEquals(
            21f / 9f,
            (ratio21x9.surfaceWidthPx * ratio21x9.scaleX) / (ratio21x9.surfaceHeightPx * ratio21x9.scaleY),
            0.02f
        )
    }

    @Test
    fun `pixelWidthHeightRatio SAR is respected when computing natural ratio`() {
        val anamorphic = VideoAspectRatioMath.resolveNaturalRatio(
            videoWidth = 720,
            videoHeight = 480,
            pixelWidthHeightRatio = 1.185f,
            fallbackContainerW = 1920f,
            fallbackContainerH = 1080f
        )
        assertEquals((720f * 1.185f) / 480f, anamorphic, 0.01f)
    }

    @Test
    fun `exponential zoom mapping covers 0_25x to 4_00x and multiplies with H_V split`() {
        assertEquals(0.25f, ZoomMath.percentToScale(0f), 0.001f)
        assertEquals(0.50f, ZoomMath.percentToScale(25f), 0.001f)
        assertEquals(1.00f, ZoomMath.percentToScale(50f), 0.001f)
        assertEquals(2.00f, ZoomMath.percentToScale(75f), 0.001f)
        assertEquals(4.00f, ZoomMath.percentToScale(100f), 0.001f)

        assertEquals(50f, ZoomMath.scaleToPercent(1.0f), 0.05f)
        assertEquals(75f, ZoomMath.scaleToPercent(2.0f), 0.05f)

        val combined = ZoomState(
            mode = ZoomMode.INDEPENDENT,
            uniformScale = 2.0f,
            splitScaleX = 1.5f,
            splitScaleY = 0.75f
        )
        assertEquals(3.0f, combined.effectiveScaleX, 0.01f)
        assertEquals(1.5f, combined.effectiveScaleY, 0.01f)
        assertTrue(combined.hasCustomSplit)
        assertFalse(combined.isDefault)

        val reset = combined.reset()
        assertTrue(reset.isDefault)
        assertEquals(ZoomMode.INDEPENDENT, reset.mode)
    }

    @Test
    fun `focal pinch offsets stay clamped to viewport edges`() {
        val (ox, oy) = ZoomMath.computeFocalPinchOffsets(
            oldScale = 1f,
            newScale = 1f,
            oldOffsetX = 0f,
            oldOffsetY = 0f,
            focalX = 500f,
            focalY = 300f,
            panDx = 999f,
            panDy = -999f,
            containerW = 1000f,
            containerH = 600f,
            baseW = 1000f,
            baseH = 600f
        )
        assertEquals(0f, ox, 0.01f)
        assertEquals(0f, oy, 0.01f)

        val (zoomOx, zoomOy) = ZoomMath.computeFocalPinchOffsets(
            oldScale = 1f,
            newScale = 2f,
            oldOffsetX = 0f,
            oldOffsetY = 0f,
            focalX = 500f,
            focalY = 300f,
            panDx = 2000f,
            panDy = -2000f,
            containerW = 1000f,
            containerH = 600f,
            baseW = 1000f,
            baseH = 600f
        )
        assertEquals(500f, zoomOx, 0.01f)
        assertEquals(-300f, zoomOy, 0.01f)
    }

    // ---- Segmented Volume / Brightness Math ----

    @Test
    fun `volume brightness segment count and step haptics match 13 discrete notches`() {
        assertEquals(13, VolumeBrightnessSegmentMath.SEGMENT_COUNT)
        assertEquals(0, VolumeBrightnessSegmentMath.activeSegmentCount(0f))
        assertEquals(0, VolumeBrightnessSegmentMath.activeSegmentCount(0.004f))
        assertEquals(7, VolumeBrightnessSegmentMath.activeSegmentCount(0.5f))
        assertEquals(13, VolumeBrightnessSegmentMath.activeSegmentCount(1f))
        assertEquals(13, VolumeBrightnessSegmentMath.activeSegmentCount(0.996f))

        assertTrue(VolumeBrightnessSegmentMath.shouldTriggerStepHaptic(3, 4, true))
        assertFalse(VolumeBrightnessSegmentMath.shouldTriggerStepHaptic(4, 4, true))
        assertFalse(VolumeBrightnessSegmentMath.shouldTriggerStepHaptic(-1, 2, true))
        assertFalse(VolumeBrightnessSegmentMath.shouldTriggerStepHaptic(3, 4, false))
    }

    // ---- Long-Press Speed Gesture Math ----

    @Test
    fun `speed gesture maps horizontal drags to discrete presets and clamps safely`() {
        assertEquals(2.0f, SpeedGestureMath.computeAdjustedSpeed(2.0f, 0f, 80f), 0.001f)
        assertEquals(2.5f, SpeedGestureMath.computeAdjustedSpeed(2.0f, 85f, 80f), 0.001f)
        assertEquals(4.0f, SpeedGestureMath.computeAdjustedSpeed(2.0f, 5000f, 80f), 0.001f)
        assertEquals(1.5f, SpeedGestureMath.computeAdjustedSpeed(2.0f, -85f, 80f), 0.001f)
        assertEquals(0.5f, SpeedGestureMath.computeAdjustedSpeed(2.0f, -5000f, 80f), 0.001f)

        assertEquals("2x", SpeedGestureMath.formatSpeed(2.0f))
        assertEquals("1.5x", SpeedGestureMath.formatSpeed(1.5f))
        assertEquals("1.25x", SpeedGestureMath.formatSpeed(1.25f))
    }

    // ---- Dynamic Play/Pause Morph State ----

    @Test
    fun `play pause visual state morphs between circle paused and rounded square playing`() {
        val paused = VideoPlayerPlayPauseVisualState.resolve(isPlaying = false, isPressed = false)
        assertFalse(paused.showPauseIcon)
        assertEquals(VideoPlayerPlayPauseVisualState.PAUSED_CORNER_DP, paused.targetCornerRadiusDp, 0.01f)
        assertEquals(1f, paused.targetScale, 0.01f)

        val playing = VideoPlayerPlayPauseVisualState.resolve(isPlaying = true, isPressed = false)
        assertTrue(playing.showPauseIcon)
        assertEquals(VideoPlayerPlayPauseVisualState.PLAYING_CORNER_DP, playing.targetCornerRadiusDp, 0.01f)
        assertEquals(1.03f, playing.targetScale, 0.01f)

        val pressed = VideoPlayerPlayPauseVisualState.resolve(isPlaying = true, isPressed = true)
        assertEquals(0.88f, pressed.targetScale, 0.01f)
    }

    // ---- Auto Orientation by Video Aspect Ratio ----

    @Test
    fun `orientation resolves landscape for wide videos, portrait for tall, unspecified for square`() {
        assertEquals(
            PreferredVideoOrientation.LANDSCAPE,
            VideoOrientationMath.resolvePreferredOrientation(1920, 1080)
        )
        assertEquals(
            PreferredVideoOrientation.PORTRAIT,
            VideoOrientationMath.resolvePreferredOrientation(1080, 1920)
        )
        assertEquals(
            PreferredVideoOrientation.UNSPECIFIED,
            VideoOrientationMath.resolvePreferredOrientation(1080, 1080)
        )
        // Anamorphic SAR turning narrow stored pixels into landscape display aspect
        assertEquals(
            PreferredVideoOrientation.LANDSCAPE,
            VideoOrientationMath.resolvePreferredOrientation(720, 600, pixelWidthHeightRatio = 1.25f)
        )
        assertEquals(
            PreferredVideoOrientation.UNSPECIFIED,
            VideoOrientationMath.resolvePreferredOrientation(0, 0)
        )
    }

    // ---- 3-Zone Double-Tap Detection ----

    @Test
    fun `tap zone separates left 30 percent, center 40 percent, and right 30 percent`() {
        val w = 1000f
        assertEquals(VideoTapZone.LEFT, VideoTapZoneMath.resolveZone(0f, w))
        assertEquals(VideoTapZone.LEFT, VideoTapZoneMath.resolveZone(299f, w))
        assertEquals(VideoTapZone.CENTER, VideoTapZoneMath.resolveZone(300f, w))
        assertEquals(VideoTapZone.CENTER, VideoTapZoneMath.resolveZone(500f, w))
        assertEquals(VideoTapZone.CENTER, VideoTapZoneMath.resolveZone(700f, w))
        assertEquals(VideoTapZone.RIGHT, VideoTapZoneMath.resolveZone(701f, w))
        assertEquals(VideoTapZone.RIGHT, VideoTapZoneMath.resolveZone(1000f, w))

        assertTrue(
            VideoTapZoneMath.isDoubleTapMatch(
                previousTapUptimeMs = 1000L,
                currentTapUptimeMs = 1220L,
                previousZone = VideoTapZone.CENTER,
                currentZone = VideoTapZone.CENTER
            )
        )
        assertFalse(
            VideoTapZoneMath.isDoubleTapMatch(
                previousTapUptimeMs = 1000L,
                currentTapUptimeMs = 1350L,
                previousZone = VideoTapZone.LEFT,
                currentZone = VideoTapZone.LEFT
            )
        )
        assertFalse(
            VideoTapZoneMath.isDoubleTapMatch(
                previousTapUptimeMs = 1000L,
                currentTapUptimeMs = 1150L,
                previousZone = VideoTapZone.CENTER,
                currentZone = VideoTapZone.RIGHT
            )
        )
        assertFalse(
            VideoTapZoneMath.isDoubleTapMatch(
                previousTapUptimeMs = 0L,
                currentTapUptimeMs = 150L,
                previousZone = null,
                currentZone = VideoTapZone.CENTER
            )
        )
    }

    // ---- Calibrated Segment Haptics ----

    @Test
    fun `segment haptic classification distinguishes min, max, midpoint, and regular ticks`() {
        assertEquals(
            SegmentHapticKind.NONE,
            VolumeBrightnessSegmentMath.classifyStepHaptic(5, 5)
        )
        assertEquals(
            SegmentHapticKind.BOUNDARY_MIN,
            VolumeBrightnessSegmentMath.classifyStepHaptic(1, 0, minSelectableStep = 0)
        )
        assertEquals(
            SegmentHapticKind.BOUNDARY_MIN,
            VolumeBrightnessSegmentMath.classifyStepHaptic(2, 1, minSelectableStep = 1)
        )
        assertEquals(
            SegmentHapticKind.BOUNDARY_MAX,
            VolumeBrightnessSegmentMath.classifyStepHaptic(12, 13)
        )
        assertEquals(
            SegmentHapticKind.MIDPOINT,
            VolumeBrightnessSegmentMath.classifyStepHaptic(6, 7)
        )
        assertEquals(
            SegmentHapticKind.TICK,
            VolumeBrightnessSegmentMath.classifyStepHaptic(3, 4)
        )
    }
}
