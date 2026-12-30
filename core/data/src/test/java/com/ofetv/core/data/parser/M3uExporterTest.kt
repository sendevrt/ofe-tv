package com.ofetv.core.data.parser

import com.ofetv.core.data.model.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uExporterTest {

    @Test
    fun `exports watchlist channels as standards-compliant M3U with headers`() {
        val channels = listOf(
            Channel(
                id = 1L,
                playlistId = 1L,
                name = "SuperSport Premier",
                groupTitle = "Sports",
                streamUrl = "https://cdn.example.com/ss1.m3u8",
                logoUrl = "https://cdn.example.com/ss1.png",
                epgChannelId = "ss1.za",
                userAgent = "OfeTV/1.0",
                referrer = "https://portal.example.com/",
            ),
            Channel(
                id = 2L,
                playlistId = 1L,
                name = "Channels TV",
                groupTitle = "News",
                streamUrl = "https://cdn.example.com/channels.m3u8",
            ),
        )

        val m3u = M3uExporter.exportWatchlist("Weekend Sports", channels)

        assertTrue(m3u.startsWith("#EXTM3U\n"))
        assertTrue(m3u.contains("""tvg-id="ss1.za""""))
        assertTrue(m3u.contains("""tvg-logo="https://cdn.example.com/ss1.png""""))
        assertTrue(m3u.contains("""group-title="Weekend Sports",SuperSport Premier"""))
        assertTrue(m3u.contains("#EXTVLCOPT:http-user-agent=OfeTV/1.0"))
        assertTrue(m3u.contains("#EXTVLCOPT:http-referrer=https://portal.example.com/"))
        assertTrue(m3u.contains("https://cdn.example.com/ss1.m3u8"))
        assertTrue(m3u.contains("https://cdn.example.com/channels.m3u8"))
    }

    @Test
    fun `generates sanitized suggested filename`() {
        assertEquals("ofe-tv-weekend-sports.m3u", M3uExporter.suggestedFileName("Weekend Sports!"))
        assertEquals("ofe-tv-watchlist.m3u", M3uExporter.suggestedFileName("   "))
    }
}
