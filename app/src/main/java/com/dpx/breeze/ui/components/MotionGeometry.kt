package com.dpx.breeze.ui.components

// Keep the moving copy opaque until the incoming page is within two pixels
// of its resting position. The page spring can overshoot its endpoint.
internal fun artworkOpacity(fraction: Float, viewportWidth: Float): Float =
    ((1f - fraction) * viewportWidth.coerceAtLeast(1f) * .5f).coerceIn(0f, 1f)

internal class PresetCurve(gains: List<Float>) {
    private val start = gains.toFloatArray()
    private val end = gains.toFloatArray()

    fun retarget(gains: List<Float>, fraction: Float) {
        for (i in gains.indices) {
            start[i] = value(i, fraction)
            end[i] = gains[i]
        }
    }

    fun value(index: Int, fraction: Float): Float {
        if (fraction >= 1f) return end[index]
        if (fraction <= 0f) return start[index]
        return start[index] + (end[index] - start[index]) * fraction
    }
}
