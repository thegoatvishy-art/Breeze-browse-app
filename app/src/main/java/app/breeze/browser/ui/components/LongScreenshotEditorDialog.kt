package app.breeze.browser.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import app.breeze.browser.browser.screenshot.LongScreenshotCropBounds
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Compact non-blocking progress pill displayed while auto-scrolling and stitching a webpage.
 */
@Composable
fun LongScreenshotCaptureProgressPill(
    visible: Boolean,
    progress: Float,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f),
        modifier = modifier
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.testTag("long_screenshot_progress_pill")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
            ) {
                CircularProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    text = "Capturing ${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("long_screenshot_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

/**
 * Material 3 preview and vertical crop editor for a captured long webpage screenshot.
 * Supports top and bottom interactive crop handles, Save (Scoped Storage), and Share (FileProvider).
 */
@Composable
fun LongScreenshotEditorDialog(
    bitmap: Bitmap,
    pageTitle: String,
    isSaving: Boolean,
    isSharing: Boolean,
    savedSuccessfully: Boolean,
    statusMessage: String?,
    onSave: (LongScreenshotCropBounds) -> Unit,
    onShare: (LongScreenshotCropBounds) -> Unit,
    onDismiss: () -> Unit
) {
    var cropBounds by remember(bitmap) { mutableStateOf(LongScreenshotCropBounds()) }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val croppedRect = remember(bitmap, cropBounds) {
        cropBounds.computePixelRect(bitmap.width, bitmap.height)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .systemBarsPadding()
                .displayCutoutPadding(),
            contentAlignment = Alignment.Center
        ) {
            val isLandscape = maxWidth > maxHeight
            val outerHorizontalGap = if (isLandscape) 36.dp else 24.dp
            val outerVerticalGap = if (isLandscape) 24.dp else 32.dp
            val maxAllowedWidth = (maxWidth - outerHorizontalGap * 2).coerceAtLeast(160.dp)
            val maxAllowedHeight = (maxHeight - outerVerticalGap * 2).coerceAtLeast(180.dp)
            val cardWidth = if (isLandscape) {
                (maxWidth * 0.56f).coerceIn(maxAllowedWidth.coerceAtMost(280.dp), maxAllowedWidth.coerceAtMost(420.dp))
            } else {
                maxAllowedWidth.coerceAtMost(400.dp)
            }
            val cardHeight = if (isLandscape) {
                (maxHeight * 0.78f).coerceAtMost(maxAllowedHeight)
            } else {
                (maxHeight * 0.76f).coerceAtMost(maxAllowedHeight).coerceAtMost(640.dp)
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("long_screenshot_editor_dialog")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 6.dp,
                                end = 8.dp,
                                top = if (isLandscape) 2.dp else 6.dp,
                                bottom = if (isLandscape) 2.dp else 4.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("long_screenshot_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close screenshot preview"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Long screenshot",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${croppedRect.width} × ${croppedRect.height} px" +
                                    if (pageTitle.isNotBlank()) " · $pageTitle" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (cropBounds.isCropped) {
                            TextButton(
                                onClick = { cropBounds = cropBounds.reset() },
                                modifier = Modifier.testTag("long_screenshot_reset_crop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }

                    if (isSaving || isSharing) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                        )
                    } else {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }

                    // Preview & Crop Area
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .padding(
                                horizontal = if (isLandscape) 12.dp else 16.dp,
                                vertical = if (isLandscape) 6.dp else 10.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val density = LocalDensity.current
                        val handleTouchSizeDp = 48.dp
                        val verticalHandlePadDp = if (isLandscape) 14.dp else 20.dp
                        val verticalHandlePadPx = with(density) { (verticalHandlePadDp * 2).toPx() }
                        val maxPreviewWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val maxPreviewHeightPx = (with(density) { maxHeight.toPx() } - verticalHandlePadPx)
                            .coerceAtLeast(1f)

                        val aspect = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()
                        val naturalFitWidthPx = min(maxPreviewWidthPx, maxPreviewHeightPx * aspect)
                        val useScrollableWidth = !isLandscape && (naturalFitWidthPx / maxPreviewWidthPx) < 0.34f

                        val displayWidthPx = if (useScrollableWidth) {
                            (maxPreviewWidthPx * 0.68f).coerceAtLeast(min(maxPreviewWidthPx, 200f))
                        } else {
                            naturalFitWidthPx.coerceAtLeast(min(maxPreviewWidthPx, 72f))
                        }
                        val displayHeightPx = if (useScrollableWidth) {
                            (displayWidthPx / aspect).coerceAtLeast(maxPreviewHeightPx * 0.9f)
                        } else {
                            (displayWidthPx / aspect).coerceAtMost(maxPreviewHeightPx)
                        }

                        val displayWidthDp = with(density) { displayWidthPx.toDp() }
                        val displayHeightDp = with(density) { displayHeightPx.toDp() }
                        val currentBounds by rememberUpdatedState(cropBounds)

                        val scrollModifier = if (useScrollableWidth) {
                            Modifier.verticalScroll(rememberScrollState())
                        } else {
                            Modifier
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(scrollModifier),
                            contentAlignment = if (useScrollableWidth) Alignment.TopCenter else Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(vertical = verticalHandlePadDp)
                                    .width(displayWidthDp)
                                    .height(displayHeightDp)
                            ) {
                                // Full captured webpage image
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = "Captured webpage screenshot",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp))
                                )

                                val topMaskHeightPx = (displayHeightPx * cropBounds.topFraction)
                                    .coerceIn(0f, displayHeightPx)
                                val bottomKeepEndPx = (displayHeightPx * cropBounds.bottomFraction)
                                    .coerceIn(topMaskHeightPx, displayHeightPx)
                                val bottomMaskHeightPx = (displayHeightPx - bottomKeepEndPx)
                                    .coerceAtLeast(0f)

                                val maskColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.56f)

                                // Top excluded area mask
                                if (topMaskHeightPx > 1f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(with(density) { topMaskHeightPx.toDp() })
                                            .background(maskColor)
                                    )
                                }

                                // Bottom excluded area mask
                                if (bottomMaskHeightPx > 1f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(with(density) { bottomMaskHeightPx.toDp() })
                                            .offset { IntOffset(0, bottomKeepEndPx.roundToInt()) }
                                            .background(maskColor)
                                    )
                                }

                                // Active crop selection border frame
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(with(density) { (bottomKeepEndPx - topMaskHeightPx).coerceAtLeast(2f).toDp() })
                                        .offset { IntOffset(0, topMaskHeightPx.roundToInt()) }
                                        .border(
                                            width = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = RoundedCornerShape(4.dp)
                                        )
                                )

                                // Top draggable crop handle (48.dp touch target)
                                var topDragStart by remember { mutableFloatStateOf(0f) }
                                var topDragDelta by remember { mutableFloatStateOf(0f) }
                                val handleHalfPx = with(density) { (handleTouchSizeDp / 2).toPx() }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(handleTouchSizeDp)
                                        .offset { IntOffset(0, (topMaskHeightPx - handleHalfPx).roundToInt()) }
                                        .zIndex(5f)
                                        .semantics { contentDescription = "Top crop handle. Drag vertically to crop top." }
                                        .pointerInput(displayHeightPx) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    topDragStart = currentBounds.topFraction
                                                    topDragDelta = 0f
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    topDragDelta += dragAmount
                                                    val next = topDragStart + (topDragDelta / displayHeightPx)
                                                    cropBounds = currentBounds.updateTop(next)
                                                }
                                            )
                                        }
                                        .testTag("long_screenshot_crop_top_handle"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CropHandlePill(
                                        color = MaterialTheme.colorScheme.primary,
                                        borderColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                }

                                // Bottom draggable crop handle (48.dp touch target)
                                var bottomDragStart by remember { mutableFloatStateOf(1f) }
                                var bottomDragDelta by remember { mutableFloatStateOf(0f) }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(handleTouchSizeDp)
                                        .offset { IntOffset(0, (bottomKeepEndPx - handleHalfPx).roundToInt()) }
                                        .zIndex(5f)
                                        .semantics { contentDescription = "Bottom crop handle. Drag vertically to crop bottom." }
                                        .pointerInput(displayHeightPx) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    bottomDragStart = currentBounds.bottomFraction
                                                    bottomDragDelta = 0f
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    bottomDragDelta += dragAmount
                                                    val next = bottomDragStart + (bottomDragDelta / displayHeightPx)
                                                    cropBounds = currentBounds.updateBottom(next)
                                                }
                                            )
                                        }
                                        .testTag("long_screenshot_crop_bottom_handle"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CropHandlePill(
                                        color = MaterialTheme.colorScheme.primary,
                                        borderColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Status message banner
                    AnimatedVisibility(visible = !statusMessage.isNullOrBlank()) {
                        Surface(
                            color = if (savedSuccessfully) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMessage.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (savedSuccessfully) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    // Action bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = 14.dp,
                                vertical = if (isLandscape) 8.dp else 10.dp
                            ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onShare(cropBounds) },
                            enabled = !isSaving && !isSharing,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("long_screenshot_share_button")
                        ) {
                            if (isSharing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("Share")
                        }
                        Button(
                            onClick = { onSave(cropBounds) },
                            enabled = !isSaving && !isSharing,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("long_screenshot_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = if (savedSuccessfully) Icons.Rounded.Check else BreezeIcons.SaveOffline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (savedSuccessfully) "Saved" else "Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CropHandlePill(
    color: Color,
    borderColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(8.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.5.dp, borderColor, CircleShape)
        )
    }
}
