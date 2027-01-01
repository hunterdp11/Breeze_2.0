package com.dpx.breeze.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionGeometryTest {
    @Test fun artworkDoesNotDoubleBeforeThePageArrives() {
        for (width in listOf(320f, 720f, 1080f, 2400f)) {
            assertEquals(1f, artworkOpacity(1f - 3f / width, width), 0f)
            assertEquals(.5f, artworkOpacity(1f - 1f / width, width), .001f)
            assertEquals(0f, artworkOpacity(1f, width), 0f)
            assertEquals(0f, artworkOpacity(1.02f, width), 0f)
        }
    }

    @Test fun rapidPresetSelectionStartsAtTheDisplayedCurve() {
        val curve = PresetCurve(listOf(-8f, 8f, 0f))
        curve.retarget(listOf(8f, -4f, 4f), 1f)
        val current = List(3) { curve.value(it, .25f) }
        assertEquals(listOf(-4f, 5f, 1f), current)
        val next = listOf(0f, 0f, -2f)
        curve.retarget(next, .25f)
        assertEquals(current, List(3) { curve.value(it, 0f) })
        assertEquals(next, List(3) { curve.value(it, 1f) })
        for (i in next.indices) {
            val range = minOf(next[i], current[i])..maxOf(next[i], current[i])
            for (step in 0..100) assertTrue(curve.value(i, step / 100f) in range)
        }
    }
}
