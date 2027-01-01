package com.dpx.breeze.ui.components

import com.dpx.breeze.R
import com.dpx.breeze.uiText

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.screens.bouncyPress
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlin.math.abs

@Immutable
internal data class MiniPlayerStyle(
    val surfaceColor: Color,
    val borderColor: Color,
    val transportPillBg: Color,
    val transportPillBorder: Color,
    val accentColor: Color,
    val readableAccent: Color,
    val onAccent: Color
)

@Composable
internal fun rememberMiniPlayerStyle(): MiniPlayerStyle {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val accentColor = palette.primary
    val readableAccent = lerp(BreezeTheme.accentText, colors.textPrimary, if (colors.isDark) 0.45f else 0.32f)
    return remember(accentColor, readableAccent, colors.isDark, colors.isAmoled) {
        val onAccent = if (accentColor.luminance() > 0.56f) Color(0xFF0A0B10) else Color.White
        val surfaceColor = when {
            colors.isAmoled -> Color(0xFF0E0E15)
            colors.isDark -> Color(0xFF161724)
            else -> Color(0xFFFFFFFF)
        }
        val baseBorder = when {
            colors.isAmoled -> Color(0xFF202230)
            colors.isDark -> Color(0xFF282B3E)
            else -> Color(0xFFE2E8F0)
        }
        val borderColor = lerp(baseBorder, accentColor, if (colors.isDark) 0.24f else 0.16f)
        val transportPillBg = when {
            colors.isAmoled -> Color(0xFF191A24).copy(alpha = 0.56f)
            colors.isDark -> Color.White.copy(alpha = 0.085f)
            else -> Color.Black.copy(alpha = 0.05f)
        }
        val transportPillBorder = when {
            colors.isAmoled -> Color.White.copy(alpha = 0.14f)
            colors.isDark -> Color.White.copy(alpha = 0.16f)
            else -> Color.Black.copy(alpha = 0.07f)
        }
        MiniPlayerStyle(
            surfaceColor = surfaceColor,
            borderColor = borderColor,
            transportPillBg = transportPillBg,
            transportPillBorder = transportPillBorder,
            accentColor = accentColor,
            readableAccent = readableAccent,
            onAccent = onAccent
        )
    }
}

