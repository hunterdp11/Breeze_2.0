package com.dpx.breeze.ui.components

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PlayerSheetMotionTest {
    @Test fun widthAndFadeStayBoundedAndMonotone() {
        var previous = 0f
        for (i in 0..1000) {
            val p = i / 1000f
            val width = sheetWidth(p)
            assertTrue(width >= previous && width >= p && width <= 1f)
            assertTrue(sheetEase(p) in 0f..1f)
            previous = width
        }
        assertEquals(0f, sheetEase(-1f), 0f)
        assertEquals(1f, sheetEase(2f), 0f)
    }

    @Test fun dragUsesScreenTravelAndSupportsReversal() {
        val motion = PlayerSheetMotion(true)
        motion.heightPx = 2000f
        motion.drag(200f, null)
        assertEquals(.9f, motion.value, .0001f)
        assertFalse(motion.release(0f, null))
        motion.drag(360f, 1800f)
        assertEquals(.7f, motion.value, .0001f)
        assertFalse(motion.release(-1500f, 1800f))
        motion.drag(100f, 1800f)
        assertFalse(motion.release(null, 1800f))
        motion.drag(10f, 1800f)
        assertTrue(motion.release(0f, 1800f))
        assertTrue(dismissSheet(.95f, 1f))
    }

    @Test fun saverModeStillAllowsAnInteractiveDismissal() = runBlocking {
        val motion = PlayerSheetMotion(true)
        motion.drag(500f, 2000f)
        motion.settle(open = true, instant = true, prepared = true)
        assertEquals(.75f, motion.value, .0001f)
        assertTrue(motion.release(0f, 2000f))
        motion.settle(open = false, instant = true, prepared = true)
        assertEquals(0f, motion.value, 0f)
    }

    @Test fun openCloseAndCanceledSwipeSettleWithoutBounce() {
        for (hz in listOf(60, 90, 120)) {
            val motion = PlayerSheetMotion(false)
            val samples = mutableListOf<Float>()
            val clock = object : MonotonicFrameClock {
                var now = 0L
                override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                    samples.add(motion.value)
                    now += 1_000_000_000L / hz
                    return onFrame(now)
                }
            }
            runBlocking(clock) {
                suspend fun checkSettle(open: Boolean) {
                    samples.clear()
                    motion.settle(open, false, true)
                    samples.add(motion.value)
                    assertTrue(samples.size in 3..hz)
                    assertTrue(samples.zipWithNext().all { (a,b) -> if (open) a <= b else a >= b })
                    assertEquals(if (open) 1f else 0f, motion.value, 0f)
                }
                checkSettle(true)
                motion.drag(320f, 2000f)
                motion.release(null, 2000f)
                checkSettle(true)
                motion.drag(240f, 2000f)
                assertTrue(motion.release(3600f, 2000f))
                checkSettle(false)
            }
        }
    }
}
