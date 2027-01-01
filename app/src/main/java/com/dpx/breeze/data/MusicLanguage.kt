package com.dpx.breeze.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

// A title returned by a free-text search is not itself evidence of language.
// Require an explicitly tagged song or membership in a single-language collection.
enum class MusicLanguage(val code: String, val nativeName: String, vararg aliases: String) {
    PERSONAL("", ""),
    ASSAMESE("as", "অসমীয়া", "axomiya", "asomiya", "assamese"),
    BODO("brx", "बड़ो", "bodo", "bodoland", "बर'"),
    BENGALI("bn", "বাংলা", "bangla"),
    HINDI("hi", "हिन्दी", "bollywood"),
    ENGLISH("en", "English"),
    PUNJABI("pa", "ਪੰਜਾਬੀ"),
    TAMIL("ta", "தமிழ்", "kollywood"),
    TELUGU("te", "తెలుగు", "tollywood"),
    MALAYALAM("ml", "മലയാളം"),
    KANNADA("kn", "ಕನ್ನಡ"),
    MARATHI("mr", "मराठी"),
    SPANISH("es", "Español", "espanol"),
    KOREAN("ko", "한국어", "k-pop", "kpop"),
    JAPANESE("ja", "日本語", "j-pop", "jpop");

    val english = name.lowercase().replaceFirstChar { it.uppercase() }
    private val marker = if (code.isEmpty()) null else Regex(
        (listOf(english, nativeName) + aliases).distinct().joinToString("|", "(?<![\\p{L}\\p{M}])(?:", ")(?![\\p{L}\\p{M}])") {
            Regex.escape(it)
        }, RegexOption.IGNORE_CASE
    )
    private fun marked(text: String) = marker?.containsMatchIn(text) == true

    fun acceptsCollection(title: String) = marked(title) && !mixed.containsMatchIn(title) &&
        entries.none { it != this && it.marked(title) }

    fun accepts(item: MediaItem, inCollection: Boolean): Boolean {
        if (!inCollection && !marked(item.title)) return false
        if (entries.any { it != this && it.marked(item.title) }) return false
        if (mixed.containsMatchIn(item.title) || !TrackMetadata.isFeedSong(item)) return false
        return item.duration == null || item.duration in 60_000..480_000
    }

    companion object {
        private val mixed = Regex("""\b(?:multilingual|bilingual|mixed languages|all languages|mashups?|jukebox|nonstop|instrumentals?|karaoke|ringtones?|podcasts?|shorts|lofi)\b""", RegexOption.IGNORE_CASE)
        fun from(code: String?) = entries.firstOrNull { it.code == code } ?: PERSONAL
    }
}

internal object LanguageFeed {
    private const val BREEZE_AUTHORSHIP = "Breeze Language Feed / DpX9"

    val keys = listOf("popular", "fresh", "classic")

    private suspend fun <T> safe(block: suspend () -> List<T>): List<T> =
        try { block() } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { emptyList() }

    private val featured = mapOf(
        MusicLanguage.ASSAMESE to listOf("Zubeen Garg", "Papon", "Dikshu", "Neel Akash"),
        MusicLanguage.BODO to listOf("Bigrai Brahma", "Derhasad Boro", "Jelsing Basumatary", "Phungja Muchahary"),
        MusicLanguage.BENGALI to listOf("Arijit Singh", "Anupam Roy", "Shreya Ghoshal"),
        MusicLanguage.HINDI to listOf("Arijit Singh", "Shreya Ghoshal", "Jubin Nautiyal"),
        MusicLanguage.ENGLISH to listOf("Taylor Swift", "The Weeknd", "Ed Sheeran"),
        MusicLanguage.PUNJABI to listOf("Diljit Dosanjh", "Karan Aujla", "AP Dhillon"),
        MusicLanguage.TAMIL to listOf("Anirudh Ravichander", "A.R. Rahman", "Yuvan Shankar Raja"),
        MusicLanguage.TELUGU to listOf("Sid Sriram", "Thaman S", "Devi Sri Prasad"),
        MusicLanguage.MALAYALAM to listOf("Vineeth Sreenivasan", "K.S. Harisankar", "Sithara Krishnakumar"),
        MusicLanguage.KANNADA to listOf("Vijay Prakash", "Sonu Nigam", "Arjun Janya"),
        MusicLanguage.MARATHI to listOf("Ajay-Atul", "Shreya Ghoshal", "Avadhoot Gupte"),
        MusicLanguage.SPANISH to listOf("Bad Bunny", "Karol G", "Shakira"),
        MusicLanguage.KOREAN to listOf("BTS", "BLACKPINK", "IU"),
        MusicLanguage.JAPANESE to listOf("YOASOBI", "Kenshi Yonezu", "Ado")
    )

