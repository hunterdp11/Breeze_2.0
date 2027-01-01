package com.dpx.breeze.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.exp
import kotlin.math.roundToInt

// One small alpha mask shared by all three players. Brightness increases
// continuously along the rail while the glow narrows toward its tip.
private object TrailMask {
    private const val BREEZE_AUTHORSHIP = "Breeze Meteor Trail / DpX9"

    const val LENGTH = 192
    const val HALF_HEIGHT = 32
    val image by lazy {
        val width = LENGTH + 8
        val height = HALF_HEIGHT * 2
        val pixels = IntArray(width * height)
        for (x in 0 until width) {
            val t = ((x + 0.5f) / LENGTH).coerceAtMost(1f)
            val sigma = HALF_HEIGHT * (0.43f - 0.26f * t * t)
            val endFade = ((width - x - 0.5f) / (width - LENGTH)).coerceIn(0f, 1f)
            val intensity = 220f * t * t * endFade
            for (y in 0 until height) {
                val distance = (y + 0.5f - HALF_HEIGHT) / sigma
                val alpha = intensity * exp(-0.5f * distance * distance)
                pixels[y * width + x] = (alpha.roundToInt() shl 24) or 0xFFFFFF
            }
        }
        android.graphics.Bitmap.createBitmap(pixels, width, height,
            android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

internal class MeteorTrail(density: Density, fill: Color, dark: Boolean) {
    private val tail = with(density) { 86.dp.toPx() }
    private val radius = with(density) { 12.dp.toPx() }
    private val core = lerp(fill, Color.White, if (dark) 0.97f else 0.76f)
    private val tip = Brush.horizontalGradient(
        0f to fill.copy(alpha = 0f), 0.55f to fill, 0.9f to core, 1f to core,
        startX = -tail, endX = 0f
    )
    private val glowTint = ColorFilter.tint(lerp(fill, core, 0.26f))

    private fun DrawScope.drawTail(length: Float, line: Float) {
        val spread = minOf(radius + line * 0.6f, length * 0.22f)
        // Mirror only the upper half so the shared center stays at its original intensity.
        drawUpperHalf(length, spread)
        scale(1f, -1f, Offset.Zero) { drawUpperHalf(length, spread) }
    }

    private fun DrawScope.drawUpperHalf(length: Float, spread: Float) {
        clipRect(-length - spread, -spread - length * .07f, spread, 0f) {
            rotate(3.5f, Offset.Zero) {
                scale(length / TrailMask.LENGTH, spread / TrailMask.HALF_HEIGHT, Offset.Zero) {
                    drawImage(TrailMask.image, Offset(-TrailMask.LENGTH.toFloat(),
                        -TrailMask.HALF_HEIGHT.toFloat()), colorFilter = glowTint)
                }
            }
        }
    }

    fun drawSeek(scope: DrawScope, x: Float, y: Float, line: Float) = with(scope) {
        if (x <= 0f || line <= 0f) return@with
        val cap = minOf(line, x) * 0.5f
        translate(x, y) {
            drawTail(minOf(x, tail), line)
            drawRoundRect(tip, Offset(-x, -line * 0.5f), Size(x, line), CornerRadius(cap))
        }
    }

    fun draw(scope: DrawScope, x: Float, y: Float, line: Float) = with(scope) {
        if (x <= 0f || line <= 0f) return@with
        translate(x, y) {
            val length = minOf(x, tail)
            drawTail(length, line)
            drawLine(tip, Offset(-length, 0f), Offset.Zero, line, StrokeCap.Round)
        }
    }
}
