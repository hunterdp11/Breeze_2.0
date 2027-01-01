package com.dpx.breeze.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.dpx.breeze.ui.theme.BreezeTheme

@Composable
internal fun glassAccentsEnabled() = BreezeTheme.glassEnabled && !BreezeTheme.batterySaver

@Composable
internal fun glassEdge(radius: Dp, tint: Color = BreezeTheme.palette.primary, strength: Float = .08f): Modifier {
    val dark = BreezeTheme.colors.isDark
    if (!glassAccentsEnabled()) return Modifier
    return remember(radius, tint, dark, strength) {
        Modifier.drawWithCache {
            val r = CornerRadius(radius.toPx().coerceAtMost(size.minDimension / 2))
            val edge = if (dark) Color.White else Color(0xFF38415A)
            val rim = Brush.linearGradient(
                0f to Color.White.copy(.78f), .28f to edge.copy(.16f),
                .58f to tint.copy(.27f), .82f to edge.copy(.09f), 1f to edge.copy(.48f)
            )
            val reflection = Brush.radialGradient(
                listOf(tint.copy(strength), tint.copy(0f)),
                Offset(if (layoutDirection == LayoutDirection.Ltr) 0f else size.width, 0f),
                maxOf(1f, minOf(size.width * .85f, 260.dp.toPx()))
            )
            val sheen = Brush.verticalGradient(
                listOf(Color.White.copy(if (dark) .105f else .55f), Color.White.copy(0f)),
                endY = minOf(size.height * .55f, 88.dp.toPx()).coerceAtLeast(1f)
            )
            val stroke = Stroke(1.dp.toPx())
            val d = stroke.width / 2
            val inset = Size(size.width - 2*d, size.height - 2*d)
            val inner = CornerRadius((r.x - d).coerceAtLeast(0f))
            onDrawBehind {
                drawRoundRect(reflection, cornerRadius = r)
                drawRoundRect(sheen, cornerRadius = r)
                drawRoundRect(rim, Offset(d, d), inset, inner, style = stroke)
            }
        }
    }
}

// The enclosing preference row owns the switch action and accessibility state.
@Composable
internal fun GlassSwitch(checked: Boolean) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.palette.primary
    val position = animateFloatAsState(if (checked) 1f else 0f,
        if (motionEnabled()) spring(.78f, 570f) else snap(), label = "switchThumb")
    Spacer(Modifier.size(52.dp, 32.dp).drawWithCache {
        val radius = CornerRadius(size.height / 2)
        val outline = Stroke(1.dp.toPx())
        val thumb = 12.dp.toPx()
        val fill = Brush.verticalGradient(listOf(Color.White, Color.White.copy(.65f), Color.White.copy(.91f)),
            startY = -thumb, endY = thumb)
        val edge = Brush.linearGradient(listOf(Color.White, accent.copy(.22f), Color.White),
            Offset(-thumb, -thumb), Offset(thumb, thumb))
        onDrawBehind {
            val p = position.value.coerceIn(0f, 1f)
            val stretch = 4f * p * (1f - p)
            val x = radius.x + (size.width - size.height) * (if (layoutDirection == LayoutDirection.Ltr) p else 1f-p)
            drawRoundRect(lerp(colors.elevatedSurfaceBg, accent, p), cornerRadius = radius)
            drawRoundRect(lerp(colors.borderStrong, Color.White.copy(.44f), p), cornerRadius = radius, style = outline)
            translate(x, center.y) {
                val w = thumb * (1f + .18f * stretch)
                val h = thumb * (1f - .07f * stretch)
                val bounds = Size(2*w, 2*h)
                val corner = CornerRadius(h)
                drawRoundRect(Color.Black.copy(.15f), Offset(-w, -h + 1.dp.toPx()), bounds, corner)
                drawRoundRect(lerp(colors.textSecondary, accent, p), Offset(-w,-h), bounds, corner)
                drawRoundRect(fill, Offset(-w,-h), bounds, corner, alpha = .25f + .7f*p)
                drawRoundRect(edge, Offset(-w,-h), bounds, corner, style = outline)
            }
        }
    })
}
