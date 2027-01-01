package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.R
import com.dpx.breeze.data.ArtistDirectory
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel

import com.dpx.breeze.ui.components.GlassIconButton

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.dpx.breeze.ui.components.AlbumImage
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.dpx.breeze.data.DownloadTaskState
import com.dpx.breeze.data.MediaItem
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import com.dpx.breeze.ui.components.BreezeCollectionTopBar
import com.dpx.breeze.ui.components.BreezeSortOverlaySheet
import com.dpx.breeze.ui.components.ClearFocusOnImeDismiss
import com.dpx.breeze.ui.components.CollectionTopAction
import com.dpx.breeze.ui.components.TrackSortOption
import com.dpx.breeze.ui.components.dragReorderOnLongPress
import com.dpx.breeze.ui.components.rememberLazyDragReorderState
import com.dpx.breeze.ui.components.sortedByTrackOption
import com.dpx.breeze.ui.theme.BreezeTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val LocalCollectionBusy = staticCompositionLocalOf<() -> Boolean> { { false } }

// A hidden list binds its toolbar, then its cover, then the first screen of
// rows on separate frames. No polling or partial list is used once opened.
@Composable
internal fun rememberPreparedRows(preparing: Boolean, count: Int): IntState {
    val rows = remember { mutableIntStateOf(-1) }
    if (preparing) {
        val busy = LocalCollectionBusy.current
        LaunchedEffect(count, busy) {
            val limit = minOf(12, count)
            while (rows.intValue < limit) {
                while (busy()) delay(80L)
                withFrameNanos { }
                if (busy()) continue
                rows.intValue = if (rows.intValue < 0) 0 else minOf(limit, rows.intValue + 2)
            }
        }
    }
    return rows
}

