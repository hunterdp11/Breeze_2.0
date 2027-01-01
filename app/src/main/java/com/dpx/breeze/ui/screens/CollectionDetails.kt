package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.artworkDestination
import com.dpx.breeze.R
import com.dpx.breeze.uiText
import com.dpx.breeze.ui.components.TrackHeart

import com.dpx.breeze.ui.components.GlassIconButton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.data.DownloadStatus
import com.dpx.breeze.data.DownloadTaskState
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.CollectionActionInlineChip
import com.dpx.breeze.ui.components.CollectionSortInlineChip
import com.dpx.breeze.ui.components.MinimalAudioBars
import com.dpx.breeze.ui.components.breezeTrackGesture
import com.dpx.breeze.ui.components.formatCompactDuration
import com.dpx.breeze.ui.components.formatSmartDuration
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.ui.components.GlassActionPill

@Composable
internal fun CollectionOverview(
    title: String,
    subtitle: String,
    label: String,
    icon: ImageVector,
    accent: Color,
    count: Int,
    duration: Long,
    detail: String,
    titleModifier: Modifier,
    onPlay: (Boolean) -> Unit,
    onRemix: (() -> Unit)? = null,
    follow: (@Composable () -> Unit)? = null,
    artwork: @Composable () -> Unit
) {
    val c = BreezeTheme.colors
    val ink = c.textPrimary
    val wash = remember(accent, c.cardBg) {
        Brush.linearGradient(listOf(lerp(c.cardBg, accent, 0.18f), c.cardBg))
    }
    val summary = remember(count, duration, detail) {
        listOfNotNull(
            if (count == 1) uiText(R.string.ui_1_track) else uiText(R.string.ui_x1_tracks, count),
            if (duration > 0) formatSmartDuration(duration) else null,
            detail.takeIf { it.isNotBlank() && count > 0 }
        ).joinToString("  \u00b7  ")
    }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Column(Modifier.fillMaxWidth().background(wash, RoundedCornerShape(26.dp)).padding(16.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 270.dp || LocalDensity.current.fontScale > 1.3f
                val coverSize = if (compact) 82.dp else (maxWidth * 0.34f).coerceIn(94.dp, 144.dp)
                val cover: @Composable () -> Unit = {
                    Box(Modifier.size(coverSize).then(artworkDestination(18.dp)).clip(RoundedCornerShape(18.dp))
                        .background(c.elevatedSurfaceBg)) { artwork() }
                }
                val identity: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(icon, null, tint = lerp(accent, ink, 0.35f), modifier = Modifier.size(15.dp))
                            Text(label, color = ink.copy(alpha = 0.76f), fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp, letterSpacing = 0.6.sp)
                        }
                        Text(title, titleModifier, color = ink, fontSize = 25.sp, lineHeight = 29.sp,
                            letterSpacing = (-0.75).sp, fontWeight = FontWeight.Bold,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (subtitle.isNotBlank()) Text(subtitle, fontSize = 13.sp, lineHeight = 18.sp,
                            color = c.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { cover(); identity() }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        cover()
                        Box(Modifier.weight(1f)) { identity() }
                    }
                }
            }
            if (count > 0 || follow != null) {
                Spacer(Modifier.height(15.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (count > 0) summary else "", Modifier.weight(1f), color = ink.copy(alpha = 0.8f),
                        fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                    follow?.invoke()
                }
            }
        }
        if (count > 0) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassActionPill(uiText(R.string.ui_play_all), Icons.Rounded.PlayArrow, Modifier.weight(1f), primary = true) { onPlay(false) }
                GlassActionPill(uiText(R.string.ui_shuffle), Icons.Rounded.Shuffle, Modifier.weight(1f)) { onPlay(true) }
            }
        }
        if (onRemix != null) {
            Spacer(Modifier.height(8.dp))
            GlassActionPill(uiText(R.string.ui_remix), Icons.Rounded.Refresh, Modifier.fillMaxWidth(), onClick = onRemix)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
internal fun CollectionTools(
    songs: List<MediaItem>,
    total: Int,
    filtered: Boolean,
    savedIds: Set<String>,
    tasks: Map<String, DownloadTaskState>,
    accent: Color,
    sortLabel: String,
    sorted: Boolean,
    onSort: () -> Unit,
    download: ((List<MediaItem>) -> Unit)?
) {
    val c = BreezeTheme.colors
    // History can contain repeated tracks. Only revisit active IDs on progress ticks.
    val occurrences = remember(songs) { songs.groupingBy { it.id }.eachCount() }
    val saved = remember(occurrences, savedIds) { occurrences.entries.sumOf { if (it.key in savedIds) it.value else 0 } }
    var active = false
    var progress = saved.toFloat()
    for ((id, task) in tasks) {
        val count = occurrences[id] ?: continue
        if (id !in savedIds && (task.status == DownloadStatus.QUEUED || task.status == DownloadStatus.DOWNLOADING)) {
            active = true
            progress += count * task.progress
        }
    }
    val actions: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (download != null && songs.isNotEmpty()) {
                val offline = saved == songs.size
                CollectionActionInlineChip(
                    label = when {
                        offline -> uiText(R.string.ui_offline)
                        active -> "$saved/" + songs.size
                        else -> uiText(R.string.ui_download)
                    },
                    icon = if (offline) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                    isActive = offline || active,
                    accent = if (offline) Color(0xFF15976A) else accent,
                    progress = if (active) (progress / songs.size).coerceIn(0.04f, 0.99f) else null,
                    onClick = { download(songs) }
                )
            }
            if (total > 1) CollectionSortInlineChip(sortLabel, sorted, accent, onSort)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        val caption: @Composable () -> Unit = {
            Column {
                Text(if (filtered) uiText(R.string.ui_results) else uiText(R.string.ui_tracks), color = c.textPrimary, fontSize = 19.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                if (filtered || saved > 0) {
                    Text(if (filtered) uiText(R.string.ui_x1_of_x2, songs.size, total) else uiText(R.string.ui_x1_offline, saved),
                        fontSize = 12.sp, color = c.textSecondary)
                }
            }
        }
        if (maxWidth < 320.dp || LocalDensity.current.fontScale > 1.15f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { caption(); actions() }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) { caption(); actions() }
        }
    }
}

