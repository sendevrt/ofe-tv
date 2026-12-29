package com.ofetv.core.data.parser

import com.ofetv.core.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M3uParserTest {

    private val parser = M3uParser()

    @Test
    fun `parses M3U header EPG URL, attributes, VLC options, and media types`() {
        val sample = """
            #EXTM3U x-tvg-url="https://example.com/guide.xml.gz"
            #EXTINF:-1 tvg-id="news.1" tvg-chno="101" tvg-logo="https://example.com/logo1.png" group-title="News" catchup="default" catchup-days="7",World News HD
            #EXTVLCOPT:http-user-agent=CustomAgent/1.0
            #EXTVLCOPT:http-referrer=https://example.com/ref
            https://stream.example.com/live/news1.m3u8

            #EXTINF:-1 tvg-name="Action Movie",Big Action Movie
            #EXTGRP:Cinema
            https://stream.example.com/movie/12345.mp4
        """.trimIndent()

        val result = parser.parse(sample.byteInputStream(), playlistId = 42L)

        assertEquals("https://example.com/guide.xml.gz", result.discoveredEpgUrl)
        assertEquals(2, result.channels.size)

        val live = result.channels[0]
        assertEquals(42L, live.playlistId)
        assertEquals("World News HD", live.name)
        assertEquals("News", live.groupTitle)
        assertEquals("news.1", live.epgChannelId)
        assertEquals(101, live.channelNumber)
        assertEquals("https://example.com/logo1.png", live.logoUrl)
        assertEquals(7, live.catchupDays)
        assertEquals("default", live.catchupType)
        assertEquals("CustomAgent/1.0", live.userAgent)
        assertEquals("https://example.com/ref", live.referrer)
        assertEquals(MediaType.LIVE, live.mediaType)

        val movie = result.channels[1]
        assertEquals("Big Action Movie", movie.name)
        assertEquals("Cinema", movie.groupTitle)
        assertEquals(MediaType.MOVIE, movie.mediaType)
        assertNull(movie.epgChannelId)
    }
}
