package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.R
import com.dpx.breeze.uiText

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.WrappedPeriodStats
import com.dpx.breeze.data.WrappedScope
import com.dpx.breeze.ui.components.controlGlass
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.ui.components.breezeTrackGesture
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val Ink = Color(0xFF101014)
private val Paper = Color(0xFFFAF8F3)
private val Muted = Color(0xFFB7B6BF)
private val Panel = Color(0xFF212126)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WrappedScreen(
    stats: WrappedPeriodStats,
    selectedScope: WrappedScope,
    hasCareerData: Boolean,
    onSelectScope: (WrappedScope) -> Unit,
    onPlayTrack: (MediaItem) -> Unit,
    onTrackLongClick: (MediaItem) -> Unit = {},
    onSaveReplayPlaylist: (String, List<MediaItem>) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pager = key(selectedScope) {
        rememberPagerState(initialPage = 0, pageCount = { Edition.entries.size })
    }
    val current = Edition.entries[pager.currentPage]
    val tint = Color(current.tint)
    var sharing by remember { mutableStateOf(false) }
    val saved = remember { mutableStateListOf<String>() }
    val editionKey = remember(stats) { stats.defaultPlaylistName + stats.playlistTracks.map { it.id } }
    // Hold only the two most recent prints for back-and-forth swipes.
    val posters = remember(stats) { android.util.LruCache<Edition, Bitmap>(2) }
    val ready = selectedScope == stats.scope

    fun goTo(index: Int) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (index >= pager.pageCount) onClose()
        else if (index >= 0) scope.launch { pager.animateScrollToPage(index) }
    }

    Column(
        Modifier.fillMaxSize().background(Ink).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Breeze Wrapped", Modifier.weight(1f), color = Paper, fontSize = 22.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
                IconButton(onClick = onClose) {
                    // Wrapped always uses a dark canvas, including in the light app theme.
                    val finish = if (BreezeTheme.glassEnabled) remember { Modifier.controlGlass(dark = true) }
                        else Modifier.background(Panel, CircleShape)
                    Box(Modifier.size(36.dp).then(finish), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, uiText(R.string.ui_close_wrapped), Modifier.size(19.dp), tint = Paper)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(Panel).selectableGroup().padding(4.dp)) {
                WrappedScope.entries.forEach { period ->
                    val selected = selectedScope == period
                    Box(
                        Modifier.weight(1f).clip(CircleShape).background(if (selected) Paper else Color.Transparent)
                            .selectable(selected, role = Role.Tab, onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (selected) scope.launch { pager.scrollToPage(0) }
                                else onSelectScope(period)
                            }).heightIn(min = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(when (period) {
                            WrappedScope.WEEKLY -> uiText(R.string.ui_weekly)
                            WrappedScope.YEARLY -> uiText(R.string.ui_yearly)
                            WrappedScope.ALL_TIME -> uiText(R.string.ui_all_time)
                        }, color = if (selected) Ink else Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Edition.entries.forEachIndexed { index, page ->
                    val selected = page == current
                    Box(
                        Modifier.weight(1f).height(32.dp).semantics { contentDescription = page.label }
                            .selectable(selected, role = Role.Tab, onClick = { goTo(index) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.fillMaxWidth().height(4.dp).background(if (selected) tint else Color(0xFF39393F), CircleShape))
                    }
                }
            }
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth().pointerInput(pager) {
                detectTapGestures { offset ->
                    if (offset.x > size.width * 0.8f) goTo(pager.currentPage + 1)
                    else if (offset.x < size.width * 0.2f) goTo(pager.currentPage - 1)
                }
            },
            verticalAlignment = Alignment.Top
        ) { index ->
            val page = Edition.entries[index]
            val accent = Color(page.tint)
            val empty = stats.isEmpty || (page == Edition.SONGS && stats.topTracks.isEmpty()) ||
                (page == Edition.ARTISTS && stats.topArtists.isEmpty())
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                if (!ready) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
                } else if (empty) {
                    Column(Modifier.fillMaxWidth().breezeVerticalScroll(rememberScrollState(), 490.dp)
                        .padding(horizontal = 22.dp, vertical = 24.dp)) {
                        Icon(Icons.Rounded.MusicNote, null, Modifier.size(68.dp).background(accent, CircleShape).padding(16.dp), tint = Ink)
                        Spacer(Modifier.height(24.dp))
                        Text(page.label, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Paper)
                        Text(uiText(R.string.ui_listen_to_a_few_songs_to_build_your_recap_for_this_period),
                            Modifier.padding(vertical = 14.dp), color = Muted, fontSize = 16.sp)
                        if (selectedScope != WrappedScope.ALL_TIME && hasCareerData) {
                            TextButton(onClick = { onSelectScope(WrappedScope.ALL_TIME) }) {
                                Text(uiText(R.string.ui_see_all_time_wrapped), color = accent)
                            }
                        }
                    }
                } else key(stats, page) {
                    val poster by produceState<Bitmap?>(posters.get(page)) {
                        if (value == null) {
                            val print = renderEdition(context.applicationContext, stats, page)
                            posters.put(page, print)
                            value = print
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().breezeVerticalScroll(rememberScrollState(), 490.dp)
                            .padding(start = 18.dp, end = 18.dp, bottom = 32.dp)
                    ) {
                        val art = poster
                        Box(Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(24.dp)).background(Panel),
                            contentAlignment = Alignment.Center) {
                            if (art == null) CircularProgressIndicator(color = accent)
                            else Image(remember(art) { art.asImageBitmap() }, page.label + ". " + page.summary(stats),
                                Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (stats.playlistTracks.isNotEmpty() && (page == Edition.SONGS || page == Edition.PASS)) {
                                val isSaved = editionKey in saved
                                Surface(
                                    modifier = Modifier.weight(1f), shape = CircleShape, color = Panel,
                                    onClick = {
                                        if (!isSaved) {
                                            onSaveReplayPlaylist(stats.defaultPlaylistName, stats.playlistTracks)
                                            saved.add(editionKey)
                                        }
                                    }
                                ) {
                                    Row(Modifier.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center) {
                                        Icon(if (isSaved) Icons.AutoMirrored.Rounded.PlaylistAddCheck else Icons.AutoMirrored.Rounded.PlaylistAdd,
                                            null, tint = Paper)
                                        Text(if (isSaved) uiText(R.string.ui_saved) else uiText(R.string.ui_save_mix), Modifier.padding(start = 6.dp),
                                            fontWeight = FontWeight.Bold, color = Paper, fontSize = 14.sp)
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f), shape = CircleShape, color = accent,
                                enabled = !sharing && art != null,
                                onClick = {
                                    if (art != null && !sharing) {
                                        sharing = true
                                        scope.launch {
                                            try {
                                                shareEdition(context, page, stats, art)
                                            } catch (cancel: CancellationException) {
                                                throw cancel
                                            } catch (_: Exception) {
                                                Toast.makeText(context, uiText(R.string.ui_could_not_share_this_recap), Toast.LENGTH_SHORT).show()
                                            } finally {
                                                sharing = false
                                            }
                                        }
                                    }
                                }
                            ) {
                                Row(Modifier.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center) {
                                    Icon(Icons.Rounded.IosShare, null, Modifier.size(20.dp), tint = Ink)
                                    Text(if (sharing) uiText(R.string.ui_preparing) else uiText(R.string.ui_share), Modifier.padding(start = 8.dp),
                                        color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        when (page) {
                            Edition.TIME -> ListeningWeek(stats, accent)
                            Edition.SONGS, Edition.ARTISTS -> ChartDetails(page, stats, onPlayTrack, onTrackLongClick)
                            Edition.SIGNATURE -> SignatureDetails(stats, accent)
                            Edition.PASS -> Text(stats.archetype.summary, color = Muted, fontSize = 16.sp, lineHeight = 23.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningWeek(stats: WrappedPeriodStats, accent: Color) {
    Text(uiText(R.string.ui_this_week), color = Paper, fontWeight = FontWeight.Bold, fontSize = 21.sp)
    Text("" + stats.activeDaysCount + (" " + uiText(R.string.ui_of_7_days_active)), color = Muted, fontSize = 14.sp)
    val max = (stats.weeklyDayMs.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        stats.weeklyDayMs.forEachIndexed { index, elapsedMs ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(9.dp)).background(Panel)
                    .semantics { contentDescription = uiText(R.string.ui_x1_minutes, (elapsedMs / 60_000L).toInt()) }, contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(elapsedMs.toFloat() / max)
                        .background(if (index == stats.highlightDayIndex) accent else Paper, RoundedCornerShape(9.dp)))
                }
                Text("MTWTFSS"[index].toString(), Modifier.padding(top = 8.dp), color = Muted, fontSize = 13.sp)
            }
        }
    }
    if (stats.scope != WrappedScope.WEEKLY) {
        Text((uiText(R.string.ui_your_total_listening_time_equals) + " ") + stats.fullDaysLabel + (" " + uiText(R.string.ui_days)),
            Modifier.padding(top = 16.dp), color = Muted)
    }
}

@Composable
private fun SignatureDetails(stats: WrappedPeriodStats, accent: Color) {
    val rank = stats.rankProgress
    Text(stats.archetype.summary, color = Paper, fontSize = 17.sp, lineHeight = 24.sp)
    Text(stats.avgMinutesPerPlayLabel + " per play  \u00b7  " + stats.totalStreams + (" " + uiText(R.string.ui_streams_alt)),
        Modifier.padding(vertical = 12.dp), color = Muted)
    LinearProgressIndicator(progress = { rank.progress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp), color = accent, trackColor = Panel)
    Text(rank.next?.let { "" + rank.minutesToNext + (" " + uiText(R.string.ui_minutes_to) + " ") + it.title } ?: uiText(R.string.ui_highest_level_reached),
        Modifier.padding(top = 10.dp), color = accent, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ChartDetails(
    page: Edition, stats: WrappedPeriodStats, onPlay: (MediaItem) -> Unit, onHold: (MediaItem) -> Unit
) {
    val songs = page == Edition.SONGS
    Text(if (songs) uiText(R.string.ui_play_your_top_songs) else uiText(R.string.ui_artist_breakdown), color = Paper,
        fontWeight = FontWeight.Bold, fontSize = 21.sp)
    Spacer(Modifier.height(8.dp))
    repeat(if (songs) stats.topTracks.size else stats.topArtists.size) { i ->
        val song = if (songs) stats.topTracks[i] else null
        val artist = if (!songs) stats.topArtists[i] else null
        val gesture = if (song != null) Modifier.breezeTrackGesture({ onPlay(song.item) }, { onHold(song.item) }) else Modifier
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(gesture).padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text((i+1).toString(), Modifier.width(26.dp), color = Color(page.tint), fontWeight = FontWeight.Bold)
            AlbumImage(rememberBreezeImageRequest(song?.item?.artUri ?: artist?.sampleArtUri, 150), null,
                Modifier.size(48.dp).clip(if (songs) RoundedCornerShape(10.dp) else CircleShape).background(Panel),
                contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(song?.cleanTitle ?: artist?.name.orEmpty(), color = Paper, fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song?.cleanArtist ?: ("" + artist?.sharePercent + "% of plays"), color = Muted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text((song?.playCount ?: artist?.playCount).toString(), color = Paper, fontWeight = FontWeight.SemiBold)
            if (songs) Icon(Icons.Rounded.PlayArrow, null, Modifier.padding(start = 6.dp).size(20.dp), tint = Paper)
        }
    }
}
