@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.layout.layout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.zIndex
import com.dpx.breeze.ui.components.elasticClick
import com.dpx.breeze.ui.components.elasticFeedback
import com.dpx.breeze.ui.components.motionEnabled
import com.dpx.breeze.ui.components.touchAction
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.graphicsLayer
import com.dpx.breeze.ui.components.HomePass
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.dpx.breeze.ui.components.GlassBackIcon
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.R
import com.dpx.breeze.data.CloudUserProfile
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.YtmArtistItem
import com.dpx.breeze.data.YtmPlaylistItem
import com.dpx.breeze.data.DiscoveryShelf
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import coil.imageLoader
import coil.request.ImageRequest
import com.dpx.breeze.ui.components.ClearFocusOnImeDismiss
import com.dpx.breeze.ui.components.DashboardVideoCard
import com.dpx.breeze.ui.components.HomeShelfActionPill
import com.dpx.breeze.ui.components.HomeShelfHeader
import com.dpx.breeze.ui.components.LargeFeatureCard
import com.dpx.breeze.ui.components.HomeTrackRow
import com.dpx.breeze.ui.components.ProfileAvatar
import com.dpx.breeze.ui.components.TrackMenuContext
import com.dpx.breeze.ui.theme.BreezeTheme
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.Duration
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay

private val breezeMoods = listOf(
    "all" to "All",
    "new_hits" to "New Hits",
    "bollywood" to "Bollywood",
    "hollywood" to "Hollywood",
    "nineties" to "90s Vibes",
    "old_gold" to "Old Gold"
)

@OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
@Composable
internal fun HomeScreen(
    covered: Boolean,
    startupPass: androidx.compose.runtime.State<HomePass>?,
    previewShelf: androidx.compose.runtime.State<Boolean>?,
    viewModel: MainViewModel,
    onVoiceSearch: ((String) -> Unit) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit = {},
    onTrackLongClick: (MediaItem, TrackMenuContext) -> Unit = { _, _ -> },
    onOpenAccountSheet: () -> Unit = {}
) {
    val categories by viewModel.categories.collectAsState()
    val musicLanguage by viewModel.musicLanguage.collectAsState()
    val filtered = musicLanguage.code.isNotEmpty()
    // Recording the first play inserts an entire shelf. Keep the history model
    // current, but let the mini-player finish entering before remeasuring Home.
    val history by produceState(emptyList<com.dpx.breeze.data.MediaItem>(), viewModel) {
        var firstPlay = value.isEmpty() && viewModel.currentMediaItem.value == null
        viewModel.listenAgain.collectLatest { latest ->
            if (firstPlay && value.isEmpty() && latest.isNotEmpty() && viewModel.currentMediaItem.value != null) {
                delay(450L)
            }
            if (latest.isNotEmpty()) firstPlay = false
            value = latest
        }
    }
    val listenAgain = remember(history) { history.filter(com.dpx.breeze.data.TrackMetadata::isFeedSong) }
    val activeMood by viewModel.activeMood.collectAsState()
    val loadingMood by viewModel.loadingMood.collectAsState()
    val discoverMixTitle by viewModel.discoverMixTitle.collectAsState()
    val isFeedLoading by viewModel.isFeedLoading.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val searchArtists by viewModel.searchArtists.collectAsState()
    val searchPlaylists by viewModel.searchPlaylists.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val lastSearchedQuery by viewModel.lastSearchedQuery.collectAsState()
    val likedSongs by viewModel.likedSongs.collectAsState()
    val pinnedSongs by viewModel.pinnedSongs.collectAsState()
    val currentMedia by viewModel.currentMediaItem.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val hasMiniPlayer = currentMedia != null
    val likedIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }

    val feedListState = key(musicLanguage) { rememberLazyListState() }
    var query by remember { mutableStateOf("") }
    var leavingSearch by remember { mutableStateOf<LeavingSearch?>(null) }
    var searchActive by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val showingSearchResults = leavingSearch == null && (searchActive || searchResults.isNotEmpty() ||
        searchArtists.isNotEmpty() || searchPlaylists.isNotEmpty() || isSearching || query.isNotBlank())

    var keyboardOnEntry by remember { mutableStateOf(true) }
    val openVoice = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        keyboardOnEntry = false
        onVoiceSearch { spoken ->
            leavingSearch = null
            searchActive = true
            query = spoken
            viewModel.search(spoken, saveHistory = true)
        }
    }

    fun closeSearchMode() {
        if (leavingSearch != null) return
        // Cancel the request now, but keep the outgoing list and its scroll key
        // intact until the exit transition disposes the results page.
        leavingSearch = LeavingSearch(query, lastSearchedQuery, isSearching, searchResults, searchArtists, searchPlaylists)
        query = ""
        searchActive = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        viewModel.clearSearch()
    }

    ClearFocusOnImeDismiss()

    BackHandler(enabled = showingSearchResults) {
        closeSearchMode()
    }

    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.scaffoldBg)
    ) {
        if (!BreezeTheme.batterySaver) {
            Box(
                Modifier.fillMaxWidth().height(224.dp).drawWithCache {
                    val center = Offset(0f, size.height * 0.42f)
                    val radius = (size.height - center.y).coerceAtLeast(1f)
                    val stretch = minOf(size.width * 0.82f / radius, 2.45f)
                    val tint = palette.primary
                    val wash = Brush.radialGradient(
                        0f to tint.copy(alpha = if (colors.isDark) 0.15f else 0.095f),
                        0.58f to tint.copy(alpha = if (colors.isDark) 0.055f else 0.035f),
                        1f to tint.copy(alpha = 0f),
                        center = center, radius = radius
                    )
                    onDrawBehind {
                        scale(stretch, 1f, pivot = center) {
                            drawRect(wash, size = androidx.compose.ui.geometry.Size(radius, size.height))
                        }
                    }
                }
            )
        }

        val animateSearch = motionEnabled()
        val origin = remember { mutableFloatStateOf(Float.NaN) }
        val duration = if (!animateSearch) 0 else if (showingSearchResults) 300 else 245
        val feedAlpha = animateFloatAsState(
            if (showingSearchResults) 0f else 1f,
            tween(if (showingSearchResults && animateSearch) 165 else duration), label = "Home visibility"
        )
        AnimatedVisibility(
            visible = showingSearchResults, modifier = Modifier.zIndex(1f),
            enter = EnterTransition.None, exit = ExitTransition.None
        ) {
            val reveal = transition.animateFloat(
                transitionSpec = { tween(duration, easing = FastOutSlowInEasing) },
                label = "searchBarFlight"
            ) { if (it == EnterExitState.Visible) 1f else 0f }
            val destination = remember { mutableFloatStateOf(Float.NaN) }
            val exit = leavingSearch
            DisposableEffect(Unit) { onDispose { leavingSearch = null } }
            val displayedQuery = exit?.query ?: query
            val displayedLast = exit?.last ?: lastSearchedQuery
            val displayedBusy = exit?.busy ?: isSearching
            val tracks = exit?.tracks ?: searchResults
            val artists = exit?.artists ?: searchArtists
            val playlists = exit?.playlists ?: searchPlaylists
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Box(Modifier.graphicsLayer {
                    val progress = reveal.value
                    alpha = ((progress - .25f) / .75f).coerceIn(0f, 1f)
                    translationY = (1f - progress) * 12.dp.toPx()
                }) {
                    SearchPageHeader(
                        query = displayedQuery,
                        lastSearchedQuery = displayedLast,
                        isSearching = displayedBusy,
                        resultCount = tracks.size + artists.size + playlists.size
                    )
                }
                Box(Modifier.zIndex(1f).onGloballyPositioned {
                    destination.floatValue = it.positionInRoot().y
                }) {
                    PinnedSearchBar(
                        modifier = Modifier.graphicsLayer {
                            val distance = origin.floatValue - destination.floatValue - 6.dp.roundToPx()
                            val remaining = 1f - reveal.value
                            translationY = if (distance.isFinite()) distance * remaining else 0f
                        },
                        reveal = reveal,
                        query = displayedQuery,
                        exiting = exit != null,
                        keyboardOnEntry = keyboardOnEntry,
                        onVoice = openVoice,
                        onQueryChange = {
                            query = it
                            searchActive = true
                            viewModel.onSearchQueryChanged(it)
                        },
                        onSearch = {
                            focusManager.clearFocus()
                            viewModel.search(query, saveHistory = true)
                        },
                        onClear = { closeSearchMode() }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                // The results layer is transparent during the first part of the morph.
                // Let the text field measure first instead of composing both trees on tap.
                var mountResults by remember { mutableStateOf(!animateSearch || reveal.value >= .32f) }
                LaunchedEffect(Unit) {
                    if (!mountResults) {
                        withFrameNanos { }
                        mountResults = true
                    }
                }
                if (mountResults) {
                    Column(Modifier.weight(1f).graphicsLayer {
                        val progress = ((reveal.value - .32f) / .68f).coerceIn(0f, 1f)
                        alpha = progress
                        translationY = (1f - progress) * 18.dp.toPx()
                    }) {
                        HorizontalDivider(color = colors.divider, thickness = 0.7.dp)
                        SearchResultsPane(
                            query = displayedQuery,
                            lastSearchedQuery = displayedLast,
                            isSearching = displayedBusy,
                            results = tracks,
                            artists = artists,
                            playlists = playlists,
                            recentSearches = recentSearches,
                            recentlyPlayed = listenAgain,
                            currentPlayingId = currentMedia?.id,
                            isPlaying = isPlaying,
                            likedIds = likedIds,
                            hasMiniPlayer = hasMiniPlayer,
                            onSelectPrompt = { prompt ->
                                query = prompt
                                searchActive = true
                                focusManager.clearFocus()
                                viewModel.search(prompt, saveHistory = true)
                            },
                            onRemoveRecentSearch = { viewModel.removeRecentSearch(it) },
                            onClearRecentSearches = { viewModel.clearRecentSearches() },
                            onBrowseArtists = {
                                focusManager.clearFocus()
                                viewModel.showArtists(true)
                            },
                            onArtistClick = { artist ->
                                focusManager.clearFocus()
                                if (query.isNotBlank()) viewModel.recordSearchSelection(query)
                                viewModel.openArtist(artist)
                            },
                            onPlaylistClick = { pl ->
                                focusManager.clearFocus()
                                if (query.isNotBlank()) viewModel.recordSearchSelection(query)
                                viewModel.openRemotePlaylist(pl)
                            },
                            onPlayTrack = { song ->
                                focusManager.clearFocus()
                                if (query.isNotBlank()) viewModel.recordSearchSelection(query)
                                viewModel.playMedia(song)
                            },
                            onPlayAll = { list ->
                                focusManager.clearFocus()
                                if (query.isNotBlank()) viewModel.recordSearchSelection(query)
                                if (list.isNotEmpty()) viewModel.playMedia(list.first(), list)
                            },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onAddToPlaylist = onAddToPlaylist,
                            onTrackLongClick = onTrackLongClick,
                            onClearQuery = {
                                query = ""
                                viewModel.clearSearch()
                            }
                        )
                    }
                }
            }
        }
        // Preserve the measured rows and their artwork across Back. An unplaced feed
        // does not draw, receive touches or participate in accessibility traversal.
        Box(Modifier.fillMaxSize().layout { measurable, constraints ->
            val feed = measurable.measure(constraints)
            layout(feed.width, feed.height) {
                if (feedAlpha.value > 0f) feed.place(0, 0)
            }
        }.graphicsLayer { alpha = feedAlpha.value }) {
            val plan = remember(musicLanguage) { DiscoveryShelf.plan(musicLanguage) }
            val languageTitles = remember(musicLanguage) {
                if (filtered) linkedMapOf(
                    "popular" to uiText(R.string.popular_hits),
                    "fresh" to uiText(R.string.ui_new_releases),
                    "classic" to uiText(R.string.classic_hits)
                ).apply { plan.forEach { put(it.key, uiText(it.title)) } } else emptyMap()
            }
            val shelves = remember(activeMood, categories, discoverMixTitle, languageTitles) {
                if (filtered) languageTitles.mapNotNull { (key, title) ->
                    categories[key]?.takeIf { it.isNotEmpty() && (activeMood == key || activeMood !in categories) }
                        ?.let { HomeShelfSpec(key, title, discoveryStyle(key), it) }
                } else {
                    val initial = getFilteredShelves(activeMood, categories, discoverMixTitle)
                    if (activeMood != "all") initial else initial + plan.mapNotNull { shelf ->
                        categories[shelf.key]?.takeIf { it.isNotEmpty() }?.let {
                            HomeShelfSpec(shelf.key, uiText(shelf.title), discoveryStyle(shelf.key), it)
                        }
                    }
                }
            }
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            val tab by viewModel.activeTab.collectAsState()
            val playerOpen by viewModel.isPlayerOpen.collectAsState()
            val showFlow = viewModel.currentRoom.collectAsState().value == null
            val browse = !covered && !showingSearchResults && tab == 0 && !playerOpen && activeMood == "all" && categories.isNotEmpty()
            var loadingPage by remember { mutableStateOf(false) }
            val firstRow = categories[if (filtered) "popular" else "quick_picks"]
            val loadedShelves by rememberUpdatedState(remember(plan, categories) {
                plan.count { it.key in categories }
            })
            LaunchedEffect(browse, musicLanguage, firstRow, lifecycle) {
                if (!browse) return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    val attempted = hashSetOf<String>()
                    snapshotFlow {
                        val layout = feedListState.layoutInfo
                        val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                        val loaded = loadedShelves
                        if (last >= 0 && loaded < plan.size &&
                            (loaded == 0 || last >= layout.totalItemsCount - 4)) loaded else -1
                    }.collect { loaded ->
                        if (loaded < 0 || plan.all { it.key in categories || it.key in attempted }) return@collect
                        if (loaded == 0) delay(350L)
                        loadingPage = true
                        try {
                            viewModel.loadHomePage(musicLanguage, attempted)
                        } finally {
                            loadingPage = false
                        }
                    }
                }
            }
            // Match the card requests exactly. Only warm the first visible covers
            // of the next row, and cancel stale work if the user flings past it.
            val context = LocalContext.current
            val preloadCovers = browse && !BreezeTheme.batterySaver
            // Resolve the next shelf once per feed change. Layout info also
            // changes on every pixel of a fling, even within the same shelf.
            val nextShelves by rememberUpdatedState(remember(shelves, musicLanguage, activeMood, pinnedSongs, listenAgain) {
                buildMap {
                    // The personal rows use fixed keys, unlike discovery.
                    // Include the boundary even when just one of them exists.
                    shelves.firstOrNull()?.let { first ->
                        put("pinned_favorites_shelf", first)
                        put("listen_again", if (pinnedSongs.isEmpty()) first else
                            HomeShelfSpec("pinned_favorites_shelf", "", ShelfStyle.QUICK_PICKS, pinnedSongs))
                        put("mood_pills", if (listenAgain.isNotEmpty())
                            HomeShelfSpec("listen_again", "", ShelfStyle.QUICK_PICKS, listenAgain)
                            else getValue("listen_again"))
                    }
                    for (i in 1 until shelves.size) {
                        put("${musicLanguage.code}_${activeMood}:${shelves[i - 1].key}", shelves[i])
                    }
                }
            })
            val busy = LocalCollectionBusy.current
            LaunchedEffect(preloadCovers, feedListState, lifecycle, busy) {
                if (!preloadCovers) return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    snapshotFlow {
                        if (feedListState.isScrollInProgress) return@snapshotFlow null
                        val lastKey = feedListState.layoutInfo.visibleItemsInfo.lastOrNull()?.key as? String
                        if (lastKey == null) null else nextShelves[lastKey]
                    }.collectLatest { row ->
                        if (row == null) return@collectLatest
                        delay(90L)
                        viewModel.isBuffering.first { !it }
                        while (busy()) delay(100L)
                        val px = when (row.style) {
                            ShelfStyle.LARGE -> 512
                            ShelfStyle.STANDARD -> 360
                            else -> 160
                        }
                        // Quick picks bind two columns of three rows. Keep at
                        // most two cover decodes in flight at any given time.
                        val count = when (row.style) {
                            ShelfStyle.LARGE -> 2
                            ShelfStyle.QUICK_PICKS, ShelfStyle.TRACKS -> 6
                            else -> 3
                        }
                        val urls = row.items.take(count).mapNotNull { it.artUri?.takeIf(String::isNotBlank) }.distinct()
                        for (batch in urls.chunked(2)) {
                            if (busy() || viewModel.isBuffering.value) break
                            coroutineScope {
                                for (url in batch) launch {
                                    context.imageLoader.execute(ImageRequest.Builder(context)
                                        .data(url).size(px, px).scale(coil.size.Scale.FILL)
                                        .crossfade(false).build())
                                }
                            }
                            androidx.compose.runtime.withFrameNanos { }
                        }
                    }
                }
            }
            val onPlayTrack = remember(viewModel) { { song: MediaItem -> viewModel.playMedia(song) } }
            val onLongClickHome = remember(onTrackLongClick) {
                { song: MediaItem -> onTrackLongClick(song, TrackMenuContext.HOME) }
            }
            val onLongClickHistory = remember(onTrackLongClick) {
                { song: MediaItem -> onTrackLongClick(song, TrackMenuContext.HISTORY) }
            }
            val onCycleQuote = remember(viewModel) { { viewModel.cycleGreetingQuote() } }
            val onSelectMood = remember(viewModel) { { mood: String -> viewModel.selectMood(mood) } }
            val onOpenListenAgain = remember(viewModel) { { viewModel.openListenAgainDetail() } }
            val onPlayAllPinned = remember(viewModel, pinnedSongs) {
                { if (pinnedSongs.isNotEmpty()) viewModel.playMedia(pinnedSongs.first(), pinnedSongs) }
            }

            BreezeLazyColumn(
                state = feedListState,
                previewHeader = if (covered && startupPass != null) {
                    { startupPass.value == HomePass.HEADER_BLUR || previewShelf?.value == true }
                } else null,
                // Under the opaque loader, measure the next shelf without touching
                // scroll state. Restore the normal viewport before revealing Home.
                modifier = if (previewShelf == null) Modifier.fillMaxSize() else
                    Modifier.fillMaxSize().layout { measurable, constraints ->
                        val extra = if (previewShelf.value && constraints.hasBoundedHeight)
                            minOf(constraints.maxHeight * 2 / 3, 460.dp.roundToPx()) else 0
                        val height = constraints.maxHeight + extra
                        val child = measurable.measure(if (extra == 0) constraints else
                            constraints.copy(minHeight = height, maxHeight = height))
                        layout(child.width, child.height - extra) { child.place(0, -extra) }
                    },
                underStatusBar = true,
                contentPadding = PaddingValues(bottom = if (hasMiniPlayer) 174.dp else 104.dp)
            ) {
                // Read here so adding a row invalidates only the lazy content.
                val pass = startupPass?.value ?: HomePass.COMPLETE
                item(key = "greeting_bar", contentType = "header") {
                    val userProfile by viewModel.userProfile.collectAsState()
                    val isSyncing by viewModel.isSyncing.collectAsState()
                    val quoteIndex by viewModel.greetingQuoteIndex.collectAsState()
                    HomeGreetingBar(
                        quoteIndex = quoteIndex,
                        userProfile = userProfile,
                        isSyncing = isSyncing,
                        onCycleQuote = onCycleQuote,
                        onProfileClick = onOpenAccountSheet
                    )
                }

                if (pass < HomePass.SEARCH) return@BreezeLazyColumn
                item(key = "pinned_search", contentType = "search") {
                    HomeSearchButton(
                        modifier = Modifier.onGloballyPositioned { origin.floatValue = it.positionInRoot().y }
                            .graphicsLayer {
                                alpha = if (!showingSearchResults && leavingSearch == null) 1f else 0f
                            },
                        onVoice = openVoice
                    ) {
                        keyboardOnEntry = true
                        leavingSearch = null
                        searchActive = true
                    }
                }

                if (pass < HomePass.FILTERS) return@BreezeLazyColumn
                item(key = "mood_pills", contentType = "mood_bar") {
                    // Keep Flow with the filters as discovery shelves change underneath.
                    Column {
                        if (filtered) LazyRow(
                            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item { GlassFilterPill(musicLanguage.nativeName, activeMood !in categories) { onSelectMood("all") } }
                            languageTitles.forEach { (id, label) ->
                                if (id in categories) item { GlassFilterPill(label, activeMood == id) { onSelectMood(id) } }
                            }
                        } else HomeMoodPillsBar(
                            activeMood = activeMood,
                            onSelectMood = onSelectMood
                        )
                        if (pass >= HomePass.FLOW && showFlow) FlowCard(viewModel, musicLanguage)
                    }
                }

                if (pass < HomePass.HISTORY) return@BreezeLazyColumn
                // History and pins belong to the listener, independent of discovery language.
                if (activeMood == "all") {
                    if (listenAgain.isNotEmpty()) {
                        item(key = "listen_again", contentType = "listen_again") {
                            ListenAgainShelf(
                                title = uiText(R.string.ui_listen_again),
                                followsFlow = showFlow,
                                items = listenAgain,
                                currentPlayingId = currentMedia?.id,
                                isAudioPlaying = isPlaying,
                                onViewAll = onOpenListenAgain,
                                onTrackClick = onPlayTrack,
                                onTrackLongClick = onLongClickHistory
                            )
                        }
                    }
                    if (pass < HomePass.PINS) return@BreezeLazyColumn
                    if (pinnedSongs.isNotEmpty()) {
                        item(key = "pinned_favorites_shelf", contentType = "pinned_shelf") {
                            PinnedFavoritesShelf(
                                items = pinnedSongs,
                                currentPlayingId = currentMedia?.id,
                                isAudioPlaying = isPlaying,
                                onPlayAll = onPlayAllPinned,
                                onTrackClick = onPlayTrack,
                                onTrackLongClick = onLongClickHome
                            )
                        }
                    }
                }
                if (pass < HomePass.COMPLETE) return@BreezeLazyColumn
                val moodEmpty = !filtered && activeMood != "all" && shelves.isEmpty()
                if ((isFeedLoading && categories.isEmpty()) || (moodEmpty && loadingMood == activeMood)) {
                    item(key = "home_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 84.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = palette.primary, strokeWidth = 2.5.dp)
                        }
                    }
                } else {
                    if ((filtered && shelves.isEmpty()) || moodEmpty) item(key = "home_empty") {
                        Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(uiText(R.string.ui_no_tracks_available_yet))
                            GlassFilterPill(uiText(R.string.ui_retry), false) {
                                if (moodEmpty) viewModel.retryMood() else viewModel.refreshHome()
                            }
                        }
                    }
                    shelves.forEach { spec ->
                        item(key = "${musicLanguage.code}_${activeMood}:${spec.key}", contentType = spec.style) {
                            val onPlaySpecAll = remember(viewModel, spec.items) {
                                { if (spec.items.isNotEmpty()) viewModel.playMedia(spec.items.first(), spec.items) }
                            }
                            val onShuffleSpec = remember(viewModel, spec.key) {
                                { viewModel.shuffleCategory(spec.key) }
                            }
                            when (spec.style) {
                                ShelfStyle.QUICK_PICKS, ShelfStyle.TRACKS -> QuickPicksShelf(
                                    title = spec.title,
                                    items = spec.items,
                                    currentPlayingId = currentMedia?.id,
                                    isAudioPlaying = isPlaying,
                                    onAction = if (spec.style == ShelfStyle.TRACKS) onPlaySpecAll else onShuffleSpec,
                                    playAll = spec.style == ShelfStyle.TRACKS,
                                    onTrackClick = onPlayTrack,
                                    onTrackLongClick = onLongClickHome
                                )

                                ShelfStyle.LARGE -> LargeHomeShelf(
                                    title = spec.title,
                                    tag = spec.tag,
                                    items = spec.items,
                                    currentPlayingId = currentMedia?.id,
                                    isAudioPlaying = isPlaying,
                                    onPlayAll = onPlaySpecAll,
                                    onTrackClick = onPlayTrack,
                                    onTrackLongClick = onLongClickHome
                                )

                                ShelfStyle.STANDARD -> StandardHomeShelf(
                                    title = spec.title,
                                    items = spec.items,
                                    currentPlayingId = currentMedia?.id,
                                    isAudioPlaying = isPlaying,
                                    onPlayAll = onPlaySpecAll,
                                    onTrackClick = onPlayTrack,
                                    onTrackLongClick = onLongClickHome
                                )
                            }
                        }
                    }
                    if (loadingPage) item(key = "loading_more") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), color = palette.primary, strokeWidth = 2.dp)
                        }
                    }
                }
            }
        }
    }
}

