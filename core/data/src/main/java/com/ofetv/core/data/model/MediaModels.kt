package com.ofetv.core.data.model

enum class PlaylistType {
    M3U,
    XTREAM_CODES,
    STALKER_PORTAL,
}

data class PlaylistSource(
    val id: Long = 0,
    val name: String,
    val type: PlaylistType,
    val url: String,
    val username: String? = null,
    val password: String? = null,
    val macAddress: String? = null,
    val epgUrl: String? = null,
    val isEnabled: Boolean = true,
    val lastSyncedEpochMs: Long = 0L,
)

data class Channel(
    val id: Long = 0,
    val playlistId: Long,
    val name: String,
    val groupTitle: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val epgChannelId: String? = null,
    val channelNumber: Int = 0,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val catchupDays: Int = 0,
)

data class EpgProgram(
    val id: Long = 0,
    val epgChannelId: String,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val startEpochMs: Long,
    val endEpochMs: Long,
)
