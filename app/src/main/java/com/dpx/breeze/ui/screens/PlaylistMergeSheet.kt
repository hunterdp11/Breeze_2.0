package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyColumn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.R
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.PlaylistMixer
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.uiLabel
import com.dpx.breeze.uiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class MixSource(val id: String, val title: String, val songs: List<MediaItem>, val smart: Boolean = false)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistMergeSheet(viewModel: MainViewModel, dismiss: () -> Unit) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    // Freeze this session's inputs so saving one result cannot change the other.
    val sources = remember {
        buildList {
            viewModel.playlists.value.forEach { add(MixSource(it.id, it.name, it.songs)) }
            viewModel.smartPlaylists.value.forEach {
                add(MixSource("smart:" + it.type.name, uiLabel(it.title), it.songs, true))
            }
        }.filter { it.songs.isNotEmpty() }
    }
    var selected by remember { mutableStateOf(emptyList<MixSource>()) }
    var preview by remember { mutableStateOf(false) }
    var fresh by remember { mutableStateOf(false) }
    var merged by remember { mutableStateOf<List<MediaItem>?>(null) }
    var discoveries by remember { mutableStateOf<List<MediaItem>?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(emptySet<Boolean>()) }
    val tracks = if (fresh) discoveries else merged
    LaunchedEffect(preview, fresh, retry) {
        if (!preview || tracks != null) return@LaunchedEffect
        val groups = selected.map { it.songs }
        if (fresh) discoveries = viewModel.freshPlaylist(groups)
        else merged = withContext(Dispatchers.Default) { PlaylistMixer.merge(groups) }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.scaffoldBg,
        contentColor = colors.textPrimary
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (preview) IconButton(onClick = { preview = false; fresh = false }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, uiText(R.string.ui_back))
                }
                Text(uiText(R.string.merge_title), Modifier.weight(1f), fontSize = 23.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                IconButton(onClick = dismiss) { Icon(Icons.Rounded.Close, uiText(R.string.ui_close)) }
            }
            if (!preview) {
                Text(uiText(if (sources.size < 2) R.string.merge_short else R.string.merge_hint),
                    color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                BreezeLazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (smart in listOf(false, true)) {
                        val group = sources.filter { it.smart == smart }
                        if (group.isEmpty()) continue
                        item {
                            Text(uiText(if (smart) R.string.ui_smart_mixes else R.string.ui_playlists),
                                fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
                        }
                        items(group, key = { it.id }) { source ->
                            val checked = source in selected
                            MixRow(source.title, trackCount(source.songs.size), source.songs.first().artUri,
                                Modifier.clip(RoundedCornerShape(16.dp))
                                    .background(if (checked) accent.copy(alpha = 0.12f) else colors.cardBg)
                                    .toggleable(checked, role = Role.Checkbox) {
                                        selected = if (it) selected + source else selected - source
                                        merged = null
                                        discoveries = null
                                        saved = emptySet()
                                    }.padding(horizontal = 12.dp)) {
                                Box(Modifier.size(24.dp).background(
                                    if (checked) accent else colors.borderSubtle, CircleShape), Alignment.Center) {
                                    if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(17.dp), tint = colors.scaffoldBg)
                                }
                            }
                        }
                    }
                }
            } else {
                Row(Modifier.padding(vertical = 8.dp).fillMaxWidth().clip(CircleShape)
                    .background(colors.cardBg).padding(4.dp)) {
                    for (option in listOf(false, true)) {
                        val active = fresh == option
                        Box(Modifier.weight(1f).clip(CircleShape)
                            .background(if (active) colors.textPrimary else colors.cardBg)
                            .clickable { fresh = option }.heightIn(min = 44.dp).padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center) {
                            Text(uiText(if (option) R.string.merge_fresh else R.string.merge_original),
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = if (active) colors.scaffoldBg else colors.textSecondary)
                        }
                    }
                }
                Text(uiText(if (fresh) R.string.merge_discover_hint else R.string.merge_preview_hint, PlaylistMixer.LIMIT),
                    color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                if (tracks.isNullOrEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        if (tracks == null) CircularProgressIndicator(color = accent)
                        else Text(uiText(R.string.ui_no_tracks_available_yet), color = colors.textSecondary)
                    }
                } else key(fresh) {
                    BreezeLazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                        items(tracks, key = { it.id }) { MixRow(it.title, it.artist, it.artUri) }
                    }
                }
            }
            val label = when {
                !preview -> uiText(R.string.ui_continue) + "  ·  " + selected.size
                fresh in saved -> uiText(R.string.ui_saved)
                tracks == null -> uiText(R.string.ui_save_as_playlist_alt)
                tracks.isEmpty() -> uiText(R.string.ui_retry)
                else -> uiText(R.string.ui_save) + "  ·  " + trackCount(tracks.size)
            }
            Button(
                enabled = if (preview) tracks != null && fresh !in saved else selected.size >= 2,
                onClick = {
                    when {
                        !preview -> preview = true
                        tracks.isNullOrEmpty() -> { discoveries = null; merged = null; retry++ }
                        else -> naming = true
                    }
                },
                modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth().heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.textPrimary,
                    contentColor = colors.scaffoldBg, disabledContainerColor = colors.cardBg,
                    disabledContentColor = colors.textSecondary)
            ) { Text(label, fontWeight = FontWeight.Bold) }
        }
    }
    if (naming && !tracks.isNullOrEmpty()) {
        PlaylistNameDialog(uiText(R.string.ui_save_as_playlist_alt), "", uiText(R.string.ui_save),
            onDismiss = { naming = false },
            onConfirm = { name ->
                if (fresh !in saved) {
                    viewModel.saveSmartPlaylistToLibrary(name, tracks)
                    saved = saved + fresh
                }
                naming = false
                if (saved.size == 2) dismiss()
            })
    }
}

@Composable
private fun MixRow(title: String, caption: String, art: String?, modifier: Modifier = Modifier,
                   trailing: @Composable () -> Unit = {}) {
    val colors = BreezeTheme.colors
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(11.dp)).background(colors.borderSubtle), Alignment.Center) {
            if (art.isNullOrEmpty()) Icon(Icons.Rounded.MusicNote, null)
            else AlbumImage(rememberBreezeImageRequest(art), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(caption, fontSize = 13.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}
