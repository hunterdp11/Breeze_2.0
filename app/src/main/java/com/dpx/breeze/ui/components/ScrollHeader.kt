package com.dpx.breeze.ui.components

import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlin.math.ceil
import kotlin.math.min

// Keep the status inset in the scrolling content so the first row starts at
// the same position, then slides underneath the status icons.
@Composable
private fun headerInsets(underStatusBar: Boolean, padding: PaddingValues): Pair<Dp, PaddingValues> {
    if (!underStatusBar) return 0.dp to padding
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val direction = LocalLayoutDirection.current
    return top to PaddingValues(
        start = padding.calculateStartPadding(direction),
        end = padding.calculateEndPadding(direction),
        top = padding.calculateTopPadding() + top,
        bottom = padding.calculateBottomPadding()
    )
}

internal fun scrollGutter(viewport: Float, limit: Float) = ((viewport - limit) / 2f).coerceAtLeast(0f)

// Place the side gutters inside the scrollable so a drag in either margin
// reaches the same list, fling and nested scroll chain as a drag on a row.
@Composable
private fun ScrollViewport(
    modifier: Modifier,
    padding: PaddingValues,
    limit: Dp?,
    content: @Composable (Modifier, PaddingValues) -> Unit
) {
    if (limit == null) {
        content(modifier, padding)
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gutter = scrollGutter(maxWidth.value, limit.value).dp
        val direction = LocalLayoutDirection.current
        content(Modifier.fillMaxWidth(), PaddingValues(
            start = padding.calculateStartPadding(direction) + gutter,
            end = padding.calculateEndPadding(direction) + gutter,
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding()
        ))
    }
}

/** @author DpX9 */
@Composable
internal fun BreezeLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    underStatusBar: Boolean = false,
    headerHeight: Dp = 0.dp,
    maxContentWidth: Dp? = null,
    previewHeader: (() -> Boolean)? = null,
    content: LazyListScope.() -> Unit
) {
    val behind = underStatusBar && headerGlassEnabled()
    val (inset, padding) = headerInsets(behind, contentPadding)
    val base = if (underStatusBar && !behind) modifier.statusBarsPadding() else modifier
    ScrollViewport(base, padding, maxContentWidth) { viewport, gutters ->
        LazyColumn(viewport.scrollHeader(state, headerHeight + inset, previewHeader), state, gutters,
            verticalArrangement = verticalArrangement, horizontalAlignment = horizontalAlignment, content = content)
    }
}

@Composable
internal fun BreezeLazyGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    underStatusBar: Boolean = false,
    maxContentWidth: Dp? = null,
    headerHeight: Dp = 0.dp,
    content: LazyGridScope.() -> Unit
) {
    val behind = underStatusBar && headerGlassEnabled()
    val (inset, padding) = headerInsets(behind, contentPadding)
    val base = if (underStatusBar && !behind) modifier.statusBarsPadding() else modifier
    ScrollViewport(base, padding, maxContentWidth) { viewport, gutters ->
        LazyVerticalGrid(columns, viewport.scrollHeader(state, headerHeight + inset), state, gutters,
            verticalArrangement = verticalArrangement, horizontalArrangement = horizontalArrangement, content = content)
    }
}

@Composable
internal fun Modifier.breezeVerticalScroll(state: ScrollState, maxContentWidth: Dp? = null): Modifier {
    val viewport = scrollHeader(state, 0.dp).verticalScroll(state)
    return if (maxContentWidth == null) viewport else viewport.wrapContentWidth()
        .widthIn(max = maxContentWidth).fillMaxWidth()
}

@Composable
private fun headerGlassEnabled() = BreezeTheme.glassEnabled && !BreezeTheme.batterySaver

