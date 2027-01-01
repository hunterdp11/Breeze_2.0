package com.dpx.breeze.ui.components

import com.dpx.breeze.R
import com.dpx.breeze.uiText

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.IconButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.State
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.dpx.breeze.data.DownloadStatus
import com.dpx.breeze.data.DownloadTaskState
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

sealed interface TrackMenuContext {
    data object HOME : TrackMenuContext
    data object HISTORY : TrackMenuContext
    data object SEARCH : TrackMenuContext
    data object LIKED : TrackMenuContext
    data object WRAPPED : TrackMenuContext
    data object SMART_PLAYLIST : TrackMenuContext
    data object DOWNLOADS : TrackMenuContext
    data class PLAYLIST(val playlistId: String, val playlistName: String) : TrackMenuContext
}

@Immutable
data class TrackMenuTarget(
    val song: MediaItem,
    val context: TrackMenuContext
)

/**
 * Smooth 1:1 thumb-driven swipe-down sheet container with velocity carry and zero flicker.
 * When [morphOriginRect] is provided, the sheet expands smoothly via GPU transform directly from
 * that button pill's center and collapses cleanly back into it on dismiss or swipe-down.
 */
@Composable
fun BreezeSwipeDownSheetHost(
    visible: Boolean,
    onDismiss: () -> Unit,
    scrimAlpha: Float = 0.56f,
    playerMenu: Boolean = false,
    preparePlayerMenu: Boolean = false,
    playerVisible: Boolean = false,
    morphOriginRect: Rect? = null,
    morphCornerRadius: Dp = 30.dp,
    morphBorderColor: Color = Color.White.copy(alpha = 0.22f),
    revealHeader: Boolean = false,
    content: @Composable (sheetGestureModifier: Modifier, contentRevealModifier: Modifier) -> Unit
) {
    // Keep unused signature params binary-compatible with callers cleanly
    @Suppress("UNUSED_VARIABLE") val unusedCorner = morphCornerRadius
    @Suppress("UNUSED_VARIABLE") val unusedBorder = morphBorderColor

    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val extraBottomSlidePx = remember(density, navBarBottomPx) {
        navBarBottomPx + with(density) { 44.dp.toPx() }
    }

    var isMounted by remember { mutableStateOf(visible) }
    val openProgress = remember { Animatable(if (visible) 1f else 0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(900f) }
    var pendingDismissVel by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()

    if (visible) {
        BackHandler {
            onDismiss()
        }
    }

    val batterySaver = BreezeTheme.batterySaver

    // Measure once while the player is idle. Unplaced content cannot draw or take taps.
    var prepared by remember { mutableStateOf(false) }
    val canPrepare = playerMenu && preparePlayerMenu && !batterySaver
    LaunchedEffect(canPrepare, playerVisible) {
        if (!canPrepare) {
            prepared = false
        } else if (!prepared && playerVisible) {
            // Keep the unplaced menu measured between opens. Restart only pending
            // preparation when a gesture changes the player visibility.
            kotlinx.coroutines.delay(1100L)
            prepared = true
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            isMounted = true
            pendingDismissVel = 0f
            if (playerMenu && !batterySaver && !prepared && openProgress.value == 0f) {
                androidx.compose.runtime.withFrameNanos { }
            }
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = if (batterySaver) {
                    tween(0)
                } else if (playerMenu) {
                    spring(dampingRatio = 0.94f, stiffness = 610f, visibilityThreshold = 0.002f)
                } else {
                    spring(
                        dampingRatio = 0.92f,
                        stiffness = 460f,
                        visibilityThreshold = 0.0005f
                    )
                }
            )
        } else if (isMounted) {
            val releaseVel = pendingDismissVel
            pendingDismissVel = 0f
            if (batterySaver) {
                openProgress.snapTo(0f)
            } else if (releaseVel < 0f) {
                openProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 1.0f,
                        stiffness = 460f,
                        visibilityThreshold = 0.0008f
                    ),
                    initialVelocity = releaseVel
                )
            } else {
                openProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = if (playerMenu) 190 else 230,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            isMounted = false
        }
    }

    if (!visible && !isMounted && !(canPrepare && prepared)) return

    val dismissNow by androidx.compose.runtime.rememberUpdatedState(onDismiss)
    fun releaseVelocity(vy: Float, height: Float): Float =
        if (playerMenu) (-vy / height).coerceIn(-8f, 0f) else -(vy / height).coerceAtMost(0f)

    val nestedScrollConn = remember(extraBottomSlidePx, playerMenu) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.Drag && openProgress.value < 0.999f && available.y != 0f) {
                    val h = (sheetHeightPx + extraBottomSlidePx).coerceAtLeast(1f)
                    val next = (openProgress.value - available.y / h).coerceIn(0f, 1.02f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        openProgress.snapTo(next)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.Drag && available.y > 0f) {
                    val h = (sheetHeightPx + extraBottomSlidePx).coerceAtLeast(1f)
                    val next = (openProgress.value - available.y / h).coerceIn(0f, 1.02f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        openProgress.snapTo(next)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (openProgress.value < 0.999f) {
                    val h = (sheetHeightPx + extraBottomSlidePx).coerceAtLeast(1f)
                    val vy = available.y
                    val shouldDismiss = vy > 560f || openProgress.value < 0.72f
                    if (shouldDismiss) {
                        pendingDismissVel = releaseVelocity(vy, h)
                        dismissNow()
                    } else {
                        scope.launch {
                            openProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.92f,
                                    stiffness = 460f,
                                    visibilityThreshold = 0.0005f
                                ),
                                initialVelocity = -(vy / h)
                            )
                        }
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val gestureModifier = Modifier
        .onSizeChanged { sz ->
            if (sz.height > 0) sheetHeightPx = sz.height.toFloat()
        }
        .graphicsLayer {
            val p = openProgress.value.coerceIn(0f, 1.02f)
            val totalTravel = sheetHeightPx + extraBottomSlidePx
            translationY = (1f - p) * totalTravel
            val s = lerp(if (playerMenu) 0.91f else 0.97f, 1f, p.coerceIn(0f, 1f))
            scaleX = s
            scaleY = s
            val anchor = if (playerMenu && morphOriginRect != null) {
                ((morphOriginRect.center.x - 12.dp.toPx()) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
            } else 0.5f
            transformOrigin = TransformOrigin(anchor, 1f)
            alpha = (p / 0.14f).coerceIn(0f, 1f)
        }
        .nestedScroll(nestedScrollConn)
        .pointerInput(Unit) {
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
                    velocityTracker.addPosition(drag.uptimeMillis, drag.position)
                    val completed = verticalDrag(drag.id) { change ->
                        val dy = change.positionChange().y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        if (dy != 0f) {
                            change.consume()
                            val h = (sheetHeightPx + extraBottomSlidePx).coerceAtLeast(1f)
                            val next = (openProgress.value - dy / h).coerceIn(0f, 1.02f)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                openProgress.snapTo(next)
                            }
                        }
                    }
                    val h = (sheetHeightPx + extraBottomSlidePx).coerceAtLeast(1f)
                    val vy = if (completed) velocityTracker.calculateVelocity().y else 0f
                    val shouldDismiss = vy > 560f || openProgress.value < 0.72f
                    if (shouldDismiss) {
                        pendingDismissVel = releaseVelocity(vy, h)
                        dismissNow()
                    } else {
                        scope.launch {
                            openProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.92f,
                                    stiffness = 460f,
                                    visibilityThreshold = 0.0005f
                                ),
                                initialVelocity = -(vy / h)
                            )
                        }
                    }
                }
            }
        }

    val contentRevealModifier = if ((playerMenu || revealHeader) && !batterySaver) Modifier.graphicsLayer {
        val reveal = ((openProgress.value - 0.14f) / 0.72f).coerceIn(0f, 1f)
        alpha = reveal
        translationY = 10.dp.toPx() * (1f - reveal)
    } else Modifier

    val hostModifier = if (playerMenu) Modifier.layout { measurable, constraints ->
        val sheet = measurable.measure(constraints)
        layout(sheet.width, sheet.height) {
            if (visible || isMounted) sheet.place(0, 0)
        }
    } else Modifier
    Box(
        modifier = hostModifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = openProgress.value.coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            content(gestureModifier, contentRevealModifier)
        }
    }
}

