package app.breeze.browser.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val HUE_RAINBOW_COLORS = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000)
)

/**
 * High-performance HSV-based custom accent colour picker dialog.
 * - Uses Modifier.drawWithCache to cache GPU gradient brushes so continuous dragging has zero lag
 * - Updates preview swatches instantaneously without trailing tween animations
 * - Derives tonal preview cheaply from quantized HSV updates
 */
@Composable
fun CustomPalettePickerDialog(
    initialSeedArgb: Long,
    isDarkPreview: Boolean,
    usePureAmoledPreview: Boolean = false,
    onDismiss: () -> Unit,
    onApply: (Long) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val initialHsv = remember(initialSeedArgb) { ColorPaletteEngine.argbToHsv(initialSeedArgb) }

    var hue by remember(initialSeedArgb) { mutableFloatStateOf(initialHsv.hue) }
    var saturation by remember(initialSeedArgb) { mutableFloatStateOf(initialHsv.saturation) }
    var value by remember(initialSeedArgb) { mutableFloatStateOf(initialHsv.value) }
    var hexInput by remember(initialSeedArgb) {
        mutableStateOf(ColorPaletteEngine.argbToHex(initialSeedArgb))
    }
    var hexError by remember(initialSeedArgb) { mutableStateOf(false) }

    val selectedArgb by remember {
        derivedStateOf { ColorPaletteEngine.hsvToArgb(hue, saturation, value) }
    }
    val selectedColor by remember {
        derivedStateOf { Color(selectedArgb) }
    }
    // Quantize tonal preview key slightly so drag frames skip redundant full palette synthesis
    val tonalBucketKey by remember {
        derivedStateOf {
            val qH = (hue / 2f).toInt()
            val qS = (saturation * 50f).toInt()
            val qV = (value * 50f).toInt()
            (qH shl 16) or (qS shl 8) or qV
        }
    }
    val previewScheme = remember(tonalBucketKey, isDarkPreview, usePureAmoledPreview) {
        ColorPaletteEngine.generateScheme(
            seedArgb = selectedArgb,
            useDark = isDarkPreview,
            usePureAmoled = usePureAmoledPreview
        )
    }

    fun updateFromHsv(nextH: Float = hue, nextS: Float = saturation, nextV: Float = value) {
        val clampedH = nextH.coerceIn(0f, 360f)
        val clampedS = nextS.coerceIn(0f, 1f)
        val clampedV = nextV.coerceIn(0f, 1f)
        hue = clampedH
        saturation = clampedS
        value = clampedV
        val nextHex = ColorPaletteEngine.argbToHex(ColorPaletteEngine.hsvToArgb(clampedH, clampedS, clampedV))
        if (hexInput != nextHex) {
            hexInput = nextHex
        }
        if (hexError) {
            hexError = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 420.dp)
                .testTag("custom_palette_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Make Custom Palette",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("custom_palette_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Minimal Custom Accent Seed preview + Reset
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(selectedColor)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Custom Accent Seed",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = ColorPaletteEngine.argbToHex(selectedArgb),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val defHsv = ColorPaletteEngine.argbToHsv(ColorPaletteEngine.DEFAULT_CUSTOM_SEED_ARGB)
                                updateFromHsv(defHsv.hue, defHsv.saturation, defHsv.value)
                            },
                            modifier = Modifier.testTag("custom_palette_reset_button")
                        ) {
                            Text("Reset", fontSize = 13.sp)
                        }
                    }
                }

                // 2D Saturation/Value selector + Vertical Hue rainbow slider
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(188.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SatValCanvas(
                        hueProvider = { hue },
                        saturationProvider = { saturation },
                        valueProvider = { value },
                        onSatValChange = { s, v -> updateFromHsv(nextS = s, nextV = v) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("custom_palette_sv_canvas")
                    )
                    HueSliderCanvas(
                        hueProvider = { hue },
                        onHueChange = { h -> updateFromHsv(nextH = h) },
                        modifier = Modifier
                            .width(34.dp)
                            .fillMaxHeight()
                            .testTag("custom_palette_hue_slider")
                    )
                }

                // Selected Color preview + live tonal strip + HEX input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(selectedColor)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                )
                                Text(
                                    text = "Selected Color",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                            ) {
                                Box(Modifier.weight(1f).fillMaxHeight().background(Color(previewScheme.primary)))
                                Box(Modifier.weight(1f).fillMaxHeight().background(Color(previewScheme.primaryContainer)))
                                Box(Modifier.weight(1f).fillMaxHeight().background(Color(previewScheme.secondary)))
                                Box(Modifier.weight(1f).fillMaxHeight().background(Color(previewScheme.surfaceContainerHigh)))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val sanitized = raw.take(7)
                            hexInput = sanitized
                            val parsed = ColorPaletteEngine.parseHexToArgb(sanitized)
                            if (parsed != null) {
                                val next = ColorPaletteEngine.argbToHsv(parsed)
                                hue = next.hue
                                saturation = next.saturation
                                value = next.value
                                hexError = false
                            } else {
                                hexError = sanitized.isNotEmpty()
                            }
                        },
                        label = { Text("HEX") },
                        singleLine = true,
                        isError = hexError,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium
                        ),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier
                            .width(126.dp)
                            .testTag("custom_palette_hex_input")
                    )
                }
                if (hexError) {
                    Text(
                        text = "Enter a valid 6-digit hex code (e.g. #4B63B8).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("custom_palette_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (!hexError) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onApply(selectedArgb)
                            }
                        },
                        enabled = !hexError,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("custom_palette_apply_button")
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}

