package com.dpx.breeze.ui.components

import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline as AndroidOutline
import android.graphics.Paint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Shared hardware-accelerated backdrop bridge for Breeze's clear Liquid Glass navigation dock
 * and sliding magnifying tab droplet.
 *
 * @author DpX9
 */
@Stable
class BreezeGlassBackdropState {
    internal var enabled: Boolean = true
    internal var fallbackBgArgb: Int = 0xFF0A0C14.toInt()
    internal var sourceCoords: LayoutCoordinates? = null
    private val targets = CopyOnWriteArrayList<BreezeGlassTargetNode>()
    private val sources = CopyOnWriteArrayList<BreezeGlassSourceNode>()

    private val canvasHolder = androidx.compose.ui.graphics.CanvasHolder()
    private var sourceNodeAny: Any? = null
    internal var hasRecordedFrame: Boolean = false

    @RequiresApi(Build.VERSION_CODES.Q)
    internal fun obtainSourceNode(): RenderNode {
        val existing = sourceNodeAny as? RenderNode
        if (existing != null) return existing
        return RenderNode("breeze_glass_source").also {
            sourceNodeAny = it
        }
    }

    internal inline fun recordWithCanvas(
        nativeCanvas: android.graphics.Canvas,
        block: (Canvas) -> Unit
    ) {
        canvasHolder.drawInto(nativeCanvas) {
            block(this)
        }
    }

    internal fun registerTarget(node: BreezeGlassTargetNode) {
        if (!targets.contains(node)) {
            targets.add(node)
        }
    }

    internal fun unregisterTarget(node: BreezeGlassTargetNode) {
        targets.remove(node)
    }

    internal fun registerSource(node: BreezeGlassSourceNode) {
        if (!sources.contains(node)) {
            sources.add(node)
        }
    }

    internal fun unregisterSource(node: BreezeGlassSourceNode) {
        sources.remove(node)
    }

    internal fun notifySourceRedraw() {
        for (source in sources) {
            if (source.isAttached) {
                source.invalidateDraw()
            }
        }
    }

    internal fun notifyTargetRedraw() {
        for (target in targets) {
            if (target.isAttached) {
                target.invalidateDraw()
            }
        }
    }
}

@Composable
fun rememberBreezeGlassBackdrop(
    enabled: Boolean = true,
    fallbackBg: Color = Color(0xFF0A0C14)
): BreezeGlassBackdropState {
    val state = remember { BreezeGlassBackdropState() }
    val newBgArgb = fallbackBg.toArgb()
    val stateChanged = state.enabled != enabled || state.fallbackBgArgb != newBgArgb
    state.enabled = enabled
    state.fallbackBgArgb = newBgArgb
    if (stateChanged) {
        state.notifySourceRedraw()
        state.notifyTargetRedraw()
    }
    return state
}

fun Modifier.breezeGlassBackdropSource(
    state: BreezeGlassBackdropState
): Modifier = this.then(BreezeGlassSourceElement(state))

@Stable
data class BreezeGlassSampleTransform(
    val leftInSourcePx: Float,
    val topInSourcePx: Float,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f
)

@Stable
data class BreezeGlassCapsuleBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radiusPx: Float
)

private const val CAPSULE_ZOOM = 0.17f

// Two opposing highlights travel along the actual capsule contour. Cache the
// path, paint and measure per size. Only the short visible segment changes.
internal fun Modifier.liquidHighlights(
    enabled: Boolean,
    dark: Boolean,
    intensity: () -> Float,
    travel: () -> Float
): Modifier = if (!enabled) this else drawWithCache {
    val inset = 1.15.dp.toPx()
    val w = size.width
    val h = size.height
    val r = (minOf(w, h) * 0.5f - inset).coerceAtLeast(0f)
    val contour = android.graphics.Path().apply {
        arcTo(inset, inset, inset + 2 * r, inset + 2 * r, 180f, 90f, true)
        lineTo(w - inset - r, inset)
        arcTo(w - inset - 2 * r, inset, w - inset, inset + 2 * r, 270f, 90f, false)
    }
    val measure = android.graphics.PathMeasure(contour, false)
    val length = measure.length
    val streak = android.graphics.Path()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    val haloWidth = 3.dp.toPx()
    val lineWidth = 1.15.dp.toPx()
    val glow = if (dark) 0xFF8DDBFF.toInt() else 0xFF5289B9.toInt()
    val warm = if (dark) 0xFFFFC4A4.toInt() else 0xFFBD8DA4.toInt()
    onDrawWithContent {
        drawContent()
        val energy = intensity().coerceIn(0f, 1f)
        if (energy > 0.002f && length > 0f) {
            val canvas = drawContext.canvas.nativeCanvas
            val span = minOf(length * 0.16f, r * 1.2f) * (0.62f + 0.38f * energy)
            val pos = length * 0.5f + travel().coerceIn(-1f, 1f) * (length * 0.5f - span)
            streak.rewind()
            measure.getSegment(pos - span, pos + span, streak, true)
            paint.color = glow
            paint.alpha = (92 * energy).toInt()
            paint.strokeWidth = haloWidth
            canvas.drawPath(streak, paint)
            canvas.save()
            canvas.rotate(180f, w * 0.5f, h * 0.5f)
            paint.color = warm
            paint.alpha = (72 * energy).toInt()
            canvas.drawPath(streak, paint)
            streak.rewind()
            measure.getSegment(pos - span * 0.59f, pos + span * 0.59f, streak, true)
            paint.color = android.graphics.Color.WHITE
            paint.strokeWidth = lineWidth
            paint.alpha = (165 * energy).toInt()
            canvas.drawPath(streak, paint)
            canvas.restore()
            paint.alpha = (240 * energy).toInt()
            canvas.drawPath(streak, paint)
        }
    }
}

