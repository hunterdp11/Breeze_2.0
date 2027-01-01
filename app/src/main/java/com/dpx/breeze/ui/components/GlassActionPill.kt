package com.dpx.breeze.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.theme.BreezeTheme

/** Inline actions use cached reflections, without a live backdrop or blur per shelf. */
@Composable
internal fun GlassActionPill(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    compact: Boolean = false,
    minHeight: Dp = if (compact) 36.dp else 50.dp,
    followState: Boolean? = null,
    onClick: () -> Unit
) {
    val c = BreezeTheme.colors
    val dark = c.isDark
    val glass = BreezeTheme.glassEnabled
    val accent = BreezeTheme.accentText
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressure = animateFloatAsState(if (pressed) 1f else 0f,
        tween(if (!glass) 0 else if (pressed) 75 else 175), label = "actionPress")
    val edge = if (primary) accent else if (dark) Color.White else Color(0xFF364663)
    val rim = remember(edge, dark) {
        Brush.linearGradient(
            0f to Color.White.copy(alpha = if (dark) 0.54f else 0.96f),
            0.25f to edge.copy(alpha = 0.23f),
            0.62f to edge.copy(alpha = 0.09f),
            0.92f to edge.copy(alpha = 0.32f),
            1f to Color.White.copy(alpha = 0.68f)
        )
    }
    val surface = lerp(c.scaffoldBg, c.textPrimary, if (dark) 0.075f else 0.045f)
    val base = if (primary) lerp(surface, accent, if (dark) 0.16f else 0.10f) else surface
    val outline = if (glass) Modifier.border(1.dp, rim, CircleShape)
        else Modifier.border(1.dp, c.borderSubtle, CircleShape)
    Row(
        modifier.clip(CircleShape).then(outline)
            .drawWithCache {
                val sheen = if (!glass) null else Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (dark) 0.21f else 0.92f),
                    0.22f to Color.Transparent,
                    0.78f to Color.Transparent,
                    1f to Color.White.copy(alpha = if (dark) 0.10f else 0.54f)
                )
                val ends = if (!glass) null else Brush.horizontalGradient(
                    0f to accent.copy(alpha = if (primary) 0.18f else 0.095f),
                    0.31f to Color.Transparent,
                    0.73f to Color.Transparent,
                    1f to accent.copy(alpha = 0.065f)
                )
                onDrawBehind {
                    val amount = pressure.value
                    drawRect(base)
                    if (ends != null) drawRect(ends)
                    if (sheen != null) drawRect(sheen, alpha = 0.85f + amount * 0.15f)
                    if (amount > 0f) drawRect(accent, alpha = amount * 0.13f)
                }
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = minHeight)
            .padding(horizontal = if (compact) 12.dp else 8.dp, vertical = if (compact) 6.dp else 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val iconModifier = Modifier.size(if (compact) 16.dp else 21.dp)
        val tint = if (primary) accent else c.textPrimary
        if (followState != null) SelectionGlyph(followState, selectionProgress(followState), iconModifier, tint)
        else Icon(icon, contentDescription = null, tint = tint, modifier = iconModifier)
        Spacer(Modifier.width(if (compact) 5.dp else 6.dp))
        Text(label, color = c.textPrimary, fontSize = if (compact) 12.sp else 15.sp,
            fontWeight = FontWeight.SemiBold)
    }
}