@Composable
internal fun CollectionTrackRow(
    rank: Int,
    song: MediaItem,
    isPlayingThisTrack: Boolean,
    isAudioPlaying: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadTask: DownloadTaskState?,
    accent: Color,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
    isDragged: Boolean = false,
    allowLongPressMenu: Boolean = true,
    topRank: Boolean = false
) {
    val c = BreezeTheme.colors
    val ink = c.textPrimary
    val duration = remember(song.duration) { formatCompactDuration(song.duration) }
    val status = downloadTask?.status
    val downloading = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED
    val background = when {
        isDragged -> lerp(c.cardBg, accent, 0.20f)
        isPlayingThisTrack -> lerp(c.scaffoldBg, accent, if (c.isDark) 0.15f else 0.09f)
        else -> c.scaffoldBg
    }
    val tint = lerp(accent, ink, if (c.isDark) 0.36f else 0.42f)
    val gesture = if (allowLongPressMenu) Modifier.breezeTrackGesture(onPlay, onOpenMenu)
        else Modifier.clickable(onClick = onPlay)
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(RoundedCornerShape(18.dp)).background(background).then(gesture)
        .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(13.dp)).background(c.elevatedSurfaceBg)) {
            AlbumImage(rememberBreezeImageRequest(song.artUri, 160), contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (isPlayingThisTrack) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center) {
                    MinimalAudioBars(color = Color.White, isAnimating = isAudioPlaying)
                }
            } else if (topRank) {
                Text(rank.toString(), Modifier.align(Alignment.BottomStart)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(topEnd = 9.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (downloading) {
                androidx.compose.foundation.Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)) {
                    drawRect(Color.Black.copy(alpha = 0.3f))
                    drawRect(accent, size = size.copy(width = size.width * (downloadTask?.progress ?: 0f).coerceIn(0.04f, 1f)))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(song.title, color = if (isPlayingThisTrack) tint else ink, fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp, lineHeight = 19.sp, letterSpacing = (-0.2).sp,
                overflow = TextOverflow.Ellipsis, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isDownloaded) {
                    Icon(Icons.Rounded.DownloadDone, uiText(R.string.ui_offline), tint = tint, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(song.artist, Modifier.weight(1f, fill = false), color = c.textSecondary,
                    fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val tail = when {
                    status == DownloadStatus.QUEUED -> uiText(R.string.ui_queued)
                    status == DownloadStatus.DOWNLOADING -> ((downloadTask?.progress ?: 0f) * 100).toInt().toString() + "%"
                    status == DownloadStatus.FAILED -> uiText(R.string.ui_retry)
                    else -> duration
                }
                if (tail.isNotBlank()) Text(if (song.artist.isBlank()) tail else "  \u00b7  $tail",
                    fontSize = 12.sp, color = if (downloading) tint else c.textSecondary, maxLines = 1)
            }
        }
        GlassIconButton(onClick = onToggleLike) {
            TrackHeart(song.id, isLiked, tint = if (isLiked) Color(0xFFE44D68) else c.textSecondary,
                modifier = Modifier.size(20.dp))
        }
        GlassIconButton(onClick = onOpenMenu) {
            Icon(Icons.Rounded.MoreVert, uiText(R.string.ui_track_options), tint = c.textSecondary, modifier = Modifier.size(21.dp))
        }
    }
}