// The dock, resting player and moving underlay share one optical profile.
internal fun Modifier.breezeClearGlass(
    state: BreezeGlassBackdropState,
    enabled: Boolean,
    tintColor: Color,
    isDark: Boolean,
    playerGlass: Boolean = false,
    sampleTransformProvider: (() -> BreezeGlassSampleTransform)? = null,
    capsuleBoundsProvider: (() -> BreezeGlassCapsuleBounds?)? = null
): Modifier = breezeLiquidGlassDockSurface(
    state = state,
    enabled = enabled,
    tintColor = tintColor,
    isDark = isDark,
    clearBackdrop = true,
    liquidCenter = true,
    blurRadius = if (playerGlass) 9.dp else 6.5.dp,
    refractionHeight = 14.dp,
    refractionAmount = (-15).dp,
    zoomAmount = CAPSULE_ZOOM,
    chromaticAberration = 0.085f,
    saturation = 1.21f,
    rimIntensity = if (isDark) 0.51f else 0.80f,
    fallbackColorOverride = when {
        !enabled -> tintColor.copy(alpha = 1f)
        isDark -> Color(0xAE262C36)
        else -> Color(0xBCF4F8FF)
    },
    sampleTransformProvider = sampleTransformProvider,
    capsuleBoundsProvider = capsuleBoundsProvider
)

fun Modifier.breezeLiquidGlassDockSurface(
    state: BreezeGlassBackdropState,
    enabled: Boolean,
    tintColor: Color,
    isDark: Boolean,
    clearBackdrop: Boolean = false,
    liquidCenter: Boolean = false,
    blurRadius: Dp = 6.dp,
    refractionHeight: Dp = 14.dp,
    refractionAmount: Dp = 22.dp,
    zoomAmount: Float = 0f,
    chromaticAberration: Float = 0.22f,
    saturation: Float = 1.38f,
    rimIntensity: Float? = null,
    useTranslucentFallback: Boolean = false,
    fallbackColorOverride: Color? = null,
    sampleTransformProvider: (() -> BreezeGlassSampleTransform)? = null,
    capsuleBoundsProvider: (() -> BreezeGlassCapsuleBounds?)? = null
): Modifier = this.then(
    BreezeGlassTargetElement(
        state = state,
        enabled = enabled,
        tintColor = tintColor,
        isDark = isDark,
        clearBackdrop = clearBackdrop,
        liquidCenter = liquidCenter,
        blurRadius = blurRadius,
        refractionHeight = refractionHeight,
        refractionAmount = refractionAmount,
        zoomAmount = zoomAmount,
        chromaticAberration = chromaticAberration,
        saturation = saturation,
        rimIntensity = rimIntensity,
        useTranslucentFallback = useTranslucentFallback,
        fallbackColorOverride = fallbackColorOverride,
        sampleTransformProvider = sampleTransformProvider,
        capsuleBoundsProvider = capsuleBoundsProvider
    )
)

private data class BreezeGlassSourceElement(
    val state: BreezeGlassBackdropState
) : ModifierNodeElement<BreezeGlassSourceNode>() {
    override fun create(): BreezeGlassSourceNode = BreezeGlassSourceNode(state)
    override fun update(node: BreezeGlassSourceNode) {
        node.state = state
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "breezeGlassBackdropSource"
    }
}

internal class BreezeGlassSourceNode(
    var state: BreezeGlassBackdropState
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    override fun onAttach() {
        state.registerSource(this)
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        state.sourceCoords = coordinates
    }

    override fun onDetach() {
        state.unregisterSource(this)
        state.sourceCoords = null
    }

    override fun ContentDrawScope.draw() {
        val native = drawContext.canvas.nativeCanvas
        if (!state.enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !native.isHardwareAccelerated) {
            state.hasRecordedFrame = false
            drawContent()
            return
        }

        val w = size.width.toInt().coerceAtLeast(1)
        val h = size.height.toInt().coerceAtLeast(1)
        val node = state.obtainSourceNode()
        val hadRecordedFrame = state.hasRecordedFrame && node.hasDisplayList()
        node.setPosition(0, 0, w, h)
        val rec = node.beginRecording(w, h)
        if (state.fallbackBgArgb != 0) {
            rec.drawColor(state.fallbackBgArgb)
        }

        val prevCanvas = drawContext.canvas
        try {
            state.recordWithCanvas(rec) { composeRec ->
                drawContext.canvas = composeRec
                drawContent()
            }
        } finally {
            drawContext.canvas = prevCanvas
            node.endRecording()
        }

        state.hasRecordedFrame = node.hasDisplayList()
        native.drawRenderNode(node)
        // Targets already hold a live RenderNode reference to srcNode. Only invalidate
        // when the source display list first becomes available; HWUI propagates updates
        // automatically on API 31+ without forcing an extra Compose draw pass every frame.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !hadRecordedFrame) {
            state.notifyTargetRedraw()
        }
    }
}

