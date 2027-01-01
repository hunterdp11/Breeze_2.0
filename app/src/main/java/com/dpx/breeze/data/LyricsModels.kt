package com.dpx.breeze.data

import androidx.compose.runtime.Immutable
import kotlin.math.min

@Immutable
data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(1L)
}

@Immutable
data class LyricLine(
    val startMs: Long,
    val endMs: Long? = null,
    val text: String,
    val romaji: String? = null,
    val translation: String? = null,
    val isBlank: Boolean = false,
    val words: List<LyricWord> = emptyList()
) {
    val hasExactWords: Boolean get() = words.isNotEmpty()

    @Volatile
    private var cachedComputedWords: List<LyricWord>? = null

    val resolvedWords: List<LyricWord>
        get() {
            if (words.isNotEmpty()) return words
            if (text.isBlank()) return emptyList()
            cachedComputedWords?.let { return it }
            return computeCadenceWords(text).also { cachedComputedWords = it }
        }

    // Only line-timed tracks need an estimated sweep. Exact word cues bypass this path.
    private fun computeCadenceWords(targetText: String): List<LyricWord> {
        val nextMs = endMs ?: (startMs + 4000L)
        val gapMs = (nextMs - startMs).coerceIn(1L, 20_000L)
        val tokens = tokenizeText(targetText)
        if (tokens.isEmpty()) return emptyList()

        val weights = DoubleArray(tokens.size)
        var totalWeight = 0.0
        var totalSyllables = 0.0
        for (i in tokens.indices) {
            val raw = tokens[i]
            val clean = raw.trim()
            if (clean.isEmpty()) {
                weights[i] = 0.22
                totalWeight += 0.22
                continue
            }
            val cjkCount = cjkRegex.findAll(clean).count()
            val syllableGroups = if (cjkCount > 0) {
                cjkCount
            } else {
                vowelClusterRegex.findAll(clean).count().coerceAtLeast(1)
            }
            val commaOrPauseBonus = if (clean.endsWith(',') || clean.endsWith(';') || clean.endsWith('…')) 0.45 else 0.0
            val sustainBonus = when {
                i == tokens.lastIndex && tokens.size >= 2 && gapMs >= 2600L -> 1.26
                i == tokens.lastIndex && tokens.size >= 2 -> 1.12
                else -> 1.0
            }
            val effectiveSyl = syllableGroups + (clean.length.coerceAtMost(12) * 0.16)
            totalSyllables += syllableGroups
            val w = (effectiveSyl + commaOrPauseBonus) * sustainBonus
            weights[i] = w
            totalWeight += w
        }

        // Follow the next cue rather than cutting a percentage off every phrase.
        // Cap unusually long gaps so a short phrase doesn't stretch across an interlude.
        val naturalMs = maxOf(900.0, totalSyllables * 305.0 + tokens.size * 55.0)
        val phraseLimitMs = maxOf(5_000.0, naturalMs * 1.65)
        val activeSingingMs = if (endMs == null) {
            naturalMs.coerceIn(1_600.0, 4_000.0)
        } else {
            min(gapMs.toDouble(), phraseLimitMs)
        }

        val result = ArrayList<LyricWord>(tokens.size)
        var cursorOffsetMs = 0.0
        for (i in tokens.indices) {
            val ratio = if (totalWeight > 0.0) (weights[i] / totalWeight) else (1.0 / tokens.size)
            val durMs = activeSingingMs * ratio
            val wStart = startMs + cursorOffsetMs.toLong()
            val wEnd = (startMs + (cursorOffsetMs + durMs).toLong()).coerceAtLeast(wStart + 1L)
            result.add(LyricWord(text = tokens[i], startMs = wStart, endMs = wEnd))
            cursorOffsetMs += durMs
        }
        return result
    }

    companion object {
        private val vowelClusterRegex = Regex(
            """[aeiouyAEIOUY]+|[\u0904-\u0914\u093A-\u094F\u0985-\u0994\u09BE-\u09CC]+"""
        )
        private val cjkRegex = Regex("""[\u4e00-\u9fa5\u3040-\u30ff\u3400-\u4dbf\uac00-\ud7af]""")

        private fun tokenizeText(input: String): List<String> {
            val tokens = mutableListOf<String>()
            val words = input.split(' ')
            for (i in words.indices) {
                val w = words[i]
                if (cjkRegex.containsMatchIn(w) && w.length > 1) {
                    for (ch in w) {
                        tokens.add(ch.toString())
                    }
                    if (i < words.lastIndex) tokens.add(" ")
                } else {
                    tokens.add(if (i < words.lastIndex) "$w " else w)
                }
            }
            return tokens
        }
    }
}

@Immutable
data class LyricsData(
    val id: Long = 0L,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val durationSec: Double = 0.0,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val romajiLyrics: String? = null,
    val translationLyrics: String? = null,
    val source: String? = null
) {
    val hasSynced: Boolean get() = !syncedLyrics.isNullOrBlank()
    val hasRomaji: Boolean get() = !romajiLyrics.isNullOrBlank()
    val hasTranslation: Boolean get() = !translationLyrics.isNullOrBlank()
    val hasAnyLyrics: Boolean
        get() = instrumental || !plainLyrics.isNullOrBlank() || hasSynced

    val hasWordSync: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        syncedLyrics?.let { raw ->
            wordTiming.containsMatchIn(raw)
        } == true
    }

    private companion object {
        val wordTiming = Regex(
            """\(\d+,\d+,\d+\)|<\d{1,2}:\d{2}(?::\d{2})?(?:\.\d{1,3})?>|<span\b[^>]*begin="[^"]+"[^>]*end="|\[\d+:\d+(?:\.\d+)?\][^\[\r\n]*[^\[\s][^\[\r\n]*\[\d+:\d+"""
        )
    }
}
