package com.dpx.breeze.di

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.dpx.breeze.audio.BreezeAudioProcessor
import com.dpx.breeze.service.PlaybackCommandBridge
import com.dpx.breeze.audio.BreezeEqualizerEngine
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.dpx.breeze.data.YouTubeStreamHeaders
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ServiceComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ServiceScoped
import okhttp3.OkHttpClient

@Module
@InstallIn(ServiceComponent::class)
object ServiceModule {

    @ServiceScoped
    @Provides
    fun provideAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

    @OptIn(UnstableApi::class)
    @ServiceScoped
    @Provides
    fun provideExoPlayer(
        @ApplicationContext context: Context,
        audioAttributes: AudioAttributes,
        dataSourceFactory: DataSource.Factory,
        playbackBridge: PlaybackCommandBridge,
        equalizerEngine: BreezeEqualizerEngine
    ): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                35_000, // Refill before the remaining reserve becomes critical.
                75_000, // About 1.5 MB at 160 kbps.
                80,     // bufferForPlaybackMs: emit audio immediately on first decoded AAC/Opus frames
                1_600   // Hold a little more after an underrun to avoid repeated starts.
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val fastFailoverPolicy = object : DefaultLoadErrorHandlingPolicy(2) {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val err = loadErrorInfo.exception
                if (err is HttpDataSource.InvalidResponseCodeException &&
                    (err.responseCode == 403 || err.responseCode == 404 || err.responseCode == 410 || err.responseCode == 416)
                ) {
                    // Fail over to fallback stream client immediately instead of stalling 7s retrying 403
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo).coerceAtMost(650L)
            }
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(fastFailoverPolicy)

        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(BreezeAudioProcessor(equalizerEngine, playbackBridge.vibe)))
                .build()
        }
        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }
}

@Module
@InstallIn(dagger.hilt.components.SingletonComponent::class)
object AudioSourceModule {
    @OptIn(UnstableApi::class)
    @javax.inject.Singleton
    @Provides
    fun provideDataSourceFactory(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient
    ): DataSource.Factory {
        // Share the exact OkHttp connection pool while binding each googlevideo request
        // to the client User-Agent that signed it, preventing HTTP 403 rejections.
        val playerHttpClient = okHttpClient.newBuilder()
            .addInterceptor { chain ->
                val original = chain.request()
                val urlStr = original.url.toString()
                val host = original.url.host
                val isGooglevideo = host.endsWith("googlevideo.com", ignoreCase = true)
                val targetReq = if (isGooglevideo) {
                    val ua = YouTubeStreamHeaders.userAgentForUrl(urlStr)
                    original.newBuilder()
                        .header("User-Agent", ua)
                        .header("Accept-Encoding", "identity")
                        .build()
                } else {
                    original
                }

                chain.proceed(targetReq)
            }
            .build()
        val http = OkHttpDataSource.Factory(playerHttpClient)
        return DefaultDataSource.Factory(context, DataSource.Factory {
            BoundedAudioSource(http.createDataSource(), com.dpx.breeze.data.playbackDelivery)
        })
    }
}
