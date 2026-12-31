package app.breeze.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.data.BlockedElementRule
import app.breeze.browser.data.ElementPickerState

/**
 * Interactive single-element blocker overlay matching the dark grey semi-transparent
 * two-row pill floating window design:
 * - Row 1 (4 buttons): Undo | Redo | Shrink | Expand
 * - Row 2 (5 buttons): Preview | Scroll Up | Scroll Down | Cancel | Save
 */
@Composable
fun ElementPickerOverlay(
    host: String,
    pickerState: ElementPickerState,
    existingRulesForHost: List<BlockedElementRule>,
    onTapNormalized: (normX: Float, normY: Float) -> Unit,
    onDepthChange: (Int) -> Unit,
    onTogglePreview: (Boolean) -> Unit,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onSaveRules: (selectors: List<String>) -> Unit,
    onScrollPage: (direction: Int) -> Unit = {},
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val hasSelection = pickerState.selector.isNotBlank()

    var showConfirmSaveDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (showConfirmSaveDialog) {
            showConfirmSaveDialog = false
        } else {
            onCancel()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Transparent tap capture layer + single-element highlight boundary canvas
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

                if (top + height >= 0f && top <= size.height && left + width >= 0f && left <= size.width) {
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
        }

        // Passive top status pill showing the current selection (no extra controls)
        Surface(
            shape = CircleShape,
            color = Color(0xCC3C3E47),
            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.16f)),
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
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (hasSelection) {
                        "Selected: ${pickerState.selector}"
                    } else {
                        "Tap any element on $host to block"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 280.dp)
                )
            }
        }

        // Compact dark grey semi-transparent floating window (two rows of distinct pill buttons)
        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val isCompactWidth = maxWidth < 500.dp
            val containerCorner = if (isCompactWidth) 22.dp else 28.dp
            val containerHPad = if (isCompactWidth) 8.dp else 14.dp
            val containerVPad = 8.dp
            val rowSpacing = 6.dp
            val itemGap = if (isCompactWidth) 5.dp else 8.dp
            val pillHeight = 36.dp
            val iconSize = if (isCompactWidth) 13.dp else 16.dp
            val iconTextGap = if (isCompactWidth) 3.dp else 5.dp
            val labelSize = if (isCompactWidth) 10.sp else 12.5.sp
            val row2LabelSize = if (isCompactWidth) 9.sp else 12.sp
            val pillHPad = if (isCompactWidth) 4.dp else 10.dp

            Surface(
                shape = RoundedCornerShape(containerCorner),
                color = Color(0xB82A2C33),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .testTag("element_picker_floating_window")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = containerHPad, vertical = containerVPad),
                    verticalArrangement = Arrangement.spacedBy(rowSpacing)
                ) {
                    // ROW 1 (4 buttons): Undo | Redo | Shrink | Expand
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(itemGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PickerPillButton(
                            icon = BreezeIcons.Undo,
                            label = "Undo",
                            enabled = pickerState.canUndo,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = labelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_undo_button",
                            onClick = onUndo,
                            modifier = Modifier.weight(1f)
                        )
                        PickerPillButton(
                            icon = BreezeIcons.Redo,
                            label = "Redo",
                            enabled = pickerState.canRedo,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = labelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_redo_button",
                            onClick = onRedo,
                            modifier = Modifier.weight(1f)
                        )
                        PickerPillButton(
                            icon = BreezeIcons.Shrink,
                            label = "Shrink",
                            enabled = hasSelection && pickerState.depthIndex > 0,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = labelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_shrink_button",
                            onClick = { onDepthChange((pickerState.depthIndex - 1).coerceAtLeast(0)) },
                            modifier = Modifier.weight(1f)
                        )
                        PickerPillButton(
                            icon = BreezeIcons.Expand,
                            label = "Expand",
                            enabled = hasSelection && pickerState.depthIndex < pickerState.maxDepth,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = labelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_expand_button",
                            onClick = { onDepthChange((pickerState.depthIndex + 1).coerceAtMost(pickerState.maxDepth)) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // ROW 2 (5 buttons): Preview | Scroll Up | Scroll Down | Cancel | Save
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(itemGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PickerPillButton(
                            icon = if (pickerState.isPreviewHidden) BreezeIcons.Visibility else BreezeIcons.VisibilityOff,
                            label = if (pickerState.isPreviewHidden) "Show" else "Preview",
                            enabled = hasSelection,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = row2LabelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_preview_button",
                            onClick = { onTogglePreview(!pickerState.isPreviewHidden) },
                            modifier = Modifier.weight(if (isCompactWidth) 1.05f else 1f)
                        )
                        PickerPillButton(
                            icon = Icons.Rounded.KeyboardArrowUp,
                            label = "Scroll Up",
                            enabled = true,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = row2LabelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_scroll_up_button",
                            onClick = { onScrollPage(-1) },
                            modifier = Modifier.weight(if (isCompactWidth) 1.15f else 1.08f)
                        )
                        PickerPillButton(
                            icon = Icons.Rounded.KeyboardArrowDown,
                            label = "Scroll Down",
                            enabled = true,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = row2LabelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_scroll_down_button",
                            onClick = { onScrollPage(1) },
                            modifier = Modifier.weight(if (isCompactWidth) 1.3f else 1.18f)
                        )
                        PickerPillButton(
                            icon = Icons.Rounded.Close,
                            label = "Cancel",
                            enabled = true,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = row2LabelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_cancel_button",
                            onClick = onCancel,
                            modifier = Modifier.weight(if (isCompactWidth) 0.95f else 0.95f)
                        )
                        PickerPillButton(
                            icon = Icons.Rounded.Check,
                            label = "Save",
                            enabled = hasSelection,
                            height = pillHeight,
                            iconSize = iconSize,
                            iconTextGap = iconTextGap,
                            fontSize = row2LabelSize,
                            horizontalPadding = pillHPad,
                            testTag = "picker_save_button",
                            onClick = { if (hasSelection) showConfirmSaveDialog = true },
                            modifier = Modifier.weight(if (isCompactWidth) 0.88f else 0.9f)
                        )
                    }
                }
            }
        }
    }

    if (showConfirmSaveDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmSaveDialog = false },
            title = {
                Text(text = "Are you sure?")
            },
            text = {
                Text(text = "Do you want to remove this selected element from this website?")
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmSaveDialog = false },
                    modifier = Modifier.testTag("picker_save_cancel_button")
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmSaveDialog = false
                        val selector = pickerState.selector.trim()
                        if (selector.isNotEmpty()) {
                            onSaveRules(listOf(selector))
                        }
                    },
                    modifier = Modifier.testTag("picker_save_confirm_button")
                ) {
                    Text("Confirm")
                }
            }
        )
    }
}

@Composable
private fun PickerPillButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    height: Dp,
    iconSize: Dp,
    iconTextGap: Dp,
    fontSize: TextUnit,
    horizontalPadding: Dp,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (enabled) {
        Color(0xEB525560)
    } else {
        Color(0xCC3C3E47)
    }
    val borderColor = if (enabled) {
        Color.White.copy(alpha = 0.26f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val contentColor = if (enabled) {
        Color.White
    } else {
        Color.White.copy(alpha = 0.52f)
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(0.7.dp, borderColor),
        modifier = modifier
            .height(height)
            .semantics { contentDescription = label }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(iconTextGap))
            Text(
                text = label,
                color = contentColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}
