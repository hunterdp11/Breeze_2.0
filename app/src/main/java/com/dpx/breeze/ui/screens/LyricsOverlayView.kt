package com.dpx.breeze.ui.screens

import androidx.compose.foundation.lazy.LazyColumn
import com.dpx.breeze.ui.components.softLyricEdges
import com.dpx.breeze.R
import com.dpx.breeze.ui.components.sheetHandle
import com.dpx.breeze.ui.components.sheetContentMotion
import com.dpx.breeze.uiText

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import com.dpx.breeze.ui.components.BreezePlaybackGlyph
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.data.LrcParser
import com.dpx.breeze.data.LyricLine
import com.dpx.breeze.data.LyricWord
import com.dpx.breeze.data.LyricsData
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.BreezeGlassBackdropState
import com.dpx.breeze.ui.components.breezeGlassBackdropSource
import com.dpx.breeze.ui.components.breezeLiquidGlassDockSurface
import com.dpx.breeze.ui.components.rememberControlGlass
import com.dpx.breeze.ui.components.rememberBreezeGlassBackdrop
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private fun String.needsJoinedLyricShaping() = any { it in '\u0900'..'\u0DFF' }

private val LyricLineBaseStyle = TextStyle(
    fontSize = 27.sp,
    lineHeight = 35.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.5).sp
)

private val LyricRomajiStyle = TextStyle(
    fontSize = 15.sp,
    fontWeight = FontWeight.Medium,
    lineHeight = 20.sp
)

private val LyricTranslationStyle = TextStyle(
    fontSize = 14.5.sp,
    fontWeight = FontWeight.Medium,
    lineHeight = 20.sp
)

