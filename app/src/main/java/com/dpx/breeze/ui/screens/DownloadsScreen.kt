package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.ui.components.motionEnabled
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import com.dpx.breeze.R
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel

import com.dpx.breeze.ui.components.GlassIconButton

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.dpx.breeze.ui.components.GlassBackIcon
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.data.DownloadStatus
import com.dpx.breeze.data.DownloadTaskState
import com.dpx.breeze.data.DownloadedTrackEntry
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.BreezeSortOverlaySheet
import com.dpx.breeze.ui.components.CollectionSortInlineChip
import com.dpx.breeze.ui.components.MinimalAudioBars
import com.dpx.breeze.ui.components.TrackSortOption
import com.dpx.breeze.ui.components.breezeTrackGesture
import com.dpx.breeze.ui.components.formatCompactDuration
import com.dpx.breeze.ui.components.sortedByTrackOption
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.ui.components.GlassActionPill
import java.util.Locale

@Composable
fun DownloadsScreen(
    downloadedTracks: List<DownloadedTrackEntry>,
    activeTasks: Map<String, DownloadTaskState>,
    totalStorageBytes: Long,
    audioQuality: String,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    hasMiniPlayer: Boolean,
    onBack: () -> Unit,
    onPlayTracks: (orderedTracks: List<MediaItem>, shuffle: Boolean) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onClearAllDownloads: () -> Unit,
    onOpenTrackOptions: (MediaItem) -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val accent = palette.primary
    val accentText = BreezeTheme.accentText
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }

    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    // A keyed lazy list otherwise keeps the old track anchored after reordering.
    var sortRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(sortRequest) {
        if (sortRequest > 0) listState.scrollToItem(0)
    }
    var sortOption by rememberSaveable { mutableStateOf(TrackSortOption.DATE_ADDED_NEWEST) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val sortedEntries = remember(downloadedTracks, sortOption) {
        when (sortOption) {
            TrackSortOption.DATE_ADDED_NEWEST -> downloadedTracks.sortedByDescending { it.downloadedAtMs }
            TrackSortOption.DATE_ADDED_OLDEST -> downloadedTracks.sortedBy { it.downloadedAtMs }
            else -> downloadedTracks.sortedByTrackOption(sortOption) { it.item }
        }
    }
    val allowMotion = motionEnabled()
    // Retain only transfers seen in flight. Removal alone can also mean cancellation.
    val pending = remember { mutableStateMapOf<String, DownloadTaskState>() }
    val saved = remember(downloadedTracks) { downloadedTracks.mapTo(HashSet()) { it.item.id } }
    val completed = if (!allowMotion || pending.isEmpty()) emptyList() else
        pending.values.filter { it.item.id !in activeTasks && it.item.id in saved }
    SideEffect {
        if (!allowMotion) pending.clear()
        else {
            for ((id, task) in activeTasks) {
                if (task.status == DownloadStatus.DOWNLOADING && id !in pending) pending[id] = task
                if (task.status == DownloadStatus.FAILED) pending.remove(id)
            }
            pending.keys.removeAll { it !in activeTasks && it !in saved }
        }
    }
    for (task in completed) key(task.item.id) {
        LaunchedEffect(task.item.id) {
            kotlinx.coroutines.delay(460)
            pending.remove(task.item.id)
        }
    }
    val activeList = remember(activeTasks, completed) { activeTasks.values.toList() + completed }
    val displayed = remember(sortedEntries, completed) {
        if (completed.isEmpty()) sortedEntries else sortedEntries.filterNot { entry ->
            completed.any { it.item.id == entry.item.id }
        }
    }
    val filteredEntries = remember(displayed, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) displayed else displayed.filter {
            it.item.title.contains(query, ignoreCase = true) || it.item.artist.contains(query, ignoreCase = true)
        }
    }
    val orderedMediaItems = remember(filteredEntries) { filteredEntries.map { it.item } }
    val bottomPad = if (hasMiniPlayer) 172.dp else 104.dp


    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            withFrameNanos { }
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    fun goBack() {
        if (isSearchOpen) {
            isSearchOpen = false
            searchQuery = ""
            focusManager.clearFocus(force = true)
        } else onBack()
    }
    BackHandler { goBack() }
    LaunchedEffect(downloadedTracks.isEmpty()) {
        if (downloadedTracks.isEmpty() && isSearchOpen) goBack()
    }

    Box(Modifier.fillMaxSize().background(colors.scaffoldBg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { goBack() }) {
                    GlassBackIcon()
                }
                Text(
                    uiText(R.string.ui_downloads), Modifier.weight(1f), color = colors.textPrimary,
                    fontWeight = FontWeight.Bold, fontSize = 21.sp, letterSpacing = (-0.5).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (downloadedTracks.isNotEmpty()) {
                    GlassIconButton(onClick = { if (isSearchOpen) goBack() else isSearchOpen = true }) {
                        Icon(
                            if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                            if (isSearchOpen) uiText(R.string.ui_close_search) else uiText(R.string.ui_search_downloads), tint = colors.textPrimary
                        )
                    }
                    GlassIconButton(onClick = { showClearConfirm = true }) {
                        Icon(Icons.Rounded.DeleteSweep, uiText(R.string.ui_clear_all_downloads), tint = colors.textSecondary)
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchOpen && downloadedTracks.isNotEmpty(),
                enter = expandVertically(tween(210, easing = FastOutSlowInEasing)) + fadeIn(tween(170)),
                exit = shrinkVertically(tween(175, easing = FastOutSlowInEasing)) + fadeOut(tween(130))
            ) {
                GlassSearchField(
                    query = searchQuery,
                    hint = uiText(R.string.ui_search_offline_tracks),
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
                        .focusRequester(searchFocusRequester)
                ) { searchQuery = it }
            }

            BreezeLazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = bottomPad)
            ) {
                if (displayed.isNotEmpty() && !isSearchOpen) {
                    item(key = "overview") {
                        OfflineOverview(displayed.size, totalStorageBytes, audioQuality) { shuffle ->
                            onPlayTracks(orderedMediaItems, shuffle)
                        }
                    }
                }
                if (activeList.isNotEmpty()) {
                    item(key = "transfers") {
                        Text(
                            "Transfers \u00b7 " + activeList.size, Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    itemsIndexed(activeList, key = { _, task -> "task_" + task.item.id },
                        contentType = { _, _ -> "transfer" }) { _, task ->
                        ActiveDownloadRow(task, accentText, task.item.id !in activeTasks) { onRemoveDownload(task.item.id) }
                    }
                }
                if (displayed.isNotEmpty()) {
                    item(key = "songs") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (searchQuery.isBlank()) uiText(R.string.ui_saved_songs) else "Results \u00b7 " + filteredEntries.size,
                                Modifier.weight(1f), color = colors.textPrimary, fontSize = 18.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp
                            )
                            if (downloadedTracks.size > 1) {
                                CollectionSortInlineChip(
                                    label = uiLabel(sortOption.shortLabel),
                                    isSorted = sortOption != TrackSortOption.DATE_ADDED_NEWEST,
                                    accent = accentText,
                                    onClick = { showSortSheet = true }
                                )
                            }
                        }
                    }
                }

                if (filteredEntries.isEmpty() && (activeList.isEmpty() || searchQuery.isNotBlank())) {
                    item(key = "dl_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 64.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                modifier = Modifier.size(68.dp),
                                shape = CircleShape,
                                color = accent.copy(alpha = if (colors.isDark) 0.14f else 0.09f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.DownloadDone,
                                        contentDescription = null,
                                        tint = accentText,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    uiText(R.string.ui_no_offline_matches_for_x1, searchQuery)
                                } else {
                                    uiText(R.string.ui_no_offline_downloads_yet)
                                },
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    uiText(R.string.ui_try_another_song_or_artist)
                                } else {
                                    uiText(R.string.ui_choose_download_from_a_song_or_playlist_menu_to_listen_offli)
                                },
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredEntries,
                        key = { _, entry -> "saved_" + entry.item.id },
                        contentType = { _, _ -> "downloaded_track_row" }
                    ) { idx, entry ->
                        val song = entry.item
                        val isCurrent = currentPlayingId == song.id
                        DownloadedTrackRowCard(
                            entry = entry,
                            isPlayingThisTrack = isCurrent,
                            isAudioPlaying = isCurrent && isAudioPlaying,
                            accent = accentText,
                            onPlay = {
                                val rotated = orderedMediaItems.subList(idx, orderedMediaItems.size) +
                                    orderedMediaItems.subList(0, idx)
                                onPlayTracks(rotated, false)
                            },
                            onRemove = { onRemoveDownload(song.id) },
                            onOpenMenu = { onOpenTrackOptions(song) }
                        )
                    }
                }
            }
        }

        BreezeSortOverlaySheet(
            visible = showSortSheet,
            title = uiText(R.string.ui_sort_offline_tracks),
            options = TrackSortOption.entries,
            currentOption = sortOption,
            defaultOption = TrackSortOption.DATE_ADDED_NEWEST,
            accent = accent,
            optionLabel = { uiLabel(it.label) },
            optionSubtitle = { uiLabel(it.subtitle) },
            optionIcon = { it.icon },
            onSelect = { sortOption = it; sortRequest++ },
            onDismiss = { showSortSheet = false },
            bottomPadding = if (hasMiniPlayer) 156.dp else 94.dp
        )
    }

    if (showClearConfirm) {
        Dialog(onDismissRequest = { showClearConfirm = false }) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.borderStrong)
            ) {
                Column(modifier = Modifier.padding(22.dp)) {
                    Text(
                        text = uiText(R.string.ui_clear_offline_downloads),
                        color = colors.textPrimary,
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uiText(R.string.ui_delete_all_x1_saved_tracks_x2_from_device_storage, downloadedTracks.size, formatBytesCompact(totalStorageBytes)),
                        color = colors.textSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showClearConfirm = false },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.chipIdleBg,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(uiText(R.string.ui_cancel), color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFDC2626))
                                .clickable {
                                    showClearConfirm = false
                                    onClearAllDownloads()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(uiText(R.string.ui_delete_all), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveDownloadRow(
    task: DownloadTaskState,
    accent: Color,
    completed: Boolean,
    onCancel: () -> Unit
) {
    val colors = BreezeTheme.colors
    val pct = (task.progress * 100f).toInt().coerceIn(0, 100)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(11.dp),
            color = colors.elevatedSurfaceBg
        ) {
            AlbumImage(
                model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(task.item.artUri, sizePx = 144),
                contentDescription = task.item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = task.item.title,
                    color = colors.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (completed) "100%" else when (task.status) {
                        DownloadStatus.QUEUED -> uiText(R.string.ui_queued)
                        DownloadStatus.DOWNLOADING -> "$pct%"
                        DownloadStatus.FAILED -> uiText(R.string.ui_failed)
                    },
                    color = accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (completed) CompletedTransfer(accent)
            else LinearProgressIndicator(
                progress = { task.progress.coerceIn(0f, 1f) },
                color = accent,
                trackColor = colors.elevatedSurfaceBg,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        if (completed) Spacer(Modifier.size(48.dp)) else GlassIconButton(onClick = onCancel) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = uiText(R.string.ui_cancel),
                tint = colors.textTertiary,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun CompletedTransfer(accent: Color) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(240)) }
    Canvas(Modifier.fillMaxWidth().height(4.dp)) {
        val p = progress.value
        val stroke = 4.dp.toPx()
        val end = size.width - stroke / 2f
        val joint = end - 12.dp.toPx()
        val y = center.y
        val shrink = (p * 1.65f).coerceAtMost(1f)
        val tick = ((p - .48f) / .52f).coerceIn(0f, 1f)
        val elbow = Offset(joint, y + 4.dp.toPx() * tick)
        val start = Offset(stroke / 2f + (joint - 5.dp.toPx() - stroke / 2f) * shrink, y)
        drawLine(accent, start, elbow, stroke, StrokeCap.Round)
        drawLine(accent, elbow, Offset(end - 3.dp.toPx() * tick, y - 5.dp.toPx() * tick), stroke, StrokeCap.Round)
    }
}

@Composable
private fun DownloadedTrackRowCard(
    entry: DownloadedTrackEntry,
    isPlayingThisTrack: Boolean,
    isAudioPlaying: Boolean,
    accent: Color,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onOpenMenu: () -> Unit
) {
    val colors = BreezeTheme.colors
    val song = entry.item
    val durText = formatCompactDuration(song.duration)
    val sizeText = formatBytesCompact(entry.sizeBytes)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .breezeTrackGesture(onClick = onPlay, onLongClick = onOpenMenu),
        shape = RoundedCornerShape(16.dp),
        color = if (isPlayingThisTrack) accent.copy(alpha = 0.09f) else Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(12.dp),
                color = colors.elevatedSurfaceBg,
                border = if (isPlayingThisTrack) BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)) else null
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AlbumImage(
                        model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(song.artUri, sizePx = 160),
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (isPlayingThisTrack) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            MinimalAudioBars(
                                color = Color.White,
                                isAnimating = isAudioPlaying,
                                barWidth = 2.5.dp,
                                maxHeight = 14.dp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = if (isPlayingThisTrack) accent else colors.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    song.artist, color = colors.textSecondary, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (durText.isBlank()) sizeText else "$durText  \u00b7  $sizeText",
                    color = colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            GlassIconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = uiText(R.string.ui_remove_download),
                    tint = colors.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
            GlassIconButton(onClick = onOpenMenu) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = uiText(R.string.ui_options),
                    tint = colors.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun OfflineOverview(count: Int, bytes: Long, quality: String, onPlay: (Boolean) -> Unit) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.palette.primary
    val wash = remember(colors.cardBg, accent) {
        Brush.linearGradient(listOf(lerp(colors.cardBg, accent, 0.15f), colors.cardBg))
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
            .background(wash, RoundedCornerShape(26.dp)).padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(uiText(R.string.ui_available_offline), color = BreezeTheme.accentText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (count == 1) uiText(R.string.ui_1_song) else uiText(R.string.ui_x1_songs, count),
                    color = colors.textPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp
                )
                Text(
                    formatBytesCompact(bytes) + "  \u00b7  " + quality, color = colors.textSecondary,
                    fontSize = 13.sp, fontWeight = FontWeight.Medium
                )
            }
            Box(Modifier.size(52.dp).background(colors.scaffoldBg.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.DownloadDone, null, Modifier.size(26.dp), tint = BreezeTheme.accentText)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (shuffle in listOf(false, true)) {
                GlassActionPill(
                    label = if (shuffle) uiText(R.string.ui_shuffle) else uiText(R.string.ui_play_all),
                    icon = if (shuffle) Icons.Rounded.Shuffle else Icons.Rounded.PlayArrow,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    primary = !shuffle, minHeight = 48.dp
                ) { onPlay(shuffle) }
            }
        }
    }
}

private fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.getDefault(), "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.getDefault(), "%.1f MB", mb)
    }
}
