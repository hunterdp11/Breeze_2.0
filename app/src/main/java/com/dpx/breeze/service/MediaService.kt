package com.dpx.breeze.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.dpx.breeze.uiText
import com.google.common.util.concurrent.Futures
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.AudioDownloadManager
import com.dpx.breeze.data.YouTubeRepository
import kotlinx.coroutines.*
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.dpx.breeze.MainActivity
import com.dpx.breeze.R
import com.dpx.breeze.audio.BreezeEqualizerEngine
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.SettableFuture
import dagger.hilt.android.AndroidEntryPoint
import okhttp3.OkHttpClient
import java.util.concurrent.Executors
import javax.inject.Inject

private const val CATALOG_DURATION = "breeze.catalogDurationMs"

private fun MediaMetadata.catalogDuration() = extras?.getLong(CATALOG_DURATION)?.takeIf { it > 0L }

internal fun buildMedia3Item(item: MediaItem, streamUrl: String): androidx.media3.common.MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(item.title)
        .setDisplayTitle(item.title)
        .setExtras(android.os.Bundle().apply { putLong(CATALOG_DURATION, item.duration ?: 0L) })
        .setArtist(item.artist)
        .setSubtitle(item.artist)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setIsPlayable(true)
        .setArtworkUri(item.artUri?.let { android.net.Uri.parse(it) })
        .build()
    return androidx.media3.common.MediaItem.Builder()
        .setMediaId(item.id)
        .setUri(streamUrl)
        .setMediaMetadata(metadata)
        .build()
}

@AndroidEntryPoint
class MediaService : MediaSessionService() {

    @Inject
    lateinit var player: ExoPlayer

    @Inject
    lateinit var playbackBridge: PlaybackCommandBridge

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var equalizerEngine: BreezeEqualizerEngine

    // Schedule just the next boundary. Player events re-arm it after a pause, seek or speed change.
    private val loopHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val checkBoundary = Runnable { scheduleMoment() }

    @Inject lateinit var library: com.dpx.breeze.data.UserLibraryStore

    @Inject lateinit var cloudSync: com.dpx.breeze.data.CloudSyncRepository
    private val like = SessionCommand("com.dpx.breeze.LIKE", Bundle.EMPTY)
    private val unlike = SessionCommand("com.dpx.breeze.UNLIKE", Bundle.EMPTY)
    private var displayedLike: Boolean? = null

