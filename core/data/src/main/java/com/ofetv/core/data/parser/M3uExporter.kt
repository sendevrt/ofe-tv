package com.ofetv.core.data.parser

import com.ofetv.core.data.model.Channel

/**
 * Serializes a curated watchlist of stations into a standards-compliant M3U8/M3U playlist.
 */
object M3uExporter {

    fun exportWatchlist(
        watchlistName: String,
        channels: List<Channel>,
    ): String {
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
