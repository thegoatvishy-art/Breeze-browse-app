package app.breeze.browser.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Pure list-reordering helper that moves an element from [fromIndex] to [toIndex]
 * while preserving element identity and preventing duplicates or out-of-bounds crashes.
 */
fun <T> moveListItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) {
        return items
    }
    val copy = items.toMutableList()
    val moved = copy.removeAt(fromIndex)
    copy.add(toIndex, moved)
    return copy
}

/**
 * Computes the target index within a reorderable section when the dragged item's
 * center is at [draggedCenterY] in viewport pixel coordinates. Uses a small midpoint
 * hysteresis factor on interior rows so neighboring rows never flicker back and forth,
 * while allowing exact first and last positions ([sectionLastIndex]) to be reached
 * cleanly even when the lifted tile is visually clamped inside section bounds.
 */
fun findSwapTargetIndex(
    draggedIndex: Int,
    draggedCenterY: Float,
    sectionItemBounds: List<Pair<Int, Pair<Int, Int>>>, // (sectionIndex, (topOffsetPx, heightPx))
    hysteresisRatio: Float = 0.08f,
    sectionLastIndex: Int? = null,
    draggedTopPx: Float? = null,
    draggedBottomPx: Float? = null
): Int? {
    var candidateDown: Int? = null
    var candidateUp: Int? = null
    for ((idx, bounds) in sectionItemBounds) {
        if (idx == draggedIndex) continue
        val top = bounds.first.toFloat()
        val height = bounds.second.coerceAtLeast(1).toFloat()
        val isBottomBoundary = sectionLastIndex != null && idx == sectionLastIndex
        val isTopBoundary = sectionLastIndex != null && idx == 0
        if (idx > draggedIndex) {
            val threshold = if (isBottomBoundary) 0f else height * hysteresisRatio
            val trigger = top + height * 0.5f + threshold
            val reachedBottomEdge = isBottomBoundary &&
                draggedBottomPx != null &&
                draggedBottomPx >= (top + height - 1f)
            if (draggedCenterY >= trigger || reachedBottomEdge) {
                candidateDown = maxOf(candidateDown ?: idx, idx)
            }
        } else {
            val threshold = if (isTopBoundary) 0f else height * hysteresisRatio
            val trigger = top + height * 0.5f - threshold
            val reachedTopEdge = isTopBoundary &&
                draggedTopPx != null &&
                draggedTopPx <= (top + 1f)
            if (draggedCenterY <= trigger || reachedTopEdge) {
                candidateUp = minOf(candidateUp ?: idx, idx)
            }
        }
    }
    return candidateDown ?: candidateUp
}

/**
 * Computes signed vertical auto-scroll speed (pixels per frame) based on proximity
 * to the top or bottom edge of the LazyColumn viewport. Returns 0f outside the edge zone.
 */
fun computeEdgeAutoScrollPx(
    draggedTopPx: Float,
    draggedBottomPx: Float,
    viewportStartPx: Int,
    viewportEndPx: Int,
    edgeZonePx: Float,
    maxSpeedPxPerFrame: Float,
    canScrollBackward: Boolean,
    canScrollForward: Boolean
): Float {
    if (edgeZonePx <= 0f || maxSpeedPxPerFrame <= 0f) return 0f
    val topThreshold = viewportStartPx + edgeZonePx
    val bottomThreshold = viewportEndPx - edgeZonePx
    return when {
        canScrollBackward && draggedTopPx < topThreshold -> {
            val proximity = ((topThreshold - draggedTopPx) / edgeZonePx).coerceIn(0f, 1f)
            -maxSpeedPxPerFrame * (proximity * proximity * 0.85f + 0.15f)
        }
        canScrollForward && draggedBottomPx > bottomThreshold -> {
            val proximity = ((draggedBottomPx - bottomThreshold) / edgeZonePx).coerceIn(0f, 1f)
            maxSpeedPxPerFrame * (proximity * proximity * 0.85f + 0.15f)
        }
        else -> 0f
    }
}