@Composable
private fun Modifier.scrollHeader(state: ScrollableState, overlap: Dp, preview: (() -> Boolean)? = null): Modifier {
    if (!headerGlassEnabled()) return this
    val color = BreezeTheme.colors.scaffoldBg
    val frost = remember { if (Build.VERSION.SDK_INT >= 31) HeaderRenderer() else null }
    return drawWithCache {
        val edge = min(size.height * .45f, overlap.toPx() + 24.dp.toPx()).coerceAtLeast(1f)
        val ramp = 28.dp.toPx()
        val amount = derivedStateOf {
            val distance = when (state) {
                is LazyListState -> if (state.firstVisibleItemIndex > 0) ramp else state.firstVisibleItemScrollOffset.toFloat()
                is LazyGridState -> if (state.firstVisibleItemIndex > 0) ramp else state.firstVisibleItemScrollOffset.toFloat()
                is ScrollState -> state.value.toFloat()
                else -> if (state.canScrollBackward) ramp else 0f
            }
            headerFraction(distance, ramp)
        }
        val tint = Brush.verticalGradient(listOf(color.copy(alpha = .64f), Color.Transparent), endY = edge)
        onDrawWithContent {
            // Exercise the actual strip at device resolution under the setup
            // cover. The list and its saved scroll position never move.
            val strength = if (preview?.invoke() == true) 1f else amount.value
            if (strength <= 0f || size.minDimension < 2f) drawContent()
            else if (Build.VERSION.SDK_INT >= 31 && frost != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                frost.draw(this, edge, strength, color.toArgb())
            } else {
                drawContent()
                drawRect(tint, alpha = strength)
            }
        }
    }
}

internal fun headerSampleScale(width: Int) = min(.40f, 360f / width.coerceAtLeast(1))

internal fun headerFraction(distance: Float, ramp: Float): Float {
    val t = (distance / ramp.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// The list records once. The second display list references only the top
// strip at reduced resolution. No bitmap capture or full-window blur.
@RequiresApi(31)
private class HeaderRenderer {
    private val holder = CanvasHolder()
    private var source: RenderNode? = null
    private var band: RenderNode? = null
    private var previousColor = 0
    private var previousHeight = 0
    private var previousWidth = 0
    private var previousScale = 0f

    fun draw(scope: ContentDrawScope, edge: Float, amount: Float, color: Int) = with(scope) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        val list = source ?: RenderNode("Breeze list").also { source = it }
        list.setPosition(0, 0, w, h)
        val original = drawContext.canvas
        val recording = list.beginRecording(w, h)
        try {
            holder.drawInto(recording) {
                drawContext.canvas = this
                drawContent()
            }
        } finally {
            drawContext.canvas = original
            list.endRecording()
        }
        val canvas = original.nativeCanvas
        canvas.drawRenderNode(list)
        val scale = headerSampleScale(w)
        val width = ceil(w * scale).toInt()
        val height = ceil(edge * scale).toInt()
        val strip = band ?: RenderNode("Breeze header").also { band = it }
        if (!strip.hasDisplayList() || width != previousWidth || height != previousHeight || color != previousColor || scale != previousScale) {
            previousScale = scale
            previousWidth = width
            previousHeight = height
            previousColor = color
            val radius = (5.dp.toPx() * scale).coerceIn(1.5f, 7f)
            val padded = height + ceil(radius * 2f).toInt()
            strip.setPosition(0, 0, width, padded)
            val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
            val fadeStart = (height - 32.dp.toPx() * scale).coerceAtLeast(0f)
            val mask = LinearGradient(0f, fadeStart, 0f, height.toFloat(),
                intArrayOf(0xffffffff.toInt(), 0xf5ffffff.toInt(), 0x80ffffff.toInt(), 0x00ffffff),
                floatArrayOf(0f, .24f, .72f, 1f), Shader.TileMode.CLAMP)
            strip.setRenderEffect(RenderEffect.createBlendModeEffect(blur,
                RenderEffect.createShaderEffect(mask), BlendMode.DST_IN))
            val rec = strip.beginRecording(width, padded)
            try {
                rec.clipRect(0, 0, width, padded)
                rec.drawColor(android.graphics.Color.argb(190, android.graphics.Color.red(color),
                    android.graphics.Color.green(color), android.graphics.Color.blue(color)))
                rec.scale(scale, scale)
                rec.drawRenderNode(list)
            } finally { strip.endRecording() }
        }
        strip.alpha = amount
        val save = canvas.save()
        canvas.clipRect(0f, 0f, size.width, edge)
        canvas.scale(1f / scale, 1f / scale)
        canvas.drawRenderNode(strip)
        canvas.restoreToCount(save)
    }
}
