package com.dpx.breeze.audio

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

// Media3 handles tempo and pitch together so the playback clock stays in media time.
enum class PlaybackVibe(val rate: Float, val pitch: Float = rate) {
    ORIGINAL(1f), SLOWED(0.85f), NIGHTCORE(1.20f), LOFI(0.94f, 1f);

    internal fun adjacent(forward: Boolean): PlaybackVibe {
        val step = if (forward) 1 else -1
        return entries[(ordinal + step + entries.size) % entries.size]
    }
}

/** Operates on the sink's writable PCM16 buffer after tone shaping. */
internal class VibeFilter(private val rate: Int, private val channels: Int) {
    private val step = 1f / (rate / 32).coerceAtLeast(1)
    private var room: Array<Room>? = null
    private var wet = 0f

    fun process(buffer: ByteBuffer, mode: PlaybackVibe) {
        val reverb = mode == PlaybackVibe.SLOWED
        if (!reverb && wet == 0f) return
        if (reverb && room == null) room = Array(channels) { Room(rate, it) }
        val rooms = room
        var pos = buffer.position()
        while (pos + 2 * channels <= buffer.limit()) {
            wet = if (reverb) minOf(1f, wet + step) else maxOf(0f, wet - step)
            if (wet == 0f) break
            for (ch in 0 until channels) {
                val dry = buffer.getShort(pos) / 32768f
                var sample = dry
                if (wet > 0f && rooms != null) {
                    sample += wet * (0.24f * rooms[ch].tick(dry) - 0.14f * dry)
                }
                // Round off peaks without clipping the reverb return.
                val excess = abs(sample) - 0.9f
                if (excess > 0) {
                    val peak = 0.9f + excess / (1f + 10f * excess)
                    sample = if (sample < 0) -peak else peak
                }
                buffer.putShort(pos, (sample * 32767f).roundToInt().toShort())
                pos += 2
            }
        }
        if (wet == 0f) room = null
    }

    // Stagger the two sides to widen the tail while keeping the dry image intact.
    private class Room(private val rate: Int, private val channel: Int) {
        private fun frames(ms: Float) = ((ms + (channel % 2) * 0.67f) * rate / 1000f)
            .roundToInt().coerceAtLeast(1)
        private val a = Delay(frames(29.7f))
        private val b = Delay(frames(37.1f))
        private val c = Delay(frames(41.1f))
        private val d = Delay(frames(43.7f))
        private val early = Delay(frames(5.3f))
        private val late = Delay(frames(1.7f))

        fun tick(input: Float): Float {
            val tail = a.comb(input) + b.comb(input) + c.comb(input) + d.comb(input)
            return late.diffuse(early.diffuse(tail * 0.34f))
        }
    }

    private class Delay(size: Int) {
        private val samples = FloatArray(size)
        private var index = 0
        private var damped = 0f

        private fun push(value: Float) {
            samples[index] = value
            if (++index == samples.size) index = 0
        }

        fun comb(input: Float, feedback: Float = 0.76f): Float {
            val y = samples[index]
            damped += 0.56f * (y - damped)
            push(input + feedback * damped)
            return y
        }

        fun diffuse(input: Float): Float {
            val y = samples[index] - 0.55f * input
            push(input + 0.55f * y)
            return y
        }
    }
}