/**
 * Clamps a dragged item's desired top offset (in LazyColumn viewport pixels) strictly within
 * the rendered bounds of its own section so the lifted tile never visually escapes or overlaps
 * adjacent headers, footers, or sibling sections.
 */
fun clampDraggedTopToSectionBounds(
    desiredTopPx: Float,
    draggedHeightPx: Float,
    firstItemIndex: Int,
    firstItemTopPx: Float,
    lastItemIndex: Int,
    lastItemBottomPx: Float,
    sectionLastIndex: Int,
    viewportStartPx: Int,
    viewportEndPx: Int
): Float {
    val safeHeight = draggedHeightPx.coerceAtLeast(1f)
    val minTop = if (firstItemIndex == 0) {
        maxOf(firstItemTopPx, viewportStartPx.toFloat())
    } else {
        viewportStartPx.toFloat()
    }
    val maxTop = if (lastItemIndex >= sectionLastIndex) {
        minOf(lastItemBottomPx - safeHeight, viewportEndPx.toFloat() - safeHeight)
    } else {
        viewportEndPx.toFloat() - safeHeight
    }
    return if (maxTop >= minTop) {
        desiredTopPx.coerceIn(minTop, maxTop)
    } else {
        minTop
    }
}

/**
 * Computes whether edge auto-scrolling is permitted strictly within the active section bounds.
 */
fun canAutoScrollSection(
    scrollUp: Boolean,
    canListScroll: Boolean,
    firstSectionIdx: Int,
    firstSectionTopPx: Float,
    lastSectionIdx: Int,
    lastSectionBottomPx: Float,
    sectionLastIndex: Int,
    viewportStartPx: Int,
    viewportEndPx: Int
): Boolean {
    if (!canListScroll) return false
    return if (scrollUp) {
        if (firstSectionIdx < 0) return false
        val atSectionTop = firstSectionIdx == 0 && firstSectionTopPx >= viewportStartPx.toFloat() - 2f
        !atSectionTop
    } else {
        if (lastSectionIdx < 0) return false
        val atSectionBottom = lastSectionIdx >= sectionLastIndex && lastSectionBottomPx <= viewportEndPx.toFloat() + 2f
        !atSectionBottom
    }
}

/**
 * Coordinates smooth handle-only drag-and-drop reordering for a single section inside a LazyColumn.
 * Uses root-window coordinates for finger tracking so translationY, item animations, and automatic
 * scrolling stay locked under the user's finger with zero oscillation or flicker.
 */
