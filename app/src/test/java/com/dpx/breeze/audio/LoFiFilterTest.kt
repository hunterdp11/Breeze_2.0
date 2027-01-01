package com.dpx.breeze.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class LoFiFilterTest {
    private fun buffer(frames: Int) = ByteBuffer.allocate(frames * 4).order(ByteOrder.nativeOrder())

    private fun render(input: ByteBuffer, chunk: Int, rate: Int = 48000): ByteBuffer {
        val filter = LoFiFilter(rate)
        val out = buffer(input.capacity() / 4)
        input.clear()
        while (input.position() < input.capacity()) {
            input.limit(min(input.capacity(), input.position() + 4 * chunk))
            out.put(filter.process(input))
        }
        out.put(filter.process(null, finish = true))
        assertEquals(input.capacity(), out.position())
        out.flip()
        return out
    }

    private fun tone(i: Int, hz: Int) = (5000 * sin(2 * PI * hz * i / 48000)).roundToInt()

    @Test fun centreAndPannedSignals() {
        val input = buffer(48003)
        repeat(48003) { i ->
            val m = tone(i, 440) + tone(i, 30)
            input.putShort((m + tone(i, 1550)).toShort()).putShort(m.toShort())
        }
        val result = render(input, 511)
        assertEquals(result, render(input, 4096))
        for (i in 4096 until 45000) {
            for (ch in 0..1) {
                val index = i * 4 + ch * 2
                val expected = input.getShort(index) - .50 * tone(i, 440)
                assertEquals(expected, result.getShort(index).toDouble(), 226.0)
            }
        }
    }

    @Test fun lofiReturnsHalfOfTheVoice() {
        assertEquals(.94f, PlaybackVibe.LOFI.rate, 0f)
        assertEquals(1f, PlaybackVibe.LOFI.pitch, 0f)
        val input = buffer(18000)
        repeat(18000) { i ->
            val m = tone(i, 440)
            input.putShort((m + tone(i, 1550)).toShort()).putShort(m.toShort())
        }
        val lofi = render(input, 1024)
        // Measure gain over full cycles. The overlapping spectral windows can
        // leave a small amount of the panned tone in individual samples.
        var projection = 0.0
        var energy = 0.0
        for (i in 4800 until 14400) {
            val center = tone(i, 440).toDouble()
            projection += center * lofi.getShort(i * 4 + 2)
            energy += center * center
            val stereoDifference = lofi.getShort(i * 4) - lofi.getShort(i * 4 + 2)
            assertEquals(tone(i, 1550).toDouble(), stereoDifference.toDouble(), 1.0)
        }
        assertEquals(.50, projection / energy, .001)
    }

    @Test fun monoAndShortTails() {
        for (n in listOf(1, 389, 2047, 2048, 18001)) {
            val input = buffer(n)
            repeat(n) {
                val v = tone(it, 300).toShort()
                input.putShort(v).putShort(v)
            }
            val result = render(input, 31, 44100)
            input.clear()
            assertEquals(input, result)
        }
    }

    @Test fun returnToDryPreservesFrames() {
        val filter = LoFiFilter(48000)
        var count = 0
        for (enabled in listOf(true, true, false)) {
            filter.enabled = enabled
            val block = buffer(4096)
            repeat(4096) { block.putShort(1200).putShort(-2000) }
            block.flip()
            count += filter.process(block).remaining()
        }
        assertTrue(filter.bypass)
        count += filter.process(null, true).remaining()
        assertEquals(3 * 4096 * 4, count)
    }
}
