package com.dpx.breeze.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Immutable
data class BreezeSurfaceColors(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val scaffoldBg: Color,
    val cardBg: Color,
    val elevatedSurfaceBg: Color,
    val dialogBg: Color,
    val navBg: Color,
    val miniPlayerGradient: List<Color>,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val divider: Color,
    val chipIdleBg: Color,
    val chipSelectedBg: Color,
    val chipSelectedText: Color
)

private val DarkSurfaceColors = BreezeSurfaceColors(
    isDark = true,
    isAmoled = false,
    scaffoldBg = BreezeBackground,
    cardBg = BreezeSurface,
    elevatedSurfaceBg = BreezeSearchSurface,
    dialogBg = Color(0xFF181924),
    navBg = BreezeNavSurface,
    miniPlayerGradient = listOf(Color(0xF5191A26), Color(0xF513141E)),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color.White.copy(alpha = 0.58f),
    textTertiary = Color.White.copy(alpha = 0.40f),
    borderSubtle = Color.White.copy(alpha = 0.075f),
    borderStrong = Color.White.copy(alpha = 0.13f),
    divider = Color.White.copy(alpha = 0.06f),
    chipIdleBg = Color.White.copy(alpha = 0.065f),
    chipSelectedBg = Color(0xFFF8FAFC),
    chipSelectedText = Color(0xFF0F1017)
)

private val AmoledSurfaceColors = BreezeSurfaceColors(
    isDark = true,
    isAmoled = true,
    scaffoldBg = BreezeAmoledBackground,
    cardBg = Color(0xFF0C0C11),
    elevatedSurfaceBg = Color(0xFF13131A),
    dialogBg = Color(0xFF111118),
    navBg = Color(0xF20A0A0F),
    miniPlayerGradient = listOf(Color(0xF5101016), Color(0xF508080D)),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color.White.copy(alpha = 0.58f),
    textTertiary = Color.White.copy(alpha = 0.40f),
    borderSubtle = Color.White.copy(alpha = 0.085f),
    borderStrong = Color.White.copy(alpha = 0.14f),
    divider = Color.White.copy(alpha = 0.07f),
    chipIdleBg = Color.White.copy(alpha = 0.07f),
    chipSelectedBg = Color(0xFFF8FAFC),
    chipSelectedText = Color(0xFF000000)
)

private val LightSurfaceColors = BreezeSurfaceColors(
    isDark = false,
    isAmoled = false,
    scaffoldBg = BreezeLightBackground,
    cardBg = BreezeLightSurface,
    elevatedSurfaceBg = BreezeLightElevated,
    dialogBg = Color(0xFFFFFFFF),
    navBg = BreezeLightNavSurface,
    miniPlayerGradient = listOf(Color(0xFAFFFFFF), Color(0xFAF4F6FA)),
    textPrimary = Color(0xFF09090B),
    textSecondary = Color(0xFF09090B).copy(alpha = 0.74f),
    textTertiary = Color(0xFF09090B).copy(alpha = 0.56f),
    borderSubtle = Color(0xFF09090B).copy(alpha = 0.085f),
    borderStrong = Color(0xFF09090B).copy(alpha = 0.15f),
    divider = Color(0xFF09090B).copy(alpha = 0.08f),
    chipIdleBg = Color(0xFF09090B).copy(alpha = 0.06f),
    chipSelectedBg = Color(0xFF09090B),
    chipSelectedText = Color(0xFFFFFFFF)
)

val LocalBreezePalette = staticCompositionLocalOf { BreezeAccentPalettes.rubyCrimson }
val LocalBreezeAmoled = staticCompositionLocalOf { true }
val LocalBreezeColors = staticCompositionLocalOf { AmoledSurfaceColors }
internal val LocalGlassEnabled = staticCompositionLocalOf { true }
val LocalBreezeBatterySaver = staticCompositionLocalOf { false }

object BreezeTheme {
    val palette: BreezeAccentPalette
        @Composable get() = LocalBreezePalette.current

