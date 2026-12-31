package app.breeze.browser.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.player.AspectRatioMode
import app.breeze.browser.player.SegmentHapticKind
import app.breeze.browser.player.VideoPlayerPlayPauseVisualState
import app.breeze.browser.player.VishPlayerMotion
import app.breeze.browser.player.VolumeBrightnessSegmentMath
import app.breeze.browser.player.ZoomMath
import app.breeze.browser.player.ZoomMode
import app.breeze.browser.player.ZoomState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Single calibrated hardware step haptic matching VISH Player's 13-segment levels:
 * - Regular segment crossing: light frequent tick
 * - Center 50% alignment bar: firmer midpoint detent tick
 * - Min / Max stop boundaries: distinct stop confirmation/rejection pulse
 */
fun performVolumeBrightnessStepHaptic(
    view: View,
    composeHaptics: HapticFeedback,
    kind: SegmentHapticKind,
    hapticsEnabled: Boolean = true
) {
    if (!hapticsEnabled || kind == SegmentHapticKind.NONE) return
    val performedViaView = runCatching {
        val constant = when (kind) {
            SegmentHapticKind.BOUNDARY_MAX ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
                else HapticFeedbackConstants.LONG_PRESS
            SegmentHapticKind.BOUNDARY_MIN ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT
                else HapticFeedbackConstants.VIRTUAL_KEY
            SegmentHapticKind.MIDPOINT ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.SEGMENT_TICK
                else HapticFeedbackConstants.CONTEXT_CLICK
            SegmentHapticKind.TICK ->
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                        HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 ->
                        HapticFeedbackConstants.TEXT_HANDLE_MOVE
                    else -> HapticFeedbackConstants.CLOCK_TICK
                }
            SegmentHapticKind.NONE -> return
        }
        @Suppress("DEPRECATION")
        view.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }.getOrDefault(false)
    if (!performedViaView) {
        runCatching {
            composeHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
}

/**
 * Adapted directly from VISH Player's `SegmentedVolumeBrightnessPill` (`VishGestureSliderHud.kt`):
 * 13 stacked horizontal rounded segments inside a 48.dp × 184.dp CircleShape capsule,
 * percentage label at top, volume/brightness icon at bottom.
 */
@Composable
fun VishSegmentedVolumeBrightnessHud(
    isVolume: Boolean,
    levelFraction: Float,
    displayPercent: Int,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false
) {
    val clampedFraction = levelFraction.coerceIn(0f, 1f)
    val accent = MaterialTheme.colorScheme.primary
    val animatedFraction by animateFloatAsState(
        targetValue = clampedFraction,
        animationSpec = if (reducedMotion) snap() else VishPlayerMotion.snappySpring(),
        label = "segmented_hud_level"
    )
    val containerColor = Color(0xFF1A1920).copy(alpha = 0.84f)
    val inactiveSegmentColor = Color.White.copy(alpha = 0.18f)
    val icon = when {
        isVolume && displayPercent <= 0 -> VishPlayerIcons.VolumeOff
        isVolume -> VishPlayerIcons.VolumeUp
        else -> VishPlayerIcons.BrightnessHigh
    }
    val contentDesc = if (isVolume) "Volume $displayPercent%" else "Brightness $displayPercent%"

    Surface(
        color = containerColor,
        shape = CircleShape,
        border = null,
        shadowElevation = 6.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .width(48.dp)
            .height(184.dp)
            .clip(CircleShape)
            .testTag(if (isVolume) "volume_segmented_hud" else "brightness_segmented_hud")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 11.dp, bottom = 10.dp, start = 5.dp, end = 5.dp)
        ) {
            Text(
                text = "$displayPercent%",
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag("gesture_hud_percent_text")
            )
            Spacer(Modifier.height(4.dp))
            val continuousActive = animatedFraction * VolumeBrightnessSegmentMath.SEGMENT_COUNT
            val discreteActive = VolumeBrightnessSegmentMath.activeSegmentCount(clampedFraction)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.5.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .testTag("segmented_slider_bars")
            ) {
                val midpointRow = VolumeBrightnessSegmentMath.SEGMENT_COUNT / 2
                for (visualRow in (VolumeBrightnessSegmentMath.SEGMENT_COUNT - 1) downTo 0) {
                    val segmentFill = (continuousActive - visualRow).coerceIn(0f, 1f)
                    val isActive = visualRow < discreteActive
                    val isMidpoint = visualRow == midpointRow
                    val baseInactiveWidth = if (isMidpoint) 19.dp else 15.dp
                    val baseActiveWidth = if (isMidpoint) 28.dp else 25.dp
                    val targetWidth = if (isActive || segmentFill > 0.35f) baseActiveWidth else baseInactiveWidth
                    val animatedWidth by animateDpAsState(
                        targetValue = targetWidth,
                        animationSpec = if (reducedMotion) snap() else tween(110),
                        label = "seg_w_$visualRow"
                    )
                    val inactiveColor = if (isMidpoint) Color.White.copy(alpha = 0.32f) else inactiveSegmentColor
                    val segmentColor = if (segmentFill > 0.02f) {
                        val litColor = lerp(accent, Color.White, if (isMidpoint) 0.16f else 0.08f)
                        lerp(inactiveColor, litColor, segmentFill)
                    } else {
                        inactiveColor
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        if (isMidpoint) {
                            Box(
                                modifier = Modifier
                                    .size(width = 2.5.dp, height = 2.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = if (isActive) 0.65f else 0.30f))
                            )
                            Spacer(Modifier.width(2.5.dp))
                        }
                        Box(
                            modifier = Modifier
                                .height(if (isMidpoint) 5.dp else 4.dp)
                                .width(animatedWidth)
                                .clip(CircleShape)
                                .background(segmentColor)
                        )
                        if (isMidpoint) {
                            Spacer(Modifier.width(2.5.dp))
                            Box(
                                modifier = Modifier
                                    .size(width = 2.5.dp, height = 2.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = if (isActive) 0.65f else 0.30f))
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = accent,
                modifier = Modifier
                    .size(18.dp)
                    .testTag("gesture_hud_icon")
            )
        }
    }
}

