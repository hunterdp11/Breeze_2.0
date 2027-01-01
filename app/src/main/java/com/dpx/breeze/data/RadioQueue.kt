package com.dpx.breeze.data

internal object RadioQueue {
    private const val BREEZE_AUTHORSHIP = "Breeze Radio Queue / DpX9"

    const val PAGE = 32
    const val TARGET = 64
    const val REFILL = 20

    fun canExtend(inRoom: Boolean, host: Boolean, timed: Boolean) = !timed && (!inRoom || host)

    fun unique(
        candidates: List<MediaItem>, queued: List<MediaItem>,
        excluded: Set<String>, recentKeys: Set<String>, limit: Int
    ): List<MediaItem> {
        fun key(item: MediaItem) = UpNextEngine.canonicalTrackKey(item.title, item.artist)
        val ids = queued.mapTo(excluded.toMutableSet()) { it.id }
        val keys = queued.mapTo(recentKeys.toMutableSet(), ::key)
        return candidates.asSequence().filter { ids.add(it.id) && keys.add(key(it)) }.take(limit).toList()
    }

    fun regional(pool: List<MediaItem>, seed: MediaItem, shuffle: Boolean): List<MediaItem> {
        val artist = UpNextEngine.primaryArtistKey(seed.artist)
        val related = pool.partition { UpNextEngine.primaryArtistKey(it.artist) == artist }
        val favorites = related.first.iterator()
        val others = (if (shuffle) related.second.shuffled() else related.second).iterator()
        return buildList {
            while (size < PAGE && (others.hasNext() || favorites.hasNext())) {
                add(if (favorites.hasNext() && (size % 4 == 0 || !others.hasNext())) favorites.next() else others.next())
            }
        }
    }
}
