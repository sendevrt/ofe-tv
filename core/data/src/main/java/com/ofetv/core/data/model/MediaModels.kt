package com.ofetv.core.data.model

enum class PlaylistType {
    M3U,
    XTREAM_CODES,
    STALKER_PORTAL,
}

enum class MediaType {
    LIVE,
    MOVIE,
    SERIES,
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
    val customUserAgent: String? = null,
    val isEnabled: Boolean = true,
    val autoRefreshHours: Int = 12,
    val lastSyncedEpochMs: Long = 0L,
    val channelCount: Int = 0,
)

data class Channel(
    val id: Long = 0,
    val playlistId: Long,
    val name: String,
    val groupTitle: String,
    val streamUrl: String,
    val mediaType: MediaType = MediaType.LIVE,
    val logoUrl: String? = null,
    val epgChannelId: String? = null,
    val channelNumber: Int = 0,
    val sortOrder: Int = 0,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val catchupDays: Int = 0,
    val catchupType: String? = null,
    val catchupSource: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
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

enum class WatchlistIcon(val label: String) {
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

enum class WatchlistColor(val label: String, val argb: Long) {
    GOLD("Gold", 0xFFF59E0B),
    OCEAN("Ocean", 0xFF38BDF8),
    EMERALD("Emerald", 0xFF14B8A6),
    AMETHYST("Amethyst", 0xFFA78BFA),
    CRIMSON("Crimson", 0xFFFB7185),
    TERRACOTTA("Terracotta", 0xFFEA580C),
    LIME("Lime", 0xFF84CC16),
    ROSE("Rose", 0xFFF472B6),
}

data class Watchlist(
    val id: Long = 0,
    val name: String,
    val icon: WatchlistIcon = WatchlistIcon.STAR,
    val colorArgb: Long = WatchlistColor.GOLD.argb,
    val sortOrder: Int = 0,
    val createdAtEpochMs: Long = 0L,
    val itemCount: Int = 0,
)
