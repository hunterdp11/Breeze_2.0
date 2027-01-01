package com.dpx.breeze.data

internal object LyricChecks {
    private const val BREEZE_AUTHORSHIP = "Breeze Lyrics / DpX9"

    fun usableTiming(raw: String, requested: Double, declared: Double = 0.0): Boolean {
        val lines = LrcParser.parse(raw).filterNot { it.isBlank }
        if (lines.size < 2 || lines.last().startMs <= lines.first().startMs) return false
        val last = lines.maxOf { it.startMs } / 1000.0
        // Catalog duration can be wrong even when the audio ID is correct.
        return listOf(requested, declared).all { duration ->
            duration <= 0 || (last <= duration + 5 && (duration <= 90 || last >= duration * 0.30))
        }
    }

    // Some imports keep the film in parentheses without the "From" prefix.
    // Strip it for search only; require that subtitle on the returned release.
    private val subtitle = Regex("""^(.+?)\s+\(([^()]+)\)$""")
    fun searchTitle(title: String) = subtitle.matchEntire(title)?.groupValues?.get(1) ?: title
    fun albumHint(title: String) = subtitle.matchEntire(title)?.groupValues?.get(2)

    fun crossScript(a: String, b: String): Boolean {
        fun latin(text: String) = text.count { it in 'a'..'z' || it in 'A'..'Z' }
        fun indic(text: String) = text.count { it in '\u0900'..'\u0DFF' }
        return (latin(a) >= 20 && indic(a) == 0 && indic(b) >= 20 && latin(b) < indic(b)) ||
            (latin(b) >= 20 && indic(b) == 0 && indic(a) >= 20 && latin(a) < indic(a))
    }

    // Assamese and Bengali share a Unicode block. Only force Assamese with
    // positive evidence from the song, never a guess from one short line.
    fun language(lines: List<String>): String =
        if (lines.any { '\u09F0' in it || '\u09F1' in it }) "as" else "auto"

    private val spaces = Regex("""\s+""")
    fun clean(text: String) = text.trim().replace(spaces, " ")

    private val breakTag = Regex("""<\s*br\s*/?\s*>""", RegexOption.IGNORE_CASE)

    fun useful(source: String, value: String?): String? = value?.let(::clean)?.takeIf {
        it.isNotEmpty() && !it.equals("null", true) && !it.equals(clean(source), true) &&
            !breakTag.containsMatchIn(it) && it.any(Char::isLetter)
    }

    // Keep repeated phrases in their original positions. Reject a lost boundary
    // rather than displaying the next line's meaning at the wrong timestamp.
    fun contextual(input: List<String>, segments: List<Pair<String, String>>): List<String?>? {
        val echoed = breakTag.split(segments.joinToString("") { it.first }).map(::clean)
        val output = breakTag.split(segments.joinToString("") { it.second })
        if (echoed != input || output.size != input.size) return null
        return input.indices.map { useful(input[it], output[it]) }
    }

    fun align(input: List<String>, segments: List<Pair<String, String>>): Map<String, String> {
        // Anchor each output to the echoed source, never the response index.
        val expected = input.toHashSet()
        val result = mutableMapOf<String, String>()
        val source = StringBuilder()
        val translated = StringBuilder()
        fun finish() {
            val key = clean(source.toString())
            val value = clean(translated.toString())
            if (key in expected) useful(key, value)?.let { result[key] = it }
            source.clear()
            translated.clear()
        }
        for ((original, output) in segments) {
            if ('\n' in original.trimEnd()) {
                finish()
                val rows = original.trimEnd().lines()
                val values = output.trimEnd().lines()
                if (rows.size == values.size) rows.zip(values).forEach { (row, text) ->
                    val key = clean(row)
                    if (key in expected) useful(key, text)?.let { result[key] = it }
                }
                continue
            }
            source.append(original)
            translated.append(output)
            if ('\n' in original || (segments.size == input.size && clean(source.toString()) in expected)) finish()
        }
        finish()
        return result
    }
}
