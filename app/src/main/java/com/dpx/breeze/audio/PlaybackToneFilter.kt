package com.dpx.breeze.audio

import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal val toneFrequencies = listOf(31.25f, 62.5f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

/** One instance per audio sink. Filter histories never cross channels or seeks. */
internal class PlaybackToneFilter(sampleRate: Int, private val channels: Int) {
    private val filters = toneFrequencies.map { PeakBand(it, sampleRate, channels) }.toTypedArray()
    private val activeFilters = filters.copyOf()
    private var activeCount = 0
    private val frame = DoubleArray(channels)
    private val rampFrames = (sampleRate / 40).coerceAtLeast(1)
    private val release = 1.0 - exp(-1.0 / (sampleRate * 0.12))
    private var remaining = 0
    private var volume = 1.0
    private var targetVolume = 1.0
    private var limiter = 1.0
    private var bypass = true
    private var initialized = false

    fun tune(gains: List<Float>, outputDb: Float, enabled: Boolean) {
        bypass = !enabled || (outputDb == 0f && gains.all { it == 0f })
        targetVolume = if (bypass) 1.0 else 10.0.pow(outputDb / 20.0)
        remaining = if (initialized) rampFrames else 0
        if (!initialized) volume = targetVolume
        for (i in filters.indices) {
            filters[i].setTarget(if (bypass) 0f else gains[i], !initialized)
        }
        refreshActiveBands()
        initialized = true
    }

    // Keep fading bands until their ramp ends. Preserve the cascade order.
    private fun refreshActiveBands() {
        activeCount = 0
        for (filter in filters) {
            if (filter.active) activeFilters[activeCount++] = filter
        }
    }

    fun process(input: ByteBuffer, output: ByteBuffer) {
        while (input.hasRemaining()) {
            if (bypass && remaining == 0) {
                output.put(input)
                return
            }
            val bypassMix = if (bypass) remaining.toDouble() / rampFrames else 1.0
            if (remaining > 0) {
                val fraction = 1.0 / remaining
                volume += (targetVolume - volume) * fraction
                for (i in 0 until activeCount) activeFilters[i].advance(fraction)
                remaining--
                if (remaining == 0) refreshActiveBands()
            }

            var peak = 0.0
            for (channel in 0 until channels) {
                var sample = input.short.toDouble()
                for (i in 0 until activeCount) sample = activeFilters[i].apply(channel, sample)
                sample *= volume
                frame[channel] = sample
                peak = maxOf(peak, abs(sample))
            }

            // Linked gain preserves stereo balance. Catch peaks in the current
            // frame and release gradually, without buffering future samples.
            val ceiling = 32_768.0 - 768.0 * bypassMix
            // Smooth knee before the ceiling, blended out on the way to bypass.
            val knee = 3200.0 * bypassMix
            val threshold = ceiling - knee
            val allowed = if (peak > threshold) {
                val excess = peak - threshold
                (threshold + knee * excess / (knee + excess)) / peak
            } else 1.0
            limiter = minOf(allowed, limiter + (1.0 - limiter) * release)
            val linkedGain = minOf(allowed, 1.0 + (limiter - 1.0) * bypassMix)
            for (channel in 0 until channels) {
                output.putShort((frame[channel] * linkedGain).roundToInt().coerceIn(-32768, 32767).toShort())
            }
            if (remaining == 0 && bypass) limiter = 1.0
        }
    }

    /** Peaking biquad in residual form: y = x + z, with b1 = a1. */
    private class PeakBand(hz: Float, sampleRate: Int, channels: Int) {
        private val angle = 2.0 * PI * hz / sampleRate
        private val alpha = if (hz < sampleRate * 0.49) sin(angle) / (2.0 * 1.45) else 0.0
        private val cosine = cos(angle)
        private val x1 = DoubleArray(channels)
        private val x2 = DoubleArray(channels)
        private val z1 = DoubleArray(channels)
        private val z2 = DoubleArray(channels)
        private var k = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var targetK = 0.0
        private var targetA1 = 0.0
        private var targetA2 = 0.0
        var active = false
            private set

        fun setTarget(db: Float, immediate: Boolean) {
            if (alpha == 0.0) return
            val amplitude = 10.0.pow(db / 40.0)
            val denominator = 1.0 + alpha / amplitude
            targetK = alpha * (amplitude - 1.0 / amplitude) / denominator
            targetA1 = -2.0 * cosine / denominator
            targetA2 = (1.0 - alpha / amplitude) / denominator
            if (!active || immediate) {
                a1 = targetA1
                a2 = targetA2
                if (immediate) k = targetK
            }
            active = k != 0.0 || targetK != 0.0
        }

        fun advance(fraction: Double) {
            if (!active) return
            k += (targetK - k) * fraction
            a1 += (targetA1 - a1) * fraction
            a2 += (targetA2 - a2) * fraction
            if (fraction == 1.0 && targetK == 0.0) {
                active = false
                x1.fill(0.0)
                x2.fill(0.0)
                z1.fill(0.0)
                z2.fill(0.0)
            }
        }

        fun apply(channel: Int, sample: Double): Double {
            val z = sample - x2[channel] - a1 * z1[channel] - a2 * z2[channel]
            x2[channel] = x1[channel]
            x1[channel] = sample
            z2[channel] = z1[channel]
            z1[channel] = if (abs(z) < 1e-18) 0.0 else z
            return sample + k * z
        }
    }
}
