package com.dpx.breeze.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueArtworkTest {
    @Test fun smallAlbumAndVideoCovers() {
        val album = "https://lh3.googleusercontent.com/cover"
        assertEquals("$album=w160-h160-c-l90-rj", queueArtworkUrl("$album=w544-h544-c-l90-rj"))
        val video = "https://i.ytimg.com/vi/abc123_-XYZ"
        assertEquals("$video/mqdefault.jpg", queueArtworkUrl("$video/hq720.jpg"))
    }

    @Test fun keepLocalSignedAndUnknownImagesIntact() {
        listOf(
            "content://media/album/42",
            "file:///downloads/cover.jpg",
            "https://example.org/cover=w544-h544-c-l90-rj",
            "https://i.ytimg.com/vi/abc123_-XYZ/hq720.jpg?token=example",
            "https://lh3.googleusercontent.com/cover=w544-h544-c-l90-rj?size=original"
        ).forEach { assertEquals(it, queueArtworkUrl(it)) }
    }
}