@Stable
class ReorderableSectionState<T : Any>(
    val sectionKeyPrefix: String,
    val listState: LazyListState,
    initialItems: List<T>,
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback,
    private val keyOf: (T) -> String,
    private val edgeZonePx: Float,
    private val maxScrollPxPerFrame: Float,
    private val onCommitProvider: () -> (List<T>) -> Unit
) {
    var workingItems by mutableStateOf<List<T>>(initialItems)
        private set

    var isDragging by mutableStateOf(false)
        private set

    var draggedItemKey by mutableStateOf<String?>(null)
        private set

    var settlingItemKey by mutableStateOf<String?>(null)
        private set

    val settleOffsetY = Animatable(0f)

    private var preDragSnapshot: List<T> = emptyList()
    private var dragStartItemTopPx by mutableFloatStateOf(0f)
    private var dragStartItemHeightPx by mutableFloatStateOf(0f)
    private var startFingerRootY by mutableFloatStateOf(0f)
    private var currentFingerRootY by mutableFloatStateOf(0f)
    private var desiredTopPx by mutableFloatStateOf(0f)
    private var lastReportedSlotOffsetPx by mutableFloatStateOf(0f)
    private var listRootTopPx = 0f
    private var listRootBottomPx = 0f
    var activePointerId: PointerId? = null
        private set
    private var autoScrollJob: Job? = null
    private var settleJob: Job? = null

    fun updateListBoundsInRoot(topPx: Float, bottomPx: Float) {
        listRootTopPx = topPx
        listRootBottomPx = bottomPx
    }

    /**
     * Tracks whether the stationary LazyColumn-level drag listener is attached so row disposal
     * during rapid auto-scrolling never drops the dragged item prematurely.
     */
    internal var hasContainerTracker: Boolean = false

    /**
     * Synchronizes external backing list changes whenever this section is not actively dragging.
     */
    fun syncFromSource(sourceItems: List<T>) {
        if (!isDragging && settlingItemKey == null && workingItems != sourceItems) {
            workingItems = sourceItems
        } else if (!isDragging && settlingItemKey != null) {
            // Keep settled order aligned after commit
            workingItems = sourceItems
        }
    }

    fun fullKey(item: T): String = "$sectionKeyPrefix${keyOf(item)}"

    fun isItemDragged(item: T): Boolean = isDragging && draggedItemKey == keyOf(item)

    fun isItemSettling(item: T): Boolean = !isDragging && settlingItemKey == keyOf(item)

    fun itemTranslationY(item: T): Float {
        val id = keyOf(item)
        if (isDragging && draggedItemKey == id) {
            val info = findVisibleItemInfo(fullKey(item))
            val slotOffset = info?.offset?.toFloat() ?: lastReportedSlotOffsetPx
            lastReportedSlotOffsetPx = slotOffset
            val clampedTop = clampToCurrentSectionBounds(desiredTopPx)
            return clampedTop - slotOffset
        }
        if (!isDragging && settlingItemKey == id) {
            return settleOffsetY.value
        }
        return 0f
    }

    private fun findVisibleItemInfo(fullItemKey: String): LazyListItemInfo? =
        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == fullItemKey }

    private fun clampToCurrentSectionBounds(rawTopPx: Float): Float {
        if (workingItems.isEmpty()) return rawTopPx
        val layoutInfo = listState.layoutInfo
        val keyToIndex = HashMap<String, Int>(workingItems.size)
        workingItems.forEachIndexed { idx, item ->
            keyToIndex["$sectionKeyPrefix${keyOf(item)}"] = idx
        }
        var firstIdx = Int.MAX_VALUE
        var lastIdx = -1
        var minOffset = Float.POSITIVE_INFINITY
        var maxBottom = Float.NEGATIVE_INFINITY
        for (info in layoutInfo.visibleItemsInfo) {
            val keyStr = info.key as? String ?: continue
            val idx = keyToIndex[keyStr] ?: continue
            if (idx < firstIdx) firstIdx = idx
            if (idx > lastIdx) lastIdx = idx
            val top = info.offset.toFloat()
            val bottom = (info.offset + info.size).toFloat()
            if (top < minOffset) minOffset = top
            if (bottom > maxBottom) maxBottom = bottom
        }
        if (lastIdx < 0 || !minOffset.isFinite() || !maxBottom.isFinite()) {
            return rawTopPx
        }
        return clampDraggedTopToSectionBounds(
            desiredTopPx = rawTopPx,
            draggedHeightPx = dragStartItemHeightPx,
            firstItemIndex = firstIdx,
            firstItemTopPx = minOffset,
            lastItemIndex = lastIdx,
            lastItemBottomPx = maxBottom,
            sectionLastIndex = workingItems.lastIndex,
            viewportStartPx = layoutInfo.viewportStartOffset,
            viewportEndPx = layoutInfo.viewportEndOffset
        )
    }

    fun onHandleDragStart(itemKey: String, fingerRootY: Float, pointerId: PointerId? = null) {
        if (isDragging) return
        settleJob?.cancel()
        settleJob = null
        settlingItemKey = null

        val index = workingItems.indexOfFirst { keyOf(it) == itemKey }
        if (index < 0) return

        val info = findVisibleItemInfo("$sectionKeyPrefix$itemKey") ?: return

        preDragSnapshot = workingItems.toList()
        draggedItemKey = itemKey
        activePointerId = pointerId
        dragStartItemTopPx = info.offset.toFloat()
        dragStartItemHeightPx = info.size.toFloat()
        lastReportedSlotOffsetPx = info.offset.toFloat()
        startFingerRootY = fingerRootY
        currentFingerRootY = fingerRootY
        desiredTopPx = clampToCurrentSectionBounds(info.offset.toFloat())
        isDragging = true

        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        startAutoScrollLoop()
    }

    fun onHandleDragMove(fingerRootY: Float) {
        if (!isDragging || draggedItemKey == null) return
        currentFingerRootY = fingerRootY
        val rawTop = dragStartItemTopPx + (currentFingerRootY - startFingerRootY)
        desiredTopPx = clampToCurrentSectionBounds(rawTop)
        evaluateSwapIfNeeded()
    }

    fun onHandleDragEnd() {
        finishDrag(commit = true)
    }

    fun onHandleDragCancel() {
        finishDrag(commit = false)
    }

    fun dispose() {
        stopAutoScrollLoop()
        settleJob?.cancel()
        settleJob = null
        isDragging = false
        draggedItemKey = null
        settlingItemKey = null
    }

    private fun finishDrag(commit: Boolean) {
        stopAutoScrollLoop()
        val activeKey = draggedItemKey ?: return
        val fullActiveKey = "$sectionKeyPrefix$activeKey"
        val clampedTop = clampToCurrentSectionBounds(desiredTopPx)
        val currentTranslation = findVisibleItemInfo(fullActiveKey)?.let { info ->
            clampedTop - info.offset.toFloat()
        } ?: 0f

        val finalList = if (commit) workingItems.toList() else preDragSnapshot.toList()
        val orderChanged = commit && finalList != preDragSnapshot

        isDragging = false
        draggedItemKey = null
        activePointerId = null
        workingItems = finalList

        if (orderChanged) {
            onCommitProvider().invoke(finalList)
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)

        settleJob?.cancel()
        settlingItemKey = activeKey
        settleJob = scope.launch {
            try {
                settleOffsetY.snapTo(currentTranslation)
                if (abs(currentTranslation) > 0.5f) {
                    settleOffsetY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 440f
                        )
                    )
                }
            } finally {
                if (settlingItemKey == activeKey) {
                    settlingItemKey = null
                }
            }
        }
    }

    private fun evaluateSwapIfNeeded() {
        val activeKey = draggedItemKey ?: return
        val currentIndex = workingItems.indexOfFirst { keyOf(it) == activeKey }
        if (currentIndex < 0) return

        val layoutInfo = listState.layoutInfo
        val keyToIndex = HashMap<String, Int>(workingItems.size)
        workingItems.forEachIndexed { idx, item ->
            keyToIndex["$sectionKeyPrefix${keyOf(item)}"] = idx
        }

        val visibleBounds = layoutInfo.visibleItemsInfo.mapNotNull { info ->
            val keyStr = info.key as? String ?: return@mapNotNull null
            val idx = keyToIndex[keyStr] ?: return@mapNotNull null
            idx to (info.offset to info.size)
        }

        if (visibleBounds.isEmpty()) return

        // Skip stale pre-relayout frames where LazyColumn offsets have not caught up to the
        // latest swap yet, preventing rapid oscillation with mixed-height (e.g. Hidden) rows.
        val sortedByIndex = visibleBounds.sortedBy { it.first }
        var previousOffset = Int.MIN_VALUE
        for ((_, bounds) in sortedByIndex) {
            if (bounds.first < previousOffset) return
            previousOffset = bounds.first
        }

        val minVisibleIdx = sortedByIndex.first().first
        val maxVisibleIdx = sortedByIndex.last().first

        // Use the unclamped finger-driven position for swap hit-testing so clamping the
        // lifted tile visually inside its section never blocks reaching index 0 or lastIndex.
        val rawTop = dragStartItemTopPx + (currentFingerRootY - startFingerRootY)
        val rawBottom = rawTop + dragStartItemHeightPx
        val draggedCenterY = rawTop + dragStartItemHeightPx * 0.5f

        // If rapid auto-scroll briefly pushed the dragged slot outside the viewport, swap it
        // immediately into the nearest visible edge of this section so it stays under the finger.
        val targetIndex = when {
            currentIndex > maxVisibleIdx -> maxVisibleIdx
            currentIndex < minVisibleIdx -> minVisibleIdx
            sortedByIndex.size >= 2 -> findSwapTargetIndex(
                draggedIndex = currentIndex,
                draggedCenterY = draggedCenterY,
                sectionItemBounds = sortedByIndex,
                sectionLastIndex = workingItems.lastIndex,
                draggedTopPx = rawTop,
                draggedBottomPx = rawBottom
            )
            else -> null
        } ?: return

        if (targetIndex != currentIndex) {
            val anchorLazyIdx = listState.firstVisibleItemIndex
            val anchorScrollOffset = listState.firstVisibleItemScrollOffset
            val anchorInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == anchorLazyIdx }
            val anchorKey = anchorInfo?.key as? String
            val anchorInSection = anchorKey != null && anchorKey in keyToIndex
            val currentLazyIdx = layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == "$sectionKeyPrefix$activeKey" }?.index
            val targetLazyIdx = layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == "$sectionKeyPrefix${keyOf(workingItems[targetIndex])}" }?.index
            val affectsTopAnchor = anchorInSection && (
                currentLazyIdx == anchorLazyIdx || targetLazyIdx == anchorLazyIdx
            )

            val reordered = moveListItem(workingItems, currentIndex, targetIndex)
            if (reordered !== workingItems) {
                workingItems = reordered
                if (affectsTopAnchor) {
                    listState.requestScrollToItem(anchorLazyIdx, anchorScrollOffset)
                }
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    private fun startAutoScrollLoop() {
        autoScrollJob?.cancel()
        autoScrollJob = scope.launch {
            while (isActive && isDragging && draggedItemKey != null) {
                withFrameNanos { }
                if (!isDragging || draggedItemKey == null) break

                val layoutInfo = listState.layoutInfo
                val keyToIndex = HashMap<String, Int>(workingItems.size)
                workingItems.forEachIndexed { idx, item ->
                    keyToIndex["$sectionKeyPrefix${keyOf(item)}"] = idx
                }

                var firstSectionIdx = Int.MAX_VALUE
                var lastSectionIdx = -1
                var minOffset = Float.POSITIVE_INFINITY
                var maxBottom = Float.NEGATIVE_INFINITY
                for (info in layoutInfo.visibleItemsInfo) {
                    val keyStr = info.key as? String ?: continue
                    val idx = keyToIndex[keyStr] ?: continue
                    if (idx < firstSectionIdx) firstSectionIdx = idx
                    if (idx > lastSectionIdx) lastSectionIdx = idx
                    val top = info.offset.toFloat()
                    val bottom = (info.offset + info.size).toFloat()
                    if (top < minOffset) minOffset = top
                    if (bottom > maxBottom) maxBottom = bottom
                }
                if (lastSectionIdx < 0) firstSectionIdx = -1

                val allowScrollUp = canAutoScrollSection(
                    scrollUp = true,
                    canListScroll = listState.canScrollBackward,
                    firstSectionIdx = firstSectionIdx,
                    firstSectionTopPx = minOffset,
                    lastSectionIdx = lastSectionIdx,
                    lastSectionBottomPx = maxBottom,
                    sectionLastIndex = workingItems.lastIndex,
                    viewportStartPx = layoutInfo.viewportStartOffset,
                    viewportEndPx = layoutInfo.viewportEndOffset
                )
                val allowScrollDown = canAutoScrollSection(
                    scrollUp = false,
                    canListScroll = listState.canScrollForward,
                    firstSectionIdx = firstSectionIdx,
                    firstSectionTopPx = minOffset,
                    lastSectionIdx = lastSectionIdx,
                    lastSectionBottomPx = maxBottom,
                    sectionLastIndex = workingItems.lastIndex,
                    viewportStartPx = layoutInfo.viewportStartOffset,
                    viewportEndPx = layoutInfo.viewportEndOffset
                )

                val rawTop = dragStartItemTopPx + (currentFingerRootY - startFingerRootY)
                desiredTopPx = clampToCurrentSectionBounds(rawTop)

                // Drive auto-scroll from the actual finger position relative to the stationary
                // LazyColumn viewport so holding near/past the top edge scrolls smoothly without stopping.
                val hasBounds = listRootBottomPx > listRootTopPx
                val scrollViewportStart = if (hasBounds) 0 else layoutInfo.viewportStartOffset
                val scrollViewportEnd = if (hasBounds) {
                    (listRootBottomPx - listRootTopPx).toInt()
                } else {
                    layoutInfo.viewportEndOffset
                }
                val fingerCenterY = if (hasBounds) {
                    currentFingerRootY - listRootTopPx
                } else {
                    rawTop + dragStartItemHeightPx * 0.5f
                }
                val halfH = dragStartItemHeightPx.coerceAtLeast(1f) * 0.5f

                val scrollDelta = computeEdgeAutoScrollPx(
                    draggedTopPx = fingerCenterY - halfH,
                    draggedBottomPx = fingerCenterY + halfH,
                    viewportStartPx = scrollViewportStart,
                    viewportEndPx = scrollViewportEnd,
                    edgeZonePx = edgeZonePx,
                    maxSpeedPxPerFrame = maxScrollPxPerFrame,
                    canScrollBackward = allowScrollUp,
                    canScrollForward = allowScrollDown
                )

                if (scrollDelta != 0f) {
                    val consumed = listState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        desiredTopPx = clampToCurrentSectionBounds(rawTop)
                        evaluateSwapIfNeeded()
                    }
                }
            }
        }
    }

    private fun stopAutoScrollLoop() {
        autoScrollJob?.cancel()
        autoScrollJob = null
    }
}

