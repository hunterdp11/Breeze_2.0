package com.dpx.breeze.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackVibeTest {
    @Test fun swipeVisitsEveryPresetAndWrapsInBothDirections() {
        var current = PlaybackVibe.ORIGINAL
        val seen = mutableSetOf<PlaybackVibe>()
        repeat(PlaybackVibe.entries.size) {
            seen += current
            val next = current.adjacent(forward = true)
            assertEquals(current, next.adjacent(forward = false))
            current = next
        }
        assertEquals(PlaybackVibe.entries.toSet(), seen)
        assertEquals(PlaybackVibe.ORIGINAL, current)
        assertEquals(PlaybackVibe.LOFI, current.adjacent(forward = false))
    }
}
