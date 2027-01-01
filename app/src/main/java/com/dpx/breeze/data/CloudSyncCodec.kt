package com.dpx.breeze.data

import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.max

data class CloudUserProfile(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String?
)

/**
 * Serialization, URL normalization, and conflict-free merge codec for
 * Breeze's Firestore `users/{uid}` schema.
 */
object CloudSyncCodec {
    private const val BREEZE_AUTHORSHIP = "Breeze Cloud Sync / DpX9"


    private const val MAX_STORED_WEEKS = 52
    private const val MAX_TRACKS_PER_WEEK = 60
    private const val MAX_TRACKS_PER_YEAR = 120

    fun normalizeArtUri(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.replace("img.youtube.com", "i.ytimg.com")
    }

    fun encodeSongMap(
        item: MediaItem,
        dateAdded: Long? = null,
        timestamp: Long? = null
    ): MutableMap<String, Any?> = linkedMapOf<String, Any?>(
        "id" to item.id,
        "title" to item.title,
        "artist" to item.artist,
        "artUri" to normalizeArtUri(item.artUri)
    ).apply {
        item.duration?.let { if (it > 0L) put("duration", it) }
        dateAdded?.let { if (it > 0L) put("dateAdded", it) }
        timestamp?.let { if (it > 0L) put("timestamp", it) }
    }

    fun decodeSongMap(raw: Map<*, *>, fallbackId: String? = null): MediaItem? {
        val id = (raw["id"]?.toString() ?: fallbackId).orEmpty().trim()
        if (id.isEmpty()) return null
        val duration = (raw["duration"] as? Number)?.toLong()?.takeIf { it > 0L }
        val artUri = normalizeArtUri(raw["artUri"]?.toString()).takeIf { it.isNotEmpty() }
        return MediaItem(
            id = id,
            title = raw["title"]?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown Title",
            artist = raw["artist"]?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown Artist",
            artUri = artUri,
            duration = duration
        )
    }

    /**
     * Merges track maps while preferring non-empty art/duration/dateAdded.
     */
    fun mergeSongMaps(
        localMap: Map<String, Any?>,
        remoteMap: Map<String, Any?>
    ): MutableMap<String, Any?> {
        val merged = linkedMapOf<String, Any?>()
        merged.putAll(remoteMap)
        merged.putAll(localMap)

        val localArt = localMap["artUri"]?.toString().orEmpty()
        val remoteArt = remoteMap["artUri"]?.toString().orEmpty()
        if (localArt.isEmpty() && remoteArt.isNotEmpty()) {
            merged["artUri"] = remoteArt
        } else if (localArt.isNotEmpty()) {
            merged["artUri"] = normalizeArtUri(localArt)
        }

        if (localMap["duration"] == null && remoteMap["duration"] != null) {
            merged["duration"] = remoteMap["duration"]
        }
        val localAdded = likeMillis(localMap["dateAdded"])
        val remoteAdded = likeMillis(remoteMap["dateAdded"])
        if (remoteAdded > localAdded) {
            remoteMap["likeOrder"]?.let { merged["likeOrder"] = it }
        }
        val bestAdded = max(localAdded, remoteAdded)
        if (bestAdded > 0L) {
            merged["dateAdded"] = bestAdded
        }
        return merged
    }

    fun mergeSongLists(
        base: List<Map<String, Any?>>,
        incoming: List<Map<String, Any?>>
    ): MutableList<Map<String, Any?>> {
        val byId = linkedMapOf<String, MutableMap<String, Any?>>()
        val orderedIds = mutableListOf<String>()

        fun addFrom(list: List<Map<String, Any?>>) {
            for (raw in list) {
                val id = raw["id"]?.toString()?.trim().orEmpty()
                if (id.isEmpty()) continue
                val existing = byId[id]
                if (existing == null) {
                    byId[id] = linkedMapOf<String, Any?>().apply {
                        putAll(raw)
                        put("id", id)
                    }
                    orderedIds.add(id)
                } else {
                    byId[id] = mergeSongMaps(existing, raw)
                }
            }
        }

        addFrom(base)
        addFrom(incoming)
        return orderedIds.mapNotNull { byId[it] }.toMutableList()
    }

