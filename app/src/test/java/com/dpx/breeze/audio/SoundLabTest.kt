package com.dpx.breeze.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class SoundLabTest {
    private val on = SoundLabSettings(enabled = true)
    private fun signal(rate: Int, hz: Int, amplitude: Int = 4000): ByteBuffer {
        val b = ByteBuffer.allocate(rate * 4).order(ByteOrder.nativeOrder())
        repeat(rate) {
            val x = (amplitude * sin(2 * PI * hz * it / rate)).roundToInt()
            b.putShort(x.toShort()).putShort((-x).toShort())
        }
        b.rewind()
        return b
    }

    @Test fun frequencyResponse() {
        for (rate in listOf(44100, 48000)) {
            fun measure(hz: Int): Double {
                val b = signal(rate, hz)
                SoundLabProcessor(rate, 2).process(b, on)
                val power = (rate/2 until rate).sumOf { b.getShort(it * 4).toDouble().pow(2) }
                return 10 * log10(power * 4 / rate / 4000 / 4000)
            }
            val db = listOf(45, 1000, 10000).map { measure(it) }
            println("$rate Hz: $db dB")
            assertTrue(db[0] in 5.5..7.0 && abs(db[1]) < 0.6 && db[2] in 3.0..4.5)
        }
    }

    @Test fun linkedLimiterAndChunkBoundaries() {
        val a = signal(48000, 35, 32767)
        val b = signal(48000, 35, 32767)
        val loud = on.copy(bass = 4f)
        SoundLabProcessor(48000, 2).process(a, loud)
        val dsp = SoundLabProcessor(48000, 2)
        repeat(100) {
            b.limit((it+1)*1920).position(it*1920)
            dsp.process(b, loud)
            assertEquals(it*1920, b.position())
        }
        assertArrayEquals(a.array(), b.array())
        for (i in 2000 until 48000) {
            val left = a.getShort(i*4).toInt()
            assertTrue(abs(left) <= 32400)
            assertEquals(-left, a.getShort(i*4+2).toInt())
            if (i > 2000) assertTrue(abs(left - a.getShort(i*4-4)) < 2000)
        }
    }

    @Test fun disableReturnsToExactBypass() {
        val b = signal(48000, 45)
        val dry = b.array().clone()
        val dsp = SoundLabProcessor(48000, 2)
        dsp.process(b, SoundLabSettings())
        assertArrayEquals(dry, b.array())
        b.limit(96000)
        dsp.process(b, on)
        b.limit(b.capacity()).position(96000)
        dsp.process(b, SoundLabSettings())
        assertArrayEquals(dry.copyOfRange(102000, dry.size), b.array().copyOfRange(102000, dry.size))
    }
}
