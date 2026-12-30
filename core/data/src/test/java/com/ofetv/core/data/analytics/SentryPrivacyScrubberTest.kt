package com.ofetv.core.data.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SentryPrivacyScrubberTest {

    @Test
    fun `scrubs stream URLs and credentials`() {
        val raw = "Failed to open http://iptv.example.com:8080/live/alice/secret123/42.ts?token=abc"
        val scrubbed = SentryPrivacyScrubber.scrub(raw)!!
        assertFalse(scrubbed.contains("iptv.example.com"))
        assertFalse(scrubbed.contains("alice"))
        assertFalse(scrubbed.contains("secret123"))
        assertTrue(scrubbed.contains("[REDACTED_URL]"))
    }

    @Test
    fun `scrubs inline credentials and stalker MAC addresses`() {
        val raw = "Auth failed for username=john password=mysecret mac 00:1A:79:AB:CD:EF"
        val scrubbed = SentryPrivacyScrubber.scrub(raw)!!
        assertFalse(scrubbed.contains("john"))
        assertFalse(scrubbed.contains("mysecret"))
        assertFalse(scrubbed.contains("00:1A:79"))
        assertTrue(scrubbed.contains("username=[REDACTED]"))
        assertTrue(scrubbed.contains("password=[REDACTED]"))
        assertTrue(scrubbed.contains("[REDACTED_MAC]"))
    }

    @Test
    fun `scrubs macOS Linux and Windows user home directories`() {
        val mac = SentryPrivacyScrubber.scrub("Error reading /Users/ademola/.ofe-tv/state.json")!!
        assertEquals("Error reading [USER_HOME]/.ofe-tv/state.json", mac)

        val win = SentryPrivacyScrubber.scrub("Error writing C:\\Users\\Ademola\\Videos\\rec.ts")!!
        assertEquals("Error writing [USER_HOME]\\Videos\\rec.ts", win)
    }

    @Test
    fun `handles null and empty safely`() {
        assertNull(SentryPrivacyScrubber.scrub(null))
        assertEquals("", SentryPrivacyScrubber.scrub(""))
    }
}