data class EditorialHeaderAction(
    val icon: ImageVector,
    val contentDescription: String,
    val tint: Color? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Shared 120fps editorial collection page powering:
 * - User Playlist tracks view
 * - Home "Listen Again -> View All" view
 * - Library "Liked Songs" & "Listening History" views
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EditorialTrackCollectionScreen(
    title: String,
    subtitle: String,
    badgeLabel: String,
    badgeIcon: ImageVector,
    accentPrimary: Color,
    accentSecondary: Color,
    tracks: List<MediaItem>,
    likedIds: Set<String>,
    downloadedIds: Set<String> = emptySet(),
    activeDownloadTasks: Map<String, DownloadTaskState> = emptyMap(),
    isLoading: Boolean = false,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    hasMiniPlayer: Boolean,
    emptyTitle: String,
    emptyMessage: String,
    heroArtworkUrl: String? = null,
    artistFollow: (@Composable () -> Unit)? = null,
    artistShelves: (@Composable () -> Unit)? = null,
    defaultSavePlaylistPrefix: String? = null,
    extraHeaderActions: List<EditorialHeaderAction> = emptyList(),
    onBack: () -> Unit,
    onPlayTracks: (orderedTracks: List<MediaItem>, shuffle: Boolean) -> Unit,
    onToggleLike: (MediaItem) -> Unit,
    onOpenTrackOptions: (MediaItem) -> Unit,
    onSaveAsPlaylist: ((name: String, tracks: List<MediaItem>) -> Unit)? = null,
    onDownloadTracks: ((List<MediaItem>) -> Unit)? = null,
    onMoveTrack: ((fromIndex: Int, toIndex: Int) -> Unit)? = null,
    onRemoveTrack: ((MediaItem) -> Unit)? = null,
    revealNewLikes: Boolean = false,
    preparing: Boolean = false,
    warmVisible: (suspend (List<MediaItem>) -> Unit)? = null
) {
    val colors = BreezeTheme.colors
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    // A keyed lazy list otherwise keeps the old track anchored after reordering.
    var sortRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(sortRequest) {
        if (sortRequest > 0) listState.scrollToItem(0)
    }
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedLikedOnly by remember { mutableStateOf(false) }
    var selectedArtistFilter by remember { mutableStateOf<String?>(null) }
    var sortOption by rememberSaveable { mutableStateOf(TrackSortOption.DATE_ADDED_NEWEST) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }

    val resetSearchAndFilters = {
        isSearchOpen = false
        searchQuery = ""
        selectedLikedOnly = false
        selectedArtistFilter = null
        focusManager.clearFocus(force = true)
    }

    if (!preparing) ClearFocusOnImeDismiss()

    val hasPartialLikedSubset = remember(tracks, likedIds, isSearchOpen) {
        if (!isSearchOpen || tracks.isEmpty()) false
        else {
            val likedInCollection = tracks.count { it.id in likedIds }
            likedInCollection in 1 until tracks.size
        }
    }

    val topArtists = remember(tracks, isSearchOpen) {
        if (!isSearchOpen) emptyList() else ArtistDirectory.filterLabels(tracks.asSequence().map { it.artist })
    }

    if (revealNewLikes) {
        val firstId = tracks.firstOrNull()?.id
        var previousSize by remember { mutableIntStateOf(tracks.size) }
        var previousFirst by remember { mutableStateOf(firstId) }
        LaunchedEffect(firstId, tracks.size) {
            if (tracks.size >= previousSize && firstId != previousFirst && !isSearchOpen &&
                sortOption == TrackSortOption.DATE_ADDED_NEWEST) listState.scrollToItem(0)
            previousSize = tracks.size
            previousFirst = firstId
        }
    }
    val sortedTracks = remember(tracks, sortOption) { tracks.sortedByTrackOption(sortOption) { it } }
    val filteredTracks = remember(
        sortedTracks, searchQuery, selectedLikedOnly, selectedArtistFilter,
        if (selectedLikedOnly) likedIds else null
    ) {
        val q = searchQuery.trim()
        if (q.isEmpty() && !selectedLikedOnly && selectedArtistFilter == null) sortedTracks
        else sortedTracks.filter { item ->
            (!selectedLikedOnly || item.id in likedIds) &&
                (selectedArtistFilter == null || item.artist.trim().equals(selectedArtistFilter, true)) &&
                (q.isEmpty() || item.title.contains(q, true) || item.artist.contains(q, true))
        }
    }

    val keyedFilteredTracks = remember(filteredTracks) {
        val seen = HashMap<String, Int>(filteredTracks.size)
        filteredTracks.map { item ->
            val occ = seen[item.id] ?: 0
            seen[item.id] = occ + 1
            val key = if (occ == 0) item.id else "${item.id}#$occ"
            key to item
        }
    }

    if (!preparing) PrepareTrackCovers(listState, filteredTracks) { it.artUri }
    if (!preparing && warmVisible != null) {
        LaunchedEffect(listState, keyedFilteredTracks, downloadedIds) {
            snapshotFlow {
                if (listState.isScrollInProgress) emptyList() else {
                    listState.layoutInfo.visibleItemsInfo.mapNotNull { row ->
                        // The collection hero occupies the first lazy item.
                        keyedFilteredTracks.getOrNull(row.index - 1)
                            ?.takeIf { it.first == row.key && it.second.id !in downloadedIds }?.second
                    }.take(5)
                }
            }.collectLatest { visible ->
                if (visible.isNotEmpty()) {
                    delay(180)
                    warmVisible(visible)
                }
            }
        }
    }

    val hasActiveFilter = searchQuery.isNotBlank() || selectedLikedOnly || selectedArtistFilter != null
    val canReorderTracks = onMoveTrack != null &&
        !hasActiveFilter &&
        sortOption == TrackSortOption.DATE_ADDED_NEWEST &&
        keyedFilteredTracks.size > 1
    var pendingRemoveTrack by remember { mutableStateOf<MediaItem?>(null) }
    val reorderState = rememberLazyDragReorderState(
        listState = listState,
        headerCount = { 1 },
        itemCount = { keyedFilteredTracks.size },
        findIndexByKey = { key -> keyedFilteredTracks.indexOfFirst { it.first == key } },
        onMove = { from, to -> onMoveTrack?.invoke(from, to) }
    )
    var heroRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var heroTitleBottomPx by remember { mutableFloatStateOf(0f) }

    val headerScrollProgress by remember {
        derivedStateOf {
            if (isSearchOpen || listState.firstVisibleItemIndex > 0) 1f
            else {
                val trigger = heroTitleBottomPx
                if (trigger <= 1f) {
                    (listState.firstVisibleItemScrollOffset / 420f).coerceIn(0f, 1f)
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

    val totalDurationMs = remember(tracks) {
        tracks.sumOf { (it.duration ?: 0L).coerceAtLeast(0L) }
    }
    val uniqueArtistsCount = remember(tracks) {
        tracks.asSequence().map { it.artist.trim().lowercase() }.filter { it.isNotEmpty() }.toSet().size
    }

    BackHandler(enabled = !preparing) {
        if (isSearchOpen || hasActiveFilter) {
            resetSearchAndFilters()
        } else {
            onBack()
        }
    }

    val bottomPad = if (hasMiniPlayer) 172.dp else 104.dp

    Box(Modifier.fillMaxSize().background(colors.scaffoldBg)) {
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val headerBarHeight = statusBarTop + 60.dp
        var searchPanelHeightDp by remember { mutableStateOf(0.dp) }
        val activeTopPad = headerBarHeight + if (isSearchOpen && tracks.isNotEmpty()) searchPanelHeightDp else 0.dp

        val preparedRows = rememberPreparedRows(preparing, keyedFilteredTracks.size)

        val activeDragScale = animateFloatAsState(
            targetValue = if (reorderState.draggedKey != null) 1.022f else 1f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 480f),
            label = "playlist_drag_scale"
        )

        BreezeLazyColumn(
            state = listState,
            headerHeight = headerBarHeight,
            modifier = Modifier.fillMaxSize()
                .dragReorderOnLongPress(reorderState, enabled = canReorderTracks),
            contentPadding = PaddingValues(top = activeTopPad, bottom = bottomPad)
        ) {
            if (preparing && preparedRows.intValue < 0) return@BreezeLazyColumn
            item(key = "collection_hero", contentType = "collection_hero") {
                Column(Modifier.fillMaxWidth().onGloballyPositioned { heroRootCoords = it }
                    .padding(horizontal = 20.dp)) {
                    if (!isSearchOpen) {
                        CollectionOverview(
                            title = title, subtitle = subtitle, label = badgeLabel,
                            icon = badgeIcon, accent = accentPrimary,
                            count = tracks.size, duration = totalDurationMs,
                            follow = artistFollow,
                            detail = if (artistFollow != null) "" else when (uniqueArtistsCount) {
                                0 -> ""
                                1 -> uiText(R.string.ui_1_artist)
                                else -> uiText(R.string.ui_x1_artists, uniqueArtistsCount)
                            },
                            titleModifier = Modifier.onGloballyPositioned { coords ->
                                val root = heroRootCoords
                                if (root != null && root.isAttached && coords.isAttached) {
                                    heroTitleBottomPx = root.localBoundingBoxOf(coords, clipBounds = false).bottom
                                }
                            },
                            onPlay = { shuffle -> onPlayTracks(filteredTracks, shuffle) }
                        ) {
                            if (!heroArtworkUrl.isNullOrBlank()) {
                                AlbumImage(
                                    model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(heroArtworkUrl, 420),
                                    contentDescription = title, contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                CollectionCoverMosaic(tracks, accentPrimary, accentSecondary, badgeIcon, title)
                            }
                        }
                    }
                    if (artistShelves != null && !isSearchOpen) artistShelves()
                    if (tracks.isNotEmpty()) {
                        CollectionTools(
                            filteredTracks, tracks.size, hasActiveFilter, downloadedIds,
                            activeDownloadTasks, accentPrimary,
                            if (artistShelves != null && sortOption == TrackSortOption.DATE_ADDED_NEWEST) uiText(R.string.ui_top_songs)
                            else uiLabel(sortOption.shortLabel),
                            sortOption != TrackSortOption.DATE_ADDED_NEWEST,
                            onSort = { showSortSheet = true }, download = onDownloadTracks
                        )
                    }
                }
            }

                if (filteredTracks.isEmpty()) {
                    item(key = "collection_empty", contentType = "collection_empty") {
                        if (isLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 56.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = accentPrimary,
                                    strokeWidth = 2.6.dp,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 38.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (hasActiveFilter) {
                                Surface(
                                    modifier = Modifier.size(52.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = accentPrimary.copy(alpha = if (colors.isDark) 0.16f else 0.10f),
                                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.28f))
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.SearchOff,
                                            contentDescription = null,
                                            tint = accentPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> uiText(R.string.ui_no_matches_for_x1, searchQuery)
                                    hasActiveFilter -> uiText(R.string.ui_no_matching_tracks)
                                    else -> emptyTitle
                                },
                                color = colors.textPrimary,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (hasActiveFilter) {
                                    uiText(R.string.ui_try_another_title_or_artist_or_reset_active_filters)
                                } else {
                                    emptyMessage
                                },
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                            if (hasActiveFilter) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            searchQuery = ""
                                            selectedLikedOnly = false
                                            selectedArtistFilter = null
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = accentPrimary.copy(alpha = if (colors.isDark) 0.18f else 0.12f),
                                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.36f))
                                ) {
                                    Text(
                                        text = uiText(R.string.ui_reset_filters),
                                        color = accentPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = if (preparing) keyedFilteredTracks.subList(
                            0, minOf(preparedRows.intValue, keyedFilteredTracks.size)
                        ) else keyedFilteredTracks,
                        key = { _, entry -> entry.first },
                        contentType = { _, _ -> "editorial_track_row" }
                    ) { idx, entry ->
                        val song = entry.second
                        val isCurrent = currentPlayingId == song.id
                        val isLiked = song.id in likedIds
                        val isDownloaded = song.id in downloadedIds
                        val dlTask = activeDownloadTasks[song.id]
                        val isDragged = reorderState.draggedKey == entry.first
                        val dragContainerModifier = if (!canReorderTracks || !reorderState.isDragging) Modifier else Modifier
                            .zIndex(if (isDragged) 2f else 0f)
                            .then(
                                if (!isDragged) {
                                    Modifier.animateItemPlacement(
                                        spring(dampingRatio = 0.86f, stiffness = 420f)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .graphicsLayer {
                                translationY = if (isDragged) reorderState.dragDeltaY else 0f
                                val s = if (isDragged) activeDragScale.value else 1f
                                scaleX = s
                                scaleY = s
                            }

                        val rowCardContent: @Composable (Modifier) -> Unit = { swipeMod ->
                            CollectionTrackRow(
                                modifier = swipeMod,
                                rank = idx + 1,
                                song = song,
                                isPlayingThisTrack = isCurrent,
                                isAudioPlaying = isCurrent && isAudioPlaying,
                                isLiked = isLiked,
                                isDownloaded = isDownloaded,
                                isDragged = isDragged,
                                allowLongPressMenu = !canReorderTracks,
                                downloadTask = dlTask,
                                accent = accentPrimary,
                                onPlay = {
                                    if (!reorderState.isDragging) {
                                        val rotated = filteredTracks.subList(idx, filteredTracks.size) +
                                            filteredTracks.subList(0, idx)
                                        onPlayTracks(rotated, false)
                                    }
                                },
                                onToggleLike = { onToggleLike(song) },
                                onOpenMenu = { onOpenTrackOptions(song) }
                            )
                        }

                        if (onRemoveTrack != null) {
                            SwipeLeftRemoveTrackContainer(
                                modifier = dragContainerModifier,
                                itemKey = entry.first,
                                isReorderingProvider = { reorderState.isDragging },
                                onRequestRemove = { pendingRemoveTrack = song },
                                content = rowCardContent
                            )
                        } else {
                            rowCardContent(dragContainerModifier)
                        }
                    }
                }
            }

        // Floating edge-to-edge top bar + docked search panel (covers transparent status bar with smooth feather)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            val topOverflowActions = remember(onSaveAsPlaylist, tracks.size, extraHeaderActions, showSaveDialog, accentPrimary) {
                buildList {
                    if (onSaveAsPlaylist != null && tracks.isNotEmpty()) {
                        add(
                            CollectionTopAction(
                                label = uiText(R.string.ui_save_as_playlist),
                                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                tint = accentPrimary,
                                isActive = showSaveDialog,
                                onClick = { showSaveDialog = true }
                            )
                        )
                    }
                    extraHeaderActions.forEach { extra ->
                        add(
                            CollectionTopAction(
                                label = extra.contentDescription,
                                icon = extra.icon,
                                tint = extra.tint,
                                destructive = extra.destructive,
                                onClick = extra.onClick
                            )
                        )
                    }
                }
            }

            BreezeCollectionTopBar(
                title = title,
                subtitle = if (hasActiveFilter) {
                    uiText(R.string.ui_x1_of_x2_tracks, filteredTracks.size, tracks.size)
                } else {
                    "${tracks.size} ${if (tracks.size == 1) "track" else "tracks"}"
                },
                accent = accentPrimary,
                scrollProgressProvider = { headerScrollProgress },
                includeStatusBarInset = true,
                forceBackdropOpaque = isSearchOpen,
                onBack = {
                    if (isSearchOpen || hasActiveFilter) {
                        resetSearchAndFilters()
                    } else {
                        onBack()
                    }
                },
                primaryAction = if (tracks.isNotEmpty()) {
                    CollectionTopAction(
                        label = if (isSearchOpen) uiText(R.string.ui_close_search) else uiText(R.string.ui_filter_tracks),
                        icon = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                        isActive = isSearchOpen,
                        onClick = {
                            if (isSearchOpen) {
                                resetSearchAndFilters()
                            } else {
                                isSearchOpen = true
                            }
                        }
                    )
                } else null,
                overflowActions = topOverflowActions
            )

            AnimatedVisibility(
                visible = isSearchOpen && tracks.isNotEmpty(),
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
                        .padding(bottom = 8.dp)
                ) {
                    CollectionSearchHeaderPanel(
                        collectionTitle = title,
                        searchQuery = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onClearQuery = { searchQuery = "" },
                        focusRequester = searchFocusRequester,
                        onImeSearch = { focusManager.clearFocus(force = true) },
                        filteredCount = filteredTracks.size,
                        totalCount = tracks.size,
                        showLikedChip = hasPartialLikedSubset,
                        selectedLikedOnly = selectedLikedOnly,
                        onToggleLikedOnly = { selectedLikedOnly = !selectedLikedOnly },
                        topArtists = topArtists,
                        selectedArtist = selectedArtistFilter,
                        onSelectArtist = { artist ->
                            selectedArtistFilter = if (selectedArtistFilter == artist) null else artist
                        },
                        onResetAllFilters = {
                            searchQuery = ""
                            selectedLikedOnly = false
                            selectedArtistFilter = null
                        },
                        onPlayFiltered = if (filteredTracks.isNotEmpty()) {
                            { onPlayTracks(filteredTracks, false) }
                        } else null,
                        accentPrimary = accentPrimary
                    )
                }
            }
        }

        BreezeSortOverlaySheet(
            visible = showSortSheet,
            title = uiText(R.string.ui_sort_songs),
            options = TrackSortOption.entries,
            currentOption = sortOption,
            defaultOption = TrackSortOption.DATE_ADDED_NEWEST,
            accent = accentPrimary,
            optionLabel = { uiLabel(it.label) },
            optionSubtitle = { uiLabel(it.subtitle) },
            optionIcon = { it.icon },
            onSelect = { sortOption = it; sortRequest++ },
            onDismiss = { showSortSheet = false },
            bottomPadding = if (hasMiniPlayer) 156.dp else 94.dp
        )
    }

    if (showSaveDialog && onSaveAsPlaylist != null) {
        val dateStamp = remember {
            SimpleDateFormat("d/M", Locale.getDefault()).format(Date())
        }
        val prefix = defaultSavePlaylistPrefix ?: title
        PlaylistNameDialog(
            title = uiText(R.string.ui_save_as_playlist),
            initialName = "$prefix ($dateStamp)",
            confirmLabel = uiText(R.string.ui_create_playlist_alt),
            onDismiss = { showSaveDialog = false },
            onConfirm = { chosenName ->
                showSaveDialog = false
                onSaveAsPlaylist(chosenName, filteredTracks)
            }
        )
    }

    pendingRemoveTrack?.let { trackToRemove ->
        RemoveTrackConfirmDialog(
            trackTitle = trackToRemove.title,
            playlistName = title,
            onDismiss = { pendingRemoveTrack = null },
            onConfirm = {
                pendingRemoveTrack = null
                onRemoveTrack?.invoke(trackToRemove)
            }
        )
    }
}

@Composable
private fun SwipeLeftRemoveTrackContainer(
    modifier: Modifier = Modifier,
    itemKey: Any,
    isReorderingProvider: () -> Boolean,
    onRequestRemove: () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // Most rows only scroll vertically. Allocate the swipe animation and
    // translation layer once a horizontal remove gesture wins touch slop.
    val slide = remember(itemKey) {
        mutableStateOf<Animatable<Float, androidx.compose.animation.core.AnimationVector1D>?>(null)
    }
    val maxRevealPx = remember(density) { with(density) { 126.dp.toPx() } }
    val triggerPx = remember(density) { with(density) { 78.dp.toPx() } }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(itemKey) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (isReorderingProvider()) return@awaitEachGesture
                    val touchSlop = viewConfiguration.touchSlop
                    var drag: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed || change.isConsumed || isReorderingProvider()) break
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        val absDx = kotlin.math.abs(dx)
                        val absDy = kotlin.math.abs(dy)
                        if (absDy > touchSlop * 0.72f || (absDy > 6f && absDy >= absDx * 0.72f)) {
                            break
                        }
                        if (dx < -touchSlop * 1.15f && absDx > absDy * 1.65f) {
                            change.consume()
                            drag = change
                            break
                        }
                    }
                    if (drag != null && !isReorderingProvider()) {
                        val offsetX = slide.value ?: Animatable(0f).also { slide.value = it }
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        velocityTracker.addPosition(drag.uptimeMillis, drag.position)
                        val completed = horizontalDrag(drag.id) { change ->
                            val dx = change.positionChange().x
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            if (dx != 0f) {
                                change.consume()
                                val next = (offsetX.value + dx).coerceIn(-maxRevealPx, 0f)
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    offsetX.snapTo(next)
                                }
                            }
                        }
                        val vx = if (completed) velocityTracker.calculateVelocity().x else 0f
                        val shouldTrigger = completed &&
                            (offsetX.value <= -triggerPx || (vx < -680f && offsetX.value <= -triggerPx * 0.42f))
                        if (shouldTrigger) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRequestRemove()
                        }
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f)
                            )
                        }
                    }
                }
            }
    ) {
        val offsetX = slide.value
        if (offsetX != null && offsetX.value < -1f) {
            val revealFraction = (-offsetX.value / triggerPx).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFFDC2626).copy(alpha = 0.85f + 0.15f * revealFraction))
                    .padding(end = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer {
                        val s = 0.86f + 0.14f * revealFraction
                        scaleX = s
                        scaleY = s
                        alpha = (revealFraction * 1.15f).coerceIn(0f, 1f)
                    }
                ) {
                    Text(
                        text = uiText(R.string.ui_remove),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        content(
            if (offsetX == null) Modifier else Modifier.graphicsLayer {
                translationX = offsetX.value
            }
        )
    }
}

