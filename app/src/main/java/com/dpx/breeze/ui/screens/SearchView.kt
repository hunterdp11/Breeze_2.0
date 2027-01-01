@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.R
import com.dpx.breeze.uiText
import com.dpx.breeze.ui.components.TrackHeart
import com.dpx.breeze.uiLabel

import com.dpx.breeze.ui.components.GlassIconButton

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import coil.compose.AsyncImage
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.YtmArtistItem
import com.dpx.breeze.data.YtmPlaylistItem
import com.dpx.breeze.ui.components.HomeShelfActionPill
import com.dpx.breeze.ui.components.MinimalAudioBars
import com.dpx.breeze.ui.components.TrackMenuContext
import com.dpx.breeze.ui.components.breezeTrackGesture
import com.dpx.breeze.ui.components.formatCompactDuration
import com.dpx.breeze.ui.theme.BreezeTheme

internal val LocalPlaybackHeight = androidx.compose.runtime.compositionLocalOf {
    androidx.compose.runtime.mutableIntStateOf(0)
}

// Read during layout so a sliding mini player does not recompose the lists.
@Composable
internal fun Modifier.abovePlaybackControls(hasSong: Boolean): Modifier {
    val controls = LocalPlaybackHeight.current
    val keyboard = WindowInsets.ime
    val navigation = WindowInsets.navigationBars
    return layout { measurable, constraints ->
        val dock = controls.intValue.takeIf { it > 0 }
            ?: ((if (hasSong) 147.dp else 75.dp).roundToPx() + navigation.getBottom(this))
        val bottom = maxOf(dock, keyboard.getBottom(this)).coerceAtMost(constraints.maxHeight)
        val height = constraints.maxHeight - bottom
        val child = measurable.measure(constraints.copy(minHeight = 0, maxHeight = height))
        layout(child.width, constraints.maxHeight) { child.placeRelative(0, 0) }
    }
}

private class SearchPrompt(val title: String, val query: String)

private val quickSearchPrompts = listOf(
    SearchPrompt("Late night", "Late Night"),
    SearchPrompt("Unplugged", "Acoustic Unplugged"),
    SearchPrompt("Lo-fi chill", "Lofi Chill"),
    SearchPrompt("90s Bollywood", "90s Bollywood"),
    SearchPrompt("Arijit Singh", "Arijit Singh"),
    SearchPrompt("The Weeknd", "The Weeknd"),
    SearchPrompt("Diljit Dosanjh", "Diljit Dosanjh"),
    SearchPrompt("Dua Lipa", "Dua Lipa")
).chunked(2)

