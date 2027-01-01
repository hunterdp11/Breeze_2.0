package com.dpx.breeze.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Immutable
data class BreezeAccentPalette(
    val id: String,
    val name: String,
    val subtitle: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    private val darkSurfaceText: Color,
    private val lightSurfaceText: Color
) {
    val gradient: Brush
        get() = Brush.linearGradient(colors = listOf(primary, secondary))

    val verticalGradient: Brush
        get() = Brush.verticalGradient(colors = listOf(primary, tertiary))

    val softTintText: Color
        get() = accentText(isDark = true)

    fun accentText(isDark: Boolean): Color = if (isDark) darkSurfaceText else lightSurfaceText
}

object BreezeAccentPalettes {
    private const val BREEZE_AUTHORSHIP = "Breeze Accent Palettes / DpX9"

    val indigoSlate = BreezeAccentPalette(
        id = "cosmic_prism",
        name = "Electric Indigo",
        subtitle = "Vivid ultraviolet & crisp iris depth",
        primary = Color(0xFF7054FF),
        secondary = Color(0xFF496EFF),
        tertiary = Color(0xFFB399FF),
        darkSurfaceText = Color(0xFFAD9DFF),
        lightSurfaceText = Color(0xFF5134C9)
    )

    val nordicSage = BreezeAccentPalette(
        id = "nordic_sage",
        name = "Emerald Tide",
        subtitle = "Luminous mint & rich jade energy",
        primary = Color(0xFF00BA82),
        secondary = Color(0xFF00D6BB),
        tertiary = Color(0xFF89F3B5),
        darkSurfaceText = Color(0xFF35E4AE),
        lightSurfaceText = Color(0xFF006B50)
    )

    val pacificSlate = BreezeAccentPalette(
        id = "midnight_mirage",
        name = "Cobalt Azure",
        subtitle = "Electric sapphire & ocean radiance",
        primary = Color(0xFF236BFF),
        secondary = Color(0xFF009AF6),
        tertiary = Color(0xFF80CEFF),
        darkSurfaceText = Color(0xFF79AEFF),
        lightSurfaceText = Color(0xFF1253BA)
    )

    val burntSienna = BreezeAccentPalette(
        id = "solar_flare",
        name = "Sunset Tangerine",
        subtitle = "Radiant coral & vivid warm amber",
        primary = Color(0xFFFF652B),
        secondary = Color(0xFFFF9240),
        tertiary = Color(0xFFFFC57B),
        darkSurfaceText = Color(0xFFFF9766),
        lightSurfaceText = Color(0xFFAA390E)
    )

    val dustyRosewood = BreezeAccentPalette(
        id = "velvet_rose",
        name = "Crimson Rose",
        subtitle = "Lush magenta & vibrant berry bloom",
        primary = Color(0xFFF72B72),
        secondary = Color(0xFFFF5681),
        tertiary = Color(0xFFFFABBC),
        darkSurfaceText = Color(0xFFFF88B0),
        lightSurfaceText = Color(0xFFB01153)
    )

    val violetAmethyst = BreezeAccentPalette(
        id = "violet_amethyst",
        name = "Royal Amethyst",
        subtitle = "Saturated orchid & neon plum shimmer",
        primary = Color(0xFFA83CF4),
        secondary = Color(0xFF805CFF),
        tertiary = Color(0xFFE7A1FF),
        darkSurfaceText = Color(0xFFCE90FF),
        lightSurfaceText = Color(0xFF7923BB)
    )

    val cyanAurora = BreezeAccentPalette(
        id = "cyan_aurora",
        name = "Cyber Cyan",
        subtitle = "Crystal aqua & glacial electric glow",
        primary = Color(0xFF00B9DF),
        secondary = Color(0xFF00DACA),
        tertiary = Color(0xFF86F6FF),
        darkSurfaceText = Color(0xFF39E1F5),
        lightSurfaceText = Color(0xFF006982)
    )

    val rubyCrimson = BreezeAccentPalette(
        id = "ruby_crimson",
        name = "Ruby Pulse",
        subtitle = "Pure red",
        primary = Color(0xFFFF0000),
        secondary = Color(0xFFFF0000),
        tertiary = Color(0xFFFF0000),
        darkSurfaceText = Color(0xFFFF0000),
        lightSurfaceText = Color(0xFFD60000)
    )

    val amberGold = BreezeAccentPalette(
        id = "amber_gold",
        name = "Liquid Gold",
        subtitle = "Warm saffron & gleaming sunburst gold",
        primary = Color(0xFFFFA409),
        secondary = Color(0xFFFFCA46),
        tertiary = Color(0xFFFFE690),
        darkSurfaceText = Color(0xFFFFC348),
        lightSurfaceText = Color(0xFF885200)
    )

    val monochromeInk = BreezeAccentPalette(
        id = "monochrome_ink",
        name = "Titanium",
        subtitle = "Crisp brushed silver & steel slate",
        primary = Color(0xFF8B9FBD),
        secondary = Color(0xFFB6C8E2),
        tertiary = Color(0xFFE3ECFA),
        darkSurfaceText = Color(0xFFC1D2EA),
        lightSurfaceText = Color(0xFF455A75)
    )

    val all = listOf(
        indigoSlate,
        pacificSlate,
        cyanAurora,
        nordicSage,
        violetAmethyst,
        dustyRosewood,
        rubyCrimson,
        burntSienna,
        amberGold,
        monochromeInk
    )

    fun byId(id: String): BreezeAccentPalette {
        val normalized = when (id) {
            "aurora_borealis" -> "nordic_sage"
            "synthwave_neon" -> "velvet_rose"
            else -> id
        }
        return all.firstOrNull { it.id == normalized } ?: rubyCrimson
    }
}

// Surface & Text Tokens
val BreezeLightBackground = Color(0xFFF6F7FA)
val BreezeLightSurface = Color(0xFFFFFFFF)
val BreezeLightElevated = Color(0xFFECEEF4)
val BreezeLightNavSurface = Color(0xF5FFFFFF)

val BreezeBackground = Color(0xFF0F1017)
val BreezeAmoledBackground = Color(0xFF000000)
val BreezeSurface = Color(0xFF171822)
val BreezeSearchSurface = Color(0xFF1D1F2C)
val BreezeNavSurface = Color(0xEE161722)

val BreezePrimary = BreezeAccentPalettes.rubyCrimson.primary
val BreezeSecondary = BreezeAccentPalettes.rubyCrimson.secondary
val BreezeTertiary = BreezeAccentPalettes.rubyCrimson.tertiary

val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0x94FFFFFF)
