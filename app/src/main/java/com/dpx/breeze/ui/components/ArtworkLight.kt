package com.dpx.breeze.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

@androidx.compose.runtime.Composable
internal fun landscapeTabletCover(): Boolean {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    return config.smallestScreenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp
}

internal fun Modifier.featherCover(enabled: Boolean, sides: Boolean): Modifier {
    if (!enabled) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val top = size.height * 0.18f
            val bottom = size.height * 0.22f
            // A smoothstep ramp with zero slope at both ends. Build the stops
            // only when the cover size changes, never on a playback tick.
            val mask = Array(17) { index ->
                val t = index / 16f
                t to Color.Black.copy(alpha = 1f - t * t * (3f - 2f * t))
            }
            val topEdge = Brush.verticalGradient(*mask, endY = top)
            val lowerEdge = Brush.verticalGradient(*mask, startY = size.height, endY = size.height - bottom)
            val side = size.width * 0.18f
            val left = if (sides) Brush.horizontalGradient(*mask, endX = side) else null
            val right = if (sides) Brush.horizontalGradient(*mask, startX = size.width, endX = size.width - side) else null
            onDrawWithContent {
                drawContent()
                if (left != null && right != null) {
                    val strip = Size(side, size.height)
                    drawRect(left, size = strip, blendMode = BlendMode.DstOut)
                    drawRect(right, Offset(size.width - side, 0f), strip, blendMode = BlendMode.DstOut)
                }
                drawRect(topEdge, size = Size(size.width, top), blendMode = BlendMode.DstOut)
                drawRect(lowerEdge, Offset(0f, size.height - bottom), Size(size.width, bottom), blendMode = BlendMode.DstOut)
            }
        }
}
