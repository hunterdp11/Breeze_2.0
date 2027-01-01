package com.dpx.breeze.data

// Older backups may store epoch seconds or microseconds. Convert before
// comparing two devices' values, never treating restore time as the like date.
internal fun likeMillis(value: Any?): Long {
    val raw = when (value) {
        is Number -> value.toLong()
        is String -> value.trim().toLongOrNull()
            ?: runCatching { java.time.Instant.parse(value.trim()).toEpochMilli() }.getOrNull() ?: 0L
        else -> 0L
    }
    return when {
        raw <= 0L -> 0L
        raw >= 1_000_000_000_000_000_000L -> raw / 1_000_000L
        raw >= 1_000_000_000_000_000L -> raw / 1_000L
        raw in 1_000_000_000L..9_999_999_999L -> raw * 1000L
        else -> raw
    }
}

internal fun nextLikeMillis(now: Long, latest: Long): Long = maxOf(now, latest + 1L)

// Merge only actions made after sync read the local list. Ignore changes to
// likeOrder alone: inserting one song changes every subsequent index.
internal fun reconcileLikes(
    merged: Map<String, Map<String, Any?>>,
    snapshot: Map<String, Map<String, Any?>>,
    current: Map<String, Map<String, Any?>>
): Map<String, Map<String, Any?>> {
    val result = merged.toMutableMap()
    for (id in snapshot.keys) if (id !in current) result.remove(id)
    for ((id, song) in current) {
        if (id !in snapshot || song["dateAdded"] != snapshot[id]?.get("dateAdded")) result[id] = song
    }
    return result
}

// Stable ties preserve the local array order. A cloud map needs an explicit tie-breaker.
internal fun List<MediaItem>.newestFirst(
    dates: Map<String, Long>,
    order: Map<String, Long> = emptyMap()
): List<MediaItem> {
    val comparator = compareByDescending<MediaItem> { (dates[it.id] ?: 0L).coerceAtLeast(0L) }
        .thenBy { order[it.id] ?: Long.MAX_VALUE }
    // A legacy cloud map without ranks must not inherit hash iteration order.
    val stable = if (order.isEmpty()) comparator else comparator.thenBy { it.id }
    for (i in 1 until size) {
        if (stable.compare(this[i - 1], this[i]) > 0) return sortedWith(stable)
    }
    return this
}
