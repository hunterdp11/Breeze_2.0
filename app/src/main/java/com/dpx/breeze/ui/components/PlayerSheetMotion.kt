package com.dpx.breeze.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal fun sheetEase(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// Widen ahead of vertical travel so the header stays aligned with the finger.
internal fun sheetWidth(p: Float) = p * (1f + 0.78f * (1f - p))

internal fun dismissSheet(progress: Float, downwardSpeed: Float): Boolean =
    downwardSpeed > 0.55f || (progress < 0.78f && downwardSpeed > -0.55f)

/** @author DpX9 */
@Stable
internal class PlayerSheetMotion(open: Boolean) {
    var value by mutableFloatStateOf(if (open) 1f else 0f)
        private set
    var gesture by mutableIntStateOf(0)
        private set
    private var dragging = false
    private var velocity = 0f
    var heightPx = 1f

    fun drag(delta: Float, originTop: Float?) {
        if (!dragging) {
            dragging = true
            gesture++
        }
        value = (value - delta / travel(originTop)).coerceIn(0f, 1f)
    }

    private fun travel(originTop: Float?) = (originTop ?: heightPx).coerceAtLeast(1f)

    fun release(speed: Float?, originTop: Float?): Boolean {
        if (!dragging) return false
        dragging = false
        gesture++
        velocity = -((speed ?: 0f) / travel(originTop)).coerceIn(-6f, 6f)
        return speed != null && dismissSheet(value, -velocity)
    }

    suspend fun settle(open: Boolean, instant: Boolean, prepared: Boolean) {
        // Battery saver skips animations, but the header must still track an active drag.
        if (dragging && open) return
        val target = if (open) 1f else 0f
        dragging = false
        if (instant || abs(value - target) <= 0.001f) {
            velocity = 0f
            value = target
            return
        }
        val generation = gesture
        if (open && !prepared && value == 0f) withFrameNanos { }
        if (generation != gesture) return
        // Critical damping and a distance-limited velocity prevent a second edge reveal.
        val speed = if (open) velocity.coerceIn(0f, (1f - value) * 20f)
            else velocity.coerceIn(-value * 23f, 0f)
        velocity = 0f
        animate(value, target, initialVelocity = speed, animationSpec = spring(
            dampingRatio = 1f, stiffness = if (open) 420f else 560f,
            visibilityThreshold = 0.001f
        )) { position, _ ->
            if (generation == gesture && !dragging) value = position.coerceIn(0f, 1f)
        }
    }
}

internal fun Modifier.sheetContentMotion(progress: () -> Float) = graphicsLayer {
    compositingStrategy = CompositingStrategy.ModulateAlpha
    val p = progress()
    val remaining = 1f - sheetEase((p - 0.15f) / 0.85f)
    alpha = sheetEase((p - 0.14f) / 0.48f)
    translationY = remaining * 32.dp.toPx()
    scaleX = 1f - 0.036f * remaining
    scaleY = scaleX
}

// Only the header handles dismissal. Lists keep their own scroll and reorder gestures.
internal fun Modifier.sheetHandle(
    enabled: Boolean,
    drag: (Float) -> Unit,
    release: (Float?) -> Unit
) = pointerInput(enabled) {
    if (!enabled) return@pointerInput
    val tracker = VelocityTracker()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        tracker.resetTracking()
        tracker.addPosition(down.uptimeMillis, down.position)
        var excess = 0f
        val first = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
            if (over > 0f) {
                change.consume()
                excess = over
            }
        } ?: return@awaitEachGesture
        tracker.addPosition(first.uptimeMillis, first.position)
        drag(excess)
        var speed: Float? = null
        try {
            if (verticalDrag(first.id) { change ->
                val delta = change.positionChange().y
                tracker.addPosition(change.uptimeMillis, change.position)
                change.consume()
                drag(delta)
            }) speed = tracker.calculateVelocity().y
        } finally {
            release(speed)
        }
    }
}
