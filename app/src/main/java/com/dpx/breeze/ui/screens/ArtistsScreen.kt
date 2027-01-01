package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyGrid
import com.dpx.breeze.ui.components.ArtworkMotion
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.dpx.breeze.ui.components.GlassActionPill
import com.dpx.breeze.ui.components.GlassIconButton
import com.dpx.breeze.ui.components.rememberControlGlass
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import coil.compose.AsyncImage
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.R
import com.dpx.breeze.data.*
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.uiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun ArtistsScreen(viewModel: MainViewModel, motion: ArtworkMotion? = null) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val focus = LocalFocusManager.current
    val currentMedia by viewModel.currentMediaItem.collectAsState()
    val followed by viewModel.followedArtists.collectAsState()
    val ids = remember(followed) { followed.mapTo(hashSetOf()) { it.id } }
    var query by rememberSaveable { mutableStateOf("") }
    var following by rememberSaveable { mutableStateOf(false) }
    var language by rememberSaveable { mutableStateOf(viewModel.musicLanguage.value) }
    val browser by produceState<ArtistDirectory.Browser?>(null, viewModel) {
        value = viewModel.artistBrowser()
    }
    val term = query.trim()
    var remote by remember(term) { mutableStateOf(emptyList<YtmArtistItem>()) }
    var loading by remember(term) { mutableStateOf(term.length >= 2) }
    LaunchedEffect(term) {
        if (term.length < 2) return@LaunchedEffect
        delay(320)
        try { remote = viewModel.searchFavoriteArtists(term) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { remote = emptyList() }
        finally { loading = false }
    }
    val shown = remember(term, language, browser, followed, remote, following) {
        when {
            term.isNotEmpty() -> browser?.matches(term, followed, remote).orEmpty()
            following -> followed
            else -> browser?.artists(language).orEmpty()
        }
    }
    val list = rememberLazyGridState()
    LaunchedEffect(term, following, language) { list.scrollToItem(0) }
    val back = {
        if (query.isNotEmpty()) { query = ""; focus.clearFocus() }
        else viewModel.showArtists(false)
    }
    BackHandler(onBack = back)
    val wash = lerp(c.scaffoldBg, BreezeTheme.palette.primary, if (c.isDark) 0.14f else 0.08f)
    val overlap = if (BreezeTheme.glassEnabled && !BreezeTheme.batterySaver) 44.dp else 0.dp
    val controls = LocalPlaybackHeight.current
    val density = LocalDensity.current
    val navigation = WindowInsets.navigationBars
    val ime = WindowInsets.ime
    val hasSong = currentMedia != null
    // Reserve space after the final row, keeping the live grid behind both glass surfaces.
    val gridPadding = remember(controls, density, navigation, ime, hasSong, overlap) {
        object : PaddingValues by PaddingValues(horizontal = 18.dp) {
            override fun calculateTopPadding() = overlap + 6.dp
            override fun calculateBottomPadding() = with(density) {
                val dock = controls.intValue.takeIf { it > 0 }
                    ?: ((if (hasSong) 147.dp else 75.dp).roundToPx() + navigation.getBottom(this))
                maxOf(dock, ime.getBottom(this)).toDp() + 16.dp
            }
        }
    }
    Column(Modifier.fillMaxSize().background(c.scaffoldBg)
        .background(Brush.verticalGradient(listOf(wash, c.scaffoldBg), endY = 760f)),
        verticalArrangement = Arrangement.spacedBy(-overlap)) {
        val veil = if (overlap == 0.dp) Modifier else Modifier.drawWithCache {
            val start = (size.height - overlap.toPx()).coerceAtLeast(0f)
            val tint = lerp(wash, c.scaffoldBg, (start / 760f).coerceIn(0f, 1f))
            val fade = Brush.verticalGradient(
                0f to tint, .45f to tint.copy(alpha = .64f), 1f to tint.copy(alpha = 0f),
                startY = start, endY = size.height.coerceAtLeast(start + 1f))
            onDrawBehind {
                drawRect(fade, topLeft = androidx.compose.ui.geometry.Offset(0f, start),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height - start))
            }
        }
        Column(Modifier.fillMaxWidth().zIndex(1f).then(veil).statusBarsPadding()) {
            Row(Modifier.padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, uiText(R.string.ui_back), tint = c.textPrimary) }
                Text(uiText(R.string.ui_artists), Modifier.weight(1f), color = c.textPrimary,
                    fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = (-0.9).sp)
                ArtistPill(uiText(R.string.artist_following) + "  " + followed.size, following && term.isEmpty()) {
                    following = term.isNotEmpty() || !following
                    query = ""; focus.clearFocus()
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                GlassSearchField(query, uiText(R.string.artist_search)) { query = it }
            }
            if (term.isEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(18.dp, 14.dp)) {
                    items(MusicLanguage.entries, key = { it.code }) { option ->
                        ArtistPill(option.nativeName.ifBlank { uiText(R.string.ui_all) }, !following && language == option) {
                            language = option; following = false; focus.clearFocus()
                        }
                    }
                }
            } else Spacer(Modifier.height(16.dp))
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = accent)
        }
        BreezeLazyGrid(GridCells.Adaptive(98.dp), modifier = Modifier.fillMaxSize(), state = list,
            headerHeight = overlap, contentPadding = gridPadding,
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (browser != null && shown.isEmpty() && !loading) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(uiText(if (following && term.isEmpty()) R.string.artist_empty else R.string.ui_try_another_artist_or_check_your_internet_connection),
                    color = c.textSecondary, modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), textAlign = TextAlign.Center)
            }
            items(shown, key = { it.id }, contentType = { "artist" }) { artist ->
                val tile = remember(motion, artist.id) { motion?.Tile(500.dp) }
                Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable {
                    tile?.open()
                    focus.clearFocus(); viewModel.openArtist(artist)
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                        ArtistPortrait(artist, tile?.modifier() ?: Modifier)
                        if (artist.id in ids) Icon(Icons.Rounded.Check, uiText(R.string.artist_following),
                            Modifier.align(Alignment.BottomEnd).size(27.dp).background(c.textPrimary, CircleShape)
                                .border(2.dp, c.scaffoldBg, CircleShape).padding(6.dp), tint = c.scaffoldBg)
                    }
                    Text(artist.name, Modifier.padding(top = 9.dp), fontSize = 14.sp, lineHeight = 17.sp,
                        color = c.textPrimary,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (following && term.isEmpty() && shown.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(uiText(R.string.artist_releases), fontWeight = FontWeight.Bold, color = c.textPrimary, fontSize = 20.sp)
                }
                items(shown, key = { "new_" + it.id }, span = { GridItemSpan(maxLineSpan) }) { artist ->
                    FollowedReleases(viewModel, artist)
                }
            }
        }
    }
}

