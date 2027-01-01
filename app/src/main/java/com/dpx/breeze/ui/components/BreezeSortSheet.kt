package com.dpx.breeze.ui.components

import com.dpx.breeze.R
import com.dpx.breeze.uiText

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.UserPlaylist
import com.dpx.breeze.ui.theme.BreezeTheme

/**
 * Track sort modes matching Breeze's classic library sort sheet.
 */
enum class TrackSortOption(
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val icon: ImageVector
) {
    DATE_ADDED_NEWEST(
        label = "Date Added (Newest First)",
        shortLabel = "Newest",
        subtitle = "Most recently added at the top",
        icon = Icons.Rounded.Schedule
    ),
    DATE_ADDED_OLDEST(
        label = "Date Added (Oldest First)",
        shortLabel = "Oldest",
        subtitle = "Earliest additions first",
        icon = Icons.Rounded.History
    ),
    TITLE_ASC(
        label = "Title (A to Z)",
        shortLabel = "Title A–Z",
        subtitle = "Alphabetical by song title",
        icon = Icons.Rounded.SortByAlpha
    ),
    TITLE_DESC(
        label = "Title (Z to A)",
        shortLabel = "Title Z–A",
        subtitle = "Reverse alphabetical by title",
        icon = Icons.Rounded.SortByAlpha
    ),
    ARTIST_ASC(
        label = "Artist (A to Z)",
        shortLabel = "Artist A–Z",
        subtitle = "Group tracks alphabetically by artist",
        icon = Icons.Rounded.PersonOutline
    ),
    DURATION_DESC(
        label = "Duration (Longest First)",
        shortLabel = "Longest",
        subtitle = "Extended cuts and longest tracks first",
        icon = Icons.Rounded.ArrowDownward
    ),
    DURATION_ASC(
        label = "Duration (Shortest First)",
        shortLabel = "Shortest",
        subtitle = "Quick listens and interludes first",
        icon = Icons.Rounded.ArrowUpward
    )
}

/**
 * Playlist sort modes matching Breeze's classic library sort sheet.
 */
enum class PlaylistSortOption(
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val icon: ImageVector
) {
    DATE_NEWEST(
        label = "Date Created (Newest)",
        shortLabel = "Newest",
        subtitle = "Recently created collections first",
        icon = Icons.Rounded.Schedule
    ),
    DATE_OLDEST(
        label = "Date Created (Oldest)",
        shortLabel = "Oldest",
        subtitle = "Earliest collections first",
        icon = Icons.Rounded.History
    ),
    NAME_ASC(
        label = "Name (A to Z)",
        shortLabel = "Name A–Z",
        subtitle = "Alphabetical by playlist title",
        icon = Icons.Rounded.SortByAlpha
    ),
    NAME_DESC(
        label = "Name (Z to A)",
        shortLabel = "Name Z–A",
        subtitle = "Reverse alphabetical by title",
        icon = Icons.Rounded.SortByAlpha
    ),
    SONG_COUNT(
        label = "Song Count (Most First)",
        shortLabel = "Most Tracks",
        subtitle = "Largest collections at the top",
        icon = Icons.AutoMirrored.Rounded.QueueMusic
    )
}

fun <T> List<T>.sortedByTrackOption(
    option: TrackSortOption,
    selector: (T) -> MediaItem
): List<T> = when (option) {
    TrackSortOption.DATE_ADDED_NEWEST -> this
    TrackSortOption.DATE_ADDED_OLDEST -> this.asReversed()
    TrackSortOption.TITLE_ASC -> sortedBy { selector(it).title.trim().lowercase() }
    TrackSortOption.TITLE_DESC -> sortedByDescending { selector(it).title.trim().lowercase() }
    TrackSortOption.ARTIST_ASC -> sortedWith(
        compareBy<T> { selector(it).artist.trim().lowercase() }
            .thenBy { selector(it).title.trim().lowercase() }
    )
    TrackSortOption.DURATION_DESC -> sortedWith(
        compareByDescending<T> { selector(it).duration ?: 0L }
            .thenBy { selector(it).title.trim().lowercase() }
    )
    TrackSortOption.DURATION_ASC -> sortedWith(
        compareBy<T> {
            val d = selector(it).duration ?: 0L
            if (d > 0L) d else Long.MAX_VALUE
        }.thenBy { selector(it).title.trim().lowercase() }
    )
}