private class LeavingSearch(
    val query: String, val last: String, val busy: Boolean,
    val tracks: List<MediaItem>, val artists: List<YtmArtistItem>, val playlists: List<YtmPlaylistItem>
)

private enum class ShelfStyle { QUICK_PICKS, LARGE, STANDARD, TRACKS }

private fun discoveryStyle(key: String) = when (key) {
    DiscoveryShelf.DAILY.key, DiscoveryShelf.LOVE.key, DiscoveryShelf.ARTISTS.key,
    DiscoveryShelf.NINETIES.key -> ShelfStyle.TRACKS
    else -> ShelfStyle.STANDARD
}

@Immutable
private data class HomeShelfSpec(
    val key: String,
    val title: String,
    val style: ShelfStyle,
    val items: List<MediaItem>,
    val tag: String? = null
)

private fun getFilteredShelves(
    mood: String,
    categories: Map<String, List<MediaItem>>,
    discoverMixTitle: String = uiText(R.string.ui_similar_vibes_discovery)
): List<HomeShelfSpec> {
    fun standard(key: String, title: String) = categories[key]
        ?.takeIf { it.isNotEmpty() }
        ?.let { HomeShelfSpec(key, title, ShelfStyle.STANDARD, it) }

    fun large(key: String, title: String, tag: String) = categories[key]
        ?.takeIf { it.isNotEmpty() }
        ?.let { HomeShelfSpec(key, title, ShelfStyle.LARGE, it, tag = tag) }

    fun quick(key: String, title: String) = categories[key]
        ?.takeIf { it.isNotEmpty() }
        ?.let { HomeShelfSpec(key, title, ShelfStyle.QUICK_PICKS, it) }

    return when (mood) {
        "new_hits" -> listOfNotNull(
            large("new_releases", uiText(R.string.ui_new_releases_drops), uiText(R.string.ui_new)),
            large("trending_hits", uiText(R.string.ui_trending_right_now), uiText(R.string.ui_trending)),
            standard("for_you", uiText(R.string.ui_recommended_for_you)),
            standard("pop_hits", uiText(R.string.ui_fresh_global_pop)),
            quick("quick_picks", uiText(R.string.ui_quick_picks))
        )

        "bollywood" -> listOfNotNull(
            standard("bollywood", uiText(R.string.ui_bollywood_essentials)),
            standard("bollywood_90s", uiText(R.string.ui_90s_bollywood_gold)),
            standard("punjabi", uiText(R.string.ui_punjabi_urban_pulse)),
            standard("chill", uiText(R.string.ui_soulful_acoustic))
        )

        "hollywood" -> listOfNotNull(
            standard("pop_hits", uiText(R.string.ui_hollywood_pop_anthems)),
            standard("hiphop", uiText(R.string.ui_hip_hop_melodic_rap)),
            standard("rnb_soul", uiText(R.string.ui_r_b_neo_soul)),
            standard("rock", uiText(R.string.ui_rock_legends_riffs)),
            standard("electronic", uiText(R.string.ui_electronic_dance))
        )

        "nineties" -> listOfNotNull(
            standard("bollywood_90s", uiText(R.string.ui_90s_bollywood_classics)),
            standard("nostalgia_90s", "90s & 2000s Throwbacks"),
            standard("rock", uiText(R.string.ui_iconic_rock_throwbacks))
        )

        "old_gold" -> listOfNotNull(
            standard("retro_classics", uiText(R.string.ui_evergreen_golden_oldies)),
            standard("acoustic", uiText(R.string.ui_unplugged_acoustic)),
            standard("nostalgia_90s", uiText(R.string.ui_vintage_classics_mix)),
            standard("bollywood_90s", uiText(R.string.ui_golden_hindi_melodies))
        )

        else -> listOfNotNull(
            quick("quick_picks", uiText(R.string.ui_quick_picks)),
            large("for_you", uiText(R.string.ui_recommended_for_you), uiText(R.string.ui_for_you)),
            standard("discover_mix", discoverMixTitle)
        ).let { personal ->
            if (categories["quick_picks"].isNullOrEmpty() && categories["for_you"].isNullOrEmpty()) {
                personal + listOfNotNull(large("new_releases", uiText(R.string.ui_new_releases_hot_drops), uiText(R.string.ui_new)),
                    large("trending_hits", uiText(R.string.ui_trending_spotlight), uiText(R.string.ui_trending)))
            } else personal
        }
    }
}