/**
 * Adapted directly from VISH Player's `VishCustomSeekBar` (`WAVY_SEEKBAR` style):
 * - Sinusoidal active rail with edge fade (`0.06f`) and amplitude compression during scrubbing
 * - Straight buffered segment track ahead of playhead
 * - Straight inactive remainder track
 * - Vertical rounded-pill playhead expanding smoothly on drag
 * - Cancel-safe `awaitEachGesture` scrubbing with local fraction preview
 */
@Composable
fun VishWavySeekbar(
    value: Float,
    bufferedFraction: Float,
    isPlaying: Boolean,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeStarted: () -> Unit = {},
    onValueChangeFinished: () -> Unit = {},
    onValueChangeCancelled: () -> Unit = {},
    onScrubActiveChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    bufferedColor: Color = Color.White.copy(alpha = 0.44f),
    inactiveColor: Color = Color.White.copy(alpha = 0.24f),
    thumbColor: Color = MaterialTheme.colorScheme.primary
) {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestValueRange by rememberUpdatedState(valueRange)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnStarted by rememberUpdatedState(onValueChangeStarted)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestOnCancelled by rememberUpdatedState(onValueChangeCancelled)
    val latestOnScrubActive by rememberUpdatedState(onScrubActiveChanged)

    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val externalFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val clampedBuffered = bufferedFraction.coerceIn(0f, 1f)

    var isScrubbing by remember { mutableStateOf(false) }
    var localFraction by remember { mutableFloatStateOf(externalFraction) }
    var containerWidthPx by remember { mutableFloatStateOf(1f) }

    val displayedFraction = if (isScrubbing) localFraction else externalFraction

    val dragProgress by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec = VishPlayerMotion.snappySpring(),
        label = "wavy_seekbar_drag"
    )

    val wavePhase = if (isPlaying || isScrubbing) {
        val transition = rememberInfiniteTransition(label = "wavy_seekbar_phase_t")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "custom_seekbar_wave_phase"
        )
        phase
    } else {
        0f
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isScrubbing) {
                isScrubbing = false
                latestOnScrubActive(false)
                latestOnCancelled()
            }
        }
    }

    val reusableTrackPath = remember { Path() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .onSizeChanged { containerWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .semantics(mergeDescendants = false) {
                if (!enabled) disabled()
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                    range = valueRange
                )
                setProgress { target ->
                    if (!enabled) return@setProgress false
                    val clamped = target.coerceIn(valueRange.start, valueRange.endInclusive)
                    latestOnStarted()
                    latestOnValueChange(clamped)
                    latestOnFinished()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (!latestEnabled) return@awaitEachGesture
                    val widthPx = if (size.width > 0) size.width.toFloat() else containerWidthPx
                    if (widthPx <= 1f) return@awaitEachGesture
                    down.consume()
                    var activeScrub = true
                    isScrubbing = true
                    latestOnStarted()
                    latestOnScrubActive(true)
                    val padPx = 10.dp.toPx().coerceAtMost(widthPx * 0.2f)
                    val usable = (widthPx - padPx * 2f).coerceAtLeast(1f)
                    fun emitAtX(x: Float) {
                        val frac = ((x - padPx) / usable).coerceIn(0f, 1f)
                        localFraction = frac
                        val range = latestValueRange
                        val rSpan = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
                        val mapped = (range.start + frac * rSpan).coerceIn(range.start, range.endInclusive)
                        latestOnValueChange(mapped)
                    }
                    var lastX = down.position.x
                    emitAtX(lastX)
                    try {
                        var finishedNormally = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (change.changedToUpIgnoreConsumed() && !change.isConsumed && latestEnabled) {
                                    if (abs(change.position.x - lastX) > 0.01f) {
                                        emitAtX(change.position.x)
                                    }
                                    change.consume()
                                    finishedNormally = true
                                }
                                break
                            }
                            if (change.isConsumed) break
                            if (abs(change.position.x - lastX) > 0.01f) {
                                lastX = change.position.x
                                emitAtX(lastX)
                            }
                            change.consume()
                        }
                        activeScrub = false
                        isScrubbing = false
                        latestOnScrubActive(false)
                        if (finishedNormally) {
                            latestOnFinished()
                        } else {
                            latestOnCancelled()
                        }
                    } catch (e: CancellationException) {
                        if (activeScrub) {
                            activeScrub = false
                            isScrubbing = false
                            latestOnScrubActive(false)
                            latestOnCancelled()
                        }
                        throw e
                    }
                }
            }
            .testTag("vish_wavy_seekbar")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            val padPx = 10.dp.toPx().coerceAtMost(size.width * 0.2f)
            val left = padPx
            val right = (size.width - padPx).coerceAtLeast(left + 1f)
            val trackW = right - left
            val cy = size.height / 2f
            val activeX = (left + trackW * displayedFraction).coerceIn(left, right)
            val bufferedX = (left + trackW * clampedBuffered).coerceIn(left, right)
            val strokePx = (3.6f + dragProgress * 0.6f).dp.toPx()

            val effectiveInactive = if (enabled) inactiveColor else inactiveColor.copy(alpha = 0.25f)
            val effectiveBuffered = if (enabled) bufferedColor else bufferedColor.copy(alpha = 0.3f)
            val effectiveActive = if (enabled) activeColor else activeColor.copy(alpha = 0.45f)
            val effectiveThumb = if (enabled) thumbColor else thumbColor.copy(alpha = 0.55f)

            // Straight inactive remainder
            if (right > activeX + 1f) {
                drawLine(
                    color = effectiveInactive,
                    start = Offset(activeX, cy),
                    end = Offset(right, cy),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
            // Straight buffered segment ahead of playhead
            if (bufferedX > activeX + 1.5f) {
                drawLine(
                    color = effectiveBuffered,
                    start = Offset(activeX, cy),
                    end = Offset(bufferedX, cy),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
            // Sinusoidal wavy active rail with edge fade and drag amplitude compression
            val activeLen = (activeX - left).coerceAtLeast(0f)
            if (activeLen > 1f) {
                val wavePath = reusableTrackPath.apply { rewind() }
                val baseAmp = if (isPlaying || isScrubbing) 3.1f else 0f
                val amplitude = (baseAmp * (1f - dragProgress * 0.45f)).dp.toPx()
                val wavelengthPx = 20.dp.toPx()
                val steps = (activeLen / 2.5f).toInt().coerceIn(10, 140)
                for (i in 0..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    val x = left + activeLen * t
                    val edgeFade = when {
                        t < 0.06f -> t / 0.06f
                        t > 0.94f -> (1f - t) / 0.06f
                        else -> 1f
                    }
                    val y = cy + amplitude * edgeFade *
                        sin(((x - left) / wavelengthPx) * 2.0 * PI + wavePhase).toFloat()
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(
                    path = wavePath,
                    color = effectiveActive,
                    style = Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
            // Vertical rounded-pill playhead expanding on drag
            val playheadW = (3.8f + dragProgress * 0.8f).dp.toPx()
            val playheadH = (16f + dragProgress * 3.5f).dp.toPx()
            drawRoundRect(
                color = effectiveThumb,
                topLeft = Offset(activeX - playheadW * 0.5f, cy - playheadH * 0.5f),
                size = Size(playheadW, playheadH),
                cornerRadius = CornerRadius(playheadW * 0.5f, playheadW * 0.5f)
            )
        }
    }
}

/**
 * Dynamic Play/Pause button adapted directly from VISH Player's `VideoPlayerPlayPauseButton`:
 * - Paused: circular pill (`24.dp` corner) + Play icon
 * - Playing: rounded-square (`14.dp` corner) + Pause icon
 * - Bouncy press scale spring + `AnimatedContent` icon crossfade & scale
 */
@Composable
fun VishPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 48.dp,
    reducedMotion: Boolean = false,
    testTag: String = "player_play_pause_button"
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val visualState = remember(isPlaying, isPressed, reducedMotion) {
        VideoPlayerPlayPauseVisualState.resolve(
            isPlaying = isPlaying,
            isPressed = isPressed,
            reducedMotion = reducedMotion
        )
    }

    val animatedCorner by animateDpAsState(
        targetValue = visualState.targetCornerRadiusDp.dp,
        animationSpec = if (reducedMotion) snap() else VishPlayerMotion.snappySpring(),
        label = "video_play_pause_corner"
    )
    val animatedScale by animateFloatAsState(
        targetValue = visualState.targetScale,
        animationSpec = if (reducedMotion) snap() else VishPlayerMotion.bouncySpring(),
        label = "video_play_pause_scale"
    )
    val shape = RoundedCornerShape(animatedCorner)
    val containerColor by animateColorAsState(
        targetValue = if (visualState.showPauseIcon) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = if (reducedMotion) snap() else tween(160),
        label = "video_play_pause_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (visualState.showPauseIcon) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = if (reducedMotion) snap() else tween(160),
        label = "video_play_pause_fg"
    )
    val actionDesc = if (visualState.showPauseIcon) "Pause" else "Play"

    Surface(
        color = containerColor,
        shape = shape,
        border = null,
        shadowElevation = 4.dp,
        modifier = modifier
            .size(buttonSize.coerceAtLeast(48.dp))
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                contentDescription = actionDesc
                selected = visualState.showPauseIcon
            }
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            AnimatedContent(
                targetState = visualState.showPauseIcon,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (fadeIn(tween(150)) + scaleIn(initialScale = 0.72f)) togetherWith
                            (fadeOut(tween(100)) + scaleOut(targetScale = 0.72f))
                    }
                },
                label = "video_play_pause_icon"
            ) { showPause ->
                if (showPause) {
                    Icon(
                        imageVector = VishPlayerIcons.Pause,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(26.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

/**
 * Animated slide-in circular unlock overlay adapted from VISH Player's `PlayerLockButtonOverlay`.
 */
@Composable
fun VishPlayerLockButtonOverlay(
    visible: Boolean,
    alignStart: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            animationSpec = VishPlayerMotion.snappySpring()
        ) { fullW -> if (alignStart) -fullW else fullW } + fadeIn(VishPlayerMotion.gentleTween(150)),
        exit = slideOutHorizontally(
            animationSpec = VishPlayerMotion.gentleTween(160)
        ) { fullW -> if (alignStart) -fullW else fullW } + fadeOut(VishPlayerMotion.gentleTween(140)),
        modifier = modifier
    ) {
        Surface(
            color = Color(0xFF26282C).copy(alpha = 0.78f),
            shape = CircleShape,
            shadowElevation = 6.dp,
            border = null,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onUnlock
                )
                .testTag("unlock_controls_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = VishPlayerIcons.LockOpen,
                    contentDescription = "Unlock controls",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * Translucent dark pill background container matching VISH Player's player controls chrome.
 */
@Composable
fun VishControlPillSurface(
    modifier: Modifier = Modifier,
    alpha: Float = 0.68f,
    content: @Composable () -> Unit
) {
    Surface(
        color = Color(0xFF26282C).copy(alpha = alpha),
        shape = CircleShape,
        shadowElevation = 2.dp,
        border = null,
        modifier = modifier
    ) {
        content()
    }
}

/**
 * Independent circular player control button with a full `48.dp` accessible touch target
 * and a centered translucent visual circle (`visualSize`, default `40.dp`) so buttons stay
 * crisp and evenly spaced without merging into a single container.
 */
@Composable
fun VishControlCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visualSize: Dp = 40.dp,
    containerAlpha: Float = 0.68f,
    content: @Composable () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Surface(
            color = Color(0xFF26282C).copy(alpha = containerAlpha),
            shape = CircleShape,
            shadowElevation = 2.dp,
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f)),
            modifier = Modifier.size(visualSize)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                content()
            }
        }
    }
}

/**
 * Large unified transport pill combining Rewind (-10s), morphing Play/Pause, and Forward (+10s)
 * inside one cohesive translucent container with spring kick, nudge, and glow feedback on tap.
 */
@Composable
fun VishUnifiedTransportPill(
    isPlaying: Boolean,
    onRewind: () -> Unit,
    onPlayPause: () -> Unit,
    onForward: () -> Unit,
    rewindIcon: ImageVector,
    forwardIcon: ImageVector,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val rewindKick = remember { Animatable(0f) }
    val forwardKick = remember { Animatable(0f) }
    val pillPulse = remember { Animatable(1f) }
    var rewindFlash by remember { mutableStateOf(false) }
    var forwardFlash by remember { mutableStateOf(false) }

    fun pulsePill() {
        if (reducedMotion) return
        scope.launch {
            pillPulse.snapTo(1.035f)
            pillPulse.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f)
            )
        }
    }

    val rewindHighlightAlpha by animateFloatAsState(
        targetValue = if (rewindFlash) 0.24f else 0f,
        animationSpec = if (rewindFlash) tween(70) else tween(260),
        label = "rewind_flash"
    )
    val forwardHighlightAlpha by animateFloatAsState(
        targetValue = if (forwardFlash) 0.24f else 0f,
        animationSpec = if (forwardFlash) tween(70) else tween(260),
        label = "forward_flash"
    )

    val rewindInteraction = remember { MutableInteractionSource() }
    val forwardInteraction = remember { MutableInteractionSource() }
    val rewindPressed by rewindInteraction.collectIsPressedAsState()
    val forwardPressed by forwardInteraction.collectIsPressedAsState()

    val rewindScale by animateFloatAsState(
        targetValue = if (rewindPressed) 0.84f else 1f,
        animationSpec = if (reducedMotion) snap() else VishPlayerMotion.bouncySpring(),
        label = "rewind_scale"
    )
    val forwardScale by animateFloatAsState(
        targetValue = if (forwardPressed) 0.84f else 1f,
        animationSpec = if (reducedMotion) snap() else VishPlayerMotion.bouncySpring(),
        label = "forward_scale"
    )

    Surface(
        color = Color(0xFF26282C).copy(alpha = 0.74f),
        shape = CircleShape,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
            .height(56.dp)
            .graphicsLayer {
                scaleX = pillPulse.value
                scaleY = pillPulse.value
            }
            .testTag("player_unified_transport_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            // Backward -10s interactive zone
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 50.dp, height = 48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = rewindHighlightAlpha))
                    .clickable(
                        interactionSource = rewindInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = {
                            onRewind()
                            pulsePill()
                            if (!reducedMotion) {
                                scope.launch {
                                    rewindFlash = true
                                    rewindKick.snapTo(-1f)
                                    launch {
                                        delay(140L)
                                        rewindFlash = false
                                    }
                                    rewindKick.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f)
                                    )
                                }
                            }
                        }
                    )
                    .testTag("player_rewind_button")
            ) {
                Icon(
                    imageVector = rewindIcon,
                    contentDescription = "Rewind 10 seconds",
                    tint = Color.White,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            scaleX = rewindScale
                            scaleY = rewindScale
                            rotationZ = rewindKick.value * 24f
                            translationX = rewindKick.value * 4.dp.toPx()
                        }
                )
            }

            // Center hero Play/Pause morphing button
            VishPlayPauseButton(
                isPlaying = isPlaying,
                onClick = {
                    onPlayPause()
                    pulsePill()
                },
                buttonSize = 48.dp,
                reducedMotion = reducedMotion
            )

            // Forward +10s interactive zone
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 50.dp, height = 48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = forwardHighlightAlpha))
                    .clickable(
                        interactionSource = forwardInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = {
                            onForward()
                            pulsePill()
                            if (!reducedMotion) {
                                scope.launch {
                                    forwardFlash = true
                                    forwardKick.snapTo(1f)
                                    launch {
                                        delay(140L)
                                        forwardFlash = false
                                    }
                                    forwardKick.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f)
                                    )
                                }
                            }
                        }
                    )
                    .testTag("player_forward_button")
            ) {
                Icon(
                    imageVector = forwardIcon,
                    contentDescription = "Fast forward 10 seconds",
                    tint = Color.White,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            scaleX = forwardScale
                            scaleY = forwardScale
                            rotationZ = forwardKick.value * 24f
                            translationX = forwardKick.value * 4.dp.toPx()
                        }
                )
            }
        }
    }
}

