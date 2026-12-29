package com.ofetv.desktop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory

data class DesktopM3uResult(
    val discoveredEpgUrl: String?,
    val channels: List<DesktopChannel>,
)

object DesktopM3uParser {
    private val ATTR_REGEX = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    fun parse(inputStream: InputStream, playlistId: String, defaultUserAgent: String? = null): DesktopM3uResult {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
        val channels = mutableListOf<DesktopChannel>()
        var discoveredEpgUrl: String? = null
        var pendingAttrs: Map<String, String> = emptyMap()
        var pendingName: String? = null
        var pendingExtGrp: String? = null
        var pendingUa: String? = null
        var pendingRef: String? = null
        var idx = 0

        reader.forEachLine { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachLine
            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    val attrs = extractAttrs(line)
                    discoveredEpgUrl = attrs["x-tvg-url"] ?: attrs["url-tvg"] ?: attrs["tvg-url"]
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val comma = findComma(line)
                    val meta = if (comma >= 0) line.substring(0, comma) else line
                    pendingName = if (comma >= 0) line.substring(comma + 1).trim() else ""
                    pendingAttrs = extractAttrs(meta)
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    pendingExtGrp = line.substringAfter(":").trim().ifEmpty { null }
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(":").trim()
                    if (opt.startsWith("http-user-agent=", ignoreCase = true)) {
                        pendingUa = opt.substringAfter("=").trim()
                    } else if (opt.startsWith("http-referrer=", ignoreCase = true)) {
                        pendingRef = opt.substringAfter("=").trim()
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val name = pendingName?.ifBlank { null }
                        ?: pendingAttrs["tvg-name"]?.ifBlank { null }
                        ?: "Channel ${idx + 1}"
                    val group = pendingAttrs["group-title"]?.ifBlank { null } ?: pendingExtGrp ?: "Uncategorized"
                    val chNo = pendingAttrs["tvg-chno"]?.toIntOrNull() ?: (idx + 1)
                    val catchupDays = pendingAttrs["catchup-days"]?.toIntOrNull() ?: 0
                    channels += DesktopChannel(
                        id = "${playlistId}_${idx++}",
                        playlistId = playlistId,
                        name = name,
                        groupTitle = group,
                        streamUrl = line,
                        mediaType = inferType(line, group),
                        logoUrl = pendingAttrs["tvg-logo"]?.ifBlank { null },
                        epgChannelId = pendingAttrs["tvg-id"]?.ifBlank { null },
                        channelNumber = chNo,
                        catchupDays = catchupDays,
                        catchupType = pendingAttrs["catchup"]?.ifBlank { null },
                        catchupSource = pendingAttrs["catchup-source"]?.ifBlank { null },
                        userAgent = pendingUa ?: defaultUserAgent,
                        referrer = pendingRef,
                    )
                    pendingAttrs = emptyMap()
                    pendingName = null
                    pendingExtGrp = null
                    pendingUa = null
                    pendingRef = null
                }
            }
        }
        return DesktopM3uResult(discoveredEpgUrl, channels)
    }

    private fun extractAttrs(line: String): Map<String, String> =
        ATTR_REGEX.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

    private fun findComma(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun inferType(url: String, group: String): DesktopMediaType {
        val u = url.lowercase()
        val g = group.lowercase()
        return when {
            u.contains("/series/") || g.contains("series") -> DesktopMediaType.SERIES
            u.contains("/movie/") || u.endsWith(".mp4") || u.endsWith(".mkv") -> DesktopMediaType.MOVIE
            else -> DesktopMediaType.LIVE
        }
    }
}

