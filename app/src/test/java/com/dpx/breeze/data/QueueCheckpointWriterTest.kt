package com.dpx.breeze.data

import java.util.concurrent.Executor
import org.junit.Assert.*
import org.junit.Test

class QueueCheckpointWriterTest {
    private val tasks = mutableListOf<Runnable>()
    private val writes = mutableListOf<String>()
    private val tracks = MutableList(150) { MediaItem("$it", "Track", "Artist", null) }
    private val writer = QueueCheckpointWriter(
        Executor { tasks.add(it) },
        { it.items[it.index].id },
        { writes.add(it) }
    )

    @Test fun flowAndRegularRadioAreDistinctCheckpoints() {
        writer.save(tracks, 5, true, "")
        assertEquals("", writer.pending?.flowLanguage)
        writer.save(tracks, 5, true, "brx")
        assertEquals("brx", writer.pending?.flowLanguage)
        writer.save(tracks, 5, true)
        assertNull(writer.pending?.flowLanguage)
        tasks.forEach { it.run() }
        assertEquals(listOf("5"), writes)
    }

    @Test fun radioSnapshotIsBoundedAndIndependentOfQueueChanges() {
        writer.save(tracks, 20, true)
        tracks.clear()
        val snapshot = requireNotNull(writer.pending)
        assertTrue(snapshot.radio)
        assertEquals(10, snapshot.index)
        assertEquals(75, snapshot.items.size)
        assertTrue(writes.isEmpty())
        tasks.single().run()
        assertEquals(listOf("20"), writes)
        assertNull(writer.pending)
    }

    @Test fun newerPlaylistWinsEvenIfOldJobRunsLater() {
        writer.save(tracks, 5, false)
        writer.save(tracks, 7, false)
        writer.save(tracks, 7, false)
        assertEquals(38, writer.pending?.items?.size)
        assertEquals(2, tasks.size)
        tasks.reversed().forEach { it.run() }
        assertEquals(listOf("7"), writes)
    }

    @Test fun clearingPlaybackDuringEncodingCannotRestoreTheQueue() {
        lateinit var saving: QueueCheckpointWriter
        saving = QueueCheckpointWriter(Executor { it.run() }, {
            saving.clear { writes.clear() }
            "stale"
        }, { writes.add(it) })
        saving.save(tracks, 12, true)
        assertTrue(writes.isEmpty())
        assertNull(saving.pending)
    }
}
