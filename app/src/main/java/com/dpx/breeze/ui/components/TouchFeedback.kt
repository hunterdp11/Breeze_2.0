package com.dpx.breeze.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

internal fun View.controlTick() {
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

@Composable
internal fun touchAction(onClick: () -> Unit): () -> Unit {
    val view = LocalView.current
    return remember(view, onClick) {
        {
            view.controlTick()
            onClick()
        }
    }
}

private val push = spring<Float>(dampingRatio = .94f, stiffness = 1150f)
private val rebound = spring<Float>(dampingRatio = .62f, stiffness = 610f)

@Composable
internal fun Modifier.elasticFeedback(
    source: MutableInteractionSource,
    compression: Float = .075f
): Modifier {
    if (!motionEnabled()) return this
    val pressure = remember(source) { Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.filterIsInstance<PressInteraction>().collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> pressure.animateTo(1f, push)
                is PressInteraction.Cancel -> pressure.animateTo(0f, push, initialVelocity = 0f)
                is PressInteraction.Release -> {
                    // Scroll containers can deliver a short press and release in the same frame.
                    val impulse = 24f * (1f - pressure.value).coerceIn(0f, 1f)
                    pressure.animateTo(0f, rebound, initialVelocity = impulse)
                }
            }
        }
    }
    return drawWithContent {
        val amount = pressure.value
        if (amount == 0f) drawContent() else {
            val shrink = amount * compression
            scale(1f - shrink * .78f, 1f - shrink) { this@drawWithContent.drawContent() }
        }
    }
}

internal fun Modifier.elasticClick(
    compression: Float = .075f,
    pressSource: MutableInteractionSource? = null,
    onClick: () -> Unit
): Modifier = composed {
    val input = pressSource ?: remember { MutableInteractionSource() }
    elasticFeedback(input, compression)
        .clickable(interactionSource = input, indication = null, onClick = touchAction(onClick))
}

@Composable
internal fun ElasticIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val input = remember { MutableInteractionSource() }
    IconButton(
        onClick = touchAction(onClick),
        modifier = modifier.elasticFeedback(input),
        enabled = enabled,
        interactionSource = input,
        content = content
    )
}