object DesktopXmltvParser {
    private val FORMAT_WITH_TZ = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply { isLenient = false }
    }
    private val FORMAT_NO_TZ = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
    }

    fun parse(inputStream: InputStream, maxPrograms: Int = 25_000): Map<String, List<DesktopEpgProgram>> {
        val stream = unwrapGzipIfNeeded(inputStream)
        val sax = SAXParserFactory.newInstance().newSAXParser()
        val result = HashMap<String, MutableList<DesktopEpgProgram>>()
        var count = 0

        val handler = object : DefaultHandler() {
            private var inProg = false
            private var chId = ""
            private var startMs = 0L
            private var endMs = 0L
            private var tag: String? = null
            private val buf = StringBuilder()
            private var title = ""
            private var desc: String? = null
            private var cat: String? = null

            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                when (qName.lowercase(Locale.ROOT)) {
                    "programme" -> {
                        inProg = true
                        chId = attributes.getValue("channel").orEmpty().trim()
                        startMs = parseTimestamp(attributes.getValue("start"))
                        endMs = parseTimestamp(attributes.getValue("stop"))
                        title = ""
                        desc = null
                        cat = null
                    }
                    "title", "desc", "category" -> if (inProg) {
                        tag = qName.lowercase(Locale.ROOT)
                        buf.setLength(0)
                    }
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inProg && tag != null) buf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                if (!inProg) return
                when (qName.lowercase(Locale.ROOT)) {
                    "title" -> { if (title.isEmpty()) title = buf.toString().trim(); tag = null }
                    "desc" -> { if (desc == null) desc = buf.toString().trim().ifEmpty { null }; tag = null }
                    "category" -> { if (cat == null) cat = buf.toString().trim().ifEmpty { null }; tag = null }
                    "programme" -> {
                        if (count < maxPrograms && chId.isNotEmpty() && title.isNotEmpty() && endMs > startMs) {
                            result.getOrPut(chId) { mutableListOf() }.add(
                                DesktopEpgProgram(chId, title, desc, cat, startMs, endMs),
                            )
                            count++
                        }
                        inProg = false
                        tag = null
                    }
                }
            }
        }
        stream.use { sax.parse(it, handler) }
        return result
    }

    private fun unwrapGzipIfNeeded(inputStream: InputStream): InputStream {
        val pushback = PushbackInputStream(BufferedInputStream(inputStream), 2)
        val header = ByteArray(2)
        val read = pushback.read(header)
        if (read > 0) pushback.unread(header, 0, read)
        val isGzip = read == 2 && (header[0].toInt() and 0xFF) == 0x1F && (header[1].toInt() and 0xFF) == 0x8B
        return if (isGzip) GZIPInputStream(pushback) else pushback
    }

    fun parseTimestamp(raw: String?): Long {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 14) return 0L
        return runCatching {
            if (trimmed.length > 14) FORMAT_WITH_TZ.get()?.parse(trimmed)?.time ?: 0L
            else FORMAT_NO_TZ.get()?.parse(trimmed)?.time ?: 0L
        }.getOrDefault(0L)
    }
}

@Serializable
private data class DesktopXtreamCatDto(
    @SerialName("category_id") val id: String = "",
    @SerialName("category_name") val name: String = "Live TV",
)

@Serializable
private data class DesktopXtreamLiveDto(
    val num: Int = 0,
    val name: String = "",
    @SerialName("stream_id") val streamId: Long = 0,
    @SerialName("stream_icon") val icon: String? = null,
    @SerialName("epg_channel_id") val epgId: String? = null,
    @SerialName("category_id") val catId: String? = null,
    @SerialName("tv_archive") val tvArchive: Int = 0,
    @SerialName("tv_archive_duration") val tvArchiveDuration: Int = 0,
)

