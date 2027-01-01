package com.dpx.breeze.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.dpx.breeze.ui.theme.BreezeTheme
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Non-destructive 120fps depth-parallax stack between a persistent base page (e.g. Playlists, Library, Settings)
 * and a pushed detail page. Keeps [baseContent] alive underneath so closing never triggers re-layout
 * or loses scroll position, and supports smooth 1:1 left-edge swipe back.
 */
@Composable
internal fun BreezeDetailStack(
    artwork: ArtworkMotion? = null,
    showDetail: Boolean,
    prepareDetail: Boolean = false,
    onSwipeBack: () -> Unit,
    baseContent: @Composable () -> Unit,
    detailContent: @Composable () -> Unit
) {
    var isDetailMounted by remember { mutableStateOf(showDetail) }
    val batterySaver = BreezeTheme.batterySaver
    val progress = remember { Animatable(if (showDetail) 1f else 0f) }
    var containerWidthPx by remember { mutableFloatStateOf(1080f) }
    var pendingExitVelocity by remember { mutableFloatStateOf(0f) }
    var isDraggingBack by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentOnBack by rememberUpdatedState(onSwipeBack)

    if (showDetail) {
        isDetailMounted = true
    }

    BackHandler(enabled = showDetail) {
        currentOnBack()
    }

    LaunchedEffect(showDetail, batterySaver) {
        if (!showDetail || batterySaver) artwork?.clear()
        if (batterySaver) {
            pendingExitVelocity = 0f
            progress.snapTo(if (showDetail) 1f else 0f)
            isDetailMounted = showDetail
            return@LaunchedEffect
        }
        if (showDetail) {
            pendingExitVelocity = 0f
            if (progress.value <= 0.001f) {
                // Settle 2 vsync frames so detail composition, layout & initial image binds finish before sliding
                withFrameNanos { }
                withFrameNanos { }
            }
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.90f,
                    stiffness = 460f,
                    visibilityThreshold = 0.0004f
                )
            )
            artwork?.clear()
        } else if (isDetailMounted) {
            val relVel = pendingExitVelocity
            pendingExitVelocity = 0f
            if (relVel < 0f) {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.98f,
                        stiffness = 680f,
                        visibilityThreshold = 0.002f
                    ),
                    initialVelocity = relVel
                )
            } else {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 245,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                    )
                )
            }
            isDetailMounted = false
        }
    }

    val edgeZonePx = with(LocalDensity.current) { 36.dp.toPx() }
    val detailEnterOrigin = remember { TransformOrigin(0.58f, 0.5f) }
    // Exercise the full viewport under the opaque base during the existing
    // two settling frames. A translated page only renders its leading edge.
    val covered by remember { derivedStateOf { progress.value == 0f && !isDraggingBack } }
    val baseVisible by remember { derivedStateOf { progress.value < 0.999f || isDraggingBack } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                if (sz.width > 0) containerWidthPx = sz.width.toFloat()
            }
    ) {
        // Persistent Base Layer (zero stencil-clip offscreen overhead; pure GPU matrix depth-recess)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent { if (baseVisible) drawContent() }
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    if (p >= 0.999f && !isDraggingBack) {
                        translationX = -10_000f
                        alpha = 0f
                    } else if (p > 0.002f) {
                        val s = lerp(1f, 0.948f, p)
                        scaleX = s
                        scaleY = s
                        translationX = -p * size.width * 0.10f
                        // Keep alpha at 1f to avoid allocating a full-screen offscreen layer;
                        // the scrim overlay above handles the depth darkening identically.
                        alpha = 1f
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        alpha = 1f
                    }
                }
        ) {
            baseContent()
        }

        // Complete placement (including text and cover coordinates) while idle.
        // A page outside the viewport cannot intercept taps on the grid.
        if (isDetailMounted || prepareDetail) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = if (p <= 0.002f || p >= 0.999f) 0f else p * 0.48f
                    }
                    .background(Color.Black)
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (covered) -1f else 0f)
                    .then(if (!isDetailMounted) Modifier.clearAndSetSemantics { } else Modifier)
                    .layout { measurable, constraints ->
                        val page = measurable.measure(constraints)
                        layout(page.width, page.height) {
                            page.place(if (isDetailMounted) 0 else -2 * page.width, 0)
                        }
                    }
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        translationX = if (covered) 0f else (1f - p) * (size.width + 24.dp.toPx())
                        val s = lerp(0.97f, 1f, p)
                        scaleX = s
                        scaleY = s
                        transformOrigin = detailEnterOrigin
                        alpha = 1f
                    }
                    .then(artwork?.viewport() ?: Modifier)
                    .edgeSwipeBackGesture(
                        enabled = showDetail,
                        edgeZonePx = edgeZonePx,
                        widthProvider = { containerWidthPx },
                        progressProvider = { progress.value },
                        onDragStart = { isDraggingBack = true },
                        onDragProgress = { next ->
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                progress.snapTo(next)
                            }
                        },
                        onDragRelease = { shouldDismiss, releaseVelocity ->
                            isDraggingBack = false
                            if (shouldDismiss) {
                                pendingExitVelocity = releaseVelocity
                                currentOnBack()
                            } else {
                                scope.launch {
                                    progress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.88f,
                                            stiffness = 460f,
                                            visibilityThreshold = 0.0005f
                                        ),
                                        initialVelocity = releaseVelocity
                                    )
                                }
                            }
                        }
                    )
            ) {
                if (artwork == null) detailContent()
                else androidx.compose.runtime.CompositionLocalProvider(LocalArtworkMotion provides artwork, content = detailContent)

                // Elevated left-edge depth shadow ribbon while transitioning
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val p = progress.value.coerceIn(0f, 1f)
                            translationX = -24.dp.toPx()
                            alpha = if (p > 0.01f && p < 0.995f) 1f else 0f
                        }
                        .background(
                            Brush.horizontalGradient(
                                0.0f to Color.Transparent,
                                0.55f to Color.Black.copy(alpha = 0.10f),
                                1.0f to Color.Black.copy(alpha = 0.28f)
                            )
                        )
                )
            }
        }
        artwork?.Overlay(this) { progress.value }
    }
}

