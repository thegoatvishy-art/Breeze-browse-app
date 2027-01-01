package app.breeze.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.breeze.browser.browser.SplitPane
import app.breeze.browser.browser.SplitScreenState
import kotlin.math.roundToInt

/**
 * Displays two existing browser tabs simultaneously in an adaptive split layout:
 * - Portrait: stacked Top / Bottom with a draggable horizontal divider bar.
 * - Landscape / PC / wide windows (`maxWidth > maxHeight`): side-by-side Left / Right
 *   with a draggable vertical divider bar.
 *
 * Panes are kept as keyed siblings inside a single [Box] and positioned dynamically via
 * offset/size so swapping panes OR rotating between portrait and landscape preserves live
 * WebView instances, scroll positions, form state, and navigation stacks without recreation.
 */
@Composable
fun SplitScreenLayout(
    splitState: SplitScreenState,
    onDividerFractionChange: (Float) -> Unit,
    onToggleControls: () -> Unit,
    onHideControls: () -> Unit,
    onFocusPane: (SplitPane) -> Unit,
    onSwapPanes: () -> Unit,
    onCloseSplit: () -> Unit,
    modifier: Modifier = Modifier,
    paneContent: @Composable (tabId: Long, isFocused: Boolean, pane: SplitPane) -> Unit
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val visualDividerThickness = 14.dp
    val dividerTouchThickness = 48.dp

    val currentFraction by rememberUpdatedState(splitState.dividerFraction)
    val currentOnFractionChange by rememberUpdatedState(onDividerFractionChange)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .testTag("split_screen_layout")
    ) {
        val isSideBySide = maxWidth > maxHeight
        val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val totalHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val visualDividerPx = with(density) { visualDividerThickness.toPx() }
        val dividerTouchPx = with(density) { dividerTouchThickness.toPx() }

        val mainAxisTotalPx = if (isSideBySide) totalWidthPx else totalHeightPx
        val usableMainAxisPx = (mainAxisTotalPx - visualDividerPx).coerceAtLeast(1f)

        val firstPaneSizePx = (usableMainAxisPx * splitState.dividerFraction).coerceIn(
            usableMainAxisPx * SplitScreenState.MIN_DIVIDER_FRACTION,
            usableMainAxisPx * SplitScreenState.MAX_DIVIDER_FRACTION
        )
        val secondPaneOffsetPx = firstPaneSizePx + visualDividerPx
        val secondPaneSizePx = (mainAxisTotalPx - secondPaneOffsetPx).coerceAtLeast(0f)

        val firstPaneSizeDp = with(density) { firstPaneSizePx.toDp() }
        val secondPaneSizeDp = with(density) { secondPaneSizePx.toDp() }

        // Keep stable ordered IDs when iterating so Compose retains each tab's WebView subtree
        // across both pane swaps and portrait/landscape orientation switches.
        val orderedTabIds = remember(splitState.upperTabId, splitState.lowerTabId) {
            listOf(splitState.upperTabId, splitState.lowerTabId).sorted()
        }

        orderedTabIds.forEach { tabId ->
            key(tabId) {
                val pane = if (tabId == splitState.upperTabId) SplitPane.UPPER else SplitPane.LOWER
                val isFirstPane = pane == SplitPane.UPPER
                val isFocused = splitState.focusedPane == pane
                val borderColor by animateColorAsState(
                    targetValue = if (isFocused) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(160),
                    label = "split_pane_focus_border"
                )

                val paneBoundsModifier = if (isSideBySide) {
                    val leftOffsetPx = if (isFirstPane) 0 else secondPaneOffsetPx.roundToInt()
                    val widthDp = if (isFirstPane) firstPaneSizeDp else secondPaneSizeDp
                    Modifier
                        .fillMaxHeight()
                        .width(widthDp)
                        .offset { IntOffset(leftOffsetPx, 0) }
                } else {
                    val topOffsetPx = if (isFirstPane) 0 else secondPaneOffsetPx.roundToInt()
                    val heightDp = if (isFirstPane) firstPaneSizeDp else secondPaneSizeDp
                    Modifier
                        .fillMaxWidth()
                        .height(heightDp)
                        .offset { IntOffset(0, topOffsetPx) }
                }

                Box(
                    modifier = paneBoundsModifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(
                            width = 1.5.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .pointerInput(pane) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.changes.any { it.pressed && !it.previousPressed }) {
                                        onFocusPane(pane)
                                        if (splitState.controlsExpanded) {
                                            onHideControls()
                                        }
                                    }
                                }
                            }
                        }
                        .testTag(
                            if (isFirstPane) "split_pane_upper" else "split_pane_lower"
                        )
                ) {
                    paneContent(tabId, isFocused, pane)
                }
            }
        }

        // Visual slim divider bar centered between both panes.
        val dividerCenterPx = firstPaneSizePx + (visualDividerPx / 2f)
        val handleColor = if (splitState.controlsExpanded) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        }
        Box(
            modifier = if (isSideBySide) {
                Modifier
                    .fillMaxHeight()
                    .width(visualDividerThickness)
                    .offset { IntOffset(firstPaneSizePx.roundToInt(), 0) }
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(visualDividerThickness)
                    .offset { IntOffset(0, firstPaneSizePx.roundToInt()) }
            }
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .zIndex(4f),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = if (isSideBySide) {
                    Modifier
                        .width(4.dp)
                        .height(42.dp)
                } else {
                    Modifier
                        .width(42.dp)
                        .height(4.dp)
                }
                    .clip(CircleShape)
                    .background(handleColor)
            )
        }

        // Accessible 48.dp touch/drag target over the slim visual divider.
        var dragStartFraction by remember { mutableFloatStateOf(0.5f) }
        var accumulatedDragPx by remember { mutableFloatStateOf(0f) }
        val touchOffsetPx = (dividerCenterPx - dividerTouchPx / 2f)
            .coerceIn(0f, (mainAxisTotalPx - dividerTouchPx).coerceAtLeast(0f))

        Box(
            modifier = (if (isSideBySide) {
                Modifier
                    .fillMaxHeight()
                    .width(dividerTouchThickness)
                    .offset { IntOffset(touchOffsetPx.roundToInt(), 0) }
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(dividerTouchThickness)
                    .offset { IntOffset(0, touchOffsetPx.roundToInt()) }
            })
                .zIndex(5f)
                .semantics {
                    contentDescription = if (isSideBySide) {
                        "Split screen divider. Tap for swap and close controls, or drag horizontally to resize left and right panes."
                    } else {
                        "Split screen divider. Tap for swap and close controls, or drag vertically to resize top and bottom panes."
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleControls()
                    }
                )
                .pointerInput(isSideBySide, usableMainAxisPx) {
                    if (isSideBySide) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                dragStartFraction = currentFraction
                                accumulatedDragPx = 0f
                                onHideControls()
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                accumulatedDragPx += dragAmount
                                val next = dragStartFraction + (accumulatedDragPx / usableMainAxisPx)
                                currentOnFractionChange(next)
                            }
                        )
                    } else {
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragStartFraction = currentFraction
                                accumulatedDragPx = 0f
                                onHideControls()
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                accumulatedDragPx += dragAmount
                                val next = dragStartFraction + (accumulatedDragPx / usableMainAxisPx)
                                currentOnFractionChange(next)
                            }
                        )
                    }
                }
                .testTag("split_screen_divider")
        )

        // Compact Swap & Close Split controls revealed smoothly on divider tap.
        val controlsCenterOffsetPx = (dividerCenterPx - with(density) { 26.dp.toPx() })
            .coerceIn(
                with(density) { 8.dp.toPx() },
                (mainAxisTotalPx - with(density) { 60.dp.toPx() }).coerceAtLeast(0f)
            )

        Box(
            modifier = (if (isSideBySide) {
                Modifier
                    .fillMaxHeight()
                    .offset { IntOffset(controlsCenterOffsetPx.roundToInt(), 0) }
            } else {
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, controlsCenterOffsetPx.roundToInt()) }
            }).zIndex(6f),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = splitState.controlsExpanded,
                enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                    scaleIn(tween(180, easing = FastOutSlowInEasing), initialScale = 0.85f),
                exit = fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.88f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    border = BorderStroke(
                        width = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.testTag("split_screen_controls")
                ) {
                    if (isSideBySide) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSwapPanes()
                                },
                                modifier = Modifier.testTag("split_screen_swap_button")
                            ) {
                                Icon(
                                    imageVector = BreezeIcons.SwapVert,
                                    contentDescription = "Swap left and right panes",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer { rotationZ = 90f }
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.width(22.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCloseSplit()
                                },
                                modifier = Modifier.testTag("split_screen_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close split screen",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSwapPanes()
                                },
                                modifier = Modifier.testTag("split_screen_swap_button")
                            ) {
                                Icon(
                                    imageVector = BreezeIcons.SwapVert,
                                    contentDescription = "Swap panes",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            VerticalDivider(
                                modifier = Modifier.height(22.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCloseSplit()
                                },
                                modifier = Modifier.testTag("split_screen_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close split screen",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
