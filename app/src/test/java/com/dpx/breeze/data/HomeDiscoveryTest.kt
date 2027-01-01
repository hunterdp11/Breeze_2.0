package com.dpx.breeze.data

import org.junit.Assert.*
import org.junit.Test

class HomeDiscoveryTest {
    private fun song(index: Int) = MediaItem("v" + index.toString().padStart(10, '0'),
        "Silent Sky $index", "Artist $index", null, 205_000)

    @Test fun nextRowsSkipDuplicateRecordingsAndBlocks() {
        val duplicate = song(1).copy(id = song(4).id)
        assertEquals(listOf(song(3)), HomeDiscovery.unique(
            listOf(duplicate, song(1), song(2), song(3), song(3)), listOf(listOf(song(1))), setOf(song(2).id)
        ))
    }

    @Test fun discoveryIsBoundedAndHasDistinctKeysInEveryLanguage() {
        assertEquals(24, HomeDiscovery.unique((1..100).map(::song), emptyList(), emptySet()).size)
        for (language in MusicLanguage.entries) {
            val plan = DiscoveryShelf.plan(language)
            assertTrue(plan.size >= 9)
            assertEquals(plan.size, plan.distinctBy { it.key }.size)
            if (language != MusicLanguage.PERSONAL) assertTrue(plan.all { it.query.isNotEmpty() && it.mix < 0 })
        }
    }

    @Test fun languageDiscoveryFavorsKnownArtistsWithinAudioTier() {
        val key = DiscoveryShelf.LOVE.key
        val first = song(1)
        val favorite = song(2).copy(artist = "Zubeen Garg")
        val video = song(3).copy(artist = "Zubeen Garg")
        val pool = LanguageFeed.Pool(listOf(video, first, favorite), setOf(first.id, favorite.id))
        val ranked = LanguageFeed.shelves(mapOf(key to pool), emptySet(), MusicLanguage.ASSAMESE,
            setOf(UpNextEngine.primaryArtistKey(favorite.artist)))
        assertEquals(listOf(favorite, first, video), ranked[key])
    }
}