private data class BreezeGlassTargetElement(
    val state: BreezeGlassBackdropState,
    val enabled: Boolean,
    val tintColor: Color,
    val isDark: Boolean,
    val clearBackdrop: Boolean,
    val liquidCenter: Boolean,
    val blurRadius: Dp,
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val zoomAmount: Float,
    val chromaticAberration: Float,
    val saturation: Float,
    val rimIntensity: Float?,
    val useTranslucentFallback: Boolean,
    val fallbackColorOverride: Color?,
    val sampleTransformProvider: (() -> BreezeGlassSampleTransform)?,
    val capsuleBoundsProvider: (() -> BreezeGlassCapsuleBounds?)?
) : ModifierNodeElement<BreezeGlassTargetNode>() {
    override fun create(): BreezeGlassTargetNode = BreezeGlassTargetNode(
        state = state,
        enabled = enabled,
        tintColor = tintColor,
        isDark = isDark,
        clearBackdrop = clearBackdrop,
        liquidCenter = liquidCenter,
        blurRadius = blurRadius,
        refractionHeight = refractionHeight,
        refractionAmount = refractionAmount,
        zoomAmount = zoomAmount,
        chromaticAberration = chromaticAberration,
        saturation = saturation,
        rimIntensity = rimIntensity,
        useTranslucentFallback = useTranslucentFallback,
        fallbackColorOverride = fallbackColorOverride,
        sampleTransformProvider = sampleTransformProvider,
        capsuleBoundsProvider = capsuleBoundsProvider
    )

    override fun update(node: BreezeGlassTargetNode) {
        val changed = node.enabled != enabled ||
            node.isDark != isDark ||
            node.clearBackdrop != clearBackdrop || node.liquidCenter != liquidCenter ||
            node.blurRadius != blurRadius ||
            node.refractionHeight != refractionHeight ||
            node.refractionAmount != refractionAmount ||
            node.zoomAmount != zoomAmount ||
            node.chromaticAberration != chromaticAberration ||
            node.saturation != saturation ||
            node.rimIntensity != rimIntensity ||
            node.useTranslucentFallback != useTranslucentFallback
        if (node.state !== state) {
            node.state.unregisterTarget(node)
            node.state = state
        }
        node.enabled = enabled
        node.tintColor = tintColor
        node.isDark = isDark
        node.clearBackdrop = clearBackdrop
        node.liquidCenter = liquidCenter
        node.blurRadius = blurRadius
        node.refractionHeight = refractionHeight
        node.refractionAmount = refractionAmount
        node.zoomAmount = zoomAmount
        node.chromaticAberration = chromaticAberration
        node.saturation = saturation
        node.rimIntensity = rimIntensity
        node.useTranslucentFallback = useTranslucentFallback
        node.fallbackColorOverride = fallbackColorOverride
        node.sampleTransformProvider = sampleTransformProvider
        node.capsuleBoundsProvider = capsuleBoundsProvider
        state.registerTarget(node)
        if (changed) node.invalidateShaderEffect()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "breezeLiquidGlassDockSurface"
    }
}