/**
 * High-craft GPU push overlay for root-hosted detail screens (View All, Smart Mixes, Equalizer).
 */
@Composable
internal fun BreezePushOverlay(
    visible: Boolean,
    onSwipeBack: () -> Unit,
    modifier: Modifier = Modifier,
    prepare: Boolean = false,
    coveredStartup: StartupFrames? = null,
    isolateViewport: Boolean = false,
    artwork: ArtworkMotion? = null,
    slide: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>? = null,
    content: @Composable () -> Unit
) {
    var isMounted by remember { mutableStateOf(visible) }
    val batterySaver = BreezeTheme.batterySaver
    val progress = slide ?: remember { Animatable(if (visible) 1f else 0f) }
    var containerWidthPx by remember { mutableFloatStateOf(1080f) }
    var pendingExitVelocity by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val currentOnBack by rememberUpdatedState(onSwipeBack)

    if (visible) {
        isMounted = true
    }

    LaunchedEffect(visible, batterySaver) {
        if (!visible || batterySaver) artwork?.clear()
        if (batterySaver) {
            pendingExitVelocity = 0f
            progress.snapTo(if (visible) 1f else 0f)
            isMounted = visible
            return@LaunchedEffect
        }
        if (visible) {
            pendingExitVelocity = 0f
            if (progress.value <= 0.001f) {
                withFrameNanos { }
                withFrameNanos { }
            }
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.90f,
                    stiffness = 460f,
                    visibilityThreshold = 0.0004f
                )
            )
            artwork?.clear()
        } else if (isMounted) {
            val relVel = pendingExitVelocity
            pendingExitVelocity = 0f
            if (relVel < 0f) {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.98f,
                        stiffness = 680f,
                        visibilityThreshold = 0.002f
                    ),
                    initialVelocity = relVel
                )
            } else {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 245,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                    )
                )
            }
            isMounted = false
        }
    }

    if (!isMounted && !prepare) return

    val edgeZonePx = with(LocalDensity.current) { 36.dp.toPx() }
    val pushEnterOrigin = remember { TransformOrigin(0.58f, 0.5f) }
    val hidden = prepare && !isMounted
    val busy = com.dpx.breeze.ui.screens.LocalCollectionBusy.current
    var recordViewport by remember { mutableStateOf(false) }
    var sample by remember { mutableStateOf<Float?>(null) }
    var recorded by remember { mutableStateOf(false) }
    // Only the opaque splash can expose the preview to the normal rendering
    // path. Clearing the cover immediately restores the offscreen placement.
    val preview = sample.takeIf { hidden && coveredStartup != null }
    LaunchedEffect(hidden, batterySaver, coveredStartup) {
        if (!hidden || batterySaver || recorded) return@LaunchedEffect
        if (coveredStartup != null) {
            try {
                coveredStartup.recordMix { position ->
                    sample = position
                    repeat(2) { withFrameNanos { } }
                }
                recorded = true
            } finally {
                sample = null
            }
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(320L)
        while (busy()) kotlinx.coroutines.delay(80L)
        try {
            recordViewport = true
            repeat(2) { withFrameNanos { } }
        } finally {
            recordViewport = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (hidden) Modifier.clearAndSetSemantics { } else Modifier)
            .then(if (hidden && preview == null) Modifier.zIndex(-2f)
                .drawWithContent {
                    // Keep hit testing off screen. Only the drawing moves behind
                    // the opaque tab, once the first batch of rows has settled.
                    if (recordViewport) translate(left = 2f * size.width) {
                        this@drawWithContent.drawContent()
                    }
                }
                .layout { measurable, constraints ->
                    val page = measurable.measure(constraints)
                    layout(page.width, page.height) { page.place(-2 * page.width, 0) }
                } else Modifier)
            .onSizeChanged { sz ->
                if (sz.width > 0) containerWidthPx = sz.width.toFloat()
            }
    ) {
        // Depth parallax scrim beneath overlay
        if (!batterySaver) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = preview ?: progress.value.coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = if (p <= 0.002f || p >= 0.999f) 0f else p * 0.36f
                    }
                    .background(Color.Black)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = preview ?: progress.value.coerceIn(0f, 1f)
                    translationX = if (hidden && preview == null) 0f else (1f - p) * (size.width + 24.dp.toPx())
                    val s = lerp(0.97f, 1f, p)
                    scaleX = s
                    scaleY = s
                    transformOrigin = pushEnterOrigin
                    alpha = 1f
                }
                .then(artwork?.viewport() ?: Modifier)
                .edgeSwipeBackGesture(
                    enabled = visible,
                    edgeZonePx = edgeZonePx,
                    widthProvider = { containerWidthPx },
                    progressProvider = { progress.value },
                    onDragStart = {},
                    onDragProgress = { next ->
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            progress.snapTo(next)
                        }
                    },
                    onDragRelease = { shouldDismiss, releaseVelocity ->
                        if (shouldDismiss) {
                            pendingExitVelocity = releaseVelocity
                            currentOnBack()
                        } else {
                            scope.launch {
                                progress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = 0.88f,
                                        stiffness = 460f,
                                        visibilityThreshold = 0.0005f
                                    ),
                                    initialVelocity = releaseVelocity
                                )
                            }
                        }
                    }
                )
        ) {
            if (isolateViewport && !batterySaver) {
                // Transform a single texture during travel. Keep the edge
                // shadow outside this layer so its overhang is never clipped.
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val moving = if (hidden) preview?.let { it < 1f } ?: recordViewport
                        else progress.value < 1f
                    compositingStrategy = if (moving) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                }) { content() }
            } else if (artwork == null) content()
            else androidx.compose.runtime.CompositionLocalProvider(LocalArtworkMotion provides artwork, content = content)

            Box(
                modifier = Modifier
                    .width(24.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val p = preview ?: progress.value.coerceIn(0f, 1f)
                        translationX = -24.dp.toPx()
                        alpha = if (p > 0.01f && p < 0.995f) 1f else 0f
                    }
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.10f),
                            1.0f to Color.Black.copy(alpha = 0.28f)
                        )
                    )
            )
        }
        artwork?.Overlay(this) { progress.value }
    }
}

