package com.dpx.breeze.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollHeaderTest {
    @Test fun fullWidthViewportKeepsTheOriginalColumnWidth() {
        for (width in listOf(320f, 540f, 640f, 905f, 1280f, 1920f)) {
            for (limit in listOf(540f, 600f, 620f, 640f)) {
                val gutter = scrollGutter(width, limit)
                assertTrue(gutter >= 0f)
                assertEquals(minOf(width, limit), width - 2f * gutter, 0.001f)
            }
        }
    }

    @Test fun noFrostAtRestAndSmoothRampInBothDirections() {
        for (ramp in listOf(28f, 56f, 84f, 112f)) {
            assertEquals(0f, headerFraction(-10f, ramp), 0f)
            assertEquals(0f, headerFraction(0f, ramp), 0f)
            assertEquals(.5f, headerFraction(ramp / 2, ramp), .0001f)
            assertEquals(1f, headerFraction(ramp, ramp), 0f)
            assertEquals(1f, headerFraction(12000f, ramp), 0f)
            val samples = (0..100).map { headerFraction(it * ramp / 100f, ramp) }
            assertTrue(samples.zipWithNext().all { (a, b) -> b >= a && b - a < .016f })
        }
    }

    @Test fun wideDisplaysKeepABoundedBlurSurface() {
        for (width in listOf(320, 720, 1080, 1440, 2560, 3840)) {
            val scale = headerSampleScale(width)
            assertTrue(scale > 0f && scale <= .4f)
            assertTrue(scale * width <= 360.01f)
        }
    }
}