    // These Bodo releases have no language marker in their catalog titles.
    // Match both credited artist and title, never the artist alone.
    private val bodoSingles = listOf("Nwi Aamokhi", "Raidao Langw")

    internal fun matchesBodoSingle(item: MediaItem, title: String): Boolean =
        title in bodoSingles && item.title.equals(title, true) &&
            item.artist.substringBefore(",").substringBefore(" & ").trim().equals("Bigrai Brahma", true) &&
            MusicLanguage.BODO.accepts(item, true)

    private val countPattern = Regex("""([\d,.]+)\s*([KMB]?)\s*(?:plays?|views?)""", RegexOption.IGNORE_CASE)

    internal fun playCount(label: String?): Long {
        val match = countPattern.matchEntire(label?.trim().orEmpty()) ?: return 0
        val value = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return 0
        val unit = when (match.groupValues[2].uppercase()) {
            "K" -> 1_000L
            "M" -> 1_000_000L
            "B" -> 1_000_000_000L
            else -> 1L
        }
        return (value * unit).toLong()
    }

    private val bodoLabel = Regex("""\b(?:bodo (?:music|song|video|audio|album|romantic|movie|film|official|traditional|folk|modern)|bodoland)\b""", RegexOption.IGNORE_CASE)
    private val bodoCredits = Regex("""\b(?:basumatary|basumatari|narzary|narzari|muchahary|mooshahary|swargiary|bodo songs|derhasad boro|bigrai brahma|gautam brahma|gautom brahma)\b""", RegexOption.IGNORE_CASE)
    private val bodoWords = Regex("""\b(?:nwng\w*|angni|angkhou|bwisag\w*|mwjwng\w*|gwsw\w*|jwng\w*|fwi|harsing|onnai|baokhungri|siri siri laswe laswe|mulugkhou)\b""", RegexOption.IGNORE_CASE)
    private val assameseCredits = Regex("""\b(?:neel akash|dikshu|kusum koilash|priyanka bharali|achurjya borpatra|deepshikha bora|bipin chawdang|vreegu kashyap|deeplina deka|nirmali das|nahid afrin)\b""", RegexOption.IGNORE_CASE)
    private val assameseWords = Regex("""[ৰৱ]|\b(?:bihu\w*|axom\w*|xopun\w*|morom\w*|tumak|tumare|bukute|dihing|nohole|suwali|hiyare|borokhun\w*|dusokure|ahe oi|batore|dexote|kune|mayabini|mon jai|ukha ukha|ejak|sayar dore)\b""", RegexOption.IGNORE_CASE)
    private val assameseAlbums = Regex("""\b(?:golden collection of zubeen|hiya diya niya|mur xuria geet|baahi|zubeen manesor gaan)\b""", RegexOption.IGNORE_CASE)
    private val variants = Regex("""\b(?:slowed|sped up|reverb|remix|cover version|cover song|nightcore|8d)\b""", RegexOption.IGNORE_CASE)

    // A query is only a way to find candidates. Require corroboration before
    // ranking so an unrelated global hit cannot win on play count alone.
    internal fun supported(
        language: MusicLanguage, item: MediaItem, album: String = "",
        collections: Int = 0, official: Boolean = false, searchMatch: Boolean = false
    ): Boolean {
        if (!language.accepts(item, true) || variants.containsMatchIn(item.title)) return false
        val title = item.title
        val bodo = bodoWords.containsMatchIn(title) || bodoCredits.containsMatchIn(item.artist)
        val assamese = assameseWords.containsMatchIn(title) || assameseCredits.containsMatchIn(item.artist)
        if (language == MusicLanguage.ASSAMESE && bodo) return false
        if (language == MusicLanguage.BODO) {
            // "Bodo" alone also occurs as a word in unrelated titles.
            return !assamese && (bodo || bodoLabel.containsMatchIn(title) ||
                bodoLabel.containsMatchIn(album) || bodoSingles.any { matchesBodoSingle(item, it) })
        }
        if (language.acceptsCollection(title) || language.acceptsCollection(album)) return true
        val corroborated = official || collections >= 2 || (collections > 0 && searchMatch)
        return when (language) {
            MusicLanguage.ASSAMESE -> assameseCredits.containsMatchIn(item.artist) ||
                (assameseWords.containsMatchIn(title) && (collections > 0 || searchMatch)) ||
                (item.artist.contains("Zubeen Garg", true) && assameseAlbums.containsMatchIn(album)) ||
                corroborated
            else -> corroborated
        }
    }

    data class Pool(val tracks: List<MediaItem>, val audioIds: Set<String> = emptySet(),
                    val plays: Map<String, Long> = emptyMap())

