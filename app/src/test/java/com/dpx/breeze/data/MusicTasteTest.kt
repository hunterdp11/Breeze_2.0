package com.dpx.breeze.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTasteTest {
    @Test fun hollywoodCanBeSelectedAlongsideBollywood() {
        val styles = listOf("Bollywood", "Hollywood")
        val taste = MusicTaste(genres = styles)
        assertEquals(styles.map { genreArtists.getValue(it).first() }, taste.suggestedArtists().take(2))
        assertEquals(styles, taste.queries(0L).map { it.substringBefore(" ") })
    }

    @Test fun hollywoodUsesTheExistingQueryBudget() {
        val taste = MusicTaste(listOf("Hollywood"), listOf("A", "B", "C", "D"))
        val queries = taste.queries(2L)
        assertEquals(4, queries.size)
        assertTrue(queries.last().startsWith("Hollywood"))
    }
}
