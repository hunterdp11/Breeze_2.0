package com.dpx.breeze.ui.screens

import com.dpx.breeze.data.LyricLine
import com.dpx.breeze.data.LyricWord
import org.junit.Assert.*
import org.junit.Test

class LyricTimingTest {
    @Test fun estimatedSweepUsesTheWholePhrase() {
        for (duration in listOf(950L, 2600L, 3000L, 4500L, 4501L, 5000L)) {
            val words = LyricLine(1200L, 1200L + duration, "sample timing test").resolvedWords
            assertEquals(1200L, words.first().startMs)
            assertTrue(kotlin.math.abs(1200L + duration - words.last().endMs) <= 1L)
            assertTrue(words.zipWithNext().all { (a, b) -> a.endMs == b.startMs })
        }
        assertTrue(LyricLine(0L, 18000L, "sample").resolvedWords.last().endMs < 18000L)
    }

    @Test fun exactWordsAndSilentLeadInArePreserved() {
        val words = listOf(LyricWord("sample", 1400, 1800), LyricWord("test", 2600, 3010))
        assertSame(words, LyricLine(1000L, 4500L, "sample test", words = words).resolvedWords)
        val wave = WordWave(0f, 80f, 1400, 1800)
        assertEquals(0f, wave.lift(1399), 0f)
        assertEquals(0f, wave.brightness(1399), 0f)
        assertTrue(wave.lift(1550) > 0f)
    }

    @Test fun playbackClockWinsAfterSeekConfirmation() {
        val clock = LyricSeekClock()
        clock.seek(12000L, 0L)
        assertEquals(12000L, clock.sample(40000L, 10L))
        assertEquals(11992L, clock.sample(11992L, 40L))
        assertEquals(11992L, clock.sample(11992L, 80L))
        assertEquals(1000L, clock.sample(1000L, 100L))
        clock.seek(30000L, 110L)
        assertEquals(1000L, clock.sample(1000L, 610L))
    }
}
