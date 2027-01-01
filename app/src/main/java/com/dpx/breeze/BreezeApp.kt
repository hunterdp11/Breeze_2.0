package com.dpx.breeze

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import javax.inject.Inject

@HiltAndroidApp
class BreezeApp : Application(), ImageLoaderFactory {

    // Android verifies APK contents at install. Check the signing identity once
    // per process, including when playback starts without an activity.
    internal val trustedInstall by lazy { BuildConfig.DEBUG || hasReleaseSigner() }

    @Inject
    lateinit var okHttpClient: OkHttpClient

    override fun newImageLoader(): ImageLoader {
        val imageOkHttp = okHttpClient.newBuilder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 24
                }
            )
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(imageOkHttp)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.28)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("breeze_image_cache"))
                    .maxSizeBytes(120L * 1024 * 1024)
                    .build()
            }
            .allowHardware(true)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        AppLanguage.bind(this)

        NewPipe.init(
            object : Downloader() {
                override fun execute(request: Request): Response {
                    val headers = request.headers()
                    val contentType = headers.entries
                        .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
                        ?.value
                        ?.firstOrNull()
                        ?.toMediaTypeOrNull()

                    val bodyBytes = request.dataToSend()
                    val requestBody = bodyBytes?.toRequestBody(contentType)

                    val hasUserAgent = headers.keys.any { it.equals("User-Agent", ignoreCase = true) }
                    val httpRequest = okhttp3.Request.Builder()
                        .url(request.url())
                        .method(request.httpMethod(), requestBody)
                        .apply {
                            headers.forEach { (key, values) ->
                                values.forEach { value -> addHeader(key, value) }
                            }
                            if (!hasUserAgent) {
                                header(
                                    "User-Agent",
                                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36"
                                )
                            }
                        }
                        .build()

                    val response = okHttpClient.newCall(httpRequest).execute()
                    if (response.code == 429) {
                        response.close()
                        throw ReCaptchaException("reCaptcha Challenge requested", request.url())
                    }
                    val bodyStr = response.body?.string()
                    return Response(
                        response.code,
                        response.message,
                        response.headers.toMultimap(),
                        bodyStr,
                        response.request.url.toString()
                    )
                }
            },
            Localization("en", "US"),
            ContentCountry("US")
        )

        Log.d("Breeze", "NewPipeExtractor initialized with shared OkHttpClient")
    }
}
