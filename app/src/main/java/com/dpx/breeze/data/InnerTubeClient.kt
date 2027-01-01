package com.dpx.breeze.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AudioCandidate(
    val url: String,
    val bitrate: Int = 0,
    val mimeType: String = "audio/mp4",
    val source: String = "innertube",
    val contentLength: Long = 0L,
    val videoTitle: String? = null,
    val channel: String? = null,
    val durationMs: Long? = null
)

private data class YtmConfig(
    val apiKey: String,
    val apiVersion: String,
    val clientName: String,
    val clientId: String,
    val clientVersion: String,
    val visitorData: String,
    val hl: String,
    val gl: String
)

@Singleton
class InnerTubeClient @Inject constructor(
    private val client: OkHttpClient
) {
    @Volatile
    private var cachedVisitorData: String? = null

    @Volatile
    private var visitorFetchedAtMs: Long = 0L

    @Volatile
    private var cachedYtmConfig: YtmConfig? = null

    @Volatile
    private var ytmConfigFetchedAtMs: Long = 0L

    private val directPlayerClient = client.newBuilder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(4500, TimeUnit.MILLISECONDS)
        .build()

    private val durationRegex = Regex("""(\d{1,2}:)?\d{1,2}:\d{1,2}""")
    private val thumbResizeRegex = Regex("""=w\d+-h\d+.*""")

    private val visitorLock = Any()
    private val ytmConfigLock = Any()

    suspend fun prewarmVisitorData(): Unit = withContext(Dispatchers.IO) {
        coroutineScope {
            // Seed visitorData and keep www.youtube.com HTTP/2 TLS socket warm in OkHttp's pool
            launch { fetchVisitorData(forceRefresh = false) }
            launch { ensureYtmConfig() }
            launch {
                runCatching {
                    val req = Request.Builder()
                        .url("https://www.youtube.com/generate_204")
                        .build()
                    directPlayerClient.newCall(req).execute().close()
                }
            }
        }
    }

    fun invalidateVisitorData() {
        cachedVisitorData = null
        visitorFetchedAtMs = 0L
    }

    private fun fetchVisitorData(forceRefresh: Boolean): String? {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedVisitorData != null && (now - visitorFetchedAtMs) < 2 * 3600_000L) {
            return cachedVisitorData
        }
        synchronized(visitorLock) {
            val recheckNow = System.currentTimeMillis()
            // Concurrent fallback clients share a refresh, even on forced retries.
            if (cachedVisitorData != null &&
                (recheckNow - visitorFetchedAtMs) < (if (forceRefresh) 2_000L else 2 * 3600_000L)) {
                return cachedVisitorData
            }
            return try {
                val vdFromEndpoint = fetchVisitorDataViaEndpoint()
                if (!vdFromEndpoint.isNullOrBlank()) {
                    cachedVisitorData = vdFromEndpoint
                    visitorFetchedAtMs = System.currentTimeMillis()
                    return vdFromEndpoint
                }
                val req = Request.Builder()
                    .url("https://www.youtube.com/sw.js_data")
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36"
                    )
                    .build()
                directPlayerClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return cachedVisitorData
                    var body = resp.body?.string() ?: return cachedVisitorData
                    if (!body.contains(")]}'")) return cachedVisitorData
                    body = body.replaceFirst(")]}'", "")
                    val root = JSONArray(body)
                    val vd = root.getJSONArray(0)
                        .getJSONArray(2)
                        .getJSONArray(0)
                        .getJSONArray(0)
                        .getString(13)
                    if (vd.isNotBlank()) {
                        cachedVisitorData = vd
                        visitorFetchedAtMs = System.currentTimeMillis()
                    }
                    vd
                }
            } catch (_: Exception) {
                cachedVisitorData
            }
        }
    }

    private fun fetchVisitorDataViaEndpoint(): String? = try {
        val clientObj = JSONObject().apply {
            put("clientName", "VISIONOS")
            put("clientVersion", "1.04")
            put("clientScreen", "WATCH")
            put("platform", "MOBILE")
            put("deviceMake", "Apple")
            put("deviceModel", "RealityDevice17,1")
            put("osName", "visionOS")
            put("osVersion", "26.6.0.23O770")
            put("hl", "en")
            put("gl", "US")
            put("utcOffsetMinutes", 0)
        }
        val payload = JSONObject().put("context", JSONObject().put("client", clientObj)).toString()
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")
            .header("Origin", "https://www.youtube.com")
            .header("X-YouTube-Client-Name", "101")
            .header("X-YouTube-Client-Version", "1.04")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"
            )
            .build()
        directPlayerClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            JSONObject(body)
                .optJSONObject("responseContext")
                ?.optString("visitorData")
                ?.takeIf { it.isNotBlank() }
        }
    } catch (_: Exception) {
        null
    }

    private fun ensureYtmConfig(): YtmConfig {
        val now = System.currentTimeMillis()
        cachedYtmConfig?.let {
            if ((now - ytmConfigFetchedAtMs) < 4 * 3600_000L) return it
        }
        synchronized(ytmConfigLock) {
            val freshNow = System.currentTimeMillis()
            cachedYtmConfig?.let {
                if ((freshNow - ytmConfigFetchedAtMs) < 4 * 3600_000L) return it
            }
            val parsed = try {
                val req = Request.Builder()
                    .url("https://music.youtube.com/")
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_4) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                    )
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                client.newCall(req).execute().use { resp ->
                    val html = resp.body?.string().orEmpty()
                    fun extract(pattern: String): String =
                        Regex(pattern).find(html)?.groupValues?.getOrNull(1).orEmpty()

                    YtmConfig(
                        apiKey = extract(""""INNERTUBE_API_KEY":"(.*?)""""),
                        apiVersion = extract(""""INNERTUBE_API_VERSION":"(.*?)"""").ifBlank { "v1" },
                        clientName = extract(""""INNERTUBE_CLIENT_NAME":"(.*?)"""").ifBlank { "WEB_REMIX" },
                        clientId = extract(""""INNERTUBE_CONTEXT_CLIENT_NAME":\s*(-?\d+)""").ifBlank { "67" },
                        clientVersion = extract(""""INNERTUBE_CLIENT_VERSION":"(.*?)"""").ifBlank { "1.20241202.01.00" },
                        visitorData = extract(""""VISITOR_DATA":"(.*?)""""),
                        hl = extract(""""HL":"(.*?)"""").ifBlank { "en" },
                        gl = extract(""""GL":"(.*?)"""").ifBlank { "US" }
                    )
                }
            } catch (_: Exception) {
                YtmConfig(
                    apiKey = "",
                    apiVersion = "v1",
                    clientName = "WEB_REMIX",
                    clientId = "67",
                    clientVersion = "1.20241202.01.00",
                    visitorData = "",
                    hl = "en",
                    gl = "US"
                )
            }
            cachedYtmConfig = parsed
            ytmConfigFetchedAtMs = now
            return parsed
        }
    }

    private fun postYtm(
        endpoint: String,
        extraBody: JSONObject,
        clientNameOverride: String? = null,
        clientVersionOverride: String? = null
    ): JSONObject? {
        val request = ytmRequest(endpoint, extraBody, clientNameOverride, clientVersionOverride)
        return try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 401 || resp.code == 403) cachedYtmConfig = null
                    return null
                }
                JSONObject(resp.body?.string() ?: return null)
            }
        } catch (_: Exception) { null }
    }

    private fun ytmRequest(
        endpoint: String,
        extraBody: JSONObject,
        clientNameOverride: String? = null,
        clientVersionOverride: String? = null
    ): Request {
        val cfg = ensureYtmConfig()
        val url = buildString {
            append("https://music.youtube.com/youtubei/")
            append(cfg.apiVersion)
            append("/")
            append(endpoint)
            append("?alt=json")
            if (cfg.apiKey.isNotBlank()) {
                append("&key=")
                append(cfg.apiKey)
            }
        }

        val activeClientName = clientNameOverride ?: cfg.clientName
        val activeClientVersion = clientVersionOverride ?: cfg.clientVersion
        val contextClient = JSONObject().apply {
            put("clientName", activeClientName)
            put("clientVersion", activeClientVersion)
            put("gl", cfg.gl)
            put("hl", cfg.hl)
            put(
                "musicAppInfo",
                JSONObject().apply {
                    put("musicActivityMasterSwitch", "MUSIC_ACTIVITY_MASTER_SWITCH_INDETERMINATE")
                    put("musicLocationMasterSwitch", "MUSIC_LOCATION_MASTER_SWITCH_INDETERMINATE")
                    put("pwaInstallabilityStatus", "PWA_INSTALLABILITY_STATUS_UNKNOWN")
                }
            )
        }
        val body = JSONObject(extraBody.toString()).apply {
            put(
                "context",
                JSONObject().apply {
                    put("capabilities", JSONObject())
                    put("client", contextClient)
                    put("user", JSONObject().put("enableSafetyMode", false))
                }
            )
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .header(
                "User-Agent",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_4) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Origin", "https://music.youtube.com")
            .header("x-origin", "https://music.youtube.com")
            .header("X-YouTube-Client-Name", if (activeClientName == "ANDROID_MUSIC") "21" else cfg.clientId)
            .header("X-YouTube-Client-Version", activeClientVersion)
            .header("Content-Type", "application/json")
        if (cfg.visitorData.isNotBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", cfg.visitorData)
        }

        return reqBuilder.build()
    }

    private suspend fun lyricsRequest(
        endpoint: String, extraBody: JSONObject,
        clientNameOverride: String? = null, clientVersionOverride: String? = null
    ): JSONObject? {
        val request = ytmRequest(endpoint, extraBody, clientNameOverride, clientVersionOverride)
        val body = client.lyricsBody(request) ?: return null
        return runCatching { JSONObject(body) }.getOrNull()
    }

    suspend fun fetchYtmLyrics(videoId: String): Pair<String?, String?>? = withContext(Dispatchers.IO) {
        if (!TrackMetadata.isValidVideoId(videoId)) return@withContext null
        val nextJson = lyricsRequest(
            endpoint = "next",
            extraBody = JSONObject().put("videoId", videoId)
        ) ?: return@withContext null

        val tabs = mutableListOf<JSONObject>()
        collectObjectsByKey(nextJson, "tabRenderer", tabs)
        // The lyrics tab can move or disappear. Never read the Related tab as lyrics.
        val browseId = tabs.asSequence().mapNotNull { findFirstString(it, "browseId") }
            .firstOrNull { it.startsWith("MPLY") }
            ?: tabs.firstOrNull { it.optString("title").equals("Lyrics", true) }
                ?.let { findFirstString(it, "browseId") }
            ?: return@withContext null

        val timedJson = lyricsRequest(
            endpoint = "browse",
            extraBody = JSONObject().put("browseId", browseId),
            clientNameOverride = "ANDROID_MUSIC",
            clientVersionOverride = "6.42.52"
        )
        if (timedJson != null) {
            val lyricsDataList = mutableListOf<JSONObject>()
            collectObjectsByKey(timedJson, "lyricsData", lyricsDataList)
            val dataObj = lyricsDataList.firstOrNull()
            val timedArr = dataObj?.optJSONArray("timedLyricsData")
            if (timedArr != null && timedArr.length() > 0) {
                val syncedLines = mutableListOf<String>()
                val plainLines = mutableListOf<String>()
                var allZero = true
                for (i in 0 until timedArr.length()) {
                    val cue = timedArr.optJSONObject(i) ?: continue
                    val line = cue.optString("lyricLine").trim()
                    val cueRange = cue.optJSONObject("cueRange")
                    val startMs = cueRange?.optLong("startTimeMilliseconds", 0L) ?: 0L
                    val endMs = cueRange?.optLong("endTimeMilliseconds", 0L) ?: 0L
                    val nextStartMs = timedArr.optJSONObject(i + 1)
                        ?.optJSONObject("cueRange")
                        ?.optLong("startTimeMilliseconds", 0L) ?: 0L
                    if (startMs > 0L) allZero = false
                    plainLines.add(line)
                    val m = (startMs / 60_000L).toString().padStart(2, '0')
                    val s = ((startMs % 60_000L) / 1000L).toString().padStart(2, '0')
                    val cs = ((startMs % 1000L) / 10L).toString().padStart(2, '0')
                    syncedLines.add("[$m:$s.$cs]$line")
                    if (endMs > startMs + 300L && (nextStartMs == 0L || nextStartMs - endMs > 850L)) {
                        val em = (endMs / 60_000L).toString().padStart(2, '0')
                        val es = ((endMs % 60_000L) / 1000L).toString().padStart(2, '0')
                        val ecs = ((endMs % 1000L) / 10L).toString().padStart(2, '0')
                        syncedLines.add("[$em:$es.$ecs]")
                    }
                }
                if (!allZero && syncedLines.isNotEmpty()) {
                    return@withContext syncedLines.joinToString("\n") to null
                }
                if (plainLines.isNotEmpty()) {
                    return@withContext null to plainLines.joinToString("\n")
                }
            }
        }

        val plainJson = lyricsRequest(
            endpoint = "browse",
            extraBody = JSONObject().put("browseId", browseId)
        ) ?: return@withContext null
        val descObjs = mutableListOf<JSONObject>()
        collectObjectsByKey(plainJson, "description", descObjs)
        val plain = descObjs.firstOrNull()
            ?.optJSONArray("runs")
            ?.let { runs ->
                buildString {
                    for (i in 0 until runs.length()) {
                        append(runs.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }.trim()
            }
        if (!plain.isNullOrBlank()) null to plain else null
    }

    /**
     * Performs a YouTube Music SONGS search (`params = "Eg-KAQwIARAAGAAgACgAMABqChAEEAMQCRAFEAo%3D"`),
     * optionally fetching continuation pages to surface 30+ official tracks.
     */
    suspend fun searchYtmSongs(
        query: String,
        maxPages: Int = 1,
        preserveVersions: Boolean = false
    ): List<MediaItem> = searchCatalog(query, maxPages, preserveVersions).map { it.track }

    internal data class CatalogSong(val track: MediaItem, val plays: Long, val album: String)

    internal suspend fun searchCatalog(
        query: String,
        maxPages: Int = 1,
        preserveVersions: Boolean = true,
        includeCredits: Boolean = false
    ): List<CatalogSong> = withContext(Dispatchers.IO) {
        val initialJson = postYtm(
            endpoint = "search",
            extraBody = JSONObject().apply {
                put("query", query)
                put("params", "Eg-KAQwIARAAGAAgACgAMABqChAEEAMQCRAFEAo%3D")
            }
        ) ?: return@withContext emptyList()

        val seen = HashSet<String>()
        val results = mutableListOf<CatalogSong>()

        fun collectPage(root: JSONObject) {
            val renderers = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "musicResponsiveListItemRenderer", renderers)
            for (renderer in renderers) {
                // Some search continuations include video rows even with the Songs filter.
                val type = findFirstString(renderer, "musicVideoType")
                if (!type.isNullOrBlank() && type != "MUSIC_VIDEO_TYPE_ATV") continue
                val parsed = parseYtmSongRenderer(renderer, allowMissingDuration = maxPages > 1, preserveVersions = preserveVersions) ?: continue
                if (seen.add(parsed.id)) {
                    val columns = renderer.optJSONArray("flexColumns")
                    fun runs(index: Int) = columns?.optJSONObject(index)
                        ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.optJSONObject("text")?.optJSONArray("runs")
                    val details = runs(1)
                    val album = (0 until (details?.length() ?: 0)).firstNotNullOfOrNull { index ->
                        details?.optJSONObject(index)?.takeIf {
                            findFirstString(it, "pageType") == "MUSIC_PAGE_TYPE_ALBUM"
                        }?.optString("text")
                    }.orEmpty()
                    val count = runs(2)?.optJSONObject(0)?.optString("text")
                    // Keep all linked performers for playback checks only.
                    val credits = if (includeCredits && details != null) {
                        (0 until details.length()).mapNotNull { index ->
                            val run = details.optJSONObject(index) ?: return@mapNotNull null
                            val kind = findFirstString(run, "pageType")
                            if (kind == "MUSIC_PAGE_TYPE_ARTIST" || kind == "MUSIC_PAGE_TYPE_USER_CHANNEL")
                                run.optString("text").trim().takeIf { it.isNotEmpty() }
                            else null
                        }.distinct()
                    } else emptyList()
                    val track = if (credits.size > 1) parsed.copy(artist = credits.joinToString(", ")) else parsed
                    results.add(CatalogSong(track, LanguageFeed.playCount(count), album))
                }
            }
        }

        collectPage(initialJson)

        var continuation = if (maxPages > 1) extractNextContinuation(initialJson) else null
        var page = 1
        while (!continuation.isNullOrBlank() && page < maxPages) {
            page++
            val contJson = postYtm(
                endpoint = "search",
                extraBody = JSONObject().put("continuation", continuation)
            ) ?: break
            val prevCount = results.size
            collectPage(contJson)
            val nextCont = extractNextContinuation(contJson)
            if (results.size == prevCount || nextCont == continuation) break
            continuation = nextCont
        }

        results
    }

    /**
     * Performs a YouTube Music VIDEOS search (`params = "Eg-KAQwIABAWgAAgACgAMABqChAEEAMQCRAFEAo%3D"`),
     * capturing official music videos, lyric uploads, live/acoustic performances, and regional tracks
     * not classified under the strict Songs tab.
     */
    suspend fun searchYtmVideos(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val json = postYtm(
            endpoint = "search",
            extraBody = JSONObject().apply {
                put("query", query)
                put("params", "Eg-KAQwIABAWgAAgACgAMABqChAEEAMQCRAFEAo%3D")
            }
        ) ?: return@withContext emptyList()

        val renderers = mutableListOf<JSONObject>()
        collectObjectsByKey(json, "musicResponsiveListItemRenderer", renderers)

        val seen = HashSet<String>()
        val results = mutableListOf<MediaItem>()
        for (renderer in renderers) {
            val parsed = parseYtmSongRenderer(renderer, allowMissingDuration = true) ?: continue
            if (seen.add(parsed.id)) {
                results.add(parsed)
            }
        }
        results
    }

    /**
     * Performs an unfiltered YouTube Music search (matching YT Music's main search feed),
     * extracting the Top Result card (`musicCardShelfRenderer`) plus Songs and Videos shelf rows.
     */
    suspend fun searchYtmGeneral(query: String): List<MediaItem> =
        searchYtmGeneralRich(query).tracks

    /**
     * Performs an unfiltered YouTube Music search (matching YT Music's main search feed),
     * extracting Artists, Playlists, Top Result cards, and Songs/Videos in one pass.
     */
    suspend fun searchYtmGeneralRich(query: String): SearchCatalogResult = withContext(Dispatchers.IO) {
        val json = postYtm(
            endpoint = "search",
            extraBody = JSONObject().put("query", query)
        ) ?: return@withContext SearchCatalogResult()

        val seenTrackIds = HashSet<String>()
        val seenArtistIds = HashSet<String>()
        val seenPlaylistIds = HashSet<String>()
        val tracks = mutableListOf<MediaItem>()
        val artists = mutableListOf<YtmArtistItem>()
        val playlists = mutableListOf<YtmPlaylistItem>()

        val cards = mutableListOf<JSONObject>()
        collectObjectsByKey(json, "musicCardShelfRenderer", cards)
        for (card in cards) {
            parseYtmCardArtist(card)?.let { topArtist ->
                if (seenArtistIds.add(topArtist.id)) {
                    artists.add(topArtist)
                }
            }
            parseYtmCardPlaylist(card)?.let { topPlaylist ->
                if (seenPlaylistIds.add(topPlaylist.id)) {
                    playlists.add(topPlaylist)
                }
            }
            parseYtmCardShelfRenderer(card)?.let { topTrack ->
                if (seenTrackIds.add(topTrack.id)) {
                    tracks.add(topTrack)
                }
            }
        }

        val renderers = mutableListOf<JSONObject>()
        collectObjectsByKey(json, "musicResponsiveListItemRenderer", renderers)
        for (renderer in renderers) {
            val artist = parseYtmArtistRenderer(renderer)
            if (artist != null) {
                if (seenArtistIds.add(artist.id)) {
                    artists.add(artist)
                }
            } else {
                val pl = parseYtmPlaylistSearchRenderer(renderer)
                if (pl != null) {
                    if (seenPlaylistIds.add(pl.id)) {
                        playlists.add(pl)
                    }
                } else {
                    val track = parseYtmSongRenderer(renderer, allowMissingDuration = true)
                    if (track != null && seenTrackIds.add(track.id)) {
                        tracks.add(track)
                    }
                }
            }
        }

        SearchCatalogResult(
            tracks = tracks,
            artists = artists,
            playlists = playlists
        )
    }

    /**
     * Searches YouTube Music Artists (`params = "Eg-KAQwIABAAGAAgASgAMABqChAEEAMQCRAFEAo%3D"`).
     */
    suspend fun searchYtmArtists(query: String): List<YtmArtistItem> = withContext(Dispatchers.IO) {
        val json = postYtm(
            endpoint = "search",
            extraBody = JSONObject().apply {
                put("query", query)
                put("params", "Eg-KAQwIABAAGAAgASgAMABqChAEEAMQCRAFEAo%3D")
            }
        ) ?: return@withContext emptyList()

        val seen = HashSet<String>()
        val out = mutableListOf<YtmArtistItem>()
        val renderers = mutableListOf<JSONObject>()
        collectObjectsByKey(json, "musicResponsiveListItemRenderer", renderers)
        for (renderer in renderers) {
            val parsed = parseYtmArtistRenderer(renderer, strictFromArtistTab = true) ?: continue
            if (seen.add(parsed.id)) {
                out.add(parsed)
            }
        }
        out
    }

    /**
     * Searches YouTube Music Playlists (featured + community playlists) for popular artist mixes & collections.
     */
    suspend fun searchYtmPlaylists(query: String): List<YtmPlaylistItem> = withContext(Dispatchers.IO) {
        val seen = HashSet<String>()
        val out = mutableListOf<YtmPlaylistItem>()

        fun collectFrom(json: JSONObject?) {
            if (json == null) return
            val renderers = mutableListOf<JSONObject>()
            collectObjectsByKey(json, "musicResponsiveListItemRenderer", renderers)
            for (renderer in renderers) {
                val parsed = parseYtmPlaylistSearchRenderer(renderer, strictFromPlaylistTab = true) ?: continue
                if (seen.add(parsed.id)) {
                    out.add(parsed)
                }
            }
        }

        val featuredJson = postYtm(
            endpoint = "search",
            extraBody = JSONObject().apply {
                put("query", query)
                put("params", "Eg-KAQwIABAAGAAgACgBMABqChAEEAMQCRAFEAo%3D")
            }
        )
        collectFrom(featuredJson)

        if (out.size < 8) {
            val communityJson = postYtm(
                endpoint = "search",
                extraBody = JSONObject().apply {
                    put("query", query)
                    put("params", "Eg-KAQwIABAAGAAgADgBMABqChAEEAMQCRAFEAo%3D")
                }
            )
            collectFrom(communityJson)
        }
        out
    }

    /**
     * Fetches full Artist profile details, hero portrait, top tracks, and popular playlists.
     */
    suspend fun fetchYtmArtistProfile(artistId: String?, artistName: String): ArtistProfileResult =
        withContext(Dispatchers.IO) {
            val match = if (artistId?.startsWith("UC") == true) null else
                searchYtmArtists(artistName).firstOrNull { ArtistDirectory.key(it.name) == ArtistDirectory.key(artistName) }
            val id = match?.id ?: artistId?.takeIf { it.startsWith("UC") }
            val artist = match ?: YtmArtistItem(id.orEmpty(), artistName)
            val root = id?.let { postYtm("browse", JSONObject().put("browseId", it)) }
                ?: return@withContext ArtistProfileResult(artist)
            val headers = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "musicImmersiveHeaderRenderer", headers)
            collectObjectsByKey(root, "musicVisualHeaderRenderer", headers)
            val header = headers.firstOrNull()
            val photo = header?.let { findBestThumbnail(it) }
                ?.let { thumbResizeRegex.replace(it, "=w544-h544-c-l90-rj") }
            val audience = extractRunsText(header?.optJSONObject("monthlyListenerCount")?.optJSONArray("runs"))
            val shelves = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "musicShelfRenderer", shelves)
            val songs = shelves.firstOrNull()
            val rows = mutableListOf<JSONObject>()
            if (songs != null) collectObjectsByKey(songs, "musicResponsiveListItemRenderer", rows)
            val songsId = (findFirstString(songs?.optJSONObject("bottomEndpoint"), "browseId")
                ?: findFirstString(songs?.optJSONObject("title"), "browseId"))
                ?.takeIf { it.startsWith("VL") || it.startsWith("OLAK") || it.startsWith("PL") }

            val carousels = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "musicCarouselShelfRenderer", carousels)
            var albums = ReleasePage()
            var singles = ReleasePage()
            val mixes = mutableListOf<YtmPlaylistItem>()
            for (carousel in carousels) {
                val heading = carousel.optJSONObject("header")?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                    ?.optJSONObject("title")?.optJSONArray("runs")
                val endpoint = heading?.optJSONObject(0)?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
                val items = releaseItems(carousel, artistName)
                val releases = items.filter { it.id.startsWith("MPRE") }
                mixes.addAll(items.filterNot { it.id.startsWith("MPRE") })
                if (releases.isEmpty()) continue
                val page = ReleasePage(releases, endpoint?.optString("browseId"), endpoint?.optString("params"))
                if (extractRunsText(heading).contains("single", true) ||
                    releases.first().author.contains("single", true)) singles = page else albums = page
            }
            ArtistProfileResult(
                artist.copy(thumbnailUrl = photo ?: artist.thumbnailUrl, subtitle = audience.ifBlank { artist.subtitle }),
                rows.mapNotNull { parseYtmPlaylistTrackRenderer(it) }.distinctBy { it.id },
                ArtistDirectory.mixes(artistName, mixes), albums, singles, songsId
            )
        }

    private fun releaseItems(root: JSONObject, artist: String): List<YtmPlaylistItem> {
        val rows = mutableListOf<JSONObject>()
        collectObjectsByKey(root, "musicTwoRowItemRenderer", rows)
        return rows.mapNotNull { parseYtmTwoRowPlaylistRenderer(it, artist) }.distinctBy { it.id }
    }

    suspend fun artistReleases(page: ReleasePage, artist: String): ReleasePage? = withContext(Dispatchers.IO) {
        val body = JSONObject()
        if (page.continuation != null) body.put("continuation", page.continuation)
        else body.put("browseId", page.browseId).put("params", page.params)
        val root = postYtm("browse", body) ?: return@withContext null
        val items = releaseItems(root, artist)
        if (items.isEmpty()) return@withContext null
        ReleasePage((page.items + items).distinctBy { it.id },
            continuation = extractNextContinuation(root)?.takeUnless { it == page.continuation })
    }

    /**
     * Fetches Up Next Radio ("RDAMVM<videoId>") with `params = "wAEB"` weighting for diverse mixes.
     */
    suspend fun fetchYtmNextPanel(videoId: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (!TrackMetadata.isValidVideoId(videoId)) return@withContext emptyList()
        val json = postYtm(
            endpoint = "next",
            extraBody = JSONObject().apply {
                put("videoId", videoId)
                put("playlistId", "RDAMVM$videoId")
                put("params", "wAEB")
                put("isAudioOnly", true)
            }
        ) ?: postYtm(
            endpoint = "next",
            extraBody = JSONObject().apply {
                put("videoId", videoId)
                put("playlistId", "RDAMVM$videoId")
                put("isAudioOnly", true)
            }
        ) ?: return@withContext emptyList()

        val results = extractPlaylistPanelTracks(json, excludeVideoId = videoId)
        if (results.isNotEmpty()) return@withContext results

        // Retry cleanly without `params` if `wAEB` returned empty on this track
        val fallbackJson = postYtm(
            endpoint = "next",
            extraBody = JSONObject().apply {
                put("videoId", videoId)
                put("playlistId", "RDAMVM$videoId")
                put("isAudioOnly", true)
            }
        ) ?: return@withContext emptyList()
        extractPlaylistPanelTracks(fallbackJson, excludeVideoId = videoId)
    }

    /**
     * Fetches YouTube Music's "Related" tab ("You might also like" / similar tracks & artists)
     * from the `next` response's Related browse endpoint.
     */
    suspend fun fetchYtmRelatedTracks(videoId: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (!TrackMetadata.isValidVideoId(videoId)) return@withContext emptyList()
        val nextJson = postYtm(
            endpoint = "next",
            extraBody = JSONObject().apply {
                put("videoId", videoId)
                put("playlistId", "RDAMVM$videoId")
                put("isAudioOnly", true)
            }
        ) ?: return@withContext emptyList()

        val tabs = mutableListOf<JSONObject>()
        collectObjectsByKey(nextJson, "tabRenderer", tabs)
        val relatedTab = tabs.firstOrNull { tab ->
            tab.optString("title").equals("Related", ignoreCase = true)
        } ?: tabs.getOrNull(2)
        val browseId = relatedTab?.let { findFirstString(it, "browseId") }
            ?.takeIf { it.isNotBlank() }
            ?: return@withContext emptyList()

        val browseJson = postYtm(
            endpoint = "browse",
            extraBody = JSONObject().put("browseId", browseId)
        ) ?: return@withContext emptyList()

        extractMixedYtmSongsFromNode(browseJson, excludeVideoId = videoId)
    }

    /**
     * Fetches localized YouTube Music Home shelves (`FEmusic_home`) directly via InnerTube `browse`,
     * yielding authentic Quick Picks, Trending, New Releases, and mood tracks when available.
     */
    suspend fun fetchYtmHomeShelves(): Map<String, List<MediaItem>> = withContext(Dispatchers.IO) {
        val browseJson = postYtm(
            endpoint = "browse",
            extraBody = JSONObject().put("browseId", "FEmusic_home")
        ) ?: return@withContext emptyMap()

        val shelves = mutableListOf<JSONObject>()
        collectObjectsByKey(browseJson, "musicCarouselShelfRenderer", shelves)
        if (shelves.isEmpty()) return@withContext emptyMap()

        val mapped = LinkedHashMap<String, MutableList<MediaItem>>()
        for (shelf in shelves) {
            val headerTitle = shelf.optJSONObject("header")
                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                ?.optJSONObject("title")
                ?.optJSONArray("runs")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
                .orEmpty()
            val tracks = extractMixedYtmSongsFromNode(shelf, excludeVideoId = null)
            if (tracks.isEmpty()) continue
            val lower = headerTitle.lowercase()
            val targetKey = when {
                "quick pick" in lower -> "quick_picks"
                "trending" in lower || "chart" in lower -> "trending_hits"
                "new release" in lower || "fresh" in lower || "latest" in lower -> "new_releases"
                "listen again" in lower -> "ytm_listen_again"
                "recommended" in lower || "for you" in lower || "mixed" in lower -> "for_you"
                "mood" in lower || "chill" in lower -> "chill"
                else -> "ytm_home_extra"
            }
            val bucket = mapped.getOrPut(targetKey) { mutableListOf() }
            val existing = bucket.mapTo(HashSet()) { it.id }
            for (t in tracks) {
                if (existing.add(t.id)) bucket.add(t)
            }
        }
        mapped
    }

    private fun extractPlaylistPanelTracks(json: JSONObject, excludeVideoId: String): List<MediaItem> {
        val tabs = json.optJSONObject("contents")
            ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
            ?.optJSONObject("tabbedRenderer")
            ?.optJSONObject("watchNextTabbedResultsRenderer")
            ?.optJSONArray("tabs") ?: return emptyList()

        if (tabs.length() == 0) return emptyList()
        val contents = tabs.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicQueueRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("playlistPanelRenderer")
            ?.optJSONArray("contents") ?: return emptyList()

        val seen = HashSet<String>().apply { add(excludeVideoId) }
        val results = mutableListOf<MediaItem>()
        for (i in 0 until contents.length()) {
            val entry = contents.optJSONObject(i) ?: continue
            val renderer = entry.optJSONObject("playlistPanelVideoRenderer")
                ?: entry.optJSONObject("playlistPanelVideoWrapperRenderer")
                    ?.optJSONObject("primaryRenderer")
                    ?.optJSONObject("playlistPanelVideoRenderer")
                ?: continue
            val parsed = parsePlaylistPanelVideo(renderer) ?: continue
            if (seen.add(parsed.id)) {
                results.add(parsed)
            }
        }
        return results
    }

    private fun extractMixedYtmSongsFromNode(
        root: JSONObject,
        excludeVideoId: String?
    ): List<MediaItem> {
        val seen = HashSet<String>().apply {
            if (!excludeVideoId.isNullOrBlank()) add(excludeVideoId)
        }
        val out = mutableListOf<MediaItem>()

        val twoRows = mutableListOf<JSONObject>()
        collectObjectsByKey(root, "musicTwoRowItemRenderer", twoRows)
        for (row in twoRows) {
            val parsed = parseYtmTwoRowItemRenderer(row) ?: continue
            if (seen.add(parsed.id) && TrackMetadata.isSingleMusicTrack(parsed, maxDurationSec = 600L)) {
                out.add(parsed)
            }
        }

        val listRows = mutableListOf<JSONObject>()
        collectObjectsByKey(root, "musicResponsiveListItemRenderer", listRows)
        for (row in listRows) {
            val parsed = parseYtmSongRenderer(row) ?: parseYtmPlaylistTrackRenderer(row) ?: continue
            if (seen.add(parsed.id) && TrackMetadata.isSingleMusicTrack(parsed, maxDurationSec = 600L)) {
                out.add(parsed)
            }
        }
        return out
    }

    private fun parseYtmTwoRowItemRenderer(renderer: JSONObject): MediaItem? {
        val watchEp = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?: return null
        val videoId = watchEp.optString("videoId")
            .takeIf { TrackMetadata.isValidVideoId(it) }
            ?: return null

        val title = renderer.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.let { runs ->
                buildString {
                    for (i in 0 until runs.length()) {
                        append(runs.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }.trim()
            }
            .orEmpty()
        if (title.isBlank()) return null

        var artist = ""
        val subRuns = renderer.optJSONObject("subtitle")?.optJSONArray("runs")
        if (subRuns != null) {
            for (i in 0 until subRuns.length()) {
                val run = subRuns.optJSONObject(i) ?: continue
                val text = run.optString("text").trim()
                if (text.isBlank() || text == "•" || text == "&" || text == ",") continue
                val lower = text.lowercase()
                if (lower == "song" || lower == "video" || lower.endsWith("plays") || lower.endsWith("views")) continue
                val pageType = findFirstString(run, "pageType")
                if (artist.isBlank() && (pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL")) {
                    artist = text
                    break
                }
                if (artist.isBlank()) {
                    artist = text
                }
            }
        }

        var artUrl = renderer.optJSONObject("thumbnailRenderer")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?.let { arr ->
                if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null
            }
            ?.takeIf { it.isNotBlank() }
            ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        if (artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }

        return TrackMetadata.sanitizeItem(
            MediaItem(
                id = videoId,
                title = title,
                artist = artist.ifBlank { "Unknown Artist" },
                artUri = artUrl,
                duration = null
            )
        )
    }

    private fun parseYtmCardArtist(card: JSONObject): YtmArtistItem? {
        val browseEp = card.optJSONObject("onTap")?.optJSONObject("browseEndpoint")
            ?: card.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)
                ?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            ?: return null
        val pageType = findFirstString(browseEp, "pageType")
        if (pageType != "MUSIC_PAGE_TYPE_ARTIST" && pageType != "MUSIC_PAGE_TYPE_USER_CHANNEL") {
            return null
        }
        val browseId = browseEp.optString("browseId").trim().takeIf { it.isNotBlank() } ?: return null
        val name = extractRunsText(card.optJSONObject("title")?.optJSONArray("runs"))
        if (name.isBlank()) return null

        val subText = extractRunsText(card.optJSONObject("subtitle")?.optJSONArray("runs"))
            .ifBlank { "Artist" }

        var artUrl = findBestThumbnail(card)
        if (artUrl != null && artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }
        return YtmArtistItem(
            id = browseId,
            name = TrackMetadata.cleanArtist(name).ifBlank { name },
            subtitle = subText,
            thumbnailUrl = artUrl
        )
    }

    private fun parseYtmCardPlaylist(card: JSONObject): YtmPlaylistItem? {
        val browseEp = card.optJSONObject("onTap")?.optJSONObject("browseEndpoint")
            ?: card.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)
                ?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            ?: return null
        val pageType = findFirstString(browseEp, "pageType")
        val browseId = browseEp.optString("browseId").trim()
        val looksLikePlaylist = pageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
            browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RDCLAK")
        if (!looksLikePlaylist || browseId.isBlank()) return null

        val title = extractRunsText(card.optJSONObject("title")?.optJSONArray("runs"))
        if (title.isBlank()) return null
        val sub = extractRunsText(card.optJSONObject("subtitle")?.optJSONArray("runs"))
            .ifBlank { "Playlist" }

        var artUrl = findBestThumbnail(card)
        if (artUrl != null && artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }
        return YtmPlaylistItem(
            id = browseId,
            title = title,
            author = sub,
            thumbnailUrl = artUrl
        )
    }

    private fun parseYtmArtistRenderer(
        renderer: JSONObject,
        strictFromArtistTab: Boolean = false
    ): YtmArtistItem? {
        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val col0Runs = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
        val col1Runs = if (flexColumns.length() > 1) {
            flexColumns.optJSONObject(1)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")
        } else null

        val navEp = renderer.optJSONObject("navigationEndpoint")
            ?: col0Runs?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
        val browseEp = navEp?.optJSONObject("browseEndpoint") ?: return null
        val browseId = browseEp.optString("browseId").trim()
        if (browseId.isBlank()) return null

        val pageType = findFirstString(browseEp, "pageType")
        val firstSubToken = col1Runs?.optJSONObject(0)?.optString("text")?.trim()?.lowercase()
        val isArtistRow = pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
            (strictFromArtistTab && browseId.startsWith("UC")) ||
            firstSubToken == "artist"
        if (!isArtistRow) return null

        val name = extractRunsText(col0Runs)
        if (name.isBlank()) return null

        val subText = extractRunsText(col1Runs).ifBlank { "Artist" }
        var artUrl = findBestThumbnail(renderer)
        if (artUrl != null && artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }
        return YtmArtistItem(
            id = browseId,
            name = TrackMetadata.cleanArtist(name).ifBlank { name },
            subtitle = subText,
            thumbnailUrl = artUrl
        )
    }

    private fun parseYtmPlaylistSearchRenderer(
        renderer: JSONObject,
        strictFromPlaylistTab: Boolean = false
    ): YtmPlaylistItem? {
        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val col0Runs = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
        val col1Runs = if (flexColumns.length() > 1) {
            flexColumns.optJSONObject(1)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")
        } else null

        val navEp = renderer.optJSONObject("navigationEndpoint")
            ?: col0Runs?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
        val browseEp = navEp?.optJSONObject("browseEndpoint") ?: return null
        val browseId = browseEp.optString("browseId").trim()
        if (browseId.isBlank()) return null

        val pageType = findFirstString(browseEp, "pageType")
        val firstSubToken = col1Runs?.optJSONObject(0)?.optString("text")?.trim()?.lowercase()
        val isPlaylist = pageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
            firstSubToken == "playlist" ||
            browseId.startsWith("VL") ||
            browseId.startsWith("RDCLAK") ||
            (strictFromPlaylistTab && (browseId.startsWith("PL") || browseId.startsWith("OLAK")))
        if (!isPlaylist) return null

        val title = extractRunsText(col0Runs)
        if (title.isBlank()) return null

        var author = ""
        var countText: String? = null
        if (col1Runs != null) {
            val parts = mutableListOf<String>()
            for (i in 0 until col1Runs.length()) {
                val t = col1Runs.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                if (t.isBlank() || t == "•") continue
                val low = t.lowercase()
                if (low == "playlist") continue
                if (low.contains("song") || low.contains("track")) {
                    countText = t
                } else {
                    parts.add(t)
                }
            }
            author = parts.joinToString(" ").trim()
        }

        var artUrl = findBestThumbnail(renderer)
        if (artUrl != null && artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }
        return YtmPlaylistItem(
            id = browseId,
            title = title,
            author = author.ifBlank { "Playlist" },
            trackCountText = countText,
            thumbnailUrl = artUrl
        )
    }

    private fun parseYtmTwoRowPlaylistRenderer(
        renderer: JSONObject,
        fallbackAuthor: String
    ): YtmPlaylistItem? {
        val browseEp = renderer.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            ?: return null
        val browseId = browseEp.optString("browseId").trim()
        val pageType = findFirstString(browseEp, "pageType")
        val isPlaylistOrMix = pageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
            browseId.startsWith("VL") || browseId.startsWith("PL") ||
            browseId.startsWith("RDCLAK") || browseId.startsWith("MPREb_") || browseId.startsWith("OLAK")
        if (!isPlaylistOrMix || browseId.isBlank()) return null

        val title = extractRunsText(renderer.optJSONObject("title")?.optJSONArray("runs"))
        if (title.isBlank()) return null
        val sub = extractRunsText(renderer.optJSONObject("subtitle")?.optJSONArray("runs"))
            .ifBlank { fallbackAuthor }

        var artUrl = renderer.optJSONObject("thumbnailRenderer")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?.let { arr -> if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null }
        if (artUrl != null && artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }
        return YtmPlaylistItem(
            id = browseId,
            title = title,
            author = sub,
            thumbnailUrl = artUrl
        )
    }

    private fun extractRunsText(runs: JSONArray?): String {
        if (runs == null) return ""
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }.trim()
    }

    private fun parseYtmCardShelfRenderer(card: JSONObject): MediaItem? {
        val tapWatch = card.optJSONObject("onTap")?.optJSONObject("watchEndpoint")
        val titleRuns = card.optJSONObject("title")?.optJSONArray("runs")
        val titleRun0 = titleRuns?.optJSONObject(0)
        val titleWatch = titleRun0?.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
        val overlayWatch = card.optJSONObject("thumbnailOverlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")

        val titlePageType = findFirstString(titleRun0, "pageType")
        if (titlePageType == "MUSIC_PAGE_TYPE_ALBUM" ||
            titlePageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
            titlePageType == "MUSIC_PAGE_TYPE_ARTIST" ||
            titlePageType == "MUSIC_PAGE_TYPE_USER_CHANNEL"
        ) {
            // Card itself points to an artist/album/playlist page; its inner contents shelf holds its tracks
            if (tapWatch == null && titleWatch == null) return null
        }

        val videoId = (tapWatch?.optString("videoId")?.takeIf { TrackMetadata.isValidVideoId(it) }
            ?: titleWatch?.optString("videoId")?.takeIf { TrackMetadata.isValidVideoId(it) }
            ?: overlayWatch?.optString("videoId")?.takeIf { TrackMetadata.isValidVideoId(it) })
            ?: return null

        val title = titleRuns?.let { runs ->
            buildString {
                for (i in 0 until runs.length()) {
                    append(runs.optJSONObject(i)?.optString("text").orEmpty())
                }
            }.trim()
        }.orEmpty()
        if (title.isBlank()) return null

        var artist = ""
        var durationText: String? = null
        val subRuns = card.optJSONObject("subtitle")?.optJSONArray("runs")
        if (subRuns != null) {
            for (i in 0 until subRuns.length()) {
                val run = subRuns.optJSONObject(i) ?: continue
                val text = run.optString("text").trim()
                if (text.isBlank() || text == "•" || text == "&" || text == ",") continue
                val lower = text.lowercase()
                if (lower == "song" || lower == "video" || lower.endsWith("plays") || lower.endsWith("views")) continue
                if (lower == "album" || lower == "ep" || lower == "single" || lower == "playlist" || lower == "artist") return null
                if (durationText == null && durationRegex.matches(text)) {
                    durationText = text
                    continue
                }
                val pageType = findFirstString(run, "pageType")
                if (artist.isBlank() && (pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL")) {
                    artist = text
                } else if (artist.isBlank()) {
                    artist = text
                }
            }
        }

        var artUrl = card.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?.let { arr -> if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null }
            ?.takeIf { it.isNotBlank() }
            ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        if (artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }

        return TrackMetadata.sanitizeItem(
            MediaItem(
                id = videoId,
                title = title,
                artist = artist.ifBlank { "Unknown Artist" },
                artUri = artUrl,
                duration = parseDurationMs(durationText)
            )
        )
    }

    // Menus can contain unrelated videos. Prefer the row's own playback endpoint.
    private fun songVideoId(renderer: JSONObject): String? {
        val title = renderer.optJSONArray("flexColumns")?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)
        fun watchId(node: JSONObject?) = node?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")?.optString("videoId")?.takeIf(TrackMetadata::isValidVideoId)
        return renderer.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf(TrackMetadata::isValidVideoId)
            ?: watchId(title)
            ?: watchId(renderer)
            ?: renderer.optJSONObject("overlay")?.let { findFirstString(it, "videoId") }
                ?.takeIf(TrackMetadata::isValidVideoId)
            ?: renderer.optString("videoId").takeIf(TrackMetadata::isValidVideoId)
    }

    private fun parseYtmSongRenderer(
        renderer: JSONObject,
        allowMissingDuration: Boolean = false,
        preserveVersions: Boolean = false
    ): MediaItem? {
        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val col0Runs = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
        val col0PageType = col0Runs?.optJSONObject(0)?.let { findFirstString(it, "pageType") }
        if (col0PageType == "MUSIC_PAGE_TYPE_ALBUM" ||
            col0PageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
            col0PageType == "MUSIC_PAGE_TYPE_ARTIST" ||
            col0PageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" ||
            col0PageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"
        ) {
            return null
        }

        // Reject album/playlist/artist rows in unfiltered search by checking subtitle category token
        val col1Runs = if (flexColumns.length() > 1) {
            flexColumns.optJSONObject(1)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")
        } else null
        val firstSubToken = col1Runs?.optJSONObject(0)?.optString("text")?.trim()?.lowercase()
        if (firstSubToken == "album" || firstSubToken == "ep" || firstSubToken == "single" ||
            firstSubToken == "playlist" || firstSubToken == "artist" || firstSubToken == "podcast"
        ) {
            return null
        }

        val videoId = songVideoId(renderer) ?: return null

        val allRuns = mutableListOf<JSONObject>()
        var title = ""
        for (i in 0 until flexColumns.length()) {
            val runs = flexColumns.optJSONObject(i)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs") ?: continue
            val colText = if (i == 0) StringBuilder() else null
            for (j in 0 until runs.length()) {
                val run = runs.optJSONObject(j) ?: continue
                if (colText != null) {
                    colText.append(run.optString("text").orEmpty())
                }
                allRuns.add(run)
            }
            if (i == 0 && colText != null) {
                title = colText.toString().trim()
            }
        }
        if (title.isBlank()) return null

        var artist = ""
        var durationText: String? = null
        for (run in allRuns) {
            val text = run.optString("text").trim()
            if (text.isBlank() || text == "•" || text == "&" || text == ",") continue
            val lower = text.lowercase()
            if (lower == "song" || lower == "video" || lower.endsWith("plays") || lower.endsWith("views")) continue
            val pageType = findFirstString(run, "pageType")
            if (artist.isBlank() && (pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL")) {
                artist = text
            }
            if (durationText == null && durationRegex.matches(text)) {
                durationText = text
            }
        }

        if (durationText == null) {
            val fixedColumns = renderer.optJSONArray("fixedColumns")
            if (fixedColumns != null) {
                for (i in 0 until fixedColumns.length()) {
                    val runs = fixedColumns.optJSONObject(i)
                        ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                        ?.optJSONObject("text")
                        ?.optJSONArray("runs") ?: continue
                    for (j in 0 until runs.length()) {
                        val candidate = runs.optJSONObject(j)?.optString("text")?.trim().orEmpty()
                        if (durationRegex.matches(candidate)) {
                            durationText = candidate
                            break
                        }
                    }
                }
            }
        }

        if (artist.isBlank() && col1Runs != null && col1Runs.length() > 0) {
            for (j in 0 until col1Runs.length()) {
                val candidate = col1Runs.optJSONObject(j)?.optString("text")?.trim().orEmpty()
                val lower = candidate.lowercase()
                if (candidate.isNotBlank() && candidate != "•" &&
                    lower != "song" && lower != "video" &&
                    !lower.endsWith("plays") && !lower.endsWith("views") &&
                    !durationRegex.matches(candidate)
                ) {
                    artist = candidate
                    break
                }
            }
        }

        val durationMs = parseDurationMs(durationText)
        if (!allowMissingDuration && (durationMs == null || durationMs <= 0L)) {
            return null
        }

        var artUrl = findBestThumbnail(renderer)
            ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        if (artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }

        val item = MediaItem(
            id = videoId,
            title = title,
            artist = artist.ifBlank { "Unknown Artist" },
            artUri = artUrl,
            duration = durationMs
        )
        return if (preserveVersions) item else TrackMetadata.sanitizeItem(item)
    }

    private fun parsePlaylistPanelVideo(renderer: JSONObject): MediaItem? {
        val vid = renderer.optString("videoId")
        if (!TrackMetadata.isValidVideoId(vid)) return null

        val title = renderer.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim()
            .orEmpty()
        if (title.isBlank()) return null

        val artistBuilder = StringBuilder()
        val longRuns = renderer.optJSONObject("longBylineText")?.optJSONArray("runs")
        if (longRuns != null) {
            for (i in 0 until longRuns.length()) {
                val t = longRuns.optJSONObject(i)?.optString("text").orEmpty()
                if (t.contains("•")) break
                artistBuilder.append(t)
            }
        }
        var artist = artistBuilder.toString().trim()
        if (artist.isBlank()) {
            artist = renderer.optJSONObject("shortBylineText")
                ?.optJSONArray("runs")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
                .orEmpty()
        }

        val durText = renderer.optJSONObject("lengthText")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
        val durMs = parseDurationMs(durText)

        var artUrl = renderer.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?.let { arr ->
                if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null
            }
            ?.takeIf { it.isNotBlank() }
            ?: "https://i.ytimg.com/vi/$vid/hq720.jpg"
        if (artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }

        return TrackMetadata.sanitizeItem(
            MediaItem(
                id = vid,
                title = title,
                artist = artist.ifBlank { "Unknown Artist" },
                artUri = artUrl,
                duration = durMs
            )
        )
    }

    private fun parseDurationMs(raw: String?): Long? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parts = text.split(':').mapNotNull { it.toLongOrNull() }
        val seconds = when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> return null
        }
        return if (seconds > 0L) seconds * 1000L else null
    }

    private fun collectObjectsByKey(node: Any?, targetKey: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val child = node.optJSONObject(targetKey)
                if (child != null) {
                    out.add(child)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectObjectsByKey(node.opt(key), targetKey, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectObjectsByKey(node.opt(i), targetKey, out)
                }
            }
        }
    }

    private fun findFirstString(node: Any?, key: String): String? {
        when (node) {
            is JSONObject -> {
                val direct = node.optString(key)
                if (direct.isNotBlank() && node.has(key) && node.opt(key) is String) {
                    return direct
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val found = findFirstString(node.opt(k), key)
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findFirstString(node.opt(i), key)
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun findBestThumbnail(renderer: JSONObject): String? {
        val thumbArr = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: return null
        if (thumbArr.length() == 0) return null
        return thumbArr.optJSONObject(thumbArr.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
    }

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "WEB")
                            put("clientVersion", "2.20241202.07.00")
                            put("hl", ensureYtmConfig().hl.ifBlank { "en" })
                            put("gl", ensureYtmConfig().gl.ifBlank { "US" })
                        }
                    )
                )
                put("query", query)
            }

            val request = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36"
                )
                .build()

            client.newCall(request).execute().use { response ->
                val responseString = response.body?.string() ?: return@withContext emptyList()
                val json = JSONObject(responseString)
                val items = mutableListOf<MediaItem>()

                val contents = json.optJSONObject("contents")
                    ?.optJSONObject("twoColumnSearchResultsRenderer")
                    ?.optJSONObject("primaryContents")
                    ?.optJSONObject("sectionListRenderer")
                    ?.optJSONArray("contents")

                if (contents != null) {
                    for (i in 0 until contents.length()) {
                        val sectionContents = contents.optJSONObject(i)
                            ?.optJSONObject("itemSectionRenderer")
                            ?.optJSONArray("contents") ?: continue
                        for (j in 0 until sectionContents.length()) {
                            val videoRenderer = sectionContents.optJSONObject(j)
                                ?.optJSONObject("videoRenderer") ?: continue
                            val videoId = videoRenderer.optString("videoId")
                            if (!TrackMetadata.isValidVideoId(videoId)) continue
                            val title = videoRenderer.optJSONObject("title")
                                ?.optJSONArray("runs")
                                ?.let { runs ->
                                    buildString {
                                        for (k in 0 until runs.length()) {
                                            append(runs.optJSONObject(k)?.optString("text").orEmpty())
                                        }
                                    }.trim()
                                }
                                ?.takeIf { it.isNotBlank() } ?: "Unknown"
                            val author = videoRenderer.optJSONObject("ownerText")
                                ?.optJSONArray("runs")
                                ?.optJSONObject(0)
                                ?.optString("text") ?: "YouTube"
                            val durText = videoRenderer.optJSONObject("lengthText")?.optString("simpleText")
                            val durMs = parseDurationMs(durText)
                            val thumbnail = videoRenderer.optJSONObject("thumbnail")
                                ?.optJSONArray("thumbnails")
                                ?.let { it.optJSONObject(it.length() - 1)?.optString("url") }
                                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                            items.add(
                                TrackMetadata.sanitizeItem(
                                    MediaItem(videoId, title, author, thumbnail, durMs)
                                )
                            )
                        }
                    }
                }
                items
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    private data class DirectClientSpec(
        val sourceTag: String,
        val clientName: String,
        val clientNameIdHeader: String,
        val clientVersion: String,
        val userAgent: String?,
        val configureClient: JSONObject.() -> Unit
    )

    private val clientSpecs = mapOf(
        "android_vr" to DirectClientSpec(
            sourceTag = "android_vr",
            clientName = "ANDROID_VR",
            clientNameIdHeader = "28",
            clientVersion = "1.60.19",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3; Build/SQ3A.220605.009.A1) gzip",
            configureClient = {
                put("deviceMake", "Oculus")
                put("deviceModel", "Quest 3")
                put("osName", "Android")
                put("osVersion", "12L")
                put("androidSdkVersion", 32)
            }
        ),
        "visionos" to DirectClientSpec(
            sourceTag = "visionos",
            clientName = "VISIONOS",
            clientNameIdHeader = "101",
            clientVersion = "1.04",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15",
            configureClient = {
                put("clientScreen", "WATCH")
                put("platform", "MOBILE")
                put("deviceMake", "Apple")
                put("deviceModel", "RealityDevice17,1")
                put("osName", "visionOS")
                put("osVersion", "26.6.0.23O770")
            }
        ),
        "ios" to DirectClientSpec(
            sourceTag = "ios",
            clientName = "IOS",
            clientNameIdHeader = "5",
            clientVersion = "20.02.2",
            userAgent = "com.google.ios.youtube/20.02.2 (iPhone16,2; U; CPU iOS 18_2_0 like Mac OS X;)",
            configureClient = {
                put("deviceMake", "Apple")
                put("deviceModel", "iPhone16,2")
                put("osName", "iPhone")
                put("osVersion", "18.2.0.22C152")
            }
        ),
        "android" to DirectClientSpec(
            sourceTag = "android",
            clientName = "ANDROID",
            clientNameIdHeader = "3",
            clientVersion = "21.26.364",
            userAgent = "com.google.android.youtube/21.26.364 (Linux; U; Android 14) gzip",
            configureClient = {
                put("osName", "Android")
                put("osVersion", "14")
                put("androidSdkVersion", 34)
            }
        )
    )

    suspend fun fetchVisionOsAudioStreams(
        videoId: String,
        forceRefresh: Boolean = false
    ): List<AudioCandidate> = fetchDirectPlayerAudioStreams(videoId, "visionos", forceRefresh)

    suspend fun fetchDirectPlayerAudioStreams(
        videoId: String,
        specKey: String,
        forceRefresh: Boolean = false
    ): List<AudioCandidate> = withContext(Dispatchers.IO) {
        val spec = clientSpecs[specKey] ?: return@withContext emptyList()
        if (!TrackMetadata.isValidVideoId(videoId)) return@withContext emptyList()

        try {
            // Use pre-warmed visitorData immediately; fetch once synchronously if still unseeded
            val vd = if (!forceRefresh && specKey == "android_vr") {
                cachedVisitorData
            } else {
                fetchVisitorData(forceRefresh = forceRefresh)
            }
            val clientObj = JSONObject().apply {
                put("clientName", spec.clientName)
                put("clientVersion", spec.clientVersion)
                put("hl", "en")
                put("gl", "US")
                put("timeZone", "UTC")
                put("utcOffsetMinutes", 0)
                if (vd != null) put("visitorData", vd)
                spec.configureClient(this)
            }
            val cpn = if (specKey == "visionos") randomAlphaNum(16) else null
            val payload = JSONObject().apply {
                put("context", JSONObject().put("client", clientObj))
                put("videoId", videoId)
                if (cpn != null) put("cpn", cpn)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }

            val endpointUrl = if (specKey == "visionos") {
                val tParam = randomAlphaNum(12)
                "https://www.youtube.com/youtubei/v1/player?t=$tParam&id=$videoId&prettyPrint=false"
            } else {
                "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
            }

            val reqBuilder = Request.Builder()
                .url(endpointUrl)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .header("X-YouTube-Client-Name", spec.clientNameIdHeader)
                .header("X-YouTube-Client-Version", spec.clientVersion)
                .header("Origin", "https://www.youtube.com")
                .header("Content-Type", "application/json")
            if (spec.userAgent != null) {
                reqBuilder.header("User-Agent", spec.userAgent)
            }
            if (vd != null) reqBuilder.header("X-Goog-Visitor-Id", vd)

            directPlayerClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val json = JSONObject(response.body?.string() ?: return@withContext emptyList())
                val status = json.optJSONObject("playabilityStatus")?.optString("status") ?: ""
                if (status != "OK") {
                    if (vd == null && !forceRefresh) {
                        // Seed visitorData once when server asks cleanly on retry path
                        fetchVisitorData(forceRefresh = true)
                    } else if (status == "LOGIN_REQUIRED" && vd == cachedVisitorData) {
                        // An unavailable track does not invalidate the session for every lookup.
                        invalidateVisitorData()
                    }
                    return@withContext emptyList()
                }

                val details = json.optJSONObject("videoDetails")
                val responseId = details?.optString("videoId")
                if (!responseId.isNullOrBlank() && responseId != videoId) return@withContext emptyList()
                val streamingData = json.optJSONObject("streamingData") ?: return@withContext emptyList()
                val results = mutableListOf<AudioCandidate>()

                fun collectFormats(arr: JSONArray?, audioOnlyRequired: Boolean) {
                    if (arr == null) return
                    for (i in 0 until arr.length()) {
                        val f = arr.optJSONObject(i) ?: continue
                        val url = f.optString("url")
                        val mime = f.optString("mimeType")
                        val accept = url.isNotBlank() && (!audioOnlyRequired || mime.startsWith("audio/"))
                        if (accept) {
                            results.add(
                                AudioCandidate(
                                    url = url,
                                    bitrate = f.optInt("bitrate", 0),
                                    mimeType = mime.ifBlank { "audio/mp4" },
                                    source = spec.sourceTag,
                                    videoTitle = details?.optString("title"),
                                    channel = details?.optString("author"),
                                    durationMs = f.optLong("approxDurationMs").takeIf { it > 0L }
                                        ?: details?.optLong("lengthSeconds")?.takeIf { it > 0L }?.times(1000L),
                                    contentLength = f.optString("contentLength").toLongOrNull() ?: 0L
                                )
                            )
                        }
                    }
                }

                collectFormats(streamingData.optJSONArray("adaptiveFormats"), audioOnlyRequired = true)
                if (results.isEmpty()) {
                    collectFormats(streamingData.optJSONArray("formats"), audioOnlyRequired = false)
                }

                // Prefer mp4a/AAC first for universal hardware decoder speed + compatibility
                results.sortedWith(
                    compareByDescending<AudioCandidate> { it.mimeType.contains("mp4a", ignoreCase = true) }
                        .thenByDescending { it.bitrate }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    data class YtmPlaylistResult(
        val title: String,
        val thumbnailUrl: String?,
        val expectedCount: Int,
        val tracks: List<MediaItem>,
        val audioIds: Set<String> = emptySet()
    )

    /**
     * Fetches a YouTube Music playlist (with continuation pagination) via InnerTube `browse`.
     */
    private fun extractNextContinuation(root: JSONObject): String? {
        val nextNodes = mutableListOf<JSONObject>()
        collectObjectsByKey(root, "nextContinuationData", nextNodes)
        for (n in nextNodes) {
            val tok = n.optString("continuation")
            if (tok.isNotBlank()) return tok
        }
        val cmdNodes = mutableListOf<JSONObject>()
        collectObjectsByKey(root, "continuationCommand", cmdNodes)
        for (c in cmdNodes) {
            val tok = c.optString("token")
            if (tok.isNotBlank()) return tok
        }
        return null
    }

    suspend fun fetchYtmPlaylist(
        rawPlaylistId: String,
        maxPages: Int = 26,
        artistCatalog: Boolean = false,
        onProgress: (fetched: Int, total: Int) -> Unit = { _, _ -> }
    ): YtmPlaylistResult? = withContext(Dispatchers.IO) {
        val cleanId = rawPlaylistId.removePrefix("VL").trim()
        if (cleanId.isBlank()) return@withContext null
        val browseId = if (cleanId.startsWith("PL") || cleanId.startsWith("OL") || cleanId.startsWith("RD")) {
            "VL$cleanId"
        } else {
            rawPlaylistId
        }

        val initial = postYtm("browse", JSONObject().put("browseId", browseId))
            ?: postYtm("browse", JSONObject().put("browseId", cleanId))
            ?: return@withContext null

        val headerRenderers = mutableListOf<JSONObject>()
        collectObjectsByKey(initial, "musicResponsiveHeaderRenderer", headerRenderers)
        collectObjectsByKey(initial, "musicDetailHeaderRenderer", headerRenderers)
        val header = headerRenderers.firstOrNull()

        val title = header?.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.let { runs ->
                buildString {
                    for (i in 0 until runs.length()) {
                        append(runs.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }.trim()
            }
            ?.takeIf { it.isNotBlank() }
            ?: "Imported Playlist"

        var thumbUrl = header?.let { findBestThumbnail(it) }
        if (thumbUrl != null && thumbUrl.contains("=w")) {
            thumbUrl = thumbResizeRegex.replace(thumbUrl, "=w544-h544-c-l90-rj")
        }

        val isAlbum = browseId.startsWith("MPRE")
        val albumArtist = if (isAlbum) {
            extractRunsText(header?.optJSONObject("straplineTextOne")?.optJSONArray("runs"))
        } else ""
        val songs = mutableListOf<MediaItem>()
        val seenIds = HashSet<String>()
        val audioIds = HashSet<String>()

        fun extractItemsFromNode(root: JSONObject) {
            val renderers = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "musicResponsiveListItemRenderer", renderers)
            for (renderer in renderers) {
                val track = parseYtmPlaylistTrackRenderer(renderer) ?: continue
                // An album can put a single credit in the header instead of repeating it
                // on every song. Artist top songs may list several credited performers.
                val parsed = if (isAlbum || artistCatalog) {
                    val runs = renderer.optJSONArray("flexColumns")?.optJSONObject(1)
                        ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.optJSONObject("text")?.optJSONArray("runs")
                    val credits = extractRunsText(runs).takeIf {
                        it.isNotBlank() && !durationRegex.matches(it) && !it.endsWith(" plays")
                    } ?: albumArtist.ifBlank { track.artist }
                    track.copy(artist = TrackMetadata.cleanArtist(credits),
                        artUri = if (isAlbum && findBestThumbnail(renderer) == null) thumbUrl ?: track.artUri else track.artUri)
                } else track
                if (seenIds.add(parsed.id)) {
                    songs.add(parsed)
                    val type = findFirstString(renderer, "musicVideoType")
                    if (type == "MUSIC_VIDEO_TYPE_ATV" ||
                        (type.isNullOrBlank() && parsed.artUri?.contains("googleusercontent.com/") == true)
                    ) audioIds.add(parsed.id)
                }
            }
        }

        extractItemsFromNode(initial)
        onProgress(songs.size, songs.size)

        var continuation = extractNextContinuation(initial)
        var page = 0
        while (!continuation.isNullOrBlank() && page + 1 < maxPages) {
            page++
            val contJson = postYtm("browse", JSONObject().put("continuation", continuation)) ?: break
            val prevCount = songs.size
            extractItemsFromNode(contJson)
            onProgress(songs.size, songs.size)
            val nextCont = extractNextContinuation(contJson)
            if (songs.size == prevCount && nextCont == continuation) break
            continuation = nextCont
        }

        YtmPlaylistResult(
            title = title,
            thumbnailUrl = thumbUrl ?: songs.firstOrNull()?.artUri,
            expectedCount = songs.size,
            tracks = songs,
            audioIds = audioIds
        )
    }

    private fun parseYtmPlaylistTrackRenderer(renderer: JSONObject): MediaItem? {
        val videoId = songVideoId(renderer) ?: return null

        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val allRuns = mutableListOf<JSONObject>()
        var title = ""
        for (i in 0 until flexColumns.length()) {
            val runs = flexColumns.optJSONObject(i)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs") ?: continue
            for (j in 0 until runs.length()) {
                val run = runs.optJSONObject(j) ?: continue
                if (i == 0 && title.isBlank()) {
                    title = run.optString("text").trim()
                }
                if (i > 0) allRuns.add(run)
            }
        }
        if (title.isBlank()) return null

        var artist = ""
        var durationText: String? = null
        for (run in allRuns) {
            val text = run.optString("text").trim()
            if (text.isBlank() || text == "•" || text == "&" || text == ",") continue
            val pageType = findFirstString(run, "pageType")
            if (artist.isBlank() && (pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL")) {
                artist = text
            }
            if (durationText == null && durationRegex.matches(text)) {
                durationText = text
            }
        }

        // Fixed columns often carry duration on YouTube Music playlist rows
        if (durationText == null) {
            val fixedColumns = renderer.optJSONArray("fixedColumns")
            if (fixedColumns != null) {
                for (i in 0 until fixedColumns.length()) {
                    val runs = fixedColumns.optJSONObject(i)
                        ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                        ?.optJSONObject("text")
                        ?.optJSONArray("runs") ?: continue
                    for (j in 0 until runs.length()) {
                        val candidate = runs.optJSONObject(j)?.optString("text")?.trim().orEmpty()
                        if (durationRegex.matches(candidate)) {
                            durationText = candidate
                            break
                        }
                    }
                }
            }
        }

        if (artist.isBlank() && flexColumns.length() > 1) {
            val fallbackRuns = flexColumns.optJSONObject(1)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")
            if (fallbackRuns != null && fallbackRuns.length() > 0) {
                for (j in 0 until fallbackRuns.length()) {
                    val candidate = fallbackRuns.optJSONObject(j)?.optString("text")?.trim().orEmpty()
                    if (candidate.isNotBlank() && candidate != "•" && !durationRegex.matches(candidate)) {
                        artist = candidate
                        break
                    }
                }
            }
        }

        var artUrl = findBestThumbnail(renderer)
            ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        if (artUrl.contains("=w")) {
            artUrl = thumbResizeRegex.replace(artUrl, "=w544-h544-c-l90-rj")
        }

        return TrackMetadata.sanitizeItem(
            MediaItem(
                id = videoId,
                title = title,
                artist = artist.ifBlank { "Unknown Artist" },
                artUri = artUrl,
                duration = parseDurationMs(durationText)
            )
        )
    }

    private fun randomAlphaNum(length: Int): String {
        val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
        val rng = java.util.concurrent.ThreadLocalRandom.current()
        return buildString(length) {
            repeat(length) { append(alphabet[rng.nextInt(alphabet.length)]) }
        }
    }
}
