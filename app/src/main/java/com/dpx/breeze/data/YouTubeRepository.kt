package com.dpx.breeze.data

import android.net.Uri
import android.util.Log
import com.dpx.breeze.service.YoutubeService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import com.dpx.breeze.di.AUDIO_CHUNK_BYTES
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class ResolvedAudioStream(
    val url: String,
    val source: String,
    val videoTitle: String? = null,
    val channel: String? = null,
    val matchedRecording: MediaItem? = null,
    val bitrateBps: Int = 0,
    val lighter: AudioCandidate? = null,
    val durationMs: Long? = null
)

object YouTubeStreamHeaders {
    private const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36"
    private const val ANDROID_UA =
        "com.google.android.youtube/21.26.364 (Linux; U; Android 14) gzip"
    private const val ANDROID_VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip"
    private const val IOS_UA =
        "com.google.ios.youtube/20.02.2 (iPhone16,2; U; CPU iOS 18_2_0 like Mac OS X;)"
    private const val VISIONOS_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"
    private const val TV_UA =
        "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"

    fun userAgentForUrl(url: String): String {
        val clientTag = runCatching { Uri.parse(url).getQueryParameter("c") }
            .getOrNull()
            ?.uppercase()
        return when (clientTag) {
            "ANDROID_VR" -> ANDROID_VR_UA
            "ANDROID" -> ANDROID_UA
            "IOS" -> IOS_UA
            "VISIONOS" -> VISIONOS_UA
            "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> TV_UA
            else -> CHROME_UA
        }
    }
}

