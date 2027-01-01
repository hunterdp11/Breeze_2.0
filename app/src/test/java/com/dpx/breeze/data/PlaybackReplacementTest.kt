package com.dpx.breeze.data

import org.junit.Assert.*
import org.junit.Test

class PlaybackReplacementTest {
    private val song = MediaItem("abcdefghijk", "Death Is No More (Slowed)", "BLESSED MANE", null, 173_000)
    private fun recover(vararg options: MediaItem) = TrackMetadata.replacementForUnavailable(
        song.title, song.artist, 105_000L, options.toList()
    )

    @Test fun unavailableImportCanHaveStaleDuration() {
        assertEquals(song, recover(song))
        assertNull(TrackMetadata.matchingRecording(song.title, song.artist, 105_000L, listOf(song)))
    }

    @Test fun refusesOtherArtistsAndEditions() {
        assertNull(recover(song.copy(artist = "Another artist"), song.copy(title = "Death Is No More"),
            song.copy(title = "Death Is No More (Super Slowed)")))
    }

    @Test fun prefersOriginalLengthAndRejectsAmbiguousAlternates() {
        val other = song.copy(id = "01234567890", duration = 210_000)
        assertNull(recover(song, other))
        val close = other.copy(duration = 106_000)
        assertEquals(close, recover(song, close))
    }
}