/**
 * Attaches stationary viewport tracking and continuous pointer forwarding directly to the LazyColumn.
 * Prevents dragged tiles from dropping prematurely when scrolling near the top or bottom edge or
 * when a row temporarily leaves composition during rapid auto-scrolling.
 */
fun Modifier.reorderableListContainer(
    vararg states: ReorderableSectionState<*>
): Modifier = composed {
    val coordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentStates by rememberUpdatedState(states)
    this
        .onGloballyPositioned { c ->
            coordsRef[0] = c
            val top = c.localToRoot(androidx.compose.ui.geometry.Offset.Zero).y
            val bottom = top + c.size.height.toFloat()
            currentStates.forEach { state ->
                state.hasContainerTracker = true
                state.updateListBoundsInRoot(top, bottom)
            }
        }
        .pointerInput(currentStates.size) {
            awaitEachGesture {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val activeState = currentStates.firstOrNull { it.isDragging }
                    if (activeState == null) {
                        if (event.changes.none { it.pressed }) break
                        continue
                    }
                    val targetId = activeState.activePointerId
                    val change = if (targetId != null) {
                        event.changes.firstOrNull { it.id == targetId }
                    } else {
                        event.changes.firstOrNull()
                    }
                    if (change == null) {
                        if (event.changes.none { it.pressed }) {
                            activeState.onHandleDragEnd()
                            break
                        }
                        continue
                    }
                    val c = coordsRef[0]
                    val rootY = c
                        ?.takeIf { it.isAttached }
                        ?.localToRoot(change.position)
                        ?.y ?: change.position.y
                    if (!change.pressed) {
                        change.consume()
                        activeState.onHandleDragEnd()
                        break
                    }
                    change.consume()
                    activeState.onHandleDragMove(rootY)
                }
            }
        }
}