internal class BreezeGlassTargetNode(
    var state: BreezeGlassBackdropState,
    var enabled: Boolean,
    var tintColor: Color,
    var isDark: Boolean,
    var clearBackdrop: Boolean,
    var liquidCenter: Boolean,
    var blurRadius: Dp,
    var refractionHeight: Dp,
    var refractionAmount: Dp,
    var zoomAmount: Float,
    var chromaticAberration: Float,
    var saturation: Float,
    var rimIntensity: Float?,
    var useTranslucentFallback: Boolean,
    var fallbackColorOverride: Color?,
    var sampleTransformProvider: (() -> BreezeGlassSampleTransform)?,
    var capsuleBoundsProvider: (() -> BreezeGlassCapsuleBounds?)?
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {

    private var lensNodeAny: Any? = null
    private var blurNodeAny: Any? = null
    private var outlineAny: Any? = null
    private var lensShaderAny: Any? = null
    private var hasAdaptiveContrast = false
    private var cachedBaseEffect: Any? = null
    private var cachedBlurPx = Float.NaN
    private var cachedSaturation = Float.NaN
    private var cachedBlurW = -1
    private var cachedBlurH = -1
    private var myCoords: LayoutCoordinates? = null
    private var cachedWidth: Int = -1
    private var cachedHeight: Int = -1
    private var cachedCapsuleBounds: BreezeGlassCapsuleBounds? = null
    private var cachedEffectValid: Boolean = false
    private var recordedSource: Any? = null
    private var recordedBg = 0
    private var recordedScale = Offset.Unspecified
    private var recordedOrigin = Offset.Unspecified

    private var lastPlacedWindowX: Float = Float.NaN
    private var lastPlacedWindowY: Float = Float.NaN

    override fun onPlaced(coordinates: LayoutCoordinates) {
        myCoords = coordinates
        val pos = coordinates.localToWindow(Offset.Zero)
        if (pos.x != lastPlacedWindowX || pos.y != lastPlacedWindowY) {
            lastPlacedWindowX = pos.x
            lastPlacedWindowY = pos.y
            if (isAttached) invalidateDraw()
        }
    }

    override fun onAttach() {
        state.registerTarget(this)
    }

    override fun onDetach() {
        state.unregisterTarget(this)
        recordedSource = null
        myCoords = null
    }

    fun invalidateShaderEffect() {
        cachedEffectValid = false
        if (isAttached) invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val native = drawContext.canvas.nativeCanvas
        val w = size.width.toInt().coerceAtLeast(1)
        val h = size.height.toInt().coerceAtLeast(1)
        val radiusPx = h * 0.5f

        val srcCoords = state.sourceCoords
        val dstCoords = myCoords
        val explicitTransform = sampleTransformProvider?.invoke()
        val canSampleBackdrop = enabled &&
            state.enabled &&
            state.hasRecordedFrame &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            native.isHardwareAccelerated &&
            (explicitTransform != null || (srcCoords != null && srcCoords.isAttached && dstCoords != null && dstCoords.isAttached))

        if (canSampleBackdrop && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val topLeftX: Float
            val topLeftY: Float
            val spanX: Float
            val spanY: Float
            if (explicitTransform != null) {
                val sx = explicitTransform.scaleX.coerceAtLeast(0.1f)
                val sy = explicitTransform.scaleY.coerceAtLeast(0.1f)
                spanX = w * sx
                spanY = h * sy
                // Compute scaled top-left in source space assuming centered graphicsLayer pivot (0.5f, 0.5f)
                topLeftX = explicitTransform.leftInSourcePx - (spanX - w) * 0.5f
                topLeftY = explicitTransform.topInSourcePx - (spanY - h) * 0.5f
            } else {
                val topLeftInSrc = srcCoords!!.localPositionOf(dstCoords!!, Offset.Zero)
                val bottomRightInSrc = srcCoords.localPositionOf(dstCoords, Offset(w.toFloat(), h.toFloat()))
                topLeftX = topLeftInSrc.x
                topLeftY = topLeftInSrc.y
                spanX = (bottomRightInSrc.x - topLeftInSrc.x).coerceAtLeast(1f)
                spanY = (bottomRightInSrc.y - topLeftInSrc.y).coerceAtLeast(1f)
            }
            val srcNode = state.obtainSourceNode()
            val lensNode = (lensNodeAny as? RenderNode) ?: RenderNode("breeze_glass_lens").also {
                lensNodeAny = it
            }

            val capsuleBounds = capsuleBoundsProvider?.invoke()
            // Record whole source pixels. The outer morph clip and shader retain
            // the fractional outline, so the last row/column never drops out.
            val drawLeft = capsuleBounds?.let { kotlin.math.floor(it.left) } ?: 0f
            val drawTop = capsuleBounds?.let { kotlin.math.floor(it.top) } ?: 0f
            val nodeW = if (capsuleBounds != null) {
                (kotlin.math.ceil(capsuleBounds.right) - drawLeft).toInt().coerceAtLeast(1)
            } else {
                w
            }
            val nodeH = if (capsuleBounds != null) {
                (kotlin.math.ceil(capsuleBounds.bottom) - drawTop).toInt().coerceAtLeast(1)
            } else {
                h
            }
            val nodeRadius = capsuleBounds?.radiusPx ?: radiusPx
            val blurPx = blurRadius.toPx().coerceAtLeast(0f)
            val useDownsampledBlur = blurPx >= 2f && nodeW >= 8 && nodeH >= 8
            val blurScale = if (useDownsampledBlur) {
                minOf(0.34f, 360f / nodeW.coerceAtLeast(1), 360f / nodeH.coerceAtLeast(1))
            } else 1f
            val blurW = if (useDownsampledBlur) kotlin.math.ceil(nodeW * blurScale).toInt().coerceAtLeast(1) else nodeW
            val blurH = if (useDownsampledBlur) kotlin.math.ceil(nodeH * blurScale).toInt().coerceAtLeast(1) else nodeH
            val blurNode = if (useDownsampledBlur) {
                (blurNodeAny as? RenderNode) ?: RenderNode("breeze_glass_blur").also {
                    blurNodeAny = it
                }
            } else null

            if (nodeW != cachedWidth || nodeH != cachedHeight || capsuleBounds != cachedCapsuleBounds || !cachedEffectValid) {
                recordedSource = null
                cachedWidth = nodeW
                cachedHeight = nodeH
                cachedCapsuleBounds = capsuleBounds
                cachedEffectValid = true
                configureLensNode(
                    node = lensNode,
                    blurNode = blurNode,
                    w = nodeW,
                    h = nodeH,
                    blurW = blurW,
                    blurH = blurH,
                    radiusPx = nodeRadius,
                    capsuleBounds = capsuleBounds?.let {
                        BreezeGlassCapsuleBounds(
                            it.left - drawLeft, it.top - drawTop,
                            it.right - drawLeft, it.bottom - drawTop, it.radiusPx
                        )
                    },
                    blurPx = blurPx,
                    refractionHeightPx = refractionHeight.toPx(),
                    refractionAmountPx = refractionAmount.toPx(),
                    rimWidthPx = 1.25.dp.toPx()
                )
            }

            // The display list references the live source RenderNode. Scrolling
            // changes its contents, but a stationary lens keeps the same transform.
            val scale = Offset(w / spanX, h / spanY)
            val origin = Offset(topLeftX + drawLeft, topLeftY + drawTop)
            val targetContentNode = blurNode ?: lensNode
            if (recordedSource !== srcNode || recordedScale != scale || recordedOrigin != origin ||
                recordedBg != state.fallbackBgArgb || cachedBlurW != blurW || cachedBlurH != blurH ||
                !targetContentNode.hasDisplayList() || !lensNode.hasDisplayList()) {
                val recW = if (blurNode != null) blurW else nodeW
                val recH = if (blurNode != null) blurH else nodeH
                val rx = recW.toFloat() / nodeW
                val ry = recH.toFloat() / nodeH
                val rec = targetContentNode.beginRecording(recW, recH)
                try {
                    if (state.fallbackBgArgb != 0) rec.drawColor(state.fallbackBgArgb)
                    rec.save()
                    rec.scale(scale.x * rx, scale.y * ry)
                    if (liquidCenter && !hasAdaptiveContrast) {
                        val magnification = 1f / (1f - CAPSULE_ZOOM)
                        rec.scale(magnification, magnification, nodeW * 0.5f, nodeH * 0.5f)
                    }
                    rec.translate(-origin.x, -origin.y)
                    if (srcNode.hasDisplayList()) rec.drawRenderNode(srcNode)
                    rec.restore()
                } finally {
                    targetContentNode.endRecording()
                }
                if (blurNode != null) {
                    val outerRec = lensNode.beginRecording(nodeW, nodeH)
                    try {
                        outerRec.scale(nodeW.toFloat() / blurW, nodeH.toFloat() / blurH)
                        outerRec.drawRenderNode(blurNode)
                    } finally {
                        lensNode.endRecording()
                    }
                }
                recordedSource = if (srcNode.hasDisplayList()) srcNode else null
                recordedBg = state.fallbackBgArgb
                recordedScale = scale
                recordedOrigin = origin
                cachedBlurW = blurW
                cachedBlurH = blurH
            }

            if (lensNode.hasDisplayList()) {
                if (drawLeft != 0f || drawTop != 0f) {
                    native.save()
                    native.translate(drawLeft, drawTop)
                    native.drawRenderNode(lensNode)
                    native.restore()
                } else {
                    native.drawRenderNode(lensNode)
                }
            }
            // Android 12 and devices without runtime shaders need a stronger base.
            val tint = if (clearBackdrop && !hasAdaptiveContrast) {
                if (liquidCenter) {
                    if (isDark) Color(0xFF26303B).copy(alpha = 0.49f)
                    else Color(0xFFF3F7FF).copy(alpha = 0.58f)
                } else tintColor.copy(alpha = if (isDark) 0.68f else 0.76f)
            } else tintColor
            if (tint.alpha > 0.001f) {
                drawRect(
                    color = tint,
                    topLeft = Offset(drawLeft, drawTop),
                    size = Size(nodeW.toFloat(), nodeH.toFloat())
                )
            }
        } else {
            val fallbackColor = fallbackColorOverride ?: when {
                !enabled -> tintColor.copy(alpha = 1f)
                useTranslucentFallback -> tintColor
                else -> tintColor.copy(alpha = (tintColor.alpha + 0.56f).coerceAtMost(0.92f))
            }
            if (fallbackColor.alpha > 0.001f) {
                drawRect(color = fallbackColor)
            }
        }

        drawContent()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun configureLensNode(
        node: RenderNode,
        blurNode: RenderNode?,
        w: Int,
        h: Int,
        blurW: Int,
        blurH: Int,
        radiusPx: Float,
        capsuleBounds: BreezeGlassCapsuleBounds?,
        blurPx: Float,
        refractionHeightPx: Float,
        refractionAmountPx: Float,
        rimWidthPx: Float
    ) {
        val rimGlow = rimIntensity ?: if (isDark) 0.58f else 0.90f
        val needsLensShader = kotlin.math.abs(refractionAmountPx) > 0.1f || zoomAmount > 0.001f || rimGlow > 0.001f

        node.setPosition(0, 0, w, h)
        if (needsLensShader && capsuleBounds == null) {
            val outline = ((outlineAny as? AndroidOutline) ?: AndroidOutline().also { outlineAny = it }).apply {
                setRoundRect(0, 0, w, h, radiusPx)
            }
            node.setOutline(outline)
            node.clipToOutline = true
        } else {
            node.setOutline(null)
            node.clipToOutline = false
        }

        hasAdaptiveContrast = false
        val effectiveBlurPx = if (blurNode != null) blurPx * (blurW.toFloat() / w) else blurPx
        val baseEffect = baseLensEffect(effectiveBlurPx)
        if (blurNode != null) {
            blurNode.setPosition(0, 0, blurW, blurH)
            blurNode.setRenderEffect(baseEffect)
        }
        val chainedBase = if (blurNode != null) null else baseEffect
        if (needsLensShader && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shaderEffect = createAgslLensEffect(
                w = w.toFloat(),
                h = h.toFloat(),
                radiusPx = radiusPx,
                capsuleBounds = capsuleBounds,
                refractionHeightPx = refractionHeightPx,
                refractionAmountPx = refractionAmountPx,
                rimWidthPx = rimWidthPx,
                baseEffect = chainedBase
            )
            hasAdaptiveContrast = clearBackdrop && shaderEffect != null
            node.setRenderEffect(shaderEffect ?: chainedBase)
        } else {
            node.setRenderEffect(chainedBase)
        }
    }

    // Blur and saturation are independent of the animated lens geometry.
    @RequiresApi(Build.VERSION_CODES.S)
    private fun baseLensEffect(blurPx: Float): AndroidRenderEffect? {
        if (cachedBlurPx == blurPx && cachedSaturation == saturation) {
            return cachedBaseEffect as? AndroidRenderEffect
        }
        var baseEffect: AndroidRenderEffect? = if (blurPx >= 0.5f) {
            AndroidRenderEffect.createBlurEffect(
                blurPx,
                blurPx,
                Shader.TileMode.CLAMP
            )
        } else {
            null
        }

        if (kotlin.math.abs(saturation - 1f) > 0.02f) {
            val vibrancyMatrix = ColorMatrix().apply { setSaturation(saturation) }
            val filter = ColorMatrixColorFilter(vibrancyMatrix)
            baseEffect = if (baseEffect != null) {
                AndroidRenderEffect.createColorFilterEffect(filter, baseEffect)
            } else {
                AndroidRenderEffect.createColorFilterEffect(filter)
            }
        }

        cachedBlurPx = blurPx
        cachedSaturation = saturation
        cachedBaseEffect = baseEffect
        return baseEffect
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun createAgslLensEffect(
        w: Float,
        h: Float,
        radiusPx: Float,
        capsuleBounds: BreezeGlassCapsuleBounds?,
        refractionHeightPx: Float,
        refractionAmountPx: Float,
        rimWidthPx: Float,
        baseEffect: AndroidRenderEffect?
    ): AndroidRenderEffect? {
        return try {
            val shader = (lensShaderAny as? RuntimeShader) ?: (PreparedLenses.take() ?: RuntimeShader(LIQUID_GLASS_AGSL)).also {
                lensShaderAny = it
            }
            val bw = capsuleBounds?.let { (it.right - it.left).coerceAtLeast(1f) } ?: w
            val bh = capsuleBounds?.let { (it.bottom - it.top).coerceAtLeast(1f) } ?: h
            val cx = capsuleBounds?.let { (it.left + it.right) * 0.5f } ?: (w * 0.5f)
            val cy = capsuleBounds?.let { (it.top + it.bottom) * 0.5f } ?: (h * 0.5f)
            shader.setFloatUniform("size", w, h)
            shader.setFloatUniform("boundsSize", bw, bh)
            shader.setFloatUniform("center", cx, cy)
            shader.setFloatUniform("radius", radiusPx)
            shader.setFloatUniform("refractionHeight", refractionHeightPx)
            shader.setFloatUniform("refractionAmount", refractionAmountPx)
            shader.setFloatUniform("zoomAmount", zoomAmount)
            shader.setFloatUniform("chromaticAberration", chromaticAberration)
            shader.setFloatUniform("rimWidth", rimWidthPx)
            shader.setFloatUniform("rimIntensity", rimIntensity ?: if (isDark) 0.44f else 0.72f)
            shader.setFloatUniform("clearBackdrop", if (liquidCenter) 2f else if (clearBackdrop) 1f else 0f)
            shader.setFloatUniform("isDarkMode", if (isDark) 1f else 0f)
            val lensEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
            if (baseEffect != null) {
                AndroidRenderEffect.createChainEffect(lensEffect, baseEffect)
            } else {
                lensEffect
            }
        } catch (_: Throwable) {
            null
        }
    }
}

// Each lens mutates uniforms independently. Transfer each compiled shader to
// exactly one node and never wait for the background compiler on a draw call.
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object PreparedLenses {
    private const val BREEZE_AUTHORSHIP = "Breeze Liquid Glass / DpX9"

    private val ready = java.util.concurrent.ConcurrentLinkedQueue<RuntimeShader>()
    private val filling = java.util.concurrent.atomic.AtomicBoolean()
    private val compiler = kotlinx.coroutines.CoroutineScope(Dispatchers.Default)

    // A lens owns its uniforms for its lifetime. Refill the reserve when it
    // runs low so opening a later sheet doesn't compile on the drawing thread.
    fun prepare() {
        if (!filling.compareAndSet(false, true)) return
        try {
            repeat((5 - ready.size).coerceAtLeast(0)) {
                val shader = runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull() ?: return
                ready.add(shader)
            }
        } finally {
            filling.set(false)
        }
    }

    fun take(): RuntimeShader? {
        val shader = ready.poll()
        if (ready.size <= 2 && !filling.get()) compiler.launch { prepare() }
        return shader
    }
}

// Prepare the same blur, saturation and lens passes used by the dock under
// an opaque screen. Submit one pass per frame, never all of them on a tap.
@Composable
internal fun GpuShaderWarmup() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    var done by remember { mutableStateOf(false) }
    if (done) return
    val warmupShader = produceState<Any?>(Unit) {
        value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withContext(Dispatchers.Default) {
                runCatching { PreparedLenses.take() ?: RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull()
            }
        } else null
    }.value
    if (warmupShader === Unit) return
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val host = androidx.compose.ui.platform.LocalView.current
    val screenWidth = host.width.coerceAtLeast(1)
    val nodes = remember(warmupShader, density, screenWidth) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) emptyList()
        else buildList {
            val sz = 64
            val paint = Paint().apply { isAntiAlias = true }
            val grad = LinearGradient(
                0f, 0f, 0f, sz.toFloat(),
                intArrayOf(0xffffffff.toInt(), 0xf5ffffff.toInt(), 0x80ffffff.toInt(), 0x00ffffff),
                floatArrayOf(0f, 0.35f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            val headerRadius = (5f * density * headerSampleScale(screenWidth)).coerceIn(1.5f, 7f)
            val blur = AndroidRenderEffect.createBlurEffect(headerRadius, headerRadius, Shader.TileMode.CLAMP)
            val scrollNode = RenderNode("breeze_warmup_scroll").apply {
                setPosition(0, 0, sz, sz)
                setRenderEffect(
                    AndroidRenderEffect.createBlendModeEffect(
                        blur,
                        AndroidRenderEffect.createShaderEffect(grad),
                        BlendMode.DST_IN
                    )
                )
                val rec = beginRecording(sz, sz)
                try {
                    paint.shader = grad
                    rec.drawRoundRect(0f, 0f, sz.toFloat(), sz.toFloat(), 3f, 3f, paint)
                } finally {
                    endRecording()
                }
            }
            add(scrollNode)
            val dockRadius = 6.5f * density * minOf(0.34f, 360f / screenWidth)
            val vibrancy = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.21f) })
            val blurNode = RenderNode("breeze_warmup_blur").apply {
                setPosition(0, 0, sz, sz)
                setRenderEffect(AndroidRenderEffect.createColorFilterEffect(vibrancy,
                    AndroidRenderEffect.createBlurEffect(dockRadius, dockRadius, Shader.TileMode.CLAMP)))
                val rec = beginRecording(sz, sz)
                try {
                    paint.shader = null
                    paint.color = 0xFF888888.toInt()
                    rec.drawRect(0f, 0f, sz.toFloat(), sz.toFloat(), paint)
                } finally {
                    endRecording()
                }
            }
            add(blurNode)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && warmupShader is RuntimeShader) {
                runCatching {
                    warmupShader.setFloatUniform("size", sz.toFloat(), sz.toFloat())
                    warmupShader.setFloatUniform("boundsSize", sz.toFloat(), sz.toFloat())
                    warmupShader.setFloatUniform("center", sz * 0.5f, sz * 0.5f)
                    warmupShader.setFloatUniform("radius", 3f)
                    warmupShader.setFloatUniform("refractionHeight", 2f)
                    warmupShader.setFloatUniform("refractionAmount", 1.5f)
                    warmupShader.setFloatUniform("zoomAmount", CAPSULE_ZOOM)
                    warmupShader.setFloatUniform("chromaticAberration", 0.01f)
                    warmupShader.setFloatUniform("rimWidth", 1f)
                    warmupShader.setFloatUniform("rimIntensity", 0.5f)
                    warmupShader.setFloatUniform("clearBackdrop", 2f)
                    warmupShader.setFloatUniform("isDarkMode", 1f)
                    val lensEffect = AndroidRenderEffect.createRuntimeShaderEffect(warmupShader, "content")
                    val lensNode = RenderNode("breeze_warmup_lens").apply {
                        setPosition(0, 0, sz, sz)
                        setOutline(AndroidOutline().apply { setRoundRect(0, 0, sz, sz, 24f) })
                        clipToOutline = true
                        setRenderEffect(lensEffect)
                        val rec = beginRecording(sz, sz)
                        try {
                            rec.drawRenderNode(blurNode)
                        } finally {
                            endRecording()
                        }
                    }
                    add(lensNode)

                    // The moving selection uses a color filter inside the lens
                    // instead of a blurred child. HWUI compiles it separately.
                    val selectionFilter = AndroidRenderEffect.createColorFilterEffect(
                        ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.08f) })
                    )
                    val selection = RenderNode("breeze_warmup_selection").apply {
                        setPosition(0, 0, sz, sz)
                        setOutline(AndroidOutline().apply { setRoundRect(0, 0, sz, sz, 32f) })
                        clipToOutline = true
                        setRenderEffect(AndroidRenderEffect.createChainEffect(lensEffect, selectionFilter))
                        val rec = beginRecording(sz, sz)
                        try {
                            rec.drawColor(0xFF888888.toInt())
                        } finally {
                            endRecording()
                        }
                    }
                    add(selection)
                }
            }
        }
    }
    var pass by remember(nodes) { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(nodes, host) {
        for (index in nodes.indices) {
            pass = index
            withFrameNanos { }
            host.awaitCoveredDraw()
        }
        done = true
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .graphicsLayer { alpha = 0.005f }
            .drawBehind {
                val nc = drawContext.canvas.nativeCanvas
                if (nc.isHardwareAccelerated) {
                    nc.drawRenderNode(nodes[pass])
                }
            }
    )
}