@Composable
private fun RemoveTrackConfirmDialog(
    trackTitle: String,
    playlistName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = BreezeTheme.colors
    val dangerRed = Color(0xFFEF4444)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.borderStrong)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = uiText(R.string.ui_remove_from_playlist),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = uiText(R.string.ui_x1_will_be_removed_from_x2, trackTitle, playlistName),
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable(onClick = onDismiss),
                        shape = RoundedCornerShape(13.dp),
                        color = colors.elevatedSurfaceBg,
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = uiText(R.string.ui_cancel),
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable(onClick = onConfirm),
                        shape = RoundedCornerShape(13.dp),
                        color = dangerRed
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = uiText(R.string.ui_remove),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionSearchHeaderPanel(
    collectionTitle: String,
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    focusRequester: FocusRequester,
    onImeSearch: () -> Unit,
    filteredCount: Int,
    totalCount: Int,
    showLikedChip: Boolean,
    selectedLikedOnly: Boolean,
    onToggleLikedOnly: () -> Unit,
    topArtists: List<String>,
    selectedArtist: String?,
    onSelectArtist: (String) -> Unit,
    onResetAllFilters: () -> Unit,
    onPlayFiltered: (() -> Unit)?,
    accentPrimary: Color
) {
    val colors = BreezeTheme.colors
    val hasActiveFilter = searchQuery.isNotBlank() || selectedLikedOnly || selectedArtist != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 10.dp)
    ) {
        var focused by remember { mutableStateOf(false) }
        SearchGlass(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            focused = focused
        ) { reflections ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .then(reflections)
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = accentPrimary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = uiText(R.string.ui_search_songs_or_artists_in_x1, collectionTitle),
                            color = colors.textTertiary,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(accentPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onImeSearch() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused }
                            .focusRequester(focusRequester)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentPrimary.copy(alpha = if (colors.isDark) 0.16f else 0.10f)
                ) {
                    Text(
                        text = if (hasActiveFilter) "$filteredCount/$totalCount" else "$totalCount",
                        color = accentPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                if (searchQuery.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    GlassIconButton(
                        onClick = onClearQuery,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = uiText(R.string.ui_clear_search),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (showLikedChip || topArtists.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "chip_all") {
                    CollectionFilterChip(
                        label = uiText(R.string.ui_all),
                        selected = !selectedLikedOnly && selectedArtist == null && searchQuery.isBlank(),
                        accent = accentPrimary,
                        onClick = onResetAllFilters
                    )
                }
                if (showLikedChip) {
                    item(key = "chip_liked") {
                        CollectionFilterChip(
                            label = uiText(R.string.ui_liked),
                            selected = selectedLikedOnly,
                            leadingIcon = if (selectedLikedOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            accent = accentPrimary,
                            onClick = onToggleLikedOnly
                        )
                    }
                }
                items(
                    items = topArtists,
                    key = { artist -> "chip_artist_${artist.lowercase()}" }
                ) { artist ->
                    CollectionFilterChip(
                        label = artist,
                        selected = selectedArtist == artist,
                        accent = accentPrimary,
                        onClick = { onSelectArtist(artist) }
                    )
                }
            }
        }

        if (hasActiveFilter && onPlayFiltered != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = uiText(R.string.ui_reset_filters_alt),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onResetAllFilters)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )

                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .clickable(onClick = onPlayFiltered),
                    shape = RoundedCornerShape(11.dp),
                    color = accentPrimary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = uiText(R.string.ui_play_results),
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    ArtistPill(label, selected, compact = true, accent = accent, leadingIcon = leadingIcon, onClick = onClick)
}

@Composable
private fun CollectionCoverMosaic(
    tracks: List<MediaItem>,
    accentPrimary: Color,
    accentSecondary: Color,
    fallbackIcon: ImageVector,
    contentDescription: String
) {
    val thumbs = remember(tracks) {
        tracks.asSequence().mapNotNull { it.artUri?.takeIf(String::isNotBlank) }.distinct().take(4).toList()
    }
    val gradient = remember(accentPrimary, accentSecondary) {
        Brush.linearGradient(listOf(accentPrimary, accentSecondary))
    }

    when {
        thumbs.isEmpty() -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(56.dp)
            )
        }

        thumbs.size < 4 -> AlbumImage(
            model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(thumbs.first(), sizePx = 420),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        else -> Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.weight(1f)) {
                AlbumImage(
                    model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(thumbs[0], sizePx = 220),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                AlbumImage(
                    model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(thumbs[1], sizePx = 220),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Row(modifier = Modifier.weight(1f)) {
                AlbumImage(
                    model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(thumbs[2], sizePx = 220),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                AlbumImage(
                    model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(thumbs[3], sizePx = 220),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
    }
}

// Both lists have one header. Its offset makes the last visible list index
// the next track index. Decode from local cache only, one cover per frame.
@Composable
internal fun <T> PrepareTrackCovers(
    state: androidx.compose.foundation.lazy.LazyListState,
    tracks: List<T>,
    artwork: (T) -> String?
) {
    if (BreezeTheme.batterySaver || tracks.size <= 8) return
    val context = LocalContext.current
    val busy = LocalCollectionBusy.current
    LaunchedEffect(state, tracks, context, busy, artwork) {
        snapshotFlow {
            if (state.isScrollInProgress) null
            else state.layoutInfo.visibleItemsInfo.lastOrNull()?.index
        }.collectLatest { next ->
            if (next == null || next >= tracks.size) return@collectLatest
            delay(380L)
            for (i in next until minOf(next + 8, tracks.size)) {
                val uri = artwork(tracks[i])?.takeIf { it.isNotBlank() } ?: continue
                while (busy()) delay(80L)
                context.imageLoader.execute(ImageRequest.Builder(context)
                    .data(uri).size(160, 160).scale(coil.size.Scale.FILL).crossfade(false)
                    .networkCachePolicy(CachePolicy.DISABLED).build())
                withFrameNanos { }
            }
        }
    }
}
