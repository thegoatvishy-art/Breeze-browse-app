package app.breeze.browser.player

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Aspect ratio presets adapted from VISH Player's `MediaModels.kt`.
 */
enum class AspectRatioMode(val label: String, val ratio: Float?) {
    FIT("Fit", null),
    FILL("Fill", null),
    STRETCH("Stretch", null),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_21_9("21:9", 21f / 9f)
}

/**
 * Custom zoom control modes adapted from VISH Player's `MediaModels.kt`.
 */
enum class ZoomMode(val label: String) {
    UNIFORM("All Direction"),
    INDEPENDENT("H / V Split")
}

/**
 * Exact exponential scale mapping between UI zoom percentage [0%, 100%]
 * and actual video multiplier [0.25x, 4.00x] adapted from VISH Player:
 *   0%   -> 0.25x (2^-2)
 *   25%  -> 0.50x (2^-1)
 *   50%  -> 1.00x (2^0, original size)
 *   75%  -> 2.00x (2^+1)
 *   100% -> 4.00x (2^+2)
 */
object ZoomMath {
    const val MIN_SCALE = 0.25f
    const val MAX_SCALE = 4.00f
    const val DEFAULT_SCALE = 1.00f
    const val MIN_PERCENT = 0f
    const val MAX_PERCENT = 100f
    const val DEFAULT_PERCENT = 50f
    const val PERCENT_STEP = 0.5f

    fun percentToScale(percent: Float): Float {
        val p = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)
        return 2.0.pow((p - 50.0) / 25.0).toFloat().coerceIn(MIN_SCALE, MAX_SCALE)
    }

    fun scaleToPercent(scale: Float): Float {
        val s = scale.coerceIn(MIN_SCALE, MAX_SCALE)
        return (50.0 + 25.0 * log2(s.toDouble())).toFloat().coerceIn(MIN_PERCENT, MAX_PERCENT)
    }

    fun formatPercent(percent: Float): String {
        val roundedHalf = (percent.coerceIn(MIN_PERCENT, MAX_PERCENT) * 2f).toInt() / 2f
        return if (abs(roundedHalf - roundedHalf.toInt()) < 0.05f) {
            "${roundedHalf.toInt()}%"
        } else {
            String.format(Locale.US, "%.1f%%", roundedHalf)
        }
    }

    fun formatScale(scale: Float): String {
        return String.format(Locale.US, "%.2fx", scale.coerceIn(0.10f, 8.00f))
    }

    /**
     * Computes base fitted video dimensions inside the viewport before applying user zoom.
     */
    fun computeBaseSize(
        containerW: Float,
        containerH: Float,
        naturalRatio: Float,
        aspectRatioMode: AspectRatioMode
    ): Pair<Float, Float> {
        val safeW = containerW.coerceAtLeast(1f)
        val safeH = containerH.coerceAtLeast(1f)
        val safeRatio = naturalRatio.coerceIn(0.1f, 10f)
        val containerRatio = safeW / safeH
        return when (aspectRatioMode) {
            AspectRatioMode.STRETCH -> safeW to safeH
            AspectRatioMode.FILL -> {
                if (safeRatio > containerRatio) {
                    (safeH * safeRatio) to safeH
                } else {
                    safeW to (safeW / safeRatio)
                }
            }
            AspectRatioMode.FIT -> {
                if (safeRatio > containerRatio) {
                    safeW to (safeW / safeRatio)
                } else {
                    (safeH * safeRatio) to safeH
                }
            }
            else -> {
                val targetRatio = aspectRatioMode.ratio ?: safeRatio
                if (targetRatio > containerRatio) {
                    safeW to (safeW / targetRatio)
                } else {
                    (safeH * targetRatio) to safeH
                }
            }
        }
    }

    /**
     * Computes viewport-clamped translation offsets after a focal pinch gesture.
     */
    fun computeFocalPinchOffsets(
        oldScale: Float,
        newScale: Float,
        oldOffsetX: Float,
        oldOffsetY: Float,
        focalX: Float,
        focalY: Float,
        panDx: Float,
        panDy: Float,
        containerW: Float,
        containerH: Float,
        baseW: Float,
        baseH: Float
    ): Pair<Float, Float> {
        val ratio = newScale / oldScale.coerceAtLeast(0.01f)
        val cx = containerW / 2f
        val cy = containerH / 2f
        val dxFromCenter = focalX - cx
        val dyFromCenter = focalY - cy
        val rawOx = (oldOffsetX - dxFromCenter) * ratio + dxFromCenter + panDx
        val rawOy = (oldOffsetY - dyFromCenter) * ratio + dyFromCenter + panDy
        val maxOx = ((baseW * newScale - containerW) / 2f).coerceAtLeast(0f)
        val maxOy = ((baseH * newScale - containerH) / 2f).coerceAtLeast(0f)
        return rawOx.coerceIn(-maxOx, maxOx) to rawOy.coerceIn(-maxOy, maxOy)
    }
}

