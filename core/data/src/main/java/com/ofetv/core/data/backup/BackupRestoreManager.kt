package com.ofetv.core.data.backup

import com.ofetv.core.data.db.PlaylistDao
import com.ofetv.core.data.db.PlaylistEntity
import com.ofetv.core.data.db.WatchlistDao
import com.ofetv.core.data.db.WatchlistEntity
import com.ofetv.core.data.db.WatchlistItemEntity
import com.ofetv.core.data.model.MediaType
import com.ofetv.core.data.model.WatchlistColor
import com.ofetv.core.data.model.WatchlistIcon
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
data class BackupWatchlistItemDto(
    val streamUrl: String,
    val channelName: String,
    val groupTitle: String = "Uncategorized",
    val logoUrl: String? = null,
    val epgChannelId: String? = null,
    val mediaType: String = MediaType.LIVE.name,
)

@Serializable
data class BackupWatchlistDto(
    val name: String,
    val icon: String = WatchlistIcon.STAR.name,
    val colorArgb: Long = WatchlistColor.GOLD.argb,
    val items: List<BackupWatchlistItemDto> = emptyList(),
)

@Serializable
data class OfeTvBackupPayload(
    val schemaVersion: Int = 2,
    val exportedAtEpochMs: Long,
    val playlists: List<BackupPlaylistDto>,
    val lockedGroups: List<String> = emptyList(),
    val watchlists: List<BackupWatchlistDto> = emptyList(),
)

/**
 * Exports and restores OFE TV configuration (playlists, parental locked groups,
 * and custom watchlists) as portable JSON.
 */
@Singleton
class BackupRestoreManager @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val watchlistDao: WatchlistDao,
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
        val watchlists = watchlistDao.getAllWatchlists().map { wl ->
            val items = watchlistDao.getItems(wl.id).map { item ->
                BackupWatchlistItemDto(
                    streamUrl = item.streamUrl,
                    channelName = item.channelName,
                    groupTitle = item.groupTitle,
                    logoUrl = item.logoUrl,
                    epgChannelId = item.epgChannelId,
                    mediaType = item.mediaType,
                )
            }
            BackupWatchlistDto(
                name = wl.name,
                icon = wl.icon,
                colorArgb = wl.colorArgb,
                items = items,
            )
        }
        val payload = OfeTvBackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            playlists = playlists,
            lockedGroups = prefs.lockedGroups.sorted(),
            watchlists = watchlists,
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
        if (payload.watchlists.isNotEmpty()) {
            val existingByName = watchlistDao.getAllWatchlists().associateBy { it.name.lowercase() }
            var nextSort = (watchlistDao.getMaxWatchlistSortOrder() ?: -1) + 1
            payload.watchlists.forEach { dto ->
                val trimmedName = dto.name.trim()
                if (trimmedName.isEmpty()) return@forEach
                val wlId = existingByName[trimmedName.lowercase()]?.id ?: watchlistDao.insertWatchlist(
                    WatchlistEntity(
                        name = trimmedName,
                        icon = dto.icon,
                        colorArgb = dto.colorArgb,
                        sortOrder = nextSort++,
                        createdAtEpochMs = System.currentTimeMillis(),
                    ),
                )
                val baseSort = (watchlistDao.getMaxItemSortOrder(wlId) ?: -1) + 1
                dto.items.forEachIndexed { idx, item ->
                    watchlistDao.insertItem(
                        WatchlistItemEntity(
                            watchlistId = wlId,
                            streamUrl = item.streamUrl,
                            channelName = item.channelName,
                            groupTitle = item.groupTitle,
                            logoUrl = item.logoUrl,
                            epgChannelId = item.epgChannelId,
                            mediaType = item.mediaType,
                            sortOrder = baseSort + idx,
                            addedAtEpochMs = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }
        return restored
    }

    fun serializePayload(payload: OfeTvBackupPayload): String = json.encodeToString(payload)

    fun deserializePayload(rawJson: String): OfeTvBackupPayload = json.decodeFromString(rawJson)
}
