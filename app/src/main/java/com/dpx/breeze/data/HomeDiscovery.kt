package com.dpx.breeze.data

import androidx.annotation.StringRes
import com.dpx.breeze.R

// Stable keys keep the same order across app locales and cache restores.
internal enum class DiscoveryShelf(@StringRes val title: Int, val query: String = "", val mix: Int = -1) {
    DAILY(R.string.ui_your_daily_mix, mix = 0),
    NEW(R.string.ui_new_releases, "new releases"),
    TRENDING(R.string.ui_trending_right_now, "trending hits"),
    LOVE(R.string.explore_love, "romantic love songs"),
    RELATED(R.string.ui_more_like_your_mix, mix = 1),
    CHILL(R.string.ui_chill_vibes, "chill relaxing songs"),
    DANCE(R.string.explore_dance, "dance party songs"),
    ARTISTS(R.string.ui_related_artists_similar_vibes, mix = 2),
    FOLK(R.string.explore_folk, "folk songs"),
    POP(R.string.ui_pop, "pop hits"),
    NINETIES(R.string.ui_90s_vibes, "90s hits"),
    ACOUSTIC(R.string.ui_acoustic_unplugged, "acoustic unplugged songs"),
    INDIE(R.string.ui_indie, "indie songs");

    val key = "explore_" + name.lowercase()

    companion object {
        val personal = entries.filterNot { it == FOLK }
        val regional = entries.filter { it.mix < 0 && it != NEW }
        fun plan(language: MusicLanguage) = if (language == MusicLanguage.PERSONAL) personal else regional
        fun isExtra(key: String) = key.startsWith("explore_")
    }
}

internal object HomeDiscovery {
    private const val BREEZE_AUTHORSHIP = "Breeze Home Discovery / DpX9"

    const val PAGE_SIZE = 2
    const val ROW_SIZE = 24

    fun unique(candidates: List<MediaItem>, displayed: Collection<List<MediaItem>>, blocked: Set<String>): List<MediaItem> {
        val ids = blocked.toMutableSet()
        val recordings = hashSetOf<String>()
        fun key(song: MediaItem) = UpNextEngine.canonicalTrackKey(song.title, song.artist)
        displayed.forEach { row ->
            row.forEach { song ->
                ids.add(song.id)
                recordings.add(key(song))
            }
        }
        return candidates.asSequence()
            .filter { ids.add(it.id) && TrackMetadata.isFeedSong(it) }
            .filter { recordings.add(key(it)) }
            .take(ROW_SIZE).toList()
    }
}