    fun extractTimestampMillis(value: Any?): Long = when (value) {
        is String -> value.toLongOrNull() ?: 0L
        is Number -> value.toLong()
        is Timestamp -> value.toDate().time
        is java.util.Date -> value.time
        else -> 0L
    }

    fun asStringMap(raw: Any?): MutableMap<String, Any?> {
        if (raw !is Map<*, *>) return linkedMapOf()
        val out = linkedMapOf<String, Any?>()
        for ((k, v) in raw) {
            val key = k?.toString() ?: continue
            out[key] = normalizeFirestoreValue(v)
        }
        return out
    }

    fun asNestedMap(raw: Any?): MutableMap<String, MutableMap<String, Any?>> {
        if (raw !is Map<*, *>) return linkedMapOf()
        val out = linkedMapOf<String, MutableMap<String, Any?>>()
        for ((k, v) in raw) {
            val key = k?.toString() ?: continue
            if (v is Map<*, *>) {
                out[key] = asStringMap(v)
            }
        }
        return out
    }

    fun asMapList(raw: Any?): MutableList<MutableMap<String, Any?>> {
        if (raw !is List<*>) return mutableListOf()
        val out = mutableListOf<MutableMap<String, Any?>>()
        for (item in raw) {
            if (item is Map<*, *>) {
                out.add(asStringMap(item))
            }
        }
        return out
    }

    fun asStringList(raw: Any?): MutableList<String> {
        if (raw !is List<*>) return mutableListOf()
        return raw.mapNotNull { it?.toString()?.takeIf { s -> s.isNotEmpty() } }.toMutableList()
    }

    private fun normalizeFirestoreValue(value: Any?): Any? = when (value) {
        null -> null
        is Timestamp -> value.toDate().time
        is java.util.Date -> value.time
        is Map<*, *> -> asStringMap(value)
        is List<*> -> value.map { normalizeFirestoreValue(it) }
        else -> value
    }

    // --- JSONObject / JSONArray bridges ---

    fun jsonStringToMap(raw: String?): MutableMap<String, Any?> {
        if (raw.isNullOrBlank()) return linkedMapOf()
        return try {
            jsonObjectToMap(JSONObject(raw))
        } catch (_: Exception) {
            linkedMapOf()
        }
    }

    fun jsonStringToList(raw: String?): MutableList<Any?> {
        if (raw.isNullOrBlank()) return mutableListOf()
        return try {
            jsonArrayToList(JSONArray(raw))
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun mapToJsonString(map: Map<*, *>): String = mapToJsonObject(map).toString()

    fun listToJsonString(list: List<*>): String = listToJsonArray(list).toString()

    fun jsonObjectToMap(obj: JSONObject): MutableMap<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            out[key] = fromJsonValue(obj.opt(key))
        }
        return out
    }

    fun jsonArrayToList(arr: JSONArray): MutableList<Any?> {
        val out = mutableListOf<Any?>()
        for (i in 0 until arr.length()) {
            out.add(fromJsonValue(arr.opt(i)))
        }
        return out
    }

    private fun fromJsonValue(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> jsonObjectToMap(value)
        is JSONArray -> jsonArrayToList(value)
        else -> value
    }

    private fun mapToJsonObject(map: Map<*, *>): JSONObject {
        val obj = JSONObject()
        for ((k, v) in map) {
            val key = k?.toString() ?: continue
            obj.put(key, toJsonValue(v))
        }
        return obj
    }

    private fun listToJsonArray(list: List<*>): JSONArray {
        val arr = JSONArray()
        for (item in list) {
            arr.put(toJsonValue(item))
        }
        return arr
    }