private data class SongMenuState(
    val target: TrackMenuTarget,
    val liked: Boolean,
    val pinned: Boolean,
    val playing: Boolean,
    val downloaded: Boolean,
    val progress: Float?,
    val task: DownloadTaskState?
)

@Composable
fun TrackOptionsOverlay(
    target: TrackMenuTarget?,
    isLiked: Boolean,
    isPinned: Boolean,
    isCurrentlyPlaying: Boolean,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    downloadTask: DownloadTaskState? = null,
    onDismiss: () -> Unit,
    onPlayNext: (MediaItem) -> Unit,
    onAddToQueue: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onToggleLike: (MediaItem) -> Unit,
    onStartRadio: (MediaItem) -> Unit,
    onTogglePin: (MediaItem) -> Unit,
    onToggleDownload: (MediaItem) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onRemoveFromHistory: (MediaItem) -> Unit,
    onRemoveFromPlaylist: (playlistId: String, songId: String) -> Unit,
    onHideFromSmartPlaylist: (MediaItem) -> Unit,
    onNotInterested: (MediaItem) -> Unit
) {
    // Retain the whole song state during the exit animation.
    var previous by remember { mutableStateOf<SongMenuState?>(null) }
    val current = target?.let {
        SongMenuState(it, isLiked, isPinned, isCurrentlyPlaying, isDownloaded, downloadProgress, downloadTask)
    }
    if (current != null) androidx.compose.runtime.SideEffect { previous = current }
    val displayed = current ?: previous

    BreezeSwipeDownSheetHost(
        visible = target != null,
        onDismiss = onDismiss
    ) { sheetGestureModifier, _ ->
        displayed?.let { state ->
            TrackOptionsSheetCard(
                modifier = sheetGestureModifier,
                target = state.target,
                isLiked = state.liked,
                isPinned = state.pinned,
                isCurrentlyPlaying = state.playing,
                isDownloaded = state.downloaded,
                downloadProgress = state.progress,
                downloadTask = state.task,
                onDismiss = onDismiss,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onToggleLike = onToggleLike,
                onStartRadio = onStartRadio,
                onTogglePin = onTogglePin,
                onToggleDownload = onToggleDownload,
                onOpenArtist = onOpenArtist,
                onRemoveFromHistory = onRemoveFromHistory,
                onRemoveFromPlaylist = onRemoveFromPlaylist,
                onHideFromSmartPlaylist = onHideFromSmartPlaylist,
                onNotInterested = onNotInterested
            )
        }
    }
}

