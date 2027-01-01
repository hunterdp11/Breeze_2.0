package com.dpx.breeze.data

import org.junit.Assert.*
import org.junit.Test

class RadioQueueTest {
    private fun song(n: Int, artist: String = "Band $n") =
        MediaItem(n.toString().padStart(11, '0'), "Song $n", artist, null, 180_000)

    @Test fun pagesIgnoreExistingTracksRecentVersionsAndBlocks() {
        val first = (1..32).map { song(it) }
        val alias = song(1).copy(id = "xyz12345678")
        val pool = listOf(alias, song(32)) + (33..110).map { song(it) }
        val recent = UpNextEngine.canonicalTrackKey(song(34).title, song(34).artist)
        val next = RadioQueue.unique(pool, first, setOf(song(33).id), setOf(recent), RadioQueue.PAGE)
        assertEquals(song(35), next.first())
        assertEquals(RadioQueue.TARGET, (first + next).size)
        assertTrue(RadioQueue.unique(pool, first, emptySet(), emptySet(), 0).isEmpty())
    }

    @Test fun regionalRadioSpacesMatchingArtistsWithoutDroppingSmallCatalogs() {
        val matches = (1..12).map { song(it, "Band") }
        val others = (13..70).map { song(it) }
        val result = RadioQueue.regional(matches + others, song(0, "Band"), false)
        assertEquals(RadioQueue.PAGE, result.size)
        assertEquals(listOf(matches[0], others[0], others[1], others[2], matches[1]), result.take(5))
        assertEquals(matches, RadioQueue.regional(matches, song(0, "Band"), false))
        assertEquals(others.take(32), RadioQueue.regional(others, song(0, "Band"), false))
    }
}
