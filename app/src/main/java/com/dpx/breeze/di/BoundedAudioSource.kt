package com.dpx.breeze.di

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.EOFException
import java.io.IOException

internal const val AUDIO_CHUNK_BYTES = 512L * 1024

/** Present one seekable stream even when the CDN only accepts finite byte ranges. */
@OptIn(UnstableApi::class)
internal class BoundedAudioSource(
    private val http: HttpDataSource,
    private val delivery: com.dpx.breeze.data.AudioDelivery
) : DataSource by http {
    private var readBytes = 0L
    private var readNanos = 0L
    private var request: DataSpec? = null
    private var position = 0L
    private var end = 0L
    private var chunkEnd = 0L

    override fun open(dataSpec: DataSpec): Long {
        val host = dataSpec.uri.host.orEmpty()
        if (dataSpec.httpMethod != DataSpec.HTTP_METHOD_GET ||
            !host.endsWith(".googlevideo.com", ignoreCase = true)) return http.open(dataSpec)

        request = dataSpec
        readBytes = 0L
        readNanos = 0L
        position = dataSpec.position
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) Long.MAX_VALUE
            else position + dataSpec.length
        openChunk(dataSpec)
        return if (end == Long.MAX_VALUE) C.LENGTH_UNSET.toLong() else end - position
    }

    private fun openChunk(spec: DataSpec) {
        val size = minOf(AUDIO_CHUNK_BYTES, end - position)
        http.open(spec.buildUpon().setPosition(position).setLength(size).build())
        if (http.responseCode == 200) {
            // A server ignoring Range supplied the entire file. Media3 skips to the offset.
            val length = header("Content-Length")?.toLongOrNull() ?: throw IOException("Missing audio length")
            end = minOf(end, length)
            chunkEnd = minOf(position + size, end)
            if (end <= position) throw EOFException()
            return
        }
        val range = header("Content-Range")?.let { RANGE.matchEntire(it.trim()) }
            ?: throw IOException("Missing audio range")
        val start = range.groupValues[1].toLong()
        val last = range.groupValues[2].toLong()
        val total = range.groupValues[3].toLong()
        if (start != position || last < start || last >= total || last - start >= size) {
            throw IOException("Unexpected audio range")
        }
        end = minOf(end, total)
        chunkEnd = last + 1
    }

    private fun header(name: String) = http.responseHeaders.entries
        .firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val spec = request ?: return http.read(buffer, offset, length)
        if (length == 0) return 0
        if (position >= end) return C.RESULT_END_OF_INPUT
        if (position == chunkEnd) {
            http.close()
            openChunk(spec)
        }
        val start = System.nanoTime()
        val count = http.read(buffer, offset, minOf(length.toLong(), chunkEnd - position).toInt())
        if (count == C.RESULT_END_OF_INPUT) throw EOFException("Incomplete audio range")
        readNanos += System.nanoTime() - start
        readBytes += count
        if (readNanos >= 1_200_000_000L || readBytes >= 32_768) {
            delivery.record(spec.uri.toString(), readBytes, (readNanos / 1_000_000L).coerceAtLeast(1L),
                android.os.SystemClock.elapsedRealtime())
            readBytes = 0L
            readNanos = 0L
        }
        position += count
        return count
    }

    override fun close() {
        request = null
        http.close()
    }

    private companion object {
        val RANGE = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)", RegexOption.IGNORE_CASE)
    }
}
