package com.dpx.breeze.ui.components

import com.dpx.breeze.R
import com.dpx.breeze.uiLabel
import com.dpx.breeze.uiText

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.request.ImageRequest
import com.dpx.breeze.data.SmartPlaylist
import com.dpx.breeze.data.SmartPlaylistType
import com.dpx.breeze.ui.theme.BreezeTheme

fun smartPlaylistIcon(type: SmartPlaylistType): ImageVector = when (type) {
    SmartPlaylistType.ON_REPEAT -> Icons.Rounded.LocalFireDepartment
    SmartPlaylistType.FORGOTTEN_FAVORITES -> Icons.Rounded.HistoryToggleOff
    SmartPlaylistType.REDISCOVERY_MIX -> Icons.Rounded.Explore
}

fun formatSmartDuration(totalMs: Long): String {
    if (totalMs <= 0L) return "0m"
    val totalMins = (totalMs / 60_000L).toInt().coerceAtLeast(1)
    val hours = totalMins / 60
    val mins = totalMins % 60
    return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
}

private val SmartBottomScrimBrush = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.56f))
)

@Composable
fun SmartPlaylistArtworkMosaic(
    playlist: SmartPlaylist,
    fallbackIconSize: Dp = 36.dp
) {
    val ctx = LocalContext.current
    val thumbs = remember(playlist.tracks) {
        playlist.tracks.asSequence().mapNotNull { it.item.artUri?.takeIf(String::isNotBlank) }.distinct().take(4).toList()
    }
    val gradient = remember(playlist.type) {
        Brush.linearGradient(
            colors = listOf(playlist.type.accentPrimary, playlist.type.accentSecondary)
        )
    }

    when {
        thumbs.isEmpty() -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = smartPlaylistIcon(playlist.type),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(fallbackIconSize)
            )
        }

        thumbs.size < 4 -> {
            val singleReq = remember(thumbs.first()) {
                ImageRequest.Builder(ctx)
                    .data(thumbs.first())
                    .size(340, 340)
                    .crossfade(false)
                    .build()
            }
            val singleTintBrush = remember(playlist.type) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        playlist.type.accentPrimary.copy(alpha = 0.22f)
                    )
                )
            }
            Box(modifier = Modifier.fillMaxSize()) {
                AlbumImage(
                    model = singleReq,
                    contentDescription = uiLabel(playlist.title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(singleTintBrush)
                )
            }
        }

        else -> {
            val tileReqs = remember(thumbs) {
                thumbs.map { url ->
                    ImageRequest.Builder(ctx)
                        .data(url)
                        .size(180, 180)
                        .crossfade(false)
                        .build()
                }
            }
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f)) {
                    AlbumImage(
                        model = tileReqs[0],
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    AlbumImage(
                        model = tileReqs[1],
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                Row(modifier = Modifier.weight(1f)) {
                    AlbumImage(
                        model = tileReqs[2],
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    AlbumImage(
                        model = tileReqs[3],
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
fun SmartPlaylistShelf(
    playlists: List<SmartPlaylist>,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    onOpenPlaylist: (SmartPlaylist) -> Unit,
    onPlayMix: (SmartPlaylist) -> Unit,
    horizontalPadding: Dp = 16.dp,
    headerStartPadding: Dp = 20.dp,
    headerEndPadding: Dp = 16.dp,
    headerTopPadding: Dp = 26.dp,
    headerBottomPadding: Dp = 14.dp
) {
    if (playlists.isEmpty()) return

    Column(modifier = Modifier.fillMaxWidth()) {
        HomeShelfHeader(
            title = uiText(R.string.ui_smart_playlists),
            subtitle = null,
            startPadding = headerStartPadding,
            endPadding = headerEndPadding,
            topPadding = headerTopPadding,
            bottomPadding = headerBottomPadding
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(playlists, key = { it.type.name }, contentType = { "smart_playlist_card" }) { playlist ->
                val isPlayingThisMix = currentPlayingId != null &&
                    playlist.tracks.any { it.item.id == currentPlayingId }
                SmartPlaylistCard(
                    playlist = playlist,
                    isActiveMix = isPlayingThisMix,
                    isAudioPlaying = isPlayingThisMix && isAudioPlaying,
                    onClick = { onOpenPlaylist(playlist) },
                    onQuickPlay = { onPlayMix(playlist) }
                )
            }
        }
    }
}

@Composable
private fun SmartPlaylistCard(
    playlist: SmartPlaylist,
    isActiveMix: Boolean,
    isAudioPlaying: Boolean,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit
) {
    val colors = BreezeTheme.colors
    val mixAccent = playlist.type.accentPrimary
    val borderColor = if (isActiveMix) {
        mixAccent.copy(alpha = 0.85f)
    } else {
        colors.borderSubtle
    }

    Column(
        modifier = Modifier
            .width(158.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Surface(
            modifier = Modifier
                .size(158.dp),
            shape = RoundedCornerShape(20.dp),
            color = colors.elevatedSurfaceBg,
            border = BorderStroke(if (isActiveMix) 1.6.dp else 1.dp, borderColor)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SmartPlaylistArtworkMosaic(playlist = playlist)

                // Subtle bottom readability gradient
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(SmartBottomScrimBrush)
                )

                // Bottom-right quick play / equalizer square
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable(onClick = onQuickPlay),
                    shape = RoundedCornerShape(11.dp),
                    color = if (isActiveMix) mixAccent else Color.Black.copy(alpha = 0.76f),
                    border = BorderStroke(
                        0.8.dp,
                        Color.White.copy(alpha = if (isActiveMix) 0.35f else 0.18f)
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isActiveMix) {
                            MinimalAudioBars(
                                color = Color.White,
                                isAnimating = isAudioPlaying,
                                barWidth = 2.dp,
                                maxHeight = 12.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = uiText(R.string.ui_play_x1, uiLabel(playlist.title)),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(9.dp))

        Text(
            text = uiLabel(playlist.title),
            color = colors.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${playlist.tracks.size} ${if (playlist.tracks.size == 1) "track" else "tracks"} • ${formatSmartDuration(playlist.totalDurationMs)}",
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