/**
 * Core-icon-safe vector icons matching Breeze Browser's dependency set (no material-icons-extended).
 */
internal object VishPlayerIcons {
    val Pause: ImageVector by lazy {
        ImageVector.Builder("Pause", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 19f); horizontalLineTo(10f); verticalLineTo(5f); horizontalLineTo(6f); close()
                moveTo(14f, 5f); verticalLineTo(19f); horizontalLineTo(18f); verticalLineTo(5f); close()
            }
        }.build()
    }

    val LockOpen: ImageVector by lazy {
        ImageVector.Builder("LockOpen", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 17f)
                curveTo(13.1f, 17f, 14f, 16.1f, 14f, 15f)
                curveTo(14f, 13.9f, 13.1f, 13f, 12f, 13f)
                curveTo(10.9f, 13f, 10f, 13.9f, 10f, 15f)
                curveTo(10f, 16.1f, 10.9f, 17f, 12f, 17f); close()
                moveTo(18f, 8f); horizontalLineTo(17f); verticalLineTo(6f)
                curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f)
                curveTo(9.24f, 1f, 7f, 3.24f, 7f, 6f)
                horizontalLineTo(8.9f)
                curveTo(8.9f, 4.29f, 10.29f, 2.9f, 12f, 2.9f)
                curveTo(13.71f, 2.9f, 15.1f, 4.29f, 15.1f, 6f)
                verticalLineTo(8f); horizontalLineTo(6f)
                curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f); verticalLineTo(20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); verticalLineTo(10f)
                curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f); close()
                moveTo(18f, 20f); horizontalLineTo(6f); verticalLineTo(10f); horizontalLineTo(18f); close()
            }
        }.build()
    }

    val VolumeUp: ImageVector by lazy {
        ImageVector.Builder("VolumeUp", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 9f); verticalLineTo(15f); horizontalLineTo(7f); lineTo(12f, 20f); verticalLineTo(4f); lineTo(7f, 9f); close()
                moveTo(16.5f, 12f)
                curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
                verticalLineTo(16.02f)
                curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f); close()
                moveTo(14f, 3.23f); verticalLineTo(5.29f)
                curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
                curveTo(19f, 15.17f, 16.89f, 17.85f, 14f, 18.71f)
                verticalLineTo(20.77f)
                curveTo(18.01f, 19.86f, 21f, 16.28f, 21f, 12f)
                curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f); close()
            }
        }.build()
    }

    val VolumeOff: ImageVector by lazy {
        ImageVector.Builder("VolumeOff", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.5f, 12f)
                curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
                verticalLineTo(10.18f); lineTo(16.45f, 12.63f)
                curveTo(16.48f, 12.43f, 16.5f, 12.22f, 16.5f, 12f); close()
                moveTo(19f, 12f)
                curveTo(19f, 12.94f, 18.8f, 13.82f, 18.46f, 14.64f)
                lineTo(19.97f, 16.15f)
                curveTo(20.63f, 14.91f, 21f, 13.5f, 21f, 12f)
                curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f)
                verticalLineTo(5.29f)
                curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f); close()
                moveTo(4.27f, 3f); lineTo(3f, 4.27f); lineTo(7.73f, 9f); horizontalLineTo(3f)
                verticalLineTo(15f); horizontalLineTo(7f); lineTo(12f, 20f); verticalLineTo(13.27f)
                lineTo(16.25f, 17.52f)
                curveTo(15.58f, 18.04f, 14.83f, 18.45f, 14f, 18.7f)
                verticalLineTo(20.76f)
                curveTo(15.38f, 20.45f, 16.63f, 19.81f, 17.69f, 18.95f)
                lineTo(19.73f, 21f); lineTo(21f, 19.73f); lineTo(12f, 10.73f); close()
                moveTo(12f, 4f); lineTo(9.91f, 6.09f); lineTo(12f, 8.18f); close()
            }
        }.build()
    }

    val BrightnessHigh: ImageVector by lazy {
        ImageVector.Builder("BrightnessHigh", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 8.69f); verticalLineTo(4f); horizontalLineTo(15.31f); lineTo(12f, 0.69f); lineTo(8.69f, 4f)
                horizontalLineTo(4f); verticalLineTo(8.69f); lineTo(0.69f, 12f); lineTo(4f, 15.31f); verticalLineTo(20f)
                horizontalLineTo(8.69f); lineTo(12f, 23.31f); lineTo(15.31f, 20f); horizontalLineTo(20f)
                verticalLineTo(15.31f); lineTo(23.31f, 12f); close()
                moveTo(12f, 18f)
                curveTo(8.69f, 18f, 6f, 15.31f, 6f, 12f)
                curveTo(6f, 8.69f, 8.69f, 6f, 12f, 6f)
                curveTo(15.31f, 6f, 18f, 8.69f, 18f, 12f)
                curveTo(18f, 15.31f, 15.31f, 18f, 12f, 18f); close()
                moveTo(12f, 8f)
                curveTo(9.79f, 8f, 8f, 9.79f, 8f, 12f)
                curveTo(8f, 14.21f, 9.79f, 16f, 12f, 16f)
                curveTo(14.21f, 16f, 16f, 14.21f, 16f, 12f)
                curveTo(16f, 9.79f, 14.21f, 8f, 12f, 8f); close()
            }
        }.build()
    }

    val AspectRatio: ImageVector by lazy {
        ImageVector.Builder("AspectRatio", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 12f); horizontalLineTo(17f); verticalLineTo(15f); horizontalLineTo(14f); verticalLineTo(17f); horizontalLineTo(19f); close()
                moveTo(7f, 9f); horizontalLineTo(10f); verticalLineTo(7f); horizontalLineTo(5f); verticalLineTo(12f); horizontalLineTo(7f); close()
                moveTo(21f, 3f); horizontalLineTo(3f)
                curveTo(1.9f, 3f, 1f, 3.9f, 1f, 5f); verticalLineTo(19f)
                curveTo(1f, 20.1f, 1.9f, 21f, 3f, 21f); horizontalLineTo(21f)
                curveTo(22.1f, 21f, 23f, 20.1f, 23f, 19f); verticalLineTo(5f)
                curveTo(23f, 3.9f, 22.1f, 3f, 21f, 3f); close()
                moveTo(21f, 19.01f); horizontalLineTo(3f); verticalLineTo(4.99f); horizontalLineTo(21f); close()
            }
        }.build()
    }

    val SwapHoriz: ImageVector by lazy {
        ImageVector.Builder("SwapHoriz", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6.99f, 11f); lineTo(3f, 15f); lineTo(6.99f, 19f); verticalLineTo(16f); horizontalLineTo(14f); verticalLineTo(14f); horizontalLineTo(6.99f); close()
                moveTo(21f, 9f); lineTo(17.01f, 5f); verticalLineTo(8f); horizontalLineTo(10f); verticalLineTo(10f); horizontalLineTo(17.01f); verticalLineTo(13f); close()
            }
        }.build()
    }

    val SwapVert: ImageVector by lazy {
        ImageVector.Builder("SwapVert", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 17.01f); verticalLineTo(10f); horizontalLineTo(14f); verticalLineTo(17.01f); horizontalLineTo(11f); lineTo(15f, 21f); lineTo(19f, 17.01f); close()
                moveTo(9f, 3f); lineTo(5f, 6.99f); horizontalLineTo(8f); verticalLineTo(14f); horizontalLineTo(10f); verticalLineTo(6.99f); horizontalLineTo(13f); close()
            }
        }.build()
    }

    val Remove: ImageVector by lazy {
        ImageVector.Builder("Remove", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 13f); horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(19f); close()
            }
        }.build()
    }
}