class DesktopPlaylistFetcher(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    suspend fun syncPlaylist(playlist: DesktopPlaylist): DesktopM3uResult = withContext(Dispatchers.IO) {
        when (playlist.type) {
            DesktopPlaylistType.M3U -> fetchM3u(playlist)
            DesktopPlaylistType.XTREAM_CODES -> fetchXtream(playlist)
            DesktopPlaylistType.STALKER_PORTAL -> fetchStalker(playlist)
        }
    }

    suspend fun fetchEpg(epgUrl: String, userAgent: String? = null): Map<String, List<DesktopEpgProgram>> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(epgUrl).apply {
                if (!userAgent.isNullOrBlank()) header("User-Agent", userAgent)
            }.get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("EPG HTTP ${resp.code}")
                val stream = resp.body?.byteStream() ?: throw IOException("Empty EPG body")
                DesktopXmltvParser.parse(stream)
            }
        }

    private fun fetchM3u(playlist: DesktopPlaylist): DesktopM3uResult {
        val local = File(playlist.url.removePrefix("file://"))
        if (local.exists() && local.isFile) {
            return local.inputStream().use { DesktopM3uParser.parse(it, playlist.id, playlist.customUserAgent) }
        }
        val req = Request.Builder().url(playlist.url).apply {
            if (!playlist.customUserAgent.isNullOrBlank()) header("User-Agent", playlist.customUserAgent)
        }.get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("M3U HTTP ${resp.code}")
            val stream = resp.body?.byteStream() ?: throw IOException("Empty M3U body")
            return DesktopM3uParser.parse(stream, playlist.id, playlist.customUserAgent)
        }
    }

    private fun fetchXtream(playlist: DesktopPlaylist): DesktopM3uResult {
        val base = playlist.url.trimEnd('/')
        val user = playlist.username.orEmpty()
        val pass = playlist.password.orEmpty()

        fun action(act: String): String {
            val url = "$base/player_api.php".toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("username", user)
                .addQueryParameter("password", pass)
                .addQueryParameter("action", act)
                .build()
            client.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Xtream $act HTTP ${resp.code}")
                return resp.body?.string().orEmpty()
            }
        }

        val catMap = runCatching {
            json.decodeFromString<List<DesktopXtreamCatDto>>(action("get_live_categories"))
                .associate { it.id to it.name }
        }.getOrDefault(emptyMap())

        val streams = json.decodeFromString<List<DesktopXtreamLiveDto>>(action("get_live_streams"))
        val channels = streams.mapIndexed { idx, dto ->
            DesktopChannel(
                id = "${playlist.id}_xc_${dto.streamId}",
                playlistId = playlist.id,
                name = dto.name.ifBlank { "Channel ${dto.streamId}" },
                groupTitle = catMap[dto.catId] ?: "Live TV",
                streamUrl = "$base/live/$user/$pass/${dto.streamId}.ts",
                logoUrl = dto.icon?.ifBlank { null },
                epgChannelId = dto.epgId?.ifBlank { null },
                channelNumber = if (dto.num > 0) dto.num else idx + 1,
                catchupDays = if (dto.tvArchive == 1) dto.tvArchiveDuration else 0,
                catchupType = if (dto.tvArchive == 1) "xc" else null,
                userAgent = playlist.customUserAgent,
            )
        }
        return DesktopM3uResult("$base/xmltv.php?username=$user&password=$pass", channels)
    }

    private fun fetchStalker(playlist: DesktopPlaylist): DesktopM3uResult {
        val base = playlist.url.trimEnd('/')
        val endpoint = if (base.endsWith(".php")) base else "$base/portal.php"
        val mac = playlist.macAddress.orEmpty().uppercase()

        fun call(url: String, token: String? = null): String {
            val req = Request.Builder().url(url)
                .header("Cookie", "mac=$mac; stb_lang=en; timezone=UTC")
                .header("X-User-Agent", "Model: MAG250; Link: WiFi")
                .apply { if (!token.isNullOrBlank()) header("Authorization", "Bearer $token") }
                .get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Stalker HTTP ${resp.code}")
                return resp.body?.string().orEmpty()
            }
        }

        val handshake = json.parseToJsonElement(call("$endpoint?type=stb&action=handshake&token=&JsHttpRequest=1-xml")).jsonObject
        val token = handshake["js"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
            ?: throw IOException("Stalker handshake failed")
        val raw = call("$endpoint?type=itv&action=get_all_channels&JsHttpRequest=1-xml", token)
        val arr = json.parseToJsonElement(raw).jsonObject["js"]?.jsonObject?.get("data")?.jsonArray ?: return DesktopM3uResult(null, emptyList())
        val channels = arr.mapIndexedNotNull { idx, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
            val cmd = obj["cmd"]?.jsonPrimitive?.contentOrNull?.removePrefix("ffmpeg ")?.trim() ?: return@mapIndexedNotNull null
            DesktopChannel(
                id = "${playlist.id}_st_$idx",
                playlistId = playlist.id,
                name = name,
                groupTitle = "Live TV",
                streamUrl = cmd,
                channelNumber = obj["number"]?.jsonPrimitive?.intOrNull ?: (idx + 1),
                epgChannelId = obj["xmltv_id"]?.jsonPrimitive?.contentOrNull,
            )
        }
        return DesktopM3uResult(null, channels)
    }

    companion object {
        fun resolveCatchupUrl(channel: DesktopChannel, program: DesktopEpgProgram): String? {
            if (channel.catchupDays <= 0) return null
            val startSec = program.startEpochMs / 1000L
            val durationMin = ((program.endEpochMs - program.startEpochMs) / 60_000L).coerceAtLeast(1L)
            val regex = Regex("""^(https?://[^/]+)/live/([^/]+)/([^/]+)/(\d+)(\.[a-zA-Z0-9]+)?$""")
            val match = regex.find(channel.streamUrl) ?: return null
            val (base, user, pass, streamId, ext) = match.destructured
            val fmt = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            return "$base/timeshift/$user/$pass/$durationMin/${fmt.format(Date(program.startEpochMs))}/$streamId${ext.ifBlank { ".ts" }}"
        }

        fun newId(): String = UUID.randomUUID().toString()
    }
}