@Composable
private fun ArtistPortrait(artist: YtmArtistItem, motion: Modifier) {
    val colors = BreezeTheme.colors
    Box(Modifier.fillMaxSize().clip(CircleShape).then(motion).background(colors.cardBg), contentAlignment = Alignment.Center) {
        Text(artist.name.take(1).uppercase(), fontSize = 26.sp, color = colors.textSecondary, fontWeight = FontWeight.Bold)
        AsyncImage(rememberBreezeImageRequest(artist.thumbnailUrl, 320), null,
            Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun ArtistPill(
    title: String,
    selected: Boolean,
    compact: Boolean = false,
    accent: Color = BreezeTheme.palette.primary,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    val c = BreezeTheme.colors
    val glass = BreezeTheme.glassEnabled
    val fill = when {
        !glass && selected -> c.textPrimary
        selected -> lerp(c.cardBg, accent, if (c.isDark) 0.42f else 0.30f)
        else -> c.cardBg
    }
    val ink = if (!glass && selected) c.scaffoldBg else c.textPrimary
    Row(
        Modifier.clip(CircleShape).background(fill)
            .then(if (glass) rememberControlGlass() else Modifier.border(1.dp, c.borderSubtle, CircleShape))
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = if (compact) 32.dp else 40.dp)
            .padding(horizontal = if (compact) 12.dp else 15.dp, vertical = if (compact) 4.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (leadingIcon != null) Icon(leadingIcon, null, Modifier.size(14.dp), tint = ink)
        Text(title, color = ink, fontWeight = FontWeight.SemiBold,
            fontSize = if (compact) 12.sp else 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun ArtistFollowButton(viewModel: MainViewModel, artist: YtmArtistItem) {
    if (!artist.id.startsWith("UC")) return
    val followed by viewModel.followedArtists.collectAsState()
    val active = followed.any { it.id == artist.id }
    GlassActionPill(
        label = uiText(if (active) R.string.artist_following else R.string.artist_follow),
        icon = if (active) Icons.Rounded.Check else Icons.Rounded.Add,
        followState = active, primary = !active, compact = true, minHeight = 40.dp
    ) { viewModel.toggleArtistFollow(artist) }
}

@Composable
private fun FollowedReleases(viewModel: MainViewModel, artist: YtmArtistItem) {
    val profile by produceState<ArtistProfileResult?>(null, artist.id) {
        try { value = viewModel.artistOverview(artist) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { value = ArtistProfileResult(artist) }
    }
    val latest = profile?.let { (it.singles.items.take(3) + it.albums.items.take(2))
        .sortedByDescending { release -> release.author.takeLast(4).toIntOrNull() ?: 0 }.take(3) }
    if (latest == null) Box(Modifier.height(128.dp).fillMaxWidth().background(BreezeTheme.colors.cardBg, RoundedCornerShape(18.dp)))
    else if (latest.isNotEmpty()) Column {
        Text(artist.name, color = BreezeTheme.colors.textSecondary, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(latest, key = { it.id }) { ReleaseCard(it, Modifier.width(124.dp), viewModel::openRemotePlaylist) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArtistShelves(viewModel: MainViewModel, profile: ArtistProfileResult) {
    val c = BreezeTheme.colors
    val groups = remember(profile.albums, profile.singles, profile.playlists) {
        listOf(R.string.artist_albums to profile.albums, R.string.artist_singles to profile.singles,
            R.string.ui_playlists to ReleasePage(profile.playlists)).filter { it.second.items.isNotEmpty() }
    }
    if (groups.isEmpty()) return
    var chosen by remember(profile.artist.id) { mutableStateOf(groups.first().first) }
    val (label, page) = groups.firstOrNull { it.first == chosen } ?: groups.first()
    var expanded by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(groups, key = { it.first }) { group ->
                    ArtistPill(uiText(group.first), label == group.first) { chosen = group.first }
                }
            }
            GlassIconButton(onClick = { expanded = true }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, uiText(R.string.ui_view_all) + " " + uiText(label),
                    tint = c.textPrimary)
            }
        }
        key(label) {
            LazyRow(contentPadding = PaddingValues(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(page.items, key = { it.id }) { ReleaseCard(it, Modifier.width(116.dp), viewModel::openRemotePlaylist) }
            }
        }
    }
    if (expanded) {
        var loaded by remember(label) { mutableStateOf(page) }
        var failed by remember { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { expanded = false }, containerColor = c.scaffoldBg,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Text(uiText(label), Modifier.padding(horizontal = 20.dp), fontWeight = FontWeight.Bold, fontSize = 23.sp, color = c.textPrimary)
            BreezeLazyGrid(GridCells.Adaptive(130.dp), Modifier.fillMaxWidth().fillMaxHeight(0.8f),
                contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(loaded.items, key = { it.id }) { release ->
                    ReleaseCard(release, Modifier.fillMaxWidth()) {
                        expanded = false
                        viewModel.openRemotePlaylist(it)
                    }
                }
                if (loaded.hasMore) item(span = { GridItemSpan(maxLineSpan) }) {
                    LaunchedEffect(loaded.continuation, loaded.browseId, failed) {
                        if (failed) return@LaunchedEffect
                        val next = try { viewModel.moreReleases(loaded, profile.artist.name) }
                        catch (cancel: CancellationException) { throw cancel }
                        catch (_: Exception) { null }
                        if (next == null) failed = true else loaded = next
                    }
                    Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                        if (failed) TextButton(onClick = { failed = false }) { Text(uiText(R.string.ui_retry)) }
                        else CircularProgressIndicator(Modifier.size(24.dp), color = BreezeTheme.accentText)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(release: YtmPlaylistItem, modifier: Modifier, open: (YtmPlaylistItem) -> Unit) {
    val c = BreezeTheme.colors
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable { open(release) }) {
        AlbumImage(rememberBreezeImageRequest(release.thumbnailUrl, 340), null,
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(c.cardBg),
            contentScale = ContentScale.Crop)
        Text(release.title, Modifier.padding(top = 7.dp), color = c.textPrimary, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(release.trackCountText ?: release.author, color = c.textSecondary, fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
