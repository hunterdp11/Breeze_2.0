package com.dpx.breeze.service

import com.dpx.breeze.data.AudioMoment
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.audio.PlaybackVibe
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges system MediaSession transport commands (Lockscreen, Notification Panel, Bluetooth/Wear)
 * back to the ViewModel-managed radio/queue state.
 */
@Singleton
class PlaybackCommandBridge @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile
    private var onSkipNext: (() -> Unit)? = null

    @Volatile
    private var onSkipPrevious: (() -> Unit)? = null

    @Volatile
    var hasNext: Boolean = true

    var resumeEnabled = false

    @Volatile
    var hasPrevious: Boolean = true

    // Main-thread commands survive activity recreation and do not retain the UI.
    private val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private var selection: (() -> Pair<MediaItem, Long>?)? = null
    private var onRetry: ((String, Long) -> Unit)? = null
    val hasController: Boolean get() = selection != null
    fun resumeSelection() = selection?.invoke()
    fun retry(id: String, position: Long) { onRetry?.invoke(id, position) }
    private var onSleep: (() -> Unit)? = null
    private var pauseService: (() -> Unit)? = null
    private val deadline = MutableStateFlow(0L)
    val sleepDeadline = deadline.asStateFlow()

    private val loop = MutableStateFlow<AudioMoment?>(null)
    val momentLoop = loop.asStateFlow()
    private var loopChanged: (() -> Unit)? = null

    fun bindMomentPlayer(callback: (() -> Unit)?) {
        loopChanged = callback
        if (callback == null) setMomentLoop(null) else callback()
    }

    private var onMomentEnd: (() -> Unit)? = null

    fun advanceMoment(): Boolean {
        val next = onMomentEnd ?: return false
        setMomentLoop(null)
        next()
        return true
    }

    fun setMomentLoop(moment: AudioMoment?, onEnd: (() -> Unit)? = null) {
        onMomentEnd = if (moment?.endMs != null) onEnd else null
        loop.value = moment?.takeIf { it.endMs != null }
        loopChanged?.invoke()
    }

    private val currentVibe = MutableStateFlow(PlaybackVibe.ORIGINAL)
    val vibe = currentVibe.asStateFlow()
    private var applyRate: ((PlaybackVibe) -> Unit)? = null

    fun bindVibePlayer(change: ((PlaybackVibe) -> Unit)?) {
        applyRate = change
        if (change == null) currentVibe.value = PlaybackVibe.ORIGINAL
        else change(currentVibe.value)
    }

    fun selectVibe(mode: PlaybackVibe) {
        if (currentVibe.value == mode) return
        applyRate?.invoke(mode)
        currentVibe.value = mode
    }

    // Read only on the app main thread, which also owns the service player.
    // The session controller can temporarily extrapolate past a pending seek.
    private var lyricClock: ((String) -> Long?)? = null

    fun bindLyricClock(clock: ((String) -> Long?)?) { lyricClock = clock }
    fun lyricPosition(id: String): Long? = lyricClock?.invoke(id)

    fun bindSleepPlayer(pause: (() -> Unit)?) {
        pauseService = pause
        if (pause == null) setSleepTimer(0)
    }

    fun setSleepTimer(minutes: Int) {
        timerJob?.cancel()
        timerJob = null
        if (minutes <= 0) {
            deadline.value = 0L
            return
        }
        val end = SystemClock.elapsedRealtime() + minutes.coerceAtMost(120) * 60_000L
        deadline.value = end
        timerJob = timerScope.launch {
            while (true) {
                val left = end - SystemClock.elapsedRealtime()
                if (left <= 0L) break
                delay(left)
            }
            deadline.value = 0L
            onSleep?.invoke()
            pauseService?.invoke()
        }
    }

    fun register(
        onSkipNext: () -> Unit,
        onSkipPrevious: () -> Unit,
        selection: () -> Pair<MediaItem, Long>?,
        onRetry: (String, Long) -> Unit,
        onSleep: () -> Unit
    ) {
        this.selection = selection
        this.onRetry = onRetry
        this.onSleep = onSleep
        this.onSkipNext = onSkipNext
        this.onSkipPrevious = onSkipPrevious
    }

    fun unregister() {
        if (onMomentEnd != null) setMomentLoop(null)
        selection = null
        onRetry = null
        onSleep = null
        onSkipNext = null
        onSkipPrevious = null
    }

    fun dispatchSkipNext() {
        val action = onSkipNext ?: return
        ContextCompat.getMainExecutor(context).execute { action() }
    }

    fun dispatchSkipPrevious() {
        val action = onSkipPrevious ?: return
        ContextCompat.getMainExecutor(context).execute { action() }
    }
}
