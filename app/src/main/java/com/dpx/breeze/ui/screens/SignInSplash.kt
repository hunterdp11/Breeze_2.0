package com.dpx.breeze.ui.screens

import com.dpx.breeze.uiText

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dpx.breeze.MainViewModel.SignInStage
import com.dpx.breeze.R
import com.dpx.breeze.ui.theme.BreezeTheme

// A separate window covers account sheets and collaboration dialogs as well as onboarding.
@Composable
internal fun SignInSplash(stage: SignInStage) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val savingPower = BreezeTheme.batterySaver
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false, dismissOnClickOutside = false,
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        )
    ) {
        Column(
            Modifier.fillMaxSize().background(colors.scaffoldBg).systemBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                val angle = if (savingPower) null else rememberInfiniteTransition(label = "Sign in")
                    .animateFloat(0f, 360f, infiniteRepeatable(tween(1450, easing = LinearEasing)), label = "Orbit")
                Canvas(Modifier.fillMaxSize().padding(3.dp).graphicsLayer {
                    rotationZ = angle?.value ?: 0f
                }.graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }) {
                    val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(colors.borderSubtle, style = stroke)
                    drawArc(
                        brush = Brush.sweepGradient(listOf(accent.copy(alpha = 0f), accent)),
                        startAngle = 0f, sweepAngle = 357f, useCenter = false, style = stroke
                    )
                }
                Image(
                    painterResource(R.drawable.breeze_emblem), contentDescription = null,
                    colorFilter = ColorFilter.tint(colors.textPrimary), modifier = Modifier.size(50.dp)
                )
            }
            Spacer(Modifier.height(26.dp))
            Text("Breeze", color = colors.textPrimary, fontSize = 29.sp,
                letterSpacing = (-1).sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Crossfade(stage, animationSpec = tween(180), label = "Sign-in status") { current ->
                Text(
                    when (current) {
                        SignInStage.SIGNING_IN -> uiText(R.string.ui_signing_you_in)
                        SignInStage.SYNCING -> uiText(R.string.ui_syncing_your_library)
                        SignInStage.READY -> uiText(R.string.ui_your_library_is_ready)
                        SignInStage.PENDING -> uiText(R.string.ui_signed_in_backup_sync_is_incomplete)
                    },
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    color = colors.textSecondary, textAlign = TextAlign.Center, fontSize = 15.sp
                )
            }
        }
    }
}