private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float2 boundsSize;
uniform float2 center;
uniform float radius;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float zoomAmount;
uniform float chromaticAberration;
uniform float rimWidth;
uniform float rimIntensity;
uniform float isDarkMode;
uniform float clearBackdrop;

// Preserve detail in already-compatible backgrounds. Compress highlights behind
// white controls or lift shadows behind black controls. Leave the lip clear.
half4 readableGlass(half4 sampleColor, float strength) {
    if (clearBackdrop < 0.5) return sampleColor;
    float3 rgb = float3(sampleColor.rgb);
    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    float opposite = isDarkMode > 0.5 ? luma : 1.0 - luma;
    if (clearBackdrop > 1.5) {
        // Only compress backgrounds that compete with the foreground. Preserve
        // the underlying artwork and its hue on already readable surfaces.
        float excess = max(0.0, opposite - 0.24);
        float limit = isDarkMode > 0.5 ? 0.20 : 0.23;
        float lift = excess * excess / (excess + limit);
        float3 neutral = isDarkMode > 0.5 ? float3(0.0) : float3(1.0);
        // Apply the same contrast curve right up to the lip. A distance-based
        // tint or reflection here draws a second, inset capsule on flat backdrops.
        return half4(half3(mix(rgb, neutral, lift / max(opposite, 0.24))), sampleColor.a);
    }
    float cover = strength * 0.86 * opposite / (opposite + 0.17);
    float3 base = isDarkMode > 0.5 ? float3(0.018, 0.021, 0.03) : float3(1.0);
    return half4(half3(mix(rgb, base, cover)), sampleColor.a);
}

