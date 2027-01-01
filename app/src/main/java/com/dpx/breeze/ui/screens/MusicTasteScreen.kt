package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyGrid
import com.dpx.breeze.ui.components.SelectionGlyph
import com.dpx.breeze.ui.components.selectionProgress
import com.dpx.breeze.ui.components.compressOnChange
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.dpx.breeze.R
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import kotlinx.coroutines.flow.first
import com.dpx.breeze.ui.components.rememberGlassFinish


import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import com.dpx.breeze.ui.components.GlassBackIcon
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dpx.breeze.data.MusicTaste
import com.dpx.breeze.data.YtmArtistItem
import com.dpx.breeze.data.ArtistDirectory
import com.dpx.breeze.data.genreArtists
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.ui.theme.BreezeAccentPalettes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val genreNames = genreArtists.keys.toList()
private val swatches = listOf(Color(0xFFAD6660), Color(0xFF487991), Color(0xFF957046),
    Color(0xFF75639B), Color(0xFF407969), Color(0xFF975E80))

@Composable
internal fun MusicTasteScreen(
    initial: MusicTaste,
    loadPortraits: suspend () -> Map<String, String>,
    search: suspend (String) -> List<YtmArtistItem>,
    onBack: () -> Unit,
    onSave: (MusicTaste) -> Unit,
    onboarding: Boolean = false,
    bottomInset: Dp = 0.dp
) {
    val c = BreezeTheme.colors
    val focus = LocalFocusManager.current
    var artistStep by rememberSaveable { mutableStateOf(false) }
    var genres by rememberSaveable { mutableStateOf<List<String>>(initial.genres.toList()) }
    var artists by rememberSaveable { mutableStateOf<List<String>>(initial.artists.toList()) }
    var query by rememberSaveable { mutableStateOf("") }
    val term = query.trim()
    var matches by remember(term) { mutableStateOf(emptyList<YtmArtistItem>()) }
    var busy by remember(term) { mutableStateOf(false) }
    LaunchedEffect(term, artistStep) {
        if (artistStep && term.length >= 2) {
            busy = true
            try {
                delay(350)
                matches = search(term)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { matches = emptyList() }
            finally { busy = false }
        }
    }
    val directory by produceState<Map<String, String>>(emptyMap()) {
        value = loadPortraits()
    }
    val portraitSlots = remember { Semaphore(3) }
    val portraits = remember { mutableMapOf<String, String>() }
    val choices = if (artistStep) {
        val suggestions = remember(genres) { MusicTaste(genres).suggestedArtists() }
        remember(initial.artists, suggestions, matches, term, artists) {
            val local = (initial.artists + suggestions + artists).filter { it.contains(term, true) }.map { YtmArtistItem(it, it) }
            val custom = if (term.isNotEmpty()) listOf(YtmArtistItem(term, term)) else emptyList()
            (matches + local + custom).distinctBy { it.name.lowercase() }.filter { it.name.isNotBlank() }
        }
    } else emptyList()
    val back = {
        focus.clearFocus()
        if (artistStep) { artistStep = false; query = "" } else onBack()
    }
    BackHandler(onBack = back)
    val accent = BreezeTheme.palette.primary
    val onAccent = tasteInk(accent)
    val selected = if (artistStep) artists else genres
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        Modifier.fillMaxSize()
            .background(c.scaffoldBg)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { GlassBackIcon() }
                Text(if (artistStep) "02   /   02" else "01   /   02", Modifier.weight(1f),
                    color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (onboarding) TextButton(onClick = {
                    focus.clearFocus()
                    if (artistStep) onSave(MusicTaste(genres)) else { genres = arrayListOf(); artistStep = true }
                }) { Text(uiText(R.string.ui_skip), color = c.textSecondary) }
            }
            val stepMotion = setupStepMotion(if (artistStep) 1 else 0, enabled = onboarding)
            key(artistStep) {
                val gridState = rememberLazyGridState()
                BreezeLazyGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(if (artistStep) 148.dp else 138.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth().then(stepMotion),
                    maxContentWidth = 600.dp,
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 10.dp,
                        bottom = 104.dp + navBottom + bottomInset
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(contentType = "heading", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(bottom = 8.dp)) {
                            Text(if (artistStep) uiText(R.string.ui_favorite_artists) else uiText(R.string.ui_what_do_you_listen_to),
                                color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 31.sp,
                                letterSpacing = (-1).sp, lineHeight = 35.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(if (artistStep) uiText(R.string.ui_choose_artists_for_home_and_song_radio_you_can_change_your_p)
                                else uiText(R.string.intro_genres),
                                color = c.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                    if (artistStep) {
                        item(contentType = "search", span = { GridItemSpan(maxLineSpan) }) {
                            GlassSearchField(
                                query = query,
                                hint = uiText(R.string.ui_search_or_add_an_artist),
                                busy = busy
                            ) { query = it.take(75) }
                        }
                        items(choices, contentType = { "artist" }, key = { it.name.lowercase() }) { artist ->
                            val existing = artists.firstOrNull { it.equals(artist.name, true) }
                            val name = artist.name
                            val artistKey = remember(name) { ArtistDirectory.key(name) }
                            val preferred = directory[artistKey] ?: artist.thumbnailUrl
                            val photo by produceState(preferred ?: portraits[name], name, preferred, term) {
                                val direct = preferred?.takeIf { it.isNotBlank() }
                                value = direct ?: portraits[name]
                                if (direct != null) portraits[name] = direct
                                if (term.isEmpty() && value == null) {
                                    delay(160) // Skip cards scrolled past during a fling.
                                    portraitSlots.withPermit {
                                        snapshotFlow { gridState.isScrollInProgress }.first { !it }
                                        try {
                                            val match = search(name).firstOrNull {
                                                it.name.trim().equals(name, ignoreCase = true) && !it.thumbnailUrl.isNullOrBlank()
                                            }
                                            match?.thumbnailUrl?.let {
                                                portraits[name] = it
                                                value = it
                                            }
                                        } catch (e: CancellationException) { throw e }
                                        catch (_: Exception) { /* Keep the local monogram offline. */ }
                                    }
                                }
                            }
                            TasteChoice(name, photo, existing != null, true) {
                                artists = ArrayList(artists).apply {
                                    if (existing != null) remove(existing) else add(artist.name)
                                }
                                if (existing == null && term.isNotEmpty()) { query = ""; focus.clearFocus() }
                            }
                        }
                    } else {
                        items(genreNames, contentType = { "genre" }, key = { it }) { genre ->
                            TasteChoice(genre, null, genre in genres, false) {
                                genres = ArrayList(genres).apply { if (!remove(genre)) add(genre) }
                            }
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.38f to c.scaffoldBg.copy(alpha = 0.84f),
                        0.76f to c.scaffoldBg,
                        1.0f to c.scaffoldBg
                    )
                )
                .windowInsetsPadding(
                    WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom)
                )
                .padding(bottom = bottomInset)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                onClick = {
                    focus.clearFocus()
                    if (artistStep) onSave(MusicTaste(genres, artists)) else artistStep = true
                },
                shape = CircleShape,
                color = accent,
                contentColor = onAccent,
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .then(rememberGlassFinish())
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(start = 22.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (!artistStep) uiText(R.string.ui_choose_artists)
                        else if (onboarding) uiText(R.string.ui_create_my_mix)
                        else uiText(R.string.ui_save_preferences),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = onAccent,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .background(onAccent.copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = uiText(R.string.ui_x1_selected, selected.size),
                            maxLines = 1,
                            color = onAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(onAccent.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (artistStep) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun tasteInk(accent: Color): Color =
    if (accent == BreezeAccentPalettes.rubyCrimson.primary || accent.luminance() <= 0.18f)
        Color.White else Color.Black

private fun genreMark(name: String) = when (name) {
    "Bollywood" -> Icons.Rounded.Movie
    "Hollywood" -> Icons.Rounded.LocalMovies
    "Pop" -> Icons.Rounded.AutoAwesome
    "Punjabi" -> Icons.Rounded.LocalFireDepartment
    "Hip-hop" -> Icons.Rounded.Mic
    "Indie" -> Icons.Rounded.WbSunny
    "R&B" -> Icons.Rounded.NightsStay
    "Rock" -> Icons.Rounded.Bolt
    "Electronic" -> Icons.Rounded.GraphicEq
    "Tamil" -> Icons.Rounded.Theaters
    "Telugu" -> Icons.Rounded.MovieFilter
    "K-pop" -> Icons.Rounded.Diamond
    "Hindi classics" -> Icons.Rounded.Radio
    "Acoustic" -> Icons.Rounded.Spa
    "Lo-fi" -> Icons.Rounded.Headphones
    "Jazz" -> Icons.Rounded.Piano
    "Classical" -> Icons.Rounded.LibraryMusic
    "Latin" -> Icons.Rounded.Waves
    else -> Icons.Rounded.Album
}

@Composable
private fun TasteChoice(name: String, url: String?, selected: Boolean, artist: Boolean, toggle: () -> Unit) {
    val c = BreezeTheme.colors
    val tone = swatches[(name.hashCode() and Int.MAX_VALUE) % swatches.size]
    val accent = BreezeTheme.palette.primary
    val ink = if (!selected) c.textPrimary else tasteInk(accent)
    val progress = selectionProgress(selected)
    val idle = remember(tone, c.cardBg, artist) {
        Brush.linearGradient(listOf(lerp(c.cardBg, tone, if (artist) .12f else .29f), c.cardBg))
    }
    val chosen = remember(tone, accent) { Brush.linearGradient(listOf(lerp(accent, tone, .12f), accent)) }
    Column(Modifier.fillMaxWidth().compressOnChange(progress).clip(RoundedCornerShape(22.dp)).drawBehind {
        val p = progress.value
        if (p < 1f) drawRect(idle)
        if (p == 1f) drawRect(chosen)
        else if (p > 0f) drawCircle(chosen, kotlin.math.sqrt(size.width * size.width + size.height * size.height) * p,
            Offset(if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) size.width else 0f, 0f))
    }
        .toggleable(selected, role = Role.Checkbox) { toggle() }.padding(12.dp),
        horizontalAlignment = if (artist) Alignment.CenterHorizontally else Alignment.Start) {
        Box(Modifier.fillMaxWidth()) {
            if (artist) {
                Box(Modifier.align(Alignment.Center).padding(top = 8.dp).size(84.dp).clip(CircleShape)
                    .background(lerp(tone, Color.Black, 0.22f)), contentAlignment = Alignment.Center) {
                    Text(name.take(1).uppercase(), color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                    if (!url.isNullOrBlank()) AsyncImage(rememberBreezeImageRequest(url, 320), null,
                        Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            } else {
                val mark = when {
                    selected -> ink
                    c.isDark -> lerp(tone, Color.White, 0.46f)
                    else -> lerp(tone, Color.Black, 0.30f)
                }
                Icon(genreMark(name), null, tint = mark,
                    modifier = Modifier.size(34.dp)
                        .background(mark.copy(alpha = 0.13f), RoundedCornerShape(11.dp))
                        .padding(7.dp))
            }
            SelectionGlyph(selected, progress, color = if (selected) accent else ink,
                modifier = Modifier.align(Alignment.TopEnd).size(24.dp)
                    .background(if (selected) ink else ink.copy(alpha = 0.08f), CircleShape).padding(4.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(if (artist) name else uiLabel(name), color = ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp,
            textAlign = if (artist) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start,
            minLines = if (artist) 2 else 1, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
