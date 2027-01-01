package com.dpx.breeze.audio

import android.media.audiofx.Equalizer
import kotlin.math.roundToInt

/** Owned by the engine's single collector. Never attach to the global mix. */
internal class SessionEqualizer(private val controlLost: () -> Unit) {
    private var session = 0
    private var effect: Equalizer? = null
    private var centers = emptyList<Float>()
    private var levels = IntArray(0)
    private var range = 0..0

    fun configure(id: Int, settings: EqualizerUiState): Int {
        val target = if (settings.enabled && settings.preferDevice && id > 0) id else 0
        if (target != session) {
            release()
            session = target
        } else if (effect == null) return 0
        if (target == 0) return 0
        try {
            val eq = effect ?: Equalizer(0, target).also { created ->
                effect = created
                check(created.hasControl())
                val count = created.numberOfBands.toInt()
                check(count in 3..64)
                val bounds = created.bandLevelRange
                check(bounds[0] < 0 && bounds[1] > 0)
                range = bounds[0].toInt()..bounds[1].toInt()
                centers = List(count) { created.getCenterFreq(it.toShort()) / 1000f }
                check(centers.first() > 0 && centers.zipWithNext().all { (a, b) -> a < b })
                levels = IntArray(count) { Int.MIN_VALUE }
                created.setControlStatusListener { _, control -> if (!control) controlLost() }
            }
            check(eq.hasControl())
            centers.forEachIndexed { index, hz ->
                val db = mapBand(settings.effectiveGainsDb, hz, centers.size)
                val level = (db * 100).roundToInt().coerceIn(range)
                if (levels[index] != level) {
                    eq.setBandLevel(index.toShort(), level.toShort())
                    levels[index] = level
                }
            }
            if (!eq.enabled) eq.enabled = true
            check(eq.enabled)
            return centers.size
        } catch (_: Exception) {
            // Unsupported or busy effect. Retry on a new session or explicit toggle.
            release()
            return 0
        }
    }

    private fun release() {
        val eq = effect ?: return
        effect = null
        runCatching { eq.setControlStatusListener(null) }
        runCatching { if (eq.hasControl()) eq.enabled = false }
        runCatching { eq.release() }
    }
}
