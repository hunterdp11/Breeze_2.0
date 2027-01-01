package com.dpx.breeze.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import com.dpx.breeze.ui.theme.BreezeTheme

@Composable
internal fun motionEnabled() = !BreezeTheme.batterySaver &&
    android.animation.ValueAnimator.areAnimatorsEnabled()

@Composable
internal fun selectionProgress(selected: Boolean, duration: Int = 190): State<Float> {
    val target = if (selected) 1f else 0f
    return if (motionEnabled()) animateFloatAsState(target, tween(duration), label = "selection")
        else rememberUpdatedState(target)
}

internal fun Modifier.compressOnChange(progress: State<Float>) = drawWithContent {
    val p = progress.value
    if (p <= 0f || p >= 1f) drawContent()
    else scale(1f - .024f * 4f * p * (1f - p)) { this@drawWithContent.drawContent() }
}

// Two strokes share a joint at the checkmark and cross at the plus sign.
@Composable
internal fun SelectionGlyph(selected: Boolean, progress: State<Float>, modifier: Modifier, color: Color) {
    val icon = if (selected) Icons.Rounded.Check else Icons.Rounded.Add
    Icon(icon, null, tint = color, modifier = modifier.drawWithContent {
        val p = progress.value
        if (p == (if (selected) 1f else 0f)) {
            drawContent()
            return@drawWithContent
        }
        val unit = size.minDimension / 24f
        fun point(x: Float, y: Float, tx: Float, ty: Float) =
            Offset((x + (tx - x) * p) * unit, (y + (ty - y) * p) * unit)
        val width = 2f * unit
        scale(1f + .11f * 4f * p * (1f - p)) {
            drawLine(color, point(5f,12f,4f,12f), point(19f,12f,9f,17f), width, StrokeCap.Round)
            drawLine(color, point(12f,19f,9f,17f), point(12f,5f,20f,6f), width, StrokeCap.Round)
        }
    })
}
