package app.breeze.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.breeze.browser.data.BlockedElementRule
import app.breeze.browser.data.ElementPickerState

/**
 * Interactive Element Blocker overlay placed directly above the active WebView.
 * Features:
 * - Tap anywhere to select DOM element & draw normalized boundary overlay
 * - Continuous Expand (walk up to last page element) / Shrink controls
 * - Horizontal scroll Slider scrubbing ancestor depth
 * - Preview toggle (temporarily hide selected element)
 * - Add / Remove CSS rule for current host
 * - Cancel (restore preview and exit)
 */
@Composable
fun ElementPickerOverlay(
    host: String,
    pickerState: ElementPickerState,
    existingRulesForHost: List<BlockedElementRule>,
    onTapNormalized: (normX: Float, normY: Float) -> Unit,
    onDepthChange: (Int) -> Unit,
    onTogglePreview: (Boolean) -> Unit,
    onAddRule: (selector: String) -> Unit,
    onRemoveRule: (ruleId: String) -> Unit,
    onScrollPage: (direction: Int) -> Unit = {},
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val hasSelection = pickerState.selector.isNotBlank()
    val matchingRule = existingRulesForHost.firstOrNull { it.cssSelector == pickerState.selector }

    BackHandler(onBack = onCancel)

    Box(modifier = modifier.fillMaxSize()) {
        // Transparent tap capture layer + highlight boundary canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onTapNormalized(nx, ny)
                    }
                }
        ) {
            if (hasSelection && !pickerState.isPreviewHidden) {
                val left = pickerState.left * size.width
                val top = pickerState.top * size.height
                val width = (pickerState.width * size.width).coerceAtLeast(4f)
                val height = (pickerState.height * size.height).coerceAtLeast(4f)

                drawRoundRect(
                    color = accent.copy(alpha = 0.22f),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Top instructional pill
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = BreezeIcons.Block,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (hasSelection) {
                        "Selected: ${pickerState.selector}"
                    } else {
                        "Tap any element on $host to block"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Bottom control HUD
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Page scroll controls + subtle depth indicator (slider removed in favor of Expand/Shrink)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = { onScrollPage(-1) },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Scroll page up",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Scroll up", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { onScrollPage(1) },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Scroll page down",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Scroll down", maxLines = 1)
                    }
                }

                if (hasSelection && pickerState.maxDepth > 0) {
                    Text(
                        text = "Layer ${pickerState.depthIndex + 1}/${pickerState.maxDepth + 1} · Use Shrink / Expand to adjust",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }

                // Expand / Shrink / Preview row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onDepthChange((pickerState.depthIndex - 1).coerceAtLeast(0)) },
                        enabled = hasSelection && pickerState.depthIndex > 0,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Shrink", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { onDepthChange((pickerState.depthIndex + 1).coerceAtMost(pickerState.maxDepth)) },
                        enabled = hasSelection && pickerState.depthIndex < pickerState.maxDepth,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Expand", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { onTogglePreview(!pickerState.isPreviewHidden) },
                        enabled = hasSelection,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = BreezeIcons.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (pickerState.isPreviewHidden) "Show" else "Preview", maxLines = 1)
                    }
                }

                // Cancel + Add/Remove action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel")
                    }
                    Text(
                        text = "${existingRulesForHost.size} rule${if (existingRulesForHost.size == 1) "" else "s"} on site",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (matchingRule != null) {
                        Button(
                            onClick = { onRemoveRule(matchingRule.id) },
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Remove")
                        }
                    } else {
                        Button(
                            onClick = { if (hasSelection) onAddRule(pickerState.selector) },
                            enabled = hasSelection,
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            }
        }
    }
}
