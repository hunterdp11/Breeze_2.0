package com.dpx.breeze.audio

import android.content.Context
import androidx.compose.runtime.*
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.dpx.breeze.data.AudioMoment
import kotlinx.coroutines.*

/** Editor-only playback. Never touches MediaSession, listening statistics or Smart Resume. */
@androidx.annotation.OptIn(UnstableApi::class)
internal class MomentPreview(
    private val context: Context,
    moment: AudioMoment,
    private val sources: dagger.Lazy<DataSource.Factory>,
    private val resolve: suspend (Boolean) -> String?,
    private val takePlayback: () -> (() -> Unit)?
) : Player.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loading: Job? = null
    private var ticker: Job? = null
    private var player: ExoPlayer? = null
    private var url: String? = null
    private var restore: (() -> Unit)? = null
    private var clipStart = 0L
    private var clipEnd by mutableStateOf<Long?>(null)
    private var retry = false
    private var wanted = false
    var playing by mutableStateOf(false)
        private set
    var buffering by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var position by mutableLongStateOf(moment.startMs)
        private set
    var duration by mutableLongStateOf(moment.track.duration ?: 0L)
        private set
    val repeating get() = clipEnd != null

    fun now(): Long = player?.takeIf { it.playbackState == Player.STATE_READY }
        ?.let { clipStart + it.currentPosition } ?: position

    fun pause() {
        wanted = false
        position = now()
        loading?.cancel()
        player?.pause()
        buffering = false
        playing = false
        ticker?.cancel()
    }

    fun seek(ms: Long) {
        val target = ms.coerceAtLeast(0L)
        if (repeating && (target < clipStart || target >= clipEnd!!)) {
            val resume = wanted
            pause()
            position = target
            setSource(0L, null)
            if (resume) play()
        } else {
            position = target
            player?.seekTo(target - clipStart)
        }
    }

    fun preview(start: Long, end: Long?) {
        pause()
        position = start
        val from = if (end == null) 0L else start
        if (clipStart != from || clipEnd != end) setSource(from, end)
        else player?.seekTo(start - from)
        play()
    }

    fun clearLoop() {
        if (!repeating) return
        pause()
        setSource(0L, null)
    }

    private fun setSource(from: Long, until: Long?) {
        clipStart = from
        clipEnd = until
        val p = player ?: return
        val item = MediaItem.Builder().setUri(url ?: return)
        if (until != null) {
            item.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(from).setEndPositionMs(until).build())
        }
        p.repeatMode = if (until == null) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
        p.setMediaItem(item.build(), (position - from).coerceAtLeast(0L))
        p.prepare()
    }

    fun play() {
        if (wanted) return
        if (restore == null) {
            restore = takePlayback()
            if (restore == null) {
                message = "Wait for playback to settle or leave the live room."
                return
            }
        }
        message = null
        wanted = true
        buffering = true
        loading = scope.launch {
            try {
                if (player == null) {
                    val stream = withContext(Dispatchers.IO) { resolve(retry) }
                    ensureActive()
                    if (stream == null) return@launch failed()
                    url = stream
                    player = ExoPlayer.Builder(context)
                        .setMediaSourceFactory(DefaultMediaSourceFactory(sources.get()))
                        .setAudioAttributes(AudioAttributes.DEFAULT, true)
                        .setHandleAudioBecomingNoisy(true)
                        .build().also { it.addListener(this@MomentPreview) }
                    setSource(clipStart, clipEnd)
                }
                val p = player ?: return@launch
                if (p.playbackState == Player.STATE_ENDED) p.seekTo(0L)
                p.play()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed()
            }
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (player !== this.player) return
        if (player.playerError != null) return failed()
        if (!repeating && player.duration > 0L) duration = player.duration
        if (player.playbackState == Player.STATE_ENDED) {
            position = 0L
            wanted = false
        }
        if (!player.playWhenReady && playing) {
            if (wanted) restore = null
            wanted = false
        }
        buffering = wanted && player.playbackState == Player.STATE_BUFFERING
        playing = player.isPlaying
        if (playing && ticker?.isActive != true) ticker = scope.launch {
            while (isActive && playing) {
                position = now()
                delay(70)
            }
        }
        if (!playing) ticker?.cancel()
    }

    private fun failed() {
        pause()
        retry = true
        message = "Preview unavailable. Tap play to retry."
        releasePlayer()
    }

    private fun releasePlayer() {
        val p = player
        player = null
        p?.removeListener(this)
        p?.release()
        restore?.invoke()
        restore = null
    }

    fun interrupt() {
        restore = null
        pause()
    }

    fun close() {
        scope.cancel()
        releasePlayer()
    }
}
