package app.breeze.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun formatTime12h(hhmm: String): String {
    val parts = hhmm.split(":")
    val h24 = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 2
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val isPm = h24 >= 12
    val h12 = when {
        h24 == 0 -> 12
        h24 > 12 -> h24 - 12
        else -> h24
    }
    val minStr = m.toString().padStart(2, '0')
    return "$h12:$minStr ${if (isPm) "PM" else "AM"}"
}

/**
 * Pure Jetpack Compose circular 12-hour AM/PM clock schedule picker.
 * Zero third-party picker libraries.
 */
@Composable
fun AnalogClockTimeDialog(
    initialHHMM: String,
    title: String = "Schedule download",
    onDismiss: () -> Unit,
    onConfirm: (hhmm: String) -> Unit
) {
    val parts = remember(initialHHMM) { initialHHMM.split(":") }
    val initH24 = remember(initialHHMM) { parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 2 }
    val initMin = remember(initialHHMM) { parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0 }

    var isPm by remember { mutableStateOf(initH24 >= 12) }
    var hour12 by remember {
        mutableIntStateOf(
            when {
                initH24 == 0 -> 12
                initH24 > 12 -> initH24 - 12
                else -> initH24
            }
        )
    }
    var minute by remember { mutableIntStateOf(initMin) }
    var pickingMinute by remember { mutableStateOf(false) }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val dialBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurface = MaterialTheme.colorScheme.onSurface
    val density = LocalDensity.current
    val labelTextSizePx = with(density) { 14.sp.toPx() }

    fun updateFromPoint(point: Offset, sizePx: Float) {
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val dx = point.x - cx
        val dy = point.y - cy
        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
        if (deg < 0) deg += 360.0
        if (pickingMinute) {
            minute = ((deg / 6.0).roundToInt()) % 60
        } else {
            val h = ((deg / 30.0).roundToInt()) % 12
            hour12 = if (h == 0) 12 else h
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Digital display + AM/PM toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    TimeDisplayPill(
                        text = hour12.toString().padStart(2, '0'),
                        active = !pickingMinute,
                        onClick = { pickingMinute = false }
                    )
                    Text(
                        text = ":",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium),
                        color = onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    TimeDisplayPill(
                        text = minute.toString().padStart(2, '0'),
                        active = pickingMinute,
                        onClick = { pickingMinute = true }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AmPmToggleCell(
                            label = "AM",
                            selected = !isPm,
                            onClick = { isPm = false }
                        )
                        AmPmToggleCell(
                            label = "PM",
                            selected = isPm,
                            onClick = { isPm = true }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Circular analog clock face
                Box(
                    modifier = Modifier
                        .size(236.dp)
                        .pointerInput(pickingMinute) {
                            detectTapGestures { offset ->
                                updateFromPoint(offset, size.width.toFloat())
                                if (!pickingMinute) pickingMinute = true
                            }
                        }
                        .pointerInput(pickingMinute) {
                            detectDragGestures(
                                onDragEnd = {
                                    if (!pickingMinute) pickingMinute = true
                                }
                            ) { change, _ ->
                                change.consume()
                                updateFromPoint(change.position, size.width.toFloat())
                            }
                        }
                ) {
                    val selectedValue = if (pickingMinute) minute else hour12
                    val angleRad = if (pickingMinute) {
                        (selectedValue * 6.0 - 90.0) * PI / 180.0
                    } else {
                        ((selectedValue % 12) * 30.0 - 90.0) * PI / 180.0
                    }

                    Canvas(modifier = Modifier.size(236.dp)) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val outerRadius = size.minDimension / 2f
                        val labelRadius = outerRadius - 28.dp.toPx()

                        drawCircle(color = dialBg, radius = outerRadius, center = center)

                        val tip = Offset(
                            x = center.x + (labelRadius * cos(angleRad)).toFloat(),
                            y = center.y + (labelRadius * sin(angleRad)).toFloat()
                        )

                        drawLine(
                            color = primary,
                            start = center,
                            end = tip,
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(color = primary, radius = 4.dp.toPx(), center = center)
                        drawCircle(color = primary, radius = 19.dp.toPx(), center = tip)

                        val textPaint = android.graphics.Paint().apply {
                            isAntiAlias = true
                            textAlign = android.graphics.Paint.Align.CENTER
                            textSize = labelTextSizePx
                            typeface = android.graphics.Typeface.DEFAULT_BOLD
                        }

                        val labels = if (pickingMinute) {
                            (0..55 step 5).toList()
                        } else {
                            (1..12).toList()
                        }

                        labels.forEachIndexed { idx, value ->
                            val theta = if (pickingMinute) {
                                (idx * 30.0 - 90.0) * PI / 180.0
                            } else {
                                ((value % 12) * 30.0 - 90.0) * PI / 180.0
                            }
                            val lx = center.x + (labelRadius * cos(theta)).toFloat()
                            val ly = center.y + (labelRadius * sin(theta)).toFloat()
                            val isSelected = if (pickingMinute) {
                                value == minute
                            } else {
                                value == hour12
                            }
                            textPaint.color = if (isSelected) onPrimary.toArgb() else onSurface.toArgb()
                            val fm = textPaint.fontMetrics
                            val baseline = ly - (fm.ascent + fm.descent) / 2f
                            drawContext.canvas.nativeCanvas.drawText(
                                if (pickingMinute) value.toString().padStart(2, '0') else value.toString(),
                                lx,
                                baseline,
                                textPaint
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val h24 = when {
                                isPm && hour12 < 12 -> hour12 + 12
                                !isPm && hour12 == 12 -> 0
                                else -> hour12
                            }
                            val hhmm = "${h24.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
                            onConfirm(hhmm)
                        },
                        shape = CircleShape
                    ) {
                        Text("Set time")
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeDisplayPill(
    text: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium),
            color = if (active) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun AmPmToggleCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
