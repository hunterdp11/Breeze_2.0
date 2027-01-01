package com.dpx.breeze.data

import com.dpx.breeze.audio.PlaybackVibe
import org.junit.Assert.*
import org.junit.Test

class RoomPlaybackTest {
    private val state = SyncRoomState("id", null, null, null, true, 1500L, 1000L)

    @Test fun onlyHostAndSoloCanExtendRadio() {
        assertTrue(RadioQueue.canExtend(inRoom = true, host = true, timed = false))
        assertFalse(RadioQueue.canExtend(inRoom = true, host = false, timed = false))
        assertTrue(RadioQueue.canExtend(inRoom = false, host = false, timed = false))
        assertFalse(RadioQueue.canExtend(inRoom = true, host = true, timed = true))
    }

    @Test fun usesMediaTimeForEveryVibe() {
        assertEquals(11500L, state.positionAt(11000))
        assertEquals(10900L, state.copy(vibe = PlaybackVibe.LOFI).positionAt(11000))
        assertEquals(10000L, state.copy(vibe = PlaybackVibe.SLOWED).positionAt(11000))
        assertEquals(13500L, state.copy(vibe = PlaybackVibe.NIGHTCORE).positionAt(11000))
    }

    @Test fun pausedAndFutureTimestampsDoNotAdvance() {
        assertEquals(1500L, state.copy(isPlaying = false).positionAt(30000))
        assertEquals(1500L, state.positionAt(500))
        assertEquals(121500L, state.positionAt(300000))
    }
}