/**
 * Computed layout parameters for the hardware-accelerated video TextureView viewport.
 * - [surfaceWidthPx] x [surfaceHeightPx] is the exact natural-aspect fitted rectangle.
 * - [scaleX] / [scaleY] combine the aspect ratio mode delta (Fit/Fill/Stretch/16:9/4:3/21:9)
 *   with [ZoomState] (Uniform & H/V Split) for immediate GPU graphicsLayer compositing.
 */
data class VideoViewportLayout(
    val surfaceWidthPx: Float,
    val surfaceHeightPx: Float,
    val scaleX: Float,
    val scaleY: Float,
    val naturalRatio: Float
)

object VideoAspectRatioMath {
    fun resolveNaturalRatio(
        videoWidth: Int,
        videoHeight: Int,
        pixelWidthHeightRatio: Float,
        fallbackContainerW: Float,
        fallbackContainerH: Float
    ): Float {
        if (videoWidth > 0 && videoHeight > 0) {
            val safeSar = if (pixelWidthHeightRatio.isFinite() && pixelWidthHeightRatio > 0f) {
                pixelWidthHeightRatio.coerceIn(0.25f, 4.0f)
            } else {
                1f
            }
            return ((videoWidth.toFloat() * safeSar) / videoHeight.toFloat()).coerceIn(0.2f, 5.0f)
        }
        return (fallbackContainerW.coerceAtLeast(1f) / fallbackContainerH.coerceAtLeast(1f))
            .coerceIn(0.2f, 5.0f)
    }

    fun computeViewportLayout(
        containerW: Float,
        containerH: Float,
        videoWidth: Int,
        videoHeight: Int,
        pixelWidthHeightRatio: Float,
        aspectRatioMode: AspectRatioMode,
        zoomState: ZoomState
    ): VideoViewportLayout {
        val safeContainerW = containerW.coerceAtLeast(1f)
        val safeContainerH = containerH.coerceAtLeast(1f)
        val naturalRatio = resolveNaturalRatio(
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            pixelWidthHeightRatio = pixelWidthHeightRatio,
            fallbackContainerW = safeContainerW,
            fallbackContainerH = safeContainerH
        )
        val (naturalFitW, naturalFitH) = ZoomMath.computeBaseSize(
            containerW = safeContainerW,
            containerH = safeContainerH,
            naturalRatio = naturalRatio,
            aspectRatioMode = AspectRatioMode.FIT
        )
        val (targetBaseW, targetBaseH) = ZoomMath.computeBaseSize(
            containerW = safeContainerW,
            containerH = safeContainerH,
            naturalRatio = naturalRatio,
            aspectRatioMode = aspectRatioMode
        )
        val aspectScaleX = (targetBaseW / naturalFitW.coerceAtLeast(1f)).coerceIn(0.1f, 10f)
        val aspectScaleY = (targetBaseH / naturalFitH.coerceAtLeast(1f)).coerceIn(0.1f, 10f)
        return VideoViewportLayout(
            surfaceWidthPx = naturalFitW,
            surfaceHeightPx = naturalFitH,
            scaleX = aspectScaleX * zoomState.effectiveScaleX,
            scaleY = aspectScaleY * zoomState.effectiveScaleY,
            naturalRatio = naturalRatio
        )
    }
}

/**
 * Composable zoom state combining All Direction (Uniform) and H/V Split modes.
 * Effective scales multiply both cleanly so custom H/V adjustments never reset during pinch-zoom.
 */
