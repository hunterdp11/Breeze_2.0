package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.TabPass

import androidx.compose.foundation.interaction.MutableInteractionSource
import com.dpx.breeze.ui.components.elasticFeedback
import com.dpx.breeze.ui.components.touchAction

import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.R
import com.dpx.breeze.ui.components.rememberControlGlass
import com.dpx.breeze.uiLabel
import com.dpx.breeze.uiText

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.ui.components.BreezeDetailStack
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.TrackMenuContext
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.theme.BreezeTheme

private enum class LibrarySubView { MAIN, MOMENTS, LIKED, HISTORY, DOWNLOADS, LIVE_ROOMS }

@Composable
internal fun LibraryScreen(
    startupPass: androidx.compose.runtime.State<TabPass>?,
    viewModel: MainViewModel,
    prepareCollections: Boolean,
    awaitIdle: suspend () -> Unit,
    onTrackLongClick: (MediaItem, TrackMenuContext) -> Unit = { _, _ -> }
) {
    val likedSongs by viewModel.likedSongs.collectAsState()
    val history by viewModel.listenAgain.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val smartPlaylists by viewModel.smartPlaylists.collectAsState()
    var showMerge by remember { mutableStateOf(false) }
    if (showMerge) PlaylistMergeSheet(viewModel) { showMerge = false }
    val downloadedTracks by viewModel.downloadedTracks.collectAsState()
    val activeDownloadTasks by viewModel.activeDownloadTasks.collectAsState()
    val currentMedia by viewModel.currentMediaItem.collectAsState()
    val batterySaver by viewModel.batterySaver.collectAsState()

    var subView by remember { mutableStateOf(LibrarySubView.MAIN) }
    var cachedSubView by remember { mutableStateOf(LibrarySubView.LIKED) }
    if (subView != LibrarySubView.MAIN && (!batterySaver || subView != LibrarySubView.LIVE_ROOMS)) {
        cachedSubView = subView
    }

    LaunchedEffect(subView, batterySaver) {
        if (batterySaver && subView == LibrarySubView.LIVE_ROOMS) {
            subView = LibrarySubView.MAIN
            viewModel.closeRoomLobby()
        } else if (!batterySaver && subView == LibrarySubView.LIVE_ROOMS) {
            viewModel.openRoomLobby()
        } else {
            viewModel.closeRoomLobby()
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.closeRoomLobby() }
    }
    val colors = BreezeTheme.colors
    val hasMiniPlayer by remember { derivedStateOf { currentMedia != null } }
    val bottomPad = if (hasMiniPlayer) 168.dp else 96.dp

    // One offscreen collection at a time. Wait for the outgoing page to
    // dispose before warming another, including on swipe-back.
    var prepared by remember(batterySaver) { mutableStateOf<LibrarySubView?>(null) }
    var detailInUse by remember { mutableStateOf(false) }
    val canPrepare = subView == LibrarySubView.MAIN && !detailInUse && !batterySaver &&
        prepareCollections && !showMerge
    LaunchedEffect(canPrepare, subView, likedSongs.isEmpty(), history.isEmpty()) {
        if (subView != LibrarySubView.MAIN) {
            prepared = null
            detailInUse = true
        } else if (canPrepare && prepared == null) {
            val next = when {
                cachedSubView == LibrarySubView.HISTORY && history.isNotEmpty() -> LibrarySubView.HISTORY
                likedSongs.isNotEmpty() -> LibrarySubView.LIKED
                history.isNotEmpty() -> LibrarySubView.HISTORY
                else -> return@LaunchedEffect
            }
            awaitIdle()
            prepared = next
        }
    }
    val preview = prepared.takeIf { subView == LibrarySubView.MAIN }
    BreezeDetailStack(
        showDetail = subView != LibrarySubView.MAIN,
        prepareDetail = preview != null,
        onSwipeBack = { subView = LibrarySubView.MAIN },
        detailContent = {
            DisposableEffect(Unit) { onDispose { detailInUse = false } }
            val likedIds = remember(likedSongs) { likedSongs.mapTo(HashSet()) { it.id } }
            val downloadedIds by viewModel.downloadedIds.collectAsState()
            val isPlaying by viewModel.isPlaying.collectAsState()
            when (preview ?: cachedSubView) {
                LibrarySubView.MOMENTS -> MomentsScreen(viewModel, bottomPad) {
                    subView = LibrarySubView.MAIN
                }
                LibrarySubView.LIKED -> EditorialTrackCollectionScreen(
                    title = uiText(R.string.ui_liked_songs_alt),
                    subtitle = uiText(R.string.ui_songs_you_marked_with_a_heart),
                    badgeLabel = uiText(R.string.ui_favorites_alt),
                    badgeIcon = Icons.Rounded.Favorite,
                    accentPrimary = Color(0xFFE11D48),
                    accentSecondary = Color(0xFFFB7185),
                    tracks = likedSongs,
                    warmVisible = if (subView == LibrarySubView.LIKED) viewModel::warmVisibleTracks else null,
                    preparing = preview != null,
                    revealNewLikes = true,
                    likedIds = likedIds,
                    downloadedIds = downloadedIds,
                    activeDownloadTasks = activeDownloadTasks,
                    currentPlayingId = currentMedia?.id,
                    isAudioPlaying = preview == null && isPlaying,
                    hasMiniPlayer = currentMedia != null,
                    emptyTitle = uiText(R.string.ui_no_liked_songs_yet),
                    emptyMessage = uiText(R.string.ui_tap_the_heart_on_a_song_to_save_it_here),
                    defaultSavePlaylistPrefix = "Liked Songs Mix",
                    onBack = { subView = LibrarySubView.MAIN },
                    onPlayTracks = { ordered, shuffle ->
                        viewModel.playSmartPlaylist(ordered, startIndex = 0, shuffle = shuffle)
                    },
                    onToggleLike = { viewModel.toggleLike(it) },
                    onDownloadTracks = { songs -> viewModel.downloadCollection("Liked Songs", songs) },
                    onOpenTrackOptions = { onTrackLongClick(it, TrackMenuContext.LIKED) },
                    onSaveAsPlaylist = { name, songs ->
                        viewModel.saveSmartPlaylistToLibrary(name, songs)
                    }
                )

                LibrarySubView.HISTORY -> EditorialTrackCollectionScreen(
                    title = uiText(R.string.ui_listening_history),
                    subtitle = uiText(R.string.ui_your_recent_plays_newest_first),
                    badgeLabel = uiText(R.string.ui_history_alt),
                    badgeIcon = Icons.Rounded.History,
                    accentPrimary = Color(0xFF3B82F6),
                    accentSecondary = Color(0xFF6366F1),
                    tracks = history,
                    warmVisible = if (subView == LibrarySubView.HISTORY) viewModel::warmVisibleTracks else null,
                    preparing = preview != null,
                    likedIds = likedIds,
                    downloadedIds = downloadedIds,
                    activeDownloadTasks = activeDownloadTasks,
                    currentPlayingId = currentMedia?.id,
                    isAudioPlaying = preview == null && isPlaying,
                    hasMiniPlayer = currentMedia != null,
                    emptyTitle = uiText(R.string.ui_no_listening_history_yet),
                    emptyMessage = uiText(R.string.ui_tracks_you_listen_to_will_appear_here_for_quick_replay),
                    defaultSavePlaylistPrefix = "Listen Again",
                    onBack = { subView = LibrarySubView.MAIN },
                    onPlayTracks = { ordered, shuffle ->
                        viewModel.playSmartPlaylist(ordered, startIndex = 0, shuffle = shuffle)
                    },
                    onToggleLike = { viewModel.toggleLike(it) },
                    onDownloadTracks = { songs -> viewModel.downloadCollection("Listening History", songs) },
                    onOpenTrackOptions = { onTrackLongClick(it, TrackMenuContext.HISTORY) },
                    onSaveAsPlaylist = { name, songs ->
                        viewModel.saveSmartPlaylistToLibrary(name, songs)
                    }
                )

                LibrarySubView.DOWNLOADS -> DownloadsScreen(
                    downloadedTracks = downloadedTracks,
                    activeTasks = activeDownloadTasks,
                    totalStorageBytes = viewModel.totalDownloadStorageBytes.collectAsState().value,
                    audioQuality = viewModel.audioQuality.collectAsState().value,
                    currentPlayingId = currentMedia?.id,
                    isAudioPlaying = isPlaying,
                    hasMiniPlayer = currentMedia != null,
                    onBack = { subView = LibrarySubView.MAIN },
                    onPlayTracks = { ordered, shuffle ->
                        viewModel.playSmartPlaylist(ordered, startIndex = 0, shuffle = shuffle)
                    },
                    onRemoveDownload = { viewModel.removeDownload(it) },
                    onClearAllDownloads = { viewModel.clearAllDownloads() },
                    onOpenTrackOptions = { onTrackLongClick(it, TrackMenuContext.DOWNLOADS) }
                )

                LibrarySubView.LIVE_ROOMS -> LibraryLobby(viewModel) {
                    subView = LibrarySubView.MAIN
                }

                LibrarySubView.MAIN -> Unit
            }
        },
        baseContent = {
            BreezeLazyColumn(
                modifier = Modifier.fillMaxSize().background(colors.scaffoldBg),
                underStatusBar = true,
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = bottomPad)
            ) {
                item(key = "replay") {
                    Column(Modifier.widthIn(max = 604.dp).fillMaxWidth()) { ListeningOverview(viewModel) }
                }
                val pass = startupPass?.value ?: TabPass.COMPLETE
                if (pass < TabPass.FEATURE) return@BreezeLazyColumn
                item(key = "shortcuts") {
                    val likedArt = remember(likedSongs) {
                        likedSongs.asSequence().mapNotNull { it.artUri?.takeIf(String::isNotBlank) }
                            .distinct().take(3).toList()
                    }
                    val playlistArt = remember(playlists) {
                        playlists.asSequence().mapNotNull { playlist ->
                            playlist.songs.firstNotNullOfOrNull { it.artUri?.takeIf(String::isNotBlank) }
                        }.distinct().take(3).toList()
                    }
                    Row(
                        Modifier.widthIn(max = 604.dp).fillMaxWidth().padding(top = 12.dp).height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LibraryShortcut(
                            title = uiText(R.string.ui_liked_songs_alt),
                            caption = libraryCount(likedSongs.size, "track"),
                            icon = Icons.Rounded.Favorite,
                            accent = if (colors.isDark) Color(0xFFFF88AA) else Color(0xFFA42E4B),
                            covers = likedArt,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { subView = LibrarySubView.LIKED }
                        )
                        LibraryShortcut(
                            title = uiText(R.string.ui_playlists),
                            caption = libraryCount(playlists.size, "playlist"),
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            accent = if (colors.isDark) Color(0xFFA99AFF) else Color(0xFF6151C9),
                            covers = playlistArt,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { viewModel.setTab(1) }
                        )
                    }
                }
                if (pass < TabPass.CONTROLS) return@BreezeLazyColumn
                item(key = "collections") {
                    Text(
                        uiText(R.string.ui_collections), modifier = Modifier.widthIn(max = 604.dp).fillMaxWidth()
                            .padding(start = 4.dp, top = 21.dp, bottom = 9.dp),
                        color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    )
                }
                if (pass < TabPass.COMPLETE) return@BreezeLazyColumn
                item(key = "collectionRows") {
                    Column(
                        Modifier.widthIn(max = 604.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
                            .background(colors.cardBg).border(1.dp, colors.borderSubtle, RoundedCornerShape(22.dp))
                            .padding(vertical = 2.dp)
                    ) {
                        val followed by viewModel.followedArtists.collectAsState()
                        LibraryRow(
                            icon = Icons.Rounded.Person,
                            title = uiText(R.string.ui_artists),
                            subtitle = if (followed.isEmpty()) uiText(R.string.artist_browse)
                                else uiText(R.string.artist_following) + "  Â·  " + followed.size,
                            onClick = { viewModel.showArtists(true) }
                        )
                        val moments by viewModel.moments.collectAsState()
                        LibraryRow(
                            icon = Icons.Rounded.Bookmark,
                            title = "Breeze Moments",
                            subtitle = if (moments.isEmpty()) uiText(R.string.ui_save_a_timestamp_or_loop_a_section)
                                else libraryCount(moments.size, "moment"),
                            onClick = { subView = LibrarySubView.MOMENTS }
                        )
                        val taskCount by remember { derivedStateOf { activeDownloadTasks.size } }
                        val saved = downloadedTracks.size
                        LibraryRow(
                            icon = Icons.Rounded.DownloadDone,
                            title = uiText(R.string.ui_downloads),
                            subtitle = when {
                                taskCount > 0 -> uiText(R.string.ui_x1_saved, saved) + "  \u00b7  " + uiText(R.string.ui_x1_downloading, taskCount)
                                saved == 0 -> uiText(R.string.ui_save_music_for_offline_listening)
                                else -> libraryCount(saved, "track") + (" " + uiText(R.string.ui_available_offline_alt))
                            },
                            onClick = { subView = LibrarySubView.DOWNLOADS }
                        )
                        LibraryRow(
                            icon = Icons.Rounded.History,
                            title = uiText(R.string.ui_listening_history_alt),
                            subtitle = if (history.isEmpty()) uiText(R.string.ui_no_recent_plays) else libraryCount(history.size, "recent track"),
                            onClick = { subView = LibrarySubView.HISTORY }
                        )
                        LibraryRow(
                            icon = Icons.Rounded.Equalizer,
                            title = uiText(R.string.ui_smart_mixes),
                            subtitle = when (smartPlaylists.size) {
                                0 -> uiText(R.string.ui_listen_to_music_to_build_your_first_mix)
                                1 -> uiLabel(smartPlaylists.first().title)
                                else -> smartPlaylists.size.toString() + (" " + uiText(R.string.ui_mixes_based_on_your_listening))
                            },
                            onClick = {
                                val first = smartPlaylists.firstOrNull()
                                if (first == null) viewModel.setTab(1) else viewModel.openSmartPlaylist(first.type)
                            }
                        )
                        LibraryRow(
                            icon = Icons.Rounded.Merge,
                            title = uiText(R.string.merge_title),
                            subtitle = uiText(R.string.merge_hint),
                            onClick = { showMerge = true }
                        )
                        val room by viewModel.currentRoom.collectAsState()
                        val host by remember { derivedStateOf { room?.hostName } }
                        LibraryRow(
                            icon = Icons.Rounded.Podcasts,
                            title = uiText(R.string.ui_live_rooms),
                            subtitle = when {
                                batterySaver -> uiText(R.string.ui_paused_in_battery_saver)
                                host != null -> (uiText(R.string.ui_live_with) + " ") + host.orEmpty().ifBlank { uiText(R.string.ui_your_host) }
                                else -> uiText(R.string.ui_listen_together_in_real_time)
                            },
                            enabled = !batterySaver,
                            live = !batterySaver && host != null,
                            divider = false,
                            onClick = { subView = LibrarySubView.LIVE_ROOMS }
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun LibraryLobby(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
    val userProfile by viewModel.userProfile.collectAsState()
    val currentRoom by viewModel.currentRoom.collectAsState()
    val currentMedia by viewModel.currentMediaItem.collectAsState()
    val lobbyRooms by viewModel.lobbyRooms.collectAsState()
    val isLobbyLoading by viewModel.isLobbyLoading.collectAsState()
    val isRoomBusy by viewModel.isRoomBusy.collectAsState()
    val roomErrorMessage by viewModel.roomErrorMessage.collectAsState()
    LiveRoomsLobbyScreen(
        rooms = lobbyRooms,
        isLoading = isLobbyLoading,
        currentRoom = currentRoom,
        currentUserId = userProfile?.uid,
        userProfile = userProfile,
        isBusy = isRoomBusy,
        errorMessage = roomErrorMessage,
        currentSong = currentMedia,
        onBack = onBack,
        onRefresh = { viewModel.refreshRoomLobby() },
        onSignInClick = { activity?.let { viewModel.signInWithGoogle(it) } },
        onCreateRoom = { name, isPublic, key -> viewModel.createLiveRoom(name, isPublic, key) },
        onJoinRoom = { room, key -> viewModel.joinLiveRoom(room, key) },
        onJoinByInput = { raw, key -> viewModel.joinLiveRoomByInput(raw, key) },
        onOpenActiveStage = { viewModel.openRoomStage() },
        onLeaveActiveRoom = { viewModel.leaveLiveRoom() },
        onDeleteHostedRoom = { viewModel.deleteHostedRoom(it) },
        onClearError = { viewModel.clearRoomError() }
    )
}

private fun libraryCount(count: Int, unit: String): String {
    val (one, many) = when (unit) {
        "moment" -> R.string.ui_1_moment to R.string.ui_x1_moments
        "playlist" -> R.string.ui_1_playlist to R.string.ui_x1_playlists
        "recent track" -> R.string.ui_1_recent_track to R.string.ui_x1_recent_tracks
        else -> R.string.ui_1_track to R.string.ui_x1_tracks
    }
    return if (count == 1) uiText(one) else uiText(many, count)
}

@Composable
private fun LibraryHeading(content: @Composable () -> Unit) {
    Layout(
        content = content,
        modifier = Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 16.dp)
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0)
        val title = children[0].measure(loose)
        val rank = children[1].measure(loose)
        val width = constraints.maxWidth
        val stacked = title.width + rank.width + 12.dp.roundToPx() > width
        val height = if (stacked) title.height + 6.dp.roundToPx() + rank.height else maxOf(title.height, rank.height)
        layout(width, height) {
            title.placeRelative(0, if (stacked) 0 else (height - title.height) / 2)
            rank.placeRelative(if (stacked) 0 else width - rank.width,
                if (stacked) height - rank.height else (height - rank.height) / 2)
        }
    }
}

@Composable
private fun ListeningOverview(viewModel: MainViewModel) {
    val colors = BreezeTheme.colors
    val totalTracks by viewModel.totalSongsListened.collectAsState()
    val listeningMs by viewModel.totalListeningMs.collectAsState()
    val totalMs by remember {
        derivedStateOf {
            if (listeningMs < 60_000L) listeningMs else listeningMs / 60_000L * 60_000L
        }
    }
    val mins = (totalMs / 60_000L).toInt()
    val timeStr = when {
        totalMs <= 0L -> "0m"
        mins >= 60 -> "${mins / 60}h ${mins % 60}m"
        mins > 0 -> "${mins}m"
        else -> "${(totalMs / 1000L)}s"
    }
    val rankLabel = when {
        mins >= 600 -> uiText(R.string.ui_audiophile_legend)
        mins >= 180 -> uiText(R.string.ui_midnight_curator)
        mins >= 45 -> uiText(R.string.ui_frequency_explorer)
        else -> uiText(R.string.ui_first_wave_listener)
    }

    val palette = BreezeTheme.palette
    val accent = BreezeTheme.accentText
    LibraryHeading {
        Text(
            uiText(R.string.ui_library),
            color = colors.textPrimary, fontSize = 31.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.9).sp
        )
        Row(
            Modifier.background(palette.primary.copy(alpha = 0.12f), CircleShape)
                .then(rememberControlGlass())
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Headphones, uiText(R.string.ui_listening_rank), Modifier.size(15.dp), tint = accent)
            Spacer(Modifier.width(6.dp))
            Text(rankLabel, color = accent, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = { viewModel.openWrapped() },
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.28f)),
        color = colors.cardBg,
        contentColor = colors.textPrimary
    ) {
        Box {
            ReplayRecord(Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth(0.58f).padding(start = 18.dp, top = 17.dp, bottom = 17.dp)) {
                Text(uiText(R.string.ui_listening_time), fontSize = 13.sp, color = colors.textPrimary.copy(alpha = 0.82f))
                Text(
                    timeStr, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-1).sp,
                    fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(vertical = 2.dp)
                )
                Text(
                    libraryCount(totalTracks, "track") + " " + uiText(R.string.ui_played),
                    color = colors.textPrimary.copy(alpha = 0.72f), fontSize = 13.sp
                )
                Row(
                    Modifier.padding(top = 15.dp)
                        .background(palette.primary.copy(alpha = 0.16f), CircleShape)
                        .then(rememberControlGlass(colors.textPrimary))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(uiText(R.string.ui_view_replay), modifier = Modifier.weight(1f, fill = false),
                        color = if (BreezeTheme.glassEnabled) colors.textPrimary else colors.cardBg,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp),
                        tint = if (BreezeTheme.glassEnabled) colors.textPrimary else colors.cardBg)
                }
            }
        }
    }
}

@Composable
private fun ReplayRecord(modifier: Modifier) {
    val palette = BreezeTheme.palette
    val dark = BreezeTheme.isDark
    Spacer(modifier.drawWithCache {
        val radius = minOf(size.width * 0.255f, size.height * 0.62f)
        val center = Offset(size.width * 0.855f, size.height * 0.50f)
        val wash = Brush.radialGradient(
            listOf(palette.secondary.copy(alpha = if (dark) 0.68f else 0.36f),
                palette.primary.copy(alpha = if (dark) 0.28f else 0.15f), Color.Transparent),
            center = center, radius = size.width * 0.94f
        )
        val black = Color(0xFF090910)
        val shine = Color(0xFF484850)
        val vinyl = Brush.sweepGradient(
            0f to black, 0.09f to shine, 0.19f to black, 0.35f to Color(0xFF212125),
            0.48f to black, 0.60f to shine, 0.70f to black, 0.85f to Color(0xFF26262D), 1f to black,
            center = center
        )
        val label = Brush.linearGradient(
            listOf(palette.secondary, palette.primary, palette.tertiary),
            start = center - Offset(radius, radius) * 0.35f,
            end = center + Offset(radius, radius) * 0.35f
        )
        val fine = Stroke(0.55.dp.toPx())
        val rim = Stroke(1.dp.toPx())
        onDrawBehind {
            drawRect(wash)
            drawCircle(black.copy(alpha = 0.24f), radius * 1.035f, center)
            drawCircle(vinyl, radius, center)
            drawCircle(Color.White.copy(alpha = 0.24f), radius, center, style = rim)
            for (ring in 13..34) {
                val alpha = if (ring % 6 == 0) 0.18f else 0.075f
                drawCircle(Color.White.copy(alpha = alpha), radius * ring / 36f, center, style = fine)
            }
            drawCircle(label, radius * 0.34f, center)
            drawCircle(Color.White.copy(alpha = 0.55f), radius * 0.29f, center, style = fine)
            drawCircle(black, radius * 0.042f, center)
            drawCircle(Color.White.copy(alpha = 0.55f), radius * 0.042f, center, style = fine)
        }
    })
}

@Composable
private fun LibraryShortcut(
    title: String,
    caption: String,
    icon: ImageVector,
    accent: Color,
    covers: List<String>,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val tint = remember(accent, colors.isDark) {
        Brush.linearGradient(listOf(accent.copy(alpha = if (colors.isDark) 0.20f else 0.12f),
            accent.copy(alpha = 0.035f)))
    }
    Surface(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(21.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.18f)),
        color = colors.cardBg
    ) {
        Column(Modifier.fillMaxWidth().background(tint).padding(14.dp)) {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).background(accent.copy(alpha = 0.15f), CircleShape)
                        .then(rememberControlGlass()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, Modifier.size(21.dp), tint = accent)
                }
                Box(Modifier.weight(1f).height(52.dp), contentAlignment = Alignment.CenterEnd) {
                    for (index in covers.indices.reversed()) {
                        val shape = RoundedCornerShape(7.dp)
                        AlbumImage(
                            model = rememberBreezeImageRequest(covers[index], sizePx = 144),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth(0.61f).wrapContentWidth(Alignment.End)
                                .offset(x = (-13 * index).dp)
                                .size(45.dp)
                                .graphicsLayer { rotationZ = 7f - 10f * index }
                                .clip(shape).background(colors.elevatedSurfaceBg)
                                .border(1.dp, Color.White.copy(alpha = 0.26f), shape)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                title, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp,
                color = colors.textPrimary, lineHeight = 21.sp
            )
            Spacer(Modifier.height(3.dp))
            Text(caption, fontSize = 13.sp, color = colors.textSecondary)
        }
    }
}

