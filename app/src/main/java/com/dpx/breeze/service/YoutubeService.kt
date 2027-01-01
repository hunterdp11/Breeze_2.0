package com.dpx.breeze.service

import com.dpx.breeze.data.AudioCandidate
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.TrackMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YoutubeService @Inject constructor() {

    private val videoIdRegex = Regex("""(?:v=|youtu\.be/|shorts/|embed/)([a-zA-Z0-9_-]{11})""")

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        try {
            val service = ServiceList.YouTube
            val searchExtractor = service.getSearchExtractor(query)
            searchExtractor.fetchPage()

            searchExtractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { item ->
                    val id = extractVideoId(item.url) ?: return@mapNotNull null
                    val thumb = item.thumbnails.maxByOrNull { it.width }?.url
                        ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                    val durMs = if (item.duration > 0) item.duration * 1000L else null
                    MediaItem(
                        id = id,
                        title = item.name.ifBlank { "Unknown" },
                        artist = item.uploaderName?.ifBlank { "YouTube" } ?: "YouTube",
                        artUri = thumb,
                        duration = durMs
                    )
                }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    /**
     * Pre-warms NewPipeExtractor's JS player & Rhino runtime once at startup so fallback extraction
     * avoids paying the 2.5MB base.js download & compile cost on first user tap.
     */
    fun prewarmPlayerJs() {
        runCatching {
            YoutubeJavaScriptPlayerManager.getSignatureTimestamp("dQw4w9WgXcQ")
        }
    }

    suspend fun extractAudioCandidates(videoId: String): List<AudioCandidate> = withContext(Dispatchers.IO) {
        try {
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            // Call StreamExtractor directly instead of StreamInfo.getInfo so we only extract audioStreams
            // and skip deobfuscating 30+ video streams, frames, descriptions, and related items.
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()
            if (extractor.id != videoId) return@withContext emptyList()
            val videoTitle = runCatching { extractor.name }.getOrNull()
            val durationMs = runCatching { extractor.length }.getOrNull()?.takeIf { it > 0L }?.times(1000L)
            val channel = runCatching { extractor.uploaderName }.getOrNull()

            val audioRanked = extractor.audioStreams
                .filter { it.content.isNotBlank() }
                .sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> {
                        it.format == MediaFormat.M4A
                    }.thenByDescending { it.averageBitrate }
                )
                .map { stream ->
                    AudioCandidate(
                        url = stream.content,
                        bitrate = stream.averageBitrate,
                        mimeType = stream.format?.mimeType ?: "audio/mp4",
                        source = "newpipe",
                        videoTitle = videoTitle,
                        channel = channel,
                        durationMs = durationMs
                    )
                }

            if (audioRanked.isNotEmpty()) {
                return@withContext audioRanked
            }

            extractor.videoStreams
                .filter { !it.isVideoOnly && it.content.isNotBlank() }
                .sortedByDescending { it.resolution }
                .map { stream ->
                    AudioCandidate(
                        url = stream.content,
                        bitrate = 128_000,
                        mimeType = stream.format?.mimeType ?: "video/mp4",
                        source = "newpipe",
                        videoTitle = videoTitle,
                        channel = channel,
                        durationMs = durationMs
                    )
                }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    data class NewPipePlaylistResult(
        val title: String,
        val thumbnailUrl: String?,
        val totalCount: Int,
        val tracks: List<MediaItem>
    )

    suspend fun fetchPlaylist(
        rawPlaylistId: String,
        onProgress: (fetched: Int, total: Int) -> Unit = { _, _ -> }
    ): NewPipePlaylistResult? = withContext(Dispatchers.IO) {
        val cleanId = rawPlaylistId.removePrefix("VL").trim()
        if (cleanId.isBlank()) return@withContext null
        try {
            val playlistUrl = "https://www.youtube.com/playlist?list=$cleanId"
            val extractor: PlaylistExtractor = ServiceList.YouTube.getPlaylistExtractor(playlistUrl)
            extractor.fetchPage()

            val title = extractor.name.ifBlank { "Imported Playlist" }
            val expected = extractor.streamCount.toInt().coerceAtLeast(0)
            val thumb = extractor.thumbnails.maxByOrNull { it.width }?.url
            val songs = mutableListOf<MediaItem>()
            val seen = HashSet<String>()

            fun appendItems(items: List<StreamInfoItem>) {
                for (item in items) {
                    val id = extractVideoId(item.url) ?: continue
                    val durSec = item.duration
                    if (durSec in 1L..4L) continue
                    if (!seen.add(id)) continue
                    val art = item.thumbnails.maxByOrNull { it.width }?.url
                        ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                    songs.add(
                        TrackMetadata.sanitizeItem(
                            MediaItem(
                                id = id,
                                title = item.name.ifBlank { "Unknown Track" },
                                artist = item.uploaderName?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
                                artUri = art,
                                duration = if (durSec > 0L) durSec * 1000L else null
                            )
                        )
                    )
                }
                onProgress(songs.size, maxOf(expected, songs.size))
            }

            var page = extractor.initialPage
            appendItems(page.items.filterIsInstance<StreamInfoItem>())
            var pageIdx = 0
            while (page.hasNextPage() && pageIdx < 20) {
                pageIdx++
                val next = extractor.getPage(page.nextPage)
                appendItems(next.items.filterIsInstance<StreamInfoItem>())
                page = next
            }

            NewPipePlaylistResult(
                title = title,
                thumbnailUrl = thumb ?: songs.firstOrNull()?.artUri,
                totalCount = maxOf(expected, songs.size),
                tracks = songs
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun extractVideoId(url: String): String? {
        return videoIdRegex.find(url)?.groupValues?.getOrNull(1)
    }
}