@Composable
fun <T : Any> rememberReorderableSectionState(
    sectionKeyPrefix: String,
    items: List<T>,
    listState: LazyListState,
    keyOf: (T) -> String,
    edgeZoneDp: Dp = 96.dp,
    maxScrollDpPerFrame: Dp = 18.dp,
    onCommit: (List<T>) -> Unit
): ReorderableSectionState<T> {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentOnCommit by rememberUpdatedState(onCommit)
    val edgeZonePx = remember(density, edgeZoneDp) { with(density) { edgeZoneDp.toPx() } }
    val maxScrollPx = remember(density, maxScrollDpPerFrame) { with(density) { maxScrollDpPerFrame.toPx() } }

    val state = remember(sectionKeyPrefix, listState) {
        ReorderableSectionState(
            sectionKeyPrefix = sectionKeyPrefix,
            listState = listState,
            initialItems = items,
            scope = scope,
            haptics = haptics,
            keyOf = keyOf,
            edgeZonePx = edgeZonePx,
            maxScrollPxPerFrame = maxScrollPx,
            onCommitProvider = { currentOnCommit }
        )
    }

    LaunchedEffect(items) {
        state.syncFromSource(items)
    }

    DisposableEffect(state) {
        onDispose { state.dispose() }
    }

    return state
}

