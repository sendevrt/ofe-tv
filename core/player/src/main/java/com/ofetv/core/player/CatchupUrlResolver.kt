package com.ofetv.core.player

import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Resolves archive / catch-up stream URLs from EPG program times and channel catch-up attributes.
 * Supports Xtream Codes timeshift ("xc"), Flussonic ("flussonic"), "append"/"shift", and template ("default").
 */
object CatchupUrlResolver {

    fun canPlayCatchup(channel: Channel, program: EpgProgram, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (channel.catchupDays <= 0) return false
        val oldestAllowed = nowMs - channel.catchupDays * 24L * 60 * 60 * 1000
        return program.endEpochMs <= nowMs && program.startEpochMs >= oldestAllowed
    }

    fun resolve(channel: Channel, program: EpgProgram): String? {
        if (channel.catchupDays <= 0) return null

        val startSec = program.startEpochMs / 1000L
        val endSec = program.endEpochMs / 1000L
        val durationMin = ((endSec - startSec) / 60L).coerceAtLeast(1L)
        val durationSec = (endSec - startSec).coerceAtLeast(60L)

        val sourceTemplate = channel.catchupSource
        val type = channel.catchupType?.lowercase(Locale.ROOT).orEmpty()

        return when {
            !sourceTemplate.isNullOrBlank() && type == "append" -> {
                val suffix = substituteTokens(sourceTemplate, program.startEpochMs, startSec, endSec, durationSec)
                "${channel.streamUrl}$suffix"
            }
            !sourceTemplate.isNullOrBlank() -> {
                substituteTokens(sourceTemplate, program.startEpochMs, startSec, endSec, durationSec)
            }
            type == "xc" -> buildXtreamTimeshiftUrl(channel.streamUrl, program.startEpochMs, durationMin)
            type == "flussonic" -> buildFlussonicUrl(channel.streamUrl, startSec, durationSec)
            type == "shift" -> {
                val sep = if (channel.streamUrl.contains("?")) "&" else "?"
                "${channel.streamUrl}${sep}utc=$startSec&lutc=${System.currentTimeMillis() / 1000L}"
            }
            else -> buildXtreamTimeshiftUrl(channel.streamUrl, program.startEpochMs, durationMin)
        }
    }

    private fun buildXtreamTimeshiftUrl(liveUrl: String, startMs: Long, durationMin: Long): String? {
        // Standard Xtream live URL: http(s)://host/live/user/pass/streamId.ts
        val liveRegex = Regex("""^(https?://[^/]+)/live/([^/]+)/([^/]+)/(\d+)(\.[a-zA-Z0-9]+)?$""")
        val match = liveRegex.find(liveUrl) ?: return null
        val (base, user, pass, streamId, ext) = match.destructured
        val extension = ext.ifBlank { ".ts" }
        val fmt = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val formattedStart = fmt.format(Date(startMs))
        return "$base/timeshift/$user/$pass/$durationMin/$formattedStart/$streamId$extension"
    }

    private fun buildFlussonicUrl(liveUrl: String, startSec: Long, durationSec: Long): String {
        return when {
            liveUrl.endsWith("/index.m3u8") -> {
                liveUrl.removeSuffix("/index.m3u8") + "/archive-$startSec-$durationSec.m3u8"
            }
            liveUrl.endsWith("/mpegts") -> {
                liveUrl.removeSuffix("/mpegts") + "/timeshift_abs-$startSec.ts"
            }
            else -> {
                val sep = if (liveUrl.contains("?")) "&" else "?"
                "${liveUrl}${sep}utc=$startSec&duration=$durationSec"
            }
        }
    }

    private fun substituteTokens(
        template: String,
        startMs: Long,
        startSec: Long,
        endSec: Long,
        durationSec: Long,
    ): String {
        val utc = TimeZone.getTimeZone("UTC")
        fun fmt(pattern: String): String = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = utc
        }.format(Date(startMs))

        return template
            .replace("{utc}", startSec.toString())
            .replace("\${start}", startSec.toString())
            .replace("{start}", startSec.toString())
            .replace("{utcend}", endSec.toString())
            .replace("{end}", endSec.toString())
            .replace("{duration}", durationSec.toString())
            .replace("{Y}", fmt("yyyy"))
            .replace("{m}", fmt("MM"))
            .replace("{d}", fmt("dd"))
            .replace("{H}", fmt("HH"))
            .replace("{M}", fmt("mm"))
            .replace("{S}", fmt("ss"))
    }
}
