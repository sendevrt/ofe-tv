package com.ofetv.core.data.parser

import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.MediaType
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

data class M3uParseResult(
    val discoveredEpgUrl: String?,
    val channels: List<Channel>,
)

/**
 * Streaming line-by-line M3U / M3U8 parser designed for low-RAM TV devices.
 * Supports standard #EXTM3U headers, #EXTINF attributes, #EXTGRP, and #EXTVLCOPT.
 */
@Singleton
class M3uParser @Inject constructor() {

    fun parse(
        inputStream: InputStream,
        playlistId: Long,
        defaultUserAgent: String? = null,
    ): M3uParseResult {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
        val channels = mutableListOf<Channel>()
        var discoveredEpgUrl: String? = null

        var pendingAttrs: Map<String, String> = emptyMap()
        var pendingName: String? = null
        var pendingExtGrp: String? = null
        var pendingUserAgent: String? = null
        var pendingReferrer: String? = null
        var sortIndex = 0

        reader.forEachLine { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEachLine

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    val headerAttrs = extractAttributes(line)
                    discoveredEpgUrl = headerAttrs["x-tvg-url"]
                        ?: headerAttrs["url-tvg"]
                        ?: headerAttrs["tvg-url"]
                }

                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val commaIdx = findDisplayTitleComma(line)
                    val metaPart = if (commaIdx >= 0) line.substring(0, commaIdx) else line
                    pendingName = if (commaIdx >= 0) line.substring(commaIdx + 1).trim() else ""
                    pendingAttrs = extractAttributes(metaPart)
                }

                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    pendingExtGrp = line.substringAfter(":").trim().ifEmpty { null }
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(":").trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                            pendingUserAgent = opt.substringAfter("=").trim()
                        }
                        opt.startsWith("http-referrer=", ignoreCase = true) -> {
                            pendingReferrer = opt.substringAfter("=").trim()
                        }
                    }
                }

                line.startsWith("#") -> {
                    // Ignore other comment/directive lines such as #KODIPROP
                }

                else -> {
                    val name = pendingName?.ifBlank { null }
                        ?: pendingAttrs["tvg-name"]?.ifBlank { null }
                        ?: "Channel ${sortIndex + 1}"

                    val group = pendingAttrs["group-title"]?.ifBlank { null }
                        ?: pendingExtGrp
                        ?: "Uncategorized"

                    val channelNumber = pendingAttrs["tvg-chno"]?.toIntOrNull()
                        ?: pendingAttrs["chno"]?.toIntOrNull()
                        ?: (sortIndex + 1)

                    val catchupDays = pendingAttrs["catchup-days"]?.toIntOrNull()
                        ?: pendingAttrs["tvg-rec"]?.toIntOrNull()
                        ?: 0

                    channels += Channel(
                        playlistId = playlistId,
                        name = name,
                        groupTitle = group,
                        streamUrl = line,
                        mediaType = inferMediaType(line, group),
                        logoUrl = pendingAttrs["tvg-logo"]?.ifBlank { null },
                        epgChannelId = pendingAttrs["tvg-id"]?.ifBlank { null },
                        channelNumber = channelNumber,
                        sortOrder = sortIndex++,
                        catchupDays = catchupDays,
                        catchupType = pendingAttrs["catchup"]?.ifBlank { null },
                        catchupSource = pendingAttrs["catchup-source"]?.ifBlank { null },
                        userAgent = pendingUserAgent ?: defaultUserAgent,
                        referrer = pendingReferrer,
                    )

                    pendingAttrs = emptyMap()
                    pendingName = null
                    pendingExtGrp = null
                    pendingUserAgent = null
                    pendingReferrer = null
                }
            }
        }

        return M3uParseResult(
            discoveredEpgUrl = discoveredEpgUrl,
            channels = channels,
        )
    }

    private fun extractAttributes(line: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        ATTR_REGEX.findAll(line).forEach { match ->
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2]
            result[key] = value
        }
        return result
    }

    private fun findDisplayTitleComma(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun inferMediaType(url: String, group: String): MediaType {
        val lowerUrl = url.lowercase()
        val lowerGroup = group.lowercase()
        return when {
            lowerUrl.contains("/series/") || lowerGroup.contains("series") -> MediaType.SERIES
            lowerUrl.contains("/movie/") ||
                lowerUrl.endsWith(".mp4") ||
                lowerUrl.endsWith(".mkv") ||
                lowerUrl.endsWith(".avi") -> MediaType.MOVIE
            else -> MediaType.LIVE
        }
    }

    companion object {
        private val ATTR_REGEX = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")
    }
}
