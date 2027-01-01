package com.dpx.breeze.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.dpx.breeze.ui.theme.BreezeTheme

// The same menu can open from the header or from the last visible track.
private class MenuPosition(private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - popupContentSize.width
            else anchorBounds.left
        val below = anchorBounds.bottom + margin / 2
        val above = anchorBounds.top - popupContentSize.height - margin / 2
        val bottom = windowSize.height - popupContentSize.height - margin
        val y = if (below <= bottom || above < margin && anchorBounds.top < windowSize.height / 2) below else above
        return IntOffset(
            x.coerceIn(margin, (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)),
            y.coerceIn(margin, bottom.coerceAtLeast(margin))
        )
    }
}

@Composable
internal fun CollectionActionMenu(actions: List<CollectionTopAction>, dismiss: () -> Unit) {
    val margin = with(LocalDensity.current) { 12.dp.roundToPx() }
    val colors = BreezeTheme.colors
    val danger = if (colors.isDark) Color(0xFFFF817D) else Color(0xFFB3261E)
    Popup(
        popupPositionProvider = remember(margin) { MenuPosition(margin) },
        onDismissRequest = dismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Surface(
            modifier = Modifier.width(252.dp),
            shape = RoundedCornerShape(20.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.borderSubtle),
            shadowElevation = if (BreezeTheme.batterySaver) 0.dp else 5.dp
        ) {
            Column(Modifier
                .breezeVerticalScroll(rememberScrollState()).padding(6.dp)) {
                actions.forEachIndexed { index, action ->
                    if (action.destructive && index > 0 && !actions[index - 1].destructive) {
                        HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            color = colors.divider)
                    }
                    val ink = when {
                        !action.enabled -> colors.textTertiary
                        action.destructive -> danger
                        else -> colors.textPrimary
                    }
                    val symbol = if (action.destructive || !action.enabled) ink
                        else colors.textSecondary
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = action.enabled, role = Role.Button) {
                                dismiss()
                                action.onClick()
                            }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(action.icon, null, Modifier.size(21.dp), tint = symbol)
                        Text(action.label, Modifier.padding(start = 16.dp, end = 4.dp), color = ink,
                            fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