@Composable
fun MiniPlayer(
    mediaItem: MediaItem,
    isPlaying: Boolean,
    isBarsAnimating: Boolean = isPlaying,
    isBuffering: Boolean = false,
    isLiked: Boolean = false,
    backdropState: BreezeGlassBackdropState? = null,
    expandProgressProvider: () -> Float = { 0f },
    hideArtworkProvider: () -> Boolean = { false },
    hideTransportProvider: () -> Boolean = { false },
    hideMetadataProvider: () -> Boolean = { false },
    onContainerPositioned: (LayoutCoordinates, State<Float>) -> Unit = { _, _ -> },
    onArtworkPositioned: (LayoutCoordinates) -> Unit = {},
    onTitlePositioned: (LayoutCoordinates) -> Unit = {},
    onArtistPositioned: (LayoutCoordinates) -> Unit = {},
    onBarsPositioned: (LayoutCoordinates) -> Unit = {},
    onHeartPositioned: (LayoutCoordinates) -> Unit = {},
    onPrevPositioned: (LayoutCoordinates) -> Unit = {},
    onPlayPositioned: (LayoutCoordinates) -> Unit = {},
    onNextPositioned: (LayoutCoordinates) -> Unit = {},
    onExpandDragStart: () -> Unit = {},
    onExpandDragDelta: (dy: Float) -> Unit = {},
    onExpandDragEnd: (velocityY: Float) -> Unit = {},
    onExpandDragCancel: () -> Unit = {},
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit,
    onToggleLike: () -> Unit = {},
    onClose: () -> Unit,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val batterySaver = BreezeTheme.batterySaver
    val style = rememberMiniPlayerStyle()
    val surfaceColor = style.surfaceColor
    val borderColor = style.borderColor
    val useGlassSurface = backdropState != null && BreezeTheme.glassEnabled

    val glassTintColor = if (useGlassSurface) Color.Transparent else surfaceColor
    val glassRimBrush = remember(colors.isDark, useGlassSurface, borderColor) {
        if (!useGlassSurface) {
            Brush.linearGradient(listOf(borderColor, borderColor))
        } else if (colors.isDark) {
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.26f),
                0.5f to Color.White.copy(alpha = 0.06f),
                1.0f to Color.White.copy(alpha = 0.18f)
            )
        } else {
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.96f),
                0.5f to Color(0xFF09090B).copy(alpha = 0.14f),
                1.0f to Color.White.copy(alpha = 0.80f)
            )
        }
    }

    val containerInteraction = remember { MutableInteractionSource() }

    var dragX by remember(mediaItem.id) { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val animDragXState = animateFloatAsState(
        targetValue = dragX,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "mini_drag_x"
    )
    val animDragYState = animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "mini_drag_y"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
            .graphicsLayer {
                val expandP = expandProgressProvider()
                if (expandP > 0.0005f) {
                    alpha = 0f
                } else {
                    val dy = animDragYState.value
                    scaleX = 1f
                    scaleY = 1f
                    translationX = 0f
                    translationY = dy
                    alpha = if (dy > 0f) (1f - dy / 110f).coerceIn(0.25f, 1f) else 1f
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (batterySaver) 0.dp else if (colors.isDark) 12.dp else 8.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.40f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.50f else 0.16f)
                )
            .pointerInput(mediaItem.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        if (expandProgressProvider() > 0.02f) return@detectHorizontalDragGestures
                        change.consume()
                        dragX = (dragX + dragAmount).coerceIn(-96f, 96f)
                    },
                    onDragEnd = {
                        when {
                            dragX <= -54f -> onNext()
                            dragX >= 54f -> onPrevious()
                        }
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f }
                )
            }
            .pointerInput(mediaItem.id) {
                val velocityTracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var dragMode = 0 // 1 = expand up, -1 = dismiss down
                    val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                        if (abs(over) > 0f) {
                            change.consume()
                            dragMode = if (over < 0f) 1 else -1
                        }
                    }
                    if (drag != null && dragMode != 0) {
                        velocityTracker.addPosition(drag.uptimeMillis, drag.position)
                        if (dragMode == 1) {
                            onExpandDragStart()
                            val completed = verticalDrag(drag.id) { change ->
                                val dy = change.positionChange().y
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                if (dy != 0f) {
                                    change.consume()
                                    onExpandDragDelta(dy)
                                }
                            }
                            if (completed) {
                                onExpandDragEnd(velocityTracker.calculateVelocity().y)
                            } else {
                                onExpandDragCancel()
                            }
                        } else {
                            val completed = verticalDrag(drag.id) { change ->
                                val dy = change.positionChange().y
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                if (dy != 0f) {
                                    change.consume()
                                    dragY = (dragY + dy).coerceIn(0f, 100f)
                                }
                            }
                            val velY = if (completed) velocityTracker.calculateVelocity().y else 0f
                            if (completed && (dragY >= 46f || velY > 550f)) {
                                onClose()
                            }
                            dragY = 0f
                        }
                    }
                }
            }
            .clip(CircleShape)
            .let { mod ->
                if (backdropState != null) {
                    mod.breezeClearGlass(
                        state = backdropState,
                        enabled = useGlassSurface,
                        tintColor = glassTintColor,
                        playerGlass = true,
                        isDark = colors.isDark,
                    )
                } else {
                    mod.background(surfaceColor)
                }
            }
            .border(0.75.dp, glassRimBrush, CircleShape)
            .liquidHighlights(
                enabled = useGlassSurface,
                dark = colors.isDark,
                intensity = { abs(animDragXState.value) / 48f },
                travel = { animDragXState.value / 80f }
            )
            .clickable(
                interactionSource = containerInteraction,
                indication = null,
                onClick = onClick
            )
        ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { onContainerPositioned(it, animDragYState) }
        ) {
            MiniPlayerCapsuleBody(
                mediaItem = mediaItem,
                isPlaying = isPlaying,
                isBarsAnimating = isBarsAnimating,
                isBuffering = isBuffering,
                isLiked = isLiked,
                style = style,
                horizontalDragProvider = { animDragXState.value },
                hideArtworkProvider = hideArtworkProvider,
                hideTransportProvider = hideTransportProvider,
                hideMetadataProvider = hideMetadataProvider,
                modifier = Modifier.graphicsLayer {
                    alpha = if (expandProgressProvider() > 0.0005f) 0f else 1f
                },
                onArtworkPositioned = onArtworkPositioned,
                onTitlePositioned = onTitlePositioned,
                onArtistPositioned = onArtistPositioned,
                onBarsPositioned = onBarsPositioned,
                onHeartPositioned = onHeartPositioned,
                onPrevPositioned = onPrevPositioned,
                onPlayPositioned = onPlayPositioned,
                onNextPositioned = onNextPositioned,
                onPlayPause = onPlayPause,
                onPrevious = onPrevious,
                onNext = onNext,
                onToggleLike = onToggleLike
            )
        }
    }
    }
}