@Composable
private fun TrackOptionsSheetCard(
    modifier: Modifier = Modifier,
    target: TrackMenuTarget,
    isLiked: Boolean,
    isPinned: Boolean,
    isCurrentlyPlaying: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    downloadTask: DownloadTaskState?,
    onDismiss: () -> Unit,
    onPlayNext: (MediaItem) -> Unit,
    onAddToQueue: (MediaItem) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit,
    onToggleLike: (MediaItem) -> Unit,
    onStartRadio: (MediaItem) -> Unit,
    onTogglePin: (MediaItem) -> Unit,
    onToggleDownload: (MediaItem) -> Unit,
    onOpenArtist: (String) -> Unit,
    onRemoveFromHistory: (MediaItem) -> Unit,
    onRemoveFromPlaylist: (playlistId: String, songId: String) -> Unit,
    onHideFromSmartPlaylist: (MediaItem) -> Unit,
    onNotInterested: (MediaItem) -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val accentText = BreezeTheme.accentText
    val context = LocalContext.current
    val song = target.song
    val menuCtx = target.context
    val durText = formatCompactDuration(song.duration)
    val ruby = if (colors.isDark) Color(0xFFFF7892) else Color(0xFFBE234D)
    val dangerRed = if (colors.isDark) Color(0xFFFF8984) else Color(0xFFB6312D)

    Surface(
        modifier = Modifier.widthIn(max = 560.dp)
            .then(modifier)
            .fillMaxWidth()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        shape = RoundedCornerShape(24.dp),
        color = colors.dialogBg,
        border = BorderStroke(1.dp, colors.borderSubtle),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .breezeVerticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Subtle pill handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.textTertiary.copy(alpha = 0.45f))
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Track identity header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(60.dp),
                    shape = RoundedCornerShape(15.dp),
                    color = colors.elevatedSurfaceBg,
                    border = BorderStroke(
                        1.dp,
                        if (isCurrentlyPlaying) palette.primary.copy(alpha = 0.65f) else colors.borderSubtle
                    )
                ) {
                    AlbumImage(
                        model = rememberBreezeImageRequest(song.artUri, sizePx = 180),
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = colors.textPrimary,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 20.sp,
                        letterSpacing = (-0.25).sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = song.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = colors.textSecondary,
                            fontSize = 12.8.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (durText.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.chipIdleBg
                            ) {
                                Text(
                                    text = durText,
                                    color = colors.textTertiary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = { onToggleLike(song) }) {
                    Icon(
                        if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (isLiked) uiText(R.string.ui_unlike_song) else uiText(R.string.ui_like_song),
                        tint = if (isLiked) ruby else colors.textPrimary
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SongAction(Modifier.weight(1f), Icons.AutoMirrored.Rounded.PlaylistPlay, uiText(R.string.ui_play_next)) {
                    onDismiss()
                    onPlayNext(song)
                }
                SongAction(Modifier.weight(1f), Icons.AutoMirrored.Rounded.QueueMusic, uiText(R.string.ui_add_to_queue_alt)) {
                    onDismiss()
                    onAddToQueue(song)
                }
                SongAction(Modifier.weight(1f), Icons.AutoMirrored.Rounded.PlaylistAdd, uiText(R.string.ui_add_to_playlist_alt)) {
                    onDismiss()
                    onAddToPlaylist(song)
                }
            }
            Spacer(Modifier.height(10.dp))

            TrackOptionRowTile(
                icon = Icons.Rounded.Radio,
                iconTint = colors.textPrimary,
                title = uiText(R.string.ui_start_song_radio),
                onClick = {
                    onDismiss()
                    onStartRadio(song)
                }
            )

            TrackOptionRowTile(
                icon = Icons.Rounded.Share,
                iconTint = colors.textPrimary,
                title = uiText(R.string.ui_share_song),
                onClick = {
                    onDismiss()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "${song.title} â€” ${song.artist}\nhttps://youtu.be/${song.id}"
                        )
                    }
                    context.startActivity(Intent.createChooser(shareIntent, uiText(R.string.ui_share_x1, song.title)))
                }
            )

            TrackOptionRowTile(
                icon = Icons.Rounded.PushPin,
                iconTint = if (isPinned) accentText else colors.textPrimary,
                title = if (isPinned) uiText(R.string.ui_unpin_from_home) else uiText(R.string.ui_pin_to_home),
                onClick = {
                    onDismiss()
                    onTogglePin(song)
                }
            )

            val emerald = if (colors.isDark) Color(0xFF67D6AC) else Color(0xFF08724E)
            val taskStatus = downloadTask?.status
            val isQueued = taskStatus == DownloadStatus.QUEUED
            val isDownloading = taskStatus == DownloadStatus.DOWNLOADING ||
                (downloadTask == null && downloadProgress != null)
            val isFailed = taskStatus == DownloadStatus.FAILED
            val effectiveProgress = (downloadTask?.progress ?: downloadProgress ?: 0f).coerceIn(0f, 1f)
            val animatedDownloadProg = animateFloatAsState(
                targetValue = effectiveProgress,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "track_menu_dl_progress"
            )
            val dlPercent = (effectiveProgress * 100f).toInt().coerceIn(0, 100)
            val sizeLabel = if (downloadTask != null && downloadTask.totalBytes > 0L) {
                val doneMb = downloadTask.downloadedBytes / (1024.0 * 1024.0)
                val totalMb = downloadTask.totalBytes / (1024.0 * 1024.0)
                "%.1f / %.1f MB".format(doneMb, totalMb)
            } else if (downloadTask != null && downloadTask.downloadedBytes > 0L) {
                val doneMb = downloadTask.downloadedBytes / (1024.0 * 1024.0)
                "%.1f MB".format(doneMb)
            } else {
                ""
            }

            TrackOptionRowTile(
                icon = when {
                    isDownloaded -> Icons.Rounded.DownloadDone
                    isFailed -> Icons.Rounded.Refresh
                    else -> Icons.Rounded.Download
                },
                iconTint = when {
                    isDownloaded -> emerald
                    isFailed -> dangerRed
                    isQueued || isDownloading -> accentText
                    else -> colors.textPrimary
                },
                title = when {
                    isDownloaded -> uiText(R.string.ui_remove_download)
                    isQueued -> uiText(R.string.ui_queued)
                    isDownloading -> uiText(R.string.ui_downloading)
                    isFailed -> uiText(R.string.ui_retry_download)
                    else -> uiText(R.string.ui_download)
                },
                subtitle = when {
                    isQueued -> uiText(R.string.ui_tap_to_cancel)
                    isDownloading -> if (sizeLabel.isBlank()) uiText(R.string.ui_tap_to_cancel) else "$sizeLabel \u00b7 Tap to cancel"
                    else -> ""
                },
                statusPill = when {
                    isDownloaded -> uiText(R.string.ui_offline)
                    isDownloading && dlPercent > 0 -> "$dlPercent%"
                    else -> null
                },
                statusColor = if (isDownloaded) emerald else accentText,
                progressFraction = if (isDownloading && dlPercent > 0) animatedDownloadProg else null,
                pending = isQueued || (isDownloading && dlPercent == 0),
                onClick = {
                    // Keep 3-dot sheet open so live progress fills right inside the menu
                    onToggleDownload(song)
                }
            )

            if (song.artist.isNotBlank() && !song.artist.equals("YouTube", ignoreCase = true)) {
                TrackOptionRowTile(
                    icon = Icons.Rounded.Person,
                    iconTint = colors.textPrimary,
                    title = uiText(R.string.ui_view_artist),
                    subtitle = song.artist,
                    onClick = {
                        onDismiss()
                        onOpenArtist(song.artist)
                    }
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = colors.divider)
            when (menuCtx) {
                TrackMenuContext.HOME,
                TrackMenuContext.SEARCH,
                TrackMenuContext.LIKED,
                TrackMenuContext.WRAPPED,
                TrackMenuContext.DOWNLOADS -> Unit

                TrackMenuContext.HISTORY -> {
                    TrackOptionRowTile(
                        icon = Icons.Rounded.HistoryToggleOff,
                        iconTint = dangerRed,
                        titleColor = dangerRed,
                        title = uiText(R.string.ui_remove_from_history),
                        subtitle = uiText(R.string.ui_clear_this_track_from_listen_again_history),
                        onClick = {
                            onDismiss()
                            onRemoveFromHistory(song)
                        }
                    )
                }

                is TrackMenuContext.PLAYLIST -> {
                    TrackOptionRowTile(
                        icon = Icons.Rounded.DeleteOutline,
                        iconTint = dangerRed,
                        titleColor = dangerRed,
                        title = "Remove from \"${menuCtx.playlistName}\"",
                        onClick = {
                            onDismiss()
                            onRemoveFromPlaylist(menuCtx.playlistId, song.id)
                        }
                    )
                }

                TrackMenuContext.SMART_PLAYLIST -> {
                    TrackOptionRowTile(
                        icon = Icons.Rounded.VisibilityOff,
                        iconTint = dangerRed,
                        titleColor = dangerRed,
                        title = uiText(R.string.ui_hide_from_smart_playlists),
                        subtitle = uiText(R.string.ui_exclude_from_on_repeat_forgotten_rediscovery),
                        onClick = {
                            onDismiss()
                            onHideFromSmartPlaylist(song)
                        }
                    )
                }
            }

            if (menuCtx != TrackMenuContext.SMART_PLAYLIST) {
                TrackOptionRowTile(
                    icon = Icons.Rounded.VisibilityOff,
                    iconTint = colors.textSecondary,
                    title = uiText(R.string.ui_not_interested),
                    subtitle = uiText(R.string.ui_hide_from_home_feed_upcoming_queue),
                    onClick = {
                        onDismiss()
                        onNotInterested(song)
                    }
                )
            }
        }
    }
}

