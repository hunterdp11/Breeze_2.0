package com.dpx.breeze.audio

import kotlin.math.abs
import kotlin.math.log2

enum class HeadsetProfile(val label: String, val detail: String, internal val curve: List<Float>) {
    NEUTRAL("Neutral", "Keep your music preset unchanged", List(10) { 0f }),
    OPEN("Open earbuds", "Fuller bass for a loose fit",
        listOf(4f, 4.5f, 3f, 1f, 0f, 0f, -0.5f, -1f, 0f, 0.5f)),
    IN_EAR("In-ear", "Tighter lows and clearer vocals",
        listOf(1f, 0f, -1.5f, -2f, -0.5f, 1f, 2f, 0f, -1f, 1f)),
    OVER_EAR("Over-ear", "Warm lows and airy highs",
        listOf(2.5f, 2f, 1f, -0.5f, -1f, 0f, 1f, 1.5f, 2f, 2.5f)),
    BASS_HEAVY("Bass-heavy headphones", "Reduce boom and bring voices forward",
        listOf(-2f, -3.5f, -4f, -2f, 0f, 1f, 1.5f, 1f, 0f, 0f)),
    BRIGHT("Bright headphones", "Soften sharp vocals and cymbals",
        listOf(1f, 1.5f, 1f, 0f, 0f, 0f, -1f, -2.5f, -3.5f, -2f))
}

// Blend nearby octave controls on devices with fewer, wider bands.
internal fun mapBand(gains: List<Float>, hz: Float, count: Int): Float {
    val center = log2(hz / toneFrequencies.first()).coerceIn(0f, gains.lastIndex.toFloat())
    val width = maxOf(1f, gains.size * 0.8f / count)
    var sum = 0f
    var weights = 0f
    for (i in gains.indices) {
        val weight = (width - abs(i - center)).coerceAtLeast(0f)
        sum += gains[i] * weight
        weights += weight
    }
    return sum / weights
}