@Composable
fun SearchResultsPane(
    query: String,
    lastSearchedQuery: String,
    isSearching: Boolean,
    results: List<MediaItem>,
    artists: List<YtmArtistItem> = emptyList(),
    playlists: List<YtmPlaylistItem> = emptyList(),
    recentSearches: List<String>,
    recentlyPlayed: List<MediaItem>,
    currentPlayingId: String?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    hasMiniPlayer: Boolean,
    onSelectPrompt: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onBrowseArtists: () -> Unit,
    onArtistClick: (YtmArtistItem) -> Unit = {},
    onPlaylistClick: (YtmPlaylistItem) -> Unit = {},
    onPlayTrack: (MediaItem) -> Unit,
    onPlayAll: (List<MediaItem>) -> Unit,
    onToggleLike: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onTrackLongClick: (MediaItem, TrackMenuContext) -> Unit = { _, _ -> },
    onClearQuery: () -> Unit
) {
    val colors = BreezeTheme.colors
    val landing = query.trim().length < 2 && results.isEmpty() && artists.isEmpty() && playlists.isEmpty() && !isSearching
    val bottomPad = if (hasMiniPlayer) 174.dp else 104.dp
    var expanded by remember(landing) { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val sections = remember(results.isNotEmpty(), artists.isNotEmpty(), playlists.isNotEmpty()) {
        buildList {
            add("All")
            if (results.isNotEmpty()) add("Songs")
            if (artists.isNotEmpty()) add("Artists")
            if (playlists.isNotEmpty()) add("Playlists")
        }
    }
    var filter by remember(lastSearchedQuery) { mutableStateOf("All") }
    val selected = if (filter in sections) filter else "All"
    LaunchedEffect(lastSearchedQuery, selected) {
        if (listState.canScrollBackward) listState.scrollToItem(0)
    }

    // Keep the landing rows for this search session only. Clearing a search can
    // reuse their measured layouts while the IME slides in. Hidden rows are unplaced.
    var visited by remember { mutableStateOf(false) }
    if (landing && !visited) SideEffect { visited = true }
    Box(Modifier.fillMaxSize()) {
        if (landing || visited) {
            val landingState = rememberLazyListState()
            LaunchedEffect(landing) {
                if (!landing && landingState.canScrollBackward) landingState.scrollToItem(0)
            }
            BreezeLazyColumn(
                state = landingState,
                modifier = Modifier.fillMaxSize().layout { measurable, constraints ->
                    if (landing) {
                        val child = measurable.measure(constraints)
                        layout(child.width, child.height) { child.place(0, 0) }
                    } else layout(constraints.maxWidth, constraints.maxHeight) { }
                }.abovePlaybackControls(hasMiniPlayer),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
            ) {
                item(key = "artist_directory") {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.cardBg)
                        .clickable(onClick = onBrowseArtists).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(uiText(R.string.artist_browse), Modifier.weight(1f), color = colors.textPrimary,
                            fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Rounded.ChevronRight, null, tint = BreezeTheme.accentText)
                    }
                }
                if (recentSearches.isNotEmpty()) {
                    item(key = "history_title") {
                        SearchSectionHeader(uiText(R.string.ui_recent_searches), trailing = {
                            androidx.compose.material3.TextButton(onClick = onClearRecentSearches) {
                                Text(uiText(R.string.ui_clear_all), color = BreezeTheme.accentText, fontWeight = FontWeight.SemiBold)
                            }
                        })
                    }
                    items(if (expanded) recentSearches else recentSearches.take(3), contentType = { "term" }) { term ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onSelectPrompt(term) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.History, null, Modifier.size(34.dp).background(colors.cardBg, CircleShape)
                                .padding(8.dp), tint = colors.textSecondary)
                            Text(term, Modifier.weight(1f).padding(horizontal = 12.dp), color = colors.textPrimary,
                                fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            GlassIconButton(onClick = { onRemoveRecentSearch(term) }) {
                                Icon(Icons.Rounded.Close, uiText(R.string.ui_remove_x1, term), Modifier.size(18.dp), tint = colors.textSecondary)
                            }
                        }
                    }
                    if (recentSearches.size > 3) {
                        item(key = "expand_history") {
                            Text(if (expanded) uiText(R.string.ui_show_less) else uiText(R.string.ui_show_all_searches),
                                Modifier.clip(CircleShape).clickable { expanded = !expanded }.padding(vertical = 12.dp, horizontal = 4.dp),
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = BreezeTheme.accentText)
                        }
                    }
                }
                item(key = "browse_title") {
                    Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) { SearchSectionHeader(uiText(R.string.ui_explore)) }
                }
                items(quickSearchPrompts, contentType = { "prompt_pair" }) { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        pair.forEach { prompt ->
                            Box(Modifier.weight(1f).clickable { onSelectPrompt(prompt.query) }
                                .heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                                Text(uiLabel(prompt.title), color = colors.textPrimary, fontSize = 15.sp,
                                    lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }

                if (recentlyPlayed.isNotEmpty()) {
                    item(key = "quick_replay_block") {
                        val preview = recentlyPlayed.take(5)
                        Column {
                            SearchSectionHeader(label = uiText(R.string.ui_recently_played))
                            Spacer(modifier = Modifier.height(10.dp))
                            SearchTrackGroupCard(
                                tracks = preview,
                                currentPlayingId = currentPlayingId,
                                isPlaying = landing && isPlaying,
                                likedIds = likedIds,
                                onPlayTrack = onPlayTrack,
                                onToggleLike = onToggleLike,
                                onAddToPlaylist = onAddToPlaylist,
                                onTrackLongClick = { onTrackLongClick(it, TrackMenuContext.HISTORY) }
                            )
                        }
                    }
                }
            }
        }
        if (!landing) BreezeLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = bottomPad)
        ) {
            when {

                isSearching && results.isEmpty() && artists.isEmpty() && playlists.isEmpty() -> {
                    item(key = "search_skeleton") {
                        SearchLoadingSkeleton()
                    }
                }

                !isSearching && results.isEmpty() && artists.isEmpty() && playlists.isEmpty() && lastSearchedQuery.isNotBlank() -> {
                    item(key = "search_empty") {
                        SearchEmptyState(
                            searchedQuery = lastSearchedQuery,
                            onClear = onClearQuery
                        )
                    }
                }

                results.isNotEmpty() || artists.isNotEmpty() || playlists.isNotEmpty() -> {
                    if (sections.size > 2) {
                        item(key = "result_filters") {
                            LazyRow(Modifier.padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(sections, key = { it }) { name ->
                                    GlassFilterPill(uiLabel(name), name == selected) { filter = name }
                                }
                            }
                        }
                    }
                    val showArtists = artists.isNotEmpty() && (selected == "All" || selected == "Artists")
                    val showPlaylists = playlists.isNotEmpty() && (selected == "All" || selected == "Playlists")
                    val showSongs = results.isNotEmpty() && (selected == "All" || selected == "Songs")
                    val term = lastSearchedQuery.ifBlank { query }.trim()
                    val artistFirst = showArtists && (!showSongs || artists.first().name.contains(term, true) ||
                        term.contains(artists.first().name, true))

                    if (artistFirst) item(key = "artists") {
                        SearchArtistsShelf(artists, onArtistClick, 22.dp)
                    }
                    if (showSongs) {
                        val song = results.first()
                        item(key = "top_result_" + song.id) {
                            SearchTopResultCard(
                                song, currentPlayingId == song.id, currentPlayingId == song.id && isPlaying,
                                song.id in likedIds, onPlay = { onPlayTrack(song) },
                                onToggleLike = { onToggleLike(song) },
                                onAddToPlaylist = { onAddToPlaylist(song) },
                                onLongClick = { onTrackLongClick(song, TrackMenuContext.SEARCH) }
                            )
                        }
                    }
                    if (showArtists && !artistFirst) item(key = "artists") {
                        SearchArtistsShelf(artists, onArtistClick, 22.dp)
                    }
                    if (showPlaylists) item(key = "playlists") {
                        SearchPlaylistsShelf(playlists, onPlaylistClick, 22.dp)
                    }
                    if (showSongs && results.size > 1) {
                        item(key = "more_tracks_header") {
                            SearchSectionHeader(uiText(R.string.ui_more_songs), trailing = {
                                HomeShelfActionPill(uiText(R.string.ui_play_all), Icons.Rounded.PlayArrow) { onPlayAll(results) }
                            })
                            Spacer(Modifier.height(8.dp))
                        }
                        items(count = results.size - 1, key = { "song_" + results[it + 1].id + "_" + it },
                            contentType = { "song" }) { index ->
                            val song = results[index + 1]
                            val current = currentPlayingId == song.id
                            SearchTrackRow(
                                song, current, current && isPlaying, song.id in likedIds,
                                onClick = { onPlayTrack(song) },
                                onLongClick = { onTrackLongClick(song, TrackMenuContext.SEARCH) },
                                onToggleLike = { onToggleLike(song) },
                                onAddToPlaylist = { onAddToPlaylist(song) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchArtistsShelf(
    artists: List<YtmArtistItem>,
    onArtistClick: (YtmArtistItem) -> Unit,
    bottomPad: androidx.compose.ui.unit.Dp
) {
    val colors = BreezeTheme.colors
    val palette = BreezeTheme.palette
    Column(modifier = Modifier.padding(bottom = bottomPad)) {
        SearchSectionHeader(label = "Artists")
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(
                items = artists,
                key = { "search_artist_${it.id}" },
                contentType = { "search_artist" }
            ) { artist ->
                Column(
                    modifier = Modifier
                        .width(96.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onArtistClick(artist) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        modifier = Modifier.size(92.dp),
                        shape = CircleShape,
                        color = colors.elevatedSurfaceBg
                    ) {
                        if (!artist.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(artist.thumbnailUrl, sizePx = 240),
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = artist.name,
                                    tint = palette.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = artist.name,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchPlaylistsShelf(
    playlists: List<YtmPlaylistItem>,
    onPlaylistClick: (YtmPlaylistItem) -> Unit,
    bottomPad: androidx.compose.ui.unit.Dp
) {
    val colors = BreezeTheme.colors
    val palette = BreezeTheme.palette
    Column(modifier = Modifier.padding(bottom = bottomPad)) {
        SearchSectionHeader(label = "Playlists")
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = playlists,
                key = { "search_pl_${it.id}" },
                contentType = { "search_playlist" }
            ) { playlist ->
                Column(
                    modifier = Modifier
                        .width(144.dp)
                        .clickable { onPlaylistClick(playlist) }
                ) {
                    Surface(
                        modifier = Modifier.size(144.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = colors.elevatedSurfaceBg
                    ) {
                        if (!playlist.thumbnailUrl.isNullOrBlank()) {
                            AlbumImage(
                                model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(playlist.thumbnailUrl, sizePx = 300),
                                contentDescription = playlist.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = playlist.title,
                                    tint = palette.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = playlist.title,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 19.sp
                    )
                    Text(
                        text = playlist.trackCountText ?: playlist.author,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(
    label: String,
    trailingText: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = BreezeTheme.colors
    val accentText = BreezeTheme.accentText
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.55).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        } else if (!trailingText.isNullOrEmpty() && onTrailingClick != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                color = accentText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun SearchTopResultCard(
    song: MediaItem,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val primary = BreezeTheme.palette.primary
    val wash = remember(primary, c.isDark) {
        Brush.linearGradient(listOf(primary.copy(alpha = if (c.isDark) 0.17f else 0.11f), Color.Transparent))
    }
    val duration = remember(song.duration) { formatCompactDuration(song.duration) }
    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp)
        .clip(RoundedCornerShape(26.dp)).background(c.cardBg).background(wash)
        .breezeTrackGesture(onPlay, onLongClick).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumImage(model = rememberBreezeImageRequest(song.artUri, 288), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.size(92.dp)
                    .clip(RoundedCornerShape(18.dp)).background(c.elevatedSurfaceBg))
            Spacer(Modifier.width(15.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (isPlaying) uiText(R.string.ui_now_playing) else uiText(R.string.ui_top_result), color = accent,
                    fontSize = 10.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                Text(song.title, color = c.textPrimary, fontSize = 20.sp, lineHeight = 23.sp,
                    letterSpacing = (-0.5).sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                SongDetails(song.artist, duration)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(CircleShape).background(c.textPrimary)
                .clickable(onClick = onPlay).heightIn(min = 48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (isCurrent) MinimalAudioBars(color = c.scaffoldBg, isAnimating = isPlaying)
                else Icon(Icons.Rounded.PlayArrow, null, tint = c.scaffoldBg, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isPlaying) uiText(R.string.ui_playing_alt) else uiText(R.string.ui_play), color = c.scaffoldBg,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(12.dp))
            SongActions(song.id, isLiked, onToggleLike, onAddToPlaylist)
        }
    }
}

@Composable
private fun SongDetails(artist: String, duration: String) {
    val secondary = BreezeTheme.colors.textSecondary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(artist, Modifier.weight(1f, fill = false), color = secondary, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (duration.isNotEmpty()) {
            Text(if (artist.isBlank()) duration else "  \u00b7  $duration",
                color = secondary, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun SongActions(trackId: String, liked: Boolean, toggle: () -> Unit, add: () -> Unit) {
    val color = BreezeTheme.colors.textSecondary
    GlassIconButton(onClick = toggle) {
        TrackHeart(trackId, liked, tint = if (liked) Color(0xFFE44D68) else color,
            modifier = Modifier.size(21.dp))
    }
    GlassIconButton(onClick = add) {
        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, uiText(R.string.ui_add_to_playlist_alt), tint = color)
    }
}

@Composable
private fun SearchTrackGroupCard(
    tracks: List<MediaItem>,
    currentPlayingId: String?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    onPlayTrack: (MediaItem) -> Unit,
    onToggleLike: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onTrackLongClick: (MediaItem) -> Unit = {}
) {
    val colors = BreezeTheme.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.cardBg,
        border = BorderStroke(0.9.dp, colors.borderSubtle),
        shadowElevation = if (colors.isDark || BreezeTheme.batterySaver) 0.dp else 2.dp
    ) {
        Column(Modifier.padding(start = 10.dp)) {
            tracks.forEachIndexed { index, song ->
                val isCurrent = currentPlayingId == song.id
                SearchTrackRow(
                    song = song,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && isPlaying,
                    isLiked = song.id in likedIds,
                    onClick = { onPlayTrack(song) },
                    onLongClick = { onTrackLongClick(song) },
                    onToggleLike = { onToggleLike(song) },
                    onAddToPlaylist = { onAddToPlaylist(song) }
                )
                if (index < tracks.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 74.dp, end = 12.dp),
                        color = colors.divider,
                        thickness = 0.7.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchTrackRow(
    song: MediaItem,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val accentText = BreezeTheme.accentText
    val durText = remember(song.duration) { formatCompactDuration(song.duration) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isCurrent) palette.primary.copy(alpha = if (colors.isDark) 0.11f else 0.065f)
                else Color.Transparent
            )
            .breezeTrackGesture(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.elevatedSurfaceBg)
        ) {
            AlbumImage(
                model = com.dpx.breeze.ui.components.rememberBreezeImageRequest(song.artUri, sizePx = 160),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    MinimalAudioBars(
                        color = Color.White,
                        isAnimating = isPlaying,
                        barWidth = 2.2.dp,
                        maxHeight = 13.dp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) accentText else colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp
            )
            Spacer(modifier = Modifier.height(2.5.dp))
            SongDetails(song.artist, durText)
        }
        SongActions(song.id, isLiked, onToggleLike, onAddToPlaylist)
    }
}

@Composable
private fun SearchLoadingSkeleton() {
    val colors = BreezeTheme.colors
    val pulseAlphaState = if (BreezeTheme.batterySaver) {
        null
    } else {
        rememberInfiniteTransition(label = "search_skeleton_pulse").animateFloat(
            initialValue = 0.35f,
            targetValue = 0.78f,
            animationSpec = infiniteRepeatable(
                animation = tween(750, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "skeleton_alpha"
        )
    }
    val shimmerFill = colors.elevatedSurfaceBg

    // Draw the same two placeholder cards as a single display list. Only layer
    // opacity changes while waiting for the catalog.
    Canvas(Modifier.fillMaxWidth().height(555.dp).graphicsLayer {
        alpha = pulseAlphaState?.value ?: .55f
    }) {
        val unit = 1.dp.toPx()
        val w = size.width / unit
        val border = Stroke(.9f * unit)
        fun rect(x: Float, y: Float, width: Float, height: Float, radius: Float, color: Color) {
            val left = if (layoutDirection == LayoutDirection.Ltr) x else w - x - width
            drawRoundRect(color, Offset(left * unit, y * unit),
                Size(width.coerceAtLeast(0f) * unit, height * unit), CornerRadius(radius * unit))
        }
        fun card(y: Float, h: Float) {
            rect(0f, y, w, h, 20f, colors.cardBg)
            drawRoundRect(colors.borderSubtle, Offset(.45f, y + .45f) * unit,
                Size((w - .9f).coerceAtLeast(0f) * unit, (h - .9f) * unit),
                CornerRadius(19.55f * unit), style = border)
        }
        card(0f, 186f)
        rect(14f, 47f, 92f, 92f, 15f, shimmerFill)
        val textWidth = (w - 134f).coerceAtLeast(0f)
        rect(120f, 62f, minOf(64f, textWidth), 14f, 7f, shimmerFill)
        rect(120f, 84f, textWidth * .72f, 18f, 6f, shimmerFill)
        rect(120f, 110f, textWidth * .45f, 14f, 6f, shimmerFill)
        card(202f, 353f)
        repeat(5) { index ->
            val y = 202f + index * 70.7f
            rect(12f, y + 10f, 50f, 50f, 12f, shimmerFill)
            rect(74f, y + 19.5f, (w - 86f) * .65f, 14f, 5f, shimmerFill)
            rect(74f, y + 39.5f, (w - 86f) * .42f, 11f, 5f, shimmerFill)
            if (index < 4) rect(74f, y + 70f, w - 86f, .7f, 0f, colors.divider)
        }
    }
}

@Composable
private fun SearchEmptyState(
    searchedQuery: String,
    onClear: () -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val accentText = BreezeTheme.accentText
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 56.dp, bottom = 32.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(60.dp),
            shape = CircleShape,
            color = palette.primary.copy(alpha = if (colors.isDark) 0.14f else 0.10f),
            border = BorderStroke(0.9.dp, palette.primary.copy(alpha = 0.22f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = accentText,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = uiText(R.string.ui_no_matches_found),
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = uiText(R.string.ui_nothing_matched_x1_try_another_song_or_artist, searchedQuery),
            color = colors.textSecondary,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
        Surface(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onClear),
            shape = CircleShape,
            color = colors.chipIdleBg,
            border = BorderStroke(0.8.dp, colors.borderSubtle)
        ) {
            Text(
                text = uiText(R.string.ui_clear_search_alt),
                color = colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}
