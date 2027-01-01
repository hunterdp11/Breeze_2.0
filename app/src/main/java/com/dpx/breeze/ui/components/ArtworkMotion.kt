package com.dpx.breeze.ui.components

import android.os.Build
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import com.dpx.breeze.ui.theme.BreezeTheme

internal val LocalArtworkMotion = staticCompositionLocalOf<ArtworkMotion?> { null }

@Composable
internal fun rememberArtworkMotion(): ArtworkMotion? {
    val enabled = !BreezeTheme.batterySaver && Build.VERSION.SDK_INT >= 29 &&
        android.animation.ValueAnimator.areAnimatorsEnabled()
    return remember(enabled) { if (enabled) ArtworkMotion() else null }
}

/** @author DpX9 */
// Only the selected tile records a display list. Its content is reused during
// the existing push animation, including cached artwork and playlist mosaics.
@Stable
internal class ArtworkMotion {
    private var origin: Tile? by mutableStateOf(null)
    private var recording: Any? by mutableStateOf(null)
    private var start = Offset.Zero
    private var frame: LayoutCoordinates? = null
    private var target: LayoutCoordinates? = null
    private var endRadius = 0f
    private var progress: (() -> Float)? = null
    private val outline = android.graphics.Outline()

    inner class Tile(val radius: Dp) {
        var selected by mutableStateOf(false)
        private var coords: LayoutCoordinates? = null
        fun open() {
            val at = coords?.takeIf { it.isAttached } ?: return
            start = at.positionInRoot()
            recording = null
            origin?.selected = false
            selected = true
            origin = this
        }

        fun modifier() = Modifier.onPlaced { coords = it }.drawWithContent {
            if (!selected || Build.VERSION.SDK_INT < 29 ||
                !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                drawContent()
            } else if (recording == null && size.minDimension > 0f) {
                val w = size.width.toInt()
                val h = size.height.toInt()
                val node = android.graphics.RenderNode("Breeze artwork")
                node.setPosition(0, 0, w, h)
                val old = drawContext.canvas
                val canvas = node.beginRecording(w, h)
                try {
                    drawContext.canvas = Canvas(canvas)
                    drawContent()
                } finally {
                    drawContext.canvas = old
                    node.endRecording()
                }
                recording = node
                old.nativeCanvas.drawRenderNode(node)
            } else if (target?.isAttached != true || (progress?.invoke() ?: 0f) <= 0f) {
                drawContent()
            }
        }
    }

    fun clear() {
        origin?.selected = false
        origin = null
        recording = null
        progress = null
        target = null
        frame = null
    }

    fun viewport() = Modifier.onPlaced { frame = it }

    fun destination(radius: Dp) = Modifier.onPlaced { target = it }.drawWithContent {
        endRadius = radius.toPx()
        val viewport = frame
        if (recording == null || viewport?.isAttached != true ||
            artworkOpacity(progress?.invoke() ?: 1f, viewport.size.width.toFloat()) < 1f) drawContent()
    }

    @Composable
    fun Overlay(scope: BoxScope, fraction: () -> Float) {
        if (origin == null || Build.VERSION.SDK_INT < 29) return
        SideEffect { progress = fraction }
        var host by remember { mutableStateOf<LayoutCoordinates?>(null) }
        Spacer(with(scope) { Modifier.matchParentSize() }.onPlaced { host = it }
            .graphicsLayer().drawBehind {
                val node = recording as? android.graphics.RenderNode ?: return@drawBehind
                val p = fraction().coerceIn(0f, 1f)
                val parent = frame?.takeIf { it.isAttached } ?: return@drawBehind
                val dest = target?.takeIf { it.isAttached } ?: return@drawBehind
                val source = origin ?: return@drawBehind
                val root = host?.takeIf { it.isAttached } ?: return@drawBehind
                val canvas = drawContext.canvas.nativeCanvas
                if (!canvas.isHardwareAccelerated) return@drawBehind
                if (p <= 0f || p >= 1f || dest.size.width == 0 || dest.size.height == 0) return@drawBehind
                val from = start - root.positionInRoot()
                val to = parent.localPositionOf(dest, Offset.Zero)
                val width = node.width + (dest.size.width - node.width) * p
                val height = node.height + (dest.size.height - node.height) * p
                val corner = source.radius.toPx().coerceAtMost(node.width * .5f)
                val r = corner + (endRadius - corner) * p
                val x = from.x + (to.x - from.x) * p
                val y = from.y + (to.y - from.y) * p
                node.alpha = artworkOpacity(p, parent.size.width.toFloat())
                val saved = canvas.save()
                canvas.translate(x, y)
                canvas.scale(width / node.width, height / node.height)
                outline.setRoundRect(0, 0, node.width, node.height, r * node.width / width)
                node.setOutline(outline)
                node.clipToOutline = true
                canvas.drawRenderNode(node)
                canvas.restoreToCount(saved)
            })
    }
}

@Composable
internal fun artworkDestination(radius: Dp) =
    LocalArtworkMotion.current?.destination(radius) ?: Modifier
