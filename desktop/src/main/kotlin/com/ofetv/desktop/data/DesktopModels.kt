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
enum class DesktopVideoQualityCap(
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int,
) {
    AUTO("Auto (Best)", 0, 0),
    P1080("High (1080p)", 1920, 1080),
    P720("Medium (720p)", 1280, 720),
    P480("Data Saver (480p)", 854, 480),
    P360("Slow Network (360p)", 640, 360),
}

@Serializable
enum class DesktopBufferProfile(
    val label: String,
    val networkCachingMs: Int,
) {
    LOW_LATENCY("Fast Zap (600ms)", 600),
    BALANCED("Balanced (1.5s)", 1500),
    LARGE_BUFFER("Anti-Stutter (4s)", 4000),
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
    val videoQualityCap: DesktopVideoQualityCap = DesktopVideoQualityCap.AUTO,
    val bufferProfile: DesktopBufferProfile = DesktopBufferProfile.BALANCED,
)

@Serializable
enum class DesktopWatchlistIcon(val label: String) {
    STAR("Star"),
    SPORTS("Sports"),
    NEWS("News"),
    MOVIE("Movies"),
    TV("Live TV"),
    MUSIC("Music"),
    KIDS("Kids"),
    GLOBE("World"),
    HEART("Heart"),
    BOLT("Trending"),
}

@Serializable
enum class DesktopWatchlistColor(val label: String, val argb: Long) {
    GOLD("Gold", 0xFFF59E0B),
    OCEAN("Ocean", 0xFF38BDF8),
    EMERALD("Emerald", 0xFF14B8A6),
    AMETHYST("Amethyst", 0xFFA78BFA),
    CRIMSON("Crimson", 0xFFFB7185),
    TERRACOTTA("Terracotta", 0xFFEA580C),
    LIME("Lime", 0xFF84CC16),
    ROSE("Rose", 0xFFF472B6),
}

@Serializable
data class DesktopWatchlistItem(
    val streamUrl: String,
    val channelName: String,
    val groupTitle: String = "Uncategorized",
    val logoUrl: String? = null,
    val epgChannelId: String? = null,
    val mediaType: DesktopMediaType = DesktopMediaType.LIVE,
)

@Serializable
data class DesktopWatchlist(
    val id: String,
    val name: String,
    val icon: DesktopWatchlistIcon = DesktopWatchlistIcon.STAR,
    val colorArgb: Long = DesktopWatchlistColor.GOLD.argb,
    val items: List<DesktopWatchlistItem> = emptyList(),
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Serializable
data class DesktopStateStore(
    val preferences: DesktopPreferences = DesktopPreferences(),
    val playlists: List<DesktopPlaylist> = emptyList(),
    val channels: List<DesktopChannel> = emptyList(),
    val recordings: List<DesktopRecording> = emptyList(),
    val watchlists: List<DesktopWatchlist> = emptyList(),
)

object DesktopM3uExporter {
    fun exportWatchlist(watchlistName: String, channels: List<DesktopChannel>): String {
        val safeGroup = sanitizeAttr(watchlistName.ifBlank { "Watchlist" })
        val sb = StringBuilder()
        sb.append("#EXTM3U\n")
        channels.forEach { channel ->
            sb.append("#EXTINF:-1")
            if (!channel.epgChannelId.isNullOrBlank()) {
                sb.append(" tvg-id=\"").append(sanitizeAttr(channel.epgChannelId)).append("\"")
            }
            sb.append(" tvg-name=\"").append(sanitizeAttr(channel.name)).append("\"")
            if (!channel.logoUrl.isNullOrBlank()) {
                sb.append(" tvg-logo=\"").append(sanitizeAttr(channel.logoUrl)).append("\"")
            }
            sb.append(" group-title=\"").append(safeGroup).append("\"")
            sb.append(",").append(channel.name.replace("\n", " ").replace("\r", " ")).append("\n")
            if (!channel.userAgent.isNullOrBlank()) {
                sb.append("#EXTVLCOPT:http-user-agent=").append(sanitizeLine(channel.userAgent)).append("\n")
            }
            if (!channel.referrer.isNullOrBlank()) {
                sb.append("#EXTVLCOPT:http-referrer=").append(sanitizeLine(channel.referrer)).append("\n")
            }
            sb.append(sanitizeLine(channel.streamUrl)).append("\n")
        }
        return sb.toString()
    }

    fun suggestedFileName(watchlistName: String): String {
        val slug = watchlistName
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "watchlist" }
            .take(40)
        return "ofe-tv-$slug.m3u"
    }

    private fun sanitizeAttr(value: String): String =
        value.replace("\"", "'").replace("\n", " ").replace("\r", " ").trim()

    private fun sanitizeLine(value: String): String =
        value.replace("\n", "").replace("\r", "").trim()
}

object DesktopPinHasher {
    private const val PIN_SALT = "ofe_tv_parental_v1:"

    fun hashPin(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((PIN_SALT + pin.trim()).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
