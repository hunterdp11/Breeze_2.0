package com.dpx.breeze.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceSearchTest {
    @Test fun ignoresMissingTranscripts() {
        assertNull(spokenQuery(null))
        assertNull(spokenQuery(emptyList()))
        assertNull(spokenQuery(listOf("", "   ")))
    }

    @Test fun respectsProviderRankingAndSkipsBlankAlternatives() {
        assertEquals("A & B", spokenQuery(listOf("", "  A & B ", "another match")))
    }

    @Test fun keepsMixedScriptsAndPunctuation() {
        assertEquals("जुबिन – গান", spokenQuery(listOf("जुबिन – গান")))
    }
}
