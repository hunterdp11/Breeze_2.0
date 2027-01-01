package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.R
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel

import com.dpx.breeze.ui.components.GlassIconButton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.dpx.breeze.data.DownloadStatus
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.dpx.breeze.ui.components.GlassBackIcon
import com.dpx.breeze.ui.components.CollectionActionMenu
import com.dpx.breeze.ui.components.CollectionTopAction
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dpx.breeze.audio.MomentPreview
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.data.AudioMoment
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.theme.BreezeTheme
import java.util.UUID

private fun clock(ms: Long): String {
    val sec = ms / 1000
    return (sec / 60).toString() + ":" + (sec % 60).toString().padStart(2, '0')
}

private fun AudioMoment.rangeLabel() = clock(startMs) + (endMs?.let { " \u2013 " + clock(it) } ?: "")

@Composable
internal fun MomentMenu(vm: MainViewModel, track: MediaItem, duration: Long, accent: Color) {
    val loop by vm.momentLoop.collectAsState()
    var draft by remember(track.id) { mutableStateOf<AudioMoment?>(null) }
    loop?.takeIf { it.track.id == track.id }?.let {
        OptionMenuRow(Icons.Rounded.Repeat, uiText(R.string.ui_stop_loop), it.rangeLabel(), accent,
            isActive = true, onClick = vm::stopMomentLoop)
    }
    OptionMenuRow(Icons.Rounded.BookmarkAdd, uiText(R.string.ui_save_moment), uiText(R.string.ui_preview_and_mark_a_favorite_section),
        accent, isActive = false) {
        val length = duration.takeIf { it > 0 } ?: track.duration
        val position = vm.lyricPositionMs().coerceIn(0L, length?.takeIf { it > 0 }?.minus(1) ?: Long.MAX_VALUE)
        draft = AudioMoment(UUID.randomUUID().toString(), track.copy(duration = length), "", position)
    }
    draft?.let { MomentEditor(it, vm, onClose = { draft = null }) }
}

