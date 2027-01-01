package com.dpx.breeze.data

// Local suggestions are available before the first network request.
val genreArtists = linkedMapOf(
    "Bollywood" to listOf("Arijit Singh", "Shreya Ghoshal", "Pritam", "A.R. Rahman"),
    "Hollywood" to listOf("Lady Gaga", "Billie Eilish", "Adele", "The Weeknd"),
    "Pop" to listOf("Taylor Swift", "Dua Lipa", "Sabrina Carpenter", "Bruno Mars"),
    "Punjabi" to listOf("Diljit Dosanjh", "Karan Aujla", "AP Dhillon", "Shubh"),
    "Hip-hop" to listOf("Kendrick Lamar", "Drake", "DIVINE", "Eminem"),
    "Indie" to listOf("Prateek Kuhad", "Anuv Jain", "The Local Train", "Laufey"),
    "R&B" to listOf("The Weeknd", "SZA", "Frank Ocean", "H.E.R."),
    "Rock" to listOf("Coldplay", "Linkin Park", "Queen", "Arctic Monkeys"),
    "Electronic" to listOf("Avicii", "Calvin Harris", "ODESZA", "Alan Walker"),
    "Tamil" to listOf("Anirudh Ravichander", "Ilaiyaraaja", "Yuvan Shankar Raja"),
    "Telugu" to listOf("Devi Sri Prasad", "Thaman S", "Sid Sriram"),
    "K-pop" to listOf("BTS", "BLACKPINK", "TWICE", "Stray Kids"),
    "Hindi classics" to listOf("Kishore Kumar", "Lata Mangeshkar", "Mohammed Rafi"),
    "Acoustic" to listOf("Ed Sheeran", "Damien Rice", "Jack Johnson"),
    "Lo-fi" to listOf("Jinsang", "Nujabes", "idealism"),
    "Jazz" to listOf("Miles Davis", "John Coltrane", "Ella Fitzgerald"),
    "Classical" to listOf("Ludovico Einaudi", "Yo-Yo Ma", "Ravi Shankar"),
    "Latin" to listOf("Bad Bunny", "KAROL G", "Shakira"),
    "Afrobeats" to listOf("Burna Boy", "Tems", "Rema")
)

data class MusicTaste(val genres: List<String> = emptyList(), val artists: List<String> = emptyList()) {
    fun suggestedArtists(): List<String> {
        fun roundRobin(names: Collection<String>): List<String> {
            val groups = names.mapNotNull(genreArtists::get)
            return (0 until (groups.maxOfOrNull { it.size } ?: 0))
                .flatMap { i -> groups.mapNotNull { it.getOrNull(i) } }
        }
        return (roundRobin(genres) + roundRobin(genreArtists.keys - genres.toSet())).distinct()
    }

    // Rotate through larger selections without one network call per selected artist.
    fun queries(rotation: Long): List<String> {
        fun List<String>.window(limit: Int): List<String> {
            if (isEmpty()) return emptyList()
            val start = (rotation % size).toInt()
            return List(minOf(limit, size)) { this[(start + it) % size] }
        }
        val names = artists.window(if (genres.isEmpty()) 4 else if (genres.size == 1) 3 else 2)
        val styles = genres.window(4 - names.size)
        return names.map { "$it songs" } + styles.map {
            if (it == "Hollywood") "Hollywood movie soundtrack hits English songs" else "$it music hits"
        }
    }
}

internal fun homeRefreshDue(last: Long, now: Long): Boolean =
    last <= 0L || now < last || now - last >= 86_400_000L
