package com.ofetv.core.data.backup

import com.ofetv.core.data.db.PlaylistDao
import com.ofetv.core.data.db.PlaylistEntity
import com.ofetv.core.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupPlaylistDto(
    val name: String,
    val type: String,
    val url: String,
    val username: String? = null,
    val password: String? = null,
    val macAddress: String? = null,
    val epgUrl: String? = null,
    val customUserAgent: String? = null,
    val isEnabled: Boolean = true,
)

@Serializable
data class OfeTvBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val playlists: List<BackupPlaylistDto>,
    val lockedGroups: List<String> = emptyList(),
)

/**
 * Exports and restores OFE TV configuration (playlists + parental locked groups)
 * as portable JSON.
 */
@Singleton
class BackupRestoreManager @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val preferencesRepository: UserPreferencesRepository,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    suspend fun exportJson(): String {
        val playlists = playlistDao.observePlaylistsWithCount().first().map {
            BackupPlaylistDto(
                name = it.name,
                type = it.type,
                url = it.url,
                username = it.username,
                password = it.password,
                macAddress = it.macAddress,
                epgUrl = it.epgUrl,
                customUserAgent = it.customUserAgent,
                isEnabled = it.isEnabled,
            )
        }
        val prefs = preferencesRepository.preferences.first()
        val payload = OfeTvBackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            playlists = playlists,
            lockedGroups = prefs.lockedGroups.sorted(),
        )
        return serializePayload(payload)
    }

    suspend fun restoreJson(rawJson: String): Int {
        val payload = deserializePayload(rawJson)
        var restored = 0
        payload.playlists.forEach { dto ->
            playlistDao.upsert(
                PlaylistEntity(
                    name = dto.name,
                    type = dto.type,
                    url = dto.url,
                    username = dto.username,
                    password = dto.password,
                    macAddress = dto.macAddress,
                    epgUrl = dto.epgUrl,
                    customUserAgent = dto.customUserAgent,
                    isEnabled = dto.isEnabled,
                ),
            )
            restored++
        }
        if (payload.lockedGroups.isNotEmpty()) {
            preferencesRepository.setLockedGroups(payload.lockedGroups.toSet())
        }
        return restored
    }

    fun serializePayload(payload: OfeTvBackupPayload): String = json.encodeToString(payload)

    fun deserializePayload(rawJson: String): OfeTvBackupPayload = json.decodeFromString(rawJson)
}
