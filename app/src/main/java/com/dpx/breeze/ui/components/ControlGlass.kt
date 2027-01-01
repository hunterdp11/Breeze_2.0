package com.dpx.breeze.ui.components

import com.dpx.breeze.R
import com.dpx.breeze.uiText

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dpx.breeze.ui.theme.BreezeTheme

@Composable
internal fun rememberControlGlass(fallback: Color = Color.Transparent): Modifier {
    val dark = BreezeTheme.colors.isDark
    val saver = !BreezeTheme.glassEnabled
    return remember(dark, saver, fallback) {
        if (saver) Modifier.background(fallback, androidx.compose.foundation.shape.CircleShape)
        else Modifier.controlGlass(dark)
    }
}

// A single shaded fill and one continuous rim for larger panels. No backdrop
// capture or animated state per row. The host clips content to the same radius.
@Composable
internal fun rememberPanelGlass(radius: Dp): Modifier {
    val c = BreezeTheme.colors
    val saver = !BreezeTheme.glassEnabled
    val base = c.cardBg
    val dark = c.isDark
    return remember(base, dark, saver, radius) {
        if (saver) Modifier.background(base) else Modifier.drawWithCache {
            val sheen = Brush.verticalGradient(
                listOf(lerp(base, Color.White, if (dark) 0.075f else 0.75f), base),
                endY = minOf(size.height, 76.dp.toPx()).coerceAtLeast(1f)
            )
            val edge = if (dark) Color.White else Color(0xFF49627C)
            val rim = Brush.linearGradient(
                0f to edge.copy(alpha = 0.26f),
                0.32f to edge.copy(alpha = 0.085f),
                0.72f to edge.copy(alpha = 0.045f),
                1f to edge.copy(alpha = 0.18f)
            )
            val width = 0.85.dp.toPx()
            val stroke = Stroke(width)
            val inset = Offset(width / 2f, width / 2f)
            val inner = Size((size.width - width).coerceAtLeast(0f), (size.height - width).coerceAtLeast(0f))
            val corner = CornerRadius(radius.toPx() - width / 2f)
            onDrawBehind {
                drawRect(sheen)
                drawRoundRect(rim, topLeft = inset, size = inner, cornerRadius = corner, style = stroke)
            }
        }
    }
}

// Cache the optics at the control's measured size. The moving artwork shows
// through the translucent body. Only press feedback reads per-frame state.
internal fun Modifier.controlGlass(
    dark: Boolean,
    primary: Boolean = false,
    pressure: State<Float>? = null
): Modifier = drawWithCache {
    val diameter = size.minDimension
    val w = if (primary) diameter else size.width
    val h = diameter
    val inset = (size.width - w) / 2f
    val y = (size.height - h) / 2f
    val r = h * 0.5f
    val bounds = Size(w, h)
    val corner = CornerRadius(r)
    val stroke = (if (primary) 1.15.dp else 0.95.dp).toPx()
    val rim = Stroke(stroke)
    val edgeSize = Size((w - stroke).coerceAtLeast(0f), (h - stroke).coerceAtLeast(0f))
    val edgeOffset = Offset(stroke * 0.5f, stroke * 0.5f)
    val base = if (dark) Color.Black.copy(alpha = 0.19f) else Color.White.copy(alpha = 0.48f)
    val pearl = if (dark) Color.White else Color(0xFF6985A4)
    val body = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (dark) 0.32f else 0.97f),
        0.22f to pearl.copy(alpha = if (primary) 0.17f else 0.09f),
        0.62f to pearl.copy(alpha = if (primary) 0.065f else 0.025f),
        0.88f to pearl.copy(alpha = 0.10f),
        1f to Color.White.copy(alpha = if (dark) 0.24f else 0.72f),
        endY = h
    )
    val border = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.96f),
        0.22f to (if (dark) Color(0x9398DAFF) else Color(0x886484A0)),
        0.46f to pearl.copy(alpha = 0.16f),
        0.72f to pearl.copy(alpha = 0.22f),
        0.91f to (if (dark) Color(0xA6FFD4B1) else Color(0x84977E76)),
        1f to Color.White.copy(alpha = 0.89f),
        end = Offset(w, h)
    )
    val specular = if (!primary) null else Brush.radialGradient(
        listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), Offset(r, r), r * 0.76f
    )
    onDrawBehind {
        if (r <= stroke) return@onDrawBehind
        val force = pressure?.value ?: 0f
        translate(inset, y) {
            drawRoundRect(base, size = bounds, cornerRadius = corner)
            drawRoundRect(body, size = bounds, cornerRadius = corner)
            if (specular != null) {
                // Move the reflected light across the lens as the button compresses.
                translate(r * (force * 0.55f - 0.43f), -r * (0.59f - force * 0.23f)) {
                    drawCircle(specular, radius = r * 0.76f, center = Offset(r, r), alpha = 0.58f + 0.42f * force)
                }
            }
            drawRoundRect(border, topLeft = edgeOffset, size = edgeSize,
                cornerRadius = CornerRadius(r - stroke * 0.5f), style = rim)
        }
    }
}


@Composable
internal fun GlassBackIcon(
    diameter: Dp = 38.dp,
    description: String = uiText(R.string.ui_back)
) {
    val colors = BreezeTheme.colors
    Box(Modifier.size(diameter).then(rememberControlGlass(colors.elevatedSurfaceBg)),
        contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, description, Modifier.size(20.dp),
            tint = colors.textPrimary)
    }
}

@Composable
internal fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    ElasticIconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(Modifier.size(36.dp).then(rememberControlGlass(BreezeTheme.colors.elevatedSurfaceBg)),
            contentAlignment = Alignment.Center) { content() }
    }
}

// For already tinted artwork and buttons. The host provides the shape and fill.
@Composable
internal fun rememberGlassFinish(): Modifier {
    if (!BreezeTheme.glassEnabled) return Modifier
    return remember {
        Modifier.drawWithCache {
            val shine = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.24f),
                0.32f to Color.Transparent,
                0.85f to Color.Transparent,
                1f to Color.White.copy(alpha = 0.09f)
            )
            onDrawBehind { drawRect(shine) }
        }
    }
}

// Fold both edge highlights into the fill to avoid a stroke pass per track.
@Composable
internal fun rememberTrackGlass(): Modifier {
    val c = BreezeTheme.colors
    val base = c.cardBg
    val dark = c.isDark
    val saver = !BreezeTheme.glassEnabled
    return remember(base, dark, saver) {
        if (saver) Modifier.background(base) else {
            val edge = lerp(base, if (dark) Color.White else Color(0xFF49627C), 0.18f)
            Modifier.background(Brush.verticalGradient(
                0f to edge,
                0.016f to lerp(base, Color.White, if (dark) 0.075f else 0.75f),
                0.86f to base,
                0.986f to base,
                1f to edge
            ))
        }
    }
}