/**
 * Minimal, stable 3-bar studio soundwave glyph for MiniPlayer.
 * Zero infinite animations, zero phase jumps, and zero allocations during open/close morphs.
 */
@Composable
internal fun MiniEqualizerGlyph(
    color: Color,
    barWidth: Dp = 1.8.dp,
    maxHeight: Dp = 9.dp
) {
    val gapDp = 1.8.dp
    val totalWidth = barWidth * 3 + gapDp * 2
    Canvas(modifier = Modifier.size(width = totalWidth, height = maxHeight)) {
        val bw = barWidth.toPx()
        val gap = gapDp.toPx()
        val cr = CornerRadius(bw * 0.5f, bw * 0.5f)
        val h1 = size.height * 0.52f
        val h2 = size.height * 0.96f
        val h3 = size.height * 0.64f
        drawRoundRect(color = color, topLeft = Offset(0f, (size.height - h1) * 0.5f), size = Size(bw, h1), cornerRadius = cr)
        drawRoundRect(color = color, topLeft = Offset(bw + gap, (size.height - h2) * 0.5f), size = Size(bw, h2), cornerRadius = cr)
        drawRoundRect(color = color, topLeft = Offset((bw + gap) * 2f, (size.height - h3) * 0.5f), size = Size(bw, h3), cornerRadius = cr)
    }
}

/**
 * Interior chrome (track metadata, favorite heart, transport pill housing, progress line) rendered inside the
 * expanding morph pill in [MainActivity] so MiniPlayer fades cleanly without a second surface pop.
 */
@Composable
internal fun MiniPlayerMorphChrome(
    mediaItem: MediaItem,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isLiked: Boolean,
    hideArtworkProvider: () -> Boolean,
    hideHeartProvider: () -> Boolean = { false },
    hideTransportProvider: () -> Boolean,
    hideMetadataProvider: () -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    val style = rememberMiniPlayerStyle()
    Box(modifier = modifier.fillMaxWidth()) {
        MiniPlayerCapsuleBody(
            mediaItem = mediaItem,
            isPlaying = isPlaying,
            isBarsAnimating = false,
            isBuffering = isBuffering,
            isLiked = isLiked,
            style = style,
            horizontalDragProvider = { 0f },
            hideArtworkProvider = hideArtworkProvider,
            hideHeartProvider = hideHeartProvider,
            hideTransportProvider = hideTransportProvider,
            hideMetadataProvider = hideMetadataProvider,
            interactive = false
        )
    }
}

internal val MiniPlayerTitleStyle = TextStyle(
    shadow = androidx.compose.ui.graphics.Shadow.None,
    fontSize = 14.sp,
    lineHeight = (28f * (14f / 21.5f)).sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.29).sp
)

internal val MiniPlayerArtistStyle = TextStyle(
    fontSize = 11.8.sp,
    lineHeight = (20f * (11.8f / 15f)).sp,
    fontWeight = FontWeight.Medium
)