/**
 * Container for an individual reorderable row inside a LazyColumn.
 * Keeps the item's resting slot as clean empty background space whenever the item is
 * lifted above the list, and animates elevation, scale, and border smoothly during drag and settle.
 */
@Composable
fun <T : Any> ReorderableItemContainer(
    state: ReorderableSectionState<T>,
    item: T,
    itemShape: Shape,
    modifier: Modifier = Modifier,
    enableRowLongPressDrag: Boolean = false,
    content: @Composable (
        isDragged: Boolean,
        dragHandle: @Composable (contentDescription: String, handleTint: Color) -> Unit
    ) -> Unit
) {
    ReorderableItemContainer(
        state = state,
        item = item,
        itemShape = itemShape,
        modifier = modifier,
        enableRowLongPressDrag = enableRowLongPressDrag,
        onRowLongPressEnabledContent = { isDragged, dragHandle, _ ->
            content(isDragged, dragHandle)
        }
    )
}

@Composable
fun <T : Any> ReorderableItemContainer(
    state: ReorderableSectionState<T>,
    item: T,
    itemShape: Shape,
    modifier: Modifier = Modifier,
    enableRowLongPressDrag: Boolean = false,
    onRowLongPressEnabledContent: @Composable (
        isDragged: Boolean,
        dragHandle: @Composable (contentDescription: String, handleTint: Color) -> Unit,
        rowDragModifier: Modifier
    ) -> Unit
) {
    val isDragged = state.isItemDragged(item)
    val isSettling = state.isItemSettling(item)
    val isLifted = isDragged || isSettling
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme

    val scale by animateFloatAsState(
        targetValue = if (isDragged) 1.018f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 440f
        ),
        label = "reorder_scale"
    )
    val elevationDp by animateDpAsState(
        targetValue = if (isDragged) 10.dp else 0.dp,
        animationSpec = tween(durationMillis = 150),
        label = "reorder_elevation"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isDragged) colors.primary.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(durationMillis = 150),
        label = "reorder_border"
    )

    val itemKey = remember(item) { state.fullKey(item).removePrefix(state.sectionKeyPrefix) }
    var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val rowDragModifier = if (enableRowLongPressDrag) {
        Modifier
            .onGloballyPositioned { rowCoords = it }
            .longPressDragToReorder(
                itemKey = itemKey,
                coordsProvider = { rowCoords },
                hasContainerTracker = { state.hasContainerTracker },
                onDragStart = { rootY, pointerId -> state.onHandleDragStart(itemKey, rootY, pointerId) },
                onDragMove = { rootY -> state.onHandleDragMove(rootY) },
                onDragEnd = { state.onHandleDragEnd() },
                onDragCancel = { state.onHandleDragCancel() }
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragged) 10f else if (isSettling) 5f else 0f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = state.itemTranslationY(item)
                    scaleX = scale
                    scaleY = scale
                    shadowElevation = with(density) { elevationDp.toPx() }
                    shape = itemShape
                    clip = false
                }
                .then(
                    if (isLifted) {
                        Modifier.border(BorderStroke(1.2.dp, borderColor), itemShape)
                    } else {
                        Modifier
                    }
                )
        ) {
            onRowLongPressEnabledContent(
                isDragged,
                { desc, tint ->
                    if (enableRowLongPressDrag) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .semantics { this.contentDescription = desc }
                        ) {
                            Icon(
                                imageVector = BreezeIcons.ReorderHandle,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    } else {
                        ThreeLineDragHandle(
                            itemKey = itemKey,
                            contentDescription = desc,
                            tint = tint,
                            hasContainerTracker = { state.hasContainerTracker },
                            onDragStart = { rootY, pointerId -> state.onHandleDragStart(itemKey, rootY, pointerId) },
                            onDragMove = { rootY -> state.onHandleDragMove(rootY) },
                            onDragEnd = { state.onHandleDragEnd() },
                            onDragCancel = { state.onHandleDragCancel() }
                        )
                    }
                },
                rowDragModifier
            )
        }
    }
}