private enum class HomeGreeting(val title: String, val lines: List<String>) {
    AFTER_HOURS("Still up?", listOf(
        "One more song before sleep?",
        "What sounds good at this hour?",
        "A quiet song for a quiet street.",
        "Time for the B-sides.",
        "The whole night is yours."
    )),
    MORNING("Good morning", listOf(
        "What should we play first?",
        "Coffee and a favorite song?",
        "Pick a song to wake up to.",
        "Start with an old favorite.",
        "Something bright for the road?"
    )),
    AFTERNOON("Good afternoon", listOf(
        "Take a three-minute break.",
        "What have you had on repeat?",
        "Time for a change of pace?",
        "Find a new favorite today.",
        "A little music for the way back."
    )),
    EVENING("Good evening", listOf(
        "What's on for tonight?",
        "Play the song you hummed today.",
        "Something for the ride home?",
        "The day's yours again.",
        "How about a whole album?"
    )),
    NIGHT("One more song?", listOf(
        "What should close out the day?",
        "Headphones on, lights low.",
        "A slow song to end the day.",
        "Revisit a record you love.",
        "Save the best for last."
    ));

    companion object {
        fun at(hour: Int) = when (hour) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..20 -> EVENING
            in 21..23 -> NIGHT
            else -> AFTER_HOURS
        }
    }
}

