package com.dpx.breeze.ui.screens

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropMotionTest {
    @Test fun rotatedArtworkCoversCornersAtMinimumZoomAndMaximumDrift() {
        for (motion in BackdropMotion.values()) {
            for ((w, h) in listOf(905 to 1280, 1280 to 905, 2048 to 2732, 2732 to 2048,
                1220 to 2712, 2712 to 1220, 1537 to 1537, 2560 to 1600, 3840 to 2160)) {
                val side = motion.sidePx(w, h)
                assertEquals(side, motion.sidePx(h, w))
                val radius = side * (1.0 - motion.zoom) / 2
                val dx = w / 2.0 + side * motion.drift + 0.5
                val dy = h / 2.0 + side * motion.drift + 0.5
                for (angle in 0 until 360) {
                    val a = Math.toRadians(angle.toDouble())
                    val projected = dx * abs(cos(a)) + dy * abs(sin(a))
                    assertTrue(projected + 1.0 <= radius)
                }
            }
        }
    }
}
