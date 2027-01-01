package com.dpx.breeze.data

import org.junit.Assert.*
import org.junit.Test

class MusicLanguageTest {
    private val song = MediaItem("a1234567890", "Silent Sky", "Test Artist", null, 210_000)

    @Test fun requiresPositiveEvidence() {
        val bodo = MusicLanguage.BODO
        assertTrue(bodo.acceptsCollection("Bodo Evergreen Songs"))
        assertFalse(bodo.acceptsCollection("Bodo and Assamese songs"))
        assertFalse(bodo.acceptsCollection("Bodoni"))
        assertFalse(bodo.accepts(song, false))
        assertTrue(bodo.accepts(song, true))
        assertFalse(bodo.accepts(song.copy(title = "Hindi Love Song"), true))
        assertFalse(bodo.accepts(song.copy(duration = 700_000), true))
        assertTrue(MusicLanguage.ASSAMESE.acceptsCollection("অসমীয়া গান"))
        assertEquals(MusicLanguage.PERSONAL, MusicLanguage.from("unknown"))
    }

    @Test fun deduplicatesAcrossShelvesAndHonorsBlocks() {
        val raw = mapOf("popular" to listOf(song), "fresh" to listOf(song.copy(id = "b1234567890"))).mapValues { LanguageFeed.Pool(it.value) }
        assertEquals(listOf(song), LanguageFeed.shelves(raw, emptySet(), MusicLanguage.BODO).values.flatten())
        assertTrue(LanguageFeed.shelves(raw, setOf(song.id, "b1234567890"), MusicLanguage.BODO).isEmpty())
    }

    @Test fun prefersFeaturedAudioAndRetainsVideoOnlySongs() {
        val zubeen = song.copy(id = "z1234567890", artist = "Zubeen Garg")
        val video = zubeen.copy(id = "v1234567890")
        val onlyVideo = song.copy(id = "o1234567890", title = "Only Here")
        val pool = LanguageFeed.Pool(listOf(video, onlyVideo, song, zubeen), setOf(song.id, zubeen.id))
        val raw = mapOf("popular" to pool)
        assertEquals(listOf(zubeen, song, onlyVideo),
            LanguageFeed.shelves(raw, emptySet(), MusicLanguage.ASSAMESE)["popular"])
        assertEquals(listOf(song, video, onlyVideo),
            LanguageFeed.shelves(raw, setOf(zubeen.id), MusicLanguage.ASSAMESE)["popular"])
    }

    @Test fun usesAlbumArtFromAnotherShelfWithoutDroppingPopularSlot() {
        val audio = song.copy(id = "b1234567890", artUri = "album")
        val raw = mapOf("popular" to LanguageFeed.Pool(listOf(song)),
            "classic" to LanguageFeed.Pool(listOf(audio), setOf(audio.id)))
        assertEquals(mapOf("popular" to listOf(audio)),
            LanguageFeed.shelves(raw, emptySet(), MusicLanguage.BODO))
        assertEquals(mapOf("popular" to listOf(song)),
            LanguageFeed.shelves(raw, setOf(audio.id), MusicLanguage.BODO))
    }

    @Test fun verifiedBodoSinglesRequireBothTitleAndArtist() {
        val single = song.copy(title = "Nwi Aamokhi", artist = "Bigrai Brahma & Sulekha Basumatary")
        assertTrue(LanguageFeed.matchesBodoSingle(single, single.title))
        assertFalse(LanguageFeed.matchesBodoSingle(single.copy(artist = "Other"), single.title))
        assertFalse(LanguageFeed.matchesBodoSingle(single.copy(title = "Unknown"), "Unknown"))
    }

    @Test fun parsesCatalogPopularityWithoutMistakingDurationsForCounts() {
        assertEquals(4_300_000L, LanguageFeed.playCount("4.3M plays"))
        assertEquals(1_700_000_000L, LanguageFeed.playCount("1.7B plays"))
        assertEquals(142_000L, LanguageFeed.playCount("142K views"))
        assertEquals(1_024L, LanguageFeed.playCount("1,024 plays"))
        assertEquals(0L, LanguageFeed.playCount("4:05"))
        assertEquals(0L, LanguageFeed.playCount(null))
    }

