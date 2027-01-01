package com.dpx.breeze.data

import org.junit.Assert.*
import org.junit.Test

class RecordingIdentityTest {
    @Test fun filmVersionRejectsOtherEditionsEvenWithinDurationTolerance() {
        val name = "AFGHAN JALEBI (FILM VERSION)"
        val singer = "AKHTAR CHANNAL"
        val channel = "Akhtar Chanal Zahri - Topic"
        val film = MediaItem("abcdefghijk", name, "$singer, PRITAM", null, 225_000L)
        assertTrue(TrackMetadata.durationMatches(film.duration, 224_206L))
        assertFalse(TrackMetadata.recordingConflicts(name, singer, "AFGHAN JALEBI (FILM Version)", channel))
        for (edition in listOf("YA BABA", "DUMBEK VERSION", "MULTILINGUAL VERSION")) {
            val other = film.copy(id = "abcdefghijl", title = "AFGHAN JALEBI ($edition)", duration = 231_000L)
            assertTrue(TrackMetadata.recordingConflicts(name, singer, other.title, channel))
            assertNull(TrackMetadata.replacementForUnavailable(name, singer, film.duration, listOf(other)))
        }
    }

    @Test fun spellingVariationNeedsSameCatalogIdAndExactEdition() {
        val row = MediaItem("abcdefghijk", "Song (Film Version)", "Ravi Kumar", null, 225_000L)
        fun confirmed(candidate: MediaItem, stream: String = row.title) =
            TrackMetadata.confirmSharedRelease(row.id, row.title, row.artist, row.duration,
                stream, "Ravvi Kumar - Topic", listOf(candidate))
        assertTrue(confirmed(row))
        assertFalse(confirmed(row.copy(id = "abcdefghijl")))
        assertFalse(confirmed(row.copy(duration = 260_000L)))
        assertFalse(confirmed(row, "Song (Remix)"))
        assertFalse(confirmed(row.copy(artist = "Ravi Singh")))
    }

    @Test fun dottedKKCreditMatchesTheTopicChannelOnlyForTheRequestedRecording() {
        val name = "Make Some Noise For The Desi Boyz"
        val song = MediaItem("abcdefghijk", name, "K.K., Bob", null, 245_000L)
        assertTrue(TrackMetadata.durationMatches(song.duration, 244_067L))
        assertFalse(TrackMetadata.recordingConflicts(name, "K.K.", name, "KK - Topic"))
        assertFalse(TrackMetadata.recordingConflicts(name, "KK", name, "K.K. - Topic"))
        assertTrue(TrackMetadata.confirmSharedRelease(song.id, name, "K.K.", song.duration,
            name, "KK - Topic", listOf(song)))
        assertTrue(TrackMetadata.recordingConflicts(name, "K.K.", "$name (Remix)", "KK - Topic"))
        assertTrue(TrackMetadata.recordingConflicts(name, "K.K.", name, "Nakkash - Topic"))
        assertTrue(TrackMetadata.recordingConflicts(name, "K.K.", "Another Song", "KK - Topic"))
    }

    private val title = "Mur Mon"
    private val artist = "Zubeen Garg"
    private val film = MediaItem("SU6McXo-K6E", "Mur Mon (From Roi Roi Binale)",
        "Zubeen Garg, Sweety Das", null, 192_000L)
    private val other = MediaItem("abcdefghijk", title, artist, null, 270_000L)

    @Test fun topicSingerCanDifferFromPlaylistComposerOnlyWithCatalogEvidence() {
        val song = MediaItem("GeWnEyQRCUs", "Jo Tere Sang", "Jeet Gannguli, Mustafa Zahid, Sayeed Quadri", null, 307_000L)
        fun confirmed(row: MediaItem, channel: String = "Mustafa Zahid - Topic") =
            TrackMetadata.confirmSharedRelease(song.id, song.title, "Jeet Gannguli", song.duration,
                song.title, channel, listOf(row))
        assertTrue(confirmed(song))
        assertTrue(confirmed(song.copy(artist = "Mustafa Zahid, Jeet Gannguli")))
        assertFalse(confirmed(song, "Unrelated - Topic"))
        assertFalse(confirmed(song.copy(artist = "Mustafa Zahid")))
        assertFalse(confirmed(song.copy(id = "abcdefghijk")))
        assertFalse(confirmed(song.copy(title = "Jo Tere Sang (Remix)")))
        assertFalse(confirmed(song.copy(duration = 250_000L)))
    }

    @Test fun playlistAndTopicSpellingCanDifferOnTheSameRecording() {
        val track = MediaItem("GeWnEyQRCUs", "Jo Tere Sang", "Jeet Gannguli", null, 307_000L)
        val channel = "Jeet Ganguly - Topic"
        assertTrue(TrackMetadata.durationMatches(track.duration, 306_173L))
        assertFalse(TrackMetadata.recordingConflicts(track.title, track.artist, track.title, channel))
        assertFalse(TrackMetadata.recordingConflicts(track.title, "Jeet Ganguly", track.title, "Jeet Gannguli - Topic"))
        assertTrue(TrackMetadata.recordingConflicts(track.title, track.artist, "Another Song", channel))
        assertTrue(TrackMetadata.recordingConflicts(track.title, track.artist, track.title, "Other Ganguly - Topic"))
        assertTrue(TrackMetadata.recordingConflicts(track.title, track.artist, "Jo Tere Sang (Remix)", channel))
        assertFalse(TrackMetadata.durationMatches(track.duration, 270_000L))
    }

    @Test fun streamLengthMustAgreeWithCatalog() {
        assertFalse(TrackMetadata.durationMatches(193_000L, other.duration))
        assertTrue(TrackMetadata.durationMatches(193_000L, film.duration))
        assertTrue(TrackMetadata.durationMatches(null, film.duration))
    }

    @Test fun preferFilmRecordingEvenIfNamesakeRanksFirst() {
        assertEquals(film, TrackMetadata.matchingRecording(title, artist, 193_000L, listOf(other, film)))
        assertNull(TrackMetadata.replacementForUnavailable(title, artist, 193_000L, listOf(other)))
        assertNull(TrackMetadata.matchingRecording(title, artist, 193_000L, listOf(other.copy(duration = null))))
    }

    @Test fun rejectPartialTitlesButAcceptCreditedUploads() {
        fun conflict(name: String, channel: String = "Zubeen Garg - Topic") =
            TrackMetadata.recordingConflicts(title, artist, name, channel)
        assertTrue(conflict("Mur Prem"))
        assertTrue(conflict("Mur Mon Aji"))
        assertTrue(conflict("Mon", "Label"))
        assertFalse(conflict(film.title))
        assertFalse(conflict("Zubeen Garg | Mur Mon | Official Audio", "Label"))
        assertTrue(TrackMetadata.matchesCatalogStream(film, title, "Release - Topic"))
    }
}
