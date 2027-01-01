package com.dpx.breeze.data

internal val playbackDelivery = AudioDelivery()

// A direct lookup gets a short head start. Stagger fallbacks so a slow
// provider does not hold up a tap or start every request at once.
internal fun playbackFallbackDelay(source: String, constrained: Boolean): Long = when {
    source == "visionos" -> if (constrained) 100L else 65L
    constrained -> 950L
    source == "android" -> 325L
    else -> 625L
}

/** Only time actual audio reads. Waiting for a full buffer to drain is not network latency. */
internal class AudioDelivery {
    private data class Sample(val url: String, val bps: Long, val at: Long, val slowMs: Long)
    @Volatile private var sample: Sample? = null

    fun record(url: String, bytes: Long, elapsedMs: Long, now: Long) {
        if (bytes <= 0 || elapsedMs <= 0) return
        val rate = bytes * 8000L / elapsedMs
        val prior = sample?.takeIf { it.url == url && now - it.at in 0..8_000L }
        val slowMs = if (rate < 200_000L) elapsedMs + (prior?.slowMs ?: 0L) else 0L
        sample = Sample(url, rate, now, slowMs)
    }

    fun constrained(now: Long) = sample?.let { now - it.at in 0..12_000L && it.slowMs >= 1_200L } == true

    fun needsRescue(url: String, bitrate: Int, now: Long): Boolean {
        val s = sample ?: return false
        return s.url == url && now - s.at in 0..8_000L && s.slowMs >= 2_400L &&
            s.bps < bitrate * 1.1
    }
}

// Extractors report either kbps or bps. Ignore unknown rates for adaptation.
internal val AudioCandidate.bitsPerSecond: Int
    get() = if (bitrate in 1..999) bitrate * 1000 else bitrate

internal fun lighterStream(current: AudioCandidate, candidates: List<AudioCandidate>): AudioCandidate? {
    if (!current.mimeType.startsWith("audio/")) return null
    return candidates.asSequence().filter {
        it.url != current.url && it.source == current.source && it.mimeType.startsWith("audio/") &&
            it.bitsPerSecond in 24_000..(current.bitsPerSecond * 3 / 4)
    }.minByOrNull { it.bitsPerSecond }
}
