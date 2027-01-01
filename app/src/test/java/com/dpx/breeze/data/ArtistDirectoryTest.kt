package com.dpx.breeze.data

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ArtistDirectoryTest {
    @Test fun artistFiltersMergeCaseVariantsBeforeRanking() {
        val labels = ArtistDirectory.filterLabels(sequenceOf(
            "Guest", " Zubeen Garg ", "ZUBEEN GARG", "zubeen garg", "  ", "A", "B", "C", "D", "E"
        ))
        assertEquals(listOf("Zubeen Garg", "Guest", "A", "B", "C", "D"), labels)
    }

    private val a = YtmArtistItem("UCa", "Artist")
    private val b = a.copy(id = "UCb")

    @Test fun followsAndSearchRespectArtistIdsIncludingNamesakes() {
        val both = ArtistDirectory.toggle(listOf(a), b)
        assertEquals(listOf(b, a), both)
        assertEquals(listOf(a), ArtistDirectory.toggle(both, b))
        assertEquals(listOf(a, b), ArtistDirectory.search("ARTIST", listOf(a), listOf(a, b)))
        assertEquals(listOf(a), ArtistDirectory.search("art", listOf(a), emptyList()))
    }

    @Test fun preferencesUseTheLibraryPortraitForDiljitAndSkipNamesakes() {
        val directory = File("src/main/assets/artist_directory.tsv").useLines { ArtistDirectory.parse(it) }
        val diljit = directory.values.flatten().first { it.name == "Diljit Dosanjh" }
        val photos = ArtistDirectory.preferencePortraits(directory)
        assertFalse(diljit.thumbnailUrl.isNullOrBlank())
        assertEquals(diljit.thumbnailUrl, photos[ArtistDirectory.key(" DILJIT  Dosanjh ")])
        val namesakes = listOf(diljit, diljit.copy(id = "UCother"))
        assertTrue(ArtistDirectory.preferencePortraits(mapOf(MusicLanguage.PUNJABI to namesakes)).isEmpty())
    }

    @Test fun playlistNamesMustIdentifyTheArtist() {
        val unrelated = YtmPlaylistItem("other", "Presenting Kangana Ranaut")
        val hits = YtmPlaylistItem("hits", "Zubeen Garg Hits")
        val top = YtmPlaylistItem("top", "Top Songs - Zubeen Garg")
        assertEquals(listOf(top, hits), ArtistDirectory.mixes("Zubeen Garg",
            listOf(unrelated, hits, top, top.copy(id = "duplicate"))))
        assertTrue(ArtistDirectory.mixes("IU", listOf(YtmPlaylistItem("xx", "Premium"))).isEmpty())
        assertEquals(listOf(a), ArtistDirectory.search("Artist", listOf(a), listOf(b.copy(name = "Unrelated"))))
    }

    @Test fun matchedCreditsCannotUseSimilarArtistNames() {
        val song = MediaItem("abcdefghijk", "Example", "Zubeen Garg & Papon", null)
        assertTrue(ArtistDirectory.credited(song, "Papon"))
        assertFalse(ArtistDirectory.credited(song, "Garg"))
        assertFalse(ArtistDirectory.credited(song, ""))
        assertFalse(TrackMetadata.recordingConflicts("Ya Ali", "Pritam & Zubeen Garg", "Ya Ali", "Zubeen Garg - Topic"))
        assertTrue(TrackMetadata.recordingConflicts("Ya Ali", "Pritam & Zubeen Garg", "Ya Ali", "Other - Topic"))
    }

    @Test fun bodoProfilesAreBrowsableAndSearchableOffline() {
        val directory = File("src/main/assets/artist_directory.tsv").useLines { ArtistDirectory.parse(it) }
        val artists = ArtistDirectory.browse(directory, MusicLanguage.BODO, emptySet())
        assertTrue(artists.size >= 38)
        assertEquals(artists.size, artists.distinctBy { ArtistDirectory.key(it.name) }.size)
        assertTrue(artists.all { it.thumbnailUrl?.startsWith("https://") == true })
        for (name in listOf("Biraj Mushahary", "Menoka Basumatary", "Swrjisuma Bwiswmuthiary")) {
            assertEquals(name, ArtistDirectory.search(name, artists, emptyList()).first().name)
        }
    }

    @Test fun browserSearchPrioritizesExactNamesAndPreservesFollowsAcrossLanguages() {
        val groups = File("src/main/assets/artist_directory.tsv").useLines { ArtistDirectory.parse(it) }
        val browser = ArtistDirectory.Browser(groups, setOf("Juty Daimari"))
        val all = browser.artists(MusicLanguage.PERSONAL)
        assertTrue(all.size >= 600)
        assertEquals("Juty Daimari", all.first().name)
        for ((language, name) in listOf(
            MusicLanguage.ASSAMESE to "Pran Deep",
            MusicLanguage.BODO to "Shristi Brahma",
            MusicLanguage.HINDI to "Kumar Sanu"
        )) {
            val artist = browser.artists(language).single { it.name == name }
            val matches = browser.matches(name.lowercase(), listOf(artist), listOf(artist))
            assertEquals(artist, matches.first())
            assertEquals(1, matches.count { it.id == artist.id })
        }
        assertEquals(a, browser.matches("artist", emptyList(), listOf(a)).first())
    }

    @Test fun everyLanguageHasDistinctProfilesAndAllCombinesWithoutDuplicates() {
        val directory = File("src/main/assets/artist_directory.tsv").useLines { ArtistDirectory.parse(it) }
        for (language in MusicLanguage.entries - MusicLanguage.PERSONAL) {
            val entries = directory.getValue(language)
            val minimum = when (language) {
                MusicLanguage.ASSAMESE, MusicLanguage.HINDI -> 80
                MusicLanguage.BODO -> 65
                else -> 30
            }
            assertTrue(language.code, entries.size >= minimum)
            assertEquals(entries.size, entries.distinctBy { ArtistDirectory.key(it.name) }.size)
            assertTrue(entries.all { it.thumbnailUrl?.startsWith("https://") == true })
            assertEquals(entries.size, entries.distinctBy { it.id }.size)
            assertTrue(entries.all { it.id.matches(Regex("UC[A-Za-z0-9_-]{22}")) })
        }
        val all = ArtistDirectory.browse(directory, MusicLanguage.PERSONAL, setOf("Neel Akash"))
        assertEquals(all.distinctBy { it.id }.size, all.size)
        assertEquals("Neel Akash", all.first().name)
        assertTrue(directory.getValue(MusicLanguage.BODO).any { it.name == "Bigrai Brahma" })
        assertTrue(directory.getValue(MusicLanguage.ASSAMESE).any { it.name == "Zubeen Garg" })
    }
}