    @Test fun rejectsPlaylistContaminationAndCrossoverHits() {
        val bodo = MusicLanguage.BODO
        val assamese = MusicLanguage.ASSAMESE
        val hit = song.copy(title = "Ya Ali", artist = "Zubeen Garg")
        val regional = hit.copy(title = "Siri Siri Laswe Laswe")
        assertFalse(LanguageFeed.supported(assamese, hit, collections = 1))
        assertFalse(LanguageFeed.supported(bodo, hit, searchMatch = true))
        assertFalse(LanguageFeed.supported(bodo, song.copy(title = "I Met Her Again"), collections = 2))
        assertFalse(LanguageFeed.supported(bodo, song.copy(title = "Bodo Jater Lao"), searchMatch = true))
        assertTrue(LanguageFeed.supported(bodo, regional, searchMatch = true))
        assertFalse(LanguageFeed.supported(assamese, regional, collections = 2))
        assertTrue(LanguageFeed.supported(assamese, hit.copy(title = "Endhar Hobo Nuware"),
            "Golden Collection Of Zubeen Vol - I", searchMatch = true))
        assertFalse(LanguageFeed.supported(MusicLanguage.TAMIL, song, collections = 1))
        assertTrue(LanguageFeed.supported(MusicLanguage.TAMIL, song, collections = 2))
    }

    @Test fun playsRankAudioStablyBeforeVideoFallbacks() {
        val video = song.copy(id = "v1234567890", title = "Only video")
        val popular = song.copy(id = "p1234567890", title = "Popular")
        val pool = LanguageFeed.Pool(listOf(video, song, popular), setOf(song.id, popular.id),
            mapOf(video.id to 200_000L, popular.id to 90_000L, song.id to 100L))
        assertEquals(listOf(popular, song, video),
            LanguageFeed.shelves(mapOf("popular" to pool), emptySet(), MusicLanguage.BODO)["popular"])
    }

    @Test fun importedSingleLabelDoesNotRejectOriginalTopicStream() {
        fun conflict(artist: String, stream: String, channel: String = "Release - Topic") =
            TrackMetadata.recordingConflicts("Ang Nagirw", artist, stream, channel)
        assertFalse(conflict("Ang Nagirw", "Ang Nagirw"))
        assertFalse(conflict("Ang Nagirw (From \"Album\")", "Ang Nagirw", "Derhasad Boro - Topic"))
        assertTrue(conflict("Ang Nagirw", "Ang Nagirw (Remix)"))
        assertTrue(conflict("Ang Nagirw", "Ang Nagirw Again"))
        assertTrue(conflict("Other Artist", "Ang Nagirw", "Derhasad Boro - Topic"))
    }

    @Test fun sharedReleaseMustMatchIdArtistTitleAndDuration() {
        val track = MediaItem("0iUulLkihXw", "Ang Nagirw", "Derhasad Boro,Fungbili Basumatary", null, 277_000)
        val other = track.copy(id = "LRPHiuqZvdg", artist = "Ranzasha", duration = 193_000)
        fun confirmed(candidate: MediaItem, title: String = track.title) = TrackMetadata.confirmSharedRelease(
            track.id, track.title, track.artist, track.duration, title, "Release - Topic", listOf(other, candidate))
        assertTrue(confirmed(track))
        assertFalse(confirmed(track.copy(id = other.id)))
        assertFalse(confirmed(track.copy(artist = other.artist)))
        assertFalse(confirmed(track.copy(duration = other.duration)))
        assertFalse(confirmed(track, "Ang Nagirw (Remix)"))
        assertTrue(LanguageFeed.supported(MusicLanguage.BODO, track, searchMatch = true))
    }
}