@Composable
private fun MomentCover(track: MediaItem, size: Dp) {
    AlbumImage(rememberBreezeImageRequest(track.artUri, 180), null,
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(BreezeTheme.colors.elevatedSurfaceBg),
        contentScale = ContentScale.Crop)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MomentsScreen(vm: MainViewModel, bottomPad: Dp, back: () -> Unit) {
    val moments by vm.moments.collectAsState()
    val loop by vm.momentLoop.collectAsState()
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    var editing by remember { mutableStateOf<AudioMoment?>(null) }
    val offline by vm.downloadedIds.collectAsState()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("moment_display", 0) }
    val playlists = remember(moments) {
        moments.flatMap { it.playlistPositions.keys }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
    }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf(prefs.getString("sort", null) ?: "Saved order") }
    var showSort by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var selecting by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf<List<AudioMoment>?>(null) }
    var pendingRemoval by remember { mutableStateOf<List<AudioMoment>>(emptyList()) }
    var removing by remember { mutableStateOf<String?>(null) }
    val current = folder?.takeIf { it in playlists }
    val ordered = remember(moments, current, sort) {
        val group = if (current == null) moments else moments.filter { current in it.playlistPositions }
            .sortedBy { it.playlistPositions[current] }
        when (sort) {
            "Name" -> group.sortedBy { it.name.ifBlank { it.track.title }.lowercase() }
            "Artist" -> group.sortedBy { it.track.artist.lowercase() }
            "Track & time" -> group.sortedWith(compareBy({ it.track.title.lowercase() }, { it.startMs }))
            "Loops first" -> group.sortedBy { it.endMs == null }
            "Recently saved" -> moments.filter { current == null || current in it.playlistPositions }
            else -> group
        }
    }
    val chosen = remember(ordered, selection, selecting) {
        if (selecting) ordered.filter { it.id in selection } else ordered
    }
    fun finishSelection() {
        selecting = false
        selection = emptySet()
    }
    androidx.activity.compose.BackHandler(selecting) { finishSelection() }
    val listState = rememberLazyListState()
    LaunchedEffect(ordered, offline) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key is String }?.key }
            .distinctUntilChanged().collectLatest { key ->
                if (key == null) return@collectLatest
                if (listState.isScrollInProgress) kotlinx.coroutines.delay(220L)
                val index = ordered.indexOfFirst { it.id == key }.coerceAtLeast(0)
                val warm = ordered.asSequence().drop(index).take(5).map { it.track }
                    .filterNot { it.id in offline }.distinctBy { it.id }.take(2).toList()
                vm.prefetchPlaylistTracks(warm)
            }
    }
    BreezeLazyColumn(
        Modifier.fillMaxSize().background(c.scaffoldBg).navigationBarsPadding(),
        underStatusBar = true,
        state = listState,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            IconButton(onClick = { if (selecting) finishSelection() else back() }) {
                GlassBackIcon()
            }
            Text("Breeze Moments", color = c.textPrimary, fontSize = 30.sp,
                letterSpacing = (-1).sp, fontWeight = FontWeight.Bold)
            if (moments.isNotEmpty()) {
                if (playlists.isNotEmpty() && !selecting) LazyRow(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(listOf<String?>(null) + playlists) { name ->
                        FilterChip(selected = current == name, onClick = { folder = name },
                            label = { Text(name ?: uiText(R.string.ui_all_moments), maxLines = 1, color = if (current == name) c.dialogBg else c.textPrimary) },
                            shape = CircleShape, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.textPrimary))
                    }
                }
            }
        }
        if (moments.isNotEmpty()) {
            stickyHeader {
                Row(Modifier.fillMaxWidth().background(c.scaffoldBg).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Button(enabled = chosen.isNotEmpty(), onClick = { vm.playMoments(chosen) },
                        colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.dialogBg),
                        contentPadding = PaddingValues(horizontal = 16.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                        Text((uiText(R.string.ui_play) + "  ") + chosen.size, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    if (selecting) {
                        TextButton(onClick = { finishSelection() }) { Text(uiText(R.string.ui_done), color = accent) }
                    } else Box {
                        GlassIconButton(onClick = { showSort = true }) {
                            Icon(Icons.Rounded.Sort, uiText(R.string.ui_sort_moments), tint = c.textPrimary)
                        }
                        DropdownMenu(showSort, { showSort = false }) {
                            listOf("Saved order", "Recently saved", "Name", "Artist", "Track & time", "Loops first").forEach { option ->
                                DropdownMenuItem(text = { Text(uiLabel(option), color = if (sort == option) accent else c.textPrimary) },
                                    onClick = {
                                        sort = option
                                        prefs.edit().putString("sort", option).apply()
                                        showSort = false
                                    })
                            }
                        }
                    }
                    GlassIconButton(enabled = chosen.isNotEmpty(), onClick = { saving = chosen }) {
                        Icon(Icons.Rounded.PlaylistAdd, uiText(R.string.ui_save_as_playlist_alt), tint = if (chosen.isEmpty()) c.textTertiary else c.textPrimary)
                    }
                    Box {
                        GlassIconButton(onClick = { showActions = true }) {
                            Icon(Icons.Rounded.MoreHoriz, uiText(R.string.ui_moment_options), tint = c.textPrimary)
                        }
                        if (showActions) {
                            CollectionActionMenu(buildList {
                                add(CollectionTopAction(
                                    uiText(if (selecting) R.string.ui_select_all else R.string.ui_select_moments),
                                    Icons.Rounded.Checklist
                                ) {
                                    if (selecting) selection = ordered.map { it.id }.toSet()
                                    selecting = true
                                })
                                add(CollectionTopAction(uiText(R.string.ui_download_tracks), Icons.Rounded.Download,
                                    enabled = chosen.isNotEmpty()) { vm.downloadMoments(chosen) })
                                if (selecting) {
                                    add(CollectionTopAction(uiText(R.string.ui_remove), Icons.Rounded.DeleteOutline,
                                        destructive = true, enabled = chosen.isNotEmpty()) { pendingRemoval = chosen })
                                } else if (current != null) {
                                    add(CollectionTopAction(uiText(R.string.ui_delete_playlist_alt_2),
                                        Icons.Rounded.DeleteOutline, destructive = true) { removing = current })
                                }
                            }) { showActions = false }
                        }
                    }
                }
            }
        }
        if (moments.isEmpty()) item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.cardBg).padding(26.dp)) {
                Icon(Icons.Rounded.BookmarkAdd, null, tint = accent, modifier = Modifier.size(32.dp))
                Text(uiText(R.string.ui_keep_the_best_part), Modifier.padding(vertical = 10.dp),
                    color = c.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(uiText(R.string.ui_tap_save_moment_in_the_player_menu_listen_mark_the_start_and),
                    color = c.textSecondary, fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
        items(ordered, key = { it.id }) { moment ->
            val active = loop?.id == moment.id
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (active || moment.id in selection) c.elevatedSurfaceBg else c.cardBg,
                onClick = {
                    if (!selecting) vm.playMoment(moment)
                    else selection = if (moment.id in selection) selection - moment.id else selection + moment.id
                }
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) {
                        MomentCover(moment.track, 64.dp)
                        Icon(Icons.Rounded.PlayArrow, uiText(R.string.ui_play_moment), tint = Color.White,
                            modifier = Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.58f), CircleShape).padding(5.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(moment.name.ifBlank { moment.track.title }, color = c.textPrimary,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val detail = if (moment.name.isBlank()) moment.track.artist
                            else moment.track.title + " \u00b7 " + moment.track.artist
                        Text(detail, color = c.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (moment.endMs == null) Icons.Rounded.Bookmark else Icons.Rounded.Repeat,
                                if (moment.endMs == null) uiText(R.string.ui_bookmark) else uiText(R.string.ui_loop), Modifier.size(15.dp), tint = accent)
                            Text(moment.rangeLabel(), Modifier.padding(start = 5.dp), color = accent,
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (moment.track.id in offline) Icon(Icons.Rounded.DownloadDone, uiText(R.string.ui_offline),
                                Modifier.padding(start = 6.dp).size(15.dp), tint = c.textSecondary)
                        }
                    }
                    if (active && !selecting) GlassIconButton(onClick = vm::stopMomentLoop) {
                        Icon(Icons.Rounded.StopCircle, uiText(R.string.ui_stop_loop), tint = accent)
                    }
                    if (selecting) Checkbox(checked = moment.id in selection, onCheckedChange = null)
                    else Box {
                        GlassIconButton(onClick = { menu = moment.id }) {
                            Icon(Icons.Rounded.MoreHoriz, uiText(R.string.ui_moment_options), tint = c.textSecondary)
                        }
                        if (menu == moment.id) {
                            val tasks by vm.activeDownloadTasks.collectAsState()
                            val downloaded = moment.track.id in offline
                            val running = tasks[moment.track.id]?.let { it.status != DownloadStatus.FAILED } == true
                            CollectionActionMenu(buildList {
                                add(CollectionTopAction(uiText(R.string.ui_edit_moment), Icons.Rounded.Edit) {
                                    editing = moment
                                })
                                add(CollectionTopAction(uiText(R.string.ui_save_to_playlist), Icons.Rounded.PlaylistAdd) {
                                    saving = listOf(moment)
                                })
                                val downloadLabel = when {
                                    downloaded -> R.string.ui_available_offline
                                    running -> R.string.ui_downloading
                                    else -> R.string.ui_download_track
                                }
                                add(CollectionTopAction(uiText(downloadLabel),
                                    if (downloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                    enabled = !downloaded && !running) { vm.downloadMoments(listOf(moment)) })
                                if (current != null) {
                                    add(CollectionTopAction(uiText(R.string.ui_remove_from_playlist_alt),
                                        Icons.Rounded.PlaylistRemove) {
                                        val retained = ordered.filterNot { it.id == moment.id }
                                            .sortedBy { it.playlistPositions[current] }
                                        vm.saveMomentPlaylist(current, retained)
                                        if (retained.isEmpty()) folder = null
                                    })
                                }
                                add(CollectionTopAction(
                                    uiText(if (current == null) R.string.ui_remove else R.string.ui_delete_moment_alt),
                                    Icons.Rounded.DeleteOutline, destructive = true
                                ) { pendingRemoval = listOf(moment) })
                            }) { menu = null }
                        }
                    }
                }
            }
        }
    }
    if (pendingRemoval.isNotEmpty()) {
        val single = pendingRemoval.singleOrNull()
        val label = single?.let { it.name.ifBlank { it.track.title } + " \u00b7 " + it.rangeLabel() }
            ?: uiText(R.string.ui_x1_moments, pendingRemoval.size.toString())
        AlertDialog(
            onDismissRequest = { pendingRemoval = emptyList() }, containerColor = c.dialogBg,
            title = { Text(if (single != null) uiText(R.string.ui_delete_moment)
                else uiText(R.string.ui_remove_x1_permanently_this_cannot_be_undone, label), color = c.textPrimary) },
            text = { Text(if (single != null) label else "Breeze Moments", color = c.textSecondary) },
            dismissButton = { TextButton(onClick = { pendingRemoval = emptyList() }) {
                Text(uiText(R.string.ui_cancel), color = c.textPrimary)
            } },
            confirmButton = { TextButton(onClick = {
                val ids = pendingRemoval.mapTo(mutableSetOf()) { it.id }
                if (current != null && ordered.all { it.id in ids }) folder = null
                vm.deleteMoments(ids)
                pendingRemoval = emptyList()
                finishSelection()
            }) { Text(uiText(R.string.ui_remove), color = MaterialTheme.colorScheme.error) } }
        )
    }
    removing?.let { name ->
        AlertDialog(onDismissRequest = { removing = null }, containerColor = c.dialogBg,
            title = { Text(uiText(R.string.ui_delete_playlist_alt), color = c.textPrimary) },
            text = { Text(uiText(R.string.ui_your_moments_and_downloads_will_stay_saved), color = c.textSecondary) },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(uiText(R.string.ui_cancel), color = c.textPrimary) } },
            confirmButton = { TextButton(onClick = {
                vm.saveMomentPlaylist(name, emptyList())
                folder = null
                removing = null
            }) { Text(uiText(R.string.ui_delete), color = accent) } })
    }
    saving?.let { entries ->
        var title by remember { mutableStateOf("") }
        var full by remember { mutableStateOf(false) }
        val name = title.trim()
        val existing = playlists.firstOrNull { it.equals(name, ignoreCase = true) }
        AlertDialog(onDismissRequest = { saving = null }, containerColor = c.dialogBg,
            title = { Text(uiText(R.string.ui_save_to_playlist), color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.breezeVerticalScroll(rememberScrollState())) {
                    Text(if (full) uiText(R.string.ui_save_each_full_song_once_in_your_library)
                        else uiText(R.string.ui_keep_start_and_end_marks_in_breeze_moments_play_runs_each_se),
                        color = c.textSecondary, fontSize = 14.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(uiText(R.string.ui_full_songs), Modifier.weight(1f), color = c.textPrimary)
                        Switch(checked = full, onCheckedChange = { full = it })
                    }
                    OutlinedTextField(title, { title = it.take(64) }, singleLine = true,
                        label = { Text(uiText(R.string.ui_playlist_name)) }, shape = RoundedCornerShape(16.dp))
                    if (!full && playlists.isNotEmpty()) {
                        Text(uiText(R.string.ui_add_to_existing), Modifier.padding(top = 14.dp), color = c.textSecondary)
                        playlists.forEach { option ->
                            Text(option, Modifier.fillMaxWidth().clickable { title = option }.padding(vertical = 12.dp),
                                color = if (existing == option) accent else c.textPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { saving = null }) { Text(uiText(R.string.ui_cancel), color = c.textPrimary) } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                if (full) vm.createPlaylist(name, entries.map { it.track }.distinctBy { it.id })
                else {
                    val target = existing ?: name
                    val previous = moments.filter { target in it.playlistPositions }.sortedBy { it.playlistPositions[target] }
                    vm.saveMomentPlaylist(target, (previous + entries).distinctBy { it.id })
                    folder = target
                    sort = "Saved order"
                }
                android.widget.Toast.makeText(context, (uiText(R.string.ui_saved_to) + " ") + name, android.widget.Toast.LENGTH_SHORT).show()
                finishSelection()
                saving = null
            }) { Text(if (!full && existing != null) uiText(R.string.ui_add) else uiText(R.string.ui_create), color = if (name.isBlank()) c.textTertiary else accent) } })
    }
    editing?.let { MomentEditor(it, vm, editing = true, onClose = { editing = null }) }
}

