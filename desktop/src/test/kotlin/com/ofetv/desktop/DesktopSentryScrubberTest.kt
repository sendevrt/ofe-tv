package com.ofetv.desktop

import com.ofetv.desktop.data.DesktopSentryScrubber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSentryScrubberTest {

    @Test
    fun `scrubs stream URLs, credentials, MACs, and OS user paths`() {
        val raw = "Failed opening https://portal.example.net/get.php?username=demo&password=pw1 mac=00:1A:79:11:22:33 at /Users/alice/.ofe-tv/state.json"
        val scrubbed = DesktopSentryScrubber.scrub(raw)!!
        assertFalse(scrubbed.contains("portal.example.net"))
        assertFalse(scrubbed.contains("demo"))
        assertFalse(scrubbed.contains("pw1"))
        assertFalse(scrubbed.contains("00:1A:79"))
        assertFalse(scrubbed.contains("alice"))
        assertTrue(scrubbed.contains("[REDACTED_URL]"))
        assertTrue(scrubbed.contains("[REDACTED_MAC]"))
        assertTrue(scrubbed.contains("[USER_HOME]"))
    }

    @Test
    fun `scrubs Windows paths`() {
        val scrubbed = DesktopSentryScrubber.scrub("Cannot write C:\\Users\\Bob\\Videos\\OfeTvRecordings\\a.ts")!!
        assertEquals("Cannot write [USER_HOME]\\Videos\\OfeTvRecordings\\a.ts", scrubbed)
    }
}
