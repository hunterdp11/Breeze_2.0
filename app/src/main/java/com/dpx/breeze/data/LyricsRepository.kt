package com.dpx.breeze.data

import android.content.Context
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class LyricsRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val okHttpClient: OkHttpClient,
    private val innerTubeClient: InnerTubeClient
) {
    private val prefs = context.getSharedPreferences("breeze_lyrics_v2", Context.MODE_PRIVATE)
    private fun usableCache(data: LyricsData, duration: Double): Boolean {
        if (duration > 0 && data.durationSec > 0 && abs(data.durationSec - duration) > 3.0) return false
        return !data.hasSynced || LyricChecks.usableTiming(data.syncedLyrics.orEmpty(), duration, data.durationSec)
    }

    private val memoryCache = ConcurrentHashMap<String, LyricsData>()

    fun getCachedLyrics(
        trackName: String,
        artistName: String,
        durationSeconds: Double,
        videoId: String?
    ): LyricsData? {
        val key = buildCacheKey(artistName, trackName, videoId)

        memoryCache[key]?.let { mem ->
            if (usableCache(mem, durationSeconds)) {
                return mem
            }
        }

        val raw = prefs.getString(key, null) ?: return null
        return try {
            val parsed = decodeLyrics(JSONObject(raw))
            if (!usableCache(parsed, durationSeconds)) {
                return null
            }
            memoryCache[key] = parsed
            parsed
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getLyrics(
        videoId: String?,
        trackName: String,
        artistName: String,
        durationSeconds: Double,
        forceNetwork: Boolean = false,
        onPreview: suspend (LyricsData) -> Unit = {}
    ): LyricsData? = withContext(Dispatchers.IO) {
        var cleanTitle = TrackMetadata.cleanTitle(trackName)
        var cleanArtist = TrackMetadata.cleanArtist(artistName)
        if ((cleanArtist.isBlank() || cleanArtist.equals("unknown artist", true) || cleanArtist.equals("youtube", true)) &&
            trackName.contains(" - ")
        ) {
            val parts = trackName.split(" - ")
            cleanArtist = TrackMetadata.cleanArtist(parts[0])
            cleanTitle = TrackMetadata.cleanTitle(parts.drop(1).joinToString(" - "))
        }
        // Metadata cleanup removes edition suffixes that matter for lyric timing.
        val edition = versionMarker.findAll(norm(trackName)).map { it.value }
            .filter { it !in norm(cleanTitle).split(' ') }.distinct().joinToString(" ")
        if (edition.isNotBlank()) cleanTitle = "$cleanTitle $edition"
        val key = buildCacheKey(artistName, trackName, videoId)

        val cached = getCachedLyrics(trackName, artistName, durationSeconds, videoId)
        if (!forceNetwork && cached != null && (cached.hasSynced || cached.instrumental)) return@withContext cached

        var recordingFallback: LyricsData? = null
        val fetched = withTimeoutOrNull(9_000L) {
            val referenceReady = kotlinx.coroutines.CompletableDeferred<String?>()
            val official = async {
                withTimeoutOrNull(4_500L) {
                    videoId?.takeIf(TrackMetadata::isValidVideoId)?.let {
                        runCatching { innerTubeClient.fetchYtmLyrics(it) }.getOrNull()
                    }
                }
            }
            // Providers disagree on line breaks, punctuation and the Unicode form of nukta.
            fun lyricKey(text: String) = norm(java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC))
                .replace(" ", "").replace("\u093C", "").replace("\u09BC", "")
            suspend fun matchesRecording(candidate: LyricsData): Boolean {
                val reference = referenceReady.await()
                val timed = candidate.syncedLyrics ?: return reference == null
                val lines = LrcParser.parse(timed).filterNot { it.isBlank }
                if (lines.size < 2 || lines.last().startMs <= lines.first().startMs) return false
                if (reference == null) return true
                // A transliteration cannot be compared character by character. Require
                // independent recording evidence before accepting another script.
                if (LyricChecks.crossScript(reference, timed)) {
                    return durationSeconds > 0 && candidate.durationSec > 0 &&
                        abs(candidate.durationSec - durationSeconds) <= 2.0 &&
                        norm(TrackMetadata.cleanTitle(candidate.trackName.orEmpty())) == norm(LyricChecks.searchTitle(cleanTitle)) &&
                        cleanArtist.isNotBlank() && !TrackMetadata.isRecordLabel(cleanArtist) &&
                        norm(cleanArtist.split(artistSeparator).first()) in candidate.artistName.orEmpty()
                            .split(artistSeparator).map(::norm)
                }
                val samples = lines.asSequence().map { lyricKey(it.text) }
                    .filter { it.length >= 6 }.distinct().take(12).toList()
                if (samples.size < 2) return false
                if (samples.count { it in reference } * 2 >= samples.size) return true
                // Small spelling differences can affect every line. Require at least half
                // the distinct eight-character phrases to match the official recording.
                val phrases = samples.flatMap { it.windowed(8, 4) }.distinct()
                return phrases.size >= 8 && phrases.count { it in reference } * 2 >= phrases.size
            }

            // Overlap lookup with the recording-specific request. Hold other results
            // until we can compare them against the official text.
            val lrcJob = async { fetchLrclibBest(cleanTitle, cleanArtist, durationSeconds, ::matchesRecording) }
            val neteaseJob = async {
                kotlinx.coroutines.delay(120)
                fetchNeteaseLyrics(cleanTitle, cleanArtist, durationSeconds)?.takeIf { matchesRecording(it) }
            }
            val kugouJob = async {
                kotlinx.coroutines.delay(350)
                fetchKugouLyrics(cleanTitle, cleanArtist, durationSeconds)?.takeIf {
                    validateStrict(it, cleanTitle, cleanArtist, durationSeconds) && matchesRecording(it)
                }
            }
            val pending = mutableListOf(lrcJob, neteaseJob, kugouJob)
            val ytmPair = official.await()
            val timed = ytmPair?.first
            if (!timed.isNullOrBlank() && LyricChecks.usableTiming(timed, durationSeconds)) {
                pending.forEach { it.cancel() }
                return@withTimeoutOrNull LyricsData(trackName = cleanTitle, artistName = cleanArtist,
                    durationSec = durationSeconds, syncedLyrics = timed, source = "YouTube Music")
            }
            val officialText = ytmPair?.second?.takeIf { it.isNotBlank() }
                ?: timed?.let { LrcParser.parse(it).filterNot { line -> line.isBlank }
                    .joinToString("\n") { line -> line.text }.ifBlank { null } }
                ?: cached?.takeIf { it.source == "YouTube Music" }?.plainLyrics
            referenceReady.complete(officialText?.let(::lyricKey)?.takeIf { it.isNotBlank() })
            val officialPlain = officialText?.let {
                LyricsData(trackName = cleanTitle, artistName = cleanArtist, durationSec = durationSeconds,
                    plainLyrics = it, source = "YouTube Music")
            }
            fun matchesOfficialScript(candidateText: String?): Boolean {
                val ref = officialText ?: return true
                val cand = candidateText ?: return false
                return !LyricChecks.crossScript(ref, cand)
            }
            var previewedScriptText: String? = null
            recordingFallback = officialPlain
            if (officialPlain != null && cached == null && pending.none { it.isCompleted }) {
                previewedScriptText = officialPlain.plainLyrics
                onPreview(officialPlain)
            }
            var plain = officialPlain
            try {
                while (pending.isNotEmpty()) {
                    val completed = kotlinx.coroutines.selects.select {
                        for (job in pending) job.onAwait { job }
                    }
                    pending.remove(completed)
                    val lyrics = completed.await() ?: continue
                    val candMatchesOfficial = matchesOfficialScript(lyrics.syncedLyrics)
                    if (lyrics.hasWordSync && candMatchesOfficial) return@withTimeoutOrNull lyrics
                    if (lyrics.hasSynced) {
                        val prevMatchesOfficial = recordingFallback?.hasSynced == true &&
                            matchesOfficialScript(recordingFallback?.syncedLyrics)
                        val shouldReplace = when {
                            recordingFallback?.hasSynced != true -> true
                            candMatchesOfficial && !prevMatchesOfficial -> true
                            !candMatchesOfficial && prevMatchesOfficial -> false
                            completed == neteaseJob -> true
                            completed == lrcJob && recordingFallback?.source?.contains("KuGou", true) == true -> true
                            else -> false
                        }
                        if (shouldReplace) {
                            recordingFallback = lyrics
                        }
                        // Return early on NetEase only when its script matches the official lyrics
                        // (or no alternative provider is still running).
                        if (completed == neteaseJob && (candMatchesOfficial || lrcJob !in pending)) {
                            return@withTimeoutOrNull recordingFallback
                        }
                        val previewText = lyrics.syncedLyrics.orEmpty()
                        val scriptMatchesPreview = previewedScriptText == null ||
                            !LyricChecks.crossScript(previewedScriptText!!, previewText)
                        val waitForNetease = officialText == null && completed == lrcJob && neteaseJob in pending
                        if (recordingFallback === lyrics && candMatchesOfficial && scriptMatchesPreview && !waitForNetease) {
                            previewedScriptText = previewText
                            onPreview(lyrics)
                        }
                    } else if (plain == null && lyrics.hasAnyLyrics) {
                        plain = lyrics
                        if (recordingFallback == null) {
                            recordingFallback = lyrics
                            previewedScriptText = lyrics.plainLyrics
                            onPreview(lyrics)
                        }
                    }
                }
                recordingFallback ?: plain
            } finally {
                pending.forEach { it.cancel() }
            }
        } ?: recordingFallback

        // A failed refresh or a plain-only response must never replace working timestamps.
        if (fetched == null || (cached?.hasSynced == true && !fetched.hasSynced)) return@withContext cached
        persistLyrics(key, fetched)
        fetched
    }

    private data class Verse(val language: String, val target: String, val text: List<String>)
    private val translationCache = android.util.LruCache<Verse, List<String?>>(180)

    internal suspend fun translateLines(
        lines: List<LyricLine>,
        targetLang: String = "en",
        onProgress: suspend (List<LyricLine>) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val text = lines.map { LyricChecks.clean(it.text) }
        val language = LyricChecks.language(text)
        val output = lines.toMutableList()
        val batches = mutableListOf<MutableList<Int>>()
        var bytes = 0
        for (i in lines.indices) {
            val line = lines[i]
            if (line.isBlank || text[i].isEmpty()) continue
            val size = URLEncoder.encode(text[i], "UTF-8").length + 12
            if (size > 4400) continue
            val last = batches.lastOrNull()?.lastOrNull()
            if (last == null || i != last + 1 || bytes + size > 4400 || batches.last().size >= 6 ||
                line.startMs - (lines[last].endMs ?: lines[last].startMs) > 8500L) {
                batches.add(mutableListOf())
                bytes = 0
            }
            batches.last().add(i)
            bytes += size
        }

        suspend fun request(query: String, source: String): Pair<String, List<Pair<String, String>>>? {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$source&tl=$targetLang&dt=t&q=$encoded"
            val body = okHttpClient.lyricsBody(Request.Builder().url(url).build()) ?: return null
            val response = runCatching { JSONArray(body) }.getOrNull() ?: return null
            val segments = response.optJSONArray(0) ?: return null
            return response.optString(2) to (0 until segments.length()).mapNotNull { i ->
                val part = segments.optJSONArray(i) ?: return@mapNotNull null
                if (part.isNull(0) || part.isNull(1)) null else part.optString(1) to part.optString(0)
            }
        }

        suspend fun translate(batch: List<Int>): Boolean {
            if (batch.all { !lines[it].translation.isNullOrBlank() }) return false
            val verse = Verse(language, targetLang, batch.map { text[it] })
            val cached = translationCache.get(verse)
            var sameLanguage = false
            val values = cached ?: run {
                val reply = request(verse.text.joinToString(" <br> "), language)
                sameLanguage = reply?.first == targetLang && language == "auto"
                val joined = reply?.let { LyricChecks.contextual(verse.text, it.second) }
                val translated = if (joined != null && (joined.any { it != null } || sameLanguage)) joined
                else {
                    val fallback = request(verse.text.joinToString("\n"), "auto") ?: return false
                    sameLanguage = fallback.first == targetLang
                    val mapped = LyricChecks.align(verse.text, fallback.second).toMutableMap()
                    // A merged response can still hide a short line. Only retry
                    // missing text, with the language detected for the verse.
                    if (!sameLanguage && verse.text.size > 1) {
                        val source = fallback.first.takeIf { it.matches(Regex("[a-z]{2,3}")) } ?: language
                        verse.text.distinct().filter { it !in mapped && it.any(Char::isLetter) }
                            .take(2).forEach { line ->
                                val single = request(line, source) ?: return@forEach
                                mapped.putAll(LyricChecks.align(listOf(line), single.second))
                            }
                    }
                    verse.text.map { mapped[it] }
                }
                if (translated.all { it != null }) translationCache.put(verse, translated)
                translated
            }
            for ((index, row) in batch.withIndex()) {
                val value = values[index] ?: continue
                if (lines[row].translation.isNullOrBlank()) {
                    output[row] = lines[row].copy(translation = value).also { it.resolvedWords }
                }
            }
            return sameLanguage
        }

        var same = 0
        var completed = 0
        withTimeoutOrNull(12_000L) {
            for (pair in batches.chunked(2)) {
                val jobs = pair.map { batch -> async { translate(batch) } }
                for (job in jobs) if (job.await()) same++
                completed += pair.size
                onProgress(output.toList())
            }
        }
        // A slower companion request may have timed out after its partner finished.
        if (completed < batches.size) onProgress(output.toList())
        completed > 0 && same == batches.size
    }

    private suspend fun fetchNeteaseLyrics(
        title: String,
        artist: String,
        durationSeconds: Double
    ): LyricsData? {
        return try {
            val q = if (artist.isNotBlank()) "$title $artist" else title
            val url = "https://music.163.com/api/cloudsearch/pc?s=${URLEncoder.encode(q, "UTF-8")}&type=1&offset=0&limit=5"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .header("Referer", "https://music.163.com/")
                .build()
            val bodyStr = okHttpClient.lyricsBody(req) ?: return null
            val songs = JSONObject(bodyStr).optJSONObject("result")?.optJSONArray("songs") ?: return null

            var bestSong: JSONObject? = null
            var bestScore = Int.MAX_VALUE
            for (i in 0 until songs.length()) {
                val s = songs.optJSONObject(i) ?: continue
                val sDur = s.optDouble("dt", 0.0) / 1000.0
                val sName = s.optString("name")
                val arArr = s.optJSONArray("ar")
                val sArtists = buildString {
                    if (arArr != null) {
                        for (j in 0 until arArr.length()) {
                            if (j > 0) append(", ")
                            append(arArr.optJSONObject(j)?.optString("name").orEmpty())
                        }
                    }
                }
                val candidate = LyricsData(
                    id = s.optLong("id"),
                    trackName = sName,
                    artistName = sArtists,
                    durationSec = sDur
                )
                if (!validateStrict(candidate, title, artist, durationSeconds)) continue
                val score = rankCandidate(candidate, title, artist, durationSeconds)
                if (score < bestScore) {
                    bestScore = score
                    bestSong = s
                }
            }

            val chosen = bestSong ?: return null
            val songId = chosen.optLong("id")
            if (songId <= 0L) return null

            val lyrReq = Request.Builder()
                .url("https://music.163.com/api/song/lyric?id=$songId&lv=1&kv=1&tv=1&rv=1&yv=1")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .header("Referer", "https://music.163.com/")
                .build()
            val lyrBody = okHttpClient.lyricsBody(lyrReq) ?: return null
            val lyrJson = JSONObject(lyrBody)
            val yrcStr = lyrJson.optJSONObject("yrc")?.optString("lyric")?.takeIf { it.isNotBlank() }
            val lrcStr = yrcStr ?: lyrJson.optJSONObject("lrc")?.optString("lyric")?.takeIf { it.isNotBlank() }
            val romaStr = lyrJson.optJSONObject("romalrc")?.optString("lyric")?.takeIf { it.isNotBlank() }
            val transStr = lyrJson.optJSONObject("tlyric")?.optString("lyric")
                ?.takeIf { it.isNotBlank() && !Regex("""[\u4e00-\u9fff]""").containsMatchIn(it) }

            if (lrcStr.isNullOrBlank()) return null
            val cDur = chosen.optDouble("dt", 0.0) / 1000.0
            val candidate = LyricsData(
                id = songId,
                trackName = chosen.optString("name", title),
                artistName = artist,
                albumName = chosen.optJSONObject("al")?.optString("name"),
                durationSec = if (cDur > 0) cDur else durationSeconds,
                syncedLyrics = lrcStr,
                romajiLyrics = romaStr,
                translationLyrics = transStr,
                source = if (yrcStr != null) "Studio (NetEase YRC)" else "Studio (NetEase)"
            )
            if (!validateStrict(candidate, title, artist, durationSeconds)) return null
            candidate
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchKugouLyrics(
        title: String,
        artist: String,
        durationSeconds: Double
    ): LyricsData? {
        return try {
            val q = if (artist.isNotBlank()) "$title $artist" else title
            val searchReq = Request.Builder()
                .url("https://msearch.kugou.com/api/v3/search/song?format=json&keyword=${URLEncoder.encode(q, "UTF-8")}&page=1&pagesize=4")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            val searchBody = okHttpClient.lyricsBody(searchReq) ?: return null
            val info = JSONObject(searchBody).optJSONObject("data")?.optJSONArray("info") ?: return null

            var bestSong: JSONObject? = null
            var bestScore = Int.MAX_VALUE
            for (i in 0 until info.length()) {
                val s = info.optJSONObject(i) ?: continue
                val cand = LyricsData(
                    trackName = s.optString("songname"),
                    artistName = s.optString("singername"),
                    durationSec = s.optDouble("duration", 0.0)
                )
                if (!validateStrict(cand, title, artist, durationSeconds)) continue
                val score = rankCandidate(cand, title, artist, durationSeconds)
                if (score < bestScore) {
                    bestScore = score
                    bestSong = s
                }
            }
            val chosen = bestSong ?: return null
            val hash = chosen.optString("hash").takeIf { it.isNotBlank() } ?: return null
            val durMs = if (durationSeconds > 0) (durationSeconds * 1000).toLong() else (chosen.optLong("duration") * 1000L)

            val candReq = Request.Builder()
                .url("https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=${URLEncoder.encode(title, "UTF-8")}&duration=$durMs&hash=$hash")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            val candBody = okHttpClient.lyricsBody(candReq) ?: return null
            val candidates = JSONObject(candBody).optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val cand = candidates.optJSONObject(0) ?: return null
            val candId = cand.optString("id").takeIf { it.isNotBlank() } ?: return null
            val accessKey = cand.optString("accesskey").takeIf { it.isNotBlank() } ?: return null

            val dlReq = Request.Builder()
                .url("https://krcs.kugou.com/download?ver=1&client=mobi&id=$candId&accesskey=$accessKey&fmt=lrc&charset=utf8")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            val dlBody = okHttpClient.lyricsBody(dlReq) ?: return null
            val b64 = JSONObject(dlBody).optString("content")
            if (b64.isBlank()) return null
            val decodedBytes = Base64.decode(b64, Base64.DEFAULT)
            if (decodedBytes.size >= 4 &&
                decodedBytes[0] == 'k'.code.toByte() &&
                decodedBytes[1] == 'r'.code.toByte() &&
                decodedBytes[2] == 'c'.code.toByte()
            ) {
                return null
            }
            val lrcStr = LrcParser.cleanRawText(String(decodedBytes, Charsets.UTF_8))
            if (lrcStr.isBlank() || looksGarbled(lrcStr)) return null
            if (LrcParser.parse(lrcStr).count { !it.isBlank } < 2) return null

            LyricsData(
                id = candId.toLongOrNull() ?: 0L,
                trackName = chosen.optString("songname", title),
                artistName = chosen.optString("singername", artist),
                durationSec = chosen.optDouble("duration", 0.0),
                syncedLyrics = lrcStr,
                source = "Studio (KuGou)"
            )
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchLrclibBest(
        title: String,
        artist: String,
        durationSeconds: Double,
        matchesRecording: suspend (LyricsData) -> Boolean
    ): LyricsData? {
        // Album editions and scripts often have separate entries for the same artist.
        // Check each recording before ranking, so an incompatible top hit cannot hide a timed match.
        val baseTitle = LyricChecks.searchTitle(title)
        val albumHint = LyricChecks.albumHint(title)?.let(::norm)
        val encodedTitle = URLEncoder.encode(baseTitle, "UTF-8")
        val urls = buildList {
            if (artist.isNotBlank()) {
                val lead = artist.split(artistSeparator).first().trim()
                add("track_name=$encodedTitle&artist_name=" + URLEncoder.encode(lead, "UTF-8"))
            }
            add("track_name=$encodedTitle")
            if (artist.isNotBlank()) add("q=" + URLEncoder.encode("$title $artist", "UTF-8"))
        }
        val seen = HashSet<Long>()
        var fallback: LyricsData? = null
        for (query in urls) {
            val request = Request.Builder()
                .url("https://lrclib.net/api/search?$query")
                .header("User-Agent", "Breeze/1.1 (Android)")
                .build()
            val body = okHttpClient.lyricsBody(request) ?: continue
            val array = runCatching { JSONArray(body) }.getOrNull() ?: continue
            val candidates = (0 until array.length()).mapNotNull { decodeLrclibObject(array.optJSONObject(it)) }
                .filter { candidate ->
                    seen.add(candidate.id) && (albumHint == null ||
                        albumHint in norm(candidate.albumName.orEmpty() + " " + candidate.trackName.orEmpty())) &&
                        validateStrict(candidate, baseTitle, artist, durationSeconds)
                }
                .map { it to rankCandidate(it, baseTitle, artist, durationSeconds) }
                .filter { it.second <= 85 }
                .sortedBy { it.second }
            for ((candidate, _) in candidates) {
                if (!matchesRecording(candidate)) continue
                if (candidate.hasSynced) return candidate
                if (fallback == null && candidate.hasAnyLyrics) fallback = candidate
            }
        }
        return fallback
    }

    private fun decodeLrclibObject(obj: JSONObject?): LyricsData? {
        if (obj == null || !obj.has("id")) return null
        return LyricsData(
            id = obj.optLong("id", 0L),
            trackName = obj.optString("trackName").takeIf { it.isNotBlank() },
            artistName = obj.optString("artistName").takeIf { it.isNotBlank() },
            albumName = obj.optString("albumName").takeIf { it.isNotBlank() },
            durationSec = obj.optDouble("duration", 0.0),
            instrumental = obj.optBoolean("instrumental", false),
            plainLyrics = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" },
            syncedLyrics = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" },
            source = "LRCLIB"
        )
    }

    private fun validateStrict(
        candidate: LyricsData,
        title: String,
        artist: String,
        durationSeconds: Double
    ): Boolean {
        val candDur = candidate.durationSec
        if (durationSeconds > 0.0 && candDur > 0.0 && abs(candDur - durationSeconds) > 3.0) {
            return false
        }
        if (candidate.hasSynced && !LyricChecks.usableTiming(
                candidate.syncedLyrics.orEmpty(), durationSeconds, candDur)) return false

        val cTitle = norm(candidate.trackName.orEmpty())
        val wTitle = norm(title)
        if (wTitle.isBlank() || cTitle.isBlank()) return false
        if (cTitle != wTitle) {
            // Require a complete title phrase, never just one shared word.
            val shorter = if (cTitle.length < wTitle.length) cTitle else wTitle
            val longer = if (shorter == cTitle) wTitle else cTitle
            if (" $shorter " !in " $longer ") return false
            if (versionMarker.containsMatchIn(longer.replaceFirst(shorter, ""))) return false
        }

        val cArtist = norm(candidate.artistName.orEmpty())
        val wArtist = norm(artist)
        if (wArtist.isNotBlank() && wArtist != "unknown artist" && wArtist != "youtube" &&
            !TrackMetadata.isRecordLabel(artist)
        ) {
            val performers = artist.split(artistSeparator).map(::norm).filter { it.isNotBlank() }
            val credited = TrackMetadata.cleanArtist(candidate.artistName.orEmpty())
                .split(artistSeparator).map(::norm)
            if (cArtist != wArtist && performers.firstOrNull().orEmpty() !in credited) return false
        }
        return true
    }

    private fun rankCandidate(
        candidate: LyricsData,
        title: String,
        artist: String,
        durationSeconds: Double
    ): Int {
        var score = 0
        val cTitle = norm(candidate.trackName.orEmpty())
        val cArtist = norm(candidate.artistName.orEmpty())
        val wTitle = norm(title)
        val wArtist = norm(artist)

        when {
            cTitle == wTitle -> {}
            cTitle.contains(wTitle) || wTitle.contains(cTitle) -> score += 8
            else -> score += 90
        }

        if (wArtist.isNotEmpty()) {
            when {
                cArtist == wArtist -> {}
                cArtist.contains(wArtist) || wArtist.contains(cArtist) -> score += 6
                else -> {
                    val words = wArtist.split(' ').filter { it.length > 2 }
                    score += if (words.any { cArtist.contains(it) }) 20 else 70
                }
            }
        }

        // Last lyric time excludes the instrumental outro.
        val effDur = candidate.durationSec
        if (durationSeconds > 0.0 && effDur > 0.0) {
            val drift = abs(effDur - durationSeconds)
            score += when {
                drift > 14.0 -> 200
                drift <= 3.0 -> -15
                else -> (drift * 3.0).toInt()
            }
        }

        if (TrackMetadata.cleanTitle(candidate.trackName.orEmpty()).let(::norm) == wTitle) score -= 8
        if (candidate.hasSynced) score -= 15 else if (candidate.hasAnyLyrics && !candidate.instrumental) score += 15
        if (candidate.instrumental) score += 20
        return score
    }

    private fun persistLyrics(key: String, lyrics: LyricsData) {
        memoryCache[key] = lyrics
        val obj = JSONObject().apply {
            put("id", lyrics.id)
            put("trackName", lyrics.trackName)
            put("artistName", lyrics.artistName)
            put("albumName", lyrics.albumName)
            put("durationSec", lyrics.durationSec)
            put("instrumental", lyrics.instrumental)
            put("plainLyrics", lyrics.plainLyrics)
            put("syncedLyrics", lyrics.syncedLyrics)
            put("romajiLyrics", lyrics.romajiLyrics)
            put("translationLyrics", lyrics.translationLyrics)
            put("source", lyrics.source)
        }
        prefs.edit().putString(key, obj.toString()).apply()
    }

    private fun decodeLyrics(obj: JSONObject): LyricsData = LyricsData(
        id = obj.optLong("id", 0L),
        trackName = obj.optString("trackName").takeIf { it.isNotBlank() },
        artistName = obj.optString("artistName").takeIf { it.isNotBlank() },
        albumName = obj.optString("albumName").takeIf { it.isNotBlank() },
        durationSec = obj.optDouble("durationSec", 0.0),
        instrumental = obj.optBoolean("instrumental", false),
        plainLyrics = obj.optString("plainLyrics").takeIf { it.isNotBlank() },
        syncedLyrics = obj.optString("syncedLyrics").takeIf { it.isNotBlank() },
        romajiLyrics = obj.optString("romajiLyrics").takeIf { it.isNotBlank() },
        translationLyrics = obj.optString("translationLyrics").takeIf { it.isNotBlank() },
        source = obj.optString("source").takeIf { it.isNotBlank() }
    )

    private fun looksGarbled(text: String): Boolean {
        if (text.contains('\uFFFD')) return true
        val sample = text.take(400)
        var weirdCount = 0
        for (ch in sample) {
            val code = ch.code
            if (code in 1..8 || code in 14..31) weirdCount++
        }
        return weirdCount > 3
    }

    private fun buildCacheKey(artist: String, title: String, videoId: String?): String {
        if (!videoId.isNullOrBlank()) return "recording_v2_$videoId"
        val raw = "${artist.trim().lowercase()}|${title.trim().lowercase()}"
        val slug = raw.replace(Regex("""[^\p{L}\p{N}]+"""), "_").trim('_')
        val hash = raw.hashCode().toUInt().toString(16)
        return if (slug.isEmpty()) "lyr_$hash" else "${slug}_$hash"
    }

    private val artistSeparator = Regex("""\s*(?:[,;&/|\u3001\u2022\u00b7]| (?:feat\.?|ft\.?|and|x) )\s*""", RegexOption.IGNORE_CASE)
    private val versionMarker = Regex("""\b(live|remix|acoustic|cover|karaoke|instrumental|slowed|sped|reverb|nightcore)\b""")

    private fun norm(s: String): String =
        s.lowercase().replace(Regex("""[^\p{L}\p{M}\p{N}]+"""), " ").trim()
}

internal suspend fun OkHttpClient.lyricsBody(request: Request): String? = suspendCancellableCoroutine { continuation ->
    val call = newCall(request)
    call.timeout().timeout(4, java.util.concurrent.TimeUnit.SECONDS)
    continuation.invokeOnCancellation { call.cancel() }
    call.enqueue(object : okhttp3.Callback {
        override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
            continuation.resume(null)
        }
        override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
            val body = try {
                response.use { if (it.isSuccessful) it.body?.string() else null }
            } catch (_: java.io.IOException) { null }
            continuation.resume(body)
        }
    })
}
