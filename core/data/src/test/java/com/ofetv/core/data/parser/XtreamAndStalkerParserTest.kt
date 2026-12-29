package com.ofetv.core.data.parser

import com.ofetv.core.data.model.MediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class XtreamAndStalkerParserTest {

    private val okHttpClient = OkHttpClient()

    @Test
    fun `parses Xtream live and VOD streams with category mapping`() {
        val client = XtreamCodesClient(okHttpClient)

        val liveCats = """[{"category_id":"10","category_name":"Sports"}]"""
        val liveStreams = """
            [
              {
                "num": 5,
                "name": "Sports Arena HD",
                "stream_id": 9001,
                "stream_icon": "https://img.example.com/sp.png",
                "epg_channel_id": "sports.arena",
                "category_id": "10",
                "tv_archive": 1,
                "tv_archive_duration": 3
              }
            ]
        """.trimIndent()

        val live = client.parseLiveStreamsJson(
            baseUrl = "https://portal.example.com",
            username = "alice",
            password = "secret",
            playlistId = 1L,
            categoriesJson = liveCats,
            streamsJson = liveStreams,
        )

        assertEquals(1, live.size)
        assertEquals("Sports Arena HD", live[0].name)
        assertEquals("Sports", live[0].groupTitle)
        assertEquals("https://portal.example.com/live/alice/secret/9001.ts", live[0].streamUrl)
        assertEquals(3, live[0].catchupDays)
        assertEquals(MediaType.LIVE, live[0].mediaType)

        val vodCats = """[{"category_id":"20","category_name":"Sci-Fi"}]"""
        val vodStreams = """
            [
              {
                "num": 1,
                "name": "Star Voyage",
                "stream_id": 555,
                "category_id": "20",
                "container_extension": "mkv"
              }
            ]
        """.trimIndent()

        val vod = client.parseVodStreamsJson(
            baseUrl = "https://portal.example.com",
            username = "alice",
            password = "secret",
            playlistId = 1L,
            categoriesJson = vodCats,
            streamsJson = vodStreams,
        )

        assertEquals(1, vod.size)
        assertEquals("https://portal.example.com/movie/alice/secret/555.mkv", vod[0].streamUrl)
        assertEquals("Sci-Fi", vod[0].groupTitle)
        assertEquals(MediaType.MOVIE, vod[0].mediaType)
    }

    @Test
    fun `parses Stalker portal channel response and strips ffmpeg prefix`() {
        val client = StalkerPortalClient(okHttpClient)
        val rawJson = """
            {
              "js": {
                "data": [
                  {
                    "name": "Documentary 4K",
                    "cmd": "ffmpeg http://stream.example.com/ch/44",
                    "tv_genre_id": "3",
                    "number": 44,
                    "xmltv_id": "doc.4k",
                    "tv_archive_duration": 48
                  }
                ]
              }
            }
        """.trimIndent()

        val channels = client.parseChannelsJson(
            rawJson = rawJson,
            genres = mapOf("3" to "Documentary"),
            playlistId = 7L,
        )

        assertEquals(1, channels.size)
        assertEquals("Documentary 4K", channels[0].name)
        assertEquals("Documentary", channels[0].groupTitle)
        assertEquals("http://stream.example.com/ch/44", channels[0].streamUrl)
        assertEquals(2, channels[0].catchupDays)
        assertEquals("doc.4k", channels[0].epgChannelId)
    }
}
