package com.dpx.breeze.data

import java.text.Normalizer

data class ReleasePage(
    val items: List<YtmPlaylistItem> = emptyList(),
    val browseId: String? = null,
    val params: String? = null,
    val continuation: String? = null
) {
    val hasMore get() = !browseId.isNullOrBlank() || !continuation.isNullOrBlank()
}

internal object ArtistDirectory {
    private const val BREEZE_AUTHORSHIP = "Breeze Artist Directory / DpX9"

    // The filter and its lazy row key are case-insensitive. Keep the first display spelling.
    fun filterLabels(names: Sequence<String>): List<String> {
        val labels = LinkedHashMap<String, String>()
        val counts = names.map { it.trim() }.filter { it.isNotEmpty() }.groupingBy { label ->
            label.lowercase().also { labels.putIfAbsent(it, label) }
        }.eachCount()
        return counts.entries.sortedByDescending { it.value }.take(6).map { labels.getValue(it.key) }
    }

    private val punctuation = Regex("""[^\p{L}\p{M}\p{N}]""")
    fun key(value: String) = punctuation.replace(
        Normalizer.normalize(value.lowercase(), Normalizer.Form.NFKC), ""
    )

    fun credited(song: MediaItem, name: String): Boolean {
        val artist = key(name)
        return artist.isNotEmpty() && (key(song.artist) == artist ||
            UpNextEngine.extractArtistTokens(song.artist).any { key(it) == artist })
    }

    fun parse(lines: Sequence<String>): Map<MusicLanguage, List<YtmArtistItem>> =
        lines.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 4 || !parts[1].startsWith("UC") || parts[2].isBlank()) return@mapNotNull null
            val language = MusicLanguage.from(parts[0])
            if (language == MusicLanguage.PERSONAL) return@mapNotNull null
            language to YtmArtistItem(parts[1], parts[2], thumbnailUrl = parts[3].ifBlank { null })
        }.groupBy({ it.first }, { it.second })

    // Preferences store names, so avoid assigning a portrait to ambiguous namesakes.
    fun preferencePortraits(directory: Map<MusicLanguage, List<YtmArtistItem>>): Map<String, String> =
        directory.values.flatten().groupBy { key(it.name) }.mapNotNull { (name, entries) ->
            if (name.isBlank() || entries.any { it.id != entries.first().id }) return@mapNotNull null
            entries.firstNotNullOfOrNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }?.let { name to it }
        }.toMap()

    fun browse(
        directory: Map<MusicLanguage, List<YtmArtistItem>>,
        language: MusicLanguage, favorites: Set<String>
    ): List<YtmArtistItem> {
        if (language != MusicLanguage.PERSONAL) return directory[language].orEmpty()
        val preferred = favorites.mapTo(hashSetOf(), ::key)
        val groups = directory.values.toList()
        return (0 until (groups.maxOfOrNull { it.size } ?: 0)).flatMap { index ->
            groups.mapNotNull { it.getOrNull(index) }
        }.distinctBy { it.id }.let { artists ->
            if (preferred.isEmpty()) artists else {
                val (first, rest) = artists.partition { key(it.name) in preferred }
                first + rest
            }
        }
    }

    class Browser(
        private val groups: Map<MusicLanguage, List<YtmArtistItem>>,
        favorites: Set<String>
    ) {
        private val all = browse(groups, MusicLanguage.PERSONAL, favorites)
        private val names = all.associate { it.name to key(it.name) }

        fun artists(language: MusicLanguage) =
            if (language == MusicLanguage.PERSONAL) all else groups[language].orEmpty()

        fun matches(query: String, followed: List<YtmArtistItem>, remote: List<YtmArtistItem>) =
            search(query, if (followed.isEmpty()) all else followed + all, remote, names)
    }

    fun search(
        query: String, local: List<YtmArtistItem>, remote: List<YtmArtistItem>,
        normalized: Map<String, String> = emptyMap()
    ): List<YtmArtistItem> {
        val term = key(query)
        if (term.isEmpty()) return emptyList()
        fun normalizedName(artist: YtmArtistItem) = normalized[artist.name] ?: key(artist.name)
        val matches = local.filter { normalizedName(it).contains(term) }
        val named = remote.filter { normalizedName(it).contains(term) }
        val results = if (matches.isEmpty() && named.isEmpty()) remote else matches + named
        val (exact, partial) = results.distinctBy { it.id }.partition { normalizedName(it) == term }
        return exact + partial
    }

    // "Featured on" often points to another artist's compilation.
    fun mixes(name: String, candidates: List<YtmPlaylistItem>): List<YtmPlaylistItem> {
        val artist = key(name)
        if (artist.isEmpty()) return emptyList()
        val words = Regex("""[^\p{L}\p{M}\p{N}]+""")
        return candidates.filter {
            if (artist.length <= 3) artist in it.title.lowercase().split(words)
            else key(it.title).contains(artist)
        }.sortedByDescending { mix ->
            val title = mix.title.lowercase()
            when {
                mix.author.contains("YouTube Music", true) -> 4
                title.startsWith("top songs") || title.startsWith("presenting") -> 3
                title.contains("remix") || title.contains("dj ") || title.contains("live show") -> 0
                title.contains("hits") || title.contains("best of") -> 2
                else -> 1
            }
        }.distinctBy { it.id.removePrefix("VL") }.distinctBy { key(it.title) }.take(16)
    }

    fun toggle(current: List<YtmArtistItem>, artist: YtmArtistItem): List<YtmArtistItem> =
        if (current.any { it.id == artist.id }) current.filterNot { it.id == artist.id }
        else listOf(artist) + current
}
