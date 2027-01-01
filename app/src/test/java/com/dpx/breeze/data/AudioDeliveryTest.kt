package com.dpx.breeze.data

import org.junit.Assert.*
import org.junit.Test

class AudioDeliveryTest {
    @Test fun slowLookupsGetStaggeredAlternativesOnHealthyConnections() {
        val times = listOf("visionos", "android", "ios").map { playbackFallbackDelay(it, false) }
        assertTrue(times.zipWithNext().all { (a, b) -> a < b })
        assertTrue(times.last() < 950L)
        assertEquals(950L, playbackFallbackDelay("android", true))
        assertEquals(950L, playbackFallbackDelay("ios", true))
    }

    @Test fun sustainedWeakReadsOnlyAffectTheStalledStream() {
        val link = AudioDelivery()
        link.record("one", 12_000, 1200, 1200)
        assertFalse(link.needsRescue("one", 128_000, 1200))
        link.record("one", 12_000, 1200, 2400)
        assertTrue(link.needsRescue("one", 128_000, 2400))
        assertFalse(link.needsRescue("one", 48_000, 2400))
        assertFalse(link.needsRescue("two", 128_000, 2400))
        assertFalse(link.needsRescue("one", 128_000, 12000))
        assertFalse(link.constrained(15000))
    }

    @Test fun recoveryImmediatelyRestoresPrefetch() {
        val link = AudioDelivery()
        link.record("a", 22_000, 2500, 2500)
        assertTrue(link.constrained(2500))
        link.record("a", 32_768, 170, 2670)
        assertFalse(link.constrained(2670))
        assertFalse(link.needsRescue("a", 160_000, 2670))
    }

    @Test fun fallbackMustBeSmallerAndFromTheSameAudioSource() {
        val main = AudioCandidate("a", bitrate = 128)
        val low = main.copy(url = "b", bitrate = 48_000)
        val invalid = listOf(main, low.copy(bitrate = 0), low.copy(source = "other"),
            low.copy(mimeType = "video/mp4"), low.copy(bitrate = 112_000))
        assertNull(lighterStream(main, invalid))
        assertEquals(low, lighterStream(main, invalid + low + low.copy(bitrate = 96)))
    }
}
