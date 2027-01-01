package com.dpx.breeze.data

import org.junit.Assert.*
import org.junit.Test

class LyricChecksTest {
    @Test fun rejectsWrongRecordingEvenWithoutPlayerDuration() {
        val older = "[00:09.00]first\n[04:43.00]last"
        assertFalse(LyricChecks.usableTiming(older, 0.0, 193.0))
        assertFalse(LyricChecks.usableTiming(older, 192.0))
        assertTrue(LyricChecks.usableTiming(older, 291.0))
        assertTrue(LyricChecks.usableTiming("[00:10.00]first\n[03:07.00]last", 192.0))
        assertTrue(LyricChecks.usableTiming("[00:10.00]first\n[04:38.00]last", 281.0))
    }

    @Test fun staticOrEmptyCuesAreNotTimed() {
        assertFalse(LyricChecks.usableTiming("[00:00]a\n[00:00]b\n[03:00]", 180.0))
        assertFalse(LyricChecks.usableTiming("[00:00]one\n[00:01]two", 180.0))
    }

    @Test fun contextualTranslationKeepsPositionsAndRejectsLostBoundaries() {
        val input = listOf("uno", "dos", "uno")
        val echo = "uno <br> dos <br> uno"
        assertEquals(listOf("one", "two", "first"), LyricChecks.contextual(input,
            listOf("uno <br> " to "one <br/> ", "dos <br> uno" to "two <br> first")))
        assertNull(LyricChecks.contextual(input, listOf(echo to "one two <br> first")))
        assertNull(LyricChecks.contextual(input, listOf("dos <br> uno <br> uno" to "a <br> b <br> c")))
        assertEquals(listOf(null, null, null), LyricChecks.contextual(input, listOf(echo to echo)))
    }

    @Test fun multilineResponseCanBeRecoveredWithoutMovingRows() {
        assertEquals(mapOf("uno" to "one", "dos" to "two"), LyricChecks.align(
            listOf("uno", "dos"), listOf("uno\ndos\n" to "one\ntwo\n")))
    }

    @Test fun neverShiftMissingOrMergedTranslations() {
        val lines = listOf("uno", "dos", "tres")
        assertEquals(mapOf("uno" to "one", "tres" to "three"),
            LyricChecks.align(lines, listOf("uno\n" to "one\n", "tres" to "three")))
        assertEquals(mapOf("tres" to "three"),
            LyricChecks.align(lines, listOf("uno\ndos\n" to "merged", "tres" to "three")))
    }

    @Test fun handlesSegmentedAndRepeatedLines() {
        val lines = listOf("uno dos", "tres", "uno dos")
        assertEquals(mapOf("uno dos" to "one two", "tres" to "three"),
            LyricChecks.align(lines, listOf("uno " to "one ", "dos\n" to "two\n", "tres" to "three")))
    }

    @Test fun filmSubtitleDoesNotHideTheTrack() {
        assertEquals("Mur Mon", LyricChecks.searchTitle("Mur Mon (Roi Roi Binale)"))
        assertEquals("Roi Roi Binale", LyricChecks.albumHint("Mur Mon (Roi Roi Binale)"))
        assertEquals("Joon Jwoli", LyricChecks.searchTitle("Joon Jwoli"))
    }

    @Test fun languageIsInferredAcrossTheSong() {
        assertEquals("as", LyricChecks.language(listOf("hey", "\u09ae\u09cb\u09f0")))
        assertEquals("auto", LyricChecks.language(listOf("\u09ac\u09be\u0982\u09b2\u09be")))
        assertTrue(LyricChecks.crossScript("a".repeat(30), "\u09ae".repeat(30)))
        assertFalse(LyricChecks.crossScript("a".repeat(30), "b".repeat(30)))
    }

    @Test fun stripsLeadingTrackHeadersAndPluralCredits() {
        assertTrue(LrcParser.isCreditOrMetadataText("Writers： Alex Hope/Amanda Ibanez/JISOO"))
        assertTrue(LrcParser.isCreditOrMetadataText("Producers: Someone"))
        assertTrue(LrcParser.isCreditOrMetadataText("Co-written by: Artist"))
        val raw = LrcParser.parse(
            "[00:00.00]EYES CLOSED - JISOO/ZAYN\n" +
                "[00:00.50]Writers： Alex Hope/Amanda Ibanez/JISOO\n" +
                "[00:10.00]Time is standing still and\n" +
                "[00:14.00]I don't wanna leave your lips"
        )
        val cleaned = LrcParser.stripLeadingMetadata(raw, "EYES CLOSED", "JISOO")
        assertEquals("Time is standing still and", cleaned.first().text)
        assertEquals(2, cleaned.size)
    }

    @Test fun repeatedTranslationsDoNotTakeOverWordTiming() {
        val lines = LrcParser.parse(
            "[00:01.00]<00:01.00>first <00:01.50>test\n[00:01.00]\u7b2c\u4e00\n" +
                "[00:03.00]second\n[00:03.05]\u7b2c\u4e8c\n[00:05.00]third"
        )
        assertEquals(listOf(1000L, 3000L, 5000L), lines.map { it.startMs })
        assertEquals(3000L, lines.first().endMs)
        assertTrue(lines.first().hasExactWords)
        assertEquals(0, LrcParser.indexForPosition(1500L, lines))
    }

    @Test fun keepOriginalHanAndMixedLyrics() {
        val han = "\u661f\u5149"
        assertEquals(2, LrcParser.parse("[00:01]$han\n[00:02]$han").size)
        assertEquals(4, LrcParser.parsePlain("alpha\n$han\nbeta\n$han").size)
        assertEquals(4, LrcParser.parsePlain("alpha\n$han\u306e\nbeta\n$han\u306e").size)
        assertEquals(4, LrcParser.parsePlain((1..4).joinToString("\n") { "test $it\n$han" }).size)
        assertNull(LrcParser.parse("[00:01]test / $han").single().translation)
    }
}