@Composable
private fun LibraryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    live: Boolean = false,
    divider: Boolean = true,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val primary = if (enabled) colors.textPrimary else colors.textTertiary
    val accent = when {
        !enabled -> colors.textTertiary
        icon == Icons.Rounded.Bookmark -> if (colors.isDark) Color(0xFFFFBF72) else Color(0xFF995200)
        icon == Icons.Rounded.DownloadDone -> if (colors.isDark) Color(0xFF60DAB3) else Color(0xFF007452)
        icon == Icons.Rounded.History -> if (colors.isDark) Color(0xFF80B7FF) else Color(0xFF235DAA)
        icon == Icons.Rounded.Equalizer -> if (colors.isDark) Color(0xFFB6A1FF) else Color(0xFF6142BA)
        else -> BreezeTheme.accentText
    }
    val input = remember { MutableInteractionSource() }
    Surface(
        onClick = touchAction(onClick), enabled = enabled, color = Color.Transparent,
        interactionSource = input, shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(36.dp).elasticFeedback(input).background(accent.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, Modifier.size(20.dp), tint = accent)
                if (live) {
                    Box(Modifier.align(Alignment.TopEnd).size(10.dp).background(Color(0xFF299D6F), CircleShape))
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = primary, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle, color = colors.textSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            if (enabled) {
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
            }
        }
    }
    if (divider) HorizontalDivider(Modifier.padding(start = 62.dp, end = 14.dp), color = colors.borderSubtle)
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