private fun Modifier.longPressDragToReorder(
    itemKey: String,
    coordsProvider: () -> LayoutCoordinates?,
    hasContainerTracker: () -> Boolean,
    onDragStart: (fingerRootY: Float, pointerId: PointerId) -> Unit,
    onDragMove: (fingerRootY: Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
): Modifier = pointerInput(itemKey) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val longPress = awaitLongPressOrCancellation(down.id)
        if (longPress == null) return@awaitEachGesture

        val startCoords = coordsProvider()
        val startRootY = startCoords
            ?.takeIf { it.isAttached }
            ?.localToRoot(longPress.position)
            ?.y ?: longPress.position.y
        val pointerId = longPress.id
        onDragStart(startRootY, pointerId)
        longPress.consume()

        // When the stationary LazyColumn-level tracker is mounted, it owns move/release events
        // so scrolling the row temporarily out of view cannot cancel or drop the active drag.
        if (hasContainerTracker()) return@awaitEachGesture

        var dragging = true
        while (dragging) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId }
            if (change == null) {
                onDragCancel()
                dragging = false
                break
            }
            if (!change.pressed) {
                change.consume()
                onDragEnd()
                dragging = false
                break
            }
            if (change.positionChange().y != 0f || change.positionChange().x != 0f) {
                change.consume()
            }
            val currentCoords = coordsProvider()
            val rootY = currentCoords
                ?.takeIf { it.isAttached }
                ?.localToRoot(change.position)
                ?.y ?: change.position.y
            onDragMove(rootY)
        }
    }
}

@Composable
private fun ThreeLineDragHandle(
    itemKey: String,
    contentDescription: String,
    tint: Color,
    hasContainerTracker: () -> Boolean,
    onDragStart: (fingerRootY: Float, pointerId: PointerId) -> Unit,
    onDragMove: (fingerRootY: Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .semantics { this.contentDescription = contentDescription }
            .onGloballyPositioned { coords = it }
            .longPressDragToReorder(
                itemKey = itemKey,
                coordsProvider = { coords },
                hasContainerTracker = hasContainerTracker,
                onDragStart = onDragStart,
                onDragMove = onDragMove,
                onDragEnd = onDragEnd,
                onDragCancel = onDragCancel
            )
    ) {
        Icon(
            imageVector = BreezeIcons.ReorderHandle,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}
