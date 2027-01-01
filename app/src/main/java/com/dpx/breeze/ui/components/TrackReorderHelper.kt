package com.dpx.breeze.ui.components

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/**
 * Shared hold-and-drag reorder controller for [androidx.compose.foundation.lazy.LazyColumn]
 * lists (Up Next queue & custom user playlists) without extra drag handle icons.
 */
@Stable
class LazyDragReorderState internal constructor(
    internal val listState: LazyListState,
    private val headerCountProvider: () -> Int,
    private val itemCountProvider: () -> Int,
    private val findIndexByKey: (Any) -> Int,
    private val onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    private val haptic: HapticFeedback,
    private val autoScrollEdgePx: Float,
    private val maxAutoScrollPxPerSec: Float
) {
    var draggedKey by mutableStateOf<Any?>(null)
        private set

    private var fingerY by mutableFloatStateOf(0f)
    private var grabOffset = 0f
    private var pendingFrom = -1
    private var moved = false

    val isDragging: Boolean
        get() = draggedKey != null

    // Both the pointer and the row are expressed in LazyColumn coordinates.
    // Re-read the real layout offset after scrolling or moving a keyed item.
    val dragDeltaY: Float
        get() {
            val item = draggedItem() ?: return 0f
            return visualTop(item) - item.offset
        }

    private fun draggedItem(): LazyListItemInfo? {
        val key = draggedKey ?: return null
        return listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
    }

    private fun visualTop(item: LazyListItemInfo): Float {
        val info = listState.layoutInfo
        val top = info.beforeContentPadding
        val bottom = info.viewportSize.height - info.afterContentPadding
        return (fingerY - grabOffset).coerceIn(0f, (bottom - top - item.size).coerceAtLeast(0).toFloat())
    }

    internal fun trackAt(y: Float): LazyListItemInfo? {
        val info = listState.layoutInfo
        val offset = y + info.viewportStartOffset
        val first = headerCountProvider()
        val end = first + itemCountProvider()
        return info.visibleItemsInfo.firstOrNull {
            it.index in first until end && offset >= it.offset && offset < it.offset + it.size
        }
    }

    internal fun start(item: LazyListItemInfo, y: Float) {
        fingerY = y
        grabOffset = y - listState.layoutInfo.beforeContentPadding - item.offset
        moved = false
        pendingFrom = -1
        draggedKey = item.key
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    internal fun moveTo(y: Float) {
        if (fingerY == y) return
        moved = true
        fingerY = y
        swapIfNeeded()
    }

    internal fun end() {
        draggedKey = null
        pendingFrom = -1
        moved = false
    }

    internal suspend fun followEdge(key: Any) {
        listState.scroll(MutatePriority.UserInput) {
            var last = withFrameNanos { it }
            while (draggedKey == key) {
                val now = withFrameNanos { it }
                if (draggedKey != key) break
                val seconds = (now - last).coerceIn(0L, 32_000_000L) / 1_000_000_000f
                last = now
                if (!moved) continue
                val item = draggedItem() ?: break
                // Wait for the previous reorder to be measured before scrolling its row away.
                if (item.index == pendingFrom) continue
                val info = listState.layoutInfo
                val speed = edgeScrollSpeed(
                    fingerY, info.beforeContentPadding.toFloat(),
                    (info.viewportSize.height - info.afterContentPadding).toFloat(),
                    autoScrollEdgePx, maxAutoScrollPxPerSec
                )
                if ((speed < 0 && listState.canScrollBackward) || (speed > 0 && listState.canScrollForward)) {
                    scrollBy(speed * seconds)
                }
                swapIfNeeded()
            }
        }
    }

    private fun swapIfNeeded() {
        val item = draggedItem() ?: return
        if (item.index == pendingFrom) return
        pendingFrom = -1
        val first = headerCountProvider()
        val end = first + itemCountProvider()
        if (item.index !in first until end) return
        val mid = visualTop(item) + item.size * 0.5f
        var target = item.index
        for (other in listState.layoutInfo.visibleItemsInfo) {
            if (other.index !in first until end) continue
            val center = other.offset + other.size * 0.5f
            if (other.index > item.index && mid >= center) target = maxOf(target, other.index)
            if (other.index < item.index && mid <= center) target = minOf(target, other.index)
        }
        if (target == item.index || findIndexByKey(item.key) != item.index - first) return
        pendingFrom = item.index
        onMove(item.index - first, target - first)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
}

internal fun edgeScrollSpeed(y: Float, top: Float, bottom: Float, edge: Float, maxSpeed: Float): Float {
    val zone = minOf(edge, (bottom - top) / 3f)
    if (zone <= 0f) return 0f
    val depth = when {
        y < top + zone -> y - top - zone
        y > bottom - zone -> y - bottom + zone
        else -> return 0f
    }
    return (depth / zone).coerceIn(-1f, 1f) * maxSpeed
}

@Composable
fun rememberLazyDragReorderState(
    listState: LazyListState,
    headerCount: () -> Int,
    itemCount: () -> Int,
    findIndexByKey: (Any) -> Int,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit
): LazyDragReorderState {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val currentHeaderCount by rememberUpdatedState(headerCount)
    val currentItemCount by rememberUpdatedState(itemCount)
    val currentFindIndex by rememberUpdatedState(findIndexByKey)
    val currentOnMove by rememberUpdatedState(onMove)

    val edgePx = remember(density) { with(density) { 64.dp.toPx() } }
    val maxSpeedPx = remember(density) { with(density) { 760.dp.toPx() } }

    val state = remember(listState, haptic, edgePx, maxSpeedPx) {
        LazyDragReorderState(
            listState = listState,
            headerCountProvider = { currentHeaderCount() },
            itemCountProvider = { currentItemCount() },
            findIndexByKey = { currentFindIndex(it) },
            onMove = { from, to -> currentOnMove(from, to) },
            haptic = haptic,
            autoScrollEdgePx = edgePx,
            maxAutoScrollPxPerSec = maxSpeedPx
        )
    }

    LaunchedEffect(state, state.draggedKey) {
        state.draggedKey?.let { state.followEdge(it) }
    }
    return state
}

// Keep gesture ownership on the list. A row can be recycled during a long drag.
fun Modifier.dragReorderOnLongPress(
    state: LazyDragReorderState,
    enabled: Boolean
): Modifier = if (!enabled) this else pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val key = state.trackAt(down.position.y)?.key ?: return@awaitEachGesture
        val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
        val item = state.trackAt(held.position.y) ?: return@awaitEachGesture
        if (item.key != key) return@awaitEachGesture
        state.start(item, held.position.y)
        try {
            // After the long press, claim moves before nested scroll and swipe handlers.
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == held.id } ?: break
                if (change.isConsumed) break
                change.consume()
                if (!change.pressed) break
                state.moveTo(change.position.y)
            }
        } finally {
            state.end()
        }
    }
}