// Recheck on return to the foreground and at the next local hour, without
// collecting a ticking clock in the feed or rebuilding its shelves.
@Composable
private fun rememberHeaderTime(): ZonedDateTime {
    val owner = LocalLifecycleOwner.current
    val time by produceState(remember { ZonedDateTime.now() }, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = ZonedDateTime.now()
                value = now
                val next = now.plusHours(1).truncatedTo(ChronoUnit.HOURS)
                delay(Duration.between(now, next).toMillis().coerceAtLeast(1L))
            }
        }
    }
    return time
}

@Composable
private fun SearchPageHeader(
    query: String,
    lastSearchedQuery: String,
    isSearching: Boolean,
    resultCount: Int
) {
    val colors = BreezeTheme.colors
    if (query.trim().length < 2 && !isSearching && resultCount == 0) {
        Text(uiText(R.string.ui_search), Modifier.fillMaxWidth().padding(start = 20.dp, top = 14.dp, bottom = 6.dp, end = 20.dp),
            color = colors.textPrimary, fontSize = 32.sp, letterSpacing = (-1.1).sp, fontWeight = FontWeight.Bold)
        return
    }
    val subtitle = when {
        isSearching -> "Searching\u2026"
        resultCount > 0 && lastSearchedQuery.isNotBlank() -> uiText(R.string.ui_results_for_x1, lastSearchedQuery)
        query.isNotBlank() -> uiText(R.string.ui_press_enter_or_keep_typing)
        else -> uiText(R.string.ui_find_songs_artists_and_playlists)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
    ) {
        Text(
            text = uiText(R.string.ui_search),
            color = colors.textPrimary,
            fontSize = 27.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.8).sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = colors.textSecondary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun HomeGreetingBar(
    quoteIndex: Int,
    userProfile: CloudUserProfile?,
    isSyncing: Boolean,
    onCycleQuote: () -> Unit,
    onProfileClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val now = rememberHeaderTime()
    val period = HomeGreeting.at(now.hour)
    val greeting = remember(period, userProfile?.displayName, accent) {
        val name = userProfile?.displayName?.trim()?.takeWhile { !it.isWhitespace() }
        buildAnnotatedString {
            append(uiLabel(period.title).removeSuffix("?"))
            if (!name.isNullOrEmpty()) {
                append(", ")
                withStyle(SpanStyle(color = accent)) { append(name) }
            }
            if (uiLabel(period.title).endsWith('?')) append("?")
        }
    }
    val line = uiLabel(period.lines[(quoteIndex + now.dayOfYear) % period.lines.size])
    val cycle = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null, onClickLabel = uiText(R.string.ui_next_greeting), onClick = onCycleQuote
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.heightIn(min = 48.dp).weight(1f).then(cycle),
                verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.breeze_emblem), null,
                    colorFilter = ColorFilter.tint(accent), modifier = Modifier.size(26.dp))
                Text("Breeze", Modifier.padding(start = 8.dp), color = colors.textPrimary,
                    fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            HomeProfileAvatarButton(userProfile, isSyncing, onProfileClick)
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().heightIn(min = 68.dp).then(cycle),
            verticalArrangement = Arrangement.Center
        ) {
            Text(greeting, color = colors.textPrimary, fontSize = 29.sp, lineHeight = 34.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-1.05).sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            if (BreezeTheme.batterySaver) {
                HomeQuote(line)
            } else {
                AnimatedContent(
                    targetState = line,
                    transitionSpec = {
                        (fadeIn(tween(170)) togetherWith fadeOut(tween(110))).using(null)
                    },
                    label = "home_quote_swap"
                ) { HomeQuote(it) }
            }
        }
    }
}

