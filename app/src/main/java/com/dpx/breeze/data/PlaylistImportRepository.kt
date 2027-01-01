package com.dpx.breeze.data

import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.Immutable
import com.dpx.breeze.service.YoutubeService
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class ImportSourceType(val label: String) {
    YOUTUBE("YouTube Music"),
    SPOTIFY("Spotify"),
    BREEZE("Breeze Share")
}

@Immutable
data class ImportedPlaylistPreview(
    val name: String,
    val songs: List<MediaItem>,
    val thumbnailUrl: String?,
    val sourceUrl: String,
    val sourceType: ImportSourceType,
    val subtitle: String
)

@Immutable
data class SharedPlaylistResult(
    val code: String,
    val formattedCode: String,
    val shareUrl: String,
    val name: String,
    val authorName: String,
    val songCount: Int,
    val coverArt: String?,
    val isCloudBacked: Boolean,
    val directToken: String? = null
)

sealed interface PlaylistImportFetchResult {
    data class Success(val preview: ImportedPlaylistPreview) : PlaylistImportFetchResult
    data class Error(val message: String) : PlaylistImportFetchResult
}

@Singleton
class PlaylistImportRepository @Inject constructor(
    private val innerTubeClient: InnerTubeClient,
    private val youtubeService: YoutubeService,
    private val store: UserLibraryStore,
    okHttpClient: OkHttpClient
) {
    private val importHttp = okHttpClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val secureRng = SecureRandom()

    private data class SpotifyRawTrack(
        val title: String,
        val artist: String,
        val durationSec: Int
    )

    companion object {
        private const val SPOTIFY_PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v1/query"
        private const val SPOTIFY_FETCH_HASH =
            "b39f62e9b566aa849b1780927de1450f47e02c54abf1e66e513f96e849591e41"
        private const val WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

        private val directTokenQueryRegex = Regex("""[?&#](?:d|data)=([A-Za-z0-9_-]{15,})""")
        private val breezeUrlCodeRegex = Regex(
            """breeze(?:\.music|\.app)?/(?:p|playlist)/(?:BRZ[-_]?)?([A-HJ-NP-Za-hj-np-z2-9]{6})""",
            RegexOption.IGNORE_CASE
        )
        private val brzCodeRegex = Regex("""BRZ[-_]?([A-HJ-NP-Za-hj-np-z2-9]{6})""", RegexOption.IGNORE_CASE)
        private val bareBreezeCodeRegex = Regex("""^[A-HJ-NP-Za-hj-np-z2-9]{6}$""", RegexOption.IGNORE_CASE)
        private val spotifyIdFromTextRegex = Regex("""playlist[/:]([a-zA-Z0-9]{10,})""", RegexOption.IGNORE_CASE)
        private val spotifyBodyUrlRegex = Regex(
            """https?://open\.spotify\.com/(?:intl-[a-z-]+/)?playlist/([a-zA-Z0-9]{10,})""",
            RegexOption.IGNORE_CASE
        )
        private val nextDataRegex = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
        private val ytBarePlaylistRegex = Regex("""^(PL|VL|RD|OLAK|UU|LL|FL)[a-zA-Z0-9_-]+$""")
        private val codeHashAlphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    }

    suspend fun fetchPlaylistPreview(
        rawInput: String,
        onProgress: (fetched: Int, total: Int, stageLabel: String) -> Unit = { _, _, _ -> }
    ): PlaylistImportFetchResult = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return@withContext PlaylistImportFetchResult.Error("Paste a YouTube, Spotify, or Breeze playlist link.")
        }

        // 1. Breeze Code / Direct compressed share link
        val directToken = extractDirectToken(trimmed)
        val breezeCode = extractBreezeCode(trimmed)
        if (directToken != null || breezeCode != null) {
            onProgress(0, 0, "Decoding Breeze playlist...")
            return@withContext handleBreezeImport(directToken, breezeCode)
        }

        // 2. Public Spotify Playlist URL / URI
        if (isSpotifyInput(trimmed)) {
            onProgress(0, 0, "Connecting to Spotify...")
            return@withContext handleSpotifyImport(trimmed, onProgress)
        }

        // 3. YouTube / YouTube Music Playlist URL or raw ID
        onProgress(0, 0, "Loading YouTube playlist...")
        return@withContext handleYouTubeImport(trimmed, onProgress)
    }

    private suspend fun handleBreezeImport(
        directToken: String?,
        breezeCode: String?
    ): PlaylistImportFetchResult {
        if (directToken != null) {
            val decoded = runCatching { decodeDirectToken(directToken) }.getOrNull()
            if (decoded != null && decoded.songs.isNotEmpty()) {
                if (store.isPlaylistImported(decoded.sourceUrl)) {
                    return PlaylistImportFetchResult.Error("This Breeze playlist is already saved in your library.")
                }
                return PlaylistImportFetchResult.Success(decoded)
            }
        }

        val code = breezeCode ?: return PlaylistImportFetchResult.Error(
            "Invalid Breeze Code format. Enter a 6-character code (e.g., BRZ-8K2Q7X) or paste a Breeze Share Link."
        )
        val sourceKey = "breeze://$code"
        if (store.isPlaylistImported(sourceKey)) {
            return PlaylistImportFetchResult.Error("This Breeze playlist is already saved in your library.")
        }

        return try {
            val snap = firestore.collection("shared_playlists").document(code).get().await()
            if (!snap.exists()) {
                return PlaylistImportFetchResult.Error(
                    "No playlist found for Breeze Code BRZ-$code. Check the code and try again."
                )
            }
            val rawSongs = CloudSyncCodec.asMapList(snap.get("songs"))
            val songs = rawSongs.mapNotNull { CloudSyncCodec.decodeSongMap(it) }
            if (songs.isEmpty()) {
                return PlaylistImportFetchResult.Error(
                    "No tracks found in Breeze playlist BRZ-$code."
                )
            }
            val name = snap.getString("name")?.takeIf { it.isNotBlank() } ?: "Shared Playlist"
            val author = snap.getString("authorName")?.takeIf { it.isNotBlank() } ?: "Breeze User"
            val cover = snap.getString("coverArt")?.takeIf { it.isNotBlank() } ?: songs.firstOrNull()?.artUri
            PlaylistImportFetchResult.Success(
                ImportedPlaylistPreview(
                    name = name,
                    songs = songs,
                    thumbnailUrl = cover,
                    sourceUrl = sourceKey,
                    sourceType = ImportSourceType.BREEZE,
                    subtitle = "Shared by $author • BRZ-$code"
                )
            )
        } catch (e: Exception) {
            val msg = if (e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
                "Cloud access denied. Paste the direct Breeze Share Link from your friend instead."
            } else {
                e.message ?: "Failed to fetch Breeze playlist."
            }
            PlaylistImportFetchResult.Error(msg)
        }
    }

    private fun decodeDirectToken(token: String): ImportedPlaylistPreview? {
        var norm = token.trim().replace('+', '-').replace('/', '_')
        val rem = norm.length % 4
        if (rem > 0) norm += "=".repeat(4 - rem)
        val compressed = Base64.decode(norm, Base64.URL_SAFE)
        val jsonStr = GZIPInputStream(ByteArrayInputStream(compressed)).bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
        val obj = JSONObject(jsonStr)
        val name = obj.optString("n").ifBlank { "Shared Playlist" }
        val author = obj.optString("a").ifBlank { "Breeze User" }
        val arr = obj.optJSONArray("s") ?: return null
        val songs = mutableListOf<MediaItem>()
        for (i in 0 until arr.length()) {
            when (val elem = arr.opt(i)) {
                is JSONArray -> {
                    val id = elem.optString(0)
                    if (id.isBlank()) continue
                    val title = elem.optString(1).ifBlank { "Unknown Track" }
                    val artist = elem.optString(2).ifBlank { "Unknown Artist" }
                    val durMs = elem.optLong(3, 0L).takeIf { it > 0L }
                    songs.add(
                        TrackMetadata.sanitizeItem(
                            MediaItem(
                                id = id,
                                title = title,
                                artist = artist,
                                artUri = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                                duration = durMs
                            )
                        )
                    )
                }
                is JSONObject -> {
                    val id = elem.optString("id")
                    if (id.isBlank()) continue
                    songs.add(
                        TrackMetadata.sanitizeItem(
                            MediaItem(
                                id = id,
                                title = elem.optString("title", "Unknown Track"),
                                artist = elem.optString("artist", "Unknown Artist"),
                                artUri = elem.optString("artUri").takeIf { it.isNotBlank() }
                                    ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                                duration = elem.optLong("duration", 0L).takeIf { it > 0L }
                            )
                        )
                    )
                }
            }
        }
        if (songs.isEmpty()) return null
        val code = computeShortHash(name, songs)
        return ImportedPlaylistPreview(
            name = name,
            songs = songs,
            thumbnailUrl = songs.firstOrNull()?.artUri,
            sourceUrl = "breeze://$code",
            sourceType = ImportSourceType.BREEZE,
            subtitle = "Shared by $author • Direct Link"
        )
    }

    private suspend fun handleSpotifyImport(
        trimmed: String,
        onProgress: (fetched: Int, total: Int, stageLabel: String) -> Unit
    ): PlaylistImportFetchResult {
        val playlistId = resolveSpotifyPlaylistId(trimmed)
            ?: return PlaylistImportFetchResult.Error(
                "Could not find a Spotify playlist ID in this link.\nMake sure you copy a Public Spotify playlist URL."
            )

        val sourceKey = "spotify:playlist:$playlistId"
        if (store.isPlaylistImported(sourceKey)) {
            return PlaylistImportFetchResult.Error("This Spotify playlist is already saved in your library.")
        }

        val embedReq = Request.Builder()
            .url("https://open.spotify.com/embed/playlist/$playlistId")
            .header("User-Agent", WEB_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val html = try {
            importHttp.newCall(embedReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return PlaylistImportFetchResult.Error(
                        "Could not access this Spotify playlist (HTTP ${resp.code}). Make sure the playlist is Public."
                    )
                }
                resp.body?.string().orEmpty()
            }
        } catch (e: Exception) {
            return PlaylistImportFetchResult.Error("Spotify connection failed. Check your internet connection.")
        }

        val nextDataJson = nextDataRegex.find(html)?.groupValues?.getOrNull(1)
            ?: return PlaylistImportFetchResult.Error(
                "Unable to read tracks from this Spotify playlist. Make sure the playlist is Public."
            )

        val root = runCatching { JSONObject(nextDataJson) }.getOrNull()
            ?: return PlaylistImportFetchResult.Error("Invalid Spotify playlist response.")
        val stateObj = root.optJSONObject("props")?.optJSONObject("pageProps")?.optJSONObject("state")
        val entity = stateObj?.optJSONObject("data")?.optJSONObject("entity")
            ?: return PlaylistImportFetchResult.Error("Playlist data is unavailable. Make sure it is Public.")

        val playlistName = cleanSpotifyText(
            entity.optString("name").ifBlank { entity.optString("title").ifBlank { "Spotify Playlist" } }
        )

        var coverUrl: String? = null
        val visualImages = entity.optJSONObject("visualIdentity")?.optJSONArray("image")
        if (visualImages != null && visualImages.length() > 0) {
            coverUrl = visualImages.optJSONObject(visualImages.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
        }
        if (coverUrl == null) {
            coverUrl = entity.optJSONObject("coverArt")?.optJSONArray("sources")
                ?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
        }

        val accessToken = stateObj.optJSONObject("settings")?.optJSONObject("session")?.optString("accessToken")
        val rawTracks = mutableListOf<SpotifyRawTrack>()
        val rawList = entity.optJSONArray("trackList") ?: JSONArray()
        for (i in 0 until rawList.length()) {
            val item = rawList.optJSONObject(i) ?: continue
            val title = cleanSpotifyText(item.optString("title"))
            if (title.isBlank()) continue
            val artist = cleanSpotifyText(item.optString("subtitle")).ifBlank { "Unknown Artist" }
            val durMs = item.optLong("duration", 0L)
            rawTracks.add(
                SpotifyRawTrack(
                    title = title,
                    artist = artist,
                    durationSec = if (durMs > 0L) (durMs / 1000L).toInt() else 0
                )
            )
        }

        if (rawTracks.size >= 100 && !accessToken.isNullOrBlank()) {
            onProgress(0, rawTracks.size, "Reading full Spotify tracklist...")
            rawTracks.addAll(fetchSpotifyPaginatedAfter100(playlistId, accessToken))
        }

        if (rawTracks.isEmpty()) {
            return PlaylistImportFetchResult.Error("This Spotify playlist appears to have no playable tracks.")
        }

        onProgress(0, rawTracks.size, "Matching tracks on YouTube Music...")
        val gate = Semaphore(permits = 6)
        val completed = AtomicInteger(0)
        val total = rawTracks.size

        val matched = coroutineScope {
            rawTracks.map { raw ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val hit = matchSpotifyTrackOnYouTube(raw)
                        val done = completed.incrementAndGet()
                        onProgress(done, total, "Matching tracks on YouTube Music...")
                        hit
                    }
                }
            }.awaitAll()
        }

        val seenIds = HashSet<String>()
        val finalSongs = mutableListOf<MediaItem>()
        for (song in matched) {
            if (song != null && seenIds.add(song.id)) {
                finalSongs.add(song)
            }
        }

        if (finalSongs.isEmpty()) {
            return PlaylistImportFetchResult.Error(
                "Could not match tracks from this Spotify playlist. Check your internet and try again."
            )
        }

        return PlaylistImportFetchResult.Success(
            ImportedPlaylistPreview(
                name = playlistName.ifBlank { "Spotify Playlist" },
                songs = finalSongs,
                thumbnailUrl = coverUrl ?: finalSongs.firstOrNull()?.artUri,
                sourceUrl = sourceKey,
                sourceType = ImportSourceType.SPOTIFY,
                subtitle = "Spotify • ${finalSongs.size}/${rawTracks.size} tracks matched"
            )
        )
    }

    private fun fetchSpotifyPaginatedAfter100(
        playlistId: String,
        accessToken: String
    ): List<SpotifyRawTrack> {
        val extra = mutableListOf<SpotifyRawTrack>()
        val pageLimit = 100
        var offset = 100
        var totalCount = Int.MAX_VALUE

        while (offset < totalCount && offset < 1000) {
            val payload = JSONObject().apply {
                put("operationName", "fetchPlaylist")
                put(
                    "variables",
                    JSONObject().apply {
                        put("uri", "spotify:playlist:$playlistId")
                        put("offset", offset)
                        put("limit", pageLimit)
                    }
                )
                put(
                    "extensions",
                    JSONObject().put(
                        "persistedQuery",
                        JSONObject().apply {
                            put("version", 1)
                            put("sha256Hash", SPOTIFY_FETCH_HASH)
                        }
                    )
                )
            }

            val req = Request.Builder()
                .url(SPOTIFY_PATHFINDER_URL)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .header("Authorization", "Bearer $accessToken")
                .header("User-Agent", WEB_UA)
                .build()

            val ok = try {
                importHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val body = resp.body?.string() ?: return@use false
                    val root = JSONObject(body)
                    val content = root.optJSONObject("data")?.optJSONObject("playlistV2")?.optJSONObject("content")
                        ?: return@use false
                    totalCount = content.optInt("totalCount", 0)
                    val items = content.optJSONArray("items") ?: return@use false
                    if (items.length() == 0) return@use false

                    for (i in 0 until items.length()) {
                        val data = items.optJSONObject(i)?.optJSONObject("itemV2")?.optJSONObject("data") ?: continue
                        val title = cleanSpotifyText(data.optString("name"))
                        if (title.isBlank()) continue
                        val artistArr = data.optJSONObject("artists")?.optJSONArray("items")
                        val artists = mutableListOf<String>()
                        if (artistArr != null) {
                            for (a in 0 until artistArr.length()) {
                                val n = cleanSpotifyText(
                                    artistArr.optJSONObject(a)?.optJSONObject("profile")?.optString("name").orEmpty()
                                )
                                if (n.isNotBlank()) artists.add(n)
                            }
                        }
                        val durMs = data.optJSONObject("trackDuration")?.optLong("totalMilliseconds", 0L) ?: 0L
                        extra.add(
                            SpotifyRawTrack(
                                title = title,
                                artist = if (artists.isNotEmpty()) artists.joinToString(", ") else "Unknown Artist",
                                durationSec = if (durMs > 0L) (durMs / 1000L).toInt() else 0
                            )
                        )
                    }
                    offset += items.length()
                    items.length() >= pageLimit
                }
            } catch (_: Exception) {
                false
            }
            if (!ok) break
        }
        return extra
    }

    private suspend fun matchSpotifyTrackOnYouTube(track: SpotifyRawTrack): MediaItem? {
        val primaryArtist = track.artist.split(',').firstOrNull()?.trim()
            ?.takeIf { !it.equals("unknown artist", ignoreCase = true) }
            .orEmpty()
        val query = if (primaryArtist.isNotEmpty()) "${track.title} $primaryArtist" else track.title

        val duration = track.durationSec.toLong() * 1000L
        fun match(candidates: List<MediaItem>) =
            TrackMetadata.matchingRecording(track.title, track.artist, duration, candidates)

        val best = match(innerTubeClient.searchYtmSongs(query, preserveVersions = true))
            ?: match(youtubeService.search(query))
            ?: return null

        val durationMs = (best.duration?.takeIf { it > 0L }) ?: (track.durationSec.toLong() * 1000L).takeIf { it > 0L }
        return TrackMetadata.sanitizeItem(
            MediaItem(
                id = best.id,
                title = track.title,
                artist = track.artist,
                artUri = best.artUri ?: "https://i.ytimg.com/vi/${best.id}/hqdefault.jpg",
                duration = durationMs
            )
        )
    }

    private suspend fun handleYouTubeImport(
        trimmed: String,
        onProgress: (fetched: Int, total: Int, stageLabel: String) -> Unit
    ): PlaylistImportFetchResult {
        var listId: String? = null
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            val host = uri?.host?.lowercase().orEmpty()
            if (uri == null || (!host.contains("youtube.com") && !host.contains("youtu.be") && !host.contains("music.youtube.com"))) {
                return PlaylistImportFetchResult.Error(
                    "Invalid link or code. Enter a YouTube playlist URL, Public Spotify playlist URL, or a Breeze Code (e.g. BRZ-8K2Q7X)."
                )
            }
            listId = uri.getQueryParameter("list")
        } else if (ytBarePlaylistRegex.matches(trimmed)) {
            listId = trimmed
        }

        if (listId.isNullOrBlank()) {
            return PlaylistImportFetchResult.Error(
                "No playlist ID or Breeze Code recognized. Make sure the link contains ?list=... or paste a Spotify/Breeze link."
            )
        }

        val cleanListId = listId.removePrefix("VL")
        val canonicalSource = "https://music.youtube.com/playlist?list=$cleanListId"
        if (store.isPlaylistImported(canonicalSource, listId = cleanListId)) {
            return PlaylistImportFetchResult.Error("This playlist is already saved in your library.")
        }

        var playlistName = "Imported Playlist"
        var thumbUrl: String? = null
        val songs = mutableListOf<MediaItem>()
        val seenIds = HashSet<String>()

        onProgress(0, 0, "Fetching YouTube Music tracks...")
        val ytmResult = runCatching {
            innerTubeClient.fetchYtmPlaylist(listId) { fetched, total ->
                onProgress(fetched, total, "Loading YouTube Music tracks...")
            }
        }.getOrNull()

        if (ytmResult != null) {
            if (ytmResult.title.isNotBlank() && ytmResult.title != "Imported Playlist") {
                playlistName = ytmResult.title
            }
            thumbUrl = ytmResult.thumbnailUrl
            for (t in ytmResult.tracks) {
                if (seenIds.add(t.id)) songs.add(t)
            }
        }

        // Supplement or fallback via NewPipe PlaylistExtractor for standard YouTube playlists
        if (songs.isEmpty()) {
            onProgress(0, 0, "Loading YouTube playlist...")
            val npResult = runCatching {
                youtubeService.fetchPlaylist(cleanListId) { fetched, total ->
                    onProgress(fetched, total, "Loading YouTube tracks...")
                }
            }.getOrNull()
            if (npResult != null) {
                if (npResult.title.isNotBlank()) playlistName = npResult.title
                if (thumbUrl == null) thumbUrl = npResult.thumbnailUrl
                for (t in npResult.tracks) {
                    if (seenIds.add(t.id)) songs.add(t)
                }
            }
        }

        if (songs.isEmpty()) {
            return PlaylistImportFetchResult.Error(
                "Could not load tracks from this playlist.\n• Make sure it is Public or Unlisted\n• Check that it contains playable music videos"
            )
        }

        return PlaylistImportFetchResult.Success(
            ImportedPlaylistPreview(
                name = playlistName,
                songs = songs,
                thumbnailUrl = thumbUrl ?: songs.firstOrNull()?.artUri,
                sourceUrl = canonicalSource,
                sourceType = ImportSourceType.YOUTUBE,
                subtitle = "YouTube Playlist • ${songs.size} tracks"
            )
        )
    }

    private fun extractDirectToken(input: String): String? {
        val uri = runCatching { Uri.parse(input) }.getOrNull()
        uri?.getQueryParameter("d")?.takeIf { it.length >= 15 }?.let { return it }
        uri?.getQueryParameter("data")?.takeIf { it.length >= 15 }?.let { return it }
        directTokenQueryRegex.find(input)?.groupValues?.getOrNull(1)?.let { return it }
        if (input.startsWith("H4sI") && input.length > 20) return input
        return null
    }

    private fun extractBreezeCode(input: String): String? {
        breezeUrlCodeRegex.find(input)?.groupValues?.getOrNull(1)?.let { return it.uppercase() }
        brzCodeRegex.find(input)?.groupValues?.getOrNull(1)?.let { return it.uppercase() }
        bareBreezeCodeRegex.find(input)?.value?.let { return it.uppercase() }
        return null
    }

    private fun isSpotifyInput(input: String): Boolean {
        val lower = input.lowercase()
        return lower.contains("open.spotify.com/playlist/") ||
            (lower.contains("spotify.com/intl-") && lower.contains("/playlist/")) ||
            lower.startsWith("spotify:playlist:") ||
            lower.contains("spotify.link/") ||
            lower.contains("spoti.fi/")
    }

    private fun extractSpotifyPlaylistIdDirect(input: String): String? {
        if (input.startsWith("spotify:playlist:")) {
            val id = input.substringAfter("spotify:playlist:").trim()
            if (id.matches(Regex("""^[a-zA-Z0-9]+$"""))) return id
        }
        val uri = runCatching { Uri.parse(input) }.getOrNull()
        if (uri != null && uri.host?.contains("spotify.com") == true) {
            val segs = uri.pathSegments
            val idx = segs.indexOf("playlist")
            if (idx != -1 && idx + 1 < segs.size) {
                val id = segs[idx + 1].trim()
                if (id.matches(Regex("""^[a-zA-Z0-9]+$"""))) return id
            }
        }
        return spotifyIdFromTextRegex.find(input)?.groupValues?.getOrNull(1)
    }

    private fun resolveSpotifyPlaylistId(input: String): String? {
        extractSpotifyPlaylistIdDirect(input)?.let { return it }
        val uri = runCatching { Uri.parse(input) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        if (!host.contains("spotify.link") && !host.contains("spoti.fi")) return null
        return try {
            val secureUrl = uri.buildUpon().scheme("https").build().toString()
            val req = Request.Builder().url(secureUrl).header("User-Agent", WEB_UA).build()
            importHttp.newCall(req).execute().use { resp ->
                val resolvedUrl = resp.request.url.toString()
                extractSpotifyPlaylistIdDirect(resolvedUrl)?.let { return it }
                val body = resp.body?.string().orEmpty()
                spotifyBodyUrlRegex.find(body)?.groupValues?.getOrNull(1)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanSpotifyText(raw: String): String =
        raw.replace('\u00A0', ' ').replace(Regex("""\s+"""), " ").trim()

    suspend fun publishSharedPlaylist(playlist: UserPlaylist): Result<SharedPlaylistResult> =
        withContext(Dispatchers.IO) {
            val cleanSongs = playlist.songs
                .map { TrackMetadata.sanitizeItem(it) }
                .filter { it.id.isNotBlank() }
            if (cleanSongs.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Cannot share an empty playlist. Add tracks first!")
                )
            }

            val cleanName = playlist.name.trim().ifEmpty { "Breeze Playlist" }
            val cachedProfile = store.getCachedUserProfile()
            val authorName = cachedProfile?.displayName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: "Breeze User"
            val authorId = auth.currentUser?.uid ?: cachedProfile?.uid
            val coverArt = cleanSongs.firstOrNull { !it.artUri.isNullOrBlank() }?.artUri

            try {
                if (auth.currentUser == null) {
                    withTimeoutOrNull(4_000L) {
                        runCatching { auth.signInAnonymously().await() }
                    }
                }
                val resolvedAuthorId = auth.currentUser?.uid ?: authorId

                var code = ""
                for (attempt in 0 until 3) {
                    val candidate = generateShareCode()
                    val existing = withTimeoutOrNull(4_000L) {
                        firestore.collection("shared_playlists").document(candidate).get().await()
                    }
                    if (existing != null && !existing.exists()) {
                        code = candidate
                        break
                    }
                }
                if (code.isEmpty()) code = generateShareCode()

                val encodedSongs = cleanSongs.map { CloudSyncCodec.encodeSongMap(it) }
                val docData = hashMapOf<String, Any?>(
                    "code" to code,
                    "name" to cleanName,
                    "authorName" to authorName,
                    "authorId" to resolvedAuthorId,
                    "songCount" to cleanSongs.size,
                    "createdAt" to Timestamp.now(),
                    "coverArt" to coverArt,
                    "songs" to encodedSongs
                )
                val published = withTimeoutOrNull(6_000L) {
                    firestore.collection("shared_playlists").document(code).set(docData).await()
                    true
                } ?: false

                if (!published) {
                    throw IllegalStateException("Firestore upload timed out")
                }

                Result.success(
                    SharedPlaylistResult(
                        code = code,
                        formattedCode = "BRZ-$code",
                        shareUrl = "breeze://p/BRZ-$code",
                        name = cleanName,
                        authorName = authorName,
                        songCount = cleanSongs.size,
                        coverArt = coverArt,
                        isCloudBacked = true
                    )
                )
            } catch (_: Exception) {
                // Instant direct compressed link fallback
                val directToken = encodeDirectToken(cleanName, authorName, cleanSongs)
                val fallbackCode = computeShortHash(cleanName, cleanSongs)
                Result.success(
                    SharedPlaylistResult(
                        code = fallbackCode,
                        formattedCode = "BRZ-$fallbackCode",
                        shareUrl = "breeze://p?d=$directToken",
                        name = cleanName,
                        authorName = authorName,
                        songCount = cleanSongs.size,
                        coverArt = coverArt,
                        isCloudBacked = false,
                        directToken = directToken
                    )
                )
            }
        }

    private fun generateShareCode(): String = buildString(6) {
        repeat(6) {
            append(codeHashAlphabet[secureRng.nextInt(codeHashAlphabet.length)])
        }
    }

    private fun encodeDirectToken(
        name: String,
        author: String,
        songs: List<MediaItem>
    ): String {
        val songsArray = JSONArray()
        for (s in songs) {
            songsArray.put(
                JSONArray().apply {
                    put(s.id)
                    put(s.title)
                    put(s.artist)
                    put(s.duration ?: 0L)
                }
            )
        }
        val payload = JSONObject().apply {
            put("n", name)
            put("a", author)
            put("s", songsArray)
        }
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { gzip -> gzip.write(bytes) }
        return Base64.encodeToString(
            out.toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    private fun computeShortHash(name: String, songs: List<MediaItem>): String {
        var hash = 5381L
        for (ch in name) hash = (hash shl 5) + hash + ch.code
        for (s in songs) {
            for (ch in s.id) hash = (hash shl 5) + hash + ch.code
        }
        var h = abs(hash)
        return buildString(6) {
            repeat(6) {
                append(codeHashAlphabet[(h % codeHashAlphabet.length).toInt()])
                h /= codeHashAlphabet.length
            }
        }
    }
}