data class ZoomState(
    val mode: ZoomMode = ZoomMode.UNIFORM,
    val uniformScale: Float = ZoomMath.DEFAULT_SCALE,
    val splitScaleX: Float = ZoomMath.DEFAULT_SCALE,
    val splitScaleY: Float = ZoomMath.DEFAULT_SCALE,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    val effectiveScaleX: Float
        get() = (uniformScale * splitScaleX).coerceIn(0.10f, 8.00f)
    val effectiveScaleY: Float
        get() = (uniformScale * splitScaleY).coerceIn(0.10f, 8.00f)
    val uniformPercent: Float
        get() = ZoomMath.scaleToPercent(uniformScale)
    val splitPercentX: Float
        get() = ZoomMath.scaleToPercent(splitScaleX)
    val splitPercentY: Float
        get() = ZoomMath.scaleToPercent(splitScaleY)
    val hasCustomSplit: Boolean
        get() = abs(splitScaleX - 1f) >= 0.005f || abs(splitScaleY - 1f) >= 0.005f
    val isDefault: Boolean
        get() = abs(uniformScale - 1f) < 0.005f &&
            abs(splitScaleX - 1f) < 0.005f &&
            abs(splitScaleY - 1f) < 0.005f &&
            abs(offsetX) < 1f &&
            abs(offsetY) < 1f

    fun reset(): ZoomState = ZoomState(mode = mode)
}

/**
 * Discrete speed preset & drag math adapted from VISH Player's `SpeedGestureMath`.
 */
object SpeedGestureMath {
    const val DEFAULT_BOOST_SPEED = 2.0f
    const val MIN_SPEED = 0.5f
    const val MAX_SPEED = 4.0f

    val SPEED_PRESETS: List<Float> = listOf(
        0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f, 3.5f, 4.0f
    )

    fun nearestPresetIndex(
        speed: Float,
        presets: List<Float> = SPEED_PRESETS
    ): Int {
        if (presets.isEmpty()) return 0
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        presets.forEachIndexed { index, preset ->
            val dist = abs(preset - speed)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = index
            }
        }
        return bestIdx
    }

    /**
     * Maps horizontal drag delta while long-pressing to discrete speed presets.
     * Dragging right increases speed; dragging left decreases speed; clamped within [presets].
     */
    fun computeAdjustedSpeed(
        baseSpeed: Float,
        dragDeltaX: Float,
        stepWidthPx: Float,
        presets: List<Float> = SPEED_PRESETS
    ): Float {
        if (presets.isEmpty()) return baseSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        val safeStep = stepWidthPx.coerceAtLeast(1f)
        val baseIndex = nearestPresetIndex(baseSpeed, presets)
        val stepOffset = (dragDeltaX / safeStep).toInt()
        val targetIndex = (baseIndex + stepOffset).coerceIn(0, presets.lastIndex)
        return presets[targetIndex]
    }

    fun formatSpeed(speed: Float): String {
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        return when {
            abs(clamped - clamped.roundToInt()) < 0.01f -> "${clamped.roundToInt()}x"
            abs(clamped * 10f - (clamped * 10f).roundToInt()) < 0.01f ->
                String.format(Locale.US, "%.1fx", clamped)
            else -> String.format(Locale.US, "%.2fx", clamped)
        }
    }
}

/**
 * Pure math helpers for segmented volume/brightness rendering and discrete step haptics
 * adapted from VISH Player's `VolumeBrightnessSegmentMath`.
 */
enum class SegmentHapticKind {
    NONE,
    TICK,
    MIDPOINT,
    BOUNDARY_MIN,
    BOUNDARY_MAX
}

object VolumeBrightnessSegmentMath {
    const val SEGMENT_COUNT: Int = 13
    const val MIDPOINT_STEP: Int = 7 // exact center bar (7th of 13, 0-based row 6)

    fun activeSegmentCount(
        fraction: Float,
        segmentCount: Int = SEGMENT_COUNT
    ): Int {
        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped <= 0.005f) return 0
        if (clamped >= 0.995f) return segmentCount
        return (clamped * segmentCount).roundToInt().coerceIn(1, segmentCount)
    }

    fun hapticStepIndex(
        fraction: Float,
        segmentCount: Int = SEGMENT_COUNT
    ): Int = activeSegmentCount(fraction = fraction, segmentCount = segmentCount)

    fun shouldTriggerStepHaptic(
        previousStep: Int,
        currentStep: Int,
        hapticsEnabled: Boolean
    ): Boolean = hapticsEnabled && previousStep >= 0 && currentStep != previousStep

    /**
     * Maps a segment crossing to a calibrated haptic signature so min/max stops,
     * the center alignment bar, and regular segment lines each feel distinct.
     */
    fun classifyStepHaptic(
        previousStep: Int,
        currentStep: Int,
        minSelectableStep: Int = 0,
        segmentCount: Int = SEGMENT_COUNT,
        hapticsEnabled: Boolean = true
    ): SegmentHapticKind {
        if (!shouldTriggerStepHaptic(previousStep, currentStep, hapticsEnabled)) {
            return SegmentHapticKind.NONE
        }
        return when {
            currentStep <= minSelectableStep -> SegmentHapticKind.BOUNDARY_MIN
            currentStep >= segmentCount -> SegmentHapticKind.BOUNDARY_MAX
            currentStep == MIDPOINT_STEP -> SegmentHapticKind.MIDPOINT
            else -> SegmentHapticKind.TICK
        }
    }
}

