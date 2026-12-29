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
    }
}