    @OptIn(UnstableApi::class)
    private fun updateHeart() {
        val session = mediaSession ?: return
        val id = player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }
        val liked = id?.let { library.likedSongs.value.any { song -> song.id == id } }
        if (displayedLike == liked) return
        displayedLike = liked
        if (liked == null) {
            session.setCustomLayout(emptyList())
            return
        }
        val icon = if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        val button = CommandButton.Builder(icon)
            .setSessionCommand(if (liked) unlike else like)
            .setDisplayName(uiText(if (liked) R.string.ui_unlike else R.string.ui_like))
            .build()
        session.setCustomLayout(listOf(button))
    }

    private val checkpoint = object : Runnable {
        override fun run() {
            savePlayback()
            if (player.isPlaying) loopHandler.postDelayed(this, 5000L)
        }
    }

    private fun savePlayback() {
        if (!playbackBridge.resumeEnabled || player.playbackState == Player.STATE_IDLE) return
        val current = player.currentMediaItem ?: return
        val metadata = current.mediaMetadata
        val duration = player.duration.takeIf { it > 0L }
        if (duration == null && player.playbackState == Player.STATE_BUFFERING) return
        val track = com.dpx.breeze.data.MediaItem(
            current.mediaId, metadata.title?.toString() ?: return, metadata.artist?.toString().orEmpty(),
            metadata.artworkUri?.toString(), metadata.catalogDuration() ?: duration
        )
        library.savePlayback(track, if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition)
    }

    private fun scheduleMoment() {
        loopHandler.removeCallbacks(checkBoundary)
        val moment = playbackBridge.momentLoop.value ?: return
        val end = moment.endMs ?: return
        if (player.currentMediaItem?.mediaId != moment.track.id || !player.isPlaying) return
        val duration = player.duration
        val boundary = if (duration > 0L) minOf(end, duration - 60L) else end
        if (boundary <= moment.startMs) {
            playbackBridge.setMomentLoop(null)
            return
        }
        val remaining = boundary - player.currentPosition
        if (remaining <= 0L) {
            if (!playbackBridge.advanceMoment()) player.seekTo(moment.startMs)
        } else {
            val delayMs = (remaining / player.playbackParameters.speed).toLong().coerceAtLeast(1L)
            loopHandler.postDelayed(checkBoundary, delayMs)
        }
    }

    @Inject lateinit var streams: YouTubeRepository
    @Inject lateinit var downloads: AudioDownloadManager
    private val transportScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recovery: Job? = null
    private var failedItem: androidx.media3.common.MediaItem? = null
    private var stallCheck: Job? = null

    // A progressive URL cannot switch formats in place. Only replace a stalled
    // stream, preserving the recording, current position and any staged next item.
    private fun watchBuffering() {
        stallCheck?.cancel()
        val item = player.currentMediaItem ?: return
        val uri = item.localConfiguration?.uri ?: return
        if (uri.scheme != "https") return
        fun stalled() = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING &&
            player.currentMediaItem === item
        if (!stalled()) return
        stallCheck = transportScope.launch {
            delay(if (streams.limitedBandwidth()) 600L else 1_500L)
            while (stalled()) {
                if (streams.limitedBandwidth()) {
                    val fallback = streams.stallFallback(uri.toString())
                    if (!stalled()) return@launch
                    if (fallback != null) {
                        val index = player.currentMediaItemIndex
                        val queue = List(player.mediaItemCount) { i ->
                            if (i == index) item.buildUpon().setUri(fallback).build()
                            else player.getMediaItemAt(i)
                        }
                        player.setMediaItems(queue, index, player.currentPosition.coerceAtLeast(0L))
                        player.prepare()
                        return@launch
                    }
                }
                delay(if (streams.limitedBandwidth()) 2_500L else 1_200L)
            }
        }
    }

    private suspend fun playable(track: MediaItem, refresh: Boolean): androidx.media3.common.MediaItem {
        val local = downloads.getLocalUriIfExists(track.id)
        suspend fun lookup(fresh: Boolean) = streams.getAudioUrl(
            videoId = track.id, quality = library.getAudioQuality(), forceRefresh = fresh,
            title = track.title, artist = track.artist, durationMs = track.duration, foreground = true
        )?.url
        val url = local ?: lookup(refresh) ?: (if (!refresh) lookup(true) else null)
            ?: error("No playable stream available")
        return buildMedia3Item(track, url)
    }

    private fun retryFailedItem(item: androidx.media3.common.MediaItem) {
        val position = player.currentPosition.coerceAtLeast(0L)
        if (playbackBridge.hasController) {
            playbackBridge.retry(item.mediaId, position)
            return
        }
        if (recovery?.isActive == true || !playbackBridge.resumeEnabled) return
        val metadata = item.mediaMetadata
        val track = MediaItem(item.mediaId, metadata.title?.toString().orEmpty(),
            metadata.artist?.toString().orEmpty(), metadata.artworkUri?.toString(),
            metadata.catalogDuration() ?: player.duration.takeIf { it > 0L })
        recovery = transportScope.launch {
            try {
                val fresh = playable(track, refresh = true)
                ensureActive()
                if (player.currentMediaItem !== item || failedItem !== item) return@launch
                player.setMediaItem(fresh, position)
                player.prepare()
                player.play()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("Breeze", "Notification retry failed", e)
                if (player.currentMediaItem === item) player.pause()
            }
        }
    }

    private val audioSessionListener = object : Player.Listener {
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            failedItem = player.currentMediaItem
            if (!playbackBridge.hasController) player.pause()
        }

        override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) {
            updateHeart()
            failedItem = null
        }

        @OptIn(UnstableApi::class)
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            val loop = playbackBridge.momentLoop.value ?: return
            if (reason == Player.DISCONTINUITY_REASON_SEEK &&
                newPosition.mediaItem?.mediaId == loop.track.id &&
                newPosition.positionMs !in loop.startMs until (loop.endMs ?: return)
            ) playbackBridge.setMomentLoop(null)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_POSITION_DISCONTINUITY)) {
                watchBuffering()
            }
            if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                loopHandler.removeCallbacks(checkpoint)
                checkpoint.run()
            }
            if (playbackBridge.momentLoop.value != null && events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_TIMELINE_CHANGED
                )) scheduleMoment()
        }

        @OptIn(UnstableApi::class)
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            equalizerEngine.attachAudioSession(audioSessionId)
        }
    }

    var mediaSession: MediaSession? = null

    private val bitmapExecutor by lazy {
        MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        if (!(application as com.dpx.breeze.BreezeApp).trustedInstall) {
            stopSelf()
            return
        }
        // A system process kill can leave a detached, paused card with a dead session.
        dismissPlaybackCard()
        player.addListener(audioSessionListener)
        equalizerEngine.attachAudioSession(player.audioSessionId)
        playbackBridge.bindLyricClock { id ->
            if (player.currentMediaItem?.mediaId == id) player.currentPosition.coerceAtLeast(0L) else null
        }
        playbackBridge.bindMomentPlayer {
            // A controller seek can still be in transit, especially between two marks
            // on the same track. The discontinuity re-arms immediately on receipt.
            loopHandler.removeCallbacks(checkBoundary)
            if (playbackBridge.momentLoop.value != null) loopHandler.postDelayed(checkBoundary, 100L)
        }
        playbackBridge.bindSleepPlayer { player.pause() }
        playbackBridge.bindVibePlayer { mode ->
            player.playbackParameters = PlaybackParameters(mode.rate, mode.pitch)
        }

        // Configure Breeze's naked white silhouette icon for Android notification & lockscreen media pill
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_breeze_notification)
            }
        setMediaNotificationProvider(notificationProvider)

        // Wrap ExoPlayer so Lockscreen, Notification, and Bluetooth Next/Prev always appear active and drive queue
        val sessionPlayer = object : ForwardingPlayer(player) {
            // Media3 calls prepare before play on an idle session. Preparing an expired URL
            // here would clear the error and race the app's fresh stream resolution.
            override fun prepare() {
                if (failedItem != null && currentMediaItem === failedItem) return
                super.prepare()
            }

            override fun play() {
                val item = currentMediaItem
                if (item != null && item === failedItem) retryFailedItem(item)
                else super.play()
            }

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                // Some external controllers send this directly instead of play().
                val item = currentMediaItem
                if (playWhenReady && item != null && item === failedItem) {
                    retryFailedItem(item)
                    return
                }
                if (!playWhenReady) recovery?.cancel()
                super.setPlayWhenReady(playWhenReady)
            }

            override fun pause() {
                recovery?.cancel()
                super.pause()
            }

            override fun stop() {
                recovery?.cancel()
                super.stop()
            }

            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands()
                    .buildUpon()
                    .addAll(
                        COMMAND_PLAY_PAUSE,
                        COMMAND_PREPARE,
                        COMMAND_STOP,
                        COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                        COMMAND_SEEK_TO_NEXT,
                        COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        COMMAND_SEEK_TO_PREVIOUS,
                        COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                        COMMAND_GET_CURRENT_MEDIA_ITEM,
                        COMMAND_GET_METADATA
                    )
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    COMMAND_PLAY_PAUSE,
                    COMMAND_PREPARE,
                    COMMAND_STOP,
                    COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    COMMAND_SEEK_TO_NEXT,
                    COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    COMMAND_SEEK_TO_PREVIOUS,
                    COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    COMMAND_GET_CURRENT_MEDIA_ITEM,
                    COMMAND_GET_METADATA -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasNextMediaItem(): Boolean = playbackBridge.hasNext

            override fun hasPreviousMediaItem(): Boolean = playbackBridge.hasPrevious

            override fun seekToNext() {
                playbackBridge.dispatchSkipNext()
            }

            override fun seekToNextMediaItem() {
                playbackBridge.dispatchSkipNext()
            }

            override fun seekToPrevious() {
                playbackBridge.dispatchSkipPrevious()
            }

            override fun seekToPreviousMediaItem() {
                playbackBridge.dispatchSkipPrevious()
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession, controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controller)
                if (!base.isAccepted || !(session.isMediaNotificationController(controller) || controller.isTrusted)) {
                    return base
                }
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailablePlayerCommands(base.availablePlayerCommands)
                    .setAvailableSessionCommands(base.availableSessionCommands.buildUpon()
                        .add(like).add(unlike).build())
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession, controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand, args: Bundle
            ): ListenableFuture<SessionResult> {
                val desired = when (customCommand.customAction) {
                    like.customAction -> true
                    unlike.customAction -> false
                    else -> return super.onCustomCommand(session, controller, customCommand, args)
                }
                val current = player.currentMediaItem
                val metadata = current?.mediaMetadata
                if (current == null || current.mediaId.isBlank() || metadata?.title.isNullOrBlank()) {
                    return Futures.immediateFuture(SessionResult(SessionError.ERROR_INVALID_STATE))
                }
                val song = MediaItem(current.mediaId, metadata!!.title.toString(),
                    metadata.artist?.toString().orEmpty(), metadata.artworkUri?.toString(),
                    player.duration.takeIf { it > 0L })
                val result = SettableFuture.create<SessionResult>()
                transportScope.launch {
                    withContext(Dispatchers.IO) { library.toggleLikedSong(song, desired) }
                    cloudSync.schedulePush()
                }.invokeOnCompletion { error ->
                    result.set(SessionResult(if (error == null) SessionResult.RESULT_SUCCESS
                        else SessionError.ERROR_UNKNOWN))
                }
                return result
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                // Android needs an actual playable timeline, even after the Activity is gone.
                val saved = if (playbackBridge.hasController) playbackBridge.resumeSelection()
                    else library.lastPlayback()
                if (saved == null || player.mediaItemCount != 0) {
                    future.setException(IllegalStateException("No track available for resumption"))
                    return future
                }
                val track = saved.first
                recovery?.cancel()
                recovery = transportScope.launch {
                    try {
                        val item = playable(track, refresh = false)
                        ensureActive()
                        val current = if (playbackBridge.hasController) playbackBridge.resumeSelection()
                            else library.lastPlayback()
                        if (future.isCancelled || player.mediaItemCount != 0 || current?.first?.id != track.id) {
                            future.cancel(false)
                            return@launch
                        }
                        playbackBridge.resumeEnabled = true
                        future.set(MediaSession.MediaItemsWithStartPosition(
                            listOf(item), 0, current.second.coerceAtLeast(0L)
                        ))
                    } catch (e: CancellationException) {
                        future.cancel(false)
                        throw e
                    } catch (e: Exception) {
                        future.setException(e)
                    }
                }
                return future
            }
        }

        val bitmapLoader = CacheBitmapLoader(
            DataSourceBitmapLoader(
                bitmapExecutor,
                OkHttpDataSource.Factory(okHttpClient)
            )
        )

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(bitmapLoader)
            .setCallback(sessionCallback)
            .build()
        transportScope.launch {
            withContext(Dispatchers.IO) { library.refreshLikes() }
            library.likedSongs.collect { updateHeart() }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    private var pauseTimeout: Job? = null

    @OptIn(UnstableApi::class)
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        // Some launchers kill detached services before delivering onTaskRemoved.
        // Keep an existing playback session foreground briefly after a pause.
        val paused = !player.playWhenReady && player.playbackState == Player.STATE_READY
        if (!paused) {
            pauseTimeout?.cancel()
            pauseTimeout = null
        } else if (isPlaybackOngoing && pauseTimeout == null) {
            pauseTimeout = transportScope.launch {
                delay(5 * 60_000L)
                if (mediaSession === session && !player.playWhenReady) {
                    savePlayback()
                    endPauseGrace(session)
                }
            }
        }
        super.onUpdateNotification(session, startInForegroundRequired || (paused && isPlaybackOngoing))
    }

    @OptIn(UnstableApi::class)
    private fun endPauseGrace(session: MediaSession) {
        super.onUpdateNotification(session, false)
        // Media3 posts the detached notification on the main executor.
        loopHandler.post {
            if (mediaSession === session && !player.playWhenReady && !isPlaybackOngoing) {
                dismissPlaybackCard()
            }
        }
    }

    override fun onDestroy() {
        transportScope.cancel()
        savePlayback()
        loopHandler.removeCallbacks(checkpoint)
        player.removeListener(audioSessionListener)
        equalizerEngine.attachAudioSession(0)
        playbackBridge.bindVibePlayer(null)
        playbackBridge.bindLyricClock(null)
        loopHandler.removeCallbacks(checkBoundary)
        playbackBridge.bindMomentPlayer(null)
        playbackBridge.bindSleepPlayer(null)
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        dismissPlaybackCard()
        bitmapExecutor.shutdownNow()
        super.onDestroy()
    }

    @OptIn(UnstableApi::class)
    private fun dismissPlaybackCard() {
        getSystemService(NotificationManager::class.java)
            .cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Home and screen lock keep the live session. Only removing the task ends playback.
        recovery?.cancel()
        savePlayback()
        player.pause()
        player.stop()
        // A bound controller can delay onDestroy. Clear the timeline immediately so
        // Media3 also invalidates outstanding notification artwork updates.
        player.clearMediaItems()
        stopForeground(STOP_FOREGROUND_REMOVE)
        dismissPlaybackCard()
        stopSelf()
    }
}
