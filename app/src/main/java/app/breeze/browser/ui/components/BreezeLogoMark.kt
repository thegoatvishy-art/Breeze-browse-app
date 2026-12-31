package app.breeze.browser.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val BreezeEmerald = Color(0xFF34D399)
private val BreezeEmeraldLight = Color(0xFF6EE7B7)
private val BreezeRingDark = Color(0xFF262626)
private val BreezeBadgeBg = Color(0xFF0A0A0C)

private val IncognitoBlueDark = Color(0xFF1E3A8A)
private val IncognitoBlue = Color(0xFF1D4ED8)
private val IncognitoBlueAccent = Color(0xFF3B82F6)
private val IncognitoRing = Color(0xFF172554)
private val IncognitoBeam = Color(0xFF93C5FD)
private val IncognitoBadgeBg = Color(0xFF080D1A)

private val BeamEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/**
 * Custom Breeze Browser brand mark matching the user's SVG:
 * - Masked circular ring (r=31, stroke=11 in 120×120 viewport)
 * - Smooth animated sweeping beam matching CSS `c36Beam` (2.6s cubic-bezier 0.4, 0, 0.2, 1)
 *   with a soft luminous trailing glow
 * - True negative-space cutout (`BlendMode.Clear` inside an offscreen layer)
 * - Mint emerald (#34D399) breeze ribbon in normal mode, dark blue in incognito mode
 */
@Composable
fun BreezeLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    isIncognito: Boolean = false,
    animated: Boolean = true,
    withBadge: Boolean = false,
    badgeShape: Shape = CircleShape,
    badgeElevation: Dp = 0.dp,
    waveProgress: Float = 1f,
    staticBeamAngle: Float = -125f
) {
    val beamStartAngle = if (animated) {
        val transition = rememberInfiniteTransition(label = "breeze_logo_beam")
        val sweepProgress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = BeamEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "breeze_beam_angle"
        )
        -125f + sweepProgress
    } else {
        staticBeamAngle
    }

    val wavePath = remember { buildBreezeWavePath() }
    val ringColor = if (isIncognito) IncognitoRing else BreezeRingDark
    val beamColor = if (isIncognito) IncognitoBeam else Color.White
    val trailColor = if (isIncognito) IncognitoBlueAccent.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.28f)
    val badgeBg = if (isIncognito) IncognitoBadgeBg else BreezeBadgeBg

    val canvasContent: @Composable (Modifier) -> Unit = { canvasMod ->
        Canvas(
            modifier = canvasMod.graphicsLayer(
                compositingStrategy = CompositingStrategy.Offscreen
            )
        ) {
            val scale = minOf(this.size.width, this.size.height) / 120f
            val offsetX = (this.size.width - 120f * scale) / 2f
            val offsetY = (this.size.height - 120f * scale) / 2f

            withTransform({
                translate(offsetX, offsetY)
                scale(scale, scale, pivot = Offset.Zero)
            }) {
                val ringRadius = 31f
                val ringStroke = 11f
                val ringTopLeft = Offset(60f - ringRadius, 60f - ringRadius)
                val ringSize = Size(ringRadius * 2f, ringRadius * 2f)

                // Base ring
                drawCircle(
                    color = ringColor,
                    radius = ringRadius,
                    center = Offset(60f, 60f),
                    style = Stroke(width = ringStroke)
                )

                // Soft luminous trailing glow behind the main beam
                drawArc(
                    color = trailColor,
                    startAngle = beamStartAngle - 34f,
                    sweepAngle = 128f,
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = ringStroke, cap = StrokeCap.Butt)
                )

                // Main beam arc matching SVG stroke-dasharray 50 / 194.78 ≈ 92.4°
                drawArc(
                    color = beamColor,
                    startAngle = beamStartAngle,
                    sweepAngle = 92f,
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                )

                // Exact SVG mask cutout: punch clean negative-space gap through the ring
                drawPath(
                    path = wavePath,
                    color = Color.Transparent,
                    style = Stroke(width = 5f, join = StrokeJoin.Round, cap = StrokeCap.Round),
                    blendMode = BlendMode.Clear
                )
                drawPath(
                    path = wavePath,
                    color = Color.Transparent,
                    blendMode = BlendMode.Clear
                )

                // Breeze wave ribbon (dark blue in incognito mode, #34D399 emerald in normal mode)
                val waveScale = 0.88f + 0.12f * waveProgress.coerceIn(0f, 1f)
                val waveAlpha = waveProgress.coerceIn(0f, 1f)
                withTransform({
                    translate(left = (1f - waveAlpha) * -10f, top = 0f)
                    scale(waveScale, waveScale, pivot = Offset(60f, 60f))
                }) {
                    val waveBrush = if (isIncognito) {
                        Brush.linearGradient(
                            colors = listOf(IncognitoBlueDark, IncognitoBlue, IncognitoBlueDark),
                            start = Offset(6f, 45f),
                            end = Offset(114f, 75f)
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(BreezeEmerald, BreezeEmeraldLight, BreezeEmerald),
                            start = Offset(6f, 45f),
                            end = Offset(114f, 75f)
                        )
                    }
                    drawPath(
                        path = wavePath,
                        brush = waveBrush,
                        alpha = waveAlpha
                    )
                }
            }
        }
    }

    if (withBadge) {
        Box(
            modifier = modifier
                .size(size)
                .then(
                    if (badgeElevation > 0.dp) Modifier.shadow(badgeElevation, badgeShape, clip = false)
                    else Modifier
                )
                .clip(badgeShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            canvasContent(Modifier.size(size * 0.86f))
        }
    } else {
        canvasContent(modifier.size(size))
    }
}

