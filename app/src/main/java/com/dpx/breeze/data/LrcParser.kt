package com.dpx.breeze.data

import kotlin.math.abs
import kotlin.math.roundToLong

object LrcParser {

    private val tagPattern = Regex("""\[([^\]]+)\]""")
    private val wordTagPattern = Regex("""<([^>]+)>([^<]*)""")
    private val yrcLinePattern = Regex("""^\[(\d+),(\d+)\](.*)$""")
    private val yrcWordPattern = Regex("""\((\d+),(\d+),\d+\)(.*?)(?=\(\d+,\d+,\d+\)|$)""")
    private val offsetPattern = Regex("""\[offset:\s*([+-]?\d+)\s*\]""", RegexOption.IGNORE_CASE)
    private val timePattern = Regex("""^\d{1,2}:\d{2}(?::\d{2})?(?:\.\d{1,3})?$""")
    private val metaTagPattern = Regex("""^\[[a-zA-Z\u4e00-\u9fa5]{2,}:.*\]$""")
    private val htmlTagPattern = Regex("""<[^>]+>""")
    private val pBlockPattern = Regex("""<p\b([^>]*)>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val pBeginPattern = Regex("""begin="([^"]+)"""")
    private val pEndPattern = Regex("""end="([^"]+)"""")
    private val spanPattern = Regex(
        """<span\b[^>]*begin="([^"]+)"\s*end="([^"]+)"[^>]*>(.*?)</span>""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )
    private val combiningMarkPattern = Regex(
        """^[\u0300-\u036F\u0900-\u0903\u093A-\u094F\u0951-\u0957\u0962-\u0963\u0981-\u0983\u09BC-\u09CD\u200C-\u200D]"""
    )
    private val numericEntityPattern = Regex("""&#(\d+);""")
    private val hexEntityPattern = Regex("""&#x([0-9a-fA-F]+);""")

    // Some providers timestamp the entire production roster, including instrument names.
    private val providerLabel = Regex("""^[\u3400-\u9fff][\u3400-\u9fff /&+()]{0,18}[:\uFF1A]\s*[a-z]""")

    private val creditPrefixes = listOf(
        Regex("""^written\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^lyrics?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^composed?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^produced?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^arranged?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^mixed?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^mastered?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^recorded?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^performed?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^synced?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^lrc\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^translated?\s*by\b""", RegexOption.IGNORE_CASE),
        Regex("""^(?:song(?: title)?|artist(?:s)?|title|album(?: name)?|movie|film|track(?: name)?|music(?: director| label| by)?|singers?|vocals?|backing\s+vocals?|background\s+vocals?|choir|lyrics?|writers?|composers?|lyricists?|producers?|co-?writers?|co-?producers?|executive\s+producers?|vocal\s+producers?|arrangers?|engineers?|performers?|musicians?|mix(?:ed|ing|ers?)?|master(?:ed|ing|ers?)?|record(?:ed|ing)?|label|record\s+label|copyright|publisher|license[ds]?|courtesy(?:\s+of)?|source|credits?|isrc|released|director|starring|audio|video|original(?:ly)?|cover(?:ed)?|keyboards?|synth(?:esizer)?s?|programming|editing|percussion|flute|violin|cello|horns?|brass|saxophone|guitars?|drums?|piano|bass|strings?|feat(?:uring)?\.?)\s*[:：]""", RegexOption.IGNORE_CASE),
        Regex("""^(?:co-?)?(?:written|composed|produced|arranged|mixed|mastered|recorded|performed|sung|synced|translated)\s+by\b""", RegexOption.IGNORE_CASE),
        Regex("""^(?:album(?: name)?|movie|film|music label|record label)\s+[-–—]\s+""", RegexOption.IGNORE_CASE),
        Regex("""^(?:作\s*[词曲詞]|编\s*曲|編\s*曲|制\s*作人|监\s*制|混\s*音|网\s*易\s*云|酷\s*狗|qq\s*音\s*乐)"""),
        Regex("""^(?:专辑|專輯|歌手|歌曲|歌名|所属专辑)\s*[-:：《]"""),
        Regex("""^[㐀-鿿 A-Za-z0-9/&+()]{0,16}(?:词|詞|曲|唱|音|作|发行|策划|乐器|吉他|钢琴|鼓|弦乐|和声|母带|版权|贝斯|工程师|合成器|长笛|人声|小提琴|中提琴|大提琴|名称|编程|键盘|乐团|音乐|出品|马斯特|采样|配器|出版|制片人|发布)\s*[:：]""")
    )

    fun parse(
        synced: String,
        romaji: String? = null,
        translation: String? = null
    ): List<LyricLine> {
        val cleaned = cleanRawText(synced)
        if (cleaned.isBlank()) return emptyList()
        if (cleaned.contains("<tt") || cleaned.contains("<p") || cleaned.contains("xmlns:itunes")) {
            return parseTtml(cleaned)
        }
        return parseMultiTrack(cleaned, romaji = romaji?.let(::cleanRawText), translation = translation?.let(::cleanRawText))
    }

    fun parsePlain(plain: String): List<LyricLine> {
        val cleaned = cleanRawText(plain)
        if (cleaned.isBlank()) return emptyList()
        val rows = cleaned.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !isCreditOrMetadataText(it) }
            .mapIndexed { idx, line ->
                LyricLine(
                    startMs = idx.toLong() * 1000L,
                    text = line,
                    isBlank = false
                )
            }
        return originalRows(rows, timed = false)
    }

    private fun String.hasHan() = any { it in '\u3400'..'\u9fff' }

    // Some sources interleave a second timed transcript into the primary track.
    // Separate repeated pairs before calculating end times, or duplicate timestamps
    // truncate the original words and make the translation the active line.
    private fun originalRows(rows: List<LyricLine>, timed: Boolean): List<LyricLine> {
        if (rows.size < 4 || rows.none { it.text.hasHan() }) return rows
        val paired = BooleanArray(rows.size)
        var han = 0
        var originals = 0
        var pairs = 0
        var simultaneous = 0
        var previous: LyricLine? = null
        val startsWithHan = rows.firstOrNull { !it.isBlank }?.text?.hasHan() == true
        for ((i, row) in rows.withIndex()) {
            if (row.isBlank) continue
            if (row.text.any { it in '\u3040'..'\u30ff' || it in '\uac00'..'\ud7af' }) return rows
            if (!row.text.hasHan()) {
                previous = row.takeIf { it.text.any(Char::isLetter) }
                if (previous != null) originals++
                continue
            }
            han++
            val source = previous
            previous = null
            if (source == null || row.hasExactWords && !source.hasExactWords) continue
            paired[i] = true
            pairs++
            if (timed && row.startMs - source.startMs in 0L..200L) simultaneous++
        }
        val aligned = simultaneous >= 2 && simultaneous * 5 >= han * 4
        val alternating = !startsWithHan && pairs >= 4 && pairs * 5 >= maxOf(originals, han) * 4
        if (!aligned && !alternating) return rows
        return rows.filterIndexed { index, _ -> !paired[index] }
    }

    fun cleanRawText(raw: String): String {
        if (raw.isEmpty()) return ""
        var text = raw
            .replace("\uFEFF", "")
            .replace("\uFFFD", "")
            .replace(Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F]"""), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
        text = numericEntityPattern.replace(text) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null && cp in 32..0x10FFFF) String(Character.toChars(cp)) else ""
        }
        text = hexEntityPattern.replace(text) { m ->
            val cp = m.groupValues[1].toIntOrNull(16)
            if (cp != null && cp in 32..0x10FFFF) String(Character.toChars(cp)) else ""
        }
        return text
    }

    private fun parseTtml(ttml: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (p in pBlockPattern.findAll(ttml)) {
            val attrs = p.groupValues[1]
            val body = p.groupValues[2]
            val lineStart = pBeginPattern.find(attrs)?.groupValues?.getOrNull(1)?.let(::parseTtmlTimestampMs) ?: 0L
            val lineEnd = pEndPattern.find(attrs)?.groupValues?.getOrNull(1)?.let(::parseTtmlTimestampMs)

            val words = mutableListOf<LyricWord>()
            for (sm in spanPattern.findAll(body)) {
                val wStart = parseTtmlTimestampMs(sm.groupValues[1])
                val wEnd = parseTtmlTimestampMs(sm.groupValues[2])
                val wText = htmlTagPattern.replace(sm.groupValues[3], "")
                words.add(LyricWord(text = wText, startMs = wStart, endMs = wEnd))
            }

            val text = cleanRawText(htmlTagPattern.replace(body, "")).trim()
            if (isCreditOrMetadataText(text)) continue
            lines.add(
                LyricLine(
                    startMs = lineStart,
                    endMs = lineEnd,
                    text = text,
                    isBlank = text.isEmpty(),
                    words = clampWordsMonotonic(repairLyricWords(words), lineStart, lineEnd)
                )
            )
        }
        lines.sortBy { it.startMs }
        return originalRows(lines, timed = true)
    }

    private fun parseTtmlTimestampMs(s: String): Long {
        val clean = s.trim()
        if (clean.contains(':')) {
            val parts = clean.split(':')
            return when (parts.size) {
                3 -> {
                    val h = parts[0].toLongOrNull() ?: 0L
                    val m = parts[1].toLongOrNull() ?: 0L
                    val sec = parts[2].toDoubleOrNull() ?: 0.0
                    h * 3_600_000L + m * 60_000L + (sec.takeIf { it.isFinite() }?.times(1000.0)?.roundToLong() ?: 0L)
                }
                2 -> {
                    val m = parts[0].toLongOrNull() ?: 0L
                    val sec = parts[1].toDoubleOrNull() ?: 0.0
                    m * 60_000L + (sec.takeIf { it.isFinite() }?.times(1000.0)?.roundToLong() ?: 0L)
                }
                else -> 0L
            }
        }
        val units = when {
            clean.endsWith("ms") -> 1.0
            clean.endsWith("m") -> 60_000.0
            clean.endsWith("h") -> 3_600_000.0
            else -> 1000.0
        }
        val number = clean.trimEnd('m', 's', 'h').toDoubleOrNull()?.takeIf { it.isFinite() } ?: return 0L
        return (number * units).roundToLong()
    }

    private fun parseMultiTrack(
        synced: String,
        romaji: String? = null,
        translation: String? = null
    ): List<LyricLine> {
        val mainLines = parseRawLrc(synced)
        if (mainLines.isEmpty()) return mainLines

        val romajiLines = if (!romaji.isNullOrBlank()) parseRawLrc(romaji) else emptyList()
        val transLines = if (!translation.isNullOrBlank()) parseRawLrc(translation) else emptyList()

        return mainLines.map { main ->
            if (main.isBlank) {
                main
            } else {
                val matchedRomaji = main.romaji ?: findClosestLineText(main.startMs, romajiLines)
                val matchedTrans = main.translation ?: findClosestLineText(main.startMs, transLines)
                main.copy(
                    romaji = matchedRomaji?.takeIf { it.isNotBlank() },
                    translation = matchedTrans?.takeIf { it.isNotBlank() && !it.hasHan() && !isCreditOrMetadataText(it) },
                    words = repairLyricWords(main.words)
                )
            }
        }
    }

    private fun parseRawLrc(synced: String): List<LyricLine> {
        val rawParsed = mutableListOf<LyricLine>()
        // LRC offset is global, including when the tag comes after the lyrics.
        // A positive value advances the lyric relative to the playback clock.
        val offsetMs = -(offsetPattern.find(synced)?.groupValues?.get(1)?.toLongOrNull() ?: 0L)

        for (rawLine in synced.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || metaTagPattern.matches(line)) continue

            // Tier A: NetEase YRC line format: [lineStart,lineDur](wordStart,wordDur,0)word
            val yrcMatch = yrcLinePattern.matchEntire(line)
            if (yrcMatch != null) {
                val rawLineStart = yrcMatch.groupValues[1].toLongOrNull() ?: 0L
                val lineDur = yrcMatch.groupValues[2].toLongOrNull() ?: 0L
                val lineStart = (rawLineStart + offsetMs).coerceAtLeast(0L)
                val lineEnd = (lineStart + lineDur).coerceAtLeast(lineStart)
                val content = yrcMatch.groupValues[3]
                val matches = yrcWordPattern.findAll(content).toList()
                val firstStart = matches.firstOrNull()?.groupValues?.get(1)?.toLongOrNull()
                val looksRelative = firstStart != null && firstStart < rawLineStart &&
                    (firstStart == 0L || firstStart < rawLineStart - 250L) &&
                    matches.all { (it.groupValues[1].toLongOrNull() ?: Long.MAX_VALUE) < lineDur }
                val words = mutableListOf<LyricWord>()
                val fullText = StringBuilder()

                for (wm in matches) {
                    val rawWStart = wm.groupValues[1].toLongOrNull() ?: 0L
                    val wDur = (wm.groupValues[2].toLongOrNull() ?: 0L).coerceAtLeast(40L)
                    val wText = wm.groupValues[3]
                    val wStart = ((if (looksRelative) rawLineStart + rawWStart else rawWStart) + offsetMs)
                        .coerceAtLeast(lineStart)
                    val wEnd = (wStart + wDur).coerceAtMost(maxOf(lineEnd, wStart + 40L))
                    words.add(
                        LyricWord(
                            text = wText,
                            startMs = wStart,
                            endMs = wEnd
                        )
                    )
                    fullText.append(wText)
                }

                val lineText = fullText.toString().trim()
                if (isCreditOrMetadataText(lineText)) continue
                rawParsed.add(
                    LyricLine(
                        startMs = lineStart,
                        endMs = lineEnd,
                        text = lineText,
                        isBlank = lineText.isEmpty(),
                        words = clampWordsMonotonic(repairLyricWords(words), lineStart, lineEnd)
                    )
                )
                continue
            }

            // Tier B: Standard & Enhanced LRC
            val tags = tagPattern.findAll(line).toList()
            if (tags.isEmpty()) continue

            val timestamps = mutableListOf<Long>()
            val timeTags = mutableListOf<Pair<MatchResult, Long>>()
            for (tag in tags) {
                val content = tag.groupValues[1].trim()
                if (!timePattern.matches(content)) continue
                parseTimestampMs(content)?.let {
                    val ts = (it + offsetMs).coerceAtLeast(0L)
                    timestamps.add(ts)
                    timeTags.add(tag to ts)
                }
            }
            if (timestamps.isEmpty()) continue

            // Check for inline word timestamps using [mm:ss.xx] delimiters (text exists between tags)
            val hasInlineBracketWords = timeTags.size >= 2 && (0 until timeTags.lastIndex).any { i ->
                line.substring(timeTags[i].first.range.last + 1, timeTags[i + 1].first.range.first).isNotBlank()
            }
            if (hasInlineBracketWords) {
                val inlineWords = mutableListOf<LyricWord>()
                val inlineBuf = StringBuilder()
                for (i in timeTags.indices) {
                    val (match, wStart) = timeTags[i]
                    val nextRangeStart = if (i + 1 < timeTags.size) timeTags[i + 1].first.range.first else line.length
                    val rawSeg = line.substring(match.range.last + 1, nextRangeStart)
                    val segClean = cleanRawText(rawSeg)
                    if (segClean.isEmpty()) continue
                    val nextTs = timeTags.getOrNull(i + 1)?.second
                    inlineWords.add(
                        LyricWord(
                            text = segClean,
                            startMs = wStart,
                            endMs = (nextTs ?: (wStart + 700L)).coerceAtLeast(wStart + 50L)
                        )
                    )
                    inlineBuf.append(segClean)
                }
                val joined = inlineBuf.toString().trim()
                if (!isCreditOrMetadataText(joined)) {
                    rawParsed.add(
                        LyricLine(
                            startMs = timeTags.first().second,
                            text = joined,
                            isBlank = joined.isEmpty(),
                            words = clampWordsMonotonic(repairLyricWords(inlineWords), timeTags.first().second, null)
                        )
                    )
                }
                continue
            }

            var text = line.substring(tags.last().range.last + 1).trim()
            if (text.isEmpty()) {
                text = tagPattern.replace(line, "").trim()
            }

            val words = mutableListOf<LyricWord>()
            if (text.contains('<') && text.contains('>')) {
                val wordMatches = wordTagPattern.findAll(text).toList()
                if (wordMatches.isNotEmpty()) {
                    val cleanWords = mutableListOf<String>()
                    // Preserve any prefix word before the first <mm:ss.xx> tag!
                    val prefixText = text.substring(0, wordMatches.first().range.first)
                    val firstTagStart = wordMatches.firstOrNull()?.let {
                        parseTimestampMs(it.groupValues[1].trim())?.let { ms -> (ms + offsetMs).coerceAtLeast(0L) }
                    }
                    if (prefixText.isNotEmpty()) {
                        cleanWords.add(prefixText)
                        if (firstTagStart != null && firstTagStart > timestamps.first()) {
                            words.add(
                                LyricWord(
                                    text = prefixText,
                                    startMs = timestamps.first(),
                                    endMs = firstTagStart
                                )
                            )
                        }
                    }

                    for (idx in wordMatches.indices) {
                        val wm = wordMatches[idx]
                        val wTimeStr = wm.groupValues[1].trim()
                        val wText = wm.groupValues[2]
                        val wStart = parseTimestampMs(wTimeStr)?.let { (it + offsetMs).coerceAtLeast(0L) }
                        if (wStart != null) {
                            val nextStart = if (idx + 1 < wordMatches.size) {
                                parseTimestampMs(wordMatches[idx + 1].groupValues[1].trim())
                                    ?.let { (it + offsetMs).coerceAtLeast(0L) }
                            } else {
                                null
                            }
                            if (wText.isNotEmpty()) {
                                words.add(
                                    LyricWord(
                                        text = wText,
                                        startMs = wStart,
                                        endMs = (nextStart ?: (wStart + 700L)).coerceAtLeast(wStart + 50L)
                                    )
                                )
                            }
                        }
                        cleanWords.add(wText)
                    }
                    if (cleanWords.isNotEmpty()) {
                        text = cleanWords.joinToString("").trim()
                    }
                }
            }

            val isBlank = text.isEmpty()
            var mainText = if (isBlank) "" else text
            var embeddedTrans: String? = null
            if (!isBlank) {
                when {
                    text.contains(" / ") -> {
                        val parts = text.split(" / ")
                        mainText = parts[0].trim()
                        embeddedTrans = parts.drop(1).joinToString(" / ").trim()
                    }
                    text.contains(" | ") -> {
                        val parts = text.split(" | ")
                        mainText = parts[0].trim()
                        embeddedTrans = parts.drop(1).joinToString(" | ").trim()
                    }
                }
            }

            if (isCreditOrMetadataText(mainText) || isCreditOrMetadataText(text)) continue
            val repairedWords = repairLyricWords(words)

            for (ts in timestamps) {
                rawParsed.add(
                    LyricLine(
                        startMs = ts,
                        text = mainText,
                        translation = embeddedTrans,
                        isBlank = isBlank,
                        words = if (ts == timestamps.first()) repairedWords else {
                            val shift = ts - timestamps.first()
                            repairedWords.map { it.copy(startMs = it.startMs + shift, endMs = it.endMs + shift) }
                        }
                    )
                )
            }
        }

        rawParsed.sortBy { it.startMs }
        val rows = originalRows(rawParsed, timed = true)
        return rows.mapIndexed { idx, current ->
            val end = current.endMs ?: rows.getOrNull(idx + 1)?.startMs
            val fixedWords = if (current.words.isNotEmpty()) {
                clampWordsMonotonic(current.words, current.startMs, end)
            } else {
                current.words
            }
            current.copy(endMs = end, words = fixedWords)
        }
    }

    private fun parseTimestampMs(tag: String): Long? {
        val parts = tag.split(':')
        if (parts.size !in 2..3) return null
        val secParts = parts.last().split('.')
        val seconds = secParts[0].toLongOrNull() ?: return null
        val ms = if (secParts.size > 1) fractionToMs(secParts[1]) else 0L
        return if (parts.size == 2) {
            val mins = parts[0].toLongOrNull() ?: return null
            mins * 60_000L + seconds * 1000L + ms
        } else {
            val hours = parts[0].toLongOrNull() ?: return null
            val mins = parts[1].toLongOrNull() ?: return null
            hours * 3_600_000L + mins * 60_000L + seconds * 1000L + ms
        }
    }

    private fun fractionToMs(fraction: String): Long {
        if (fraction.isEmpty()) return 0L
        return if (fraction.length <= 2) {
            (fraction.padEnd(2, '0').take(2).toLongOrNull() ?: 0L) * 10L
        } else {
            fraction.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        }
    }

    private fun findClosestLineText(targetMs: Long, candidates: List<LyricLine>): String? {
        var best: LyricLine? = null
        var minDiff = 1200L
        for (c in candidates) {
            if (c.isBlank) continue
            val diff = abs(c.startMs - targetMs)
            if (diff < minDiff) {
                minDiff = diff
                best = c
            }
        }
        return best?.text
    }

    private fun clampWordsMonotonic(
        words: List<LyricWord>,
        lineStartMs: Long,
        lineEndMs: Long?
    ): List<LyricWord> {
        if (words.isEmpty()) return words
        val out = ArrayList<LyricWord>(words.size)
        var minStart = lineStartMs
        for (idx in words.indices) {
            val w = words[idx]
            val s = w.startMs.coerceAtLeast(minStart)
            val nextS = words.getOrNull(idx + 1)?.startMs
            val boundary = minOf(nextS?.takeIf { it > s } ?: Long.MAX_VALUE, lineEndMs ?: Long.MAX_VALUE)
            if (s >= boundary) break
            val end = w.endMs.coerceIn(s + 1L, boundary)
            out.add(w.copy(startMs = s, endMs = end))
            minStart = s
        }
        return out
    }

    private fun repairLyricWords(words: List<LyricWord>): List<LyricWord> {
        if (words.isEmpty()) return words
        val result = mutableListOf<LyricWord>()
        for (w in words) {
            if (result.isNotEmpty() && combiningMarkPattern.containsMatchIn(w.text.trimStart())) {
                val prev = result.removeAt(result.lastIndex)
                result.add(
                    LyricWord(
                        text = "${prev.text}${w.text}",
                        startMs = prev.startMs,
                        endMs = w.endMs
                    )
                )
                continue
            }
            if (w.text.isBlank() && w.text != " ") continue
            result.add(w)
        }
        return result
    }

    fun isCreditOrMetadataText(text: String): Boolean {
        val clean = text.trim().trimStart('[', '(', '\u3010', '\uFF08', '\uFEFF', '\u200B').trimStart().lowercase()
        if (clean.isEmpty()) return false
        if (creditPrefixes.any { it.containsMatchIn(clean) }) return true
        if (providerLabel.containsMatchIn(clean) && !clean.substringBefore(':').substringBefore('\uFF1A').endsWith('\u8bf4')) return true
        return clean.contains("http://") ||
            clean.contains("https://") ||
            clean.contains("www.") ||
            clean.contains("music.163.com") ||
            clean.contains("kugou.com") ||
            clean.contains("lrclib.net")
    }

    fun stripLeadingMetadata(
        lines: List<LyricLine>,
        trackTitle: String?,
        artistName: String?
    ): List<LyricLine> {
        if (lines.isEmpty()) return lines
        val cleanTitle = normMeta(TrackMetadata.cleanTitle(trackTitle.orEmpty()))
        val rawArtists = TrackMetadata.cleanArtist(artistName.orEmpty())
            .split(metaArtistSeparator)
            .map(::normMeta)
            .filter { it.length >= 2 }
        var start = 0
        var checked = 0
        while (start < lines.size && checked < 6) {
            val line = lines[start]
            if (line.isBlank) {
                start++
                continue
            }
            if (isCreditOrMetadataText(line.text) || isLeadingTrackHeader(line.text, cleanTitle, rawArtists)) {
                start++
                checked++
                continue
            }
            // Strip a bare title line at the very start only if a credit or title/artist line follows it.
            if (checked == 0 && line.startMs <= 2000L && cleanTitle.isNotEmpty() &&
                normMeta(line.text) == cleanTitle &&
                lines.getOrNull(start + 1)?.let { next ->
                    !next.isBlank && (isCreditOrMetadataText(next.text) || isLeadingTrackHeader(next.text, cleanTitle, rawArtists))
                } == true
            ) {
                start++
                checked++
                continue
            }
            break
        }
        return if (start == 0) lines else lines.subList(start, lines.size)
    }

    private fun isLeadingTrackHeader(
        rawLine: String,
        cleanTitleNorm: String,
        artistNorms: List<String>
    ): Boolean {
        if (cleanTitleNorm.isEmpty() || artistNorms.isEmpty()) return false
        val trimmed = rawLine.trim()
        val parts = headerSeparator.split(trimmed).map(::normMeta).filter { it.isNotEmpty() }
        if (parts.size >= 2) {
            val titleMatch = parts.any { it == cleanTitleNorm || it.startsWith("$cleanTitleNorm ") }
            val artistMatch = parts.any { part -> artistNorms.any { a -> a in part.split(' ') || part == a } }
            if (titleMatch && artistMatch) return true
        }
        val lineNorm = normMeta(trimmed)
        val hasArtist = artistNorms.any { a -> " $a " in " $lineNorm " }
        if (hasArtist && cleanTitleNorm in lineNorm && lineNorm.length <= cleanTitleNorm.length + artistNorms.first().length + 20) {
            return true
        }
        return false
    }

    private val headerSeparator = Regex("""\s+(?:-|–|—|/|\|)\s+""")
    private val metaArtistSeparator = Regex("""\s*(?:[,;&/|\u3001\u2022\u00b7]| (?:feat\.?|ft\.?|and|x) )\s*""", RegexOption.IGNORE_CASE)
    private fun normMeta(s: String): String =
        s.lowercase().replace(Regex("""[^\p{L}\p{M}\p{N}]+"""), " ").trim()

    fun indexForPosition(positionMs: Long, lines: List<LyricLine>): Int {
        if (lines.isEmpty()) return -1
        var lo = 0
        var hi = lines.lastIndex
        var result = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= positionMs) {
                result = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return result
    }

    fun estimateDurationSec(synced: String): Double {
        if (synced.isBlank()) return 0.0
        val lrcMatches = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]""").findAll(synced).toList()
        if (lrcMatches.isNotEmpty()) {
            val last = lrcMatches.last()
            val min = last.groupValues[1].toLongOrNull() ?: 0L
            val sec = last.groupValues[2].toLongOrNull() ?: 0L
            return (min * 60L + sec).toDouble()
        }
        val yrcMatches = Regex("""\[(\d+),(\d+)\]""").findAll(synced).toList()
        if (yrcMatches.isNotEmpty()) {
            val last = yrcMatches.last()
            val startMs = last.groupValues[1].toLongOrNull() ?: 0L
            val durMs = last.groupValues[2].toLongOrNull() ?: 0L
            return (startMs + durMs) / 1000.0
        }
        return 0.0
    }
}
