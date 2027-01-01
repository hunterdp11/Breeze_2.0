package com.dpx.breeze.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals

class StartupFramesTest {
    @Test fun submittedSectionsAdvanceOnceAndFinishAfterSettings() {
        val frames = StartupFrames()
        assertEquals(0f, frames.progress, 0f)
        for (pass in HomePass.entries) {
            val before = frames.progress
            frames.submitted(pass)
            assertTrue(frames.progress > before)
        }
        for (tab in 1..3) {
            for (pass in TabPass.entries) {
                val before = frames.progress
                frames.submitted(tab, pass)
                val after = frames.progress
                assertTrue(after > before)
                frames.submitted(tab, pass)
                frames.submitted(HomePass.HEADER)
                assertEquals(after, frames.progress, 0f)
            }
        }
        assertEquals(1f, frames.progress, 0f)
    }

    @Test fun previewWaitsForRowsAndTabsAndOnlyRunsOnce() = runBlocking {
        val frames = StartupFrames()
        val samples = mutableListOf<Float>()
        val work = launch(start = CoroutineStart.UNDISPATCHED) {
            frames.recordMix { samples.add(it) }
        }
        frames.mixReady()
        frames.drawn(false)
        yield()
        assertTrue(samples.isEmpty())
        frames.drawn(true)
        work.join()
        frames.recordMix { error("Duplicate preview") }
        assertEquals(listOf(0.58f, 1f), samples)
    }

    @Test fun cancelledPreviewCanBeRetriedWithoutStallingStartup() = runBlocking {
        val frames = StartupFrames()
        val work = launch(start = CoroutineStart.UNDISPATCHED) {
            frames.recordMix { error("Missing viewport") }
        }
        work.cancelAndJoin()
        frames.drawn(true)
        frames.mixReady()
        var count = 0
        frames.recordMix { count++ }
        assertEquals(2, count)
    }

    @Test fun slowFrameResetsTheStreakOnAHighRefreshScreen() {
        val frames = FrameStreak(120f)
        for (ms in listOf(0L, 8L, 16L, 33L, 41L, 49L)) {
            assertFalse(frames.accept(ms * 1_000_000, true))
        }
        assertTrue(frames.accept(58_000_000, true))
    }

    @Test fun requireThreeIntervalsAfterTheLastPreparationPass() {
        val frames = FrameStreak(60f)
        for (i in 0L..6L) {
            assertFalse(frames.accept(i * 16_666_667, i !in 2L..3L))
        }
        assertTrue(frames.accept(7L * 16_666_667, true))
    }
}
