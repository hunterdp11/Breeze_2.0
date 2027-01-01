package com.dpx.breeze.data

import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackNormalizationTest {
    @Test fun queueAndPlayerCanNormalizeConcurrentlyAcrossEvictions() {
        val executor = Executors.newFixedThreadPool(4)
        try {
            val tasks = List(4) { worker ->
                executor.submit {
                    repeat(600) { n ->
                        val key = (n + worker * 100) % 600
                        assertEquals("Track $key", TrackMetadata.cleanTitle("Track $key | Credits"))
                        assertEquals("Artist $key", TrackMetadata.cleanArtist("Artist $key - Topic"))
                    }
                }
            }
            tasks.forEach { it.get() }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun creditTypesAndFallbacksStaySeparate() {
        val raw = "ExampleVEVO"
        assertEquals("Example", TrackMetadata.cleanArtist(raw))
        assertEquals(raw, TrackMetadata.cleanTitle(raw))
        assertEquals("A", TrackMetadata.cleanTitle("A - "))
        assertTrue(TrackMetadata.isRecordLabel("T-Series"))
        assertFalse(TrackMetadata.isRecordLabel("A Performer"))
        val song = MediaItem("12345678901", "A", "Artist", null)
        assertSame(song, TrackMetadata.sanitizeItem(song))
    }
}