@Composable
private fun HomeQuote(quote: String) {
    Text(quote, color = BreezeTheme.colors.textSecondary, fontSize = 14.sp, lineHeight = 19.sp,
        maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun HomeSearchButton(modifier: Modifier, onVoice: () -> Unit, onOpen: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    SearchBarFrame(
        modifier = modifier,
        tap = Modifier.clickable(interactionSource = interaction, indication = null, onClick = touchAction(onOpen)),
        onVoice = onVoice
    ) {
        SearchHint()
    }
}

// Only the glass expands. Both endpoints share the same measured row, baseline and icon slots.
@Composable
private fun SearchBarFrame(
    modifier: Modifier,
    tap: Modifier,
    onVoice: () -> Unit,
    reveal: State<Float>? = null,
    focused: Boolean = false,
    onBack: (() -> Unit)? = null,
    field: @Composable BoxScope.() -> Unit
) {
    val ink = BreezeTheme.colors.textPrimary
    Box(modifier.fillMaxWidth().padding(horizontal = 20.dp).height(52.dp)) {
        val expansion = if (reveal == null) Modifier else Modifier.graphicsLayer {
            scaleX = 1f + reveal.value * 8.dp.toPx() / size.width.coerceAtLeast(1f)
        }
        SearchGlass(Modifier.matchParentSize().then(expansion), focused = focused) { reflections ->
            Box(Modifier.fillMaxSize().then(reflections))
        }
        Row(
            Modifier.fillMaxSize().clip(CircleShape).then(tap).padding(start = 10.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val back = if (onBack == null) Modifier else Modifier.clip(CircleShape).elasticClick(onClick = onBack)
            Box(Modifier.size(34.dp).then(back), contentAlignment = Alignment.Center) {
                val fade = if (reveal == null) Modifier else Modifier.graphicsLayer {
                    alpha = 1f - searchContentFraction(reveal.value)
                }
                Icon(Icons.Rounded.Search, null, Modifier.size(22.dp).then(fade), tint = ink)
                if (reveal != null) {
                    Box(Modifier.graphicsLayer { alpha = searchContentFraction(reveal.value) }) {
                        GlassBackIcon(34.dp)
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart, content = field)
            VoiceSearchButton(onVoice)
        }
    }
}

private fun searchContentFraction(progress: Float): Float {
    val t = ((progress - .25f) / .5f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
private fun SearchHint(modifier: Modifier = Modifier) {
    val colors = BreezeTheme.colors
    Text(
        uiText(R.string.ui_search_songs_artists_playlists),
        modifier = modifier,
        color = if (BreezeTheme.glassEnabled && colors.isDark) colors.textPrimary.copy(alpha = .76f)
            else colors.textSecondary,
        fontSize = 15.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
    )
}

@Composable
internal fun SearchGlass(
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
    focused: Boolean = false,
    content: @Composable (Modifier) -> Unit
) {
    val colors = BreezeTheme.colors
    val glass = BreezeTheme.glassEnabled
    val dark = colors.isDark
    val accent = BreezeTheme.palette.primary
    val rim = remember(dark, focused, accent) {
        val light = Color.White
        val shade = if (focused) accent else if (dark) Color.White else Color(0xFF273043)
        BorderStroke(1.dp, Brush.linearGradient(
            0f to light.copy(alpha = if (dark) 0.54f else 0.95f),
            0.24f to shade.copy(alpha = if (focused) 0.60f else 0.16f),
            0.58f to shade.copy(alpha = if (focused) 0.34f else 0.08f),
            0.91f to shade.copy(alpha = if (dark) 0.34f else 0.20f),
            1f to light.copy(alpha = 0.65f)
        ))
    }
    // The inline search button has a uniform background. Cache its reflections
    // instead of recording and sampling the entire scrolling feed.
    val reflections = if (!glass) Modifier else Modifier.drawWithCache {
        val sheen = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) 0.19f else 0.90f),
            0.14f to Color.White.copy(alpha = if (dark) 0.06f else 0.38f),
            0.55f to Color.Transparent,
            0.91f to Color.Black.copy(alpha = if (dark) 0.09f else 0.045f),
            1f to Color.White.copy(alpha = if (dark) 0.14f else 0.68f)
        )
        val reflection = Brush.horizontalGradient(
            0f to accent.copy(alpha = if (dark) 0.15f else 0.09f),
            0.24f to Color.Transparent,
            0.74f to Color.Transparent,
            1f to accent.copy(alpha = if (dark) 0.08f else 0.055f)
        )
        onDrawBehind {
            drawRect(reflection)
            drawRect(sheen)
        }
    }
    val fill = if (glass) lerp(colors.scaffoldBg, colors.elevatedSurfaceBg, 0.56f) else colors.elevatedSurfaceBg
    val border = if (glass) rim else BorderStroke(1.dp, colors.borderSubtle)
    if (onOpen == null) {
        Surface(modifier = modifier, color = fill, shape = CircleShape, border = border) {
            content(reflections)
        }
    } else {
        Surface(onClick = onOpen, modifier = modifier, color = fill, shape = CircleShape, border = border) {
            content(reflections)
        }
    }
}

@Composable
private fun HomeProfileAvatarButton(
    userProfile: CloudUserProfile?,
    isSyncing: Boolean,
    onClick: () -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val accentText = BreezeTheme.accentText

    Surface(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = if (isSyncing) uiText(R.string.ui_account_syncing) else uiText(R.string.ui_account_and_sync) }
            .padding(3.dp),
        shape = CircleShape,
        color = colors.elevatedSurfaceBg,
        border = BorderStroke(
            width = if (isSyncing && userProfile != null) 1.5.dp else 1.dp,
            color = when {
                isSyncing && userProfile != null -> palette.primary.copy(alpha = 0.80f)
                userProfile != null -> palette.primary.copy(alpha = 0.36f)
                else -> colors.borderSubtle
            }
        ),
        shadowElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (userProfile != null) {
                ProfileAvatar(
                    photoUrl = userProfile.photoUrl,
                    displayName = userProfile.displayName,
                    accentBorder = palette.primary,
                    size = 34.dp,
                    borderWidth = 1.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.CloudSync,
                    contentDescription = uiText(R.string.ui_sign_in_sync),
                    tint = accentText,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun PinnedSearchBar(
    modifier: Modifier,
    reveal: State<Float>,
    query: String,
    exiting: Boolean,
    keyboardOnEntry: Boolean,
    onVoice: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var hasFieldFocus by remember { mutableStateOf(false) }

    // BasicTextField starts the IME on focus. Only request it explicitly
    // when the field already owns focus and the user taps again.
    fun editQuery() {
        if (exiting) return
        if (hasFieldFocus) keyboardController?.show() else focusRequester.requestFocus()
    }

    LaunchedEffect(focusRequester, exiting, keyboardOnEntry) {
        if (exiting || !keyboardOnEntry) return@LaunchedEffect
        snapshotFlow { reveal.value >= .92f }.first { it }
        if (!hasFieldFocus) focusRequester.requestFocus()
    }

    val tapInteraction = remember { MutableInteractionSource() }
    SearchBarFrame(
        modifier = modifier.padding(vertical = 6.dp),
        tap = Modifier.clickable(interactionSource = tapInteraction, indication = null) {
            editQuery()
        },
        onVoice = onVoice,
        reveal = reveal,
        focused = hasFieldFocus,
        onBack = onClear
    ) {
        // The hint keeps its full width even as the clear button leaves with the query.
        val hint = if (query.isEmpty()) Modifier else Modifier.graphicsLayer {
            alpha = 1f - searchContentFraction(reveal.value)
        }.clearAndSetSemantics { }
        SearchHint(hint)
        Row(
            Modifier.fillMaxSize().graphicsLayer { alpha = searchContentFraction(reveal.value) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = query,
                readOnly = exiting,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = colors.textPrimary, fontSize = 15.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp
                ),
                cursorBrush = SolidColor(palette.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { inner() }
                },
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .focusRequester(focusRequester)
                    .onFocusChanged { hasFieldFocus = it.isFocused }
            )
            if (query.isNotEmpty()) {
                SearchAction(onClick = {
                    onQueryChange("")
                    editQuery()
                }) {
                    Icon(Icons.Rounded.Close, uiText(R.string.ui_clear_search),
                        Modifier.size(19.dp), tint = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun HomeMoodPillsBar(
    activeMood: String,
    onSelectMood: (String) -> Unit
) {
    LazyRow(
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(breezeMoods, key = { it.first }) { (id, label) ->
            GlassFilterPill(uiLabel(label), activeMood == id) { onSelectMood(id) }
        }
    }
}

// These filters sit on a flat background. Cache the rim and reflections rather
// than capturing the feed into a separate render layer for each visible chip.
@Composable
internal fun GlassFilterPill(label: String, selected: Boolean, onSelect: () -> Unit) {
    val c = BreezeTheme.colors
    val glass = BreezeTheme.glassEnabled
    val accent = BreezeTheme.accentText
    val input = remember { MutableInteractionSource() }
    val active = animateFloatAsState(if (selected) 1f else 0f, tween(if (glass) 190 else 0),
        label = "filterSelection")
    val rim = remember(c.isDark, selected, accent, glass, c.borderSubtle) {
        if (!glass) BorderStroke(1.dp, c.borderSubtle) else {
            val edge = if (selected) accent else if (c.isDark) Color.White else Color(0xFF384761)
            BorderStroke(1.dp, Brush.linearGradient(
                0f to Color.White.copy(alpha = if (c.isDark) 0.54f else 1f),
                0.30f to edge.copy(alpha = if (selected) 0.56f else 0.16f),
                0.62f to edge.copy(alpha = if (selected) 0.28f else 0.08f),
                1f to edge.copy(alpha = if (selected) 0.74f else 0.32f)
            ))
        }
    }
    val idle = c.chipIdleBg
    Surface(
        modifier = Modifier.heightIn(min = 40.dp)
            .elasticFeedback(input, compression = .055f)
            .clip(CircleShape)
            .selectable(selected, interactionSource = input, indication = null,
                role = Role.Tab, onClick = if (selected) onSelect else touchAction(onSelect)),
        color = Color.Transparent, shape = CircleShape, border = rim
    ) {
        Box(Modifier.drawWithCache {
            val highlights = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (c.isDark) 0.18f else 0.88f),
                0.27f to Color.Transparent,
                0.82f to Color.Transparent,
                1f to Color.White.copy(alpha = if (c.isDark) 0.085f else 0.38f)
            )
            val tint = Brush.horizontalGradient(
                listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.11f), accent.copy(alpha = 0.19f))
            )
            onDrawBehind {
                drawRect(idle)
                if (active.value > 0f) drawRect(tint, alpha = active.value)
                if (glass) drawRect(highlights)
            }
        }.padding(horizontal = 15.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (selected) c.textPrimary else c.textSecondary,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp, maxLines = 1)
        }
    }
}

@Composable
private fun PinnedFavoritesShelf(
    items: List<MediaItem>,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    onPlayAll: () -> Unit,
    onTrackClick: (MediaItem) -> Unit,
    onTrackLongClick: (MediaItem) -> Unit
) = QuickPicksShelf(
    title = uiText(R.string.ui_pinned_favorites), items = items, currentPlayingId = currentPlayingId,
    isAudioPlaying = isAudioPlaying, onAction = onPlayAll, onTrackClick = onTrackClick,
    onTrackLongClick = onTrackLongClick, playAll = true
)

@Composable
private fun ListenAgainShelf(
    title: String,
    followsFlow: Boolean = false,
    items: List<MediaItem>,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    onViewAll: () -> Unit,
    onTrackClick: (MediaItem) -> Unit,
    onTrackLongClick: (MediaItem) -> Unit
) {
    val uniqueItems = remember(items) { items.distinctBy { it.id } }
    val batterySaver = BreezeTheme.batterySaver
    val gridState = rememberLazyGridState()
    val snapFling = rememberSnapFlingBehavior(
        snapLayoutInfoProvider = remember(gridState) { SnapLayoutInfoProvider(gridState) }
    )
    val screen = LocalConfiguration.current.screenWidthDp.dp
    val tileWidth = (screen - if (uniqueItems.size <= 2) 40.dp else 84.dp).coerceIn(200.dp, 340.dp)
    val tileHeight = with(LocalDensity.current) { maxOf(76.dp, 38.sp.toDp() + 22.dp) }
    val gridHeight = if (uniqueItems.size <= 1) tileHeight else tileHeight * 2 + 10.dp

    // Only scroll smoothly back to column 0 when the user was scrolled past column 0;
    // avoids interrupting animateItemPlacement when card is already at start (fixes thumbnail blink)
    val topId = uniqueItems.firstOrNull()?.id
    LaunchedEffect(topId) {
        if (topId != null && topId == currentPlayingId && gridState.firstVisibleItemIndex > 0) {
            if (batterySaver) {
                gridState.scrollToItem(0, 0)
            } else {
                gridState.animateScrollToItem(0)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        HomeShelfHeader(
            title = title,
            topPadding = if (followsFlow) 6.dp else 22.dp,
            trailing = {
                HomeShelfActionPill(
                    label = uiText(R.string.ui_view_all),
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    onTap = onViewAll
                )
            }
        )
        LazyHorizontalGrid(
            rows = GridCells.Fixed(if (uniqueItems.size <= 1) 1 else 2),
            state = gridState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(gridHeight)
        ) {
            items(
                items = uniqueItems,
                key = { it.id },
                contentType = { "listen_again_card" }
            ) { song ->
                val itemMod = if (batterySaver) {
                    Modifier.width(tileWidth)
                } else {
                    Modifier
                        .width(tileWidth)
                        .animateItemPlacement(
                            animationSpec = spring(
                                dampingRatio = 0.92f,
                                stiffness = 420f
                            )
                        )
                }
                HomeTrackRow(
                    history = true,
                    video = song,
                    isPlaying = currentPlayingId == song.id,
                    isAudioPlaying = currentPlayingId == song.id && isAudioPlaying,
                    modifier = itemMod,
                    onClick = { onTrackClick(song) },
                    onLongClick = { onTrackLongClick(song) }
                )
            }
        }
    }
}

@Composable
private fun StandardHomeShelf(
    title: String,
    items: List<MediaItem>,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    onPlayAll: () -> Unit,
    onTrackClick: (MediaItem) -> Unit,
    onTrackLongClick: (MediaItem) -> Unit
) {
    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)
    val screen = LocalConfiguration.current.screenWidthDp.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        HomeShelfHeader(
            title = title,
            trailing = {
                HomeShelfActionPill(
                    label = uiText(R.string.ui_play_all),
                    icon = Icons.Rounded.PlayArrow,
                    onTap = onPlayAll
                )
            }
        )
        LazyRow(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.id }, contentType = { "standard_card" }) { track ->
                DashboardVideoCard(
                    cardSize = ((screen - 80.dp) / 2).coerceIn(108.dp, 184.dp),
                    video = track,
                    isPlaying = currentPlayingId == track.id,
                    isAudioPlaying = currentPlayingId == track.id && isAudioPlaying,
                    onClick = { onTrackClick(track) },
                    onLongClick = { onTrackLongClick(track) }
                )
            }
        }
    }
}

@Composable
private fun LargeHomeShelf(
    title: String,
    tag: String?,
    items: List<MediaItem>,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    onPlayAll: () -> Unit,
    onTrackClick: (MediaItem) -> Unit,
    onTrackLongClick: (MediaItem) -> Unit
) {
    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)
    val screen = LocalConfiguration.current.screenWidthDp.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        HomeShelfHeader(
            title = title,
            trailing = {
                HomeShelfActionPill(
                    label = uiText(R.string.ui_play_all),
                    icon = Icons.Rounded.PlayArrow,
                    onTap = onPlayAll
                )
            }
        )
        LazyRow(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.id }, contentType = { "large_card" }) { track ->
                LargeFeatureCard(
                    cardWidth = (screen - 84.dp).coerceIn(204.dp, 344.dp),
                    video = track,
                    isPlaying = currentPlayingId == track.id,
                    isAudioPlaying = currentPlayingId == track.id && isAudioPlaying,
                    tag = tag,
                    onClick = { onTrackClick(track) },
                    onLongClick = { onTrackLongClick(track) }
                )
            }
        }
    }
}

@Composable
private fun QuickPicksShelf(
    title: String,
    items: List<MediaItem>,
    currentPlayingId: String?,
    isAudioPlaying: Boolean,
    onAction: () -> Unit,
    onTrackClick: (MediaItem) -> Unit,
    onTrackLongClick: (MediaItem) -> Unit,
    playAll: Boolean = false
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val columnWidth = (screenWidth - if (items.size <= 3) 40.dp else 76.dp).coerceIn(190.dp, 380.dp)
    val groups = remember(items) { items.chunked(3) }
    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)
    val baseViewConfig = LocalViewConfiguration.current
    val horizontalViewConfig = remember(baseViewConfig) {
        ScaledTouchSlopViewConfiguration(baseViewConfig, slopScale = 1.55f)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        HomeShelfHeader(
            title = title,
            trailing = {
                HomeShelfActionPill(
                    label = if (playAll) uiText(R.string.ui_play_all) else uiText(R.string.ui_shuffle),
                    icon = if (playAll) Icons.Rounded.PlayArrow else Icons.Rounded.Shuffle,
                    onTap = onAction
                )
            }
        )
        CompositionLocalProvider(LocalViewConfiguration provides horizontalViewConfig) {
            LazyRow(
                state = listState,
                userScrollEnabled = groups.size > 1,
                flingBehavior = snapFling,
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(groups, key = { it.first().id }, contentType = { "quick_pick_group" }) { group ->
                    CompositionLocalProvider(LocalViewConfiguration provides baseViewConfig) {
                        Column(
                            modifier = Modifier.width(columnWidth),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            group.forEach { song ->
                                HomeTrackRow(
                                    video = song,
                                    isPlaying = currentPlayingId == song.id,
                                    isAudioPlaying = currentPlayingId == song.id && isAudioPlaying,
                                    onClick = { onTrackClick(song) },
                                    onLongClick = { onTrackLongClick(song) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private class ScaledTouchSlopViewConfiguration(
    private val base: ViewConfiguration,
    private val slopScale: Float
) : ViewConfiguration by base {
    override val touchSlop: Float
        get() = base.touchSlop * slopScale
}
