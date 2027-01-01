package com.dpx.breeze.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import com.dpx.breeze.R
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.uiText

private class HeartMotion(var liked: Boolean) {
    var started = false
    val progress = mutableFloatStateOf(1f)
}

@Composable
internal fun TrackHeart(trackId: String, liked: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val motion = remember(trackId) { HeartMotion(liked) }
    val saver = BreezeTheme.batterySaver
    // A new row already has the correct heart. Start a job only after
    // the first change, keeping its effect mounted through recomposition.
    if (motion.liked != liked || motion.started) LaunchedEffect(motion, liked, saver) {
        motion.started = true
        val changed = motion.liked != liked
        motion.liked = liked
        if (changed && !saver) {
            animate(0f, 1f, animationSpec = tween(if (liked) 440 else 300, easing = LinearEasing)) { value, _ ->
                motion.progress.floatValue = value
            }
        } else {
            motion.progress.floatValue = 1f
        }
    }
    Icon(
        imageVector = if (liked) BreezePlayerIcons.HeartFilled else BreezePlayerIcons.HeartOutline,
        contentDescription = uiText(if (liked) R.string.ui_unlike else R.string.ui_like),
        tint = tint,
        modifier = modifier.drawWithContent {
            // Invalidate only the icon's drawing while the pulse is active.
            val t = motion.progress.floatValue
            if (t >= 1f) {
                drawContent()
                return@drawWithContent
            }
            val edge = size.minDimension
            val fade = 1f - t
            val distance = if (liked) 0.83f - 0.47f * fade * fade else 0.68f - 0.36f * t
            drawCircle(Color(0xFFFF5888), edge * distance, alpha = fade * 0.5f,
                style = Stroke(edge * 0.045f * fade))
            if (liked) {
                repeat(8) { i ->
                    rotate(i * 45f + t * 14f) {
                        drawCircle(if (i % 2 == 0) tint else Color(0xFFFFB585),
                            edge * 0.08f * fade, Offset(center.x, center.y - edge * distance))
                    }
                }
            }
            val pulse = kotlin.math.sin(t * 6.2831855f) * fade * fade
            scale(1f + pulse * (if (liked) 0.4f else -0.42f)) {
                this@drawWithContent.drawContent()
            }
        }
    )
}
