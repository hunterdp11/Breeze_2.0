package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.TabPass

import com.dpx.breeze.ui.components.BreezeLazyGrid
import com.dpx.breeze.ui.components.rememberArtworkMotion
import com.dpx.breeze.ui.components.ArtworkMotion
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel

import com.dpx.breeze.ui.components.GlassIconButton
import com.dpx.breeze.ui.components.rememberControlGlass

import kotlinx.coroutines.flow.collectLatest
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewHeadline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.R
import com.dpx.breeze.data.DownloadStatus
import com.dpx.breeze.data.UserPlaylist
import com.dpx.breeze.ui.components.BreezeDetailStack
import com.dpx.breeze.ui.components.BreezeSortOverlaySheet
import com.dpx.breeze.ui.components.ClearFocusOnImeDismiss
import com.dpx.breeze.ui.components.PlaylistArtworkMosaic
import com.dpx.breeze.ui.components.PlaylistSortOption
import com.dpx.breeze.data.SmartPlaylist
import com.dpx.breeze.ui.components.MinimalAudioBars
import com.dpx.breeze.ui.components.formatSmartDuration
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.components.smartPlaylistIcon
import com.dpx.breeze.ui.components.TrackMenuContext
import com.dpx.breeze.ui.components.sortedByOption
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.ui.components.GlassActionPill

