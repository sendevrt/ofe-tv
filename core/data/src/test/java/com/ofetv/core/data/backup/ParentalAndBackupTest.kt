package com.ofetv.core.data.backup

import com.ofetv.core.data.preferences.UserPreferencesRepository
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ParentalAndBackupTest {

    @Test
    fun `hashes parental PIN deterministically with salt`() {
        val h1 = UserPreferencesRepository.hashPin("1234")
        val h2 = UserPreferencesRepository.hashPin("1234")
        val h3 = UserPreferencesRepository.hashPin("9999")

        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun `round-trips backup payload JSON`() {
        val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
        val payload = OfeTvBackupPayload(
            exportedAtEpochMs = 1_798_552_800_000L,
            playlists = listOf(
                BackupPlaylistDto(
                    name = "Main M3U",
                    type = "M3U",
                    url = "https://example.com/list.m3u8",
                    epgUrl = "https://example.com/epg.xml.gz",
                ),
            ),
            lockedGroups = listOf("Adults", "Late Night"),
        )

        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<OfeTvBackupPayload>(encoded)

        assertEquals(1, decoded.playlists.size)
        assertEquals("Main M3U", decoded.playlists[0].name)
        assertEquals(listOf("Adults", "Late Night"), decoded.lockedGroups)
        assertEquals(emptyList<BackupWatchlistDto>(), decoded.watchlists)
    }

    @Test
    fun `round-trips backup payload with custom watchlists`() {
        val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
        val payload = OfeTvBackupPayload(
            exportedAtEpochMs = 1_798_552_800_000L,
            playlists = emptyList(),
            watchlists = listOf(
                BackupWatchlistDto(
                    name = "Matchday",
                    icon = "SPORTS",
                    colorArgb = 0xFF14B8A6,
                    items = listOf(
                        BackupWatchlistItemDto(
                            streamUrl = "https://example.com/sport1.m3u8",
                            channelName = "Sport 1 HD",
                            groupTitle = "Sports",
                        ),
                    ),
                ),
            ),
        )

        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<OfeTvBackupPayload>(encoded)

        assertEquals(1, decoded.watchlists.size)
        assertEquals("Matchday", decoded.watchlists[0].name)
        assertEquals("SPORTS", decoded.watchlists[0].icon)
        assertEquals(0xFF14B8A6, decoded.watchlists[0].colorArgb)
        assertEquals("https://example.com/sport1.m3u8", decoded.watchlists[0].items[0].streamUrl)
    }
}
