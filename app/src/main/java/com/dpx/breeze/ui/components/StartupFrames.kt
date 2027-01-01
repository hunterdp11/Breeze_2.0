package com.dpx.breeze.ui.components

import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.withTimeoutOrNull

// These passes apply only while the first-run loader is opaque.
internal enum class HomePass { DOCK, HEADER, SEARCH, FILTERS, FLOW, HEADER_BLUR, HISTORY, PINS, COMPLETE }
internal enum class TabPass { HEADER, FEATURE, CONTROLS, COMPLETE }

/** One per shell. Only the main thread writes these from the covered drawing pass. */
internal class StartupFrames {
    // Count submitted sections, not device-specific driver programs. A retry
    // can repeat a pass but must never move the progress indicator backwards.
    private val completed = androidx.compose.runtime.mutableIntStateOf(0)
    private val total = HomePass.entries.size + 3 * TabPass.entries.size
    val progress: Float get() = completed.intValue.toFloat() / total

    fun submitted(pass: HomePass) {
        completed.intValue = maxOf(completed.intValue, pass.ordinal + 1)
    }

    fun submitted(tab: Int, pass: TabPass) {
        val count = HomePass.entries.size + (tab - 1) * TabPass.entries.size + pass.ordinal + 1
        completed.intValue = maxOf(completed.intValue, count.coerceAtMost(total))
    }

    private val cover = kotlinx.coroutines.CompletableDeferred<Unit>()
    suspend fun awaitCover() = cover.await()
    private var homeDrawn = false
    private var tabsDrawn = false
    private val viewport = kotlinx.coroutines.CompletableDeferred<Unit>()
    private val tabs = kotlinx.coroutines.CompletableDeferred<Unit>()
    private var recordingMix = false
    private var mixDrawn = false

    fun mixReady() { viewport.complete(Unit) }

    // Never block startup on the library or network. A caller registers only
    // after a non-empty local mix exists, and the splash has a hard deadline.
    suspend fun recordMix(draw: suspend (Float) -> Unit) {
        if (mixDrawn || recordingMix) return
        recordingMix = true
        try {
            viewport.await()
            tabs.await()
            draw(0.58f)
            draw(1f)
            mixDrawn = true
        } finally {
            recordingMix = false
        }
    }

    fun drawn(tabsReady: Boolean) {
        homeDrawn = true
        tabsDrawn = tabsReady
        if (tabsReady && !tabs.isCompleted) tabs.complete(Unit)
    }

    suspend fun awaitSettled(maxWaitMs: Long, refreshHz: Float) {
        // The splash entrance is finished. Hidden tabs can now spend frames
        // recording their lists without competing with the moving logo.
        cover.complete(Unit)
        val frames = FrameStreak(refreshHz)
        withTimeoutOrNull(maxWaitMs) {
            while (!frames.accept(withFrameNanos { it }, homeDrawn && tabsDrawn && !recordingMix)) {
                // Frame callbacks suspend between samples. Never block UI or await the network.
            }
        }
    }
}

internal class FrameStreak(refreshHz: Float) {
    private val limit = (1_500_000_000.0 / (refreshHz.takeIf { it > 0f } ?: 60f)).toLong()
    private var last = -1L
    private var streak = 0

    fun accept(frameNanos: Long, ready: Boolean): Boolean {
        streak = if (ready && last >= 0 && frameNanos - last in 1L..limit) streak + 1 else 0
        last = if (ready) frameNanos else -1L
        return streak >= 3
    }
}

// A Compose frame callback precedes drawing. During the static part of the
// splash, give RenderThread a chance to submit the previous layer before
// preparing another one. Never block the UI thread or delay a visible gesture.
internal suspend fun android.view.View.awaitCoveredDraw() {
    val observer = viewTreeObserver
    if (android.os.Build.VERSION.SDK_INT < 29 || !isHardwareAccelerated || !observer.isAlive) {
        withFrameNanos { }
        return
    }
    val submitted = kotlinx.coroutines.CompletableDeferred<Unit>()
    val callback = Runnable { submitted.complete(Unit) }
    observer.registerFrameCommitCallback(callback)
    try {
        invalidate()
        kotlinx.coroutines.withTimeoutOrNull(260L) { submitted.await() }
    } finally {
        if (!submitted.isCompleted && observer.isAlive) observer.unregisterFrameCommitCallback(callback)
    }
}
