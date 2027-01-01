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
import androidx.compose.ui.unit.dp

// Keep LazyColumn on its own Compose canvas. Only erase pixels at the edges.
internal fun Modifier.softLyricEdges(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val depth = minOf(size.height * .12f, 36.dp.toPx())
            if (depth < 1f) return@drawWithCache onDrawWithContent { drawContent() }
            val band = Size(size.width, depth)
            val bottom = Offset(0f, size.height - depth)
            val colors = listOf(Color.Black, Color.Transparent)
            val topFade = Brush.verticalGradient(colors, endY = depth)
            val bottomFade = Brush.verticalGradient(colors, startY = size.height, endY = bottom.y)
            onDrawWithContent {
                drawContent()
                drawRect(topFade, size = band, blendMode = BlendMode.DstOut)
                drawRect(bottomFade, bottom, band, blendMode = BlendMode.DstOut)
            }
        }