@Composable
fun LyricsOverlayView(
    mediaItem: MediaItem,
    lyricsData: LyricsData?,
    lines: List<LyricLine>,
    isLoading: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMsProvider: () -> Long,
    livePositionProvider: () -> Long = positionMsProvider,
    durationMs: Long,
    showTranslation: Boolean,
    isTranslating: Boolean,
    onSeekFraction: (Float) -> Unit,
    onSeekMs: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleTranslation: () -> Unit,
    onRefresh: () -> Unit,
    splitPlayer: Boolean = false,
    sharedBackdrop: BreezeGlassBackdropState? = null,
    isVisible: Boolean = true,
    sheetProgressProvider: () -> Float = { 1f },
    onSheetDragDelta: (Float) -> Unit,
    onSheetRelease: (Float?) -> Unit,
    onClose: () -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val scope = rememberCoroutineScope()

    val extractedPalette = rememberArtworkPalette(
        artUri = mediaItem.artUri,
        isDark = colors.isDark,
        fallbackPrimary = palette.primary,
        fallbackSecondary = palette.tertiary
    )
    val artAccent by animateColorAsState(
        targetValue = extractedPalette.accent,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "lyrics_art_accent"
    )
    val primaryGlow by animateColorAsState(
        targetValue = extractedPalette.topGlow,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "lyrics_primary_glow"
    )
    val secondaryGlow by animateColorAsState(
        targetValue = extractedPalette.bottomGlow,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "lyrics_secondary_glow"
    )
    val tertiaryGlow by animateColorAsState(
        targetValue = extractedPalette.tertiaryGlow,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "lyrics_tertiary_glow"
    )
    val quaternaryGlow by animateColorAsState(
        targetValue = extractedPalette.quaternaryGlow,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "lyrics_quaternary_glow"
    )
    val backdropBase by animateColorAsState(
        targetValue = extractedPalette.backdropBase,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "lyrics_backdrop_base"
    )
    val accentText = remember(artAccent, colors.isDark) {
        ensureReadableAccent(artAccent, isDark = colors.isDark)
    }
    val onArtAccent = remember(artAccent) {
        if (artAccent.luminance() > 0.56f) Color(0xFF0F172A) else Color.White
    }

    // Follow the service player's media clock. Give a new line tap priority
    // over a late position sample from the previous seek.
    val seekClock = remember(mediaItem.id, isVisible) { LyricSeekClock() }
    val livePosState = remember(mediaItem.id) { mutableLongStateOf(livePositionProvider()) }

    LaunchedEffect(isPlaying, isBuffering, mediaItem.id, isVisible) {
        fun syncClock() {
            livePosState.longValue = seekClock.sample(livePositionProvider(), android.os.SystemClock.elapsedRealtime())
        }
        if (!isVisible) return@LaunchedEffect
        syncClock()
        if (!isPlaying || isBuffering) {
            // A sampled progress tick can predate the pause. Use it only as a wake-up.
            snapshotFlow { positionMsProvider() }.collect {
                syncClock()
            }
            return@LaunchedEffect
        }

        while (true) {
            withFrameNanos {
                syncClock()
            }
        }
    }

    val isSynced = lyricsData?.hasSynced == true && lines.isNotEmpty()
    val activeIndex by remember(lines, isSynced, livePosState) {
        derivedStateOf {
            if (!isSynced) -1 else LrcParser.indexForPosition(livePosState.longValue, lines)
        }
    }

    var userScrolledAway by remember(mediaItem.id, isVisible) { mutableStateOf(false) }

    val liveGlass = BreezeTheme.glassEnabled && android.os.Build.VERSION.SDK_INT >= 33
    val capsuleBackdrop = sharedBackdrop ?: rememberBreezeGlassBackdrop(enabled = liveGlass && !splitPlayer, fallbackBg = backdropBase)
    val backdropInteraction = remember { MutableInteractionSource() }
    // Build the layers before reveal and hold the artwork clock during the morph.
    val settled by remember { derivedStateOf { sheetProgressProvider() >= 0.999f } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (splitPlayer) colors.scaffoldBg.copy(alpha = if (colors.isDark) .40f else .60f) else backdropBase)
    ) {
        if (!splitPlayer) {
            // Sample just the artwork. Text, seek progress and icons never enter the lens.
            Box(Modifier.matchParentSize().breezeGlassBackdropSource(capsuleBackdrop)) {
                FluidPlayerBackdrop(
                    primaryGlow = primaryGlow,
                    secondaryGlow = secondaryGlow,
                    tertiaryGlow = tertiaryGlow,
                    quaternaryGlow = quaternaryGlow,
                    backdropBase = backdropBase,
                    scaffoldBg = colors.scaffoldBg,
                    isDark = colors.isDark,
                    isAmoled = colors.isAmoled,
                    artUri = mediaItem.artUri,
                    intensity = 1.0f,
                    isAnimating = settled && isPlaying,
                    modifier = Modifier.clickable(
                        interactionSource = backdropInteraction,
                        indication = null,
                        onClick = {}
                    )
                )
                if (!BreezeTheme.batterySaver) {
                    LyricsAmbientAurora(
                        primaryGlow = primaryGlow,
                        secondaryGlow = secondaryGlow,
                        tertiaryGlow = tertiaryGlow,
                        isDark = colors.isDark,
                        isAmoled = colors.isAmoled,
                        sheetProgressProvider = sheetProgressProvider
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .sheetContentMotion(sheetProgressProvider)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Breeze clean compact top header with swipe-down dismiss
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetHandle(isVisible, onSheetDragDelta, onSheetRelease)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = colors.elevatedSurfaceBg,
                        border = BorderStroke(0.7.dp, colors.borderSubtle),
                        shadowElevation = if (BreezeTheme.batterySaver) 0.dp else 6.dp
                    ) {
                        AlbumImage(
                            model = mediaItem.artUri,
                            contentDescription = mediaItem.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaItem.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = colors.textPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp
                        )
                        Text(
                            text = mediaItem.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = colors.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    if (lines.isNotEmpty()) {
                        BouncyCircleAction(
                            size = 36.dp,
                            bgColor = if (showTranslation) artAccent.copy(alpha = 0.22f) else colors.chipIdleBg,
                            borderColor = if (showTranslation) artAccent.copy(alpha = 0.45f) else colors.borderSubtle,
                            onClick = onToggleTranslation
                        ) {
                            if (isTranslating) {
                                CircularProgressIndicator(
                                    color = accentText,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(15.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = uiText(R.string.ui_translate_lyrics),
                                    tint = if (showTranslation) accentText else colors.textSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(7.dp))
                    }

                    BouncyCircleAction(
                        size = 36.dp,
                        bgColor = colors.chipIdleBg,
                        borderColor = colors.borderSubtle,
                        onClick = onClose
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = uiText(R.string.ui_close_lyrics),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            // Main Breeze Floating Lyrics Viewport (focal upper-third anchor + soft depth)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val density = LocalDensity.current
                val viewportHeightPx = with(density) { maxHeight.toPx() }
                val focalOffsetPx = -(viewportHeightPx * 0.22f).toInt()
                val topPad = (maxHeight * 0.14f).coerceIn(28.dp, 88.dp)
                val bottomPad = (maxHeight * 0.46f).coerceIn(120.dp, 260.dp)
                val showIntroInterlude by remember(lines, isSynced, livePosState) {
                    derivedStateOf {
                        isSynced && lines.isNotEmpty() &&
                            lines.first().startMs > 4200L &&
                            livePosState.longValue < lines.first().startMs - 300L
                    }
                }

                // Start directly at the playing line. No throwaway composition at line zero.
                val listState = remember(mediaItem.id, isSynced, isLoading) {
                    val focus = isSynced && !showIntroInterlude && activeIndex >= 0
                    LazyListState(
                        if (focus) activeIndex else 0,
                        if (focus) focalOffsetPx else 0
                    )
                }

                // Detect ONLY real user drag interactions (ignore programmatic animateScrollToItem!)
                LaunchedEffect(listState, mediaItem.id) {
                    listState.interactionSource.interactions.collect { interaction ->
                        if (interaction is DragInteraction.Start) {
                            userScrolledAway = true
                        }
                    }
                }

                var firstSync by remember(listState, isVisible) { mutableStateOf(true) }
                LaunchedEffect(listState, activeIndex, userScrolledAway, showIntroInterlude, isVisible) {
                    if (!isVisible || !isSynced || isLoading || userScrolledAway) return@LaunchedEffect
                    if (firstSync) {
                        firstSync = false
                        val now = livePositionProvider()
                        val target = LrcParser.indexForPosition(now, lines)
                        val focus = target >= 0 && now >= lines.first().startMs - 300L
                        listState.scrollToItem(if (focus) target else 0, if (focus) focalOffsetPx else 0)
                        return@LaunchedEffect
                    }
                    if (showIntroInterlude) listState.animateScrollToItem(0, 0)
                    else if (activeIndex >= 0) listState.breezeSmoothScrollTo(activeIndex, focalOffsetPx)
                }

                when {
                    isLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = artAccent, strokeWidth = 2.6.dp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = uiText(R.string.ui_syncing_lyrics),
                                color = colors.textSecondary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    lyricsData?.instrumental == true -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                modifier = Modifier.size(64.dp),
                                shape = CircleShape,
                                color = artAccent.copy(alpha = 0.16f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = accentText,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = uiText(R.string.ui_instrumental_track),
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uiText(R.string.ui_sit_back_and_enjoy_the_music),
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }

                    lines.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                modifier = Modifier.size(64.dp),
                                shape = CircleShape,
                                color = colors.chipIdleBg,
                                border = BorderStroke(0.9.dp, colors.borderSubtle)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Lyrics,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = uiText(R.string.ui_no_lyrics_available),
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = uiText(R.string.ui_could_not_match_synced_lyrics_for_this_track_yet),
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Surface(
                                modifier = Modifier.bouncyPress(onClick = onRefresh),
                                shape = CircleShape,
                                color = artAccent.copy(alpha = 0.18f),
                                border = BorderStroke(0.9.dp, artAccent.copy(alpha = 0.40f))
                            ) {
                                Row(
                                    modifier = Modifier.then(rememberControlGlass()).padding(horizontal = 16.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = accentText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = uiText(R.string.ui_retry_search),
                                        color = accentText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().softLyricEdges(),
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = topPad,
                                bottom = bottomPad
                            )
                        ) {
                            if (showIntroInterlude) {
                                item(key = "intro_interlude", contentType = "interlude") {
                                    BreezeInterludeDots(
                                        visible = isVisible,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(vertical = 14.dp)
                                    )
                                }
                            }

                            itemsIndexed(
                                items = lines,
                                key = { idx, line -> "${idx}_${line.startMs}" },
                                contentType = { _, line -> if (line.isBlank) "blank_gap" else "lyric_row" }
                            ) { index, line ->
                                if (line.isBlank) {
                                    val isCurrentGap = isSynced && index == activeIndex
                                    val gapDuration = (line.endMs ?: (line.startMs + 2000L)) - line.startMs
                                    if (isCurrentGap && gapDuration >= 3000L) {
                                        BreezeInterludeDots(
                                            visible = isVisible,
                                            color = colors.textPrimary,
                                            modifier = Modifier.padding(vertical = 14.dp)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.height(18.dp))
                                    }
                                } else {
                                    val distance = if (activeIndex >= 0) abs(index - activeIndex) else 1
                                    val isCurrent = isSynced && index == activeIndex
                                    val targetAlpha = when {
                                        !isSynced -> if (colors.isDark) 0.90f else 0.96f
                                        userScrolledAway -> when {
                                            isCurrent -> 1.0f
                                            distance == 1 -> if (colors.isDark) 0.84f else 0.90f
                                            else -> if (colors.isDark) 0.72f else 0.80f
                                        }
                                        isCurrent -> 1.0f
                                        distance == 1 -> if (colors.isDark) 0.48f else 0.58f
                                        distance == 2 -> if (colors.isDark) 0.30f else 0.40f
                                        else -> if (colors.isDark) 0.18f else 0.26f
                                    }

                                    BreezeLyricRow(
                                        line = line,
                                        index = index,
                                        activeIndex = activeIndex,
                                        isCurrent = isCurrent,
                                        isSynced = isSynced,
                                        userScrolledAway = userScrolledAway,
                                        visible = isVisible,
                                        targetAlpha = targetAlpha,
                                        livePosProvider = { livePosState.longValue },
                                        primaryTextColor = colors.textPrimary,
                                        subTextColor = colors.textSecondary,
                                        accentColor = accentText,
                                        isDark = colors.isDark,
                                        showTranslation = showTranslation,
                                        onTap = {
                                            if (isSynced) {
                                                userScrolledAway = false
                                                seekClock.seek(line.startMs, android.os.SystemClock.elapsedRealtime())
                                                livePosState.longValue = line.startMs
                                                onSeekMs(line.startMs)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = isSynced && userScrolledAway && activeIndex >= 0,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(180)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .bouncyPress {
                                        userScrolledAway = false
                                        scope.launch {
                                            val targetIdx = (if (showIntroInterlude) activeIndex + 1 else activeIndex).coerceAtLeast(0)
                                            listState.breezeSmoothScrollTo(targetIdx, focalOffsetPx)
                                        }
                                    },
                                shape = CircleShape,
                                color = artAccent,
                                shadowElevation = if (BreezeTheme.batterySaver) 0.dp else 10.dp
                            ) {
                                Row(
                                    modifier = Modifier.then(rememberControlGlass()).padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = uiText(R.string.ui_resume_sync),
                                        tint = onArtAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = uiText(R.string.ui_resume_sync),
                                        color = onArtAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Spacious scrubber + sleek centered Dynamic Island transport capsule
            LyricsDynamicIslandDock(
                backdrop = if (splitPlayer) sharedBackdrop else if (liveGlass) capsuleBackdrop else null,
                livePosProvider = { livePosState.longValue },
                durationMs = durationMs,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                artAccent = artAccent,
                accentText = accentText,
                onArtAccent = onArtAccent,
                onSeekFraction = { fraction ->
                    if (durationMs > 0L) {
                        val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
                        seekClock.seek(target, android.os.SystemClock.elapsedRealtime())
                        livePosState.longValue = target
                    }
                    onSeekFraction(fraction)
                },
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = { seekClock.reset(); onPrevious() }
            )
        }
    }
}

@Composable
private fun LyricsDynamicIslandDock(
    backdrop: BreezeGlassBackdropState?,
    livePosProvider: () -> Long,
    durationMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    artAccent: Color,
    accentText: Color,
    onArtAccent: Color,
    onSeekFraction: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    val colors = BreezeTheme.colors
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    val displayedSec by remember(durationMs, livePosProvider) {
        derivedStateOf {
            val s = scrubFraction
            if (s != null && durationMs > 0L) {
                (durationMs * s.coerceIn(0f, 1f)).toLong() / 1000L
            } else {
                livePosProvider() / 1000L
            }
        }
    }
    val formattedDuration = remember(durationMs) { formatLyricsClock(durationMs) }
    val playCorner by animateDpAsState(
        targetValue = if (isPlaying) 15.dp else 21.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "lyrics_play_corner"
    )

    val islandBg = if (colors.isDark) {
        lerp(Color(0xFF0E1019), artAccent, 0.12f).copy(alpha = 0.36f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val islandBorder = if (colors.isDark) Color.White.copy(alpha = 0.16f) else Color(0xFF09090B).copy(alpha = 0.12f)
    val seekTrackIdle = if (colors.isDark) Color.White.copy(alpha = 0.20f) else Color(0xFF09090B).copy(alpha = 0.14f)
    val idleTimestampColor = if (colors.isDark) Color.White.copy(alpha = 0.62f) else Color(0xFF09090B).copy(alpha = 0.68f)
    val controlIconTint = if (colors.isDark) Color.White.copy(alpha = 0.90f) else Color(0xFF09090B)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Spacious full-width seekbar + aligned tabular timestamps
        BreezeFluidSeekBar(
            fractionProvider = {
                val s = scrubFraction
                if (s != null) {
                    s.coerceIn(0f, 1f)
                } else if (durationMs > 0L) {
                    (livePosProvider().toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
            },
            durationMs = durationMs,
            activeStartColor = lerp(artAccent, Color.White, if (colors.isDark) 0.38f else 0.07f),
            inactiveTrackColor = seekTrackIdle,
            showMeteor = true,
            thumbColor = if (colors.isDark) Color.White else accentText,
            onScrubChanged = { scrubFraction = it },
            onSeekCommitted = {
                scrubFraction = null
                onSeekFraction(it)
            },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatLyricsClockSeconds(displayedSec),
                style = TextStyle(
                    color = if (scrubFraction != null) accentText else idleTimestampColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
            Text(
                text = formattedDuration,
                style = TextStyle(
                    color = idleTimestampColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Reuse the artwork layer. Only the backdrop bends, never the controls.
        val lens = if (backdrop == null) Modifier else Modifier
            .graphicsLayer()
            .breezeLiquidGlassDockSurface(
                state = backdrop,
                enabled = true,
                tintColor = Color.Transparent,
                isDark = colors.isDark,
                clearBackdrop = true,
                liquidCenter = true,
                blurRadius = 0.dp,
                refractionHeight = 9.dp,
                refractionAmount = (-10).dp,
                zoomAmount = 0.13f,
                chromaticAberration = 0.075f,
                saturation = 1f,
                rimIntensity = 0f, // The shared control draws the single outer rim.
                fallbackColorOverride = islandBg
            )
            .then(rememberControlGlass())
        Surface(
            modifier = Modifier.height(54.dp),
            shape = CircleShape,
            color = if (backdrop == null) islandBg else Color.Transparent,
            border = if (backdrop == null) BorderStroke(0.85.dp, islandBorder) else null,
            shadowElevation = if (colors.isDark || BreezeTheme.batterySaver) 0.dp else 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(lens)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BouncyIconControl(size = 40.dp, onClick = onPrevious) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = uiText(R.string.ui_previous),
                        tint = controlIconTint,
                        modifier = Modifier.size(23.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .bouncyPress(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(playCorner),
                        color = artAccent.copy(alpha = if (colors.isDark) 0.85f else 0.92f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    color = onArtAccent,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(17.dp)
                                )
                            } else {
                                BreezePlaybackGlyph(
                                    isPlaying, Icons.Rounded.Pause, onArtAccent,
                                    modifier = Modifier.size(26.dp),
                                    pauseFraction = 24f / 26f
                                )
                            }
                        }
                    }
                }

                BouncyIconControl(size = 40.dp, onClick = onNext) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = uiText(R.string.ui_next_alt),
                        tint = controlIconTint,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BreezeInterludeDots(
    visible: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val isBatterySaver = BreezeTheme.batterySaver
    val phaseState = if (!visible || isBatterySaver) {
        null
    } else {
        rememberInfiniteTransition(label = "breeze_interlude_dots").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "dots_phase"
        )
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0..2) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        if (isBatterySaver || phaseState == null) {
                            alpha = 0.55f
                        } else {
                            val wave = ((sin(phaseState.value.toDouble() - i * 0.85) + 1.0) * 0.5).toFloat()
                            val dotScale = 0.82f + 0.28f * wave
                            scaleX = dotScale
                            scaleY = dotScale
                            alpha = 0.28f + 0.65f * wave
                        }
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

private suspend fun LazyListState.breezeSmoothScrollTo(
    targetIdx: Int,
    focalOffsetPx: Int
) {
    val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
    if (visibleItem != null) {
        val targetViewportTop = -focalOffsetPx
        val deltaPx = (visibleItem.offset - targetViewportTop).toFloat()
        if (abs(deltaPx) > 1.5f) {
            animateScrollBy(
                value = deltaPx,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = 210f
                )
            )
        }
    } else {
        animateScrollToItem(
            index = targetIdx.coerceAtLeast(0),
            scrollOffset = focalOffsetPx
        )
    }
}

@Composable
private fun BreezeLyricRow(
    line: LyricLine,
    index: Int,
    activeIndex: Int,
    isCurrent: Boolean,
    isSynced: Boolean,
    userScrolledAway: Boolean,
    visible: Boolean,
    targetAlpha: Float,
    livePosProvider: () -> Long,
    primaryTextColor: Color,
    subTextColor: Color,
    accentColor: Color,
    isDark: Boolean,
    showTranslation: Boolean,
    onTap: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val density = LocalDensity.current
    val animatedAlphaState = animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "breeze_lyric_alpha"
    )
    val animatedScaleState = animateFloatAsState(
        targetValue = when {
            !isSynced || isCurrent -> 1.0f
            abs(index - activeIndex) == 1 -> 0.95f
            else -> 0.92f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 290f),
        label = "breeze_lyric_scale"
    )

    val initialOffsetPx = remember(density) { with(density) { 18.dp.toPx() } }
    val waveVelocityPx = remember(density) { with(density) { 95.dp.toPx() } }
    val bounceOffsetY = remember { Animatable(initialOffsetPx) }
    var hasEntered by remember { mutableStateOf(false) }

    LaunchedEffect(activeIndex, isSynced, userScrolledAway, visible) {
        if (!visible) {
            hasEntered = false
            bounceOffsetY.snapTo(initialOffsetPx)
            return@LaunchedEffect
        }
        val signedDist = if (activeIndex >= 0) index - activeIndex else index.coerceIn(0, 6)
        if (!hasEntered) {
            hasEntered = true
            if (!isSynced || userScrolledAway || activeIndex < 0) {
                bounceOffsetY.snapTo(0f)
                return@LaunchedEffect
            }
            val staggerIndex = signedDist.coerceIn(0, 6)
            if (staggerIndex > 0) delay(staggerIndex * 24L)
            bounceOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.74f,
                    stiffness = 280f
                )
            )
            return@LaunchedEffect
        }
        if (!isSynced || userScrolledAway || activeIndex < 0) {
            if (bounceOffsetY.value != 0f) {
                bounceOffsetY.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 380f))
            }
            return@LaunchedEffect
        }
        if (signedDist == 0) {
            if (bounceOffsetY.value != 0f) {
                bounceOffsetY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 320f))
            }
        } else if (signedDist in 1..4) {
            delay(signedDist * 24L)
            bounceOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = 250f
                ),
                initialVelocity = waveVelocityPx + signedDist * 22f
            )
        }
    }

    val devanagari = remember(line.text) { line.text.any { it in '\u0900'..'\u097f' } }
    val baseStyle = remember(line.text) {
        when {
            devanagari -> LyricLineBaseStyle.copy(lineHeight = 44.sp, letterSpacing = 0.sp)
            line.text.needsJoinedLyricShaping() -> LyricLineBaseStyle.copy(letterSpacing = 0.sp)
            else -> LyricLineBaseStyle
        }
    }
    val currentNoWordStyle = remember(primaryTextColor, accentColor, isDark, baseStyle) {
        val haloColor = if (isDark) lerp(accentColor, Color.White, 0.28f) else accentColor
        baseStyle.copy(
            color = primaryTextColor,
            shadow = Shadow(
                color = haloColor.copy(alpha = if (isDark) 0.42f else 0.22f),
                blurRadius = if (isDark) 16f else 12f
            )
        )
    }
    val inactiveStyle = remember(primaryTextColor, baseStyle) {
        baseStyle.copy(color = primaryTextColor)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = interaction, indication = null, onClick = onTap)
            .padding(vertical = if (devanagari) 17.dp else 13.dp)
            .graphicsLayer {
                alpha = if (isCurrent) 1f else animatedAlphaState.value
                val s = animatedScaleState.value
                scaleX = s
                scaleY = s
                translationY = bounceOffsetY.value
                transformOrigin = TransformOrigin(0f, 0f)
            }
    ) {
        if (isCurrent && isSynced) {
            val words = line.resolvedWords
            if (words.isEmpty()) {
                Text(
                    text = line.text,
                    style = currentNoWordStyle
                )
            } else {
                ActiveWordLyricText(
                    lineText = line.text,
                    baseStyle = baseStyle,
                    words = words,
                    livePosProvider = livePosProvider,
                    primaryTextColor = primaryTextColor,
                    accentColor = accentColor,
                    isDark = isDark
                )
            }
        } else {
            Text(
                text = line.text,
                style = inactiveStyle
            )
        }

        if (!line.romaji.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(if (devanagari) 10.dp else 5.dp))
            Text(
                text = line.romaji,
                color = subTextColor,
                style = LyricRomajiStyle
            )
        }

        if (showTranslation && !line.translation.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(if (devanagari) 10.dp else 4.dp))
            Text(
                text = line.translation,
                color = subTextColor.copy(alpha = 0.88f),
                style = LyricTranslationStyle
            )
        }
    }
}

@Composable
private fun ActiveWordLyricText(
    lineText: String,
    baseStyle: TextStyle,
    words: List<LyricWord>,
    livePosProvider: () -> Long,
    primaryTextColor: Color,
    accentColor: Color,
    isDark: Boolean
) {
    val previewAlpha = if (isDark) 0.34f else 0.42f
    val density = LocalDensity.current
    val halo = remember(accentColor, isDark, density) {
        val tint = if (isDark) lerp(accentColor, Color.White, 0.72f) else accentColor
        Shadow(tint.copy(alpha = if (isDark) 0.84f else 0.40f),
            blurRadius = with(density) { (if (isDark) 5.dp else 3.dp).toPx() })
    }
    val joined = remember(lineText) { lineText.needsJoinedLyricShaping() }
    val previewStyle = remember(primaryTextColor, previewAlpha, baseStyle) {
        baseStyle.copy(color = primaryTextColor.copy(alpha = previewAlpha), shadow = Shadow.None)
    }

    val animateWords = !BreezeTheme.batterySaver
    val wordSpans = remember(lineText, words) {
        resolveWordCharSpans(lineText, words)
    }
    var textLayout by remember(lineText) { mutableStateOf<TextLayoutResult?>(null) }

    // Clip the glyphs first. The glow must be applied outside BOTH the word and row clips.
    Box(Modifier.fillMaxWidth()) {
        val layoutForGlow = textLayout
        if (layoutForGlow != null && wordSpans.isNotEmpty()) {
            val hardwareBlur = android.os.Build.VERSION.SDK_INT >= 31
            val blur = if (hardwareBlur) Modifier.blur(
                if (isDark) 5.dp else 3.dp, BlurredEdgeTreatment.Unbounded
            ) else Modifier
            Spacer(Modifier.matchParentSize().then(blur).drawWithCache {
                val waves = buildWordWaves(layoutForGlow, lineText, wordSpans)
                val segments = if (joined) emptyList() else List(layoutForGlow.lineCount) { row ->
                    buildSweepSegments(layoutForGlow, row, wordSpans, lineText.length)
                }
                val lift = if (animateWords) 2.2.dp.toPx() else 0f
                val bleed = halo.blurRadius
                onDrawBehind {
                    val now = livePosProvider()
                    for (row in waves.indices) {
                        val top = if (row == 0) -bleed else layoutForGlow.getLineTop(row)
                        val bottom = if (row == waves.lastIndex) size.height + bleed else layoutForGlow.getLineBottom(row)
                        if (joined) {
                            val group = waves[row]
                            for (i in group.indices) {
                                val word = group[i]
                                val motion = word.lift(now)
                                if (motion <= 0f || now <= word.startMs) continue
                                val left = if (i == 0) -bleed else (group[i - 1].right + word.left) / 2
                                val right = if (i == group.lastIndex) size.width + bleed else (word.right + group[i + 1].left) / 2
                                val strength = motion * word.brightness(now)
                                translate(top = -lift * motion) {
                                    drawGlowMask(layoutForGlow, halo, strength, hardwareBlur) {
                                        clipRect(left, top, right, bottom) { it() }
                                    }
                                }
                            }
                        } else for (segment in segments[row]) {
                            if (segment.startMs >= now) break
                            val intensity = segment.glow(now)
                            if (intensity <= 0f) continue
                            val start = segment.startX
                            val edge = start + (segment.endX - start) * segment.progress(now)
                            if (start != edge) drawGlowMask(layoutForGlow, halo, intensity, hardwareBlur) {
                                drawWordWave(waves[row], now, lift, min(start, edge), top, max(start, edge), bottom, it)
                            }
                        }
                    }
                }
            })
        }
        Text(
            text = lineText,
            style = previewStyle,
            onTextLayout = { textLayout = it },
            modifier = Modifier.fillMaxWidth().drawWithCache {
                val layout = textLayout ?: return@drawWithCache onDrawWithContent { drawContent() }
                if (joined && wordSpans.isNotEmpty()) {
                    // Indic marks and conjuncts can extend outside their character boxes. Shape once,
                    // then fade the composited word so overlapping strokes cannot brighten twice.
                    val groups = buildWordWaves(layout, lineText, wordSpans)
                    val lift = if (animateWords) 2.2.dp.toPx() else 0f
                    val layer = androidx.compose.ui.graphics.Paint()
                    val bleed = halo.blurRadius
                    return@drawWithCache onDrawWithContent {
                        val now = livePosProvider()
                        for (row in groups.indices) {
                            val top = if (row == 0) -bleed else layout.getLineTop(row)
                            val bottom = if (row == groups.lastIndex) size.height + bleed else layout.getLineBottom(row)
                            val rowWords = groups[row]
                            if (rowWords.isEmpty()) {
                                clipRect(-bleed, top, size.width + bleed, bottom) {
                                    drawText(layout, color = previewStyle.color, shadow = Shadow.None)
                                }
                                continue
                            }
                            var left = -bleed
                            var i = 0
                            while (i < rowWords.size) {
                                val word = rowWords[i++]
                                // Batch resting words into a single draw on either side of the active one.
                                if (word.lift(now) == 0f) {
                                    while (i < rowWords.size && rowWords[i].lift(now) == 0f &&
                                        (now < word.startMs) == (now < rowWords[i].startMs)) i++
                                }
                                val next = rowWords.getOrNull(i)
                                val right = if (next == null) size.width + bleed else (rowWords[i - 1].right + next.left) * 0.5f
                                val motion = word.lift(now)
                                layer.alpha = previewAlpha + (1f - previewAlpha) * word.brightness(now)
                                translate(top = -lift * motion) {
                                  clipRect(left, top, right, bottom) {
                                    val canvas = drawContext.canvas
                                    val fadeWord = layer.alpha < 1f
                                    if (fadeWord) canvas.saveLayer(androidx.compose.ui.geometry.Rect(left, top, right, bottom), layer)
                                    try {
                                        drawText(layout, color = primaryTextColor, shadow = Shadow.None)
                                    } finally {
                                        if (fadeWord) canvas.restore()
                                    }
                                  }
                                }
                                left = right
                            }
                        }
                    }
                }
                val rows = List(layout.lineCount) { row ->
                    buildSweepSegments(layout, row, wordSpans, lineText.length)
                }
                val waves = if (animateWords) buildWordWaves(layout, lineText, wordSpans)
                    else List(layout.lineCount) { emptyList() }
                val liftPx = 2.2.dp.toPx()
                val fade = listOf(primaryTextColor, primaryTextColor.copy(alpha = 0f))
                val maxFeather = 9.dp.toPx()
                val bleed = halo.blurRadius
                onDrawWithContent {
                    val now = livePosProvider()
                    // Move the preview, bright fill and shadow together to avoid ghost lettering.
                    for (row in rows.indices) {
                        val top = if (row == 0) -bleed else layout.getLineTop(row)
                        val bottom = if (row == rows.lastIndex) size.height + bleed else layout.getLineBottom(row)
                        drawWordWave(waves[row], now, liftPx, -bleed, top, size.width + bleed, bottom) {
                            drawText(layout, color = previewStyle.color, shadow = Shadow.None)
                        }
                    }
                    for (row in rows.indices) {
                        val segments = rows[row]
                        val current = segments.firstOrNull { now < it.endMs }
                        if (segments.isEmpty() || now < segments.first().startMs) continue
                        val top = if (row == 0) -bleed else layout.getLineTop(row)
                        val bottom = if (row == rows.lastIndex) size.height + bleed else layout.getLineBottom(row)
                        if (current == null) {
                            drawWordWave(waves[row], now, liftPx, -bleed, top, size.width + bleed, bottom) {
                                drawText(layout, color = primaryTextColor, shadow = Shadow.None)
                            }
                            continue
                        }

                        val progress = current.progress(now)
                        val direction = if (current.endX < current.startX) -1f else 1f
                        val feather = min(maxFeather, abs(current.endX - current.startX) * 0.28f)
                        // Keep the soft edge inside the timed syllable, even during a vocal rest.
                        val edge = current.startX + (current.endX - current.startX) * progress
                        val radius = feather * min(1f, min(progress, 1f - progress) * 4f)
                        val left = if (direction < 0) edge - radius else -bleed
                        val right = if (direction > 0) edge + radius else size.width + bleed
                        if (right <= left) continue
                        val sweep = if (radius < 0.5f) null else Brush.linearGradient(
                            fade, Offset(edge - direction * radius, 0f), Offset(edge + direction * radius, 0f)
                        )
                        drawWordWave(waves[row], now, liftPx, left, top, right, bottom) {
                            if (sweep == null) drawText(layout, color = primaryTextColor, shadow = Shadow.None)
                            else drawText(layout, brush = sweep, alpha = 1f, shadow = Shadow.None)
                        }
                    }

                }
            }
        )
    }
}

// Android 12+ blurs a single transparent mask. Older devices use faint offset copies
// of the same shaped glyphs, never a shadow cropped at a rectangular boundary.
private inline fun DrawScope.drawGlowMask(
    layout: TextLayoutResult, halo: Shadow, intensity: Float, hardwareBlur: Boolean,
    mask: DrawScope.(DrawScope.() -> Unit) -> Unit
) {
    val tint = halo.color.copy(alpha = halo.color.alpha * intensity * if (hardwareBlur) 1f else 0.085f)
    val paintGlyphs: DrawScope.() -> Unit = { drawText(layout, color = tint, shadow = Shadow.None) }
    if (hardwareBlur) mask(paintGlyphs) else {
        val offset = halo.blurRadius * 0.32f
        translate(left = offset) { mask(paintGlyphs) }
        translate(left = -offset) { mask(paintGlyphs) }
        translate(top = offset) { mask(paintGlyphs) }
        translate(top = -offset) { mask(paintGlyphs) }
    }
}

internal data class WordWave(val left: Float, val right: Float, val startMs: Long, val endMs: Long) {
    fun brightness(now: Long): Float {
        val rise = ((now - startMs).toFloat() / (endMs - startMs).coerceIn(60L, 190L)).coerceIn(0f, 1f)
        return rise * rise * (3f - 2f * rise)
    }

    fun lift(now: Long): Float {
        val duration = (endMs - startMs).coerceAtLeast(1L)
        val rise = (duration * 0.55f).coerceIn(135f, 340f)
        val fall = (duration * 0.45f).coerceIn(120f, 300f)
        val up = (now - startMs) / rise
        val down = (endMs - now + 215f) / (fall + 215f)
        val phase = min(up, down).coerceIn(0f, 1f)
        return phase * phase * (3f - 2f * phase)
    }
}

// Providers can timestamp individual syllables. Move connected text as one shaped word.
private fun buildWordWaves(
    layout: TextLayoutResult, text: String, spans: List<WordCharSpan>
): List<List<WordWave>> {
    val rows = List(layout.lineCount) { mutableListOf<WordWave>() }
    var i = 0
    while (i < spans.size) {
        val first = spans[i++]
        var last = first
        while (i < spans.size && spans[i].start == last.end) last = spans[i++]
        for (row in layout.getLineForOffset(first.start)..layout.getLineForOffset(last.end - 1)) {
            val start = max(first.start, layout.getLineStart(row))
            val end = min(last.end, layout.getLineEnd(row, visibleEnd = true))
            if (start >= end) continue
            var left = Float.MAX_VALUE
            var right = -Float.MAX_VALUE
            for (index in start until end) {
                val box = layout.getBoundingBox(index)
                left = min(left, box.left)
                right = max(right, box.right)
            }
            // Put clip edges in the spaces so italic strokes travel with the word.
            if (start > 0 && text[start - 1].isWhitespace() && start > layout.getLineStart(row)) {
                val gap = layout.getBoundingBox(start - 1).center.x
                left = min(left, gap)
                right = max(right, gap)
            }
            if (end < layout.getLineEnd(row, visibleEnd = true) && text[end].isWhitespace()) {
                val gap = layout.getBoundingBox(end).center.x
                left = min(left, gap)
                right = max(right, gap)
            }
            rows[row].add(WordWave(left, right, first.word.startMs, last.word.endMs))
        }
    }
    rows.forEach { it.sortBy { wave -> wave.left } }
    return rows
}

private inline fun DrawScope.drawWordWave(
    waves: List<WordWave>, now: Long, lift: Float,
    left: Float, top: Float, right: Float, bottom: Float, paint: DrawScope.() -> Unit
) {
    var x = left
    for (i in waves.indices) {
        val wave = waves[i]
        if (wave.right <= x || wave.left >= right) continue
        val dy = -lift * wave.lift(now)
        if (dy == 0f) continue
        val start = max(x, wave.left)
        val end = min(right, wave.right)
        if (start >= end) continue
        if (x < start) clipRect(x, top, start, bottom) { paint() }
        clipRect(start, top, end, bottom) { translate(top = dy) { paint() } }
        x = end
    }
    if (x < right) clipRect(x, top, right, bottom) { paint() }
}

private data class WordCharSpan(val word: LyricWord, val start: Int, val end: Int)

private fun resolveWordCharSpans(lineText: String, words: List<LyricWord>): List<WordCharSpan> {
    val spans = ArrayList<WordCharSpan>(words.size)
    var cursor = 0
    for (word in words) {
        val token = word.text.trim()
        if (token.isEmpty()) continue
        val start = lineText.indexOf(token, startIndex = cursor)
        if (start < 0) continue
        cursor = start + token.length
        spans.add(WordCharSpan(word, start, cursor))
    }
    return spans
}

private data class SweepSegment(
    val startMs: Long, val endMs: Long,
    val startX: Float, val endX: Float,
    val word: LyricWord
) {
    fun progress(now: Long): Float =
        ((now - startMs).toFloat() / (endMs - startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)

    fun glow(now: Long): Float {
        val attack = min(85f, word.durationMs * 0.35f)
        val t = if (now < word.endMs) {
            ((now - word.startMs) / attack).coerceIn(0f, 1f)
        } else {
            (1f - (now - word.endMs) / 140f).coerceIn(0f, 1f)
        }
        return t * t * (3f - 2f * t)
    }
}

// Measure once per layout. A word wrapping onto another row shares a single clock and glow.
private fun buildSweepSegments(
    layout: TextLayoutResult, row: Int, spans: List<WordCharSpan>, length: Int
): List<SweepSegment> {
    val first = layout.getLineStart(row)
    val last = layout.getLineEnd(row, visibleEnd = true).coerceAtMost(length)
    if (last <= first) return emptyList()
    val rtl = layout.getParagraphDirection(first) == ResolvedTextDirection.Rtl
    return spans.mapNotNull { span ->
        val start = max(first, span.start)
        val end = min(last, span.end)
        if (start >= end) return@mapNotNull null
        val word = span.word
        fun timeAt(index: Int) =
            word.startMs + word.durationMs * (index - span.start) / (span.end - span.start)
        val a = layout.getBoundingBox(start)
        val b = layout.getBoundingBox(end - 1)
        SweepSegment(
            timeAt(start), timeAt(end),
            if (rtl) a.right else a.left, if (rtl) b.left else b.right, word
        )
    }
}

private fun formatLyricsClock(ms: Long): String {
    if (ms <= 0L) return "0:00"
    return formatLyricsClockSeconds(ms / 1000L)
}

private fun formatLyricsClockSeconds(totalSec: Long): String {
    if (totalSec <= 0L) return "0:00"
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${if (secs < 10) "0$secs" else secs}"
}

/**
 * Lightweight 3-orb ambient aurora synced directly to [PlayerBackdropClock.phaseState].
 * Runs purely inside Compose's draw phase (zero layout/recomposition overhead) so the Lyrics
 * canvas feels smoothly alive while keeping full-line lyrics glow crisp and readable.
 */
@Composable
private fun LyricsAmbientAurora(
    primaryGlow: Color,
    secondaryGlow: Color,
    tertiaryGlow: Color,
    isDark: Boolean,
    isAmoled: Boolean,
    sheetProgressProvider: () -> Float
) {
    val phaseState = PlayerBackdropClock.phaseState
    val primaryAlpha = when {
        isAmoled -> 0.22f
        isDark -> 0.30f
        else -> 0.22f
    }
    val secondaryAlpha = when {
        isAmoled -> 0.18f
        isDark -> 0.26f
        else -> 0.18f
    }
    val tertiaryAlpha = when {
        isAmoled -> 0.14f
        isDark -> 0.21f
        else -> 0.14f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = sheetProgressProvider()
                alpha = ((p - 0.12f) / 0.50f).coerceIn(0f, 1f)
            }
            .drawWithCache {
                val maxDim = size.maxDimension.coerceAtLeast(1f)
                val r1Base = maxDim * 0.58f
                val r2Base = maxDim * 0.54f
                val r3Base = maxDim * 0.50f
                val orb1Brush = Brush.radialGradient(
                    0.0f to primaryGlow.copy(alpha = primaryAlpha),
                    0.52f to primaryGlow.copy(alpha = primaryAlpha * 0.36f),
                    1.0f to Color.Transparent,
                    center = Offset.Zero,
                    radius = r1Base
                )
                val orb2Brush = Brush.radialGradient(
                    0.0f to secondaryGlow.copy(alpha = secondaryAlpha),
                    0.52f to secondaryGlow.copy(alpha = secondaryAlpha * 0.34f),
                    1.0f to Color.Transparent,
                    center = Offset.Zero,
                    radius = r2Base
                )
                val orb3Brush = Brush.radialGradient(
                    0.0f to tertiaryGlow.copy(alpha = tertiaryAlpha),
                    0.55f to tertiaryGlow.copy(alpha = tertiaryAlpha * 0.32f),
                    1.0f to Color.Transparent,
                    center = Offset.Zero,
                    radius = r3Base
                )
                onDrawBehind {
                    val t = phaseState.floatValue.toDouble()
                    val cos1 = cos(t).toFloat()
                    val sin1 = sin(t).toFloat()
                    val cos2 = cos(t * 2.0 + 0.85).toFloat()
                    val sin2 = sin(t * 2.0 + 0.85).toFloat()

                    val s1 = 1f + 0.085f * sin1
                    withTransform({
                        translate(size.width * (0.22f + 0.20f * cos1), size.height * (0.24f + 0.13f * sin2))
                        scale(s1, s1, Offset.Zero)
                    }) {
                        drawCircle(brush = orb1Brush, radius = r1Base, center = Offset.Zero)
                    }

                    val s2 = 1f + 0.09f * cos1
                    withTransform({
                        translate(size.width * (0.80f - 0.20f * sin1), size.height * (0.52f + 0.15f * cos2))
                        scale(s2, s2, Offset.Zero)
                    }) {
                        drawCircle(brush = orb2Brush, radius = r2Base, center = Offset.Zero)
                    }

                    val s3 = 1f + 0.09f * sin2
                    withTransform({
                        translate(size.width * (0.34f + 0.22f * sin2), size.height * (0.80f - 0.12f * cos1))
                        scale(s3, s3, Offset.Zero)
                    }) {
                        drawCircle(brush = orb3Brush, radius = r3Base, center = Offset.Zero)
                    }
                }
            }
    )
}
