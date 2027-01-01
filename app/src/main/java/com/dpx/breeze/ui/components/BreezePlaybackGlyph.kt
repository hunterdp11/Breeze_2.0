package com.dpx.breeze.ui.components

import com.dpx.breeze.uiText

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dpx.breeze.R
import com.dpx.breeze.ui.theme.BreezeTheme

private const val FullLogoFraction = 41f / 52f

@Composable
internal fun BreezePlaybackGlyph(
    playing: Boolean,
    pause: ImageVector,
    tint: Color,
    modifier: Modifier,
    logoFraction: Float = FullLogoFraction,
    progress: (() -> Float)? = null,
    fullPause: ImageVector? = null,
    fullTint: Color = tint,
    pauseFraction: Float = 1f
) {
    val emblem = painterResource(R.drawable.breeze_emblem)
    val reveal = animateFloatAsState(
        if (playing) 0f else 1f,
        animationSpec = if (BreezeTheme.batterySaver) snap() else tween(260),
        label = "Paused Breeze emblem"
    )
    val button = if (progress == null) modifier.semantics {
        contentDescription = if (playing) uiText(R.string.ui_pause) else uiText(R.string.ui_play)
    } else modifier
    Box(button, contentAlignment = Alignment.Center) {
        Icon(pause, null, Modifier.fillMaxSize(pauseFraction).graphicsLayer {
            alpha = (1f - reveal.value) * (1f - (progress?.invoke() ?: 0f).coerceIn(0f, 1f))
        }, tint = tint)
        if (fullPause != null && progress != null) {
            Icon(fullPause, null, Modifier.fillMaxSize().graphicsLayer {
                alpha = (1f - reveal.value) * progress().coerceIn(0f, 1f)
            }, tint = fullTint)
        }
        // Draw one continuously sized emblem during the mini-to-full handoff.
        Canvas(Modifier.fillMaxSize()) {
            val amount = reveal.value
            if (amount <= 0f) return@Canvas
            val t = (progress?.invoke() ?: 0f).coerceIn(0f, 1f)
            val width = size.minDimension * (logoFraction + (FullLogoFraction - logoFraction) * t)
            val height = width * emblem.intrinsicSize.height / emblem.intrinsicSize.width
            rotate(48f * (1f - amount)) {
                translate((size.width - width) / 2f, (size.height - height) / 2f) {
                    with(emblem) {
                        draw(Size(width, height), alpha = amount, colorFilter = ColorFilter.tint(lerp(tint, fullTint, t)))
                    }
                }
            }
        }
    }
}