    private fun toJsonValue(value: Any?): Any? = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> mapToJsonObject(value)
        is List<*> -> listToJsonArray(value)
        is Timestamp -> value.toDate().time
        is java.util.Date -> value.time
        else -> value
    }

    // --- Recap Buckets ---

    private fun startOfIsoWeek(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    internal fun weekKeyForDate(date: LocalDate): String {
        val mon = startOfIsoWeek(date)
        return "week_$mon"
    }

    private fun parseWeekStartFromKey(key: String): LocalDate? {
        if (!key.startsWith("week_")) return null
        val parts = key.substring(5).split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return runCatching { LocalDate.of(y, m, d) }.getOrNull()
    }

    internal fun yearKeyForDate(date: LocalDate): String = "year_${date.year}"

    private fun parseYearFromKey(key: String): Int? =
        if (key.startsWith("year_")) key.substring(5).toIntOrNull() else null

    private fun newWeekBucket(weekStart: LocalDate): MutableMap<String, Any?> {
        val zone = ZoneId.systemDefault()
        val startMs = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = weekStart.plusDays(6).atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli()
        return linkedMapOf(
            "startMs" to startMs,
            "endMs" to endMs,
            "plays" to 0L,
            "ms" to 0L,
            "dailyMs" to MutableList(7) { 0L },
            "dailyPlays" to MutableList(7) { 0L },
            "tracks" to linkedMapOf<String, Any?>()
        )
    }

    private fun newYearBucket(year: Int): MutableMap<String, Any?> = linkedMapOf(
        "year" to year,
        "plays" to 0L,
        "ms" to 0L,
        "monthlyMs" to MutableList(12) { 0L },
        "tracks" to linkedMapOf<String, Any?>()
    )

    private fun normalizeLongList(raw: Any?, length: Int): MutableList<Long> {
        val out = MutableList(length) { 0L }
        if (raw is List<*>) {
            val limit = minOf(length, raw.size)
            for (i in 0 until limit) {
                out[i] = (raw[i] as? Number)?.toLong() ?: 0L
            }
        }
        return out
    }

    private fun sanitizeRecapTrack(raw: Map<*, *>, fallbackId: String): MutableMap<String, Any?> {
        val id = (raw["id"]?.toString() ?: fallbackId).trim()
        return linkedMapOf<String, Any?>(
            "id" to id,
            "title" to (raw["title"]?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown Title"),
            "artist" to (raw["artist"]?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown Artist"),
            "artUri" to normalizeArtUri(raw["artUri"]?.toString()),
            "count" to ((raw["count"] as? Number)?.toLong() ?: 1L),
            "lastPlayedAt" to (
                (raw["lastPlayedAt"] as? Number)?.toLong()
                    ?: (raw["timestamp"] as? Number)?.toLong()
                    ?: 0L
                )
        ).apply {
            val dur = (raw["duration"] as? Number)?.toLong()
            if (dur != null && dur > 0L) put("duration", dur)
        }
    }

    private fun mergeRecapTracksInto(
        targetTracks: MutableMap<String, Any?>,
        srcRaw: Any?
    ) {
        if (srcRaw !is Map<*, *>) return
        for ((k, v) in srcRaw) {
            val key = k?.toString()?.takeIf { it.isNotEmpty() } ?: continue
            if (v !is Map<*, *>) continue
            val incoming = sanitizeRecapTrack(v, key)
            val existingRaw = targetTracks[key]
            if (existingRaw is Map<*, *>) {
                val existing = asStringMap(existingRaw)
                val lc = (existing["count"] as? Number)?.toLong() ?: 0L
                val rc = (incoming["count"] as? Number)?.toLong() ?: 0L
                val lt = (existing["lastPlayedAt"] as? Number)?.toLong() ?: 0L
                val rt = (incoming["lastPlayedAt"] as? Number)?.toLong() ?: 0L
                val primary = if (rc >= lc) incoming else existing
                val secondary = if (rc >= lc) existing else incoming
                val merged = linkedMapOf<String, Any?>().apply {
                    putAll(secondary)
                    putAll(primary)
                    put("count", max(lc, rc))
                    put("lastPlayedAt", max(lt, rt))
                    val pArt = primary["artUri"]?.toString().orEmpty()
                    val sArt = secondary["artUri"]?.toString().orEmpty()
                    if (pArt.isEmpty() && sArt.isNotEmpty()) put("artUri", sArt)
                }
                targetTracks[key] = merged
            } else {
                targetTracks[key] = incoming
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun trimTracksInBucket(bucket: MutableMap<String, Any?>, maxTracks: Int) {
        val tracks = bucket["tracks"] as? MutableMap<String, Any?> ?: return
        if (tracks.size <= maxTracks) return
        val sorted = tracks.entries.sortedWith { a, b ->
            val am = a.value as? Map<*, *>
            val bm = b.value as? Map<*, *>
            val ac = (am?.get("count") as? Number)?.toLong() ?: 0L
            val bc = (bm?.get("count") as? Number)?.toLong() ?: 0L
            if (bc != ac) {
                bc.compareTo(ac)
            } else {
                val at = (am?.get("lastPlayedAt") as? Number)?.toLong() ?: 0L
                val bt = (bm?.get("lastPlayedAt") as? Number)?.toLong() ?: 0L
                bt.compareTo(at)
            }
        }
        val trimmed = linkedMapOf<String, Any?>()
        for (entry in sorted.take(maxTracks)) {
            trimmed[entry.key] = entry.value
        }
        bucket["tracks"] = trimmed
    }

    @Suppress("UNCHECKED_CAST")
    fun mergeRecapMaps(
        baseRaw: Map<*, *>?,
        incomingRaw: Map<*, *>?
    ): MutableMap<String, Any?> {
        val weeks = linkedMapOf<String, Any?>()
        val years = linkedMapOf<String, Any?>()

        fun fold(source: Map<*, *>?) {
            if (source == null) return
            val srcWeeks = source["weeks"] as? Map<*, *>
            if (srcWeeks != null) {
                for ((k, v) in srcWeeks) {
                    val key = k?.toString() ?: continue
                    val monday = parseWeekStartFromKey(key) ?: continue
                    if (v !is Map<*, *>) continue
                    val local = weeks.getOrPut(key) { newWeekBucket(monday) } as MutableMap<String, Any?>
                    local["plays"] = max(
                        (local["plays"] as? Number)?.toLong() ?: 0L,
                        (v["plays"] as? Number)?.toLong() ?: 0L
                    )
                    local["ms"] = max(
                        (local["ms"] as? Number)?.toLong() ?: 0L,
                        (v["ms"] as? Number)?.toLong() ?: 0L
                    )
                    val localDailyMs = local["dailyMs"] as MutableList<Long>
                    val srcDailyMs = normalizeLongList(v["dailyMs"], 7)
                    val localDailyPlays = local["dailyPlays"] as MutableList<Long>
                    val srcDailyPlays = normalizeLongList(v["dailyPlays"], 7)
                    for (i in 0 until 7) {
                        localDailyMs[i] = max(localDailyMs[i], srcDailyMs[i])
                        localDailyPlays[i] = max(localDailyPlays[i], srcDailyPlays[i])
                    }
                    val localTracks = local["tracks"] as MutableMap<String, Any?>
                    mergeRecapTracksInto(localTracks, v["tracks"])
                    trimTracksInBucket(local, MAX_TRACKS_PER_WEEK)
                }
            }

            val srcYears = source["years"] as? Map<*, *>
            if (srcYears != null) {
                for ((k, v) in srcYears) {
                    val key = k?.toString() ?: continue
                    val year = parseYearFromKey(key) ?: continue
                    if (v !is Map<*, *>) continue
                    val local = years.getOrPut(key) { newYearBucket(year) } as MutableMap<String, Any?>
                    local["plays"] = max(
                        (local["plays"] as? Number)?.toLong() ?: 0L,
                        (v["plays"] as? Number)?.toLong() ?: 0L
                    )
                    local["ms"] = max(
                        (local["ms"] as? Number)?.toLong() ?: 0L,
                        (v["ms"] as? Number)?.toLong() ?: 0L
                    )
                    val localMonthly = local["monthlyMs"] as MutableList<Long>
                    val srcMonthly = normalizeLongList(v["monthlyMs"], 12)
                    for (i in 0 until 12) {
                        localMonthly[i] = max(localMonthly[i], srcMonthly[i])
                    }
                    val localTracks = local["tracks"] as MutableMap<String, Any?>
                    mergeRecapTracksInto(localTracks, v["tracks"])
                    trimTracksInBucket(local, MAX_TRACKS_PER_YEAR)
                }
            }
        }

        fold(baseRaw)
        fold(incomingRaw)

        if (weeks.size > MAX_STORED_WEEKS) {
            val overflow = weeks.keys.sortedDescending().drop(MAX_STORED_WEEKS)
            for (k in overflow) weeks.remove(k)
        }

        return linkedMapOf(
            "weeks" to weeks,
            "years" to years
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun recordPlayIntoRecap(
        rawRecap: Map<*, *>?,
        song: MediaItem,
        nowMs: Long = System.currentTimeMillis()
    ): MutableMap<String, Any?> {
        val store = mergeRecapMaps(rawRecap, null)
        val today = LocalDate.now()
        val weeks = store["weeks"] as MutableMap<String, Any?>
        val years = store["years"] as MutableMap<String, Any?>

        val wKey = weekKeyForDate(today)
        val mon = startOfIsoWeek(today)
        val weekBucket = weeks.getOrPut(wKey) { newWeekBucket(mon) } as MutableMap<String, Any?>
        weekBucket["plays"] = ((weekBucket["plays"] as? Number)?.toLong() ?: 0L) + 1L
        val dailyPlays = weekBucket["dailyPlays"] as MutableList<Long>
        val dayIdx = (today.dayOfWeek.value - 1).coerceIn(0, 6)
        dailyPlays[dayIdx] = dailyPlays[dayIdx] + 1L
        incrementTrackInBucket(weekBucket["tracks"] as MutableMap<String, Any?>, song, nowMs)
        trimTracksInBucket(weekBucket, MAX_TRACKS_PER_WEEK)

        val yKey = yearKeyForDate(today)
        val yearBucket = years.getOrPut(yKey) { newYearBucket(today.year) } as MutableMap<String, Any?>
        yearBucket["plays"] = ((yearBucket["plays"] as? Number)?.toLong() ?: 0L) + 1L
        incrementTrackInBucket(yearBucket["tracks"] as MutableMap<String, Any?>, song, nowMs)
        trimTracksInBucket(yearBucket, MAX_TRACKS_PER_YEAR)

        return store
    }

    @Suppress("UNCHECKED_CAST")
    fun recordMsIntoRecap(
        rawRecap: Map<*, *>?,
        deltaMs: Long
    ): MutableMap<String, Any?> {
        val store = mergeRecapMaps(rawRecap, null)
        if (deltaMs <= 0L) return store
        val today = LocalDate.now()
        val weeks = store["weeks"] as MutableMap<String, Any?>
        val years = store["years"] as MutableMap<String, Any?>

        val wKey = weekKeyForDate(today)
        val mon = startOfIsoWeek(today)
        val weekBucket = weeks.getOrPut(wKey) { newWeekBucket(mon) } as MutableMap<String, Any?>
        weekBucket["ms"] = ((weekBucket["ms"] as? Number)?.toLong() ?: 0L) + deltaMs
        val dailyMs = weekBucket["dailyMs"] as MutableList<Long>
        val dayIdx = (today.dayOfWeek.value - 1).coerceIn(0, 6)
        dailyMs[dayIdx] = dailyMs[dayIdx] + deltaMs

        val yKey = yearKeyForDate(today)
        val yearBucket = years.getOrPut(yKey) { newYearBucket(today.year) } as MutableMap<String, Any?>
        yearBucket["ms"] = ((yearBucket["ms"] as? Number)?.toLong() ?: 0L) + deltaMs
        val monthlyMs = yearBucket["monthlyMs"] as MutableList<Long>
        val monthIdx = (today.monthValue - 1).coerceIn(0, 11)
        monthlyMs[monthIdx] = monthlyMs[monthIdx] + deltaMs

        return store
    }

    private fun incrementTrackInBucket(
        tracks: MutableMap<String, Any?>,
        song: MediaItem,
        nowMs: Long
    ) {
        val existingRaw = tracks[song.id]
        val existing = if (existingRaw is Map<*, *>) asStringMap(existingRaw) else null
        val nextCount = ((existing?.get("count") as? Number)?.toLong() ?: 0L) + 1L
        tracks[song.id] = encodeSongMap(song).apply {
            put("count", nextCount)
            put("lastPlayedAt", nowMs)
        }
    }
}
