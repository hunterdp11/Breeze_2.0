package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.R
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel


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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dpx.breeze.data.DownloadTaskState
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.SmartPlaylist
import com.dpx.breeze.data.SmartPlaylistType
import com.dpx.breeze.ui.components.BreezeCollectionTopBar
import com.dpx.breeze.ui.components.BreezeSortOverlaySheet
import com.dpx.breeze.ui.components.CollectionTopAction
import com.dpx.breeze.ui.components.SmartPlaylistArtworkMosaic
import com.dpx.breeze.ui.components.TrackSortOption
import com.dpx.breeze.ui.components.smartPlaylistIcon
import com.dpx.breeze.ui.components.sortedByTrackOption
import com.dpx.breeze.ui.theme.BreezeTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

@Composable
fun SmartPlaylistDetailScreen(
    playlist: SmartPlaylist,
    onViewportReady: (() -> Unit)? = null,
    warmVisible: (suspend (List<MediaItem>) -> Unit)? = null,
    preparing: Boolean = false,
    likedIds: Set<String>,
    downloadedIds: Set<String> = emptySet(),
    activeDownloadTasks: Map<String, DownloadTaskState> = emptyMap(),
    hiddenTracksCount: Int,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    hasMiniPlayer: Boolean,
    onClose: () -> Unit,
    onPlayAll: (tracks: List<MediaItem>, startIndex: Int, shuffle: Boolean) -> Unit,
    onToggleLike: (MediaItem) -> Unit,
    onOpenTrackOptions: (MediaItem) -> Unit,
    onRestoreHiddenTracks: () -> Unit,
    onSaveMixSnapshot: (name: String, tracks: List<MediaItem>) -> Unit,
    onDownloadMix: ((List<MediaItem>) -> Unit)? = null,
    onRemixRediscovery: () -> Unit
) {
    val colors = BreezeTheme.colors
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val mixAccent = playlist.type.accentPrimary
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by rememberSaveable { mutableStateOf(TrackSortOption.DATE_ADDED_NEWEST) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showSaveSnapshotDialog by remember { mutableStateOf(false) }

    val closeSearch = {
        isSearchOpen = false
        searchQuery = ""
        focusManager.clearFocus(force = true)
    }


    val sortedTracks = remember(playlist.tracks, sortOption) {
        playlist.tracks.sortedByTrackOption(sortOption) { it.item }
    }
    val filteredTracks = remember(sortedTracks, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) sortedTracks else sortedTracks.filter {
            it.item.title.contains(q, true) || it.item.artist.contains(q, true)
        }
    }

    val listState = rememberLazyListState()
    if (!preparing) PrepareTrackCovers(listState, filteredTracks) { it.item.artUri }
    if (!preparing && warmVisible != null) {
        LaunchedEffect(listState, filteredTracks, downloadedIds, playlist.type) {
            val prefix = playlist.type.name + "_"
            snapshotFlow {
                if (listState.isScrollInProgress) emptyList() else {
                    listState.layoutInfo.visibleItemsInfo.mapNotNull { row ->
                        val track = filteredTracks.getOrNull(row.index - 1)?.item
                        track?.takeIf { row.key == prefix + it.id && it.id !in downloadedIds }
                    }.take(5)
                }
            }.collectLatest { visible ->
                if (visible.isNotEmpty()) {
                    delay(180L)
                    warmVisible(visible)
                }
            }
        }
    }
    // A keyed lazy list otherwise keeps the old track anchored after reordering.
    var sortRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(sortRequest) {
        if (sortRequest > 0) listState.scrollToItem(0)
    }
    var heroRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var heroTitleBottomPx by remember { mutableFloatStateOf(0f) }

    val headerScrollProgress by remember {
        derivedStateOf {
            if (isSearchOpen || listState.firstVisibleItemIndex > 0) 1f
            else {
                val trigger = heroTitleBottomPx
                if (trigger <= 1f) {
                    (listState.firstVisibleItemScrollOffset / 340f).coerceIn(0f, 1f)
                } else {
                    val fadeSpan = 110f
                    val start = (trigger - fadeSpan).coerceAtLeast(0f)
                    ((listState.firstVisibleItemScrollOffset - start) / fadeSpan).coerceIn(0f, 1f)
                }
            }
        }
    }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            listState.scrollToItem(0)
            withFrameNanos { }
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = !preparing) {
        if (isSearchOpen || searchQuery.isNotBlank()) {
            closeSearch()
        } else {
            onClose()
        }
    }

    val bottomPad = if (hasMiniPlayer) 172.dp else 104.dp

    Box(Modifier.fillMaxSize().background(colors.scaffoldBg)) {
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val headerBarHeight = statusBarTop + 60.dp
        var searchPanelHeightDp by remember { mutableStateOf(0.dp) }
        val activeTopPad = headerBarHeight + if (isSearchOpen) searchPanelHeightDp else 0.dp
        val filteredTrackItems = remember(filteredTracks) { filteredTracks.map { it.item } }
        val preparedRows = rememberPreparedRows(preparing, filteredTracks.size)
        if (preparing && onViewportReady != null) {
            LaunchedEffect(listState, preparedRows, filteredTracks.size) {
                val limit = minOf(12, filteredTracks.size)
                snapshotFlow {
                    preparedRows.intValue >= limit && listState.layoutInfo.totalItemsCount >= limit + 1
                }.first { it }
                onViewportReady()
            }
        }

        BreezeLazyColumn(
            state = listState,
            headerHeight = headerBarHeight,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = activeTopPad, bottom = bottomPad)
        ) {
            if (preparing && preparedRows.intValue < 0) return@BreezeLazyColumn
            item(key = "smart_hero", contentType = "smart_hero") {
                Column(Modifier.fillMaxWidth().onGloballyPositioned { heroRootCoords = it }
                    .padding(horizontal = 20.dp)) {
                    if (!isSearchOpen) {
                        CollectionOverview(
                            title = uiLabel(playlist.title),
                            subtitle = if (playlist.isEmpty) uiLabel(playlist.subtitle) else when (playlist.type) {
                                SmartPlaylistType.ON_REPEAT -> uiText(R.string.ui_your_most_played_tracks)
                                SmartPlaylistType.FORGOTTEN_FAVORITES -> uiText(R.string.ui_favorites_you_haven_t_played_lately)
                                SmartPlaylistType.REDISCOVERY_MIX -> uiText(R.string.ui_a_daily_selection_from_your_library)
                            },
                            label = uiLabel(playlist.badgeLabel), icon = smartPlaylistIcon(playlist.type),
                            accent = mixAccent, count = playlist.tracks.size,
                            duration = playlist.totalDurationMs, detail = playlist.highlightValue,
                            titleModifier = Modifier.onGloballyPositioned { coords ->
                                val root = heroRootCoords
                                if (root != null && root.isAttached && coords.isAttached) {
                                    heroTitleBottomPx = root.localBoundingBoxOf(coords, clipBounds = false).bottom
                                }
                            },
                            onPlay = { shuffle -> onPlayAll(filteredTrackItems, 0, shuffle) },
                            onRemix = if (playlist.type == SmartPlaylistType.REDISCOVERY_MIX) onRemixRediscovery else null
                        ) {
                            SmartPlaylistArtworkMosaic(playlist = playlist, fallbackIconSize = 44.dp)
                        }
                    }
                    if (playlist.tracks.isNotEmpty()) {
                        val sorted = sortOption != TrackSortOption.DATE_ADDED_NEWEST
                        CollectionTools(
                            filteredTrackItems, playlist.tracks.size, searchQuery.isNotBlank(),
                            downloadedIds, activeDownloadTasks, mixAccent,
                            if (sorted) uiLabel(sortOption.shortLabel) else uiText(R.string.ui_mix_order), sorted,
                            onSort = { showSortSheet = true }, download = onDownloadMix
                        )
                    }
                }
            }

            if (filteredTracks.isEmpty()) {
                item(key = "smart_empty_filter", contentType = "smart_empty_filter") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                uiText(R.string.ui_no_tracks_matching_x1, searchQuery)
                            } else {
                                uiText(R.string.ui_no_tracks_available_yet)
                            },
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                uiText(R.string.ui_try_another_title_or_artist_keyword)
                            } else {
                                uiText(R.string.ui_keep_listening_or_restore_hidden_tracks_from_mix_info)
                            },
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = if (preparing) filteredTracks.take(preparedRows.intValue) else filteredTracks,
                    key = { _, entry -> "${playlist.type.name}_${entry.item.id}" },
                    contentType = { _, _ -> "smart_track_row" }
                ) { idx, entry ->
                    val song = entry.item
                    val isCurrent = currentPlayingId == song.id
                    val isLiked = song.id in likedIds
                    val isTopThree = idx < 3 &&
                        playlist.type == SmartPlaylistType.ON_REPEAT &&
                        searchQuery.isBlank() &&
                        sortOption == TrackSortOption.DATE_ADDED_NEWEST

                    CollectionTrackRow(
                        rank = idx + 1,
                        song = song,
                        topRank = isTopThree,
                        isPlayingThisTrack = isCurrent,
                        isAudioPlaying = isCurrent && isAudioPlaying,
                        isLiked = isLiked,
                        isDownloaded = song.id in downloadedIds,
                        downloadTask = activeDownloadTasks[song.id],
                        accent = mixAccent,
                        onPlay = {
                            onPlayAll(filteredTrackItems, idx, false)
                        },
                        onToggleLike = { onToggleLike(song) },
                        onOpenMenu = { onOpenTrackOptions(song) }
                    )
                }
            }
        }

        // Floating edge-to-edge top bar + top-docked search panel (covers transparent status bar with smooth feather)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            val smartOverflowActions = remember(mixAccent) {
                listOf(
                    CollectionTopAction(
                        label = uiText(R.string.ui_save_mix_to_playlists),
                        icon = Icons.Rounded.BookmarkAdd,
                        tint = mixAccent,
                        onClick = { showSaveSnapshotDialog = true }
                    ),
                    CollectionTopAction(
                        label = uiText(R.string.ui_how_this_mix_works),
                        icon = Icons.Rounded.Info,
                        onClick = { showInfoDialog = true }
                    )
                )
            }

            BreezeCollectionTopBar(
                title = uiLabel(playlist.title),
                subtitle = uiText(R.string.ui_x1_tracks, filteredTracks.size),
                accent = mixAccent,
                scrollProgressProvider = { headerScrollProgress },
                includeStatusBarInset = true,
                forceBackdropOpaque = isSearchOpen,
                onBack = {
                    if (isSearchOpen || searchQuery.isNotBlank()) {
                        closeSearch()
                    } else {
                        onClose()
                    }
                },
                primaryAction = CollectionTopAction(
                    label = if (isSearchOpen) uiText(R.string.ui_close_search) else uiText(R.string.ui_filter_tracks),
                    icon = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                    isActive = isSearchOpen,
                    onClick = {
                        if (isSearchOpen) {
                            closeSearch()
                        } else {
                            isSearchOpen = true
                        }
                    }
                ),
                overflowActions = smartOverflowActions
            )

            AnimatedVisibility(
                visible = isSearchOpen,
                enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(130))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            searchPanelHeightDp = with(density) { size.height.toDp() }
                        }
                        .drawBehind {
                            val featherPx = 14.dp.toPx()
                            val solidEnd = (size.height - featherPx).coerceAtLeast(0f) / size.height.coerceAtLeast(1f)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.00f to colors.scaffoldBg.copy(alpha = 0.96f),
                                    solidEnd to colors.scaffoldBg.copy(alpha = 0.90f),
                                    1.00f to Color.Transparent
                                ),
                                size = Size(size.width, size.height)
                            )
                        }
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)
                ) {
                    GlassSearchField(
                        query = searchQuery,
                        hint = uiText(R.string.ui_filter_x1_by_track_or_artist, uiLabel(playlist.title)),
                        modifier = Modifier.focusRequester(searchFocusRequester)
                    ) { searchQuery = it }
                }
            }
        }

        BreezeSortOverlaySheet(
            visible = showSortSheet,
            title = uiText(R.string.ui_sort_mix_tracks),
            options = TrackSortOption.entries,
            currentOption = sortOption,
            defaultOption = TrackSortOption.DATE_ADDED_NEWEST,
            accent = mixAccent,
            optionLabel = { opt ->
                if (opt == TrackSortOption.DATE_ADDED_NEWEST) uiText(R.string.ui_mix_order_default) else uiLabel(opt.label)
            },
            optionSubtitle = { uiLabel(it.subtitle) },
            optionIcon = { it.icon },
            onSelect = { sortOption = it; sortRequest++ },
            onDismiss = { showSortSheet = false },
            bottomPadding = if (hasMiniPlayer) 156.dp else 94.dp
        )
    }

    // Mix Algorithm & Insights Modal
    if (showInfoDialog) {
        SmartAlgorithmDialog(
            playlist = playlist,
            hiddenTracksCount = hiddenTracksCount,
            onDismiss = { showInfoDialog = false },
            onRestoreHidden = {
                showInfoDialog = false
                onRestoreHiddenTracks()
            }
        )
    }

    // Save Snapshot as Permanent Playlist
    if (showSaveSnapshotDialog) {
        val dateStamp = remember {
            SimpleDateFormat("d/M", Locale.getDefault()).format(Date())
        }
        PlaylistNameDialog(
            title = uiText(R.string.ui_save_smart_mix),
            initialName = "${uiLabel(playlist.title)} ($dateStamp)",
            confirmLabel = uiText(R.string.ui_save),
            onDismiss = { showSaveSnapshotDialog = false },
            onConfirm = { chosenName ->
                showSaveSnapshotDialog = false
                onSaveMixSnapshot(chosenName, playlist.songs)
            }
        )
    }
}

@Composable
private fun SmartAlgorithmDialog(
    playlist: SmartPlaylist,
    hiddenTracksCount: Int,
    onDismiss: () -> Unit,
    onRestoreHidden: () -> Unit
) {
    val colors = BreezeTheme.colors
    val mixAccent = playlist.type.accentPrimary

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.borderStrong)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(13.dp),
                        color = mixAccent.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, mixAccent.copy(alpha = 0.28f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = smartPlaylistIcon(playlist.type),
                                contentDescription = null,
                                tint = mixAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiLabel(playlist.title),
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = uiText(R.string.ui_smart_mix_algorithm),
                            color = mixAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.1.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = colors.elevatedSurfaceBg,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Text(
                        text = uiLabel(playlist.type.algorithmDescription),
                        color = colors.textSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                if (hiddenTracksCount > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .clickable(onClick = onRestoreHidden),
                        shape = RoundedCornerShape(13.dp),
                        color = mixAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, mixAccent.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = mixAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = uiText(R.string.ui_restore_hidden_tracks_x1, hiddenTracksCount),
                                color = mixAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(mixAccent)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = uiText(R.string.ui_got_it),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
