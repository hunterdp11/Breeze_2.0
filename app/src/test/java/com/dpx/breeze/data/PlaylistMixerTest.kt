package com.dpx.breeze.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PlaylistMixerTest {
    private fun song(n: Int) = MediaItem(n.toString().padStart(11, '0'), "Song $n", "Artist $n", null, 180_000)

    @Test fun mergeAlternatesAndDeduplicatesWithoutChangingSources() {
        val original = listOf(song(1), song(2), song(3))
        val other = listOf(song(1).copy(id = song(5).id), song(4), song(2))
        assertEquals(listOf(song(1), song(4), song(2), song(3)), PlaylistMixer.merge(listOf(original, other)))
        assertEquals(3, original.size)
        assertEquals(3, other.size)
    }

    @Test fun bothOutputsStopAtTwoHundred() {
        val sources = listOf((1..400).map(::song), (401..800).map(::song))
        val merged = PlaylistMixer.merge(sources)
        assertEquals(200, merged.size)
        assertEquals(song(500), merged.last())
        val picks = sources.flatten().map { PlaylistMixer.Pick(it) }
        assertEquals(200, PlaylistMixer.rank(listOf(picks), emptySequence(), emptySet()).size)
    }

    @Test fun discoveryFiltersKnownBlockedAndRepeatedRecordingsAndRewardsPopularAudio() {
        val popular = song(4)
        val radio = listOf(song(1), song(2), song(3), popular, song(1).copy(id = song(9).id))
        val audio = popular.copy(id = song(6).id)
        val pools = listOf(radio.map { PlaylistMixer.Pick(it) },
            listOf(PlaylistMixer.Pick(audio, 5_000_000, true)))
        assertEquals(listOf(audio, song(3)),
            PlaylistMixer.rank(pools, sequenceOf(song(1)), setOf(song(2).id)))
    }

    @Test fun artistSearchAndRadioAreScopedToInputsAndPartialFailuresAreRecoverable() = runBlocking {
        val sources = listOf(listOf(song(1)), listOf(song(2)))
        val popular = song(5).copy(artist = song(2).artist)
        val tracks = PlaylistMixer.discover(sources, sequenceOf(song(7)), emptySet(),
            radio = { if (it == song(1)) error("offline") else listOf(song(2), song(7), song(3)) },
            catalog = { listOf(InnerTubeClient.CatalogSong(popular, 90_000_000, ""),
                InnerTubeClient.CatalogSong(song(9), 200_000_000, "")) })
        assertEquals(setOf(popular, song(3)), tracks.toSet())
    }
}
