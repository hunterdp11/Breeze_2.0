package com.dpx.breeze.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackReorderTest {
    private fun speed(y: Float) = edgeScrollSpeed(y, 100f, 700f, 64f, 760f)

    @Test fun middleAndZoneBoundariesDoNotScroll() {
        for (y in listOf(164f, 400f, 636f)) assertEquals(0f, speed(y), 0f)
    }

    @Test fun speedRampsUpInBothDirections() {
        assertEquals(-380f, speed(132f), 0f)
        assertEquals(380f, speed(668f), 0f)
    }

    @Test fun speedIsCappedOverToolbarAndDock() {
        for (y in listOf(0f, 100f)) assertEquals(-760f, speed(y), 0f)
        for (y in listOf(700f, 872f)) assertEquals(760f, speed(y), 0f)
    }

    @Test fun narrowAndCollapsedListsKeepANeutralCenter() {
        assertEquals(0f, edgeScrollSpeed(45f, 0f, 90f, 64f, 760f), 0f)
        assertEquals(0f, edgeScrollSpeed(45f, 50f, 50f, 64f, 760f), 0f)
    }
}