@Composable
internal fun PlaylistsScreen(
    startupPass: androidx.compose.runtime.State<TabPass>?,
    likedIds: Set<String>,
    tabReady: () -> Boolean,
    awaitIdle: suspend () -> Unit,
    viewModel: MainViewModel,
    onTrackLongClick: (com.dpx.breeze.data.MediaItem, TrackMenuContext) -> Unit = { _, _ -> },
    onOpenPlaylistOptions: (UserPlaylist) -> Unit = {},
    onSharePlaylist: (UserPlaylist) -> Unit = {}
) {
    val rawPlaylists by viewModel.playlists.collectAsState()
    val smartPlaylists by viewModel.smartPlaylists.collectAsState()
    var showMerge by remember { mutableStateOf(false) }
    if (showMerge) PlaylistMergeSheet(viewModel) { showMerge = false }
    val downloadedIds by viewModel.downloadedIds.collectAsState()
    val activeDownloadTasks by viewModel.activeDownloadTasks.collectAsState()
    val currentMedia by viewModel.currentMediaItem.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val isGridView by viewModel.playlistGridView.collectAsState()
    var sortOption by rememberSaveable { mutableStateOf(PlaylistSortOption.DATE_NEWEST) }
    val gridState = rememberLazyGridState()
    // A keyed lazy list otherwise keeps the old track anchored after reordering.
    var sortRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(sortRequest) {
        if (sortRequest > 0) gridState.scrollToItem(0)
    }
    var showSortSheet by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    var deleteTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    val playlistMotion = rememberArtworkMotion()
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showCollaborate by remember { mutableStateOf(false) }
    var manageId by remember { mutableStateOf<String?>(null) }
    val manageTarget = rawPlaylists.firstOrNull { it.id == manageId }
    LaunchedEffect(manageId, manageTarget != null) {
        if (manageTarget == null) manageId = null
    }

    val sorted = remember(rawPlaylists, sortOption) { rawPlaylists.sortedByOption(sortOption) }
    val ready by rememberUpdatedState(tabReady)
    val waitUntilIdle by rememberUpdatedState(awaitIdle)
    val batterySaver = BreezeTheme.batterySaver
    var preparedId by remember { mutableStateOf<String?>(null) }
    val selectedPlaylist = selectedPlaylistId?.let { id -> rawPlaylists.firstOrNull { it.id == id } }
    var cachedPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    if (cachedPlaylist?.collaboration != null && rawPlaylists.none { it.id == cachedPlaylist?.id }) {
        SideEffect {
            if (selectedPlaylistId == cachedPlaylist?.id) selectedPlaylistId = null
            cachedPlaylist = null
        }
    }
    if (selectedPlaylist != null) SideEffect {
        cachedPlaylist = selectedPlaylist
        preparedId = null
    }

    // Keep one detail viewport ready. Read grid geometry only after the fling
    // settles, so moving the grid doesn't recompose the whole screen.
    val canPrepare = !batterySaver && cachedPlaylist == null && selectedPlaylist == null &&
        searchQuery.isBlank() && !showCreateDialog && !showSortSheet && !showMerge
    LaunchedEffect(canPrepare, sorted, isGridView) {
        if (!canPrepare) return@LaunchedEffect
        snapshotFlow { ready() && !gridState.isScrollInProgress }.collectLatest { settled ->
            if (settled) {
                waitUntilIdle()
                val visible = gridState.layoutInfo.visibleItemsInfo.mapNotNull { row ->
                    val key = row.key as? String ?: return@mapNotNull null
                    if (!key.startsWith("collection_")) return@mapNotNull null
                    val id = key.removePrefix("collection_")
                    sorted.firstOrNull { it.id == id }
                }
                val options = visible.ifEmpty { sorted.take(if (isGridView) 2 else 1) }
                preparedId = options.maxByOrNull { it.songs.size.coerceAtMost(8) }?.id
            }
        }
    }
    val prepared = if (canPrepare) preparedId?.let { id -> sorted.firstOrNull { it.id == id } } else null

    LaunchedEffect(selectedPlaylist?.songs) {
        selectedPlaylist?.let {
            waitUntilIdle()
            viewModel.prepareQueueMetadata(it.songs)
        }
    }

    BreezeDetailStack(
        artwork = playlistMotion,
        showDetail = selectedPlaylist != null,
        prepareDetail = prepared != null,
        onSwipeBack = { selectedPlaylistId = null },
        detailContent = {
            // Keep the outgoing playlist intact through the entire back gesture.
            DisposableEffect(Unit) { onDispose { cachedPlaylist = null } }
            (selectedPlaylist ?: cachedPlaylist ?: prepared)?.let { activePl ->
                EditorialTrackCollectionScreen(
                    title = activePl.name,
                    preparing = prepared != null,
                    subtitle = activePl.collaboration?.let {
                        if (it.members.size == 1) uiText(R.string.ui_invite_friends_from_the_playlist_menu)
                        else it.members.size.toString() + (" " + uiText(R.string.ui_members_alt))
                    }.orEmpty(),
                    badgeLabel = if (activePl.collaboration != null) uiText(R.string.ui_collaborative) else uiText(R.string.ui_your_playlist),
                    badgeIcon = if (activePl.collaboration != null) Icons.Rounded.Group else Icons.Rounded.LibraryMusic,
                    accentPrimary = palette.primary,
                    accentSecondary = palette.secondary,
                    tracks = activePl.songs,
                    warmVisible = if (selectedPlaylist != null) viewModel::warmVisibleTracks else null,
                    likedIds = likedIds,
                    downloadedIds = downloadedIds,
                    activeDownloadTasks = activeDownloadTasks,
                    currentPlayingId = currentMedia?.id,
                    isAudioPlaying = prepared == null && isPlaying,
                    hasMiniPlayer = currentMedia != null,
                    emptyTitle = uiText(R.string.ui_this_playlist_is_empty),
                    emptyMessage = uiText(R.string.ui_tap_add_to_playlist_inside_search_home_or_the_player_to_buil),
                    extraHeaderActions = if (activePl.collaboration != null) listOf(
                        EditorialHeaderAction(
                            icon = Icons.Rounded.Group,
                            contentDescription = uiText(R.string.ui_manage_collaboration),
                            onClick = { manageId = activePl.id }
                        )
                    ) else listOf(
                        EditorialHeaderAction(
                            icon = Icons.Rounded.Share,
                            contentDescription = uiText(R.string.ui_share_playlist_alt),
                            onClick = { onSharePlaylist(activePl) }
                        ),
                        EditorialHeaderAction(
                            icon = Icons.Rounded.Edit,
                            contentDescription = uiText(R.string.ui_rename_playlist_alt),
                            onClick = { renameTarget = activePl }
                        ),
                        EditorialHeaderAction(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = uiText(R.string.ui_delete_playlist_alt_2),
                            destructive = true,
                            onClick = { deleteTarget = activePl }
                        )
                    ),
                    onBack = { selectedPlaylistId = null },
                    onPlayTracks = { ordered, shuffle ->
                        viewModel.playSmartPlaylist(ordered, startIndex = 0, shuffle = shuffle)
                    },
                    onToggleLike = { viewModel.toggleLike(it) },
                    onDownloadTracks = { songs ->
                        viewModel.downloadCollection(activePl.name, songs)
                    },
                    onOpenTrackOptions = { track ->
                        onTrackLongClick(track, TrackMenuContext.PLAYLIST(activePl.id, activePl.name))
                    },
                    onMoveTrack = { fromIndex, toIndex ->
                        viewModel.moveSongInPlaylist(activePl.id, fromIndex, toIndex)
                    },
                    onRemoveTrack = { song ->
                        viewModel.removeConfirmedPlaylistSong(activePl.id, song.id)
                    }
                )
            }
        },
        baseContent = {
            val visible = remember(sorted, searchQuery) {
                val query = searchQuery.trim()
                if (query.isEmpty()) sorted else sorted.filter { it.name.contains(query, ignoreCase = true) }
            }
            val total = remember(rawPlaylists) { rawPlaylists.sumOf { it.songs.size } }
            val downloadingIds by remember {
                derivedStateOf {
                    activeDownloadTasks.filterValues {
                        it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
                    }.keys
                }
            }
            val focus = LocalFocusManager.current
            val bottomPad = if (currentMedia != null) 168.dp else 96.dp
            Box(Modifier.fillMaxSize().background(colors.scaffoldBg)) {
                BreezeLazyGrid(
                    state = gridState,
                    underStatusBar = true,
                    columns = if (isGridView) GridCells.Adaptive(132.dp) else GridCells.Fixed(1),
                    modifier = Modifier.fillMaxSize().imePadding(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = bottomPad),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "library_header", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(uiText(R.string.ui_playlists), color = colors.textPrimary, fontSize = 34.sp,
                                        fontWeight = FontWeight.Bold, letterSpacing = (-1.1).sp)
                                    val count = rawPlaylists.size
                                    val summary = if (count == 1) uiText(R.string.ui_1_playlist) else uiText(R.string.ui_x1_playlists, count)
                                    Text("$summary  \u00b7  " + trackCount(total), color = colors.textSecondary,
                                        fontSize = 14.sp, modifier = Modifier.padding(top = 3.dp))
                                }
                                CollaborationButton {
                                    focus.clearFocus()
                                    showCollaborate = true
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(top = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                GlassActionPill(uiText(R.string.ui_create), Icons.Rounded.Add, Modifier.weight(1f), primary = true) {
                                    focus.clearFocus()
                                    showCreateDialog = true
                                }
                                GlassActionPill(uiText(R.string.ui_import), Icons.Rounded.Download, Modifier.weight(1f)) {
                                    focus.clearFocus()
                                    viewModel.openImportPlaylist()
                                }
                                GlassActionPill(uiText(R.string.merge_action), Icons.Rounded.Merge, Modifier.weight(1f)) {
                                    focus.clearFocus()
                                    showMerge = true
                                }
                            }
                            if (rawPlaylists.isNotEmpty() || searchQuery.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                GlassSearchField(searchQuery, uiText(R.string.ui_search_playlists)) { searchQuery = it }
                            }
                        }
                    }
                    val pass = startupPass?.value ?: TabPass.COMPLETE
                    if (pass < TabPass.FEATURE) return@BreezeLazyGrid
                    if (smartPlaylists.isNotEmpty() && searchQuery.isBlank()) {
                        item(key = "smart_mixes", span = { GridItemSpan(maxLineSpan) }) {
                            Column(Modifier.padding(top = 24.dp, bottom = 6.dp)) {
                                PlaylistSectionTitle(uiText(R.string.ui_smart_playlists_alt))
                                LazyRow(
                                    Modifier.padding(top = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(smartPlaylists, key = { it.type.name }) { mix ->
                                        val active = remember(mix.tracks, currentMedia?.id) {
                                            mix.tracks.any { it.item.id == currentMedia?.id }
                                        }
                                        SmartMixCard(
                                            mix, active, isPlaying,
                                            onOpen = { viewModel.openSmartPlaylist(mix.type) },
                                            onPlay = { viewModel.playSmartPlaylist(mix.songs) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (pass < TabPass.CONTROLS) return@BreezeLazyGrid
                    item(key = "collection_tools", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlaylistSectionTitle(if (searchQuery.isBlank()) uiText(R.string.ui_yours) else uiText(R.string.ui_results), Modifier.weight(1f))
                            if (rawPlaylists.size > 1) {
                                Row(
                                    Modifier.clip(CircleShape).clickable {
                                        focus.clearFocus()
                                        showSortSheet = true
                                    }.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.SwapVert, uiText(R.string.ui_sort_playlists), Modifier.size(18.dp), tint = colors.textSecondary)
                                    Spacer(Modifier.width(4.dp))
                                    Text(uiLabel(sortOption.shortLabel), fontSize = 13.sp, color = colors.textSecondary)
                                }
                            }
                            if (rawPlaylists.isNotEmpty()) {
                                GlassIconButton(onClick = { viewModel.setPlaylistGridView(!isGridView) }) {
                                    Icon(
                                        if (isGridView) Icons.Rounded.ViewHeadline else Icons.Rounded.GridView,
                                        if (isGridView) uiText(R.string.ui_switch_to_list) else uiText(R.string.ui_switch_to_grid),
                                        tint = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                    if (pass < TabPass.COMPLETE) return@BreezeLazyGrid
                    if (visible.isEmpty()) {
                        item(key = "empty_collection", span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val searching = searchQuery.isNotBlank()
                                Icon(
                                    if (searching) Icons.Rounded.Search else Icons.Rounded.LibraryMusic,
                                    null, Modifier.size(36.dp), tint = colors.textSecondary
                                )
                                Text(
                                    if (searching) uiText(R.string.ui_no_matching_playlists) else uiText(R.string.ui_no_playlists_yet),
                                    color = colors.textPrimary, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 12.dp)
                                )
                                TextButton(onClick = {
                                    focus.clearFocus()
                                    if (searching) searchQuery = "" else showCreateDialog = true
                                }) {
                                    Text(if (searching) uiText(R.string.ui_clear_search) else uiText(R.string.ui_create_your_first_playlist), color = BreezeTheme.accentText)
                                }
                            }
                        }
                    }
                    items(visible, key = { "collection_" + it.id }, contentType = { "playlist" }) { playlist ->
                        val offline = remember(playlist.songs, downloadedIds) {
                            playlist.songs.count { it.id in downloadedIds }
                        }
                        val downloading = remember(playlist.songs, downloadingIds) {
                            downloadingIds.isNotEmpty() && playlist.songs.any { it.id in downloadingIds }
                        }
                        PlaylistEntry(
                            playlist, isGridView, offline, downloading, playlistMotion,
                            onOpen = {
                                focus.clearFocus()
                                selectedPlaylistId = playlist.id
                            },
                            onPlay = { playlist.songs.firstOrNull()?.let { viewModel.playMedia(it, playlist.songs) } },
                            onOptions = {
                                if (playlist.collaboration == null) onOpenPlaylistOptions(playlist)
                                else manageId = playlist.id
                            }
                        )
                    }
                }

                BreezeSortOverlaySheet(
                    visible = showSortSheet,
                    title = uiText(R.string.ui_sort_playlists_alt),
                    options = PlaylistSortOption.entries,
                    currentOption = sortOption,
                    defaultOption = PlaylistSortOption.DATE_NEWEST,
                    accent = palette.primary,
                    optionLabel = { uiLabel(it.label) },
                    optionSubtitle = { uiLabel(it.subtitle) },
                    optionIcon = { it.icon },
                    onSelect = { sortOption = it; sortRequest++ },
                    onDismiss = { showSortSheet = false },
                    bottomPadding = if (currentMedia != null) 156.dp else 94.dp
                )
            }
        }
    )

    if (showCollaborate || manageTarget != null) {
        CollaborationDialog(viewModel, manageTarget,
            onOpen = { id ->
                searchQuery = ""
                selectedPlaylistId = id
                showCollaborate = false
                manageId = null
            },
            dismiss = { showCollaborate = false; manageId = null })
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = uiText(R.string.ui_create_playlist_alt),
            initialName = "",
            confirmLabel = uiText(R.string.ui_create),
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = uiText(R.string.ui_rename_playlist),
            initialName = target.name,
            confirmLabel = uiText(R.string.ui_save),
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                viewModel.renamePlaylist(target.id, name)
                renameTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        DeletePlaylistDialog(
            playlistName = target.name,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                viewModel.deletePlaylist(target.id)
                if (selectedPlaylistId == target.id) selectedPlaylistId = null
                deleteTarget = null
            }
        )
    }
}

internal fun trackCount(count: Int) = if (count == 1) uiText(R.string.ui_1_track) else uiText(R.string.ui_x1_tracks, count)

@Composable
private fun PlaylistSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title, modifier = modifier, color = BreezeTheme.colors.textPrimary,
        fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp
    )
}

@Composable
internal fun GlassSearchField(
    query: String,
    hint: String,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    onChange: (String) -> Unit
) {
    val colors = BreezeTheme.colors
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    ClearFocusOnImeDismiss()
    BackHandler(enabled = focused) { focus.clearFocus() }
    BasicTextField(
        value = query, onValueChange = onChange, singleLine = true,
        textStyle = TextStyle(color = colors.textPrimary, fontSize = 15.sp),
        cursorBrush = SolidColor(colors.textPrimary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = hint },
        decorationBox = { field ->
            SearchGlass(focused = focused) { reflections ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).then(reflections)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(22.dp), tint = colors.textPrimary)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text(hint, fontSize = 15.sp, color = colors.textSecondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                    if (busy) {
                        androidx.compose.material3.CircularProgressIndicator(
                            Modifier.size(16.dp), color = BreezeTheme.palette.primary, strokeWidth = 2.dp
                        )
                    }
                    if (query.isNotEmpty()) {
                        GlassIconButton(onClick = { onChange("") }) {
                            Icon(Icons.Rounded.Close, uiText(R.string.ui_clear_search), Modifier.size(19.dp), tint = colors.textSecondary)
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun SmartMixCard(
    mix: SmartPlaylist,
    active: Boolean,
    playing: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit
) {
    val colors = BreezeTheme.colors
    val tint = lerp(colors.elevatedSurfaceBg, mix.type.accentPrimary, if (colors.isDark) 0.15f else 0.11f)
    val art = remember(mix.tracks) { mix.tracks.firstNotNullOfOrNull { it.item.artUri?.takeIf(String::isNotBlank) } }
    Row(
        Modifier.width(284.dp).clip(RoundedCornerShape(20.dp)).background(tint)
            .clickable(onClick = onOpen).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                uiLabel(mix.title), color = colors.textPrimary, fontSize = 18.sp, lineHeight = 21.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp,
                minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier.semantics { contentDescription = (uiText(R.string.ui_play) + " ") + uiLabel(mix.title) }
                ) {
                    Box(Modifier.size(36.dp).then(rememberControlGlass(colors.elevatedSurfaceBg)), contentAlignment = Alignment.Center) {
                        if (active) {
                            MinimalAudioBars(colors.textPrimary, isAnimating = playing && !BreezeTheme.batterySaver)
                        } else {
                            Icon(Icons.Rounded.PlayArrow, null, tint = colors.textPrimary)
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(trackCount(mix.tracks.size), fontSize = 12.sp, color = colors.textSecondary)
                    if (mix.totalDurationMs > 0L) {
                        Text(formatSmartDuration(mix.totalDurationMs), fontSize = 12.sp, color = colors.textSecondary)
                    }
                }
            }
        }
        Box(Modifier.size(112.dp, 94.dp), contentAlignment = Alignment.CenterEnd) {
            Canvas(Modifier.size(88.dp)) {
                drawCircle(Color(0xFF242424))
                for (ring in 5..10) {
                    drawCircle(Color.White.copy(alpha = 0.15f), size.width * ring / 22f, style = Stroke(0.5.dp.toPx()))
                }
            }
            Box(
                Modifier.align(Alignment.CenterStart).size(90.dp).clip(RoundedCornerShape(10.dp))
                    .background(colors.elevatedSurfaceBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(smartPlaylistIcon(mix.type), null, tint = colors.textSecondary)
                if (art != null) {
                    AlbumImage(rememberBreezeImageRequest(art, 280), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistEntry(
    playlist: UserPlaylist,
    grid: Boolean,
    offline: Int,
    downloading: Boolean,
    motion: ArtworkMotion?,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onOptions: () -> Unit
) {
    val colors = BreezeTheme.colors
    val haptic = LocalHapticFeedback.current
    val tile = remember(motion, grid, playlist.id) { motion?.Tile(if (grid) 18.dp else 12.dp) }
    val count = playlist.songs.size
    val entry = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(
        onClick = { if (count > 0) tile?.open(); onOpen() },
        onLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onOptions()
        }
    )
    val options: @Composable (Modifier) -> Unit = { modifier ->
        IconButton(onClick = onOptions, modifier = modifier) {
            Icon(
                Icons.Rounded.MoreVert, (uiText(R.string.ui_options_for) + " ") + playlist.name,
                modifier = Modifier.size(34.dp)
                    .background(if (grid) colors.cardBg.copy(alpha = 0.82f) else Color.Transparent, CircleShape)
                    .then(rememberControlGlass(colors.cardBg)).padding(6.dp),
                tint = colors.textPrimary
            )
        }
    }
    val cover: @Composable () -> Unit = {
        Box(
            (if (grid) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.size(62.dp))
                .clip(RoundedCornerShape(if (grid) 18.dp else 12.dp)).background(colors.elevatedSurfaceBg),
            contentAlignment = Alignment.Center
        ) {
            if (count == 0) {
                Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(30.dp), tint = colors.textSecondary)
            } else {
                Box(Modifier.fillMaxSize().then(tile?.modifier() ?: Modifier)) { PlaylistArtworkMosaic(playlist) }
                if (grid) {
                    IconButton(onClick = onPlay, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)) {
                        Box(Modifier.size(38.dp).background(colors.cardBg.copy(alpha = 0.82f), CircleShape).then(rememberControlGlass(colors.cardBg)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, (uiText(R.string.ui_play) + " ") + playlist.name, tint = colors.textPrimary)
                        }
                    }
                }
            }
            if (grid) options(Modifier.align(Alignment.TopEnd))
        }
    }
    val info: @Composable RowScope.() -> Unit = {
        Column(Modifier.weight(1f)) {
            Text(
                playlist.name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playlist.collaboration != null) {
                    Icon(Icons.Rounded.Group, uiText(R.string.ui_collaborative_playlist), Modifier.size(16.dp), tint = BreezeTheme.accentText)
                    Spacer(Modifier.width(5.dp))
                }
                if (offline > 0 || downloading) {
                    Icon(
                        if (downloading) Icons.Rounded.Download else Icons.Rounded.DownloadDone,
                        if (downloading) uiText(R.string.ui_downloading_x1_of_x2, offline, count) else uiText(R.string.ui_x1_offline, offline),
                        Modifier.size(15.dp), tint = if (offline == count) BreezeTheme.accentText else colors.textSecondary
                    )
                    Spacer(Modifier.width(4.dp))
                }
                val status = when {
                    downloading -> uiText(R.string.ui_x1_downloading, "$offline/$count")
                    offline in 1 until count -> uiText(R.string.ui_x1_offline, "$offline/$count")
                    else -> trackCount(count)
                }
                Text(status, fontSize = 13.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!grid && count > 0) {
            GlassIconButton(onClick = onPlay) {
                Icon(Icons.Rounded.PlayArrow, (uiText(R.string.ui_play) + " ") + playlist.name, tint = colors.textPrimary)
            }
        }
        if (!grid) options(Modifier)
    }
    if (grid) {
        Column(Modifier.padding(bottom = 16.dp).then(entry)) {
            cover()
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, content = info)
        }
    } else {
        Row(entry.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            cover()
            Spacer(Modifier.width(14.dp))
            info()
        }
    }
}

private val playlistQuickSuggestions = listOf(
    "Late Night",
    "Focus Flow",
    "Gym Pulse",
    "Chill Vibes",
    "Roadtrip",
    "Morning Coffee"
)

@Composable
fun PlaylistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val isCreateFlow = initialName.isBlank()
    var nameValue by remember(initialName) {
        mutableStateOf(
            TextFieldValue(
                text = initialName,
                selection = TextRange(initialName.length)
            )
        )
    }
    var isFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val accentText = BreezeTheme.accentText
    val batterySaver = BreezeTheme.batterySaver

    val trimmed = nameValue.text.trim()
    val canSubmit = trimmed.isNotEmpty()

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(80L)
        runCatching { focusRequester.requestFocus() }
    }

    val targetFieldBorder = if (isFocused) {
        palette.primary.copy(alpha = if (colors.isDark) 0.72f else 0.64f)
    } else if (trimmed.isNotEmpty()) {
        palette.primary.copy(alpha = 0.34f)
    } else {
        colors.borderSubtle
    }
    val fieldBorder = if (batterySaver) {
        targetFieldBorder
    } else {
        animateColorAsState(targetFieldBorder, tween(180), label = "playlist_field_border").value
    }

    val headerIcon = if (isCreateFlow) Icons.AutoMirrored.Rounded.PlaylistAdd else Icons.Rounded.Edit
    val kickerText = if (isCreateFlow) uiText(R.string.ui_breeze_collection) else uiText(R.string.ui_edit_collection)
    val subtitleText = if (isCreateFlow) {
        uiText(R.string.ui_name_your_personal_mix_to_save_tracks_together)
    } else {
        uiText(R.string.ui_update_the_title_for_this_playlist)
    }

    val primaryFg = if (palette.primary.luminance() > 0.56f) Color(0xFF0A0B10) else Color.White

    Dialog(
        onDismissRequest = {
            focusManager.clearFocus(force = true)
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            color = colors.dialogBg,
            border = BorderStroke(
                1.dp,
                lerp(colors.borderStrong, palette.primary, if (colors.isDark) 0.20f else 0.14f)
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .drawWithCache {
                        if (batterySaver) {
                            onDrawBehind { }
                        } else {
                            val wash = Brush.radialGradient(
                                colors = listOf(
                                    palette.primary.copy(alpha = if (colors.isDark) 0.08f else 0.045f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.90f, size.height * 0.10f),
                                radius = size.width * 0.68f
                            )
                            onDrawBehind { drawRect(brush = wash) }
                        }
                    }
            ) {
                if (!batterySaver) {
                    Image(
                        painter = painterResource(id = R.drawable.breeze_emblem),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(colors.textPrimary),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 18.dp, y = (-8).dp)
                            .size(92.dp)
                            .graphicsLayer {
                                rotationZ = -14f
                                alpha = if (colors.isDark) 0.042f else 0.032f
                            }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = palette.primary.copy(alpha = if (colors.isDark) 0.16f else 0.10f),
                            border = BorderStroke(0.9.dp, palette.primary.copy(alpha = 0.28f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = headerIcon,
                                    contentDescription = null,
                                    tint = accentText,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = kickerText,
                                color = accentText,
                                style = TextStyle(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.2.sp,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = title,
                                color = colors.textPrimary,
                                fontSize = 19.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.35).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .clickable {
                                    focusManager.clearFocus(force = true)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(11.dp),
                            color = colors.elevatedSurfaceBg,
                            border = BorderStroke(0.8.dp, colors.borderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = uiText(R.string.ui_close),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = subtitleText,
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Studio text input field
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.elevatedSurfaceBg,
                        border = BorderStroke(if (isFocused) 1.4.dp else 1.dp, fieldBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = if (isFocused || canSubmit) accentText else colors.textTertiary,
                                modifier = Modifier.size(18.dp)
                            )

                            Spacer(modifier = Modifier.width(10.dp))

                            Box(modifier = Modifier.weight(1f)) {
                                if (nameValue.text.isEmpty()) {
                                    Text(
                                        text = "e.g. Late Night Drives",
                                        color = colors.textTertiary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                BasicTextField(
                                    value = nameValue,
                                    onValueChange = { next ->
                                        if (next.text.length <= 60) {
                                            nameValue = next
                                        }
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    cursorBrush = SolidColor(palette.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (canSubmit) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                focusManager.clearFocus(force = true)
                                                onConfirm(trimmed)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .onFocusChanged { isFocused = it.isFocused }
                                )
                            }

                            if (nameValue.text.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            nameValue = TextFieldValue("")
                                        },
                                    shape = CircleShape,
                                    color = colors.cardBg
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = uiText(R.string.ui_clear),
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "${nameValue.text.length}/60",
                            color = colors.textTertiary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Quick starter suggestions when creating a playlist
                    if (isCreateFlow) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(playlistQuickSuggestions, key = { it }) { suggestion ->
                                val picked = trimmed.equals(suggestion, ignoreCase = true)
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            nameValue = TextFieldValue(
                                                text = suggestion,
                                                selection = TextRange(suggestion.length)
                                            )
                                        },
                                    shape = CircleShape,
                                    color = if (picked) {
                                        palette.primary.copy(alpha = if (colors.isDark) 0.20f else 0.12f)
                                    } else {
                                        colors.elevatedSurfaceBg
                                    },
                                    border = BorderStroke(
                                        0.85.dp,
                                        if (picked) palette.primary.copy(alpha = 0.50f) else colors.borderSubtle
                                    )
                                ) {
                                    Text(
                                        text = suggestion,
                                        color = if (picked) accentText else colors.textSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (picked) FontWeight.Bold else FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Studio footer buttons
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .clickable {
                                    focusManager.clearFocus(force = true)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(15.dp),
                            color = colors.elevatedSurfaceBg,
                            border = BorderStroke(0.9.dp, colors.borderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = uiText(R.string.ui_cancel),
                                    color = colors.textSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1.35f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .then(
                                    if (canSubmit) {
                                        Modifier
                                            .background(palette.gradient)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                focusManager.clearFocus(force = true)
                                                onConfirm(trimmed)
                                            }
                                    } else {
                                        Modifier.background(colors.chipIdleBg)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isCreateFlow) Icons.Rounded.Add else Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = if (canSubmit) primaryFg else colors.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = confirmLabel,
                                    color = if (canSubmit) primaryFg else colors.textTertiary,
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
}

@Composable
fun DeletePlaylistDialog(
    playlistName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = BreezeTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.borderStrong)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(uiText(R.string.ui_delete_playlist_alt_2_2), color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = uiText(R.string.ui_remove_x1_permanently_this_cannot_be_undone, playlistName),
                    color = colors.textSecondary,
                    fontSize = 13.5.sp
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onDismiss),
                        shape = RoundedCornerShape(16.dp),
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
                            .height(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFFDC2626), Color(0xFFEF4444))))
                            .clickable(onClick = onConfirm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(uiText(R.string.ui_delete), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