@Composable
private fun SatValCanvas(
    hueProvider: () -> Float,
    saturationProvider: () -> Float,
    valueProvider: () -> Float,
    onSatValChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(0.75.dp, borderColor, RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val s = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    val v = (1f - offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                    onSatValChange(s, v)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val s = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    val v = (1f - change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                    onSatValChange(s, v)
                }
            }
            .drawWithCache {
                val corner = CornerRadius(16.dp.toPx(), 16.dp.toPx())
                val verticalBlackBrush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
                val outerRadius = 11.dp.toPx()
                val innerRadius = 8.5.dp.toPx()
                val strokeRadius = 9.5.dp.toPx()
                val strokeStyle = Stroke(width = 2.4.dp.toPx())
                var cachedHue = Float.NaN
                var cachedHorizontalBrush = Brush.horizontalGradient(listOf(Color.White, Color.Red))

                onDrawBehind {
                    val h = hueProvider()
                    if (h != cachedHue) {
                        cachedHue = h
                        val pureHue = Color(ColorPaletteEngine.hsvToArgb(h, 1f, 1f))
                        cachedHorizontalBrush = Brush.horizontalGradient(listOf(Color.White, pureHue))
                    }
                    val s = saturationProvider().coerceIn(0f, 1f)
                    val v = valueProvider().coerceIn(0f, 1f)

                    drawRoundRect(brush = cachedHorizontalBrush, cornerRadius = corner)
                    drawRoundRect(brush = verticalBlackBrush, cornerRadius = corner)

                    val center = Offset(s * size.width, (1f - v) * size.height)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.42f),
                        radius = outerRadius,
                        center = center
                    )
                    drawCircle(
                        color = Color(ColorPaletteEngine.hsvToArgb(h, s, v)),
                        radius = innerRadius,
                        center = center
                    )
                    drawCircle(
                        color = Color.White,
                        radius = strokeRadius,
                        center = center,
                        style = strokeStyle
                    )
                }
            }
    )
}

@Composable
private fun HueSliderCanvas(
    hueProvider: () -> Float,
    onHueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(17.dp))
            .border(0.75.dp, borderColor, RoundedCornerShape(17.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val h = ((offset.y / size.height.toFloat()).coerceIn(0f, 1f)) * 360f
                    onHueChange(h)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val h = ((change.position.y / size.height.toFloat()).coerceIn(0f, 1f)) * 360f
                    onHueChange(h)
                }
            }
            .drawWithCache {
                val rainbowBrush = Brush.verticalGradient(HUE_RAINBOW_COLORS)
                val corner = CornerRadius(size.width / 2f, size.width / 2f)
                val thumbMargin = 10.dp.toPx()
                val outerRadius = 12.dp.toPx()
                val innerRadius = 9.5.dp.toPx()
                val strokeRadius = 10.5.dp.toPx()
                val strokeStyle = Stroke(width = 2.4.dp.toPx())

                onDrawBehind {
                    val h = hueProvider().coerceIn(0f, 360f)
                    drawRoundRect(brush = rainbowBrush, cornerRadius = corner)

                    val maxY = (size.height - thumbMargin).coerceAtLeast(thumbMargin)
                    val cy = ((h / 360f) * size.height).coerceIn(thumbMargin, maxY)
                    val center = Offset(size.width / 2f, cy)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.4f),
                        radius = outerRadius,
                        center = center
                    )
                    drawCircle(
                        color = Color(ColorPaletteEngine.hsvToArgb(h, 1f, 1f)),
                        radius = innerRadius,
                        center = center
                    )
                    drawCircle(
                        color = Color.White,
                        radius = strokeRadius,
                        center = center,
                        style = strokeStyle
                    )
                }
            }
    )
}
