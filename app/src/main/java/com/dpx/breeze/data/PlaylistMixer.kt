package com.dpx.breeze.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.log10

internal object PlaylistMixer {
    private const val BREEZE_AUTHORSHIP = "Breeze Playlist Mixer / DpX9"

    const val LIMIT = 200

    private fun key(song: MediaItem) =
        UpNextEngine.canonicalTrackKey(song.title, song.artist).ifBlank { song.id }

    // Take turns so even a large first playlist leaves room for later selections.
    fun merge(sources: List<List<MediaItem>>): List<MediaItem> {
        val ids = hashSetOf<String>()
        val recordings = hashSetOf<String>()
        val queues = sources.map { it.iterator() }
        val result = mutableListOf<MediaItem>()
        while (result.size < LIMIT) {
            val before = result.size
            for (queue in queues) {
                while (queue.hasNext()) {
                    val song = queue.next()
                    if (song.id.isBlank() || !ids.add(song.id) || !recordings.add(key(song))) continue
                    result.add(song)
                    break
                }
                if (result.size == LIMIT) break
            }
            if (result.size == before) break
        }
        return result
    }

    internal data class Pick(val song: MediaItem, val plays: Long = 0, val albumAudio: Boolean = false)

    fun rank(
        pools: List<List<Pick>>, known: Sequence<MediaItem>, blocked: Set<String>
    ): List<MediaItem> {
        val ids = blocked.toMutableSet()
        val keys = hashSetOf<String>()
        known.forEach { ids.add(it.id); keys.add(key(it)) }
        val best = linkedMapOf<String, Pick>()
        val scores = mutableMapOf<String, Double>()
        for (pool in pools) {
            val seen = hashSetOf<String>()
            pool.forEachIndexed { index, pick ->
                val song = pick.song
                if (song.id in ids || !TrackMetadata.isFeedSong(song)) return@forEachIndexed
                val identity = key(song)
                if (identity in keys || !seen.add(identity)) return@forEachIndexed
                val old = best[identity]
                if (old == null || (pick.albumAudio && !old.albumAudio) || pick.plays > old.plays) {
                    best[identity] = pick
                }
                // Agreement across song radios, position within each radio and
                // catalog play counts all contribute, without raw counts dominating.
                scores[identity] = scores.getOrDefault(identity, 0.0) + 1.0 + 12.0 / (index + 6)
            }
        }
        val ordered = best.entries.sortedByDescending { (identity, pick) ->
            scores.getValue(identity) + 0.32 * log10(1.0 + pick.plays) + if (pick.albumAudio) 0.3 else 0.0
        }
        val artists = mutableMapOf<String, Int>()
        val buckets = List(8) { mutableListOf<MediaItem>() }
        for ((_, pick) in ordered) {
            val artist = UpNextEngine.primaryArtistKey(pick.song.artist).ifBlank { pick.song.id }
            val count = artists.getOrDefault(artist, 0)
            if (count >= buckets.size || !ids.add(pick.song.id)) continue
            artists[artist] = count + 1
            buckets[count].add(TrackMetadata.sanitizeItem(pick.song))
        }
        return buckets.flatten().take(LIMIT)
    }

    suspend fun discover(
        sources: List<List<MediaItem>>, known: Sequence<MediaItem>, blocked: Set<String>,
        radio: suspend (MediaItem) -> List<MediaItem>,
        catalog: suspend (String) -> List<InnerTubeClient.CatalogSong>
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val sample = merge(sources.map { songs ->
            songs.filter { it.id !in blocked && TrackMetadata.isFeedSong(it) }
        })
        val artists = sample.distinctBy { UpNextEngine.primaryArtistKey(it.artist) }
        val seeds = (artists.take(8) + sample.take(8)).distinctBy { it.id }.take(8)
        val requests = mutableListOf<suspend () -> List<Pick>>()
        seeds.forEach { seed ->
            if (TrackMetadata.isValidVideoId(seed.id)) requests.add { radio(seed).map { Pick(it) } }
        }
        val frequency = sample.groupingBy { UpNextEngine.primaryArtistKey(it.artist) }.eachCount()
        artists.sortedByDescending { frequency[UpNextEngine.primaryArtistKey(it.artist)] ?: 0 }
            .take(4).forEach { seed ->
                val artist = UpNextEngine.primaryArtistKey(seed.artist)
                if (artist.isNotBlank()) requests.add {
                    catalog(artist).filter { artist in UpNextEngine.extractArtistTokens(it.track.artist) }
                        .map { Pick(it.track, it.plays, true) }
                }
            }
        val pools = requests.chunked(4).flatMap { batch ->
            batch.map { fetch ->
                async {
                    try {
                        withTimeoutOrNull(5_000) { fetch() }.orEmpty()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.awaitAll()
        }
        rank(pools, sources.asSequence().flatten() + known, blocked)
    }
}