private fun buildBreezeWavePath(): Path = Path().apply {
    moveTo(6f, 60f)
    cubicTo(24f, 38f, 44f, 46f, 60f, 60f)
    cubicTo(76f, 74f, 96f, 82f, 114f, 60f)
    cubicTo(96f, 72f, 78f, 66f, 60f, 52f)
    cubicTo(42f, 38f, 24f, 46f, 6f, 60f)
    close()
}

/**
 * Animated launch intro overlay for pre-Android 12 devices that lack system animated splash icons.
 * Starts every animation track on frame 1 with no dead pre-start delay or post-finish pause while
 * preserving the original smooth animation durations. Can be skipped immediately by tapping anywhere.
 */
@Composable
fun BreezeLaunchSplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerAlpha = remember { Animatable(1f) }
    val logoScale = remember { Animatable(0.80f) }
    val waveProgress = remember { Animatable(0f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val ringBeamAngle = remember { Animatable(-210f) }

    LaunchedEffect(Unit) {
        val enterScale = launch {
            logoScale.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
        val enterWave = launch {
            waveProgress.animateTo(1f, tween(durationMillis = 460, easing = FastOutSlowInEasing))
        }
        val beamSweep = launch {
            ringBeamAngle.animateTo(210f, tween(durationMillis = 1050, easing = BeamEasing))
        }
        val enterText = launch {
            wordmarkAlpha.animateTo(1f, tween(durationMillis = 320, easing = LinearEasing))
        }
        enterScale.join()
        enterWave.join()
        enterText.join()
        launch {
            logoScale.animateTo(1.06f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
        }
        containerAlpha.animateTo(0f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
        beamSweep.cancel()
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = containerAlpha.value }
            .background(BreezeBadgeBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            BreezeLogoMark(
                size = 112.dp,
                isIncognito = false,
                animated = false,
                withBadge = false,
                waveProgress = waveProgress.value,
                staticBeamAngle = ringBeamAngle.value,
                modifier = Modifier.graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                }
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Breeze",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp
                ),
                color = Color.White,
                modifier = Modifier.graphicsLayer { alpha = wordmarkAlpha.value }
            )
        }
    }
}