float sdCapsule(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - (halfSize - float2(r));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 coord) {
    float2 halfSize = boundsSize * 0.5;
    float2 p = coord - center;
    float r = min(radius, min(halfSize.x, halfSize.y));
    float sd = sdCapsule(p, halfSize, r);
    float2 safeMin = max(float2(0.5), center - halfSize + float2(0.5));
    float2 safeMax = min(size - float2(0.5), center + halfSize - float2(0.5));

    if (sd >= 0.0) {
        return content.eval(clamp(coord, float2(0.5), size - float2(0.5)));
    }

    // Scale only the sampled scene. The horizontal pull tapers toward the end caps,
    // and vertical magnification is bounded as the player grows to full screen.
    float2 zoomedCoord = center + p * (1.0 - zoomAmount);
    if (clearBackdrop > 1.5) {
        float x = p.x / max(halfSize.x, 1.0);
        float y = p.y / max(halfSize.y, 1.0);
        float2 power = float2(0.93 - 0.51 * x * x, 1.55 - 0.45 * y * y);
        float2 extent = min(halfSize, float2(13.0, 2.6) * refractionHeight);
        zoomedCoord = coord - float2(x, y) * extent * power * zoomAmount;
    }
    // The moving tab lens samples icons. Keep their interiors free of RGB splitting.
    bool prism = clearBackdrop < 0.5 && refractionAmount < 0.0 && chromaticAberration > 0.0;
    if (prism && -sd >= refractionHeight) {
        return content.eval(clamp(zoomedCoord, safeMin, safeMax));
    }
    // One texture lookup over the body. Dispersion is confined to the curved lip.
    if (refractionAmount < 0.0 && (zoomAmount == 0.0 || clearBackdrop > 1.5) &&
        -sd >= max(refractionHeight, rimWidth * 2.0)) {
        return readableGlass(content.eval(zoomedCoord), 1.0);
    }

    // Exact capsule normal in the curved band, including the straight rails.
    float2 grad = p - clamp(p, -halfSize + float2(r), halfSize - float2(r));
    float gradLen = length(grad);
    float2 outwardNormal = grad / max(gradLen, 0.0001);

    // Smooth curved rim refraction that tapers C1-continuously to zero before the interior
    float d = clamp(-sd / max(refractionHeight, 1.0), 0.0, 1.0);
    float rimSlope = 1.0 - d;
    float curve = rimSlope * rimSlope * (1.0 + 0.8 * d);
    // Put most optical power on the rounded ends. The thin straight
    // rails stay gentler so label baselines do not bend on a fast swipe.
    float bend = prism ? 0.12 + 1.08 * outwardNormal.x * outwardNormal.x : 1.0;
    float2 offset = outwardNormal * (refractionAmount * curve * bend);
    float2 baseUv = clamp(zoomedCoord + offset, safeMin, safeMax);

    half4 glassSample;
    if (chromaticAberration <= 0.001 || (curve < 0.025 && (prism || zoomAmount == 0.0 || clearBackdrop > 1.5)) || (gradLen <= 0.0001 && zoomAmount <= 0.001)) {
        glassSample = content.eval(baseUv);
    } else {
        float2 disp = (clearBackdrop > 1.5 || prism ? offset : offset - p * zoomAmount * 0.25) * chromaticAberration;
        half4 rCol = content.eval(clamp(baseUv + disp, safeMin, safeMax));
        half4 gCol = content.eval(baseUv);
        half4 bCol = content.eval(clamp(baseUv - disp, safeMin, safeMax));
        glassSample = half4(rCol.r, gCol.g, bCol.b, gCol.a);
    }

    if (prism) {
        // Opposing spectral highlights follow the lens normal. Keep a faint
        // reflection on flat backgrounds where sampling alone has no contrast.
        float incidence = dot(outwardNormal, float2(0.82, 0.57));
        float focus = max(0.0, 1.0 - abs(d - 0.22) * 3.8);
        float3 spectrum = mix(float3(0.38, 0.87, 1.0), float3(1.0, 0.66, 0.47),
                              smoothstep(-0.62, 0.62, incidence));
        float shine = focus * focus * (0.095 + 0.42 * incidence * incidence);
        // A finer, white highlight sits on the outer side of the spectrum.
        float specular = max(0.0, 1.0 - 8.0 * abs(d - 0.105));
        spectrum = mix(spectrum, float3(1.0), specular * specular * 0.82);
        glassSample.rgb = half3(mix(float3(glassSample.rgb), spectrum * float(glassSample.a), shine));
    }
    if (clearBackdrop > 0.5) {
        glassSample = readableGlass(glassSample, smoothstep(0.08, 0.88, d));
        // A paired reflection and inner shadow give the edge depth without
        // another backdrop texture or an additional blur pass.
        float light = dot(outwardNormal, float2(-0.6, -0.8));
        float band = 4.0 * d * (1.0 - d);
        // Concentrate reflected light near the shoulders of the curved glass.
        float shoulder = smoothstep(0.45, 0.98, abs(p.x) / max(halfSize.x, 1.0));
        float reflection = band * band * band;
        float glint = reflection * max(-light, 0.0) * (0.12 + 0.17 * shoulder);
        float shade = band * max(light, 0.0) * (0.11 + 0.07 * shoulder);
        if (clearBackdrop > 1.5) {
            // Keep the refraction and the perimeter catchlight. A continuous
            // second ring along the rails makes the center look like a solid fill.
            float corner = outwardNormal.x * outwardNormal.x;
            glint = corner * curve * (0.092 + 0.165 * max(-light, 0.0));
            shade = corner * curve * 0.055 * max(light, 0.0);
        }
        glassSample.rgb = half3(mix(float3(glassSample.rgb) * (1.0 - shade), float3(1.0), glint));
    }

    // Directional perimeter catchlight.
    if (rimIntensity > 0.001 && gradLen > 0.0001) {
        float rimMask = 1.0 - smoothstep(0.0, max(rimWidth * 2.0, 1.0), -sd);
        if (rimMask > 0.001) {
            float2 lightDir = float2(-0.7071, -0.7071);
            float dirLight = dot(outwardNormal, lightDir);
            if (isDarkMode > 0.5) {
                float spec = pow(abs(dirLight), 1.65) * 0.85 + 0.15;
                float addGlow = rimMask * spec * rimIntensity;
                glassSample.rgb = clamp(glassSample.rgb + half3(addGlow), 0.0, 1.0);
            } else {
                // Light mode: crisp bright specular gleam on top-left rim + delicate cool shadow rim opposite
                float topGleam = clamp(dirLight * 0.5 + 0.5, 0.0, 1.0);
                float bottomShade = clamp(-dirLight * 0.5 + 0.5, 0.0, 1.0);
                half3 lit = mix(glassSample.rgb, half3(1.0), rimMask * topGleam * 0.55 * rimIntensity);
                lit = clamp(lit - half3(rimMask * bottomShade * 0.11 * rimIntensity), 0.0, 1.0);
                glassSample.rgb = lit;
            }
        }
    }

    return glassSample;
}
"""