    val colors: BreezeSurfaceColors
        @Composable get() = LocalBreezeColors.current

    val isDark: Boolean
        @Composable get() = LocalBreezeColors.current.isDark

    val isAmoled: Boolean
        @Composable get() = LocalBreezeColors.current.isAmoled

    val glassEnabled: Boolean
        @Composable get() = LocalGlassEnabled.current
    val batterySaver: Boolean
        @Composable get() = LocalBreezeBatterySaver.current

    val scaffoldBg: Color
        @Composable get() = LocalBreezeColors.current.scaffoldBg

    val cardBg: Color
        @Composable get() = LocalBreezeColors.current.cardBg

    val accentText: Color
        @Composable get() = LocalBreezePalette.current.accentText(LocalBreezeColors.current.isDark)
}

@Composable
fun BreezeAppTheme(
    palette: BreezeAccentPalette = BreezeAccentPalettes.rubyCrimson,
    isDark: Boolean = true,
    isAmoled: Boolean = isDark,
    batterySaver: Boolean = false,
    glassEnabled: Boolean = true,
    animateSurfaces: Boolean = true,
    content: @Composable () -> Unit
) {
    val targetSurfaceColors = when {
        !isDark -> LightSurfaceColors
        isAmoled -> AmoledSurfaceColors
        else -> DarkSurfaceColors
    }
    val surfaceColors = if (batterySaver || !animateSurfaces) {
        targetSurfaceColors
    } else {
        val surfaceAnimSpec = tween<Color>(durationMillis = 280, easing = FastOutSlowInEasing)
        val animScaffoldBg = animateColorAsState(targetSurfaceColors.scaffoldBg, surfaceAnimSpec, label = "theme_scaffold").value
        val animCardBg = animateColorAsState(targetSurfaceColors.cardBg, surfaceAnimSpec, label = "theme_card").value
        val animElevatedBg = animateColorAsState(targetSurfaceColors.elevatedSurfaceBg, surfaceAnimSpec, label = "theme_elev").value
        val animDialogBg = animateColorAsState(targetSurfaceColors.dialogBg, surfaceAnimSpec, label = "theme_dialog").value
        val animNavBg = animateColorAsState(targetSurfaceColors.navBg, surfaceAnimSpec, label = "theme_nav").value
        targetSurfaceColors.copy(
            scaffoldBg = animScaffoldBg,
            cardBg = animCardBg,
            elevatedSurfaceBg = animElevatedBg,
            dialogBg = animDialogBg,
            navBg = animNavBg
        )
    }

    val colorScheme = if (surfaceColors.isDark) {
        darkColorScheme(
            primary = palette.primary,
            secondary = palette.secondary,
            tertiary = palette.tertiary,
            background = surfaceColors.scaffoldBg,
            surface = surfaceColors.cardBg,
            onBackground = surfaceColors.textPrimary,
            onSurface = surfaceColors.textPrimary
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            secondary = palette.secondary,
            tertiary = palette.tertiary,
            background = surfaceColors.scaffoldBg,
            surface = surfaceColors.cardBg,
            onBackground = surfaceColors.textPrimary,
            onSurface = surfaceColors.textPrimary
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        // Surface colors animate, but system bar icon contrast only follows the mode.
        DisposableEffect(view, surfaceColors.isDark, androidx.compose.ui.platform.LocalConfiguration.current) {
            val activity = view.context as? ComponentActivity
            val window = (view.context as Activity).window
            if (activity != null) {
                val barStyle = if (surfaceColors.isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                activity.enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }
            @Suppress("DEPRECATION")
            window.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = AndroidColor.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !surfaceColors.isDark
                isAppearanceLightNavigationBars = !surfaceColors.isDark
            }
            onDispose { }
        }
    }

    CompositionLocalProvider(
        LocalBreezePalette provides palette,
        LocalBreezeAmoled provides surfaceColors.isAmoled,
        LocalBreezeColors provides surfaceColors,
        LocalGlassEnabled provides (glassEnabled && !batterySaver),
        LocalBreezeBatterySaver provides batterySaver
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
