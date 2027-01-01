package com.dpx.breeze.ui.components

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.dpx.breeze.R
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.delay
import androidx.compose.runtime.withFrameNanos

private val SplashEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun BreezeColdStartSplash(
    systemSplashHandedOff: Boolean,
    batterySaver: Boolean,
    onMountShell: () -> Unit,
    awaitHome: suspend () -> Unit,
    onExitProgress: (Float) -> Unit,
    onFinished: () -> Unit
) {
    val accent = BreezeTheme.palette.primary
    val appIsDark = BreezeTheme.isDark
    val view = LocalView.current

    val enterProgress = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    val restoreLightBarsMidExit by remember(appIsDark) {
        derivedStateOf { !appIsDark && exitProgress.value > 0.35f }
    }
    DisposableEffect(view, appIsDark, restoreLightBarsMidExit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val showLightIcons = !appIsDark && restoreLightBarsMidExit
        controller?.isAppearanceLightStatusBars = showLightIcons
        controller?.isAppearanceLightNavigationBars = showLightIcons
        onDispose {
            val restoreLight = !appIsDark
            controller?.isAppearanceLightStatusBars = restoreLight
            controller?.isAppearanceLightNavigationBars = restoreLight
        }
    }

    val currentOnMountShell by rememberUpdatedState(onMountShell)
    val waitForHome by rememberUpdatedState(awaitHome)
    val currentOnExitProgress by rememberUpdatedState(onExitProgress)
    val currentOnFinished by rememberUpdatedState(onFinished)

    var handoffActive by remember { mutableStateOf(systemSplashHandedOff) }
    LaunchedEffect(systemSplashHandedOff) {
        if (systemSplashHandedOff) {
            handoffActive = true
        } else {
            // Defensive safety net in case an OEM suppresses OnExitAnimationListener
            delay(140L)
            handoffActive = true
        }
    }

    LaunchedEffect(handoffActive, batterySaver) {
        if (!handoffActive) return@LaunchedEffect

        // Keep the emblem aligned with the system splash during the first heavy layout.
        // Compose and submit the first shell display list before starting the
        // animation clock. Otherwise the first expensive draw advances the tween.
        currentOnMountShell()
        if (!batterySaver) {
            // A new process may still be linking the first glass programs on
            // RenderThread after two callbacks. Keep the logo still until the
            // renderer catches up, with a bounded wait on slower devices.
            val streak = FrameStreak(view.display?.refreshRate ?: 60f)
            kotlinx.coroutines.withTimeoutOrNull(180L) {
                while (!streak.accept(withFrameNanos { it }, true)) { }
            }
            enterProgress.animateTo(1f, tween(560, easing = SplashEase))
            waitForHome()
        }
        exitProgress.animateTo(1f, tween(if (batterySaver) 150 else 230, easing = SplashEase)) {
            currentOnExitProgress(value)
        }
        currentOnFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - exitProgress.value }
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!batterySaver) {
            Box(
                Modifier.size(158.dp)
                    .graphicsLayer {
                        val p = enterProgress.value
                        alpha = p
                        scaleX = 0.76f + 0.24f * p
                        scaleY = scaleX
                        rotationZ = -36f * (1f - p)
                        translationY = -28.dp.toPx() * p
                    }
                    .drawWithCache {
                        val radius = size.minDimension / 2f
                        val graphite = Color(0xFF101013)
                        val highlight = Color(0xFF45454C)
                        val vinyl = Brush.sweepGradient(
                            0f to graphite, 0.12f to highlight, 0.23f to graphite,
                            0.50f to graphite, 0.62f to highlight, 0.73f to graphite,
                            1f to graphite
                        )
                        val label = Brush.linearGradient(
                            listOf(lerp(accent, Color.Black, 0.08f), lerp(accent, Color.Black, 0.55f))
                        )
                        val groove = Stroke(0.6.dp.toPx())
                        val rim = Stroke(0.9.dp.toPx())
                        val grooveColor = Color.Black.copy(alpha = 0.38f)
                        val edge = Color.White.copy(alpha = 0.20f)
                        onDrawBehind {
                            drawCircle(vinyl, radius)
                            drawCircle(edge, radius - rim.width / 2f, style = rim)
                            repeat(16) { i ->
                                drawCircle(grooveColor, radius * (0.51f + i * 0.029f), style = groove)
                            }
                            drawCircle(label, radius * 0.46f)
                            drawCircle(edge, radius * 0.46f, style = groove)
                        }
                    }
            )
            Text(
                text = "Breeze",
                color = Color.White,
                fontSize = 31.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.25).sp,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    val p = ((enterProgress.value - 0.45f) / 0.55f).coerceIn(0f, 1f)
                    alpha = p
                    translationY = 92.dp.toPx() + 10.dp.toPx() * (1f - p)
                }
            )
        }

        // Start at the system splash bounds and keep the emblem upright as the disc turns.
        Image(
            painter = painterResource(R.drawable.breeze_emblem),
            contentDescription = if (batterySaver) "Breeze" else null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.width(84.dp).height(78.dp).graphicsLayer {
                val p = enterProgress.value
                scaleX = 1f - 0.52f * p
                scaleY = scaleX
                translationY = -28.dp.toPx() * p
            }
        )
    }
}
