package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.glassAccentsEnabled
import com.dpx.breeze.ui.components.glassEdge

import com.dpx.breeze.ui.components.ElasticIconButton

import androidx.compose.foundation.lazy.LazyColumn
import com.dpx.breeze.R
import com.dpx.breeze.ui.components.sheetHandle
import com.dpx.breeze.ui.components.sheetContentMotion
import com.dpx.breeze.uiText

import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.drawWithCache
import com.dpx.breeze.ui.components.MeteorTrail
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.components.QueueThumbnail
import com.dpx.breeze.ui.components.PrefetchQueueArtwork
import com.dpx.breeze.ui.components.formatCompactDuration
import com.dpx.breeze.ui.components.formatSmartDuration
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.MinimalAudioBars
import com.dpx.breeze.ui.components.BreezePlaybackGlyph
import com.dpx.breeze.ui.components.BreezePlayerIcons
import com.dpx.breeze.ui.components.dragReorderOnLongPress
import com.dpx.breeze.ui.components.rememberLazyDragReorderState
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.ui.components.rememberControlGlass
import com.dpx.breeze.ui.components.rememberPanelGlass

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QueueOverlayView(
    mediaItem: MediaItem,
    queue: List<MediaItem>,
    currentIndex: Int,
    isPlaying: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    progressProvider: () -> Float,
    positionMsProvider: () -> Long,
    durationMs: Long,
    onSelectTrack: (Int) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    onMoreSongs: (() -> Unit)?,
    loadingMore: Boolean,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    visible: State<Boolean>,
    splitPlayer: Boolean = false,
    backdropActive: Boolean,
    sheetProgressProvider: () -> Float = { 1f },
    onSheetDragDelta: (Float) -> Unit,
    onSheetRelease: (Float?) -> Unit,
    onClose: () -> Unit
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors

    val extractedPalette = rememberArtworkPalette(
        artUri = mediaItem.artUri,
        isDark = colors.isDark,
        fallbackPrimary = palette.primary,
        fallbackSecondary = palette.tertiary
    )
    val artAccent = extractedPalette.accent
    val primaryGlow = extractedPalette.topGlow
    val secondaryGlow = extractedPalette.bottomGlow
    val accentColor = remember(artAccent, colors.isDark) {
        ensureReadableAccent(artAccent, isDark = colors.isDark)
    }

    val initialScrollIdx = remember {
        if (currentIndex > 1) (currentIndex - 1).coerceAtLeast(0) else 0
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialScrollIdx)
    val progress by rememberUpdatedState(sheetProgressProvider)
    val settled = remember(visible) {
        derivedStateOf { visible.value && progress() >= 0.999f }
    }
    if (!BreezeTheme.batterySaver) PrefetchQueueArtwork(queue, listState, settled)
    val keyedQueue = remember(queue) {
        val seen = HashMap<String, Int>(queue.size)
        queue.map { track ->
            val occ = seen[track.id] ?: 0
            seen[track.id] = occ + 1
            val stableKey = if (occ == 0) track.id else "${track.id}#$occ"
            stableKey to track
        }
    }
    val headerCount = 0 // The playback bar and queue controls stay outside the reorderable list.
    val reorderState = rememberLazyDragReorderState(
        listState = listState,
        headerCount = { headerCount },
        itemCount = { keyedQueue.size },
        findIndexByKey = { key ->
            // Layout may still reflect the previous order immediately after a swap.
            val row = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
            val index = (row?.index ?: -1) - headerCount
            if (keyedQueue.getOrNull(index)?.first == key) index else -1
        },
        onMove = onMoveTrack
    )
    var pendingRemoveTarget by remember { mutableStateOf<Pair<String, MediaItem>?>(null) }

    LaunchedEffect(currentIndex, visible, queue.size) {
        snapshotFlow { visible.value }.collect { showing ->
            if (!showing) pendingRemoveTarget = null
            if (!showing && sheetProgressProvider() <= 0.001f && queue.isNotEmpty()) {
                val target = (currentIndex - 1).coerceIn(0, queue.lastIndex)
                if (listState.firstVisibleItemIndex != target || listState.firstVisibleItemScrollOffset != 0) {
                    listState.scrollToItem(target)
                }
            }
        }
    }

    val countLabel = remember(queue) {
        val total = queue.sumOf { (it.duration ?: 0L).coerceAtLeast(0L) }
        val count = queue.size.toString() + if (queue.size == 1) (" " + uiText(R.string.ui_track)) else (" " + uiText(R.string.ui_tracks_alt))
        if (total > 0) count + "  \u00b7  " + formatSmartDuration(total) else count
    }
    val ink = colors.textPrimary
    val tint = lerp(accentColor, ink, 0.32f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // The backdrop paints its own opaque base once the reveal finishes.
                if (!splitPlayer && sheetProgressProvider() < 0.20f) drawRect(extractedPalette.backdropBase)
            }
    ) {
        // Prepare the artwork layer with the list. Hidden sheets never drive the clock.
        if (!splitPlayer) FluidPlayerBackdrop(
            modifier = Modifier.graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = com.dpx.breeze.ui.components.sheetEase(sheetProgressProvider() / 0.20f)
            },
            primaryGlow = primaryGlow,
            secondaryGlow = secondaryGlow,
            tertiaryGlow = extractedPalette.tertiaryGlow,
            quaternaryGlow = extractedPalette.quaternaryGlow,
            backdropBase = extractedPalette.backdropBase,
            scaffoldBg = colors.scaffoldBg,
            isDark = colors.isDark,
            isAmoled = colors.isAmoled,
            artUri = mediaItem.artUri,
            intensity = 1.0f,
            isAnimating = isPlaying && backdropActive,
            clockVisible = { settled.value }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scaffoldBg.copy(alpha = if (colors.isDark) 0.66f else 0.78f))
                .then(if (pendingRemoveTarget != null) Modifier.clearAndSetSemantics { } else Modifier)
                .sheetContentMotion(sheetProgressProvider)
                .statusBarsPadding()
        ) {
            // Header bar with swipe-down capsule dismiss
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetHandle(visible.value, onSheetDragDelta, onSheetRelease)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp)
                    .background(ink.copy(alpha = 0.24f), CircleShape))
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(uiText(R.string.ui_up_next_alt_2), color = ink, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.85).sp)
                        Text(countLabel, color = colors.textSecondary, fontSize = 13.sp)
                    }
                    ElasticIconButton(onClick = onClose) {
                        Box(Modifier.size(38.dp).then(rememberControlGlass()), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.KeyboardArrowDown, uiText(R.string.ui_close_queue), tint = ink, modifier = Modifier.size(25.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val remaining = (queue.lastIndex - currentIndex).coerceIn(0, queue.size)
                    Text(if (remaining == 0) uiText(R.string.ui_queue) else uiText(R.string.ui_x1_left, remaining), Modifier.weight(1f),
                        color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    QueueControl(Icons.Rounded.Shuffle, uiText(R.string.ui_shuffle), isShuffleEnabled, tint, onToggleShuffle)
                    QueueControl(if (repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        when (repeatMode) { 2 -> uiText(R.string.ui_repeat_one); 1 -> uiText(R.string.ui_repeat_all); else -> uiText(R.string.ui_repeat) },
                        repeatMode != 0, tint, onCycleRepeat)
                    if (currentIndex in 0 until queue.lastIndex) {
                        ElasticIconButton(onClick = onClearUpcoming) {
                            Box(Modifier.size(38.dp).then(rememberControlGlass()), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlaylistRemove, uiText(R.string.ui_clear_upcoming_tracks), tint = ink, modifier = Modifier.size(21.dp))
                        }
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = colors.divider)
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .dragReorderOnLongPress(reorderState, enabled = queue.size > 1),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (queue.isEmpty()) {
                    item(key = "queue_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiText(R.string.ui_no_tracks_queued),
                                color = colors.textTertiary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = keyedQueue,
                        key = { _, entry -> entry.first },
                        contentType = { _, _ -> "queue_track_row" }
                    ) { index, entry ->
                        val track = entry.second
                        val isCurrent = index == currentIndex
                        val isDragged = reorderState.draggedKey == entry.first
                        val dragScale = if (isDragged) 1.024f else 1f
                        val dragModifier = Modifier
                            .zIndex(if (isDragged) 2f else 0f)
                            .then(
                                if (reorderState.isDragging && !isDragged) {
                                    Modifier.animateItemPlacement(
                                        spring(dampingRatio = 0.86f, stiffness = 420f)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .graphicsLayer {
                                translationY = if (isDragged) reorderState.dragDeltaY else 0f
                                scaleX = dragScale
                                scaleY = dragScale
                            }
                        QueueTrackRow(
                            modifier = dragModifier,
                            item = track,
                            index = index,
                            totalCount = queue.size,
                            isCurrent = isCurrent,
                            isBarsAnimating = isCurrent && isPlaying && backdropActive && settled.value,
                            isDragged = isDragged,
                            accentColor = tint,
                            canModify = queue.size > 1,
                            swipeEnabled = queue.size > 1 && !reorderState.isDragging,
                            onClick = {
                                if (!reorderState.isDragging) onSelectTrack(index)
                            },
                            onMoveUp = {
                                if (index > 0) onMoveTrack(index, index - 1)
                            },
                            onMoveDown = {
                                if (index < queue.lastIndex) onMoveTrack(index, index + 1)
                            },
                            onRemove = { pendingRemoveTarget = entry.first to track }
                        )
                    }
                    if (onMoreSongs != null) item(key = "extend_radio") {
                        Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                            if (loadingMore) CircularProgressIndicator(
                                modifier = Modifier.size(24.dp), color = tint, strokeWidth = 2.dp
                            ) else OutlinedButton(onClick = onMoreSongs, border = BorderStroke(1.dp, tint.copy(alpha = 0.4f))) {
                                Text(uiText(R.string.ui_more_songs), color = tint)
                            }
                        }
                    }
                }
            }

            // Bottom floating mini-player bar
            QueueBottomMiniBar(
                mediaItem = mediaItem,
                isPlaying = isPlaying,
                isSheetActive = visible,
                progressProvider = progressProvider,
                accentColor = tint,
                positionMsProvider = positionMsProvider,
                durationMs = durationMs,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onClick = onClose
            )
        }

        pendingRemoveTarget?.takeIf { visible.value }?.let { (targetKey, targetTrack) ->
            QueueConfirmation(splitPlayer, onDismiss = { pendingRemoveTarget = null }) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.dialogBg,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier
                        .padding(horizontal = 28.dp)
                        .fillMaxWidth()
                        .widthIn(max = 400.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = uiText(R.string.ui_remove_from_up_next),
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiText(R.string.ui_remove_x1_from_your_upcoming_queue, targetTrack.title),
                            color = colors.textSecondary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { pendingRemoveTarget = null }) {
                                Text(uiText(R.string.ui_keep), color = colors.textSecondary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    pendingRemoveTarget = null
                                    val liveIdx = keyedQueue.indexOfFirst { it.first == targetKey }
                                        .takeIf { it >= 0 }
                                        ?: queue.indexOfFirst { it.id == targetTrack.id }
                                    if (liveIdx >= 0) {
                                        onRemoveTrack(liveIdx)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFDC2626),
                                    contentColor = Color.White
                                )
                            ) {
                                Text(uiText(R.string.ui_remove), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// Avoid creating a second Android window during the swipe return animation.
// Keep platform focus handling for keyboards, accessibility and split panes.
@Composable
private fun QueueConfirmation(split: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val accessibility = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    val keyboard = androidx.compose.ui.platform.LocalConfiguration.current.keyboard
    if (split || accessibility?.isEnabled == true || keyboard != android.content.res.Configuration.KEYBOARD_NOKEYS) {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false),
            content = content)
        return
    }
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().semantics { dialog() }, contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .32f))
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onDismiss))
        content()
    }
}

@Composable
private fun QueueControl(icon: ImageVector, label: String, active: Boolean, tint: Color, onClick: () -> Unit) {
    val c = BreezeTheme.colors
    ElasticIconButton(onClick, Modifier.semantics { stateDescription = if (active) uiText(R.string.ui_on) else uiText(R.string.ui_off) }) {
        Box(Modifier.size(38.dp).background(if (active) tint.copy(alpha = 0.15f) else Color.Transparent,
            CircleShape).then(rememberControlGlass()), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (active) tint else c.textPrimary, modifier = Modifier.size(21.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueTrackRow(
    modifier: Modifier = Modifier,
    item: MediaItem,
    index: Int,
    totalCount: Int,
    isCurrent: Boolean,
    isBarsAnimating: Boolean,
    isDragged: Boolean = false,
    accentColor: Color,
    canModify: Boolean,
    swipeEnabled: Boolean = canModify,
    onClick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = BreezeTheme.colors
    val requestRemove by rememberUpdatedState(onRemove)
    val allowRemove by rememberUpdatedState(canModify && swipeEnabled)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (allowRemove && value == SwipeToDismissBoxValue.EndToStart) {
                requestRemove()
            }
            // Return false so row snaps back gently while confirmation prompt is active
            false
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.44f }
    )

    val ink = colors.textPrimary
    val duration = remember(item.duration) { formatCompactDuration(item.duration) }
    val swiping by remember(dismissState) { derivedStateOf { dismissState.dismissDirection != SwipeToDismissBoxValue.Settled } }
    val surface = when {
        isDragged -> lerp(colors.cardBg, accentColor, 0.25f)
        isCurrent -> lerp(colors.cardBg, accentColor, 0.14f)
        swiping -> colors.scaffoldBg
        else -> Color.Transparent
    }
    val rowContent: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(18.dp)).background(surface).clickable(onClick = onClick)
            .padding(start = 6.dp).heightIn(min = 70.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                if (isCurrent) MinimalAudioBars(color = accentColor, isAnimating = isBarsAnimating)
                else Text((index + 1).toString(), color = colors.textSecondary, fontSize = 12.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.width(6.dp))
            QueueThumbnail(item.artUri,
                modifier = Modifier.size(50.dp).clip(RoundedCornerShape(13.dp)).background(colors.cardBg))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.title, color = if (isCurrent) accentColor else ink, maxLines = 1,
                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = (-0.25).sp,
                    overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.artist, Modifier.weight(1f, fill = false), color = colors.textSecondary,
                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (duration.isNotEmpty()) Text("  \u00b7  $duration", color = colors.textSecondary,
                        fontSize = 12.sp, maxLines = 1)
                }
            }
            if (canModify) {
                QueueMove(Icons.Rounded.ArrowUpward, uiText(R.string.ui_move_up), index > 0, onMoveUp)
                QueueMove(Icons.Rounded.ArrowDownward, uiText(R.string.ui_move_down), index < totalCount - 1, onMoveDown)
            }
        }
    }

    Box(modifier = modifier) {
        if (canModify) {
            SwipeToDismissBox(
                state = dismissState,
                enableDismissFromStartToEnd = false,
                enableDismissFromEndToStart = swipeEnabled,
                backgroundContent = {
                    if (swiping) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFFDC2626))
                                .padding(end = 18.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = uiText(R.string.ui_remove),
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.fillMaxSize())
                    }
                },
                content = { rowContent() }
            )
        } else {
            rowContent()
        }
    }
}

