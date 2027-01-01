package com.dpx.breeze.ui.components

import com.dpx.breeze.uiText

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.dpx.breeze.R
import com.dpx.breeze.ui.theme.BreezeAccentPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class BreezeModeTransitionKind {
    LIGHT,
    DARK,
    OLED,
    SYSTEM,
    GLASS_ON,
    GLASS_OFF,
    APP_LANGUAGE,
    MUSIC_LANGUAGE,
    BATTERY_SAVER_ON,
    BATTERY_SAVER_OFF
}

data class BreezeModeTransitionRequest(
    val id: Long,
    val kind: BreezeModeTransitionKind,
    val targetIsDark: Boolean,
    val targetIsAmoled: Boolean,
    val languageName: String? = null,
    val resumeCovered: Boolean = false,
    val languageBadge: String? = null
)

private data class ModeVisualSpec(
    val kicker: String,
    val title: String,
    val badgeText: String,
    val icon: ImageVector,
    val canvasColor: Color,
    val accentColor: Color,
    val primaryTextColor: Color,
    val secondaryTextColor: Color,
    val cardBgColor: Color,
    val borderColor: Color,
    val isTargetDark: Boolean
)

@Composable
fun BreezeModeTransitionOverlay(
    request: BreezeModeTransitionRequest?,
    palette: BreezeAccentPalette,
    onCovered: (requestId: Long) -> Unit,
    onFinished: (requestId: Long) -> Unit
) {
    if (request == null) return

    val spec = remember(request.id, palette) {
        buildModeVisualSpec(request, palette)
    }

    val initial = if (request.resumeCovered) 1f else 0f
    val languageChange = request.languageName != null
    val glassChange = request.kind == BreezeModeTransitionKind.GLASS_ON ||
        request.kind == BreezeModeTransitionKind.GLASS_OFF
    val coverProgress = remember(request.id) { Animatable(initial) }
    val rippleProgress = remember(request.id) { Animatable(initial) }
    val contentProgress = remember(request.id) { Animatable(initial) }
    val dismissProgress = remember(request.id) { Animatable(1f) }

    LaunchedEffect(request.id) {
        val localeChange = request.kind == BreezeModeTransitionKind.APP_LANGUAGE
        if (!request.resumeCovered) {
            kotlinx.coroutines.coroutineScope {
                launch {
                    coverProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 220,
                            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                        )
                    )
                    if (!localeChange) onCovered(request.id)
                }
                launch {
                    delay(50L)
                    contentProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 240,
                            easing = FastOutSlowInEasing
                        )
                    )
                }
                launch {
                    delay(90L)
                    rippleProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 480,
                            easing = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)
                        )
                    )
                }
            }
            // Recreate only after the last ripple frame has been presented.
            if (localeChange) {
                androidx.compose.runtime.withFrameNanos { }
                onCovered(request.id)
            }
        }
        delay(when {
            localeChange -> 320L
            request.languageName != null -> 220L
            else -> 0L
        })

        dismissProgress.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = 260,
                easing = FastOutSlowInEasing
            )
        )
        onFinished(request.id)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = dismissProgress.value
                val exitZoom = lerp(1.032f, 1f, dismissProgress.value)
                scaleX = exitZoom
                scaleY = exitZoom
            },
        contentAlignment = Alignment.Center
    ) {
        // Expanding radial eclipse sweep curtain + subtle leading edge ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cover = coverProgress.value.coerceIn(0f, 1f)
            if (cover <= 0.001f) return@Canvas
            val origin = Offset(size.width * 0.5f, size.height * 0.46f)
            val maxRadius = hypot(size.width * 0.5f, size.height * 0.54f) + 24f
            val currentRadius = maxRadius * cover

            if (cover >= 0.995f) {
                drawRect(color = spec.canvasColor)
            } else {
                drawCircle(
                    color = spec.canvasColor,
                    radius = currentRadius,
                    center = origin
                )
                val edgeAlpha = (1f - cover) * 0.55f
                if (edgeAlpha > 0.01f) {
                    drawCircle(
                        color = spec.accentColor.copy(alpha = edgeAlpha),
                        radius = currentRadius,
                        center = origin,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Subtle ambient bloom behind the center emblem (pure cached radial gradient)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val glow = Brush.radialGradient(
                        colors = listOf(
                            spec.accentColor.copy(alpha = if (spec.isTargetDark) 0.16f else 0.12f),
                            spec.accentColor.copy(alpha = if (spec.isTargetDark) 0.04f else 0.03f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.46f),
                        radius = size.width * 0.56f
                    )
                    onDrawBehind {
                        drawRect(brush = glow)
                    }
                }
        )

        // Concentric pulse rings around centerpiece
        Canvas(modifier = Modifier.size(230.dp)) {
            val rp = rippleProgress.value.coerceIn(0f, 1f)
            if (rp <= 0.001f || rp >= 0.999f) return@Canvas
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            val baseR = size.minDimension * 0.19f
            val outerR = size.minDimension * 0.49f

            val ring1Alpha = ((1f - rp) * 0.34f).coerceIn(0f, 0.34f)
            drawCircle(
                color = spec.accentColor.copy(alpha = ring1Alpha),
                radius = lerp(baseR, outerR, rp),
                center = c,
                style = Stroke(width = 1.4.dp.toPx())
            )

            val rp2 = ((rp - 0.16f) / 0.84f).coerceIn(0f, 1f)
            if (rp2 > 0.01f) {
                val ring2Alpha = ((1f - rp2) * 0.22f).coerceIn(0f, 0.22f)
                drawCircle(
                    color = spec.primaryTextColor.copy(alpha = ring2Alpha),
                    radius = lerp(baseR, outerR * 0.86f, rp2),
                    center = c,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        // Studio centerpiece emblem + mode title + status pill
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .graphicsLayer {
                    val t = contentProgress.value
                    alpha = t
                    val s = lerp(0.90f, 1f, t)
                    scaleX = s
                    scaleY = s
                    translationY = (1f - t) * 14.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(86.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(78.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = spec.cardBgColor,
                    border = BorderStroke(1.2.dp, spec.accentColor.copy(alpha = 0.42f))
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = if (!glassChange) Modifier else Modifier.drawWithCache {
                            val sheen = Brush.linearGradient(
                                0.20f to Color.Transparent,
                                0.44f to spec.accentColor.copy(alpha = 0.22f),
                                0.50f to Color.White.copy(alpha = 0.45f),
                                0.73f to Color.Transparent,
                                start = Offset(0f, size.height * 0.3f),
                                end = Offset(size.width, size.height * 0.7f)
                            )
                            onDrawWithContent {
                                drawContent()
                                val t = rippleProgress.value
                                if (t > 0f && t < 1f) {
                                    val direction = if (request.kind == BreezeModeTransitionKind.GLASS_ON) 1f else -1f
                                    translate(left = direction * size.width * (2f * t * t - 1f)) {
                                        drawRect(sheen)
                                    }
                                }
                            }
                        }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.breeze_emblem),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            colorFilter = if (spec.isTargetDark) null else ColorFilter.tint(spec.primaryTextColor),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                // Micro mode badge anchored neatly on bottom-right corner
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(28.dp),
                    shape = CircleShape,
                    color = spec.accentColor,
                    border = BorderStroke(2.dp, spec.canvasColor)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = spec.icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = spec.kicker,
                modifier = Modifier.fitSingleLine(),
                maxLines = 1,
                softWrap = false,
                color = spec.accentColor,
                style = TextStyle(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.0.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                )
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = spec.title,
                modifier = Modifier.fitSingleLine(),
                maxLines = 1,
                softWrap = false,
                color = spec.primaryTextColor,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = if (languageChange) 0.sp else (-0.5).sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = CircleShape,
                color = spec.cardBgColor,
                border = BorderStroke(0.9.dp, spec.borderColor)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(spec.accentColor, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = spec.badgeText,
                        modifier = if (languageChange) Modifier.fitSingleLine() else Modifier,
                        maxLines = if (languageChange) 1 else Int.MAX_VALUE,
                        softWrap = !languageChange,
                        color = spec.secondaryTextColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// Measure the complete shaped text once, including the device's fallback font.
// Only oversized labels need a layer. Keep the unscaled path for normal sizes.
internal fun Modifier.fitSingleLine() = layout { measurable, constraints ->
    val line = measurable.measure(Constraints())
    val scale = minOf(1f, constraints.maxWidth.toFloat() / line.width.coerceAtLeast(1))
    val width = constraints.constrainWidth((line.width * scale).roundToInt())
    val height = constraints.constrainHeight((line.height * scale).roundToInt())
    layout(width, height) {
        if (scale == 1f) line.place((width - line.width) / 2, 0)
        else line.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
        }
    }
}

private fun buildModeVisualSpec(
    request: BreezeModeTransitionRequest,
    palette: BreezeAccentPalette
): ModeVisualSpec {
    val emerald = Color(0xFF10B981)
    val daylightGold = Color(0xFFD97706)
    val targetDark = request.targetIsDark
    val canvasColor = when {
        !targetDark -> Color(0xFFF6F7FB)
        request.targetIsAmoled -> Color.Black
        else -> Color(0xFF0A0B12)
    }
    val cardBg = when {
        !targetDark -> Color.White
        request.targetIsAmoled -> Color(0xFF0D0E13)
        else -> Color(0xFF141624)
    }
    val primaryText = if (targetDark) Color(0xFFF4F6FB) else Color(0xFF0E121B)
    val secondaryText = if (targetDark) Color(0xFF9AA3B8) else Color(0xFF515B70)
    val borderColor = if (targetDark) Color.White.copy(alpha = 0.10f) else Color(0xFFE2E8F0)

    return when (request.kind) {
        BreezeModeTransitionKind.GLASS_ON, BreezeModeTransitionKind.GLASS_OFF -> {
            val enabled = request.kind == BreezeModeTransitionKind.GLASS_ON
            ModeVisualSpec(
                kicker = uiText(R.string.ui_appearance),
                title = uiText(R.string.ui_glass_effects),
                badgeText = uiText(if (enabled) R.string.ui_on else R.string.ui_off),
                icon = if (enabled) Icons.Rounded.BlurOn else Icons.Rounded.BlurOff,
                canvasColor = canvasColor,
                accentColor = palette.accentText(targetDark),
                primaryTextColor = primaryText,
                secondaryTextColor = secondaryText,
                cardBgColor = cardBg,
                borderColor = borderColor,
                isTargetDark = targetDark
            )
        }
        BreezeModeTransitionKind.APP_LANGUAGE, BreezeModeTransitionKind.MUSIC_LANGUAGE -> {
            val music = request.kind == BreezeModeTransitionKind.MUSIC_LANGUAGE
            ModeVisualSpec(
                kicker = "BREEZE",
                title = requireNotNull(request.languageName),
                badgeText = request.languageBadge ?: uiText(if (music) R.string.music_language else R.string.ui_app_language),
                icon = if (music) Icons.Rounded.GraphicEq else Icons.Rounded.Language,
                canvasColor = canvasColor,
                accentColor = palette.primary,
                primaryTextColor = primaryText,
                secondaryTextColor = secondaryText,
                cardBgColor = cardBg,
                borderColor = borderColor,
                isTargetDark = targetDark
            )
        }

        BreezeModeTransitionKind.LIGHT -> ModeVisualSpec(
            kicker = uiText(R.string.ui_appearance),
            title = uiText(R.string.ui_light_mode),
            badgeText = uiText(R.string.ui_daylight_canvas_crisp_contrast),
            icon = Icons.Rounded.LightMode,
            canvasColor = canvasColor,
            accentColor = daylightGold,
            primaryTextColor = primaryText,
            secondaryTextColor = secondaryText,
            cardBgColor = cardBg,
            borderColor = borderColor,
            isTargetDark = false
        )

        BreezeModeTransitionKind.DARK -> ModeVisualSpec(
            kicker = uiText(R.string.ui_appearance),
            title = uiText(R.string.ui_midnight_dark),
            badgeText = uiText(R.string.ui_balanced_obsidian_contrast),
            icon = Icons.Rounded.DarkMode,
            canvasColor = canvasColor,
            accentColor = palette.primary,
            primaryTextColor = primaryText,
            secondaryTextColor = secondaryText,
            cardBgColor = cardBg,
            borderColor = borderColor,
            isTargetDark = true
        )

        BreezeModeTransitionKind.OLED -> ModeVisualSpec(
            kicker = uiText(R.string.ui_appearance),
            title = uiText(R.string.ui_pure_oled),
            badgeText = uiText(R.string.ui_zero_backlight_pitch_black),
            icon = Icons.Rounded.Contrast,
            canvasColor = Color.Black,
            accentColor = palette.primary,
            primaryTextColor = Color(0xFFF5F7FC),
            secondaryTextColor = Color(0xFF94A3B8),
            cardBgColor = Color(0xFF0B0C10),
            borderColor = Color.White.copy(alpha = 0.12f),
            isTargetDark = true
        )

        BreezeModeTransitionKind.SYSTEM -> ModeVisualSpec(
            kicker = uiText(R.string.ui_appearance),
            title = uiText(R.string.ui_system_sync),
            badgeText = if (targetDark) uiText(R.string.ui_matched_dark_display) else uiText(R.string.ui_matched_light_display),
            icon = Icons.Rounded.BrightnessAuto,
            canvasColor = canvasColor,
            accentColor = palette.primary,
            primaryTextColor = primaryText,
            secondaryTextColor = secondaryText,
            cardBgColor = cardBg,
            borderColor = borderColor,
            isTargetDark = targetDark
        )

        BreezeModeTransitionKind.BATTERY_SAVER_ON -> ModeVisualSpec(
            kicker = uiText(R.string.ui_power_profile),
            title = uiText(R.string.ui_battery_saver_on),
            badgeText = uiText(R.string.ui_live_rooms_blurs_animations_paused),
            icon = Icons.Rounded.BatterySaver,
            canvasColor = Color.Black,
            accentColor = emerald,
            primaryTextColor = Color(0xFFF5F7FC),
            secondaryTextColor = Color(0xFFA7F3D0),
            cardBgColor = Color(0xFF090D0B),
            borderColor = emerald.copy(alpha = 0.28f),
            isTargetDark = true
        )

        BreezeModeTransitionKind.BATTERY_SAVER_OFF -> ModeVisualSpec(
            kicker = uiText(R.string.ui_power_profile),
            title = uiText(R.string.ui_battery_saver_off),
            badgeText = uiText(R.string.ui_full_visuals_live_rooms_restored),
            icon = Icons.Rounded.BatterySaver,
            canvasColor = canvasColor,
            accentColor = palette.primary,
            primaryTextColor = primaryText,
            secondaryTextColor = secondaryText,
            cardBgColor = cardBg,
            borderColor = borderColor,
            isTargetDark = targetDark
        )
    }
}
