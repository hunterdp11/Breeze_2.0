package com.dpx.breeze.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.dpx.breeze.ui.components.BreezeGlassCapsuleBounds
import com.dpx.breeze.ui.components.BreezeGlassSampleTransform
import com.dpx.breeze.ui.components.MiniPlayer
import com.dpx.breeze.ui.components.breezeClearGlass
import com.dpx.breeze.ui.components.breezeGlassBackdropSource
import com.dpx.breeze.ui.components.rememberBreezeGlassBackdrop
import com.dpx.breeze.ui.theme.BreezeTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.dpx.breeze.MorphingRoundRectShape
import com.dpx.breeze.morphStrategy
import com.dpx.breeze.audio.PlaybackVibe
import com.dpx.breeze.data.LyricLine
import com.dpx.breeze.data.LyricsData
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.landscapeTabletCover
import kotlinx.coroutines.flow.MutableStateFlow

internal enum class PlaybackPreview { PLAYER, QUEUE, LYRICS }

internal val LocalPreviewArtwork = staticCompositionLocalOf<ImageBitmap?> { null }

// Only mounted underneath the opaque first-run loader. The previews have no
// controller, view model, remote artwork, or connection to the saved queue.
@Composable
internal fun PlaybackGraphicsPreview(pass: PlaybackPreview, progress: FloatState) {
    // One small texture exercises the same sampled-image path as a loaded cover.
    val art = remember {
        android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
            .apply { eraseColor(0xff573647.toInt()) }.asImageBitmap()
    }
    CompositionLocalProvider(LocalPreviewArtwork provides art) {
        PreviewSurface(pass, progress, remember(art) { BitmapPainter(art) })
    }
}

@Composable
private fun PreviewSurface(pass: PlaybackPreview, progress: FloatState, cover: BitmapPainter) {
    val items = remember { List(10) { MediaItem("preview-$it", "Breeze", "Breeze", null, 180_000L) } }
    val split = landscapeTabletCover()
    val lens = if (pass == PlaybackPreview.PLAYER && BreezeTheme.glassEnabled) {
        rememberBreezeGlassBackdrop(fallbackBg = BreezeTheme.colors.scaffoldBg)
    } else null
    if (pass == PlaybackPreview.PLAYER) {
        // Keep the sample source separate from both lens targets. Never sample
        // the live Home layer or register a preview with the real player.
        Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
            if (lens != null) {
                Box(Modifier.matchParentSize().breezeGlassBackdropSource(lens)
                    .background(BreezeTheme.colors.scaffoldBg))
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp)) {
                MiniPlayer(
                    mediaItem = items.first(), isPlaying = true, isBarsAnimating = false,
                    backdropState = lens, onPlayPause = {}, onNext = {}, onClose = {}, onClick = {}
                )
            }
        }
    }
    Box(Modifier.fillMaxSize().clearAndSetSemantics { }.graphicsLayer {
        val moving = progress.floatValue < .999f
        clip = moving
        val early = progress.floatValue < .19f
        shadowElevation = if (early && pass == PlaybackPreview.PLAYER) 5.dp.toPx() else 0f
        alpha = if (early && pass != PlaybackPreview.PLAYER) .93f else 1f
        shape = if (moving) MorphingRoundRectShape(
            size.width * .05f, size.height * .36f, size.width * .95f, size.height * .96f, 20.dp.toPx()
        ) else RectangleShape
    }.graphicsLayer {
        compositingStrategy = morphStrategy(progress.floatValue)
    }) {
        if (lens != null) {
            // The expansion uses a different blur radius and lens bounds from the dock.
            val bounds = remember { mutableStateOf<BreezeGlassCapsuleBounds?>(null) }
            Box(Modifier.matchParentSize().onSizeChanged { size ->
                bounds.value = BreezeGlassCapsuleBounds(
                    size.width * .04f, size.height * .64f, size.width * .96f,
                    size.height * .95f, size.width * .06f
                )
            }.graphicsLayer { alpha = if (progress.floatValue < .4f) 1f else 0f }
                .breezeClearGlass(
                    state = lens, enabled = true, tintColor = Color.Transparent,
                    isDark = BreezeTheme.colors.isDark, playerGlass = true,
                    sampleTransformProvider = { BreezeGlassSampleTransform(0f, 0f) },
                    capsuleBoundsProvider = { bounds.value }
                ))
        }
        when (pass) {
            PlaybackPreview.PLAYER -> PlayerScreen(
                mediaItem = items.first(), nextUpItem = items[1],
                cover = cover,
                isPlaying = true, sheetProgressProvider = { progress.floatValue }, isBuffering = false, isLiked = false,
                progressProvider = { .25f }, positionMsProvider = { 45_000L }, durationMs = 180_000L,
                splitPlayer = split, isBackdropActive = false, isSheetVisible = false,
                vibe = remember { MutableStateFlow(PlaybackVibe.ORIGINAL) },
                sleepDeadline = remember { MutableStateFlow(0L) }, inLiveRoom = false,
                onPlayPause = {}, onSeek = {}, onNext = {}, onPrevious = {}, onToggleLike = {},
                onSelectVibe = {}, momentMenu = {}, setSleepTimer = {}, onAddToPlaylist = {}, onClose = {}
            )
            PlaybackPreview.QUEUE -> QueueOverlayView(
                mediaItem = items.first(), queue = items, currentIndex = 0,
                isPlaying = true, sheetProgressProvider = { progress.floatValue }, isShuffleEnabled = false, repeatMode = 0,
                progressProvider = { .25f }, positionMsProvider = { 45_000L }, durationMs = 180_000L,
                visible = remember { mutableStateOf(false) }, splitPlayer = split, backdropActive = false,
                onSelectTrack = {}, onMoveTrack = { _, _ -> }, onRemoveTrack = {},
                onClearUpcoming = {}, onMoreSongs = {}, loadingMore = false,
                onToggleShuffle = {}, onCycleRepeat = {}, onPlayPause = {}, onNext = {},
                onSheetDragDelta = {}, onSheetRelease = {}, onClose = {}
            )
            PlaybackPreview.LYRICS -> LyricsOverlayView(
                mediaItem = items.first(), lyricsData = remember { LyricsData(syncedLyrics = "[00:00]Breeze") },
                lines = remember { List(8) { LyricLine(it * 3000L, text = "Breeze") } },
                isLoading = false, isPlaying = false, sheetProgressProvider = { progress.floatValue }, isBuffering = false,
                positionMsProvider = { 1500L }, durationMs = 180_000L,
                showTranslation = false, isTranslating = false, isVisible = false,
                onSeekFraction = {}, onSeekMs = {}, onPlayPause = {}, onNext = {}, onPrevious = {},
                onToggleTranslation = {}, onRefresh = {}, splitPlayer = split,
                onSheetDragDelta = {}, onSheetRelease = {}, onClose = {}
            )
        }
    }
}