    suspend fun fetch(client: InnerTubeClient, language: MusicLanguage, key: String): Pool =
        withContext(Dispatchers.IO) {
            val era = when (key) {
                "fresh" -> "new songs " + java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
                "classic" -> "old evergreen songs"
                else -> DiscoveryShelf.regional.firstOrNull { it.key == key }?.query ?: "top hits songs"
            }
            val query = language.english + " " + era
            val lead = featured[language]?.firstOrNull()
            val queries = buildList {
                add(query)
                if (key == "popular" && lead != null) add("$lead ${language.english}")
                if (key == "classic" && lead != null) add("$lead ${language.english} evergreen songs")
                if (language == MusicLanguage.BODO && key == "popular") {
                    add("Sulekha Basumatary Bodo songs")
                    add("Derhasad Boro Bodo songs")
                }
            }
            val searches = queries.map { term -> async { safe { client.searchCatalog(term) } } }
            val collections = safe { client.searchYtmPlaylists(query) }
                .filter { language.acceptsCollection(it.title) }
                .sortedByDescending { it.author.equals("YouTube Music", true) }
                .distinctBy { it.id }.take(3)
            val results = collections.map { playlist ->
                async {
                    safe { listOfNotNull(client.fetchYtmPlaylist(playlist.id, maxPages = 1)) }
                        .map { it to playlist.author.equals("YouTube Music", true) }
                }
            }.awaitAll().flatten()
            val audioIds = results.flatMapTo(hashSetOf()) { it.first.audioIds }
            val official = hashSetOf<String>()
            val membership = mutableMapOf<String, Int>()
            val tracks = results.flatMap { (playlist, editorial) ->
                playlist.tracks.onEach {
                    membership[it.id] = membership.getOrDefault(it.id, 0) + 1
                    if (editorial) official.add(it.id)
                }
            }
            val catalog = searches.awaitAll().flatten().distinctBy { it.track.id }
            val albums = catalog.associate { it.track.id to it.album }
            val plays = catalog.associate { it.track.id to it.plays }
            val audio = catalog.map { it.track }
            audio.mapTo(audioIds) { it.id }
            val approved = (audio + tracks).distinctBy { it.id }.filter { item ->
                supported(language, item, albums[item.id].orEmpty(), membership[item.id] ?: 0,
                    item.id in official, item.id in plays)
            }
            val replacements = approved.map { item ->
                if (item.id in audioIds) item else
                    TrackMetadata.matchingRecording(item.title, item.artist, item.duration, audio)
                        ?.takeIf { language.accepts(it, true) } ?: item
            }
            Pool((replacements + approved).distinctBy { it.id }.map(TrackMetadata::sanitizeItem), audioIds, plays)
        }

    fun shelves(raw: Map<String, Pool>, blocked: Set<String>, language: MusicLanguage,
                favoriteArtists: Set<String> = emptySet()): Map<String, List<MediaItem>> {
        val seen = hashSetOf<String>()
        val ids = blocked.toMutableSet()
        val shelves = linkedMapOf<String, List<MediaItem>>()
        val artists = featured[language].orEmpty()
        fun identity(item: MediaItem) = UpNextEngine.canonicalTrackKey(item.title, item.artist)
        val counts = raw.values.flatMap { it.plays.entries }.associate { it.key to it.value }
        val audioBySong = raw.values.flatMap { pool ->
            pool.tracks.filter { it.id in pool.audioIds && it.id !in blocked }
        }.sortedBy { counts[it.id] ?: 0L }.associateBy(::identity)
        val audioIds = audioBySong.values.mapTo(hashSetOf()) { it.id }
        for (key in keys + DiscoveryShelf.regional.map { it.key }) {
            val pool = raw[key] ?: continue
            val candidates = pool.tracks.filter { it.id !in ids }
                .map { audioBySong[identity(it)] ?: it }.distinctBy { it.id }
            // Stable catalog order breaks ties. A modest taste boost preserves
            // popularity within each format, including when counts are absent.
            val ranked = candidates.sortedByDescending { item ->
                val count = counts[item.id] ?: 0L
                if (UpNextEngine.primaryArtistKey(item.artist) in favoriteArtists) count * 1.25 + 1 else count.toDouble()
            }
            val songs = ranked.groupBy { it.id in audioIds }.let { groups ->
                listOf(true, false).flatMap { audio ->
                    val tier = groups[audio].orEmpty()
                    if (key != "popular") tier else {
                        val highlights = artists.flatMap { name ->
                            tier.filter { it.artist.equals(name, true) }.take(2)
                        }.sortedByDescending { counts[it.id] ?: 0L }
                        // Give the most listened-to recording first position.
                        tier.take(1).filter { (counts[it.id] ?: 0L) > 0L } + highlights.take(3) + tier
                    }
                }
            }.asSequence().filter { ids.add(it.id) }
                .filter { seen.add(identity(it)) }
                .take(24).toList()
            if (songs.isNotEmpty()) shelves[key] = songs
        }
        return shelves
    }
}