@Composable
private fun MiniPlayerCapsuleBody(
    mediaItem: MediaItem,
    isPlaying: Boolean,
    isBarsAnimating: Boolean,
    isBuffering: Boolean,
    isLiked: Boolean,
    style: MiniPlayerStyle,
    horizontalDragProvider: () -> Float,
    hideArtworkProvider: () -> Boolean,
    hideHeartProvider: () -> Boolean = { false },
    hideTransportProvider: () -> Boolean,
    hideMetadataProvider: () -> Boolean = { false },
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onArtworkPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onTitlePositioned: ((LayoutCoordinates) -> Unit)? = null,
    onArtistPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onBarsPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onHeartPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onPrevPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onPlayPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onNextPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onPlayPause: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onToggleLike: () -> Unit = {}
) {
    val colors = BreezeTheme.colors
    val accentColor = style.accentColor
    val readableAccent = style.readableAccent
    val onAccent = style.onAccent

    // Keep bright page content from lighting the text. This stays behind both
    // the docked text and the shared title as the capsule starts expanding.
    val readability = if (!BreezeTheme.glassEnabled) Modifier else Modifier.drawWithCache {
        val ink = if (colors.isDark) Color.Black else Color.White
        // The row stays short while the lens grows. Fade to transparent before
        // every row edge so no strip appears when the lens exposes it.
        val center = Offset(size.width * 0.35f, size.height * 0.5f)
        val radius = center.y.coerceAtLeast(1f)
        val spread = (size.width * 0.335f / radius).coerceAtLeast(0.01f)
        val wash = Brush.radialGradient(
            0f to ink.copy(alpha = 0.40f),
            0.52f to ink.copy(alpha = 0.38f),
            0.72f to ink.copy(alpha = 0.26f),
            0.90f to ink.copy(alpha = 0.05f),
            1f to ink.copy(alpha = 0f),
            center = center,
            radius = radius
        )
        onDrawBehind {
            scale(scaleX = spread, scaleY = 1f, pivot = center) {
                drawCircle(wash, radius = radius, center = center)
            }
        }
    }
    Box(modifier = modifier.fillMaxWidth().then(readability)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.2.dp)
                .height(64.dp)
                .padding(start = 9.dp, end = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        // Stay inside the artwork inset and the gap before the like button.
                        translationX = (horizontalDragProvider() / 96f).coerceIn(-1f, 1f) * 6.dp.toPx()
                    }
            ) {
                Surface(
                    modifier = Modifier
                        .size(46.dp)
                        .let { mod -> if (onArtworkPositioned != null) mod.onGloballyPositioned(onArtworkPositioned) else mod }
                        .graphicsLayer {
                            alpha = if (hideArtworkProvider()) 0f else 1f
                        },
                    shape = CircleShape,
                    color = colors.elevatedSurfaceBg,
                    border = BorderStroke(
                        1.1.dp,
                        if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFE2E8F0)
                    )
                ) {
                    AlbumImage(
                        model = mediaItem.artUri,
                        contentDescription = uiText(R.string.ui_album_art),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(11.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            alpha = if (hideMetadataProvider()) 0f else 1f
                        },
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = mediaItem.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = colors.textPrimary,
                        style = LocalTextStyle.current.merge(MiniPlayerTitleStyle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { mod -> if (onTitlePositioned != null) mod.onGloballyPositioned(onTitlePositioned) else mod }
                    )
                    Spacer(modifier = Modifier.height(2.5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isPlaying) {
                            Box(
                                modifier = Modifier.let { mod ->
                                    if (onBarsPositioned != null) mod.onGloballyPositioned(onBarsPositioned) else mod
                                }
                            ) {
                                MiniEqualizerGlyph(
                                    color = readableAccent,
                                    barWidth = 1.8.dp,
                                    maxHeight = 9.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = mediaItem.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isPlaying) readableAccent else colors.textSecondary.copy(alpha = 0.88f),
                            style = LocalTextStyle.current.merge(MiniPlayerArtistStyle),
                            modifier = Modifier
                                .weight(1f)
                                .let { mod -> if (onArtistPositioned != null) mod.onGloballyPositioned(onArtistPositioned) else mod }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .size(width = 34.dp, height = 46.dp)
                    .clip(CircleShape)
                    .let { mod -> if (interactive) mod.bouncyPress(onClick = onToggleLike) else mod },
                contentAlignment = Alignment.Center
            ) {
                TrackHeart(mediaItem.id, isLiked,
                    tint = if (isLiked) Color(0xFFFF3B6B) else colors.textSecondary.copy(alpha = 0.88f),
                    modifier = Modifier.size(19.dp)
                        .let { mod -> if (onHeartPositioned != null) mod.onGloballyPositioned(onHeartPositioned) else mod }
                        .graphicsLayer { alpha = if (hideHeartProvider()) 0f else 1f }
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            val saver = !BreezeTheme.glassEnabled
            Surface(
                shape = CircleShape,
                color = if (saver) style.transportPillBg else Color.Transparent,
                border = if (saver) BorderStroke(0.85.dp, style.transportPillBorder) else null
            ) {
                Row(
                    modifier = Modifier.then(rememberControlGlass()).padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 44.dp)
                            .clip(CircleShape)
                            .drawBehind {
                                val strength = (horizontalDragProvider() / 54f).coerceIn(0f, 1f)
                                if (strength > 0f && !hideTransportProvider()) {
                                    drawCircle(readableAccent.copy(alpha = .23f * strength), 16.dp.toPx())
                                }
                            }
                            .let { mod -> if (interactive) mod.bouncyPress(onClick = onPrevious) else mod },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = uiText(R.string.ui_previous),
                            tint = colors.textPrimary.copy(alpha = 0.90f),
                            modifier = Modifier
                                .size(23.dp)
                                .let { mod -> if (onPrevPositioned != null) mod.onGloballyPositioned(onPrevPositioned) else mod }
                                .graphicsLayer {
                                    alpha = if (hideTransportProvider()) 0f else 1f
                                }
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .size(42.dp)
                            .let { mod -> if (onPlayPositioned != null) mod.onGloballyPositioned(onPlayPositioned) else mod }
                            .graphicsLayer {
                                alpha = if (hideTransportProvider()) 0f else 1f
                            }
                            .let { mod -> if (interactive) mod.bouncyPress(onClick = onPlayPause) else mod },
                        shape = CircleShape,
                        color = accentColor
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    color = onAccent,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(17.dp)
                                )
                            } else {
                                BreezePlaybackGlyph(
                                    isPlaying, Icons.Rounded.Pause, onAccent,
                                    modifier = Modifier.size(24.dp), logoFraction = 22f / 24f
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 44.dp)
                            .clip(CircleShape)
                            .drawBehind {
                                val strength = (-horizontalDragProvider() / 54f).coerceIn(0f, 1f)
                                if (strength > 0f && !hideTransportProvider()) {
                                    drawCircle(readableAccent.copy(alpha = .23f * strength), 16.dp.toPx())
                                }
                            }
                            .let { mod -> if (interactive) mod.bouncyPress(onClick = onNext) else mod },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = uiText(R.string.ui_next_alt),
                            tint = colors.textPrimary.copy(alpha = 0.90f),
                            modifier = Modifier
                                .size(23.dp)
                                .let { mod -> if (onNextPositioned != null) mod.onGloballyPositioned(onNextPositioned) else mod }
                                .graphicsLayer {
                                    alpha = if (hideTransportProvider()) 0f else 1f
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MiniProgressLight(
    accent: Color,
    dark: Boolean,
    glow: Boolean,
    progress: () -> Float,
    modifier: Modifier
) {
    Spacer(
        modifier.fillMaxWidth().padding(horizontal = 32.dp).height(32.dp)
            .graphicsLayer()
            .drawWithCache {
                // The layer straddles the capsule border, including during the gesture fade.
                val line = 3.2.dp.toPx()
                val y = (size.height - line) * 0.5f
                val fill = lerp(accent, Color.White, if (dark) 0.42f else 0.07f)
                val trail = if (glow) MeteorTrail(this, fill, dark) else null
                val start = Offset(0f, y)
                onDrawBehind {
                    val x = size.width * progress().coerceIn(0f, 1f)
                    if (x <= 0f) return@onDrawBehind
                    drawLine(fill, start, Offset(x, y), line, StrokeCap.Round)
                    trail?.draw(this, x, y, line)
                }
            }
    )
}
