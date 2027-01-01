package com.dpx.breeze.data

import org.json.JSONArray
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random

/** Only elapsed playing time counts. A seek, a failed load or a pause is not a vote. */
internal class FlowListen {
    private var heard = 0L
    private var voted = false

    fun reset() { heard = 0L; voted = false }

    fun tick(elapsed: Long, duration: Long, skipped: Boolean): Boolean? {
        if (voted) return null
        heard += elapsed.coerceAtLeast(0L)
        val engaged = if (duration > 0) (duration * 2 / 3).coerceIn(25_000L, 75_000L) else 75_000L
        val outcome = when {
            heard >= engaged -> true
            skipped && heard in 1_000L..23_000L && (duration <= 0 || duration > 40_000L) -> false
            else -> return null
        }
        voted = true
        return outcome
    }
}

internal data class FlowEvent(
    val id: String, val recording: String, val artist: String, val played: Boolean,
    val at: Long, val language: String
) {
    companion object {
        fun read(raw: String?): List<FlowEvent> = runCatching {
            val rows = JSONArray(raw ?: "[]")
            List(rows.length()) { i ->
                val row = rows.getJSONArray(i)
                FlowEvent(row.getString(0), row.getString(1), row.getString(2),
                    row.getBoolean(3), row.getLong(4), row.getString(5))
            }
        }.getOrDefault(emptyList())

        fun append(raw: String?, event: FlowEvent): String {
            val rows = JSONArray()
            for (e in read(raw).takeLast(239) + event) {
                if (event.at - e.at > 90L * 86400000) continue
                rows.put(JSONArray().put(e.id).put(e.recording).put(e.artist).put(e.played).put(e.at).put(e.language))
            }
            return rows.toString()
        }
    }
}

/** @author DpX9 */
internal object BreezeFlow {
    private const val BREEZE_AUTHORSHIP = "Breeze Flow / DpX9"

    const val TARGET = 28
    const val REFILL = 16
    private const val DAY = 86_400_000L

    fun key(item: MediaItem) = UpNextEngine.canonicalTrackKey(item.title, item.artist)
    fun artist(item: MediaItem) = UpNextEngine.primaryArtistKey(item.artist)

    data class Taste(
        val likes: List<MediaItem> = emptyList(),
        val pins: List<MediaItem> = emptyList(),
        val history: List<MediaItem> = emptyList(),
        val counts: List<PlayCountEntry> = emptyList(),
        val preferred: List<String> = emptyList(),
        val events: List<FlowEvent> = emptyList(),
        val hidden: Set<String> = emptySet(),
        val hiddenKeys: Set<String> = emptySet()
    )

    private data class Pick(val track: MediaItem, val artist: String, val familiar: Boolean, val score: Double)

    // At the end of a finite catalog, replay older tracks only after discovery has
    // returned no new recordings. Keep the current track out even in a tiny pool.
    fun restart(catalog: List<MediaItem>, language: MusicLanguage, taste: Taste,
                previous: List<MediaItem>, limit: Int): List<MediaItem> {
        for (window in listOf(16, 5, 1)) {
            val ranked = rank(catalog, language, taste, previous.takeLast(window), emptySet(), emptySet(), limit)
            if (ranked.isNotEmpty()) return ranked
        }
        return emptyList()
    }