@Singleton
class YouTubeRepository @Inject constructor(
    private val youtubeService: YoutubeService,
    private val innerTubeClient: InnerTubeClient,
    okHttpClient: OkHttpClient
) {
    private data class StreamKey(
        val videoId: String,
        val quality: String,
        val title: String?,
        val artist: String?,
        val durationSeconds: Long?
    )

    // Player duration is precise to milliseconds while the catalog rounds to seconds.
    // Keep distinct recordings separate without losing the prefetch on resume.
    private fun streamKey(id: String, quality: String, title: String?, artist: String?, duration: Long?) =
        StreamKey(id, quality, title, artist, duration?.let { (it + 500L) / 1000L })

    private fun MediaItem.streamKey(quality: String) = streamKey(id, quality, title, artist, duration)

    private data class CachedStream(
        val resolved: ResolvedAudioStream,
        val cachedAtMs: Long,
        val verifiedFullRange: Boolean = false
    )

    private val preflightClient = okHttpClient.newBuilder()
        .connectTimeout(1800, TimeUnit.MILLISECONDS)
        .readTimeout(1800, TimeUnit.MILLISECONDS)
        .callTimeout(2200, TimeUnit.MILLISECONDS)
        .build()

    private val streamCache = ConcurrentHashMap<StreamKey, CachedStream>()
    internal fun limitedBandwidth() = playbackDelivery.constrained(android.os.SystemClock.elapsedRealtime())

    internal suspend fun stallFallback(url: String): String? = withContext(Dispatchers.IO) {
        val stream = streamCache.values.firstOrNull { it.resolved.url == url }?.resolved
            ?: return@withContext null
        val alternative = stream.lighter ?: return@withContext null
        fun slow() = playbackDelivery.needsRescue(url, stream.bitrateBps, android.os.SystemClock.elapsedRealtime())
        if (!slow() || isUrlNearExpiry(alternative.url, System.currentTimeMillis())) return@withContext null
        if (preflightRangeCheck(alternative, true) && slow()) alternative.url else null
    }
    private class StreamLookup {
        val result = CompletableDeferred<ResolvedAudioStream?>()
        val playbackRequested = CompletableDeferred<Unit>()
    }
    private val inFlight = ConcurrentHashMap<StreamKey, StreamLookup>()
    private val prefetchGate = Semaphore(permits = 2)
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // Warm YouTube visitorData and NewPipe JS player asynchronously at startup so first track start is instant
        prefetchScope.launch { innerTubeClient.prewarmVisitorData() }
        prefetchScope.launch { youtubeService.prewarmPlayerJs() }
    }

    private val expireParamRegex = Regex("""[?&]expire=(\d+)""")

    private fun isUrlNearExpiry(url: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val expireSec = expireParamRegex.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?: return false
        return (expireSec * 1000L - nowMs) < 5 * 60_000L
    }

    fun invalidateStream(videoId: String) {
        streamCache.keys.filter { it.videoId == videoId }.forEach { streamCache.remove(it) }
    }

    fun matchedRecording(item: MediaItem, quality: String): MediaItem? =
        streamCache[item.streamKey(quality)]?.resolved?.matchedRecording

    fun getCachedSource(item: MediaItem, quality: String = "High"): String? =
        streamCache[item.streamKey(quality)]?.resolved?.source

    /**
     * Warms [streamCache] and the underlying googlevideo HTTP/2 connection in the background
     * so upcoming / skipped / top visible tracks start almost instantaneously.
     */
    fun prefetchAudioUrl(item: MediaItem, quality: String = "High") {
        if (limitedBandwidth()) return
        val clean = TrackMetadata.sanitizeItem(item)
        val cacheKey = clean.streamKey(quality)
        val existing = streamCache[cacheKey]
        val now = System.currentTimeMillis()
        if (existing != null &&
            (now - existing.cachedAtMs) < 25 * 60_000L &&
            !isUrlNearExpiry(existing.resolved.url, now)
        ) {
            return
        }
        if (inFlight.containsKey(cacheKey)) return

        prefetchScope.launch {
            prefetchGate.withPermit {
                if (limitedBandwidth()) return@withPermit
                runCatching {
                    getAudioUrl(
                        videoId = item.id,
                        quality = quality,
                        forceRefresh = false,
                        title = clean.title,
                        artist = clean.artist,
                        durationMs = clean.duration
                    )
                }
            }
        }
    }

    // Scrolling cancels queued work. A tap can take over a cancelled lookup.
    suspend fun warmVisibleTracks(items: List<MediaItem>, quality: String) = coroutineScope {
        items.distinctBy { it.id }.take(5).forEach { item ->
            launch(Dispatchers.IO) {
                prefetchGate.withPermit {
                    if (limitedBandwidth()) return@withPermit
                    val clean = TrackMetadata.sanitizeItem(item)
                    getAudioUrl(clean.id, quality, title = clean.title, artist = clean.artist,
                        durationMs = clean.duration)
                }
            }
        }
    }

    fun prefetchBatch(items: List<MediaItem>, quality: String = "High", maxCount: Int = 2) {
        if (items.isEmpty() || maxCount <= 0) return
        items.asSequence()
            .filter { TrackMetadata.isValidVideoId(it.id) }
            .distinctBy { it.id }
            .take(maxCount)
            .forEach { item -> prefetchAudioUrl(item, quality) }
    }

    suspend fun getAudioUrl(
        videoId: String,
        quality: String = "High",
        forceRefresh: Boolean = false,
        title: String? = null,
        artist: String? = null,
        avoidSources: Set<String> = emptySet(),
        verifyFullRange: Boolean = true,
        durationMs: Long? = null,
        foreground: Boolean = false,
        retryRecording: MediaItem? = null
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        val cacheKey = streamKey(videoId, quality, title, artist, durationMs)
        val now = System.currentTimeMillis()
        if (!forceRefresh && avoidSources.isEmpty()) {
            val cached = streamCache[cacheKey]
            if (cached != null &&
                (!verifyFullRange || cached.verifiedFullRange) &&
                (now - cached.cachedAtMs) < 25 * 60_000L &&
                !isUrlNearExpiry(cached.resolved.url, now)
            ) {
                return@withContext cached.resolved
            }
        } else {
            invalidateStream(videoId)
        }

        // Atomically join a prefetch. If its owner is cancelled by a skip,
        // a still-active playback request must be able to take over.
        val lookup = StreamLookup()
        if (foreground) lookup.playbackRequested.complete(Unit)
        val deferred = lookup.result
        // Playback, staging and prefetch all request validated streams. Share the probe.
        val registeredOwner = !forceRefresh && avoidSources.isEmpty() && verifyFullRange
        if (registeredOwner) {
            while (true) {
                val running = inFlight.putIfAbsent(cacheKey, lookup) ?: break
                try {
                    if (foreground) running.playbackRequested.complete(Unit)
                    return@withContext running.result.await()
                } catch (cancelled: CancellationException) {
                    currentCoroutineContext().ensureActive()
                }
            }
        }

        try {
            val resolved = resolveWithTiers(
                videoId = videoId,
                quality = quality,
                forceRefresh = forceRefresh,
                title = title,
                artist = artist,
                durationMs = durationMs,
                avoidSources = avoidSources,
                retryRecording = retryRecording?.takeIf { forceRefresh && foreground },
                verifyFullRange = verifyFullRange,
                playbackRequested = lookup.playbackRequested
            )
            if (resolved != null) {
                // Scrolling through a long import must not retain every signed URL.
                if (streamCache.size >= 160) {
                    streamCache.entries.sortedBy { it.value.cachedAtMs }.take(32).forEach {
                        streamCache.remove(it.key, it.value)
                    }
                }
                streamCache[cacheKey] = CachedStream(
                    resolved = resolved,
                    cachedAtMs = System.currentTimeMillis(),
                    verifiedFullRange = verifyFullRange || forceRefresh
                )
            }
            if (registeredOwner) deferred.complete(resolved)
            resolved
        } catch (cancelled: CancellationException) {
            if (registeredOwner) {
                inFlight.remove(cacheKey, lookup)
                deferred.cancel(cancelled)
            }
            throw cancelled
        } catch (t: Throwable) {
            if (registeredOwner) deferred.complete(null)
            null
        } finally {
            if (registeredOwner) inFlight.remove(cacheKey, lookup)
        }
    }

    private suspend fun resolveWithTiers(
        videoId: String,
        quality: String,
        forceRefresh: Boolean,
        title: String?,
        artist: String?,
        durationMs: Long?,
        avoidSources: Set<String>,
        retryRecording: MediaItem?,
        verifyFullRange: Boolean,
        playbackRequested: CompletableDeferred<Unit>
    ): ResolvedAudioStream? {
        fun matchesRequestedTrack(stream: ResolvedAudioStream) = !TrackMetadata.recordingConflicts(
            title.orEmpty(), artist.orEmpty(), stream.videoTitle.orEmpty(), stream.channel.orEmpty()
        )

        suspend fun resolveRecording(recording: MediaItem, failed: Set<String>) =
            resolveDirectForVideoId(recording.id, quality, forceRefresh, failed, verifyFullRange, playbackRequested)
                ?.takeIf {
                    TrackMetadata.durationMatches(recording.duration, it.durationMs) &&
                        TrackMetadata.matchesCatalogStream(recording, it.videoTitle.orEmpty(), it.channel.orEmpty())
                }
                ?.copy(matchedRecording = recording)

        // A failed import already has a catalog match. Retry that recording
        // directly and keep its failed sources scoped to that recording.
        if (retryRecording != null) {
            resolveRecording(retryRecording, avoidSources)?.let { return it }
        }
        val direct = if (TrackMetadata.isValidVideoId(videoId)) {
            resolveDirectForVideoId(videoId, quality, forceRefresh,
                if (retryRecording == null) avoidSources else emptySet(), verifyFullRange, playbackRequested)
        } else null
        val compatible = direct?.takeIf { TrackMetadata.durationMatches(durationMs, it.durationMs) }
        if (compatible != null && matchesRequestedTrack(compatible)) return compatible

        // Fallback for non-YouTube IDs (e.g. legacy synced `saavn_*` IDs) or unavailable/403 videos
        if (!title.isNullOrBlank()) {
            val cleanQuery = if (TrackMetadata.hasTitleAsArtist(title, artist.orEmpty())) {
                TrackMetadata.cleanTitle(title)
            } else "${TrackMetadata.cleanTitle(title)} ${TrackMetadata.cleanArtist(artist.orEmpty())}".trim()
            if (cleanQuery.isNotBlank()) {
                // Retry unavailable imports against more song results, retaining
                // the title, artist and version checks.
                val candidates = innerTubeClient.searchCatalog(cleanQuery,
                    maxPages = if (forceRefresh) 2 else 1, includeCredits = true).map { it.track }
                // The Topic channel may belong to a co-credited singer.
                if (compatible != null && TrackMetadata.confirmSharedRelease(
                        videoId, title, artist.orEmpty(), durationMs, compatible.videoTitle.orEmpty(),
                        compatible.channel.orEmpty(), candidates
                    )) return compatible

                val alternatives = candidates.filterNot { it.id == videoId || it.id == retryRecording?.id }
                val canonical = if (direct == null) {
                    TrackMetadata.replacementForUnavailable(title, artist.orEmpty(), durationMs, alternatives)
                } else {
                    TrackMetadata.matchingRecording(title, artist.orEmpty(), durationMs, alternatives)
                }
                if (canonical != null && canonical.id != retryRecording?.id) {
                    Log.d("Breeze", "Canonical fallback for $videoId -> ${canonical.id} ($cleanQuery)")
                    resolveRecording(canonical, emptySet())?.let { return it }
                    if (forceRefresh && playbackRequested.isCompleted) {
                        val backup = TrackMetadata.matchingRecording(title, artist.orEmpty(), durationMs,
                            alternatives.filterNot { it.id == canonical.id })
                        if (backup != null) resolveRecording(backup, emptySet())?.let { return it }
                    }
                }
            }
        }

        Log.e("Breeze", "All stream tiers failed for $videoId ($title)")
        return null
    }

    private suspend fun resolveDirectForVideoId(
        videoId: String,
        quality: String,
        forceRefresh: Boolean,
        avoidSources: Set<String>,
        verifyFullRange: Boolean,
        playbackRequested: CompletableDeferred<Unit>
    ): ResolvedAudioStream? = coroutineScope {
        // Give the preferred extractor a head start. On slow requests start
        // one alternative early, releasing the remaining clients on failure.
        val sources = buildList {
            addAll(listOf("newpipe", "visionos", "android", "ios"))
            if (playbackRequested.isCompleted && forceRefresh) add("android_vr")
        }.filterNot { it in avoidSources }
        if (sources.isEmpty()) return@coroutineScope null
        val winner = CompletableDeferred<ResolvedAudioStream?>()
        val primaryDone = CompletableDeferred<Unit>()
        val remaining = AtomicInteger(sources.size)
        val jobs = sources.map { source ->
            prefetchScope.launch {
                try {
                    if (source != "newpipe" && "newpipe" in sources &&
                        !(forceRefresh && playbackRequested.isCompleted)) {
                        // A tap promotes an already running prefetch without restarting it.
                        val fast = playbackFallbackDelay(source, limitedBandwidth())
                        val background = if (source == "visionos") 900L else 2100L
                        withTimeoutOrNull(fast) { primaryDone.await() }
                        if (!primaryDone.isCompleted && !playbackRequested.isCompleted) {
                            withTimeoutOrNull(background - fast) {
                                kotlinx.coroutines.selects.select<Unit> {
                                    primaryDone.onAwait { }
                                    playbackRequested.onAwait { }
                                }
                            }
                        }
                    }
                    if (winner.isCompleted) return@launch
                    val candidates = if (source == "newpipe") {
                        youtubeService.extractAudioCandidates(videoId)
                    } else {
                        innerTubeClient.fetchDirectPlayerAudioStreams(videoId, source, forceRefresh)
                    }
                    currentCoroutineContext().ensureActive()
                    val candidate = if (source == "newpipe" && !verifyFullRange && !forceRefresh) {
                        selectByQuality(candidates, quality).firstOrNull()
                    } else pickFirstVerifiedCandidate(candidates, quality)
                    if (candidate != null) {
                        winner.complete(ResolvedAudioStream(candidate.url, candidate.source,
                            candidate.videoTitle, candidate.channel, bitrateBps = candidate.bitsPerSecond,
                            durationMs = candidate.durationMs,
                            lighter = if (quality == "Low") null else lighterStream(candidate, candidates)))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Another provider may still have a playable stream.
                } finally {
                    if (source == "newpipe") primaryDone.complete(Unit)
                    if (remaining.decrementAndGet() == 0) winner.complete(null)
                }
            }
        }
        try {
            withTimeoutOrNull(6000L) { winner.await() }?.also {
                Log.d("Breeze", "Resolved $videoId [$quality] via ${it.source}")
            }
        } finally {
            jobs.forEach { it.cancel() }
        }
    }

    private suspend fun pickFirstVerifiedCandidate(
        candidates: List<AudioCandidate>,
        quality: String,
        verifyPastOneMb: Boolean = true,
        maxChecks: Int = 2
    ): AudioCandidate? = coroutineScope {
        val ranked = selectByQuality(candidates, quality)
        if (ranked.isEmpty()) return@coroutineScope null
        // Verify top candidates concurrently using bounded Range checks (rejects 1MB PO-token caps too)
        val top = ranked.take(maxChecks)
        val checks = top.map { candidate ->
            async(Dispatchers.IO) { preflightRangeCheck(candidate, verifyPastOneMb) }
        }
        // Allow the preferred quality a brief grace period once a backup passes.
        try {
            val pending = checks.indices.toMutableList()
            while (pending.isNotEmpty()) {
                val index = kotlinx.coroutines.selects.select<Int> {
                    for (i in pending) checks[i].onAwait { i }
                }
                pending.remove(index)
                if (!checks[index].await()) continue
                val preferred = withTimeoutOrNull(180L) {
                    pending.firstOrNull { it < index && checks[it].await() }
                }
                return@coroutineScope top[preferred ?: index]
            }
            null
        } finally {
            checks.forEach { it.cancel() }
        }
    }

    private fun selectByQuality(candidates: List<AudioCandidate>, quality: String): List<AudioCandidate> {
        if (candidates.size <= 1) return candidates
        return when (quality) {
            "Low" -> candidates.sortedWith(
                compareBy<AudioCandidate> { it.bitrate }
                    .thenByDescending { it.mimeType.contains("mp4a", ignoreCase = true) }
            )
            "Medium" -> candidates.sortedWith(
                compareBy<AudioCandidate> { kotlin.math.abs(it.bitrate - 128_000) }
                    .thenByDescending { it.mimeType.contains("mp4a", ignoreCase = true) }
            )
            else -> candidates.sortedWith(
                compareByDescending<AudioCandidate> { it.mimeType.contains("mp4a", ignoreCase = true) }
                    .thenByDescending { it.bitrate }
            )
        }
    }

    // A 512-byte request at exactly 1 MiB can succeed even for a stream that stops
    // before the second minute. Check a real playback range, closing after the first
    // network read. Only probe twice when the first response supplies the file size.
    private suspend fun preflightRangeCheck(candidate: AudioCandidate, verifyPastOneMb: Boolean): Boolean {
        val url = candidate.url
        val ua = YouTubeStreamHeaders.userAgentForUrl(url)
        val length = candidate.contentLength.takeIf { it > 0L }
            ?: Uri.parse(url).getQueryParameter("clen")?.toLongOrNull() ?: 0L

        suspend fun probe(start: Long, size: Long): Long? {
            val request = Request.Builder().url(url)
                .header("User-Agent", ua)
                .header("Range", "bytes=$start-" + (start + size - 1))
                .header("Accept-Encoding", "identity")
                .build()
            fun validate(response: okhttp3.Response): Long? {
                val total = when (response.code) {
                    206 -> {
                        val range = response.header("Content-Range") ?: return null
                        if (!range.startsWith("bytes $start-", ignoreCase = true)) return null
                        range.substringAfter('/').toLongOrNull() ?: return null
                    }
                    200 -> response.header("Content-Length")?.toLongOrNull() ?: return null
                    else -> return null
                }
                return if (total <= start || response.body?.source()?.request(1) != true) null else total
            }
            // Cancel the spare probe as soon as the preferred format passes.
            return kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
                val call = preflightClient.newCall(request)
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(object : okhttp3.Callback {
                    override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                        continuation.resumeWith(Result.success(null))
                    }

                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                        val result = runCatching { response.use { validate(it) } }.getOrNull()
                        continuation.resumeWith(Result.success(result))
                    }
                })
            }
        }

        return try {
            val total = if (length > 0L) length else probe(0L, 512L) ?: return false
            if (verifyPastOneMb && total > 2 * AUDIO_CHUNK_BYTES) {
                probe(total - AUDIO_CHUNK_BYTES, AUDIO_CHUNK_BYTES) == total
            } else length <= 0L || probe(0L, minOf(total, 512L)) != null
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Searches catalog songs and applies single-track filtering (no Top 100 / jukeboxes / hour-long compilations).
     */
    internal suspend fun popularArtistSongs(artist: String) =
        innerTubeClient.searchCatalog("$artist top songs")

    internal suspend fun languageShelf(language: MusicLanguage, key: String) =
        LanguageFeed.fetch(innerTubeClient, language, key)

    suspend fun searchFavoriteArtists(query: String): List<YtmArtistItem> =
        innerTubeClient.searchYtmArtists(query).distinctBy { it.name.lowercase() }.take(12)

    suspend fun search(query: String, maxDurationSec: Long = 480L): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val queryLower = query.lowercase()
            val allowRequestedMarkers = TrackMetadata.feedAndUpNextJunkMarkers.any {
                queryLower.contains(it)
            }

            val ytmSongs = innerTubeClient.searchYtmSongs(query)
                .filter {
                    TrackMetadata.isSingleMusicTrack(
                        item = it,
                        maxDurationSec = maxDurationSec,
                        allowRequestedQueryMarkers = allowRequestedMarkers
                    )
                }
            if (ytmSongs.isNotEmpty()) {
                return@withContext ytmSongs
            }

            val newPipeResults = youtubeService.search(query)
                .map { TrackMetadata.sanitizeItem(it) }
                .filter {
                    TrackMetadata.isSingleMusicTrack(
                        item = it,
                        maxDurationSec = maxDurationSec,
                        allowRequestedQueryMarkers = allowRequestedMarkers
                    )
                }
            if (newPipeResults.isNotEmpty()) {
                return@withContext newPipeResults
            }

            innerTubeClient.search(query)
                .filter {
                    TrackMetadata.isSingleMusicTrack(
                        item = it,
                        maxDurationSec = maxDurationSec,
                        allowRequestedQueryMarkers = allowRequestedMarkers
                    )
                }
        }

    /**
     * Full YouTube Music-grade user search returning tracks, verified Artists, and Popular Playlists.
     */
    suspend fun searchUserCatalogRich(query: String, limit: Int = 60): SearchCatalogResult =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext SearchCatalogResult()
            val queryLower = trimmed.lowercase()
            val allowRequestedMarkers = TrackMetadata.feedAndUpNextJunkMarkers.any {
                queryLower.contains(it)
            }

            val (generalRich, ytmSongs, searchedArtists, searchedPlaylists) = coroutineScope {
                val generalDef = async {
                    runCatching { innerTubeClient.searchYtmGeneralRich(trimmed) }.getOrDefault(SearchCatalogResult())
                }
                val songsDef = async {
                    runCatching { innerTubeClient.searchYtmSongs(trimmed, maxPages = 2) }.getOrDefault(emptyList())
                }
                val artistsDef = async {
                    runCatching { innerTubeClient.searchYtmArtists(trimmed) }.getOrDefault(emptyList())
                }
                val playlistsDef = async {
                    runCatching { innerTubeClient.searchYtmPlaylists(trimmed) }.getOrDefault(emptyList())
                }
                SearchFanOut(
                    generalRich = generalDef.await(),
                    songs = songsDef.await(),
                    artists = artistsDef.await(),
                    playlists = playlistsDef.await()
                )
            }

            // Only the Songs catalog may supply playable rows, including the hero.
            // Mixed search cards and related results can point to a different video edit.
            val tracks = ytmSongs.filter { item ->
                TrackMetadata.isSearchMusicTrack(
                    item, maxDurationSec = 900L, allowRequestedQueryMarkers = allowRequestedMarkers
                )
            }.take(limit)

            val mergedArtists = LinkedHashMap<String, YtmArtistItem>()
            (generalRich.artists + searchedArtists).forEach { artist ->
                if (!mergedArtists.containsKey(artist.id)) {
                    mergedArtists[artist.id] = artist
                }
            }

            val mergedPlaylists = LinkedHashMap<String, YtmPlaylistItem>()
            (generalRich.playlists + searchedPlaylists).forEach { pl ->
                if (!mergedPlaylists.containsKey(pl.id)) {
                    mergedPlaylists[pl.id] = pl
                }
            }

            SearchCatalogResult(
                tracks = tracks,
                artists = mergedArtists.values.take(12).toList(),
                playlists = mergedPlaylists.values.take(14).toList()
            )
        }

    private data class SearchFanOut(
        val generalRich: SearchCatalogResult,
        val songs: List<MediaItem>,
        val artists: List<YtmArtistItem>,
        val playlists: List<YtmPlaylistItem>
    )

    suspend fun searchUserCatalog(query: String, limit: Int = 60): List<MediaItem> =
        searchUserCatalogRich(query, limit).tracks

    suspend fun getArtistProfile(artistId: String?, artistName: String): ArtistProfileResult =
        withContext(Dispatchers.IO) {
            innerTubeClient.fetchYtmArtistProfile(artistId = artistId, artistName = artistName)
        }

    suspend fun artistReleases(page: ReleasePage, artist: String) =
        innerTubeClient.artistReleases(page, artist)

    suspend fun artistMixes(name: String) = innerTubeClient.searchYtmPlaylists(name)

    suspend fun artistSongs(artist: ArtistProfileResult): List<MediaItem> {
        val tracks = artist.songsId?.let { innerTubeClient.fetchYtmPlaylist(it, artistCatalog = true)?.tracks }.orEmpty()
        if (tracks.isNotEmpty()) return tracks
        return innerTubeClient.searchYtmSongs(artist.artist.name, maxPages = 2)
            .filter { ArtistDirectory.credited(it, artist.artist.name) }
    }

    suspend fun getRemotePlaylist(playlistId: String): InnerTubeClient.YtmPlaylistResult? =
        withContext(Dispatchers.IO) {
            innerTubeClient.fetchYtmPlaylist(playlistId)
        }

    suspend fun getRelatedTracks(videoId: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (!TrackMetadata.isValidVideoId(videoId)) return@withContext emptyList()
        innerTubeClient.fetchYtmRelatedTracks(videoId)
    }

    suspend fun getYtmHomeShelves(): Map<String, List<MediaItem>> = withContext(Dispatchers.IO) {
        innerTubeClient.fetchYtmHomeShelves()
    }

    /**
     * Fetches Up Next Radio ("RDAMVM<videoId>") and resolves a canonical song ID if needed
     * when fewer than 6 radio items come back.
     */
    suspend fun getUpNextRadio(
        videoId: String,
        title: String? = null,
        artist: String? = null
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        if (!TrackMetadata.isValidVideoId(videoId)) return@withContext emptyList()

        val primary = innerTubeClient.fetchYtmNextPanel(videoId)
            .filter { TrackMetadata.isSingleMusicTrack(it, maxDurationSec = 660L) }
        if (primary.size >= 6) return@withContext primary

        if (!title.isNullOrBlank()) {
            val cleanQuery = "${TrackMetadata.cleanTitle(title)} ${TrackMetadata.cleanArtist(artist.orEmpty())}".trim()
            if (cleanQuery.isNotBlank()) {
                val canonical = innerTubeClient.searchYtmSongs(cleanQuery).firstOrNull { song ->
                    TrackMetadata.isValidVideoId(song.id) &&
                        song.id != videoId &&
                        (song.duration ?: 0L) > 30_000L
                }
                if (canonical != null) {
                    val canonicalRadio = innerTubeClient.fetchYtmNextPanel(canonical.id)
                        .filter { TrackMetadata.isSingleMusicTrack(it, maxDurationSec = 660L) }
                    if (canonicalRadio.size > primary.size) {
                        return@withContext canonicalRadio
                    }
                }
            }
        }

        primary
    }
}