@Composable
private fun QueueMove(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val color = BreezeTheme.colors.textSecondary
    ElasticIconButton(onClick, enabled = enabled, modifier = Modifier.width(40.dp)) {
        Icon(icon, label, tint = if (enabled) color else color.copy(alpha = 0.18f),
            modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun QueueBottomMiniBar(
    positionMsProvider: () -> Long,
    durationMs: Long,
    mediaItem: MediaItem,
    isPlaying: Boolean,
    isSheetActive: State<Boolean>,
    progressProvider: () -> Float,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val ink = colors.textPrimary
    val duration = remember(durationMs) { formatQueueTime(durationMs) }
    val position by remember(isSheetActive, positionMsProvider) {
        derivedStateOf { if (isSheetActive.value) positionMsProvider() / 1000L else 0L }
    }
    Column(Modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)
        .fillMaxWidth().clip(RoundedCornerShape(24.dp)).then(
            if (glassAccentsEnabled()) Modifier
                .background(colors.cardBg.copy(alpha = if (colors.isDark) .59f else .76f))
                .then(glassEdge(24.dp, accentColor, .19f))
            else rememberPanelGlass(24.dp)
        )
        .clickable(onClick = onClick).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumImage(rememberBreezeImageRequest(mediaItem.artUri, 160), contentDescription = null,
                modifier = Modifier.size(50.dp).clip(RoundedCornerShape(13.dp)), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (isPlaying) uiText(R.string.ui_now_playing) else uiText(R.string.ui_paused), color = accentColor,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(mediaItem.title, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(mediaItem.artist, color = colors.textSecondary, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(6.dp))
            ElasticIconButton(onClick = onPlayPause) {
                Box(Modifier.size(44.dp).background(accentColor.copy(alpha = 0.14f), CircleShape)
                    .then(rememberControlGlass()), contentAlignment = Alignment.Center) {
                    BreezePlaybackGlyph(
                        isPlaying, BreezePlayerIcons.Pause, ink,
                        modifier = Modifier.size(26.dp),
                        pauseFraction = 24f / 26f
                    )
                }
            }
            ElasticIconButton(onClick = onNext) {
                Box(Modifier.size(38.dp).then(rememberControlGlass()), contentAlignment = Alignment.Center) {
                    Icon(BreezePlayerIcons.Next, uiText(R.string.ui_next_alt), tint = ink, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (durationMs > 0) {
            Row(Modifier.padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(formatQueueTimeSeconds(position), color = colors.textSecondary, fontSize = 11.sp)
                val glow = !BreezeTheme.batterySaver
                Spacer(Modifier.weight(1f).height(16.dp).graphicsLayer().drawWithCache {
                    val line = 4.dp.toPx()
                    val start = Offset(0f, size.height * 0.5f)
                    val rail = ink.copy(alpha = 0.12f)
                    val trail = if (glow) MeteorTrail(this, accentColor, colors.isDark) else null
                    onDrawBehind {
                        drawLine(rail, start, Offset(size.width, center.y), line, StrokeCap.Round)
                        if (!isSheetActive.value) return@onDrawBehind
                        val x = size.width * progressProvider().coerceIn(0f, 1f)
                        if (x <= 0f) return@onDrawBehind
                        drawLine(accentColor, start, Offset(x, center.y), line, StrokeCap.Round)
                        trail?.draw(this, x, center.y, line)
                    }
                })
                Text(duration, color = colors.textSecondary, fontSize = 11.sp)
            }
        }
    }
}

private fun formatQueueTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    return formatQueueTimeSeconds(ms / 1000L)
}

private fun formatQueueTimeSeconds(totalSec: Long): String {
    if (totalSec <= 0L) return "0:00"
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${if (secs < 10) "0$secs" else secs}"
}
