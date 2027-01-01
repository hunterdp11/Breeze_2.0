package com.dpx.breeze.audio

import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.tan

/** Temporary listening profile. Multipliers describe the asymptotic shelf gains. */
data class SoundLabSettings(
    val enabled: Boolean = false,
    val bassHz: Float = 45f,
    val bass: Float = 2.7f,
    val clarity: Float = 1.6f
)

/** Parallel complementary shelves with independent integrators and a linked peak limiter. */
internal class SoundLabProcessor(private val rate: Int, private val channels: Int) {
    private val low = DoubleArray(channels)
    private val high = DoubleArray(channels)
    private val frame = DoubleArray(channels)
    private val treblePole = pole(minOf(4600.0, rate * 0.35))
    private val release = 1.0 - exp(-1.0 / (rate * 0.14))
    private val ramp = (rate / 32).coerceAtLeast(1)
    private var remaining = 0
    private var previous = SoundLabSettings()
    private var bassPole = pole(45.0)
    private var targetPole = bassPole
    private var bass = 0.0
    private var clarity = 0.0
    private var mix = 0.0
    private var gain = 1.0

    private fun pole(hz: Double): Double {
        val g = tan(PI * hz / rate)
        return g / (1 + g)
    }

    fun process(buffer: ByteBuffer, profile: SoundLabSettings) {
        if (!profile.enabled && mix == 0.0) return
        if (previous != profile) {
            targetPole = pole(profile.bassHz.coerceIn(30f, 100f).toDouble())
            previous = profile
            remaining = ramp
        }
        val targetBass = profile.bass.coerceIn(1f, 4f) - 1.0
        val targetClarity = profile.clarity.coerceIn(1f, 2.5f) - 1.0
        val targetMix = if (profile.enabled) 1.0 else 0.0
        var offset = buffer.position()
        while (offset + channels * 2 <= buffer.limit()) {
            if (remaining > 0) {
                val step = 1.0 / remaining--
                bassPole += (targetPole - bassPole) * step
                bass += (targetBass - bass) * step
                clarity += (targetClarity - clarity) * step
                mix += (targetMix - mix) * step
                if (remaining == 0 && !profile.enabled) {
                    low.fill(0.0)
                    high.fill(0.0)
                    gain = 1.0
                    return
                }
            }
            var peak = 0.0
            for (c in 0 until channels) {
                val x = buffer.getShort(offset + c * 2).toDouble()
                val dl = (x - low[c]) * bassPole
                val dh = (x - high[c]) * treblePole
                val y = x + bass * (low[c] + dl) + clarity * (x - high[c] - dh)
                low[c] += 2 * dl
                high[c] += 2 * dh
                frame[c] = y
                peak = maxOf(peak, abs(y))
            }
            // Immediate attack, gradual recovery. Apply the same gain to both ears.
            gain += (1 - gain) * release
            if (peak * gain > 32400.0) gain = 32400.0 / peak
            for (c in 0 until channels) {
                val dry = buffer.getShort(offset).toDouble()
                val sample = dry + mix * (frame[c] * gain - dry)
                buffer.putShort(offset, sample.roundToInt().toShort())
                offset += 2
            }
        }
    }
}