private fun Modifier.edgeSwipeBackGesture(
    enabled: Boolean,
    edgeZonePx: Float,
    widthProvider: () -> Float,
    progressProvider: () -> Float,
    onDragStart: () -> Unit,
    onDragProgress: (Float) -> Unit,
    onDragRelease: (shouldDismiss: Boolean, releaseProgressVelocity: Float) -> Unit
): Modifier = pointerInput(enabled) {
    if (!enabled) return@pointerInput
    val velocityTracker = VelocityTracker()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.position.x > edgeZonePx) return@awaitEachGesture
        velocityTracker.resetTracking()
        velocityTracker.addPosition(down.uptimeMillis, down.position)
        var dragStarted = false
        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            if (over > 0f) {
                change.consume()
                dragStarted = true
            }
        }
        if (drag != null && dragStarted) {
            onDragStart()
            velocityTracker.addPosition(drag.uptimeMillis, drag.position)
            val completed = horizontalDrag(drag.id) { change ->
                val dx = change.positionChange().x
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                if (dx != 0f) {
                    change.consume()
                    val w = widthProvider().coerceAtLeast(1f)
                    val next = (progressProvider() - dx / w).coerceIn(0f, 1f)
                    onDragProgress(next)
                }
            }
            val w = widthProvider().coerceAtLeast(1f)
            val vx = if (completed) velocityTracker.calculateVelocity().x else 0f
            val shouldDismiss = vx > 520f || progressProvider() < 0.68f
            val releaseProgVel = -(vx / w)
            onDragRelease(
                shouldDismiss,
                if (shouldDismiss) releaseProgVel.coerceAtMost(0f) else releaseProgVel
            )
        }
    }
}
