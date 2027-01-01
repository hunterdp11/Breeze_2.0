package com.dpx.breeze.data

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    FAILED
}

@Immutable
data class DownloadedTrackEntry(
    val item: MediaItem,
    val localPath: String,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
    val mimeType: String = "audio/mp4"
)

@Immutable
data class DownloadTaskState(
    val item: MediaItem,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null
)

@Singleton
class AudioDownloadManager @Inject constructor(
    @ApplicationContext context: Context,
    private val repository: YouTubeRepository,
    private val store: UserLibraryStore,
    okHttpClient: OkHttpClient
) {
    private val prefs = context.getSharedPreferences("breeze_downloads_v1", Context.MODE_PRIVATE)
    private val downloadsDir = File(context.filesDir, "breeze_downloads").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencyGate = Semaphore(permits = 4)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val lock = Any()

    private val downloadClient = okHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .build()

    private companion object {
        const val DOWNLOAD_CHUNK_BYTES = 1024L * 1024L
        const val IO_BUFFER_BYTES = 64 * 1024
    }

    private val _downloadedTracks = MutableStateFlow<List<DownloadedTrackEntry>>(emptyList())
    val downloadedTracks = _downloadedTracks.asStateFlow()

    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIds = _downloadedIds.asStateFlow()

    private val _activeTasks = MutableStateFlow<Map<String, DownloadTaskState>>(emptyMap())
    val activeTasks = _activeTasks.asStateFlow()

    private val _totalStorageBytes = MutableStateFlow(0L)
    val totalStorageBytes = _totalStorageBytes.asStateFlow()

    init {
        loadSavedDownloads()
    }

    fun isDownloaded(trackId: String): Boolean = trackId in _downloadedIds.value

    fun getLocalUriIfExists(trackId: String): String? {
        val entry = _downloadedTracks.value.firstOrNull { it.item.id == trackId } ?: return null
        val file = File(entry.localPath)
        return if (file.exists() && file.length() > 0L) {
            Uri.fromFile(file).toString()
        } else {
            removeDownload(trackId)
            null
        }
    }

    fun downloadTrack(song: MediaItem) {
        val clean = TrackMetadata.sanitizeItem(song)
        if (clean.id.isBlank()) return
        synchronized(lock) {
            if (isDownloaded(clean.id)) return
            val existingTask = _activeTasks.value[clean.id]
            if (existingTask != null && existingTask.status != DownloadStatus.FAILED) return
            enqueueBatchLocked(listOf(clean))
        }
    }

    /**
     * Queues missing (and retries failed) tracks from a playlist / collection atomically.
     * Deduplicates by track ID so duplicate entries in a playlist never race on the same file.
     * Returns the count newly queued.
     */
    fun downloadTracks(songs: List<MediaItem>): Int {
        if (songs.isEmpty()) return 0
        synchronized(lock) {
            val currentDownloaded = _downloadedIds.value
            val currentTasks = _activeTasks.value
            val toQueue = ArrayList<MediaItem>(songs.size)
            val seenIds = HashSet<String>(songs.size)

            for (song in songs) {
                val clean = TrackMetadata.sanitizeItem(song)
                if (clean.id.isBlank() || !seenIds.add(clean.id)) continue
                if (clean.id in currentDownloaded) continue
                val existing = currentTasks[clean.id]
                if (existing != null && existing.status != DownloadStatus.FAILED) continue
                toQueue.add(clean)
            }
            if (toQueue.isEmpty()) return 0
            enqueueBatchLocked(toQueue)
            return toQueue.size
        }
    }

    /**
     * Cancels queued/downloading/failed tasks belonging to [songs], keeping already finished files intact.
     */
    fun cancelTracks(songs: List<MediaItem>): Int {
        if (songs.isEmpty()) return 0
        val ids = songs.map { it.id }.toSet()
        var cancelled = 0
        synchronized(lock) {
            val next = _activeTasks.value.toMutableMap()
            for (id in ids) {
                activeJobs.remove(id)?.cancel()
                if (next.remove(id) != null) cancelled++
                cleanPartFiles(id)
            }
            if (cancelled > 0) {
                _activeTasks.value = next
            }
        }
        return cancelled
    }

    fun toggleDownload(song: MediaItem): Boolean {
        val clean = TrackMetadata.sanitizeItem(song)
        val existingTask = _activeTasks.value[clean.id]
        return when {
            existingTask?.status == DownloadStatus.FAILED -> {
                downloadTrack(clean)
                true
            }
            isDownloaded(clean.id) || existingTask != null -> {
                removeDownload(clean.id)
                false
            }
            else -> {
                downloadTrack(clean)
                true
            }
        }
    }

    fun removeDownload(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        updateTaskMap { remove(trackId) }
        cleanPartFiles(trackId)

        var removedEntry: DownloadedTrackEntry? = null
        synchronized(lock) {
            val current = _downloadedTracks.value.toMutableList()
            val idx = current.indexOfFirst { it.item.id == trackId }
            if (idx >= 0) {
                removedEntry = current.removeAt(idx)
                commitDownloadedListLocked(current)
            }
        }
        removedEntry?.let { entry ->
            runCatching { File(entry.localPath).delete() }
        }
    }

    fun clearAllDownloads() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        _activeTasks.value = emptyMap()

        synchronized(lock) {
            _downloadedTracks.value.forEach { entry ->
                runCatching { File(entry.localPath).delete() }
            }
            downloadsDir.listFiles()?.forEach { runCatching { it.delete() } }
            commitDownloadedListLocked(emptyList())
        }
    }

    private fun enqueueBatchLocked(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val next = _activeTasks.value.toMutableMap()
        for (item in items) {
            activeJobs.remove(item.id)?.cancel()
            next[item.id] = DownloadTaskState(item = item, status = DownloadStatus.QUEUED)
        }
        _activeTasks.value = next

        for (item in items) {
            val job = scope.launch {
                concurrencyGate.withPermit {
                    executeDownload(item)
                }
            }
            activeJobs[item.id] = job
        }
    }

    private suspend fun executeDownload(item: MediaItem) {
        val id = item.id
        val avoidSources = mutableSetOf<String>()
        val sourceFailures = mutableMapOf<String, Int>()
        var lastError: String? = null

        try {
            updateTaskMap {
                put(id, DownloadTaskState(item = item, status = DownloadStatus.DOWNLOADING, progress = 0f))
            }

            val quality = store.getAudioQuality()
            val maxAttempts = 4

            for (attempt in 0 until maxAttempts) {
                currentCoroutineContext().ensureActive()
                val forceRefresh = attempt > 0
                if (attempt == maxAttempts - 1 && avoidSources.size >= 3) {
                    // Give the final attempt a clean shot without starving sources
                    avoidSources.clear()
                }
                val resolved = repository.getAudioUrl(
                    videoId = id,
                    quality = quality,
                    forceRefresh = forceRefresh,
                    title = item.title,
                    artist = item.artist,
                    durationMs = item.duration,
                    avoidSources = avoidSources,
                    verifyFullRange = true
                )
                if (resolved == null) {
                    lastError = "No downloadable audio stream found"
                    if (attempt < maxAttempts - 1) {
                        repository.invalidateStream(id)
                        delay(300L)
                        continue
                    }
                    break
                }

                try {
                    val ext = when {
                        resolved.url.contains("mime=audio%2Fwebm", ignoreCase = true) ||
                            resolved.url.contains("mime=audio/webm", ignoreCase = true) -> "webm"
                        else -> "m4a"
                    }
                    val mimeType = if (ext == "webm") "audio/webm" else "audio/mp4"
                    val partFile = File(downloadsDir, "$id.$ext.part")
                    val finalFile = File(downloadsDir, "$id.$ext")

                    val finalSize = downloadUrlChunked(
                        id = id,
                        item = item,
                        resolvedUrl = resolved.url,
                        partFile = partFile
                    )

                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }

                    val diskSize = finalFile.length().coerceAtLeast(finalSize)
                    val entry = DownloadedTrackEntry(
                        item = item,
                        localPath = finalFile.absolutePath,
                        sizeBytes = diskSize,
                        downloadedAtMs = System.currentTimeMillis(),
                        mimeType = mimeType
                    )

                    synchronized(lock) {
                        val updated = _downloadedTracks.value.filterNot { it.item.id == id }.toMutableList()
                        updated.add(0, entry)
                        commitDownloadedListLocked(updated)
                    }

                    activeJobs.remove(id)
                    updateTaskMap { remove(id) }
                    Log.d("BreezeDownloads", "Downloaded ${item.title} (${diskSize / 1024} KB via ${resolved.source})")
                    return
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    lastError = e.message ?: "Download error"
                    Log.w("BreezeDownloads", "Attempt ${attempt + 1}/$maxAttempts failed for ${item.title} [${resolved.source}]: $lastError")
                    val failCount = (sourceFailures[resolved.source] ?: 0) + 1
                    sourceFailures[resolved.source] = failCount
                    val isHardHttpReject = lastError.startsWith("HTTP 403") ||
                        lastError.startsWith("HTTP 404") ||
                        lastError.startsWith("HTTP 410")
                    if (isHardHttpReject || failCount >= 2) {
                        avoidSources.add(resolved.source)
                    }
                    repository.invalidateStream(id)
                    if (lastError == "HTTP 416") cleanPartFiles(id)
                    if (attempt < maxAttempts - 1) {
                        delay(300L)
                    }
                }
            }

            // All attempts exhausted -> mark task FAILED so user sees retry indicator
            activeJobs.remove(id)
            cleanPartFiles(id)
            updateTaskMap {
                put(
                    id,
                    DownloadTaskState(
                        item = item,
                        status = DownloadStatus.FAILED,
                        progress = 0f,
                        error = lastError ?: "Download failed"
                    )
                )
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            activeJobs.remove(id)
            updateTaskMap { remove(id) }
            cleanPartFiles(id)
            throw ce
        } catch (e: Exception) {
            Log.w("BreezeDownloads", "Unexpected download error for ${item.title}: ${e.message}")
            activeJobs.remove(id)
            cleanPartFiles(id)
            updateTaskMap {
                put(
                    id,
                    DownloadTaskState(
                        item = item,
                        status = DownloadStatus.FAILED,
                        progress = 0f,
                        error = e.message ?: "Download failed"
                    )
                )
            }
        }
    }

    /**
     * Streams a remote audio URL into [partFile] using bounded 1 MB HTTP Range chunks (206).
     * googlevideo.com throttles plain un-ranged GETs to real-time playback rate (~32 KB/s),
     * whereas bounded byte-range requests deliver full CDN throughput and clean partial resume.
     */
    private suspend fun downloadUrlChunked(
        id: String,
        item: MediaItem,
        resolvedUrl: String,
        partFile: File
    ): Long {
        var writtenBytes = if (partFile.exists()) partFile.length() else 0L
        var totalBytes = 0L
        var lastEmitAt = 0L
        var lastEmitProgress = -1f
        val ua = YouTubeStreamHeaders.userAgentForUrl(resolvedUrl)
        val buffer = ByteArray(IO_BUFFER_BYTES)

        fun maybeEmitProgress(force: Boolean = false) {
            val now = System.currentTimeMillis()
            val prog = if (totalBytes > 0L) {
                (writtenBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
            } else {
                0f
            }
            if (!force && (now - lastEmitAt < 150L || (lastEmitProgress >= 0f && prog - lastEmitProgress < 0.02f))) {
                return
            }
            lastEmitAt = now
            lastEmitProgress = prog
            updateTaskMap {
                put(
                    id,
                    DownloadTaskState(
                        item = item,
                        status = DownloadStatus.DOWNLOADING,
                        progress = prog,
                        downloadedBytes = writtenBytes,
                        totalBytes = totalBytes
                    )
                )
            }
        }

        while (totalBytes <= 0L || writtenBytes < totalBytes) {
            currentCoroutineContext().ensureActive()
            val start = writtenBytes
            val end = if (totalBytes > 0L) {
                minOf(start + DOWNLOAD_CHUNK_BYTES - 1L, totalBytes - 1L)
            } else {
                start + DOWNLOAD_CHUNK_BYTES - 1L
            }

            val req = Request.Builder()
                .url(resolvedUrl)
                .header("User-Agent", ua)
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=$start-$end")
                .build()

            var completedFullStream = false
            var chunkReadTotal = 0L

            downloadClient.newCall(req).execute().use { resp ->
                if (resp.code == 416 && start > 0L) {
                    runCatching { partFile.delete() }
                    throw IllegalStateException("HTTP 416")
                }
                if (!resp.isSuccessful && resp.code != 206) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IllegalStateException("Empty stream body")
                val isRange = resp.code == 206

                if (isRange) {
                    val contentRangeTotal = resp.header("Content-Range")
                        ?.substringAfter('/')
                        ?.trim()
                        ?.toLongOrNull() ?: 0L
                    if (contentRangeTotal > 0L) {
                        totalBytes = contentRangeTotal
                    }
                    FileOutputStream(partFile, start > 0L).use { out ->
                        body.byteStream().use { input ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                writtenBytes += read
                                chunkReadTotal += read
                                maybeEmitProgress()
                            }
                            out.flush()
                        }
                    }
                } else {
                    // Host did not slice via 206 -> read full body cleanly from byte 0
                    writtenBytes = 0L
                    if (partFile.exists()) partFile.delete()
                    totalBytes = body.contentLength().coerceAtLeast(0L)
                    FileOutputStream(partFile, false).use { out ->
                        body.byteStream().use { input ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                writtenBytes += read
                                chunkReadTotal += read
                                maybeEmitProgress()
                            }
                            out.flush()
                        }
                    }
                    completedFullStream = true
                }
            }

            if (completedFullStream) break
            if (chunkReadTotal == 0L) break
            if (totalBytes <= 0L && chunkReadTotal < DOWNLOAD_CHUNK_BYTES) {
                totalBytes = writtenBytes
                break
            }
        }

        if (writtenBytes <= 0L || (totalBytes > 0L && writtenBytes < totalBytes)) {
            throw IllegalStateException("Incomplete download ($writtenBytes/$totalBytes)")
        }
        return writtenBytes
    }

    private fun cleanPartFiles(trackId: String) {
        listOf("m4a", "webm", "mp4").forEach { ext ->
            val f = File(downloadsDir, "$trackId.$ext.part")
            if (f.exists()) runCatching { f.delete() }
        }
    }

    private fun updateTaskMap(block: MutableMap<String, DownloadTaskState>.() -> Unit) {
        synchronized(lock) {
            val next = _activeTasks.value.toMutableMap()
            next.block()
            _activeTasks.value = next
        }
    }

    private fun commitDownloadedListLocked(list: List<DownloadedTrackEntry>) {
        _downloadedTracks.value = list
        _downloadedIds.value = list.map { it.item.id }.toSet()
        _totalStorageBytes.value = list.sumOf { it.sizeBytes }

        val arr = JSONArray()
        for (entry in list) {
            arr.put(
                JSONObject().apply {
                    put("id", entry.item.id)
                    put("title", entry.item.title)
                    put("artist", entry.item.artist)
                    put("artUri", entry.item.artUri ?: "")
                    put("duration", entry.item.duration ?: -1L)
                    put("localPath", entry.localPath)
                    put("sizeBytes", entry.sizeBytes)
                    put("downloadedAtMs", entry.downloadedAtMs)
                    put("mimeType", entry.mimeType)
                }
            )
        }
        prefs.edit().putString("downloads_index", arr.toString()).apply()
    }

    private fun loadSavedDownloads() {
        val raw = prefs.getString("downloads_index", null) ?: return
        try {
            val arr = JSONArray(raw)
            val valid = mutableListOf<DownloadedTrackEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val path = obj.optString("localPath")
                val file = if (path.isNotBlank()) File(path) else null
                if (id.isNotBlank() && file != null && file.exists() && file.length() > 0L) {
                    val dur = obj.optLong("duration", -1L).let { if (it > 0L) it else null }
                    val item = MediaItem(
                        id = id,
                        title = obj.optString("title", "Unknown"),
                        artist = obj.optString("artist", "Artist"),
                        artUri = obj.optString("artUri").takeIf { it.isNotBlank() },
                        duration = dur
                    )
                    valid.add(
                        DownloadedTrackEntry(
                            item = item,
                            localPath = path,
                            sizeBytes = file.length(),
                            downloadedAtMs = obj.optLong("downloadedAtMs", file.lastModified()),
                            mimeType = obj.optString("mimeType", "audio/mp4")
                        )
                    )
                }
            }
            synchronized(lock) {
                commitDownloadedListLocked(valid)
            }
        } catch (_: Exception) {
        }
    }
}