/**
 * Automatic orientation derived from the video's natural display aspect ratio.
 */
enum class PreferredVideoOrientation {
    LANDSCAPE,
    PORTRAIT,
    UNSPECIFIED
}

object VideoOrientationMath {
    fun resolvePreferredOrientation(
        videoWidth: Int,
        videoHeight: Int,
        pixelWidthHeightRatio: Float = 1f
    ): PreferredVideoOrientation {
        if (videoWidth <= 0 || videoHeight <= 0) return PreferredVideoOrientation.UNSPECIFIED
        val sar = if (pixelWidthHeightRatio.isFinite() && pixelWidthHeightRatio > 0f) {
            pixelWidthHeightRatio.coerceIn(0.25f, 4.0f)
        } else 1f
        val dar = (videoWidth.toFloat() * sar) / videoHeight.toFloat()
        return when {
            dar > 1.05f -> PreferredVideoOrientation.LANDSCAPE
            dar < 0.95f -> PreferredVideoOrientation.PORTRAIT
            else -> PreferredVideoOrientation.UNSPECIFIED
        }
    }
}

/**
 * Explicit 3-zone tap layout so center double-tap toggles play/pause while only
 * left/right side zones seek backward/forward by 10s.
 */
enum class VideoTapZone {
    LEFT,
    CENTER,
    RIGHT
}

object VideoTapZoneMath {
    const val SIDE_ZONE_FRACTION = 0.30f
    const val DOUBLE_TAP_TIMEOUT_MS = 280L
    const val SEEK_CHAIN_TIMEOUT_MS = 600L

    fun resolveZone(xPx: Float, containerWidthPx: Float): VideoTapZone {
        val safeW = containerWidthPx.coerceAtLeast(1f)
        val fraction = (xPx / safeW).coerceIn(0f, 1f)
        return when {
            fraction < SIDE_ZONE_FRACTION -> VideoTapZone.LEFT
            fraction > 1f - SIDE_ZONE_FRACTION -> VideoTapZone.RIGHT
            else -> VideoTapZone.CENTER
        }
    }

    fun isDoubleTapMatch(
        previousTapUptimeMs: Long,
        currentTapUptimeMs: Long,
        previousZone: VideoTapZone?,
        currentZone: VideoTapZone,
        timeoutMs: Long = DOUBLE_TAP_TIMEOUT_MS
    ): Boolean {
        if (previousTapUptimeMs <= 0L || previousZone == null) return false
        val elapsed = currentTapUptimeMs - previousTapUptimeMs
        return elapsed in 0L until timeoutMs && previousZone == currentZone
    }
}

/**
 * Dynamic Play/Pause morph state adapted from VISH Player's `VideoPlayerPlayPauseVisualState`:
 * - Playing (`isPlaying == true`): Pause icon + rounded-square morph (`14f` dp corner radius)
 * - Paused (`isPlaying == false`): Play icon + circular pill (`24f` dp corner radius)
 */
data class VideoPlayerPlayPauseVisualState(
    val showPauseIcon: Boolean,
    val targetCornerRadiusDp: Float,
    val targetScale: Float
) {
    companion object {
        const val PLAYING_CORNER_DP = 14f
        const val PAUSED_CORNER_DP = 24f

        fun resolve(
            isPlaying: Boolean,
            isPressed: Boolean,
            reducedMotion: Boolean = false
        ): VideoPlayerPlayPauseVisualState {
            val targetCorner = if (isPlaying) PLAYING_CORNER_DP else PAUSED_CORNER_DP
            val targetScale = when {
                isPressed -> 0.88f
                isPlaying && !reducedMotion -> 1.03f
                else -> 1f
            }
            return VideoPlayerPlayPauseVisualState(
                showPauseIcon = isPlaying,
                targetCornerRadiusDp = targetCorner,
                targetScale = targetScale
            )
        }
    }
}

/**
 * Animation springs and easing curves adapted from VISH Player's `VishMotion`.
 */
object VishPlayerMotion {
    val StandardEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    fun <T> bouncySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> gentleTween(durationMillis: Int = 220): FiniteAnimationSpec<T> = tween(
        durationMillis = durationMillis,
        easing = StandardEasing
    )
}
