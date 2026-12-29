package com.ofetv.core.player

import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatchupUrlResolverTest {

    // 2026-12-29 14:00:00 UTC -> 1798552800000 ms
    private val startMs = 1_798_552_800_000L
    private val endMs = startMs + 3_600_000L // +60 min

    private val program = EpgProgram(
        epgChannelId = "ch.1",
        title = "Evening News",
        startEpochMs = startMs,
        endEpochMs = endMs,
    )

    @Test
    fun `resolves Xtream Codes timeshift URL`() {
        val channel = Channel(
            playlistId = 1L,
            name = "News HD",
            groupTitle = "News",
            streamUrl = "https://portal.example.com/live/alice/secret/42.ts",
            catchupDays = 7,
            catchupType = "xc",
        )

        val resolved = CatchupUrlResolver.resolve(channel, program)
        assertEquals(
            "https://portal.example.com/timeshift/alice/secret/60/2026-12-29:14-00/42.ts",
            resolved,
        )
        assertTrue(CatchupUrlResolver.canPlayCatchup(channel, program, nowMs = endMs + 60_000L))
        assertFalse(CatchupUrlResolver.canPlayCatchup(channel, program, nowMs = startMs + 10_000L))
    }

    @Test
    fun `resolves Flussonic and template catch-up URLs`() {
        val flussonic = Channel(
            playlistId = 1L,
            name = "Sports",
            groupTitle = "Sports",
            streamUrl = "https://cdn.example.com/sports/index.m3u8",
            catchupDays = 3,
            catchupType = "flussonic",
        )
        assertEquals(
            "https://cdn.example.com/sports/archive-${startMs / 1000}-3600.m3u8",
            CatchupUrlResolver.resolve(flussonic, program),
        )

        val templated = Channel(
            playlistId = 1L,
            name = "Cinema",
            groupTitle = "Movies",
            streamUrl = "https://cdn.example.com/live/cinema.m3u8",
            catchupDays = 5,
            catchupType = "default",
            catchupSource = "https://cdn.example.com/rec/{Y}-{m}-{d}/{utc}-{duration}.m3u8",
        )
        assertEquals(
            "https://cdn.example.com/rec/2026-12-29/${startMs / 1000}-3600.m3u8",
            CatchupUrlResolver.resolve(templated, program),
        )
    }
}
