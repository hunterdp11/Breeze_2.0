package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.glassAccentsEnabled
import com.dpx.breeze.ui.components.motionEnabled
import androidx.compose.animation.core.snap
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.ui.components.elasticClick
import com.dpx.breeze.R
import com.dpx.breeze.uiText
import com.dpx.breeze.ui.components.TrackHeart
import com.dpx.breeze.ui.components.featherCover
import com.dpx.breeze.ui.components.landscapeTabletCover
import com.dpx.breeze.ui.components.PlayerSidePane
import com.dpx.breeze.ui.components.playerCoverPane
import com.dpx.breeze.ui.components.BreezeGlassBackdropState
import com.dpx.breeze.ui.components.breezeGlassBackdropSource
import com.dpx.breeze.ui.components.MeteorTrail
import com.dpx.breeze.uiLabel

import com.dpx.breeze.audio.PlaybackVibe
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.dpx.breeze.ui.components.AlbumImage
import coil.imageLoader
import coil.request.ImageRequest
import com.dpx.breeze.data.DownloadStatus
import com.dpx.breeze.data.DownloadTaskState
import coil.request.SuccessResult
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.BreezeSwipeDownSheetHost
import com.dpx.breeze.ui.components.BreezePlayerIcons
import com.dpx.breeze.ui.components.controlGlass
import com.dpx.breeze.ui.components.BreezePlaybackGlyph
import com.dpx.breeze.ui.components.rememberMiniPlayerStyle
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.foundation.rememberScrollState
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class ArtworkPalette(
    val accent: Color,
    val secondaryAccent: Color,
    val topGlow: Color,
    val bottomGlow: Color,
    val tertiaryGlow: Color = topGlow,
    val quaternaryGlow: Color = bottomGlow,
    val backdropBase: Color = Color(0xFF10111A)
)

private val artworkPaletteCache = object : LinkedHashMap<String, ArtworkPalette>(80, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArtworkPalette>?): Boolean {
        return size > 80
    }
}

private val artworkBackdropCache = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
        return size > 32
    }
}

internal val FullPlayerTitleStyle = TextStyle(
    fontSize = 21.5.sp,
    lineHeight = 28.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.45).sp
)

