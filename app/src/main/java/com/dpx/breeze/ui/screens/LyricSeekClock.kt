package com.dpx.breeze.ui.screens

/** A short seek reconciliation window, scoped to a single visible song. */
internal class LyricSeekClock {
    private var tappedAt = -1L
    private var target = 0L

    fun seek(position: Long, now: Long) {
        tappedAt = now
        target = position
    }

    fun reset() { tappedAt = -1L }

    fun sample(position: Long, now: Long): Long {
        if (tappedAt < 0) return position
        val age = (now - tappedAt).coerceAtLeast(0)
        // Allow for playback speed and seek rounding, but reject the old
        // timeline in either direction. A failed seek must not lock the UI.
        if (age < 500 && (position < target - 80 || position > target + 2 * age + 100)) return target
        // Once the seek lands, trust the player, including a slightly earlier
        // decoder position or a subsequent seek from the notification.
        reset()
        return position
    }
}
