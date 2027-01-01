package com.dpx.breeze.data

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class BreezeFlowTest {
    private val now = 1_800_000_000_000L
    private fun song(n: Int, artist: String = "Artist $n") =
        MediaItem("song" + n.toString().padStart(7, '0'), "Song $n", artist, null, 210000)
    private val pool = (1..40).map { song(it) }
    private fun event(item: MediaItem, played: Boolean, age: Long = 0L) = FlowEvent(
        item.id, BreezeFlow.key(item), BreezeFlow.artist(item), played, now - age, "")
    private fun rank(taste: BreezeFlow.Taste, items: List<MediaItem> = pool) =
        BreezeFlow.rank(items, MusicLanguage.PERSONAL, taste, emptyList(), emptySet(), emptySet(), 28, now, Random(42))

    @Test fun listensUseActualPlayedTimeOnlyOnce() {
        val listen = FlowListen()
        assertNull(listen.tick(0, 200000, true))
        assertNull(listen.tick(4000, 200000, false))
        assertEquals(false, listen.tick(1200, 200000, true))
        assertNull(listen.tick(100000, 200000, false))
        listen.reset()
        assertNull(listen.tick(74000, 200000, false))
        assertEquals(true, listen.tick(1000, 200000, false))
        assertNull(listen.tick(2000, 200000, true))
        listen.reset()
        assertEquals(true, listen.tick(40000, 60000, false))
    }

    @Test fun languageCatalogNeverFallsBackToUnverifiedLikes() {
        for (language in MusicLanguage.entries.drop(1)) {
            val conflicting = if (language == MusicLanguage.ENGLISH) "Hindi" else "English"
            val items = listOf(song(1), song(2).copy(title = "$conflicting song"))
            val taste = BreezeFlow.Taste(likes = listOf(song(3)), pins = listOf(song(4)), history = listOf(song(5)))
            val results = BreezeFlow.rank(items, language, taste, emptyList(), emptySet(), emptySet(), 30)
            assertEquals(language.name, listOf(song(1)), results)
            assertTrue(BreezeFlow.rank(emptyList(), language, taste, emptyList(), emptySet(), emptySet(), 10).isEmpty())
        }
    }

    @Test fun likedAndFollowedArtistsGetABoostAndNewArtistsStillAppear() {
        val favorites = (1..15).map { song(it, "Favorite") }
        val taste = BreezeFlow.Taste(likes = favorites, preferred = listOf("Favorite"))
        val list = rank(taste, favorites + pool.drop(15))
        assertEquals("Favorite", list.first().artist)
        assertTrue(list.take(5).any { it.artist != "Favorite" })
        assertTrue(list.take(15).zipWithNext().none { (a,b) -> a.artist == b.artist })
        assertEquals(28, list.size)
    }

    @Test fun skipsCoolDownRecordingsAndDecay() {
        val a = song(1)
        val alt = a.copy(id = song(2).id)
        val skipped = event(a, false)
        assertTrue(rank(BreezeFlow.Taste(events = listOf(skipped)), listOf(a, alt)).isEmpty())
        assertEquals(listOf(a), rank(BreezeFlow.Taste(events = listOf(event(a,false,3*86400000L))), listOf(a, alt)))
        assertEquals(listOf(a), rank(BreezeFlow.Taste(events = listOf(skipped, event(a,true))), listOf(a)))
    }

    @Test fun excludesHiddenRecentQueuedAndDuplicateRecordings() {
        val taste = BreezeFlow.Taste(hidden = setOf(song(1).id), hiddenKeys = setOf(BreezeFlow.key(song(2))))
        val list = BreezeFlow.rank(pool + song(3).copy(id = song(91).id) + song(6).copy(id = song(92).id),
            MusicLanguage.PERSONAL, taste, listOf(song(3)), setOf(song(4).id), setOf(BreezeFlow.key(song(5))), 90)
        assertEquals(pool.drop(5).toSet(), list.toSet())
        assertEquals(35, list.size)
    }

    @Test fun feedbackIsBoundedAndCorruptDataRecovers() {
        var raw = "bad"
        for (i in 0..244) raw = FlowEvent.append(raw, event(song(i), true))
        assertEquals(240, FlowEvent.read(raw).size)
        assertEquals(event(song(244),true), FlowEvent.read(raw).last())
    }

    @Test fun artistsLearnFromSustainedListeningAndSkips() {
        val a = song(99, "Singer")
        val positive = BreezeFlow.Taste(events = List(4) { event(a,true) })
        val negative = BreezeFlow.Taste(events = List(4) { event(a,false) })
        val input = pool.take(10) + song(11, "Singer")
        assertTrue(rank(positive, input).indexOf(input.last()) < rank(negative, input).indexOf(input.last()))
    }

    @Test fun smallCatalogRestartsWithoutCurrentHiddenOrSkippedSongs() {
        val tracks = pool.take(4)
        val taste = BreezeFlow.Taste(hidden = setOf(song(2).id), events = listOf(event(song(3), false)),
            likes = listOf(song(9)))
        assertEquals(listOf(song(1)), BreezeFlow.restart(tracks, MusicLanguage.BODO, taste, tracks, 8))
        assertTrue(BreezeFlow.restart(listOf(song(4)), MusicLanguage.BODO, taste, tracks, 8).isEmpty())
    }

    @Test fun adjacentArtistsInRecentSessionsInfluenceDiscovery() {
        val anchor = song(50, "River")
        val companion = song(51, "Sun")
        val inputs = pool.take(12) + song(52, "Sun")
        fun position(gap: Long): Int {
            val events = listOf(event(anchor,true,4*gap), event(companion,true,3*gap),
                event(anchor,true,2*gap), event(companion,true,gap), event(anchor,true))
            val taste = BreezeFlow.Taste(events = events, preferred = inputs.take(5).map { it.artist })
            return (0..20).sumOf { seed ->
                BreezeFlow.rank(inputs, MusicLanguage.HINDI, taste,
                    emptyList(), emptySet(), emptySet(), 13, now, Random(seed)).indexOf(inputs.last())
            }
        }
        assertTrue(position(100000L) < position(2400000L))
    }
}
