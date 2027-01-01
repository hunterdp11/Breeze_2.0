package com.dpx.breeze.data

object TrackMetadata {

    private val junkParenRegex = Regex(
        """[\(\[]\s*(official\s*(music\s*)?video|official\s*audio|official\s*lyric|lyrics?\s*video|audio|video|hd|hq|4k|8k|live|acoustic|cover|remix|karaoke|extended|explicit|clean|instrumental|visualizer|teaser|trailer|slowed\s*\+\s*reverb|lofi|prod\.?|produced\s*by|feat\.?|ft\.?)\b.*?[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val contextParenRegex = Regex(
        """[\(\[](?:from|movie|soundtrack|ost)\s*[:\-]?\s*.*?[\]\)]""",
        RegexOption.IGNORE_CASE
    )
    private val editionParenRegex = Regex(
        """[\(\[](remaster(ed)?|deluxe|anniversary|radio\s*edit|single|bonus\s*track)[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val trailingFeatRegex = Regex(
        """\s*[-|–—]\s*(feat\.?|ft\.?|featuring|with)\s+.*""",
        RegexOption.IGNORE_CASE
    )
    private val trailingTagRegex = Regex(
        """\s*[-|–—]?\s*(official\s*(music\s*)?video|official\s*audio|official\s*lyric|lyrics?\s*video|audio|video|hd|hq|4k|8k|live|acoustic|cover|remix|karaoke|extended|explicit|clean|instrumental)(\s+version)?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val topicSuffixRegex = Regex("""\s*-\s*Topic\s*$""", RegexOption.IGNORE_CASE)
    private val vevoSuffixRegex = Regex("""VEVO\s*$""")
    private val multiSpaceRegex = Regex("""\s+""")
    private val nonAlnumRegex = Regex("""[^a-z0-9]""")
    private val countCompilationRegex = Regex(
        """\b\d+\s*(?:best|top|hit|hits|songs|tracks|golden|nonstop)?\s*(?:songs|tracks|hits)\s*(?:collection|playlist|jukebox|mix|nonstop|marathon|evergreen)?\b""",
        RegexOption.IGNORE_CASE
    )

    private val trailingSeparator = Regex("""\s*[-|–—]\s*$""")
    private val titleSeparator = Regex("""\s*[|•/]+\s*""")
    private val recordLabels = setOf(
        "t-series", "tseries", "t-series apna punjab", "tseries apnapunjab",
        "zee music company", "zee music", "sony music india", "sony music",
        "sonymusicindiavevo", "sonymusic", "yrf", "yash raj films",
        "tips official", "tips", "speed records", "saregama music", "saregama",
        "eros now", "eros music", "aditya music", "lahari music",
        "think music india", "think music", "white hill music", "geet mp3",
        "jjust music", "dm - desi melodies", "desi melodies",
        "desire records", "various artists", "youtube"
    ).map { nonAlnumRegex.replace(it, "") }.distinct()

    // Some catalog shelves omit duration. Catch numbered compilations before
    // they reach Home, including separators, descriptor words and stylized digits.
    private val feedCollection = Regex(
        """\b(?:top|best|greatest)\W*(?:\d{2,3}|1000)\b|\b\d{2,4}\s*\+?(?:[\s\p{P}]+\p{L}+){0,4}[\s\p{P}]*(?:songs|hits|tracks|jukebox|playlist|collection|medley|mashup|nonstop)\b|\b\d+\s*(?:hours?|hrs?)\b""",
        RegexOption.IGNORE_CASE
    )

    private val feedMix = Regex(
        """\b(?:mash[\W_]*ups?|mega[\W_]*mix|non[\W_]*stop|dj[\W_]*set|full[\W_]*album|juke[\W_]*box|compilation|medley|playlist|song[\W_]*collection|greatest[\W_]*hits|(?:top|best)[\W_]*(?:\d+[\W_]*)?(?:trending|viral|songs|hits|tracks)|trending[\W_]*(?:songs|hits|tracks|mix)|\d{2,}[\W_]*min(?:ute)?s?[\W_]*(?:mix|songs))\b""",
        RegexOption.IGNORE_CASE
    )

    fun isFeedSong(item: MediaItem): Boolean {
        if ((item.duration ?: 0L) > 480_000L || !isSingleMusicTrack(item)) return false
        val title = java.text.Normalizer.normalize(item.title, java.text.Normalizer.Form.NFKC)
        val normalized = title.replace('_', ' ').replace("\u200B", "")
        return !feedCollection.containsMatchIn(normalized) && !feedMix.containsMatchIn(normalized)
    }

    val feedAndUpNextJunkMarkers = listOf(
        "top 100",
        "top 50",
        "top 40",
        "top 20",
        "top 10",
        "full album",
        "jukebox",
        "nonstop",
        "non-stop",
        "mashup",
        "megamix",
        "mixtape",
        "1 hour",
        "2 hour",
        "continuous mix",
        "best of ",
        "all songs of",
        "hits collection",
        "back to back",
        "slowed",
        "sped up",
        "speed up",
        "nightcore",
        "8d audio",
        "karaoke",
        "reaction",
        "podcast",
        "interview",
        "tutorial",
        "trailer",
        "teaser",
        "looped"
    )

    // Queue ranking and playback validation often normalize the same credits.
    // Never hold the cache lock during regex matching or retain long input.
    private class Credits : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 384

        inline fun clean(raw: String, normalize: (String) -> String): String {
            if (raw.length > 256) return normalize(raw)
            synchronized(this) { get(raw) }?.let { return it }
            val result = normalize(raw)
            synchronized(this) { put(raw, result) }
            return result
        }
    }

    private val artists = Credits()
    private val titles = Credits()

    fun cleanTitle(title: String): String = titles.clean(title) { normalizeTitle(it) }

    private fun normalizeTitle(title: String): String {
        var cleaned = title
        cleaned = junkParenRegex.replace(cleaned, "")
        cleaned = contextParenRegex.replace(cleaned, "")
        cleaned = editionParenRegex.replace(cleaned, "")
        cleaned = trailingFeatRegex.replace(cleaned, "")
        cleaned = trailingTagRegex.replace(cleaned, "")
        cleaned = cleaned.replace(trailingSeparator, "")
        if (cleaned.contains('|') || cleaned.contains('•') || cleaned.contains(" / ")) {
            val segments = cleaned.split(titleSeparator).filter { it.isNotBlank() }
            if (segments.isNotEmpty()) {
                cleaned = segments.first().trim()
            }
        }
        return multiSpaceRegex.replace(cleaned, " ").trim().ifBlank { title.trim() }
    }

    fun cleanArtist(artist: String): String = artists.clean(artist) { raw ->
        multiSpaceRegex.replace(
            raw
                .replace(topicSuffixRegex, "")
                .replace(vevoSuffixRegex, ""),
            " "
        ).trim()
    }

    fun isRecordLabel(artist: String): Boolean {
        val norm = nonAlnumRegex.replace(artist.lowercase(), "")
        if (norm.isEmpty()) return false
        return recordLabels.any { norm.contains(it) }
    }

    fun isValidVideoId(id: String): Boolean =
        id.length == 11 && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }

    /**
     * Enforces single-track music hygiene for Breeze:
     * rejects missing/invalid IDs, compilations ("Top 100", jukeboxes, full albums,
     * mashups, nonstop mixes), podcasts/reactions, and overly short (<45s) or long tracks.
     */
    fun isSingleMusicTrack(
        item: MediaItem,
        maxDurationSec: Long = 480L,
        seedTitleLower: String = "",
        allowRequestedQueryMarkers: Boolean = false
    ): Boolean {
        if (!isValidVideoId(item.id)) return false
        val titleLower = item.title.trim().lowercase()
        if (titleLower.isEmpty()) return false

        val durMs = item.duration
        if (durMs != null && durMs > 0L) {
            val durSec = durMs / 1000L
            if (durSec < 45L) return false
            if (durSec > maxDurationSec) return false
        }

        for (marker in feedAndUpNextJunkMarkers) {
            if (titleLower.contains(marker)) {
                val allowedBySeed = seedTitleLower.isNotEmpty() && seedTitleLower.contains(marker)
                if (!allowedBySeed && !allowRequestedQueryMarkers) return false
            }
        }

        if (!allowRequestedQueryMarkers && countCompilationRegex.containsMatchIn(titleLower)) {
            if (titleLower.contains("songs") || titleLower.contains("tracks") ||
                titleLower.contains("hits") || titleLower.contains("jukebox") ||
                titleLower.contains("playlist") || titleLower.contains("collection")
            ) {
                return false
            }
        }

        return true
    }

    private val searchHardJunkMarkers = listOf(
        "top 100",
        "top 50",
        "top 40",
        "1 hour",
        "2 hour",
        "continuous mix",
        "full album",
        "jukebox",
        "nonstop",
        "non-stop",
        "megamix",
        "all songs of",
        "hits collection",
        "back to back",
        "podcast",
        "interview",
        "tutorial",
        "reaction"
    )

    /**
     * Permissive track hygiene for direct user search: keeps official audio, music videos,
     * acoustic/live/lofi/slowed/mashup/remix versions up to 15 minutes while filtering out
     * multi-hour jukeboxes, full albums, podcasts, and reaction videos.
     */
    fun isSearchMusicTrack(
        item: MediaItem,
        maxDurationSec: Long = 900L,
        allowRequestedQueryMarkers: Boolean = false
    ): Boolean {
        if (!isValidVideoId(item.id)) return false
        val titleLower = item.title.trim().lowercase()
        if (titleLower.isEmpty()) return false

        val durMs = item.duration
        if (durMs != null && durMs > 0L) {
            val durSec = durMs / 1000L
            if (durSec < 30L) return false
            if (durSec > maxDurationSec) return false
        }

        if (!allowRequestedQueryMarkers) {
            for (marker in searchHardJunkMarkers) {
                if (titleLower.contains(marker)) return false
            }
            if (countCompilationRegex.containsMatchIn(titleLower)) {
                if (titleLower.contains("songs") || titleLower.contains("tracks") ||
                    titleLower.contains("hits") || titleLower.contains("jukebox") ||
                    titleLower.contains("playlist") || titleLower.contains("collection")
                ) {
                    return false
                }
            }
        }

        return true
    }

    private val matchPunctuation = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val artistSeparator = Regex("""\s*(?:,|&|;|\s+(?:feat\.?|ft\.?|and|x)\s+)\s*""", RegexOption.IGNORE_CASE)
    private val versionMarker = Regex(
        """\b(?:live|cover|remix|acoustic|instrumental|karaoke|slowed|sped up|nightcore|reverb|lofi|8d|mashup|extended)\b"""
    )

    private fun matchKey(value: String) = matchPunctuation.replace(value.lowercase(), " ").trim()

    // The catalog and the artist's Topic channel use different romanizations.
    // Restrict aliases to full artist names, never song titles or partial matches.
    private fun creditKey(value: String): String = when (val key = matchKey(value)) {
        "jeet ganguly" -> "jeet gannguli"
        "k k" -> "kk"
        "akhtar channal", "akhtar chanal" -> "akhtar chanal zahri"
        else -> key
    }

    private fun versions(value: String) = versionMarker.findAll(matchKey(value)).map { it.value }.toSet()

    // Older playlist rows sometimes stored the single's name as the artist.
    // A duplicate label cannot identify a performer on a Topic channel.
    fun hasTitleAsArtist(title: String, artist: String): Boolean {
        val name = matchKey(cleanTitle(title))
        return name.isNotEmpty() && name == matchKey(cleanTitle(cleanArtist(artist)))
    }

    fun durationMatches(expected: Long?, actual: Long?): Boolean =
        expected == null || expected <= 0 || actual == null || actual <= 0 ||
            kotlin.math.abs(expected - actual) <= 8_000L

    // Old imports may have saved another recording's ID. Check the metadata
    // already returned with the stream, without another request on normal plays.
    fun recordingConflicts(title: String, artist: String, videoTitle: String, channel: String): Boolean {
        val expected = matchKey(cleanTitle(title))
        val actual = matchKey(cleanTitle(videoTitle))
        if (expected.isEmpty() || actual.isEmpty()) return false
        if (topicSuffixRegex.containsMatchIn(channel) && hasTitleAsArtist(title, artist)) {
            // Only trust the requested ID when the title and edition agree.
            return expected != actual || versions(title) != versions(videoTitle)
        }
        val requestedCredit = cleanArtist(artist).split(artistSeparator, limit = 2).first()
        val channelCredit = cleanArtist(channel).split(artistSeparator, limit = 2).first()
        val expectedArtist = creditKey(requestedCredit)
        val actualArtist = creditKey(channelCredit)
        if (topicSuffixRegex.containsMatchIn(channel) && expectedArtist == actualArtist &&
            !requestedCredit.equals(channelCredit, ignoreCase = true) &&
            matchKey(requestedCredit) != matchKey(channelCredit) && versions(title) != versions(videoTitle)
        ) return true
        // Auto-generated Topic channels identify performers. Ordinary channel
        // names may identify labels or uploaders instead.
        if (topicSuffixRegex.containsMatchIn(channel) && expectedArtist.isNotBlank() &&
            expectedArtist != "unknown artist" && !isRecordLabel(artist) &&
            actualArtist.isNotBlank() && actualArtist != expectedArtist &&
            cleanArtist(artist).split(artistSeparator).none { creditKey(it) == actualArtist } &&
            actualArtist.all { it.code < 128 } && expectedArtist.all { it.code < 128 } &&
            (expectedArtist == "kk" || actualArtist == "kk" ||
                (!actualArtist.contains(expectedArtist) && !expectedArtist.contains(actualArtist)))
        ) return true
        // Allow translations, transliterations and different punctuation.
        if (!expected.all { it.code < 128 } || !actual.all { it.code < 128 }) return false
        val compactExpected = expected.replace(" ", "")
        val compactActual = actual.replace(" ", "")
        if (compactActual == compactExpected) return false
        if (topicSuffixRegex.containsMatchIn(channel)) return true
        // Label uploads often include credits before or after the song name.
        return " $expected " !in " ${matchKey(videoTitle)} "
    }

    private val doubledConsonant = Regex("""([bcdfghjklmnpqrstvwxyz])\1+""")
    private val fullLatinName = Regex("""[a-z]{3,}(?: [a-z]{3,})+""")

    fun confirmSharedRelease(
        id: String, title: String, artist: String, durationMs: Long?,
        streamTitle: String, channel: String, catalog: List<MediaItem>
    ): Boolean {
        if (!topicSuffixRegex.containsMatchIn(channel)) return false
        val recording = matchingRecording(title, artist, durationMs, catalog.filter { it.id == id })
            ?: return false
        if (matchesCatalogStream(recording, streamTitle, channel)) return true
        // Only reconcile spelling variants on the original ID with independent
        // catalog evidence. Never use approximate credits to select another ID.
        if ((durationMs ?: 0L) <= 0L || matchKey(title) != matchKey(streamTitle) ||
            matchKey(recording.title) != matchKey(streamTitle)) return false
        val topic = matchKey(cleanArtist(channel))
        if (!fullLatinName.matches(topic)) return false
        val normalized = doubledConsonant.replace(topic, "$1")
        return cleanArtist(recording.artist).split(artistSeparator).any {
            val credit = matchKey(it)
            fullLatinName.matches(credit) && doubledConsonant.replace(credit, "$1") == normalized
        }
    }

    // Some catalog releases are hosted on a shared "Release - Topic" channel.
    // Only use this after matchingRecording has independently identified the artist.
    fun matchesCatalogStream(recording: MediaItem, streamTitle: String, channel: String): Boolean {
        if (channel.trim().equals("Release - Topic", ignoreCase = true) ||
            channel.trim().equals("Various Artists - Topic", ignoreCase = true)) {
            val expected = matchKey(cleanTitle(recording.title))
            return expected.isNotEmpty() && expected == matchKey(cleanTitle(streamTitle)) &&
                versions(recording.title) == versions(streamTitle)
        }
        return !recordingConflicts(recording.title, recording.artist, streamTitle, channel)
    }

    // Unavailable imports sometimes carry the length of a different video.
    // Only relax duration for one unambiguous, fully credited catalog edition.
    fun replacementForUnavailable(
        title: String, artist: String, durationMs: Long?, candidates: List<MediaItem>
    ): MediaItem? {
        matchingRecording(title, artist, durationMs, candidates)?.let { return it }
        // A plain title can identify several songs by the same artist.
        if (versions(title).isEmpty()) return null
        val name = matchKey(title)
        val performer = creditKey(cleanArtist(artist))
        if (name.isBlank() || performer.isBlank() || performer == "unknown artist" ||
            hasTitleAsArtist(title, artist) || isRecordLabel(artist)) return null
        val exact = candidates.filter {
            isValidVideoId(it.id) && matchKey(it.title) == name &&
                creditKey(cleanArtist(it.artist)) == performer && (it.duration ?: 0L) > 0L
        }
        val first = exact.firstOrNull() ?: return null
        val lengths = exact.mapNotNull { it.duration }
        return first.takeIf { lengths.max() - lengths.min() <= 8_000L }
    }

    // A search result must pass identity checks before duration can rank it.
    fun matchingRecording(
        title: String,
        artist: String,
        durationMs: Long?,
        candidates: List<MediaItem>
    ): MediaItem? {
        val name = matchKey(cleanTitle(title))
        val performer = creditKey(cleanArtist(artist))
        if (name.isBlank() || performer.isBlank() || performer == "unknown artist") return null
        val requestedVersions = versions(title)
        val primary = creditKey(cleanArtist(artist).split(artistSeparator, limit = 2).first())
        val expected = durationMs?.takeIf { it > 0L }
        return candidates.asSequence().filter { candidate ->
            if (!isValidVideoId(candidate.id) || versions(candidate.title) != requestedVersions) return@filter false
            val candidateArtist = cleanArtist(candidate.artist)
            val candidateName = matchKey(cleanTitle(candidate.title))
            val artistMatches = creditKey(candidateArtist) == performer ||
                (primary.isNotBlank() && creditKey(candidateArtist.split(artistSeparator, limit = 2).first()) == primary) ||
                (expected != null && primary == performer && !isRecordLabel(artist) &&
                    candidateArtist.split(artistSeparator).any { creditKey(it) == performer })
            val titleMatches = candidateName == name || candidateName == "$performer $name"
            val length = candidate.duration?.takeIf { it > 0L }
            artistMatches && titleMatches &&
                (expected == null || (length != null && durationMatches(expected, length)))
        }.minByOrNull { candidate ->
            val length = candidate.duration?.takeIf { it > 0L }
            when {
                expected == null -> 0L
                length == null -> Long.MAX_VALUE
                else -> kotlin.math.abs(expected - length)
            }
        }
    }

    fun sanitizeItem(item: MediaItem): MediaItem {
        val cleanedTitle = cleanTitle(item.title).ifBlank { item.title }
        val cleanedArtist = cleanArtist(item.artist).let {
            if (it.isBlank() || it.equals("youtube", ignoreCase = true)) "Unknown Artist" else it
        }
        if (item.title == cleanedTitle && item.artist == cleanedArtist) return item
        return item.copy(title = cleanedTitle, artist = cleanedArtist)
    }
}