@Composable
private fun SongAction(modifier: Modifier, icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = BreezeTheme.colors
    Surface(
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(14.dp),
        color = colors.elevatedSurfaceBg,
        onClick = onClick
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, Modifier.size(22.dp), tint = colors.textPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                label, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 15.sp,
                textAlign = TextAlign.Center, color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun TrackOptionRowTile(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String = "",
    titleColor: Color? = null,
    statusPill: String? = null,
    statusColor: Color = BreezeTheme.accentText,
    progressFraction: State<Float>? = null,
    pending: Boolean = false,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
            .heightIn(min = 50.dp).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = iconTint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = titleColor ?: colors.textPrimary)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle, fontSize = 12.sp, lineHeight = 16.sp, color = colors.textSecondary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            val bar = Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp)
            if (pending) {
                LinearProgressIndicator(modifier = bar, color = statusColor, trackColor = colors.divider)
            } else if (progressFraction != null) {
                LinearProgressIndicator(
                    progress = { progressFraction.value }, modifier = bar, color = statusColor,
                    trackColor = colors.divider, strokeCap = StrokeCap.Round
                )
            }
        }
        if (statusPill != null) {
            Text(
                statusPill,
                Modifier.background(statusColor.copy(alpha = 0.1f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
            )
        }
    }
}
