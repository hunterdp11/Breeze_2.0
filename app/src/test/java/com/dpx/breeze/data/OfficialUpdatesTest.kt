package com.dpx.breeze.data

import org.junit.Assert.assertFalse
import org.junit.Test

class OfficialUpdatesTest {
    @Test fun debugAndRenamedAppsSkipSignerLookup() {
        assertFalse(OfficialUpdates.allows("com.dpx.breeze", true) { throw AssertionError() })
        assertFalse(OfficialUpdates.allows("com.example.fork", false) { throw AssertionError() })
    }

    @Test fun unrecognizedOrUnavailableSignerDisablesUpdates() {
        assertFalse(OfficialUpdates.allows("com.dpx.breeze", false) { "other".toByteArray() })
        assertFalse(OfficialUpdates.allows("com.dpx.breeze", false) { null })
        assertFalse(OfficialUpdates.allows("com.dpx.breeze", false) { throw SecurityException() })
    }
}
