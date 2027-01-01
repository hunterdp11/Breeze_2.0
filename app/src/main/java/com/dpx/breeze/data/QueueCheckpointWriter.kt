package com.dpx.breeze.data

import java.util.concurrent.Executor

/** Encode immutable queue windows off the UI thread. Only the latest window can commit. */
internal class QueueCheckpointWriter(
    private val executor: Executor,
    private val encode: (UserLibraryStore.ResumeQueue) -> String,
    private val write: (String) -> Unit
) {
    @Volatile
    var pending: UserLibraryStore.ResumeQueue? = null
        private set

    fun save(items: List<MediaItem>, index: Int, radio: Boolean, flowLanguage: String? = null) {
        if (index !in items.indices) return
        val first = (index - 10).coerceAtLeast(0)
        val ahead = if (radio) RadioQueue.TARGET else 30
        val window = items.subList(first, minOf(items.size, index + ahead + 1)).toList()
        val snapshot = UserLibraryStore.ResumeQueue(window, index - first, radio, flowLanguage)
        synchronized(this) {
            if (pending == snapshot) return
            pending = snapshot
        }
        executor.execute {
            if (pending !== snapshot) return@execute
            try {
                val data = encode(snapshot)
                synchronized(this) {
                    if (pending === snapshot) write(data)
                }
            } finally {
                synchronized(this) {
                    if (pending === snapshot) pending = null
                }
            }
        }
    }

    @Synchronized
    fun clear(clearPreferences: () -> Unit) {
        pending = null
        clearPreferences()
    }
}
