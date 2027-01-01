package com.dpx.breeze.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

internal fun playerCoverPane(width: Dp) = minOf(width * .46f, width - 320.dp)

@Composable
internal fun PlayerSidePane(
    split: Boolean,
    visible: Boolean,
    warming: Boolean = false,
    onDismiss: () -> Unit,
    content: @Composable (Offset) -> Unit
) {
    if (!split) {
        content(Offset.Zero)
        return
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().then(
            if (warming) Modifier.zIndex(-1f).clearAndSetSemantics { } else Modifier
        )
    ) {
        if (visible) {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ))
        }
        val bars = WindowInsets.statusBars.union(WindowInsets.navigationBars)
            .only(WindowInsetsSides.Vertical)
        val start = playerCoverPane(maxWidth) + 8.dp
        val end = 22.dp
        val header = 10.dp
        val left = if (LocalLayoutDirection.current == LayoutDirection.Ltr) start else end
        // Button bounds are in player coordinates. Match the rounded layout offsets.
        val origin = with(LocalDensity.current) {
            Offset(left.roundToPx().toFloat(), (bars.getTop(this) + header.roundToPx()).toFloat())
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(bars)
            .padding(start = start, end = end, top = header, bottom = 10.dp)
            .clip(RoundedCornerShape(30.dp))) {
            content(origin)
        }
    }
}
