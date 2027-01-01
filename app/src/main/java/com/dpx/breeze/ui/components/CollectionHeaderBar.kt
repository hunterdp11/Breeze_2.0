package com.dpx.breeze.ui.components

import com.dpx.breeze.R
import com.dpx.breeze.uiText

import androidx.compose.foundation.background

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.theme.BreezeTheme

data class CollectionTopAction(
    val label: String,
    val icon: ImageVector,
    val tint: Color? = null,
    val isActive: Boolean = false,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/**
 * Clears Compose text-field focus the moment the soft keyboard hides (e.g., system Back press)
 * so the typing cursor never stays blinking inside search inputs after dismissal.
 */
@Composable
fun ClearFocusOnImeDismiss() {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    LaunchedEffect(ime, density, focusManager) {
        var visible = false
        snapshotFlow { ime.getBottom(density) > 0 }.collect { shown ->
            if (visible && !shown) focusManager.clearFocus(force = true)
            visible = shown
        }
    }
}

/**
 * Minimal, properly aligned collection top bar shared across playlists, Liked Songs,
 * Listen Again, History, and Smart Mixes. Extends cleanly behind the transparent status bar
 * and feathers smoothly downward so scrolled content never hits a sharp line.
 */
@Composable
fun BreezeCollectionTopBar(
    title: String,
    subtitle: String,
    accent: Color,
    scrollProgressProvider: () -> Float,
    onBack: () -> Unit,
    primaryAction: CollectionTopAction? = null,
    overflowActions: List<CollectionTopAction> = emptyList(),
    includeStatusBarInset: Boolean = false,
    forceBackdropOpaque: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = BreezeTheme.colors
    val frosted = BreezeTheme.glassEnabled && !BreezeTheme.batterySaver && android.os.Build.VERSION.SDK_INT >= 31
    var showOverflowMenu by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawWithCache {
                val featherSize = Size(size.width, size.height + 22.dp.toPx())
                val feather = Brush.verticalGradient(
                    0.00f to colors.scaffoldBg.copy(alpha = if (frosted) .78f else .96f),
                    0.64f to colors.scaffoldBg.copy(alpha = if (frosted) .65f else .88f),
                    0.84f to colors.scaffoldBg.copy(alpha = 0.48f),
                    1.00f to Color.Transparent,
                    endY = featherSize.height
                )
                onDrawBehind {
                    if (forceBackdropOpaque) {
                        drawRect(color = colors.scaffoldBg.copy(alpha = 0.96f))
                    } else {
                        val p = scrollProgressProvider().coerceIn(0f, 1f)
                        if (p > 0.01f) drawRect(brush = feather, size = featherSize, alpha = p)
                    }
                }
            }
            .then(if (includeStatusBarInset) Modifier.statusBarsPadding() else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).elasticClick(onClick = onBack),
                contentAlignment = Alignment.Center) {
                GlassBackIcon(40.dp)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 8.dp)
                    .graphicsLayer {
                        val p = scrollProgressProvider().coerceIn(0f, 1f)
                        alpha = p
                        translationY = (1f - p) * 6.dp.toPx()
                    },
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = colors.textTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (primaryAction != null) {
                    CollectionBarIconButton(
                        icon = primaryAction.icon,
                        contentDescription = primaryAction.label,
                        isActive = primaryAction.isActive,
                        accent = accent,
                        iconTint = primaryAction.tint,
                        onClick = primaryAction.onClick
                    )
                }

                when (overflowActions.size) {
                    0 -> Unit
                    1 -> {
                        val single = overflowActions.first()
                        CollectionBarIconButton(
                            icon = single.icon,
                            contentDescription = single.label,
                            isActive = single.isActive,
                            accent = accent,
                            iconTint = single.tint ?: accent,
                            onClick = single.onClick
                        )
                    }
                    else -> {
                        Box {
                            CollectionBarIconButton(
                                icon = Icons.Rounded.MoreVert,
                                contentDescription = uiText(R.string.ui_more_options),
                                isActive = showOverflowMenu,
                                accent = accent,
                                onClick = { showOverflowMenu = true }
                            )

                            if (showOverflowMenu) {
                                CollectionActionMenu(overflowActions) { showOverflowMenu = false }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Matching rounded square header action button for collection top bars.
 */
@Composable
fun CollectionBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    accent: Color,
    iconTint: Color? = null,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .background(if (isActive) accent.copy(alpha = 0.22f) else Color.Transparent)
            .then(rememberControlGlass(colors.cardBg))
            .elasticClick(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint ?: if (isActive) accent else colors.textPrimary,
            modifier = Modifier.size(19.dp)
        )
    }
}

/**
 * Compact inline action pill paired alongside [CollectionSortInlineChip] in tracklist headers.
 */
@Composable
fun CollectionActionInlineChip(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    accent: Color,
    progress: Float? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BreezeTheme.colors
    Box(
        modifier.clip(CircleShape)
            .background(if (isActive) accent.copy(alpha = 0.16f) else Color.Transparent)
            .then(rememberControlGlass(colors.cardBg))
            .elasticClick(compression = .045f, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (progress != null) {
                if (progress < 0f) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(13.dp)
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { progress.coerceIn(0.06f, 1f) },
                        color = accent,
                        trackColor = accent.copy(alpha = 0.22f),
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isActive) accent else colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = if (isActive) accent else colors.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