@Composable
private fun MomentEditor(moment: AudioMoment, vm: MainViewModel, editing: Boolean = false, onClose: () -> Unit) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val owner = LocalLifecycleOwner.current
    val preview = remember(moment.id, owner) { vm.momentPreview(moment) }
    DisposableEffect(preview) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) preview.interrupt()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            preview.close()
        }
    }
    LaunchedEffect(preview) {
        vm.isPlaying.collect { if (it && (preview.playing || preview.buffering)) preview.interrupt() }
    }
    val room by vm.currentRoom.collectAsState()
    LaunchedEffect(room != null) { if (room != null) preview.interrupt() }
    val duration = preview.duration
    var name by remember { mutableStateOf(moment.name) }
    var start by remember { mutableLongStateOf(moment.startMs) }
    var end by remember { mutableLongStateOf(moment.endMs ?: minOf(duration, start + 15000L)) }
    var looping by remember { mutableStateOf(moment.endMs != null) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(duration) {
        if (duration > 0L) {
            if (duration < 1000L) looping = false
            start = start.coerceIn(0L, duration - if (looping) 1000L else 1L)
            end = end.coerceIn(minOf(duration, start + 1000L), duration)
        }
    }
    if (confirm) {
        AlertDialog(onDismissRequest = { confirm = false }, containerColor = c.dialogBg,
            title = { Text(uiText(R.string.ui_delete_moment), color = c.textPrimary) },
            text = { Text(moment.name.ifBlank { moment.track.title } + " \u00b7 " + moment.rangeLabel(), color = c.textSecondary) },
            confirmButton = { TextButton(onClick = { vm.deleteMoments(setOf(moment.id)); onClose() }) { Text(uiText(R.string.ui_delete), color = accent) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(uiText(R.string.ui_cancel), color = c.textPrimary) } })
        return
    }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(28.dp), color = c.dialogBg) {
            Column(Modifier.fillMaxWidth().breezeVerticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MomentCover(moment.track, 48.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(if (editing) uiText(R.string.ui_edit_moment) else uiText(R.string.ui_save_moment), color = c.textPrimary,
                            fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(moment.track.title, color = c.textSecondary, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (room == null) PreviewTransport(preview, start, if (looping) end else null)
                else Text(uiText(R.string.ui_preview_is_paused_in_live_rooms), color = c.textSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(14.dp))
                if (duration >= 1000L) {
                    Row(Modifier.fillMaxWidth().background(c.elevatedSurfaceBg, RoundedCornerShape(16.dp)).padding(4.dp)) {
                        listOf(uiText(R.string.ui_bookmark), uiText(R.string.ui_loop)).forEachIndexed { index, title ->
                            val selected = (index == 1) == looping
                            Surface(
                                onClick = {
                                    if (!selected) {
                                        preview.clearLoop()
                                        looping = index == 1
                                        if (looping) {
                                            start = minOf(start, duration - 1000L)
                                            end = end.coerceIn(start + 1000L, duration)
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                color = if (selected) c.textPrimary else Color.Transparent,
                                contentColor = if (selected) c.dialogBg else c.textSecondary,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(Modifier.heightIn(min = 42.dp), horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (index == 0) Icons.Rounded.Bookmark else Icons.Rounded.Repeat, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val maxStart = when {
                    looping -> (duration - 1000L).coerceAtLeast(0L)
                    duration > 0L -> duration - 1L
                    else -> maxOf(moment.startMs, preview.position)
                }
                MarkerRow(uiText(R.string.ui_start), start, 0L, maxStart, preview) { value ->
                    val span = (end - start).coerceAtLeast(1000L)
                    start = value
                    if (end < start + 1000L) end = minOf(duration, start + span)
                }
                if (looping) MarkerRow(uiText(R.string.ui_end), end, start + 1000L, maxOf(duration, start + 1000L), preview) { end = it }
                OutlinedTextField(name, { name = it.take(64) }, singleLine = true,
                    label = { Text(uiText(R.string.ui_name_optional)) }, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (editing) GlassIconButton(onClick = { preview.pause(); confirm = true }) {
                        Icon(Icons.Rounded.DeleteOutline, uiText(R.string.ui_delete_moment_alt), tint = c.textSecondary)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text(uiText(R.string.ui_cancel), color = c.textSecondary) }
                    Button(onClick = {
                        vm.saveMoment(moment.copy(name = name.trim(), startMs = start, endMs = if (looping) end else null))
                        onClose()
                    }, colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.scaffoldBg)) {
                        Text(uiText(R.string.ui_save))
                    }
                }
            }
        }
    }
}

private fun preciseClock(ms: Long) = clock(ms) + "." + (ms % 1000L / 100L)

@Composable
private fun PreviewTransport(preview: MomentPreview, start: Long, end: Long?) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    var drag by remember { mutableStateOf<Long?>(null) }
    val duration = preview.duration
    val playing = preview.playing || preview.buffering
    Column(Modifier.fillMaxWidth().background(c.elevatedSurfaceBg, RoundedCornerShape(20.dp))
        .padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(uiText(R.string.ui_preview), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = c.textPrimary, fontSize = 14.sp)
            Text(preciseClock(drag ?: preview.position), color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (duration > 0L) Text("  /  " + clock(duration), fontSize = 13.sp, color = c.textSecondary)
        }
        if (duration > 0L) {
            Slider(value = (drag ?: preview.position).coerceIn(0L, duration).toFloat(),
                onValueChange = { drag = it.toLong() },
                onValueChangeFinished = {
                    drag?.let { preview.seek(it.coerceIn(0, duration - 1)) }
                    drag = null
                },
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent,
                    inactiveTrackColor = c.textSecondary.copy(alpha = .24f)),
                valueRange = 0f..duration.toFloat(), modifier = Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly) {
            GlassIconButton(onClick = { preview.seek((preview.now() - 5000L).coerceAtLeast(0L)) }) {
                Icon(Icons.Rounded.Replay5, uiText(R.string.ui_back_five_seconds), tint = c.textPrimary)
            }
            FilledIconButton(onClick = { if (playing) preview.pause() else preview.play() },
                modifier = Modifier.size(52.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.textPrimary, contentColor = c.dialogBg)) {
                if (preview.buffering) CircularProgressIndicator(Modifier.size(23.dp), color = c.dialogBg, strokeWidth = 2.dp)
                else Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) uiText(R.string.ui_pause_preview) else uiText(R.string.ui_play_preview), Modifier.size(30.dp))
            }
            GlassIconButton(onClick = { preview.seek(minOf(preview.now() + 5000L, duration - 1L)) },
                enabled = duration > 0L) {
                Icon(Icons.Rounded.Forward5, uiText(R.string.ui_forward_five_seconds), tint = c.textPrimary)
            }
        }
        TextButton(onClick = { preview.preview(start, end) }, modifier = Modifier.fillMaxWidth()) {
            Icon(if (end == null) Icons.Rounded.Replay else Icons.Rounded.Repeat, null, Modifier.size(17.dp), tint = accent)
            Spacer(Modifier.width(6.dp))
            Text(if (end == null) uiText(R.string.ui_play_from_start_mark) else "Preview loop  \u00b7  " + preciseClock(end - start),
                color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        preview.message?.let { Text(it, color = c.textSecondary, fontSize = 13.sp) }
    }
}

@Composable
private fun MarkerRow(
    label: String, time: Long, low: Long, high: Long, preview: MomentPreview, change: (Long) -> Unit
) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    fun set(value: Long) {
        preview.clearLoop()
        change(value.coerceIn(low, high))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = c.textSecondary, fontSize = 12.sp)
            Text(preciseClock(time), color = c.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        GlassIconButton(enabled = time > low, onClick = { set(time - 500L) }) {
            Icon(Icons.Rounded.Remove, uiText(R.string.ui_x1_half_a_second_earlier, label), tint = if (time > low) c.textPrimary else c.textTertiary)
        }
        GlassIconButton(enabled = time < high, onClick = { set(time + 500L) }) {
            Icon(Icons.Rounded.Add, uiText(R.string.ui_x1_half_a_second_later, label), tint = if (time < high) c.textPrimary else c.textTertiary)
        }
        val valid by remember(preview, low, high) { derivedStateOf { preview.position in low..high } }
        TextButton(enabled = valid, onClick = { set(preview.now()) },
            colors = ButtonDefaults.textButtonColors(contentColor = accent, disabledContentColor = c.textTertiary)) {
            Text(uiText(R.string.ui_set_here), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
}
