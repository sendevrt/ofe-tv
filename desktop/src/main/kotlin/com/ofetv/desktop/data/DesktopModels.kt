package com.ofetv.desktop.data

import kotlinx.serialization.Serializable
import java.security.MessageDigest

@Serializable
enum class DesktopPlaylistType {
    M3U,
    XTREAM_CODES,
    STALKER_PORTAL,
}

@Serializable
enum class DesktopMediaType {
    LIVE,
    MOVIE,
    SERIES,
}

@Serializable
enum class DesktopAccentTheme(val label: String, val primaryArgb: Long) {
    AFRICAN_GOLD("African Gold", 0xFFF59E0B),
    OCEAN_BLUE("Ocean Blue", 0xFF38BDF8),
    EMERALD("Emerald", 0xFF14B8A6),
    AMETHYST("Amethyst", 0xFFA78BFA),
    CRIMSON("Crimson", 0xFFFB7185),
    TERRACOTTA("Terracotta", 0xFFEA580C),
}

@Serializable
data class DesktopPlaylist(
    val id: String,
    val name: String,
    val type: DesktopPlaylistType,
    val url: String,
    val username: String? = null,
    val password: String? = null,
    val macAddress: String? = null,
    val epgUrl: String? = null,
    val customUserAgent: String? = null,
    val isEnabled: Boolean = true,
    val lastSyncedEpochMs: Long = 0L,
)

@Serializable
data class DesktopChannel(
    val id: String,
    val playlistId: String,
    val name: String,
    val groupTitle: String,
    val streamUrl: String,
    val mediaType: DesktopMediaType = DesktopMediaType.LIVE,
    val logoUrl: String? = null,
    val epgChannelId: String? = null,
    val channelNumber: Int = 0,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val catchupDays: Int = 0,
    val catchupType: String? = null,
    val catchupSource: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
)

@Serializable
data class DesktopEpgProgram(
    val epgChannelId: String,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val startEpochMs: Long,
    val endEpochMs: Long,
)

@Serializable
data class DesktopRecording(
    val id: String,
    val channelName: String,
    val programTitle: String,
    val filePath: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long = 0L,
    val bytesWritten: Long = 0L,
    val status: String = "RECORDING",
)

@Serializable
data class DesktopPreferences(
    val disclaimerAccepted: Boolean = false,
    val accentTheme: DesktopAccentTheme = DesktopAccentTheme.AFRICAN_GOLD,
    val epgTimeOffsetHours: Int = 0,
    val parentalControlEnabled: Boolean = false,
    val parentalPinHash: String? = null,
    val lockedGroups: List<String> = emptyList(),
    val favoriteUrls: List<String> = emptyList(),
    val recentChannelUrls: List<String> = emptyList(),
)

@Serializable
data class DesktopStateStore(
    val preferences: DesktopPreferences = DesktopPreferences(),
    val playlists: List<DesktopPlaylist> = emptyList(),
    val channels: List<DesktopChannel> = emptyList(),
    val recordings: List<DesktopRecording> = emptyList(),
)

object DesktopPinHasher {
    private const val PIN_SALT = "ofe_tv_parental_v1:"

    fun hashPin(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((PIN_SALT + pin.trim()).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