    /** The catalog is language-scoped by the caller. History informs regional ranking but
     * never supplies unverified tracks to a regional station. */
    fun rank(
        catalog: List<MediaItem>, language: MusicLanguage, taste: Taste, queued: List<MediaItem>,
        recentIds: Set<String>, recentKeys: Set<String>, limit: Int,
        now: Long = System.currentTimeMillis(), random: Random = Random.Default
    ): List<MediaItem> {
        if (limit <= 0) return emptyList()
        val personal = language == MusicLanguage.PERSONAL
        val ids = (taste.hidden + recentIds).toMutableSet()
        val keys = (taste.hiddenKeys + recentKeys).toMutableSet()
        queued.forEach { ids.add(it.id); keys.add(key(it)) }
        val affinity = mutableMapOf<String, Double>()
        val behavior = mutableMapOf<String, Double>()
        val transitions = mutableMapOf<String, Double>()
        val anchor = taste.events.lastOrNull()?.takeIf { it.played && now - it.at in 0..1_800_000L }?.artist
        var previousEvent: FlowEvent? = null
        val plays = mutableMapOf<String, Double>()
        val latest = mutableMapOf<String, FlowEvent>()
        fun boost(name: String, amount: Double) {
            if (name.isNotEmpty()) affinity[name] = ((affinity[name] ?: 0.0) + amount).coerceAtMost(6.0)
        }
        for (name in taste.preferred.distinct()) boost(UpNextEngine.primaryArtistKey(name), 2.7)
        val liked = taste.likes.mapTo(hashSetOf()) { it.id }
        val pinned = taste.pins.mapTo(hashSetOf()) { it.id }
        taste.likes.take(150).forEach { boost(artist(it), 1.25) }
        taste.pins.take(60).forEach { boost(artist(it), 1.8) }
        for ((item, count, last) in taste.counts.take(160)) {
            if (count < 2) continue
            val strength = ln(count.toDouble()).coerceAtMost(3.0) * 0.5.pow((now - last).coerceAtLeast(0L) / (DAY * 45.0))
            plays[item.id] = strength
            boost(artist(item), strength * 0.55)
        }
        for (e in taste.events) {
            val age = (now - e.at).coerceAtLeast(0L)
            val decay = 0.5.pow(age / (DAY * if (e.played) 14.0 else 5.0))
            val context = if (personal || language.code == e.language) 1.0 else 0.45
            val weight = (if (e.played) 1.5 else -3.2) * decay * context
            if (e.artist.isNotEmpty()) behavior[e.artist] = (behavior[e.artist] ?: 0.0) + weight
            // Learn which artists this listener enjoys together in a session.
            // A skip or long gap breaks the chain rather than linking unrelated plays.
            val prior = previousEvent
            if (!anchor.isNullOrBlank() && prior != null && prior.played && e.played &&
                e.at - prior.at in 1L..1_200_000L && e.artist != prior.artist) {
                val companion = when (anchor) {
                    prior.artist -> e.artist
                    e.artist -> prior.artist
                    else -> ""
                }
                if (companion.isNotEmpty()) {
                    transitions[companion] = ((transitions[companion] ?: 0.0) + 1.4 * decay * context).coerceAtMost(3.5)
                }
            }
            previousEvent = e
            latest[e.recording] = e
        }
        for (e in latest.values) {
            if (!e.played && now - e.at < 2 * DAY) {
                ids.add(e.id)
                keys.add(e.recording)
            }
        }
        val history = taste.history.mapIndexed { i, it -> it.id to i }.toMap()
        val pool = if (personal) catalog + taste.pins.take(50) + taste.likes.take(120) +
            taste.counts.take(60).map { it.item } + taste.history else catalog
        val candidates = ArrayList<Pick>()
        for ((index, track) in pool.withIndex()) {
            if (!ids.add(track.id)) continue
            if (personal && !TrackMetadata.isFeedSong(track)) continue
            if (!personal && !language.accepts(track, inCollection = true)) continue
            val recording = key(track)
            if (recording.isEmpty() || !keys.add(recording)) continue
            val artist = artist(track)
            val id = track.id
            val known = id in liked || id in pinned || id in history || id in plays || latest[recording]?.played == true
            val recency = history[id]?.let { if (it < 8) 6.0 else if (it < 20) 2.5 else 0.5 } ?: 0.0
            val bias = (affinity[artist] ?: 0.0) + (behavior[artist] ?: 0.0).coerceIn(-9.0, 5.0) +
                (transitions[artist] ?: 0.0)
            // Preserve upstream relevance while rotating close matches on every new mix.
            val score = bias + (plays[id] ?: 0.0) + (if (id in liked) 2.2 else 0.0) +
                (if (id in pinned) 2.7 else 0.0) + 3.0 / (1 + index * 0.025) -
                recency + random.nextDouble(0.0, 2.4)
            candidates.add(Pick(track, artist, known, score))
        }
        val previous = queued.takeLast(4).map(::artist).toMutableList()
        val used = mutableMapOf<String, Int>()
        val result = ArrayList<MediaItem>()
        while (result.size < limit && candidates.isNotEmpty()) {
            val slot = (queued.size + result.size) % 5
            val wantFamiliar = slot == 0 || slot == 3
            var best = 0
            var max = Double.NEGATIVE_INFINITY
            for (i in candidates.indices) {
                val pick = candidates[i]
                val name = pick.artist
                val gap = if (name.isEmpty()) -1 else previous.lastIndexOf(name)
                val spacing = if (gap < 0) 0.0 else when (previous.size - gap) {
                    1 -> 36.0
                    2 -> 10.0
                    else -> 4.0
                }
                val discovery = if (slot == 2 && !pick.familiar && name !in affinity && name !in behavior) 5.0 else 0.0
                val score = pick.score + discovery + (if (pick.familiar == wantFamiliar) 7.5 else 0.0) -
                    spacing - (used[name] ?: 0) * 2.0
                if (score > max) { best = i; max = score }
            }
            val pick = candidates.removeAt(best)
            result.add(pick.track)
            if (pick.artist.isNotEmpty()) used[pick.artist] = (used[pick.artist] ?: 0) + 1
            previous.add(pick.artist)
            if (previous.size > 4) previous.removeAt(0)
        }
        return result
    }
}