fun List<UserPlaylist>.sortedByOption(option: PlaylistSortOption): List<UserPlaylist> = when (option) {
    PlaylistSortOption.DATE_NEWEST -> sortedByDescending { it.createdAt }
    PlaylistSortOption.DATE_OLDEST -> sortedBy { it.createdAt }
    PlaylistSortOption.NAME_ASC -> sortedBy { it.name.trim().lowercase() }
    PlaylistSortOption.NAME_DESC -> sortedByDescending { it.name.trim().lowercase() }
    PlaylistSortOption.SONG_COUNT -> sortedWith(
        compareByDescending<UserPlaylist> { it.songs.size }
            .thenByDescending { it.createdAt }
    )
}

/**
 * Compact inline trigger pill displaying the active sort mode in tracklist / shelf headers.
 */
@Composable
fun CollectionSortInlineChip(
    label: String,
    isSorted: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BreezeTheme.colors
    Box(
        modifier.clip(CircleShape)
            .background(if (isSorted) accent.copy(alpha = 0.16f) else Color.Transparent)
            .then(rememberControlGlass(colors.cardBg))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapVert,
                contentDescription = uiText(R.string.ui_sort),
                tint = if (isSorted) accent else colors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                color = if (isSorted) accent else colors.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = if (isSorted) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Smooth 120fps studio bottom overlay sheet for choosing a sort order.
 */
@Composable
fun <T> BreezeSortOverlaySheet(
    visible: Boolean,
    title: String,
    options: List<T>,
    currentOption: T,
    defaultOption: T,
    accent: Color,
    optionLabel: (T) -> String,
    optionSubtitle: (T) -> String,
    optionIcon: (T) -> ImageVector,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    bottomPadding: Dp = 18.dp
) {
    val colors = BreezeTheme.colors

    if (visible) {
        BackHandler { onDismiss() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(170))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (colors.isDark) 0.64f else 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = tween(260, easing = FastOutSlowInEasing),
                initialOffsetY = { it }
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = tween(210, easing = FastOutSlowInEasing),
                targetOffsetY = { it }
            ) + fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.borderStrong)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 10.dp, bottom = bottomPadding)
                ) {
                    // Drag handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.textTertiary.copy(alpha = 0.45f))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Header row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(38.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.32f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapVert,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp
                            )
                            Text(
                                text = uiText(R.string.ui_choose_display_order),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        if (currentOption != defaultOption) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelect(defaultOption)
                                        onDismiss()
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
                            ) {
                                Text(
                                    text = uiText(R.string.ui_reset),
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = colors.divider, thickness = 0.8.dp)
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .breezeVerticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        options.forEach { option ->
                            val selected = option == currentOption
                            val rowBg by animateColorAsState(
                                targetValue = if (selected) {
                                    accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f)
                                } else {
                                    colors.elevatedSurfaceBg.copy(alpha = if (colors.isDark) 0.45f else 0.65f)
                                },
                                animationSpec = tween(160),
                                label = "sortOptionBg"
                            )
                            val rowBorder by animateColorAsState(
                                targetValue = if (selected) accent.copy(alpha = 0.44f) else colors.borderSubtle,
                                animationSpec = tween(160),
                                label = "sortOptionBorder"
                            )
                            val iconTint by animateColorAsState(
                                targetValue = if (selected) accent else colors.textSecondary,
                                animationSpec = tween(160),
                                label = "sortOptionIcon"
                            )

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(15.dp))
                                    .clickable {
                                        onSelect(option)
                                        onDismiss()
                                    },
                                shape = RoundedCornerShape(15.dp),
                                color = rowBg,
                                border = BorderStroke(if (selected) 1.2.dp else 0.8.dp, rowBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier.size(34.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) {
                                            accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
                                        } else {
                                            colors.cardBg
                                        }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = optionIcon(option),
                                                contentDescription = null,
                                                tint = iconTint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = optionLabel(option),
                                            color = if (selected) accent else colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = optionSubtitle(option),
                                            color = colors.textTertiary,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (selected) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            modifier = Modifier.size(24.dp),
                                            shape = CircleShape,
                                            color = accent
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = uiText(R.string.ui_selected),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