internal val FullPlayerArtistStyle = TextStyle(
    fontSize = 15.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.Medium
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    mediaItem: MediaItem,
    cover: androidx.compose.ui.graphics.painter.Painter,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isLiked: Boolean,
    isShuffleEnabled: Boolean = false,
    repeatMode: Int = 0,
    isManuallyPaused: Boolean = !isPlaying,
    hasWordSync: Boolean = false,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    downloadTask: DownloadTaskState? = null,
    isEqualizerEnabled: Boolean = false,
    equalizerPreset: String = uiText(R.string.ui_flat),
    lyricsEnabled: Boolean = true,
    progressProvider: () -> Float,
    positionMsProvider: () -> Long,
    durationMs: Long,
    splitPlayer: Boolean = false,
    panelProgress: () -> Float = { 0f },
    sharedBackdrop: BreezeGlassBackdropState? = null,
    isBackdropActive: Boolean = true,
    backdropUncovered: () -> Boolean = { true },
    isSheetVisible: Boolean = true,
    sheetProgressProvider: () -> Float = { 1f },
    hideArtworkProvider: () -> Boolean = { false },
    hideTransportProvider: () -> Boolean = { false },
    hideMetadataProvider: () -> Boolean = { false },
    onArtworkRestRectChanged: (Rect) -> Unit = {},
    onTitleRestRectChanged: (Rect) -> Unit = {},
    onArtistRestRectChanged: (Rect) -> Unit = {},
    hideHeartProvider: () -> Boolean = { false },
    onHeartRestRectChanged: (Rect) -> Unit = {},
    onHeartTintChanged: (Color) -> Unit = {},
    onPrevRestRectChanged: (Rect) -> Unit = {},
    onPlayRestRectChanged: (Rect) -> Unit = {},
    onNextRestRectChanged: (Rect) -> Unit = {},
    onLyricsButtonRectChanged: (Rect) -> Unit = {},
    onQueueButtonRectChanged: (Rect) -> Unit = {},
    nextUpItem: MediaItem? = null,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    vibe: kotlinx.coroutines.flow.StateFlow<PlaybackVibe>,
    inLiveRoom: Boolean,
    onSelectVibe: (PlaybackVibe) -> Unit,
    sleepDeadline: kotlinx.coroutines.flow.StateFlow<Long>,
    momentMenu: @Composable (Color) -> Unit,
    setSleepTimer: (Int) -> Unit,
    onToggleDownload: () -> Unit = {},
    onOpenArtist: () -> Unit = {},
    onNotInterested: () -> Unit = {},
    onAddToPlaylist: () -> Unit,
    onSheetDragStart: () -> Unit = {},
    onSheetDragDelta: (deltaY: Float, containerHeightPx: Float) -> Unit = { _, _ -> },
    onSheetDragEnd: (velocityY: Float, containerHeightPx: Float) -> Unit = { _, _ -> },
    onSheetDragCancel: (containerHeightPx: Float) -> Unit = {},
    onClose: () -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val batterySaver = BreezeTheme.batterySaver
    val context = LocalContext.current

    // Adaptive artwork palette extracted asynchronously from album art (skipped completely in Battery Saver)
    val extractedPalette = rememberArtworkPalette(
        artUri = if (batterySaver) null else mediaItem.artUri,
        isDark = colors.isDark,
        fallbackPrimary = palette.primary,
        fallbackSecondary = palette.tertiary
    )

    val artAccent = if (batterySaver) {
        palette.primary
    } else if (!isSheetVisible) {
        extractedPalette.accent
    } else {
        animateColorAsState(
            targetValue = extractedPalette.accent,
            animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
            label = "player_art_accent"
        ).value
    }
    // Readable foreground accent for text/icons
    val artReadableAccent = remember(artAccent, colors.isDark) {
        ensureReadableAccent(artAccent, isDark = colors.isDark)
    }

    val heartTint = if (isLiked) artReadableAccent else colors.textPrimary.copy(alpha = 0.82f)
    SideEffect { onHeartTintChanged(heartTint) }

    var showOptionsSheet by remember { mutableStateOf(false) }
    var optionsBtnRect by remember { mutableStateOf<Rect?>(null) }
    var playerRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { playerRootCoords = it }
            .pointerInput(isSheetVisible, showOptionsSheet) {
                if (!isSheetVisible || showOptionsSheet) return@pointerInput
                val velocityTracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var dragStarted = false
                    val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                        if (over > 0f) {
                            change.consume()
                            dragStarted = true
                        }
                    }
                    if (drag != null && dragStarted) {
                        onSheetDragStart()
                        velocityTracker.addPosition(drag.uptimeMillis, drag.position)
                        val heightPx = size.height.toFloat().coerceAtLeast(1f)
                        val completed = verticalDrag(drag.id) { change ->
                            val dy = change.positionChange().y
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            if (dy != 0f) {
                                change.consume()
                                onSheetDragDelta(dy, heightPx)
                            }
                        }
                        if (completed) {
                            onSheetDragEnd(velocityTracker.calculateVelocity().y, heightPx)
                        } else {
                            onSheetDragCancel(heightPx)
                        }
                    }
                }
            }
    ) {
        PlayerArtworkLayers(
            extractedPalette = extractedPalette,
            artUri = mediaItem.artUri,
            isSheetVisible = isSheetVisible,
            animateBackdrop = isPlaying && isBackdropActive && (splitPlayer || !showOptionsSheet),
            sharedBackdrop = sharedBackdrop,
            sheetProgressProvider = sheetProgressProvider,
            backdropUncovered = backdropUncovered
        )
        val flatControls = !BreezeTheme.glassEnabled
        val controlsGlass = remember(flatControls, colors.isDark) {
            if (flatControls) null else Modifier.controlGlass(colors.isDark)
        }
        val chromeRevealModifier = Modifier.graphicsLayer {
            val p = sheetProgressProvider()
            if (p < 0.999f) {
                // Reveal fixed controls after the floating title and cover pass the seek bar.
                val fraction = ((p - 0.76f) / 0.22f).coerceIn(0f, 1f)
                val t = fraction * fraction * (3f - 2f * fraction)
                alpha = t
                translationY = (1f - t) * 18.dp.toPx()
            }
        }

        val bars = WindowInsets.statusBars.union(WindowInsets.navigationBars)
        val controlInsets = Modifier.windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 22.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(bars.only(WindowInsetsSides.Vertical)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Reserve equal gutters so changing a preset never moves the side buttons.
            val topChromeBg = if (colors.isDark) {
                Color.Black.copy(alpha = 0.34f)
            } else {
                Color.White.copy(alpha = 0.58f)
            }
            val topChromeBorder = if (colors.isDark) {
                Color.White.copy(alpha = 0.11f)
            } else {
                Color(0xFF09090B).copy(alpha = 0.10f)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(controlInsets)
                    .then(chromeRevealModifier)
                    .padding(top = 10.dp, bottom = 4.dp)
            ) {
                BreezeRoundedIconBtn(
                    size = 40.dp,
                    cornerRadius = 20.dp,
                    glass = controlsGlass,
                    bgColor = topChromeBg,
                    borderColor = topChromeBorder,
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = uiText(R.string.ui_collapse),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(25.dp)
                    )
                }

                val headerActions = if (splitPlayer) {
                    val menuAlpha = androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (showOptionsSheet) 0f else 1f,
                        animationSpec = androidx.compose.animation.core.tween(140),
                        label = "Player header actions"
                    )
                    Modifier.graphicsLayer {
                        val reveal = com.dpx.breeze.ui.components.sheetEase(panelProgress() / .38f)
                        alpha = (1f - reveal) * menuAlpha.value
                    }
                } else Modifier
                Box(Modifier.align(Alignment.Center).padding(horizontal = 48.dp).then(headerActions)) {
                    PlayerVibeControl(
                        vibe = vibe, select = onSelectVibe, paused = isManuallyPaused,
                        visible = isSheetVisible, inLiveRoom = inLiveRoom,
                        glass = controlsGlass, background = topChromeBg, border = topChromeBorder
                    )
                }

                BreezeRoundedIconBtn(
                    size = 40.dp,
                    cornerRadius = 20.dp,
                    glass = controlsGlass,
                    bgColor = topChromeBg,
                    borderColor = topChromeBorder,
                    onClick = onAddToPlaylist,
                    modifier = Modifier.align(Alignment.CenterEnd).then(headerActions)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = uiText(R.string.ui_add_to_playlist_alt_2),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Balanced centered main stage so controls sit comfortably elevated instead of pinned to the bottom
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val wide = maxWidth > maxHeight && maxWidth >= 540.dp
                val coverPane = playerCoverPane(maxWidth)
                val side = minOf(coverPane - 32.dp, maxHeight - 20.dp).coerceAtLeast(1.dp)
                val artHeight = if (wide) side else minOf(maxWidth, (maxHeight - 302.dp).coerceAtLeast(176.dp))
                val artwork: @Composable () -> Unit = {
                    val artShape = remember { RoundedCornerShape(24.dp) }
                    val soften = !batterySaver && !mediaItem.artUri.isNullOrBlank()
                    Box(
                        modifier = if (wide) Modifier.size(side) else Modifier.fillMaxWidth().height(artHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { artCoords ->
                                    val root = playerRootCoords
                                    if (root != null && root.isAttached && artCoords.isAttached) {
                                        val rect = root.localBoundingBoxOf(artCoords, clipBounds = false)
                                        if (!rect.isEmpty) {
                                            onArtworkRestRectChanged(rect)
                                        }
                                    }
                                }
                                .graphicsLayer {
                                    val hidden = hideArtworkProvider()
                                    alpha = if (hidden) 0f else 1f
                                    shape = artShape
                                    clip = true
                                }
                                .featherCover(soften, sides = landscapeTabletCover()),
                            shape = artShape,
                            color = if (mediaItem.artUri.isNullOrBlank()) colors.elevatedSurfaceBg else Color.Transparent,
                            border = if (batterySaver) BorderStroke(1.dp, colors.borderSubtle) else null
                        ) {
                            androidx.compose.foundation.Image(
                                painter = cover,
                                contentDescription = uiText(R.string.ui_album_art),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                }

                // Measure the actual square for the mini-player morph as well.
                if (wide) {
                    Box(
                        Modifier.align(Alignment.CenterStart).width(coverPane)
                            .windowInsetsPadding(bars.only(WindowInsetsSides.Start)),
                        contentAlignment = Alignment.Center
                    ) { artwork() }
                }
                Column(
                    modifier = if (wide) Modifier.align(Alignment.CenterEnd)
                        .width(maxWidth - coverPane).padding(bottom = 6.dp)
                        .then(if (splitPlayer) Modifier.graphicsLayer {
                            alpha = 1f - com.dpx.breeze.ui.components.sheetEase(panelProgress() / .38f)
                        } else Modifier)
                    else Modifier.fillMaxSize().padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (wide) Arrangement.spacedBy(16.dp) else Arrangement.SpaceEvenly
                ) {
                    if (!wide) artwork()
                    // Track info + Seekbar + Transport controls block
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(controlInsets)
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Track title + artist + favorite toggle tinted from album art
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer {
                                        alpha = if (hideMetadataProvider()) 0f else 1f
                                    }
                            ) {
                                key(mediaItem.id) {
                                    Text(
                                        text = mediaItem.title,
                                        color = colors.textPrimary,
                                        style = LocalTextStyle.current.merge(FullPlayerTitleStyle),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onGloballyPositioned { titleCoords ->
                                                val root = playerRootCoords
                                                if (root != null && root.isAttached && titleCoords.isAttached) {
                                                    val rect = root.localBoundingBoxOf(titleCoords, clipBounds = false)
                                                    if (!rect.isEmpty) {
                                                        onTitleRestRectChanged(rect)
                                                    }
                                                }
                                            }
                                            .basicMarquee(
                                                iterations = if (isSheetVisible && !hideMetadataProvider() && !batterySaver) Int.MAX_VALUE else 0,
                                                delayMillis = 1800,
                                                initialDelayMillis = 1100,
                                                spacing = MarqueeSpacing(44.dp),
                                                velocity = 36.dp
                                            )
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = mediaItem.artist,
                                    color = colors.textSecondary,
                                    style = LocalTextStyle.current.merge(FullPlayerArtistStyle),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { artistCoords ->
                                            val root = playerRootCoords
                                            if (root != null && root.isAttached && artistCoords.isAttached) {
                                                val rect = root.localBoundingBoxOf(artistCoords, clipBounds = false)
                                                if (!rect.isEmpty) {
                                                    onArtistRestRectChanged(rect)
                                                }
                                            }
                                        }
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .bouncyPress(onClick = onToggleLike),
                                contentAlignment = Alignment.Center
                            ) {
                                TrackHeart(mediaItem.id, isLiked,
                                    tint = heartTint,
                                    modifier = Modifier.size(23.dp)
                                        // Keep reveal translation out of the measured destination.
                                        .onGloballyPositioned { coords ->
                                            val root = playerRootCoords
                                            if (root != null && root.isAttached && coords.isAttached) {
                                                val rect = root.localBoundingBoxOf(coords, clipBounds = false)
                                                if (!rect.isEmpty) onHeartRestRectChanged(rect)
                                            }
                                        }
                                        .graphicsLayer {
                                            alpha = if (hideHeartProvider()) 0f
                                                else ((sheetProgressProvider() - 0.16f) / 0.36f).coerceIn(0f, 1f)
                                        }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Isolated Seekbar + Timestamps so ticks never recompose the full player
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(chromeRevealModifier)
                        ) {
                            PlayerProgressSection(
                                progressProvider = progressProvider,
                                positionMsProvider = positionMsProvider,
                                durationMs = durationMs,
                                activeStartColor = artAccent,
                                readableAccent = artReadableAccent,
                                inactiveTrackColor = colors.textPrimary.copy(alpha = 0.16f),
                                thumbColor = if (colors.isDark) Color.White else artReadableAccent,
                                idleTimeColor = colors.textTertiary,
                                onSeek = onSeek
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        val playTouch = remember { MutableInteractionSource() }
                        // Retain the five equal hit areas and the existing hero glyph bounds.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .then(chromeRevealModifier)
                                    .clip(CircleShape)
                                    .bouncyPress(onClick = onToggleShuffle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isShuffleEnabled) BreezePlayerIcons.ShuffleActive else BreezePlayerIcons.Shuffle,
                                    contentDescription = uiText(R.string.ui_shuffle),
                                    tint = if (isShuffleEnabled) artReadableAccent else colors.textPrimary.copy(alpha = if (colors.isDark) 0.48f else 0.62f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clip(CircleShape)
                                    .bouncyPress(onClick = onPrevious),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = BreezePlayerIcons.Previous,
                                    contentDescription = uiText(R.string.ui_previous),
                                    tint = colors.textPrimary,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .onGloballyPositioned { btnCoords ->
                                            val root = playerRootCoords
                                            if (root != null && root.isAttached && btnCoords.isAttached) {
                                                val rect = root.localBoundingBoxOf(btnCoords, clipBounds = false)
                                                if (!rect.isEmpty) onPrevRestRectChanged(rect)
                                            }
                                        }
                                        .graphicsLayer {
                                            alpha = if (hideTransportProvider()) 0f else 1f
                                        }
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                                    .clip(CircleShape)
                                    .bouncyPress(pressSource = playTouch, onClick = onPlayPause),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .onGloballyPositioned { btnCoords ->
                                            val root = playerRootCoords
                                            if (root != null && root.isAttached && btnCoords.isAttached) {
                                                val rect = root.localBoundingBoxOf(btnCoords, clipBounds = false)
                                                if (!rect.isEmpty) onPlayRestRectChanged(rect)
                                            }
                                        }
                                        .graphicsLayer {
                                            alpha = if (hideTransportProvider()) 0f else 1f
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isBuffering) {
                                        CircularProgressIndicator(
                                            color = artReadableAccent,
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    } else {
                                        BreezePlaybackGlyph(
                                            isPlaying, BreezePlayerIcons.Pause, colors.textPrimary,
                                            modifier = Modifier.size(52.dp)
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clip(CircleShape)
                                    .bouncyPress(onClick = onNext),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = BreezePlayerIcons.Next,
                                    contentDescription = uiText(R.string.ui_next_alt),
                                    tint = colors.textPrimary,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .onGloballyPositioned { btnCoords ->
                                            val root = playerRootCoords
                                            if (root != null && root.isAttached && btnCoords.isAttached) {
                                                val rect = root.localBoundingBoxOf(btnCoords, clipBounds = false)
                                                if (!rect.isEmpty) onNextRestRectChanged(rect)
                                            }
                                        }
                                        .graphicsLayer {
                                            alpha = if (hideTransportProvider()) 0f else 1f
                                        }
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .then(chromeRevealModifier)
                                    .clip(CircleShape)
                                    .bouncyPress(onClick = onCycleRepeat),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (repeatMode) {
                                        2 -> BreezePlayerIcons.RepeatOne
                                        1 -> BreezePlayerIcons.RepeatActive
                                        else -> BreezePlayerIcons.Repeat
                                    },
                                    contentDescription = uiText(R.string.ui_repeat),
                                    tint = if (repeatMode != 0) artReadableAccent else colors.textPrimary.copy(alpha = if (colors.isDark) 0.48f else 0.62f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    // The artwork underneath is already blurred. Share one optical
                    // profile for the bottom row without additional backdrop captures.
                    val pillBg = if (colors.isDark) {
                        Color.Black.copy(alpha = 0.34f)
                    } else {
                        Color.White.copy(alpha = 0.58f)
                    }
                    val pillBorder = if (colors.isDark) {
                        Color.White.copy(alpha = 0.11f)
                    } else {
                        Color(0xFF09090B).copy(alpha = 0.10f)
                    }

                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .then(controlInsets)
                            .then(chromeRevealModifier)
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val upNextSubtitle = if (nextUpItem != null) {
                            if (nextUpItem.artist.isNotBlank()) {
                                "${nextUpItem.title} · ${nextUpItem.artist}"
                            } else {
                                nextUpItem.title
                            }
                        } else {
                            uiText(R.string.ui_view_up_next_queue)
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .onGloballyPositioned { btnCoords ->
                                    if (sheetProgressProvider() >= 0.995f) {
                                        val root = playerRootCoords
                                        if (root != null && root.isAttached && btnCoords.isAttached) {
                                            val rect = root.localBoundingBoxOf(btnCoords, clipBounds = false)
                                            if (!rect.isEmpty) {
                                                onQueueButtonRectChanged(rect)
                                            }
                                        }
                                    }
                                }
                                .bouncyPress(onClick = onOpenQueue),
                            shape = CircleShape,
                            color = if (flatControls) pillBg else Color.Transparent,
                            border = if (flatControls) BorderStroke(0.85.dp, pillBorder) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(controlsGlass ?: Modifier)
                                    .padding(start = 9.dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            artAccent.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = BreezePlayerIcons.Queue,
                                        contentDescription = uiText(R.string.ui_up_next_queue),
                                        tint = artReadableAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically)
                                ) {
                                    Text(
                                        text = uiText(R.string.ui_up_next_alt),
                                        style = TextStyle(
                                            color = artReadableAccent,
                                            fontSize = 9.5.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.9.sp,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = upNextSubtitle,
                                        style = TextStyle(
                                            color = colors.textPrimary.copy(alpha = 0.88f),
                                            fontSize = 12.5.sp,
                                            lineHeight = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.textPrimary.copy(alpha = 0.45f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (lyricsEnabled && !batterySaver) {
                            BreezeRoundedIconBtn(
                                size = 50.dp,
                                cornerRadius = 25.dp,
                                glass = controlsGlass,
                                bgColor = pillBg,
                                borderColor = pillBorder,
                                onClick = onOpenLyrics,
                                modifier = Modifier.onGloballyPositioned { btnCoords ->
                                    if (sheetProgressProvider() >= 0.995f) {
                                        val root = playerRootCoords
                                        if (root != null && root.isAttached && btnCoords.isAttached) {
                                            val rect = root.localBoundingBoxOf(btnCoords, clipBounds = false)
                                            if (!rect.isEmpty) {
                                                onLyricsButtonRectChanged(rect)
                                            }
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = BreezePlayerIcons.Lyrics,
                                    contentDescription = if (hasWordSync) uiText(R.string.ui_word_synced_lyrics) else uiText(R.string.ui_lyrics),
                                    tint = colors.textPrimary.copy(alpha = 0.88f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        BreezeRoundedIconBtn(
                            size = 50.dp,
                            cornerRadius = 25.dp,
                            glass = controlsGlass,
                            bgColor = pillBg,
                            borderColor = pillBorder,
                            onClick = { showOptionsSheet = true },
                            modifier = Modifier.onGloballyPositioned { btnCoords ->
                                if (sheetProgressProvider() >= 0.995f) {
                                    val root = playerRootCoords
                                    if (root != null && root.isAttached && btnCoords.isAttached) {
                                        val rect = root.localBoundingBoxOf(btnCoords, clipBounds = false)
                                        if (!rect.isEmpty) {
                                            optionsBtnRect = rect
                                        }
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = uiText(R.string.ui_more_options_alt),
                                tint = colors.textPrimary.copy(alpha = 0.88f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Player actions stay mounted through the closing transition.
        val optionsBorderColor = colors.borderSubtle
        PlayerSidePane(splitPlayer, showOptionsSheet, onDismiss = { showOptionsSheet = false }) { offset ->
            BreezeSwipeDownSheetHost(
                visible = showOptionsSheet,
                onDismiss = { showOptionsSheet = false },
                playerMenu = true,
                preparePlayerMenu = downloadProgress == null &&
                    downloadTask?.status != DownloadStatus.QUEUED,
                playerVisible = isSheetVisible,
                morphOriginRect = optionsBtnRect?.translate(-offset),
                morphCornerRadius = 24.dp,
                morphBorderColor = optionsBorderColor
            ) { sheetGestureModifier, contentRevealModifier ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Surface(
                        modifier = sheetGestureModifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            ),
                        shape = RoundedCornerShape(24.dp),
                        color = colors.dialogBg,
                        border = BorderStroke(1.dp, optionsBorderColor)
                    ) {
                        Box(modifier = contentRevealModifier) {
                            PlayerOptionsSheetContent(
                                menuVisible = showOptionsSheet,
                                vibe = vibe,
                                inLiveRoom = inLiveRoom,
                                onSelectVibe = onSelectVibe,
                                sleepDeadline = sleepDeadline,
                                momentMenu = momentMenu,
                                setSleepTimer = setSleepTimer,
                                mediaItem = mediaItem,
                                artAccent = artReadableAccent,
                                isLiked = isLiked,
                                durationMs = durationMs,
                                isDownloaded = isDownloaded,
                                downloadProgress = downloadProgress,
                                downloadTask = downloadTask,
                                isEqualizerEnabled = isEqualizerEnabled,
                                equalizerPreset = equalizerPreset,
                                lyricsEnabled = lyricsEnabled && !batterySaver,
                                onToggleLike = onToggleLike,
                                onAddToPlaylist = {
                                    showOptionsSheet = false
                                    onAddToPlaylist()
                                },
                                onOpenQueue = {
                                    showOptionsSheet = false
                                    onOpenQueue()
                                },
                                onOpenLyrics = {
                                    showOptionsSheet = false
                                    onOpenLyrics()
                                },
                                onOpenEqualizer = {
                                    showOptionsSheet = false
                                    onOpenEqualizer()
                                },
                                onToggleDownload = {
                                    // Keep 3-dot studio sheet open so download progress updates live in place
                                    onToggleDownload()
                                },
                                onOpenArtist = {
                                    showOptionsSheet = false
                                    onOpenArtist()
                                },
                                onNotInterested = {
                                    showOptionsSheet = false
                                    onNotInterested()
                                },
                                onShare = {
                                    showOptionsSheet = false
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "${mediaItem.title} — ${mediaItem.artist}\nhttps://youtu.be/${mediaItem.id}"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, uiText(R.string.ui_share_track)))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// Keep the five animated background colors in their own restart scope. The controls
// and gesture handlers only need the separate foreground accent.
@Composable
private fun PlayerArtworkLayers(
    extractedPalette: ArtworkPalette,
    artUri: String?,
    isSheetVisible: Boolean,
    animateBackdrop: Boolean,
    sheetProgressProvider: () -> Float,
    sharedBackdrop: BreezeGlassBackdropState?,
    backdropUncovered: () -> Boolean
) {
    val colors = BreezeTheme.colors
    val batterySaver = BreezeTheme.batterySaver
    val backdropInteraction = remember { MutableInteractionSource() }
    val primaryGlow = if (batterySaver) {
        Color.Black
    } else if (!isSheetVisible) {
        extractedPalette.topGlow
    } else {
        animateColorAsState(
            targetValue = extractedPalette.topGlow,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            label = "player_primary_glow"
        ).value
    }
    val secondaryGlow = if (batterySaver) {
        Color.Black
    } else if (!isSheetVisible) {
        extractedPalette.bottomGlow
    } else {
        animateColorAsState(
            targetValue = extractedPalette.bottomGlow,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            label = "player_secondary_glow"
        ).value
    }
    val tertiaryGlow = if (batterySaver) {
        Color.Black
    } else if (!isSheetVisible) {
        extractedPalette.tertiaryGlow
    } else {
        animateColorAsState(
            targetValue = extractedPalette.tertiaryGlow,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            label = "player_tertiary_glow"
        ).value
    }
    val quaternaryGlow = if (batterySaver) {
        Color.Black
    } else if (!isSheetVisible) {
        extractedPalette.quaternaryGlow
    } else {
        animateColorAsState(
            targetValue = extractedPalette.quaternaryGlow,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            label = "player_quaternary_glow"
        ).value
    }
    val backdropBase = if (batterySaver) {
        colors.scaffoldBg
    } else if (!isSheetVisible) {
        extractedPalette.backdropBase
    } else {
        animateColorAsState(
            targetValue = extractedPalette.backdropBase,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            label = "player_backdrop_base"
        ).value
    }

    val miniStyle = rememberMiniPlayerStyle()

    val flatControls = !BreezeTheme.glassEnabled
    // Only the glass transition has a lens beneath the fill. Keep the flat
    // surface opaque while its color blends into the full player.
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val p = sheetProgressProvider().coerceIn(0f, 1f)
                if (p < 0.999f) {
                    val fillAlpha = if (flatControls || batterySaver) {
                        1f
                    } else {
                        val solidT = ((p - 0.05f) / 0.35f).coerceIn(0f, 1f)
                        solidT * solidT * (3f - 2f * solidT)
                    }
                    drawRect(lerp(miniStyle.surfaceColor, backdropBase, p).copy(alpha = fillAlpha))
                }
            }
    )

    if (batterySaver) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    onClick = {}
                )
        )
    } else {
        // Build the artwork layers with the prepared player. Crossing 4% during a
        // swipe should only start the clock, never compose the backdrop mid-frame.
        LaunchedEffect(Unit) {
            snapshotFlow { sheetProgressProvider() >= 0.04f }.collect { expanded ->
                if (expanded) PlayerBackdropClock.consumeFreshOpenOffset()
                else PlayerBackdropClock.markClosed()
            }
        }
        FluidPlayerBackdrop(
            primaryGlow = primaryGlow,
            secondaryGlow = secondaryGlow,
            tertiaryGlow = tertiaryGlow,
            quaternaryGlow = quaternaryGlow,
            backdropBase = backdropBase,
            scaffoldBg = colors.scaffoldBg,
            isDark = colors.isDark,
            isAmoled = colors.isAmoled,
            artUri = artUri,
            // Hold the current artwork angle while paused. The independent
            // track crossfade and all direct gestures remain active.
            isAnimating = animateBackdrop,
            clockVisible = { sheetProgressProvider() >= 0.04f && backdropUncovered() },
            modifier = Modifier
                .then(if (sharedBackdrop == null) Modifier else Modifier.breezeGlassBackdropSource(sharedBackdrop))
                .graphicsLayer {
                    val p = sheetProgressProvider()
                    alpha = if (p >= 0.78f) 1f else ((p - 0.06f) / 0.72f).coerceIn(0f, 1f)
                }
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    onClick = {}
                )
        )
    }
}

@Composable
private fun PlayerOptionsSheetContent(
    menuVisible: Boolean,
    vibe: kotlinx.coroutines.flow.StateFlow<PlaybackVibe>,
    inLiveRoom: Boolean,
    onSelectVibe: (PlaybackVibe) -> Unit,
    sleepDeadline: kotlinx.coroutines.flow.StateFlow<Long>,
    momentMenu: @Composable (Color) -> Unit,
    setSleepTimer: (Int) -> Unit,
    mediaItem: MediaItem,
    artAccent: Color,
    isLiked: Boolean,
    durationMs: Long,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    downloadTask: DownloadTaskState?,
    isEqualizerEnabled: Boolean,
    equalizerPreset: String,
    lyricsEnabled: Boolean,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleDownload: () -> Unit,
    onOpenArtist: () -> Unit,
    onNotInterested: () -> Unit,
    onShare: () -> Unit
) {
    val colors = BreezeTheme.colors
    val duration = remember(mediaItem.duration, durationMs) {
        com.dpx.breeze.ui.components.formatCompactDuration(
            mediaItem.duration?.takeIf { it > 0L } ?: durationMs
        )
    }
    Column(Modifier.fillMaxWidth().breezeVerticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp, 4.dp)
            .background(colors.textTertiary.copy(alpha = 0.42f), CircleShape))
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            AlbumImage(
                model = rememberBreezeImageRequest(mediaItem.artUri, 180),
                contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(60.dp).clip(RoundedCornerShape(15.dp))
                    .background(colors.elevatedSurfaceBg)
            )
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(mediaItem.title, color = colors.textPrimary, fontSize = 17.sp,
                    lineHeight = 21.sp, letterSpacing = (-0.35).sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(mediaItem.artist, Modifier.weight(1f, fill = false), color = colors.textSecondary,
                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (duration.isNotBlank()) Text("  \u00b7  $duration", color = colors.textSecondary,
                        fontSize = 12.sp, maxLines = 1)
                }
            }
            androidx.compose.material3.IconButton(onClick = onToggleLike) {
                TrackHeart(mediaItem.id, isLiked, tint = if (isLiked) Color(0xFFE44D68) else colors.textPrimary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OptionQuickTile(Icons.AutoMirrored.Rounded.PlaylistAdd, uiText(R.string.ui_playlist_alt), onAddToPlaylist, Modifier.weight(1f))
            OptionQuickTile(Icons.AutoMirrored.Rounded.QueueMusic, uiText(R.string.ui_up_next), onOpenQueue, Modifier.weight(1f))
            if (lyricsEnabled) OptionQuickTile(Icons.Rounded.Lyrics, uiText(R.string.ui_lyrics), onOpenLyrics, Modifier.weight(1f))
            OptionQuickTile(Icons.Rounded.Share, uiText(R.string.ui_share), onShare, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        val emerald = Color(0xFF10B981)
        val dangerRed = Color(0xFFEF4444)
        val dlStatus = downloadTask?.status
        val isQueued = dlStatus == DownloadStatus.QUEUED
        val isDownloading = dlStatus == DownloadStatus.DOWNLOADING ||
            (downloadTask == null && downloadProgress != null)
        val isFailed = dlStatus == DownloadStatus.FAILED
        val rawProgress = (downloadTask?.progress ?: downloadProgress ?: 0f).coerceIn(0f, 1f)
        val animatedDlProgress = animateFloatAsState(
            targetValue = rawProgress,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "player_menu_dl_progress"
        )
        val dlPercent = (rawProgress * 100f).toInt().coerceIn(0, 100)
        val sizeText = if (downloadTask != null && downloadTask.totalBytes > 0L) {
            "%.1f / %.1f MB".format(
                downloadTask.downloadedBytes / (1024.0 * 1024.0),
                downloadTask.totalBytes / (1024.0 * 1024.0)
            )
        } else if (downloadTask != null && downloadTask.downloadedBytes > 0L) {
            "%.1f MB".format(downloadTask.downloadedBytes / (1024.0 * 1024.0))
        } else {
            ""
        }

        OptionMenuRow(
            icon = Icons.Rounded.Tune,
            title = uiText(R.string.ui_equalizer),
            subtitle = uiText(R.string.ui_10_band_eq_bass_and_clarity),
            accent = artAccent,
            statusPill = if (isEqualizerEnabled) equalizerPreset.removePrefix("Breeze ") else null,
            isActive = isEqualizerEnabled,
            onClick = onOpenEqualizer
        )

        if (!inLiveRoom) VibeMenuRow(vibe, artAccent, onSelectVibe)
        momentMenu(artAccent)
        SleepTimerRow(menuVisible, sleepDeadline, artAccent, setSleepTimer)

        OptionMenuRow(
            icon = when {
                isDownloaded -> Icons.Rounded.DownloadDone
                isFailed -> Icons.Rounded.Refresh
                else -> Icons.Rounded.Download
            },
            title = when {
                isDownloaded -> uiText(R.string.ui_saved_offline_alt)
                isQueued -> uiText(R.string.ui_queued)
                isDownloading -> if (dlPercent > 0) uiText(R.string.ui_downloading) else uiText(R.string.ui_preparing_download)
                isFailed -> uiText(R.string.ui_download_failed)
                else -> uiText(R.string.ui_download)
            },
            subtitle = when {
                isDownloaded -> uiText(R.string.ui_available_offline_tap_to_remove)
                isQueued -> uiText(R.string.ui_waiting_in_download_queue_tap_to_cancel)
                isDownloading -> if (sizeText.isNotEmpty()) "$sizeText • Tap to cancel" else uiText(R.string.ui_saving_audio_to_device_tap_to_cancel)
                isFailed -> uiText(R.string.ui_tap_to_retry_download)
                else -> uiText(R.string.ui_save_for_instant_offline_playback)
            },
            accent = when {
                isDownloaded -> emerald
                isFailed -> dangerRed
                else -> artAccent
            },
            statusPill = when {
                isDownloaded -> uiText(R.string.ui_offline_alt)
                isQueued -> uiText(R.string.ui_queued_alt)
                isDownloading -> "$dlPercent%"
                isFailed -> uiText(R.string.ui_retry_alt)
                else -> null
            },
            isActive = isDownloaded || isQueued || isDownloading || isFailed,
            progress = if (isDownloading && dlPercent > 0) animatedDlProgress else null,
            pending = isQueued || (isDownloading && dlPercent == 0),
            onClick = onToggleDownload
        )

        OptionMenuRow(
            icon = Icons.Rounded.Person,
            title = uiText(R.string.ui_view_artist),
            subtitle = mediaItem.artist.ifBlank { uiText(R.string.ui_explore_artist_tracks) },
            accent = artAccent,
            statusPill = null,
            isActive = false,
            onClick = onOpenArtist
        )

        HorizontalDivider(Modifier.padding(vertical = 5.dp), color = colors.divider)
        OptionMenuRow(
            icon = Icons.Rounded.VisibilityOff,
            title = uiText(R.string.ui_not_interested),
            subtitle = uiText(R.string.ui_hide_from_home_and_skip_this_track),
            accent = dangerRed,
            statusPill = null,
            isActive = false,
            isDanger = true,
            onClick = onNotInterested
        )
    }
}

@Composable
private fun PlayerVibeControl(
    vibe: kotlinx.coroutines.flow.StateFlow<PlaybackVibe>,
    select: (PlaybackVibe) -> Unit,
    paused: Boolean,
    visible: Boolean,
    inLiveRoom: Boolean,
    glass: Modifier?,
    background: Color,
    border: Color
) {
    val ink = BreezeTheme.colors.textPrimary
    val status = uiText(if (paused) R.string.ui_paused else R.string.ui_now_playing)
    val current by vibe.collectAsState()
    if (inLiveRoom) {
        Surface(shape = CircleShape, color = if (glass == null) background else Color.Transparent,
            border = if (glass == null) BorderStroke(0.85.dp, border) else null) {
            Text(if (current == PlaybackVibe.ORIGINAL || paused) status else uiLabel(current.title),
                color = ink, fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
                letterSpacing = .5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.then(glass ?: Modifier).padding(horizontal = 12.dp, vertical = 6.dp))
        }
        return
    }
    val change by rememberUpdatedState(select)
    val haptics = LocalHapticFeedback.current
    var open by remember(visible) { mutableStateOf(false) }
    val accent = BreezeTheme.accentText
    val label = uiText(R.string.ui_vibes)
    val description = label + ", " + uiLabel(current.title)
    val active = current != PlaybackVibe.ORIGINAL
    val saver = BreezeTheme.batterySaver
    Surface(
        modifier = Modifier.widthIn(max = 136.dp).fillMaxWidth().height(48.dp)
            .semantics { stateDescription = description }
            .pointerInput(vibe, visible, haptics) {
                if (!visible) return@pointerInput
                val threshold = 24.dp.toPx()
                var travel = 0f
                detectHorizontalDragGestures(
                    onDragStart = { travel = 0f },
                    onHorizontalDrag = { _, delta -> travel += delta },
                    onDragEnd = {
                        if (abs(travel) >= threshold) {
                            change(vibe.value.adjacent(forward = travel < 0f))
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                )
            }
            .bouncyPress(pressedScale = .96f) { if (visible) open = true }
            .padding(vertical = 9.dp),
        shape = CircleShape,
        color = if (glass == null) background else Color.Transparent,
        border = when {
            active -> BorderStroke(1.dp, accent.copy(alpha = .55f))
            glass == null -> BorderStroke(.85.dp, border)
            else -> null
        }
    ) {
        Box(Modifier.fillMaxSize().then(glass ?: Modifier), contentAlignment = Alignment.Center) {
            androidx.compose.animation.Crossfade(
                targetState = current, animationSpec = tween(if (saver) 0 else 150), label = "quickVibe"
            ) { mode ->
                val original = mode == PlaybackVibe.ORIGINAL
                Row(Modifier.fillMaxSize().padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Text(if (original) status else uiLabel(mode.title),
                        Modifier.weight(1f, fill = false), color = ink, fontSize = 11.sp, lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = ink.copy(alpha = .68f),
                        modifier = Modifier.size(14.dp))
                }
            }
        }
    }
    if (open && visible) {
        VibePicker(current, { mode ->
            if (mode != current) change(mode)
            open = false
        }, onClose = { open = false }, quick = true)
    }
}

internal val PlaybackVibe.title: String get() = when (this) {
    PlaybackVibe.ORIGINAL -> "Original"
    PlaybackVibe.SLOWED -> "Slowed + Reverb"
    PlaybackVibe.NIGHTCORE -> "Nightcore"
    PlaybackVibe.LOFI -> "Lo-fi"
}

private val PlaybackVibe.detail: String get() = when (this) {
    PlaybackVibe.ORIGINAL -> "Natural speed and pitch"
    PlaybackVibe.SLOWED -> "Deep vocals, spacious echo"
    PlaybackVibe.NIGHTCORE -> "Fast beats, higher pitch"
    PlaybackVibe.LOFI -> "Soft vocals, slightly slower"
}

@Composable
private fun VibeMenuRow(
    vibe: kotlinx.coroutines.flow.StateFlow<PlaybackVibe>,
    accent: Color,
    select: (PlaybackVibe) -> Unit
) {
    val current by vibe.collectAsState()
    var open by remember { mutableStateOf(false) }
    val active = current != PlaybackVibe.ORIGINAL
    OptionMenuRow(
        icon = Icons.Rounded.GraphicEq, title = uiText(R.string.ui_vibes),
        subtitle = if (active) uiLabel(current.title) else uiText(R.string.ui_slowed_reverb_nightcore_and_lo_fi),
        accent = accent, isActive = active, onClick = { open = true }
    )
    if (open) VibePicker(current, select, onClose = { open = false })
}

@Composable
internal fun VibePicker(current: PlaybackVibe, select: (PlaybackVibe) -> Unit, onClose: () -> Unit, quick: Boolean = false) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 424.dp).fillMaxWidth(),
            shape = RoundedCornerShape(34.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.borderSubtle)
        ) {
            Column(
                Modifier.background(remember(accent) {
                    Brush.verticalGradient(0f to accent.copy(alpha = .10f), .42f to accent.copy(alpha = 0f))
                }).breezeVerticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(uiText(R.string.ui_vibes), modifier = Modifier.weight(1f), color = colors.textPrimary,
                        fontSize = 28.sp, letterSpacing = (-0.8).sp, fontWeight = FontWeight.Bold)
                    VibeWave(current, accent)
                }
                Text(uiText(if (quick) R.string.vibe_swipe_hint else R.string.ui_tap_to_preview_your_choice_stays_on_for_the_next_track),
                    color = colors.textSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 18.dp))
                VibeChoices(current, accent, select)
                if (!quick) Spacer(Modifier.height(18.dp))
                if (!quick) Button(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.textPrimary, contentColor = colors.dialogBg
                    )
                ) {
                    Text(uiText(R.string.ui_done), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// Draw the selected preset's signature only when the mode changes.
@Composable
private fun VibeWave(mode: PlaybackVibe, accent: Color) {
    val heights = remember(mode) {
        when (mode) {
            PlaybackVibe.ORIGINAL -> intArrayOf(2, 4, 7, 4, 9, 14, 9, 5, 8, 11, 6, 3, 5, 3, 2)
            PlaybackVibe.SLOWED -> intArrayOf(2, 5, 10, 14, 12, 7, 3, 5, 8, 9, 7, 4, 3, 2, 1)
            PlaybackVibe.NIGHTCORE -> intArrayOf(3, 8, 4, 12, 6, 14, 5, 9, 4, 13, 5, 10, 4, 7, 2)
            PlaybackVibe.LOFI -> intArrayOf(2, 3, 5, 7, 6, 4, 5, 8, 9, 6, 4, 5, 4, 3, 2)
        }
    }
    Canvas(Modifier.size(76.dp, 30.dp)) {
        val step = size.width / heights.size
        heights.forEachIndexed { index, height ->
            val x = (index + 0.5f) * step
            val half = height * size.height / 30f
            drawLine(accent.copy(alpha = 0.38f + height * 0.044f),
                Offset(x, center.y - half), Offset(x, center.y + half), step * 0.58f, StrokeCap.Round)
        }
    }
}

@Composable
private fun VibeChoices(current: PlaybackVibe, accent: Color, select: (PlaybackVibe) -> Unit) {
    val glass = glassAccentsEnabled()
    val rows = remember { Array(PlaybackVibe.entries.size) { mutableStateOf(Offset.Zero) } }
    val index = animateFloatAsState(current.ordinal.toFloat(),
        if (glass && motionEnabled()) spring(.88f, 460f) else snap(), label = "vibeLens")
    val c = BreezeTheme.colors
    val lens = if (!glass) Modifier else Modifier.drawWithCache {
        val fill = Brush.horizontalGradient(listOf(accent.copy(if (c.isDark) .27f else .16f), accent.copy(.055f)))
        val rim = Brush.linearGradient(listOf(Color.White.copy(.7f), accent.copy(.55f), accent.copy(.2f)),
            end = Offset(size.width, 60.dp.toPx()))
        val shine = Brush.verticalGradient(listOf(Color.White.copy(if (c.isDark) .12f else .5f),
            Color.White.copy(0f)), endY = 32.dp.toPx())
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
        val radius = CornerRadius(21.dp.toPx())
        val idle = lerp(c.dialogBg, c.textPrimary, if (c.isDark) .065f else .04f)
        onDrawBehind {
            for (row in rows) {
                val bounds = row.value
                drawRoundRect(idle, Offset(0f, bounds.x), Size(size.width, bounds.y), radius)
            }
            val p = index.value.coerceIn(0f, rows.lastIndex.toFloat())
            val i = p.toInt()
            val a = rows[i].value
            val b = rows[minOf(i + 1, rows.lastIndex)].value
            val bounds = a + (b - a) * (p - i)
            translate(0f, bounds.x) {
                val area = Size(size.width, bounds.y)
                drawRoundRect(fill, size = area, cornerRadius = radius)
                drawRoundRect(shine, size = area, cornerRadius = radius)
                drawRoundRect(rim, size = area, cornerRadius = radius, style = stroke)
            }
        }
    }
    Column(Modifier.selectableGroup().then(lens), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (mode in PlaybackVibe.entries) {
            // Descriptions can wrap at larger font scales. Track actual top and height.
            val placement = if (!glass) Modifier else Modifier.onPlaced {
                rows[mode.ordinal].value = Offset(it.positionInParent().y, it.size.height.toFloat())
            }
            VibePill(mode, mode == current, accent, placement) { select(mode) }
        }
    }
}

@Composable
private fun VibePill(mode: PlaybackVibe, selected: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val c = BreezeTheme.colors
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(if (BreezeTheme.batterySaver) 0 else 180), label = "vibeSelection"
    )
    val icon = when (mode) {
        PlaybackVibe.ORIGINAL -> Icons.Rounded.Album
        PlaybackVibe.SLOWED -> Icons.Rounded.Bedtime
        PlaybackVibe.NIGHTCORE -> Icons.Rounded.Bolt
        PlaybackVibe.LOFI -> Icons.Rounded.Headphones
    }
    val idle = lerp(c.dialogBg, c.textPrimary, if (c.isDark) 0.065f else 0.04f)
    val shape = RoundedCornerShape(21.dp)
    val highlight = remember(accent, c.isDark) {
        Brush.horizontalGradient(listOf(accent.copy(alpha = if (c.isDark) .21f else .13f), accent.copy(alpha = .04f)))
    }
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 72.dp).clip(shape)
            .then(if (glassAccentsEnabled()) Modifier else Modifier
                .background(idle).background(highlight, alpha = progress)
                .border(1.dp, lerp(c.borderSubtle, accent.copy(alpha = 0.60f), progress), shape))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 12.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).background(lerp(c.dialogBg, accent, progress * 0.18f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = lerp(c.textPrimary, accent, progress), modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(uiLabel(mode.title), color = c.textPrimary, fontSize = 15.sp, lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold)
            Text(uiLabel(mode.detail), color = c.textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Box(Modifier.size(22.dp).background(accent.copy(alpha = progress), CircleShape)
            .border(1.dp, lerp(c.textSecondary.copy(alpha = .35f), accent, progress), CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, tint = c.dialogBg.copy(alpha = progress), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SleepTimerRow(
    visible: Boolean,
    deadline: kotlinx.coroutines.flow.StateFlow<Long>,
    accent: Color,
    setTimer: (Int) -> Unit
) {
    val end by deadline.collectAsState()
    var editing by remember(visible) { mutableStateOf(false) }
    val left by produceState(0L, visible, end) {
        if (!visible || end == 0L) {
            value = 0L
            return@produceState
        }
        do {
            value = (end - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            if (value <= 0L) break
            kotlinx.coroutines.delay(1000L)
        } while (true)
    }
    val remaining = (left + 999L) / 1000L
    val label = (remaining / 60).toString() + ":" + (remaining % 60).toString().padStart(2, '0')
    OptionMenuRow(
        icon = Icons.Rounded.Bedtime, title = uiText(R.string.ui_sleep_timer),
        subtitle = if (end > 0L) uiText(R.string.ui_pause_in_x1, label) else uiText(R.string.ui_pause_playback_after_a_set_time),
        accent = accent, isActive = end > 0L, onClick = { editing = true }
    )
    if (!editing) return
    val c = BreezeTheme.colors
    var minutes by remember { mutableIntStateOf(if (left > 0L) ((left + 59999L) / 60000L).toInt() else 30) }
    AlertDialog(
        onDismissRequest = { editing = false },
        containerColor = c.dialogBg,
        title = { Text(uiText(R.string.ui_sleep_timer), color = c.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.breezeVerticalScroll(rememberScrollState())) {
                Text(if (end > 0L) uiText(R.string.ui_x1_remaining, label) else uiText(R.string.ui_choose_when_to_pause_playback),
                    color = c.textSecondary, fontSize = 14.sp)
                Text(if (minutes == 1) uiText(R.string.ui_1_minute) else uiText(R.string.ui_x1_minutes, minutes),
                    Modifier.padding(top = 16.dp), color = c.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Slider(value = minutes.toFloat(), onValueChange = { minutes = it.roundToInt() },
                    valueRange = 1f..120f, colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in listOf(10, 15, 30, 60)) {
                        Surface(onClick = { minutes = n }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                            color = if (minutes == n) c.textPrimary else c.elevatedSurfaceBg) {
                            Box(Modifier.heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                                Text(n.toString(), color = if (minutes == n) c.scaffoldBg else c.textPrimary,
                                    fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (end > 0L) setTimer(0)
                editing = false
            }) { Text(if (end > 0L) uiText(R.string.ui_stop_timer) else uiText(R.string.ui_cancel), color = c.textSecondary) }
        },
        confirmButton = {
            TextButton(onClick = { setTimer(minutes); editing = false }) {
                Text(if (end > 0L) uiText(R.string.ui_update) else uiText(R.string.ui_start_timer), color = BreezeTheme.accentText)
            }
        }
    )
}

@Composable
private fun OptionQuickTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    val colors = BreezeTheme.colors
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(colors.elevatedSurfaceBg)
        .clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
        Text(label, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun OptionMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    statusPill: String? = null,
    isActive: Boolean,
    isDanger: Boolean = false,
    progress: State<Float>? = null,
    pending: Boolean = false,
    onClick: () -> Unit
) {
    val c = BreezeTheme.colors
    val ink = if (isDanger) accent else c.textPrimary
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (isDanger) ink else if (isActive) c.textPrimary else c.textSecondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = c.textSecondary, fontSize = 12.sp,
                    lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            if (statusPill != null) {
                Text(statusPill, color = if (isDanger) ink else c.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 100.dp).background(c.elevatedSurfaceBg, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        if (pending || progress != null) {
            val line = Modifier.fillMaxWidth().padding(start = 39.dp, top = 8.dp).height(3.dp).clip(CircleShape)
            val track = accent.copy(alpha = 0.13f)
            if (progress == null) LinearProgressIndicator(modifier = line, color = accent, trackColor = track)
            else LinearProgressIndicator(progress = { progress.value.coerceIn(0f, 1f) },
                modifier = line, color = accent, trackColor = track)
        }
    }
}

@Composable
private fun BreezeRoundedIconBtn(
    size: Dp,
    cornerRadius: Dp,
    bgColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glass: Modifier? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .size(size)
            .bouncyPress(onClick = onClick),
        shape = RoundedCornerShape(cornerRadius),
        color = if (glass == null) bgColor else Color.Transparent,
        border = if (glass == null) BorderStroke(1.dp, borderColor) else null
    ) {
        Box(Modifier.fillMaxSize().then(glass ?: Modifier), contentAlignment = Alignment.Center, content = content)
    }
}

@Composable
private fun PlayerProgressSection(
    progressProvider: () -> Float,
    positionMsProvider: () -> Long,
    durationMs: Long,
    activeStartColor: Color,
    readableAccent: Color,
    inactiveTrackColor: Color,
    thumbColor: Color,
    idleTimeColor: Color,
    onSeek: (Float) -> Unit
) {
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    val displayedSec by remember(durationMs, positionMsProvider) {
        derivedStateOf {
            val s = scrubFraction
            if (s != null && durationMs > 0L) {
                (durationMs * s.coerceIn(0f, 1f)).toLong() / 1000L
            } else {
                positionMsProvider() / 1000L
            }
        }
    }
    val formattedDuration = remember(durationMs) { formatTime(durationMs) }

    Column(modifier = Modifier.fillMaxWidth()) {
        BreezeFluidSeekBar(
            fractionProvider = { (scrubFraction ?: progressProvider()).coerceIn(0f, 1f) },
            durationMs = durationMs,
            activeStartColor = activeStartColor,
            inactiveTrackColor = inactiveTrackColor,
            thumbColor = thumbColor,
            showLens = BreezeTheme.glassEnabled,
            onScrubChanged = { scrubFraction = it },
            onSeekCommitted = { targetFraction ->
                scrubFraction = null
                onSeek(targetFraction)
            }
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatTimeSeconds(displayedSec),
                color = if (scrubFraction != null) readableAccent else idleTimeColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = formattedDuration,
                color = idleTimeColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun Modifier.centeredSquare(motion: BackdropMotion): Modifier = layout { measurable, constraints ->
    val side = motion.sidePx(constraints.maxWidth, constraints.maxHeight)
    val placeable = measurable.measure(Constraints.fixed(side, side))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(
            x = (constraints.maxWidth - side) / 2,
            y = (constraints.maxHeight - side) / 2
        )
    }
}

internal object PlayerBackdropClock {
    private const val BREEZE_AUTHORSHIP = "Breeze Player Backdrop / DpX9"

    private val rng = kotlin.random.Random(System.nanoTime())
    private val twoPi = (2.0 * PI).toFloat()
    private const val BACKDROP_FRAME_INTERVAL_NS = 24_000_000L // ~41fps cap: zero perceptual loss on soft blur, ~65% less GPU/Choreographer load on 120Hz

    var phase: Float = rng.nextFloat() * twoPi
        private set
    var rot1: Float = rng.nextFloat() * 360f
        private set
    var rot2: Float = rng.nextFloat() * 360f
        private set

    // Shared reactive states keep Player, Queue, and Lyrics locked frame-for-frame with zero restart/jump
    val phaseState = mutableFloatStateOf(phase)
    val rot1State = mutableFloatStateOf(rot1)
    val rot2State = mutableFloatStateOf(rot2)

    private var armedForFreshOpen: Boolean = false
    private var lastFrameNanos: Long = 0L
    private var lastCommitNanos: Long = 0L

    fun markClosed() {
        armedForFreshOpen = true
        lastFrameNanos = 0L
        lastCommitNanos = 0L
    }

    fun consumeFreshOpenOffset() {
        if (!armedForFreshOpen) return
        armedForFreshOpen = false
        // Irregular organic jump so every full-player open begins from an unrepeated angle
        rot1 = (rot1 + 115f + rng.nextFloat() * 145f) % 360f
        rot2 = (rot2 + 95f + rng.nextFloat() * 165f) % 360f
        phase = (phase + 1.4f + rng.nextFloat() * 3.4f) % twoPi
        phaseState.floatValue = phase
        rot1State.floatValue = rot1
        rot2State.floatValue = rot2
        lastFrameNanos = 0L
        lastCommitNanos = 0L
    }

    fun advanceIfDue(frameNanos: Long) {
        // Deduplicate multiple active overlays rendering on the same vsync frame (prevents 2x speed bursts)
        if (frameNanos == lastFrameNanos) return
        lastFrameNanos = frameNanos

        if (lastCommitNanos == 0L || (frameNanos - lastCommitNanos) > 250_000_000L) {
            lastCommitNanos = frameNanos
            return
        }
        val elapsedNs = frameNanos - lastCommitNanos
        if (elapsedNs < BACKDROP_FRAME_INTERVAL_NS) return

        val dtSec = (elapsedNs.coerceAtMost(55_000_000L)) / 1_000_000_000f
        lastCommitNanos = frameNanos

        phase = (phase + twoPi * (dtSec / 9.0f)) % twoPi
        rot1 = (rot1 + dtSec * 22.0f) % 360f
        rot2 = (rot2 - dtSec * 13.0f + 360f) % 360f

        phaseState.floatValue = phase
        rot1State.floatValue = rot1
        rot2State.floatValue = rot2
    }
}

@Composable
private fun BackdropClockDriver(enabled: Boolean, visible: () -> Boolean) {
    val currentVisibility by rememberUpdatedState(visible)
    val running by remember(enabled) { derivedStateOf { enabled && currentVisibility() } }
    LaunchedEffect(running) {
        if (running) while (true) {
            withFrameNanos { PlayerBackdropClock.advanceIfDue(it) }
        }
    }
}

@Composable
internal fun FluidPlayerBackdrop(
    primaryGlow: Color,
    secondaryGlow: Color,
    scaffoldBg: Color,
    isDark: Boolean,
    tertiaryGlow: Color = primaryGlow,
    quaternaryGlow: Color = secondaryGlow,
    backdropBase: Color = scaffoldBg,
    intensity: Float = 1f,
    isAmoled: Boolean = false,
    artUri: String? = null,
    isAnimating: Boolean = true,
    clockVisible: () -> Boolean = { true },
    modifier: Modifier = Modifier
) {
    if (BreezeTheme.batterySaver) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(if (isDark || isAmoled) Color.Black else scaffoldBg)
        )
        return
    }

    val currentArt = if (artUri != null) rememberArtworkBackdrop(artUri) else LocalPreviewArtwork.current
    var displayedArt by remember { mutableStateOf(currentArt) }
    var previousArt by remember { mutableStateOf<ImageBitmap?>(null) }
    val artCrossfade = remember { Animatable(1f) }

    LaunchedEffect(currentArt, artUri) {
        if (artUri.isNullOrBlank() && currentArt == null) {
            previousArt = null
            displayedArt = null
            artCrossfade.snapTo(1f)
        } else if (currentArt != null && currentArt !== displayedArt) {
            previousArt = displayedArt
            displayedArt = currentArt
            if (previousArt != null) {
                artCrossfade.snapTo(0f)
                artCrossfade.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 520,
                        easing = FastOutSlowInEasing
                    )
                )
                previousArt = null
            } else {
                artCrossfade.snapTo(1f)
            }
        }
    }

    // Shared deduplicated vsync clock at ~41fps so Player, Queue, and Lyrics stay 100% synced and light on GPU
    val phaseState = PlayerBackdropClock.phaseState
    val rot1State = PlayerBackdropClock.rot1State
    val rot2State = PlayerBackdropClock.rot2State
    BackdropClockDriver(isAnimating, clockVisible)

    val baseBg = remember(scaffoldBg, backdropBase, isDark, isAmoled, intensity) {
        when {
            isAmoled -> lerp(Color.Black, backdropBase, 0.32f * intensity)
            isDark -> lerp(Color(0xFF07080D), backdropBase, 0.42f * intensity)
            else -> lerp(Color.White, backdropBase, 0.28f * intensity)
        }
    }

    val vignetteBrush = remember(isDark, isAmoled, scaffoldBg) {
        when {
            isAmoled -> Brush.verticalGradient(
                0.0f to Color.Black.copy(alpha = 0.24f),
                0.28f to Color.Black.copy(alpha = 0.08f),
                0.64f to Color.Black.copy(alpha = 0.22f),
                1.0f to Color.Black.copy(alpha = 0.52f)
            )
            isDark -> Brush.verticalGradient(
                0.0f to Color.Black.copy(alpha = 0.28f),
                0.28f to Color.Black.copy(alpha = 0.10f),
                0.62f to Color.Black.copy(alpha = 0.22f),
                1.0f to Color.Black.copy(alpha = 0.48f)
            )
            else -> Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.56f),
                0.30f to Color.White.copy(alpha = 0.34f),
                0.68f to Color.White.copy(alpha = 0.42f),
                1.0f to Color.White.copy(alpha = 0.64f)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(baseBg)
            .drawWithContent {
                drawContent()
                drawRect(brush = vignetteBrush)
            }
    ) {
        // Fallback accent orbs (only when no blurred album bitmap is ready yet)
        if (displayedArt == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val topWashBrush = Brush.verticalGradient(
                            0.0f to primaryGlow.copy(alpha = (if (isDark) 0.42f else 0.24f) * intensity),
                            0.45f to tertiaryGlow.copy(alpha = (if (isDark) 0.22f else 0.12f) * intensity),
                            1.0f to Color.Transparent
                        )
                        val orb1Brush = Brush.radialGradient(
                            0.0f to primaryGlow.copy(alpha = (if (isDark) 0.58f else 0.34f) * intensity),
                            0.50f to primaryGlow.copy(alpha = (if (isDark) 0.22f else 0.12f) * intensity),
                            1.0f to Color.Transparent,
                            center = Offset.Zero,
                            radius = 1f
                        )
                        val orb2Brush = Brush.radialGradient(
                            0.0f to secondaryGlow.copy(alpha = (if (isDark) 0.50f else 0.30f) * intensity),
                            0.50f to secondaryGlow.copy(alpha = (if (isDark) 0.18f else 0.10f) * intensity),
                            1.0f to Color.Transparent,
                            center = Offset.Zero,
                            radius = 1f
                        )
                        val orb3Brush = Brush.radialGradient(
                            0.0f to tertiaryGlow.copy(alpha = (if (isDark) 0.42f else 0.26f) * intensity),
                            0.54f to tertiaryGlow.copy(alpha = (if (isDark) 0.14f else 0.08f) * intensity),
                            1.0f to Color.Transparent,
                            center = Offset.Zero,
                            radius = 1f
                        )
                        val orb4Brush = Brush.radialGradient(
                            0.0f to quaternaryGlow.copy(alpha = (if (isDark) 0.38f else 0.24f) * intensity),
                            0.54f to quaternaryGlow.copy(alpha = (if (isDark) 0.12f else 0.07f) * intensity),
                            1.0f to Color.Transparent,
                            center = Offset.Zero,
                            radius = 1f
                        )
                        onDrawBehind {
                            val p = phaseState.floatValue.toDouble()
                            val cos1 = cos(p).toFloat()
                            val sin1 = sin(p).toFloat()
                            val cos2 = cos(p * 2.0).toFloat()
                            val sin2 = sin(p * 2.0).toFloat()
                            val maxDim = size.maxDimension.coerceAtLeast(1f)

                            drawRect(brush = topWashBrush)

                            val r1 = maxDim * (0.76f + 0.06f * sin1)
                            withTransform({
                                translate(size.width * (0.24f + 0.18f * cos1), size.height * (0.22f + 0.12f * sin2))
                                scale(r1, r1, Offset.Zero)
                            }) { drawCircle(brush = orb1Brush, radius = 1f, center = Offset.Zero) }

                            val r2 = maxDim * (0.70f + 0.06f * cos1)
                            withTransform({
                                translate(size.width * (0.78f - 0.18f * sin1), size.height * (0.28f + 0.13f * cos2))
                                scale(r2, r2, Offset.Zero)
                            }) { drawCircle(brush = orb2Brush, radius = 1f, center = Offset.Zero) }

                            val r3 = maxDim * (0.70f + 0.05f * sin2)
                            withTransform({
                                translate(size.width * (0.26f + 0.20f * sin2), size.height * (0.60f + 0.12f * cos1))
                                scale(r3, r3, Offset.Zero)
                            }) { drawCircle(brush = orb3Brush, radius = 1f, center = Offset.Zero) }

                            val r4 = maxDim * (0.64f + 0.05f * cos2)
                            withTransform({
                                translate(size.width * (0.74f - 0.18f * cos2), size.height * (0.56f + 0.14f * sin1))
                                scale(r4, r4, Offset.Zero)
                            }) { drawCircle(brush = orb4Brush, radius = 1f, center = Offset.Zero) }
                        }
                    }
            )
        }

        previousArt?.let { prev ->
            FluidArtRotatingPair(
                bitmap = prev,
                rot1State = rot1State,
                rot2State = rot2State,
                phaseState = phaseState,
                isDark = isDark,
                intensity = intensity,
                singleLayerOnly = true,
                fadeAlphaProvider = { 1f - artCrossfade.value }
            )
        }

        displayedArt?.let { cur ->
            FluidArtRotatingPair(
                bitmap = cur,
                rot1State = rot1State,
                rot2State = rot2State,
                phaseState = phaseState,
                isDark = isDark,
                intensity = intensity,
                singleLayerOnly = false,
                fadeAlphaProvider = { artCrossfade.value }
            )
        }
    }
}

@Composable
private fun FluidArtRotatingPair(
    bitmap: ImageBitmap,
    rot1State: FloatState,
    rot2State: FloatState,
    phaseState: FloatState,
    isDark: Boolean,
    intensity: Float,
    singleLayerOnly: Boolean = false,
    fadeAlphaProvider: () -> Float
) {
    val primaryAlpha = (if (isDark) 0.78f else 0.34f) * intensity
    val secondaryAlpha = (if (isDark) 0.18f else 0.12f) * intensity

    val primary = BackdropMotion.Primary
    val secondary = BackdropMotion.Secondary
    Box(
        modifier = Modifier
            .fillMaxSize()
            .centeredSquare(primary)
            .graphicsLayer {
                // One bitmap per layer. Fade the draw directly, without a screen-sized alpha buffer.
                compositingStrategy = CompositingStrategy.ModulateAlpha
                val p = phaseState.floatValue.toDouble()
                val s1 = 1f + primary.zoom * sin(p).toFloat()
                rotationZ = rot1State.floatValue
                translationX = size.width * primary.drift * cos(p).toFloat()
                translationY = size.height * primary.drift * sin(p * 2.0).toFloat()
                scaleX = s1
                scaleY = s1
                alpha = fadeAlphaProvider().coerceIn(0f, 1f)
            }
            .drawWithCache {
                val dst = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                onDrawBehind {
                    drawImage(
                        image = bitmap,
                        dstSize = dst,
                        alpha = primaryAlpha,
                        filterQuality = FilterQuality.Low
                    )
                }
            }
    )

    if (!singleLayerOnly) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .centeredSquare(secondary)
                .graphicsLayer {
                    // One bitmap per layer. Fade the draw directly, without a screen-sized alpha buffer.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    val p = phaseState.floatValue.toDouble()
                    val cos2 = cos(p * 2.0).toFloat()
                    val s2 = 1f + secondary.zoom * cos2
                    rotationZ = rot2State.floatValue
                    translationX = -size.width * secondary.drift * sin(p).toFloat()
                    translationY = -size.height * secondary.drift * cos2
                    scaleX = s2
                    scaleY = s2
                    alpha = fadeAlphaProvider().coerceIn(0f, 1f)
                }
                .drawWithCache {
                    val dst = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                    onDrawBehind {
                        drawImage(
                            image = bitmap,
                            dstSize = dst,
                            alpha = secondaryAlpha,
                            filterQuality = FilterQuality.Low
                        )
                    }
                }
        )
    }
}

@Composable
internal fun BreezeFluidSeekBar(
    fractionProvider: () -> Float,
    durationMs: Long,
    activeStartColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color = Color.White,
    onScrubChanged: (Float) -> Unit,
    onSeekCommitted: (Float) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showLens: Boolean = false,
    showMeteor: Boolean = false
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val trail = if (showMeteor && !BreezeTheme.batterySaver) {
        val density = LocalDensity.current
        val dark = BreezeTheme.colors.isDark
        remember(density, activeStartColor, dark) { MeteorTrail(density, activeStartColor, dark) }
    } else null

    // Keep the full touch target while giving the Lyrics trail room to fade.
    val idleTrackH = if (showMeteor) 4.5.dp else if (compact) 5.5.dp else 8.dp
    val scrubTrackH = if (showMeteor || compact) 11.dp else 16.dp

    val trackHeightDp = animateDpAsState(
        targetValue = if (isScrubbing) scrubTrackH else idleTrackH,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "seekbar_track_h"
    )

    // Redraw the track under the thumb at a larger scale. No bitmap, second
    // blur, or layout pass is needed as playback advances.
    val lens = if (!showLens) Modifier else Modifier.drawWithCache {
        val maxRadius = minOf(size.width, size.height) * 0.5f
        val idle = idleTrackH.toPx()
        val outline = Stroke(1.dp.toPx())
        val reflection = Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.78f),
            0.44f to Color.White.copy(alpha = 0.10f),
            1f to Color.Transparent,
            center = Offset(-maxRadius * 0.34f, -maxRadius * 0.56f),
            radius = maxRadius.coerceAtLeast(1f)
        )
        val rim = Brush.linearGradient(
            listOf(Color.White, thumbColor.copy(alpha = 0.54f), Color.White),
            start = Offset(-maxRadius, -maxRadius), end = Offset(maxRadius, maxRadius)
        )
        onDrawWithContent {
            drawContent()
            if (maxRadius <= outline.width || durationMs <= 0L) return@onDrawWithContent
            val progress = if (isScrubbing) dragFraction else fractionProvider()
            val target = size.width * progress.coerceIn(0f, 1f)
            val expansion = ((trackHeightDp.value.toPx() - idle) / idle).coerceIn(0f, 1f)
            val radius = minOf(maxRadius, 6.5.dp.toPx() + expansion * 5.5.dp.toPx())
            val x = target.coerceIn(radius, size.width - radius)
            translate(x, center.y) {
                drawCircle(Color.Black.copy(alpha = 0.20f), radius, Offset(0f, 1.dp.toPx()))
                drawCircle(thumbColor.copy(alpha = 0.33f), radius, Offset.Zero)
                val edge = ((target - x) * 1.22f).coerceIn(-radius, radius)
                if (edge > -radius) clipRect(-radius, -radius, edge, radius) {
                    drawCircle(activeStartColor, radius, Offset.Zero)
                }
                drawCircle(reflection, radius, Offset.Zero)
                drawCircle(rim, radius - outline.width * 0.5f, Offset.Zero, style = outline)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compact) 22.dp else 28.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val target = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    dragFraction = target
                    onSeekCommitted(target)
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isScrubbing = true
                        val target = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragFraction = target
                        onScrubChanged(target)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val target = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragFraction = target
                        onScrubChanged(target)
                    },
                    onDragEnd = {
                        val finalFraction = dragFraction.coerceIn(0f, 1f)
                        isScrubbing = false
                        onSeekCommitted(finalFraction)
                    },
                    onDragCancel = {
                        isScrubbing = false
                        onSeekCommitted(dragFraction.coerceIn(0f, 1f))
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 16.dp else 24.dp)
                .then(lens)
        ) {
            val displayed = if (isScrubbing) dragFraction else fractionProvider().coerceIn(0f, 1f)
            val trackH = trackHeightDp.value.toPx()
            val topY = (size.height - trackH) / 2f
            val radius = CornerRadius(trackH / 2f, trackH / 2f)

            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(0f, topY),
                size = Size(size.width, trackH),
                cornerRadius = radius
            )

            val progressEnd = size.width * displayed.coerceIn(0f, 1f)
            if (progressEnd > 0.5f) {
                if (trail != null) {
                    drawRoundRect(activeStartColor, Offset(0f, topY), Size(progressEnd, trackH), radius)
                    trail.drawSeek(this, progressEnd, center.y, trackH)
                } else {
                    clipRect(0f, topY, progressEnd, topY + trackH) {
                        drawRoundRect(activeStartColor, Offset(0f, topY), Size(size.width, trackH), radius)
                    }
                }
            }
        }
    }
}

@Composable
internal fun BouncyCircleAction(
    size: Dp,
    bgColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = Modifier
            .size(size)
            .bouncyPress(onClick = onClick),
        shape = CircleShape,
        color = bgColor,
        border = if (!BreezeTheme.glassEnabled) BorderStroke(0.8.dp, borderColor) else null
    ) {
        Box(Modifier.fillMaxSize().then(if (!BreezeTheme.glassEnabled) Modifier else
            Modifier.controlGlass(BreezeTheme.colors.isDark)), contentAlignment = Alignment.Center, content = content)
    }
}

@Composable
internal fun BouncyIconControl(
    size: Dp,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .bouncyPress(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

internal fun Modifier.bouncyPress(
    pressedScale: Float = 0.925f,
    pressSource: MutableInteractionSource? = null,
    onClick: () -> Unit
): Modifier = elasticClick(1f - pressedScale, pressSource, onClick)

internal fun ensureReadableAccent(color: Color, isDark: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    if (isDark) {
        hsl[2] = hsl[2].coerceAtLeast(0.60f)
    } else {
        hsl[2] = hsl[2].coerceAtMost(0.40f)
    }
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun quantizeArtworkBitmap(
    bitmap: Bitmap,
    isDark: Boolean,
    fallbackPrimary: Color,
    fallbackSecondary: Color
): ArtworkPalette {
    val bucketCounts = IntArray(12)
    val bucketR = LongArray(12)
    val bucketG = LongArray(12)
    val bucketB = LongArray(12)
    val bucketWeights = DoubleArray(12)

    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    // Skip top/bottom YouTube black letterbox bars when sampling cover art
    val xStart = (w * 0.12f).toInt()
    val xEnd = (w * 0.88f).toInt().coerceAtLeast(xStart + 1)
    val yStart = (h * 0.14f).toInt()
    val yEnd = (h * 0.86f).toInt().coerceAtLeast(yStart + 1)
    val midX = w / 2
    val midY = h / 2

    val quadR = LongArray(4)
    val quadG = LongArray(4)
    val quadB = LongArray(4)
    val quadWeights = DoubleArray(4)

    var totalValid = 0
    var totalSat = 0.0
    var coloredCount = 0
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    val hsl = FloatArray(3)

    for (y in yStart until yEnd step 2) {
        for (x in xStart until xEnd step 2) {
            val px = pixels[y * w + x]
            val a = (px ushr 24) and 0xFF
            if (a < 128) continue

            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            totalValid++
            sumR += r
            sumG += g
            sumB += b

            ColorUtils.RGBToHSL(r, g, b, hsl)
            val hue = hsl[0]
            val sat = hsl[1]
            val light = hsl[2]
            totalSat += sat

            // Accumulate real spatial quadrant color weighted toward pleasant, non-black pixels
            val qIdx = (if (y >= midY) 2 else 0) + (if (x >= midX) 1 else 0)
            val spatialWeight = when {
                light < 0.07f || light > 0.95f -> 0.15
                else -> (0.45 + sat * 1.4 + (1.0 - abs(light - 0.48f) * 1.4)).coerceAtLeast(0.2)
            }
            quadR[qIdx] += (r * spatialWeight).toLong()
            quadG[qIdx] += (g * spatialWeight).toLong()
            quadB[qIdx] += (b * spatialWeight).toLong()
            quadWeights[qIdx] += spatialWeight

            if (light < 0.10f || light > 0.92f || sat < 0.15f) continue

            coloredCount++
            val bucket = (floor(hue / 30f).toInt()).coerceIn(0, 11)
            bucketCounts[bucket]++
            bucketR[bucket] += r.toLong()
            bucketG[bucket] += g.toLong()
            bucketB[bucket] += b.toLong()

            val weight = sat * 1.5 + (1.0 - abs(light - 0.50f) * 2.0)
            bucketWeights[bucket] += weight.coerceAtLeast(0.05)
        }
    }

    if (totalValid == 0) {
        return ArtworkPalette(
            accent = fallbackPrimary,
            secondaryAccent = fallbackSecondary,
            topGlow = fallbackPrimary,
            bottomGlow = fallbackSecondary,
            backdropBase = if (isDark) Color(0xFF10111A) else Color(0xFFF6F7FA)
        )
    }

    val avgSat = totalSat / totalValid
    val coloredRatio = coloredCount.toDouble() / totalValid
    if (avgSat < 0.11 || coloredRatio < 0.06) {
        val neutralAccent = if (isDark) Color(0xFFE2E8F0) else Color(0xFF334155)
        val neutralSecondary = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
        return ArtworkPalette(
            accent = neutralAccent,
            secondaryAccent = neutralSecondary,
            topGlow = if (isDark) Color(0xFF333B4E) else Color(0xFFCBD5E1),
            bottomGlow = if (isDark) Color(0xFF1E2433) else Color(0xFFE2E8F0),
            tertiaryGlow = if (isDark) Color(0xFF3E475D) else Color(0xFFDCE3ED),
            quaternaryGlow = if (isDark) Color(0xFF262D3F) else Color(0xFFEAEFF5),
            backdropBase = if (isDark) Color(0xFF0F1219) else Color(0xFFF3F5F9)
        )
    }

    val rankedBuckets = (0 until 12)
        .filter { bucketCounts[it] >= (totalValid * 0.015) && bucketWeights[it] > 0.0 }
        .sortedByDescending { bucketWeights[it] }

    val bestBucket = rankedBuckets.getOrNull(0) ?: -1
    val secondBucket = rankedBuckets.getOrNull(1) ?: -1

    val domR: Int
    val domG: Int
    val domB: Int
    if (bestBucket >= 0 && bucketCounts[bestBucket] > 0) {
        val c = bucketCounts[bestBucket]
        domR = (bucketR[bestBucket] / c).toInt().coerceIn(0, 255)
        domG = (bucketG[bestBucket] / c).toInt().coerceIn(0, 255)
        domB = (bucketB[bestBucket] / c).toInt().coerceIn(0, 255)
    } else {
        domR = (sumR / totalValid).toInt().coerceIn(0, 255)
        domG = (sumG / totalValid).toInt().coerceIn(0, 255)
        domB = (sumB / totalValid).toInt().coerceIn(0, 255)
    }

    ColorUtils.RGBToHSL(domR, domG, domB, hsl)
    val hue = hsl[0]
    val sat = hsl[1]
    val light = hsl[2]

    val accent = Color(
        ColorUtils.HSLToColor(
            floatArrayOf(
                hue,
                sat.coerceIn(0.65f, 1.0f),
                if (isDark) light.coerceIn(0.56f, 0.74f) else light.coerceIn(0.36f, 0.52f)
            )
        )
    )

    val secondaryHue: Float
    val secondarySat: Float
    val secondaryLight: Float
    if (secondBucket >= 0 && bucketCounts[secondBucket] > 0) {
        val c2 = bucketCounts[secondBucket]
        val sHsl = FloatArray(3)
        ColorUtils.RGBToHSL(
            (bucketR[secondBucket] / c2).toInt().coerceIn(0, 255),
            (bucketG[secondBucket] / c2).toInt().coerceIn(0, 255),
            (bucketB[secondBucket] / c2).toInt().coerceIn(0, 255),
            sHsl
        )
        secondaryHue = sHsl[0]
        secondarySat = sHsl[1].coerceIn(0.55f, 0.95f)
        secondaryLight = if (isDark) sHsl[2].coerceIn(0.50f, 0.70f) else sHsl[2].coerceIn(0.34f, 0.50f)
    } else {
        secondaryHue = hue
        secondarySat = (sat * 0.85f).coerceIn(0.45f, 0.90f)
        secondaryLight = if (isDark) (light - 0.12f).coerceIn(0.34f, 0.58f) else light.coerceIn(0.36f, 0.50f)
    }
    val secondaryAccent = Color(
        ColorUtils.HSLToColor(floatArrayOf(secondaryHue, secondarySat, secondaryLight))
    )

    fun extractQuadrantGlow(qIdx: Int, fallbackHue: Float, fallbackSat: Float): Color {
        val qw = quadWeights[qIdx]
        if (qw <= 0.0) {
            return Color(
                ColorUtils.HSLToColor(
                    floatArrayOf(fallbackHue, fallbackSat, if (isDark) 0.34f else 0.72f)
                )
            )
        }
        val qr = (quadR[qIdx] / qw).toInt().coerceIn(0, 255)
        val qg = (quadG[qIdx] / qw).toInt().coerceIn(0, 255)
        val qb = (quadB[qIdx] / qw).toInt().coerceIn(0, 255)
        val qHsl = FloatArray(3)
        ColorUtils.RGBToHSL(qr, qg, qb, qHsl)
        // Preserve authentic quadrant hue & rich natural saturation, shaped cleanly for dark/light readability
        val tonedSat = if (qHsl[1] < 0.18f) (sat * 0.45f).coerceAtMost(0.50f) else qHsl[1].coerceIn(0.36f, 0.92f)
        val tonedLight = if (isDark) qHsl[2].coerceIn(0.24f, 0.48f) else qHsl[2].coerceIn(0.68f, 0.86f)
        return Color(ColorUtils.HSLToColor(floatArrayOf(qHsl[0], tonedSat, tonedLight)))
    }

    val topGlow = extractQuadrantGlow(0, hue, sat)
    val bottomGlow = extractQuadrantGlow(1, secondaryHue, secondarySat)
    val tertiaryGlow = extractQuadrantGlow(2, hue, sat)
    val quaternaryGlow = extractQuadrantGlow(3, secondaryHue, secondarySat)

    val backdropBase = Color(
        ColorUtils.HSLToColor(
            floatArrayOf(
                hue,
                sat.coerceIn(0.34f, 0.78f),
                if (isDark) 0.11f else 0.92f
            )
        )
    )

    return ArtworkPalette(
        accent = accent,
        secondaryAccent = secondaryAccent,
        topGlow = topGlow,
        bottomGlow = bottomGlow,
        tertiaryGlow = tertiaryGlow,
        quaternaryGlow = quaternaryGlow,
        backdropBase = backdropBase
    )
}

private fun createBlurredBackdropBitmap(source: Bitmap): ImageBitmap {
    val srcW = source.width.coerceAtLeast(1)
    val srcH = source.height.coerceAtLeast(1)
    val cropLeft = (srcW * 0.10f).toInt().coerceIn(0, srcW - 1)
    val cropTop = (srcH * 0.12f).toInt().coerceIn(0, srcH - 1)
    val cropRight = (srcW * 0.90f).toInt().coerceAtLeast(cropLeft + 1)
    val cropBottom = (srcH * 0.88f).toInt().coerceAtLeast(cropTop + 1)

    val targetSize = 80
    val scaled = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(scaled)
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
        val cm = android.graphics.ColorMatrix().apply {
            setSaturation(1.48f)
            val lift = android.graphics.ColorMatrix(
                floatArrayOf(
                    1.06f, 0f, 0f, 0f, 6f,
                    0f, 1.06f, 0f, 0f, 6f,
                    0f, 0f, 1.06f, 0f, 6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            postConcat(lift)
        }
        colorFilter = android.graphics.ColorMatrixColorFilter(cm)
    }
    canvas.drawBitmap(
        source,
        android.graphics.Rect(cropLeft, cropTop, cropRight, cropBottom),
        android.graphics.Rect(0, 0, targetSize, targetSize),
        paint
    )

    val pixels = IntArray(targetSize * targetSize)
    val temp = IntArray(targetSize * targetSize)
    scaled.getPixels(pixels, 0, targetSize, 0, 0, targetSize, targetSize)
    val radius = 3
    val div = radius * 2 + 1

    repeat(2) {
        for (y in 0 until targetSize) {
            val rowOffset = y * targetSize
            var sumR = 0
            var sumG = 0
            var sumB = 0
            for (i in -radius..radius) {
                val px = pixels[rowOffset + i.coerceIn(0, targetSize - 1)]
                sumR += (px ushr 16) and 0xFF
                sumG += (px ushr 8) and 0xFF
                sumB += px and 0xFF
            }
            for (x in 0 until targetSize) {
                temp[rowOffset + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
                val outPx = pixels[rowOffset + (x - radius).coerceIn(0, targetSize - 1)]
                val inPx = pixels[rowOffset + (x + radius + 1).coerceIn(0, targetSize - 1)]
                sumR += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                sumG += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                sumB += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
        for (x in 0 until targetSize) {
            var sumR = 0
            var sumG = 0
            var sumB = 0
            for (i in -radius..radius) {
                val px = temp[i.coerceIn(0, targetSize - 1) * targetSize + x]
                sumR += (px ushr 16) and 0xFF
                sumG += (px ushr 8) and 0xFF
                sumB += px and 0xFF
            }
            for (y in 0 until targetSize) {
                pixels[y * targetSize + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
                val outPx = temp[(y - radius).coerceIn(0, targetSize - 1) * targetSize + x]
                val inPx = temp[(y + radius + 1).coerceIn(0, targetSize - 1) * targetSize + x]
                sumR += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                sumG += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                sumB += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }
    scaled.setPixels(pixels, 0, targetSize, 0, 0, targetSize, targetSize)
    // Pre-upload blurred backdrop bitmap to GPU memory off the UI thread so frame 1 stays hitch-free
    scaled.prepareToDraw()
    return scaled.asImageBitmap()
}

// Palette, prewarm and backdrop consumers often request the same art together.
// Serialize only that URI and recheck the caches after the first decode.
private val artworkLoads = mutableMapOf<String, Mutex>()

private suspend fun loadAndCacheArtworkPalette(
    context: android.content.Context,
    artUri: String,
    isDark: Boolean,
    fallbackPrimary: Color,
    fallbackSecondary: Color
): ArtworkPalette? {
    val lock = artworkLoads.getOrPut(artUri) { Mutex() }
    return try {
        lock.withLock {
            loadArtworkOnce(context, artUri, isDark, fallbackPrimary, fallbackSecondary)
        }
    } finally {
        if (!lock.isLocked && artworkLoads[artUri] === lock) artworkLoads.remove(artUri)
    }
}

private suspend fun loadArtworkOnce(
    context: android.content.Context,
    artUri: String,
    isDark: Boolean,
    fallbackPrimary: Color,
    fallbackSecondary: Color
): ArtworkPalette? {
    val cacheKey = "${artUri}_$isDark"
    val cachedPalette = artworkPaletteCache[cacheKey]
    val cachedBackdrop = artworkBackdropCache[artUri]
    if (cachedPalette != null && cachedBackdrop != null) return cachedPalette

    val loaded = withContext(Dispatchers.Default) {
        try {
            val normalized = artUri.replace("img.youtube.com", "i.ytimg.com")
            val request = ImageRequest.Builder(context)
                .data(normalized)
                .size(96, 96)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request)
            val bmp = (result as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
            if (bmp != null) {
                val palette = cachedPalette ?: quantizeArtworkBitmap(bmp, isDark, fallbackPrimary, fallbackSecondary)
                val backdrop = cachedBackdrop ?: createBlurredBackdropBitmap(bmp)
                palette to backdrop
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
    if (loaded != null) {
        artworkPaletteCache[cacheKey] = loaded.first
        artworkBackdropCache[artUri] = loaded.second
        return loaded.first
    }
    return cachedPalette
}

@Composable
private fun rememberArtworkBackdrop(artUri: String?): ImageBitmap? {
    val context = LocalContext.current
    val palette = BreezeTheme.palette
    val isDark = BreezeTheme.colors.isDark
    var backdrop by remember {
        mutableStateOf(artUri?.let { artworkBackdropCache[it] })
    }

    LaunchedEffect(artUri, isDark, palette.primary, palette.tertiary) {
        if (artUri.isNullOrBlank()) {
            backdrop = null
            return@LaunchedEffect
        }
        val existing = artworkBackdropCache[artUri]
        if (existing != null) {
            backdrop = existing
            return@LaunchedEffect
        }
        loadAndCacheArtworkPalette(
            context = context,
            artUri = artUri,
            isDark = isDark,
            fallbackPrimary = palette.primary,
            fallbackSecondary = palette.tertiary
        )
        artworkBackdropCache[artUri]?.let { backdrop = it }
    }
    return backdrop
}

@Composable
internal fun PrewarmArtworkPalette(
    artUri: String?,
    isDark: Boolean,
    fallbackPrimary: Color,
    fallbackSecondary: Color
) {
    val context = LocalContext.current
    LaunchedEffect(artUri, isDark, fallbackPrimary, fallbackSecondary) {
        if (!artUri.isNullOrBlank()) {
            loadAndCacheArtworkPalette(context, artUri, isDark, fallbackPrimary, fallbackSecondary)
        }
    }
}

@Composable
internal fun rememberArtworkPalette(
    artUri: String?,
    isDark: Boolean,
    fallbackPrimary: Color,
    fallbackSecondary: Color
): ArtworkPalette {
    if (BreezeTheme.batterySaver || artUri.isNullOrBlank()) {
        return remember(fallbackPrimary, fallbackSecondary) {
            ArtworkPalette(
                accent = fallbackPrimary,
                secondaryAccent = fallbackSecondary,
                topGlow = fallbackPrimary,
                bottomGlow = fallbackSecondary
            )
        }
    }
    val context = LocalContext.current
    val cacheKey = "${artUri.orEmpty()}_$isDark"
    var extracted by remember {
        mutableStateOf(artworkPaletteCache[cacheKey])
    }
    artworkPaletteCache[cacheKey]?.let { cached ->
        if (extracted !== cached) extracted = cached
    }

    LaunchedEffect(cacheKey, fallbackPrimary, fallbackSecondary) {
        if (artUri.isNullOrBlank()) {
            extracted = null
            return@LaunchedEffect
        }
        loadAndCacheArtworkPalette(
            context = context,
            artUri = artUri,
            isDark = isDark,
            fallbackPrimary = fallbackPrimary,
            fallbackSecondary = fallbackSecondary
        )?.let { extracted = it }
    }

    return extracted ?: ArtworkPalette(
        accent = fallbackPrimary,
        secondaryAccent = fallbackSecondary,
        topGlow = fallbackPrimary,
        bottomGlow = fallbackSecondary
    )
}

@Composable
internal fun rememberArtworkColors(
    artUri: String?,
    fallbackPrimary: Color,
    fallbackSecondary: Color
): Pair<Color, Color> {
    val isDark = BreezeTheme.colors.isDark
    val pal = rememberArtworkPalette(artUri, isDark, fallbackPrimary, fallbackSecondary)
    return pal.accent to pal.secondaryAccent
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    return formatTimeSeconds(ms / 1000L)
}

private fun formatTimeSeconds(totalSec: Long): String {
    if (totalSec <= 0L) return "0:00"
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${if (secs < 10) "0$secs" else secs}"
}
