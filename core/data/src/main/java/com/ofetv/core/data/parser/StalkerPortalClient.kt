package com.ofetv.core.data.parser

import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Client for Stalker / Ministra MAC-authenticated portals.
 */
@Singleton
class StalkerPortalClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchChannels(
        portalUrl: String,
        macAddress: String,
        playlistId: Long,
        userAgent: String? = null,
    ): List<Channel> = withContext(Dispatchers.IO) {
        val endpoint = normalizeEndpoint(portalUrl)
        val token = performHandshake(endpoint, macAddress, userAgent)
        val genres = fetchGenres(endpoint, macAddress, token, userAgent)
        val rawChannels = executePortalGet(
            url = "$endpoint?type=itv&action=get_all_channels&JsHttpRequest=1-xml",
            macAddress = macAddress,
            token = token,
            userAgent = userAgent,
        )
        parseChannelsJson(
            rawJson = rawChannels,
            genres = genres,
            playlistId = playlistId,
            userAgent = userAgent,
        )
    }

    suspend fun resolveStreamUrl(
        portalUrl: String,
        macAddress: String,
        cmd: String,
        userAgent: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val endpoint = normalizeEndpoint(portalUrl)
        val token = performHandshake(endpoint, macAddress, userAgent)
        val encodedCmd = java.net.URLEncoder.encode(cmd, "UTF-8")
        val body = executePortalGet(
            url = "$endpoint?type=itv&action=create_link&cmd=$encodedCmd&JsHttpRequest=1-xml",
            macAddress = macAddress,
            token = token,
            userAgent = userAgent,
        )
        val root = json.parseToJsonElement(body).jsonObject
        val js = root["js"]?.jsonObject
        val rawLink = js?.get("cmd")?.jsonPrimitive?.contentOrNull.orEmpty()
        rawLink.removePrefix("ffmpeg ").trim()
    }

    internal fun parseChannelsJson(
        rawJson: String,
        genres: Map<String, String>,
        playlistId: Long,
        userAgent: String? = null,
    ): List<Channel> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val dataArray = root["js"]?.jsonObject?.get("data")?.jsonArray ?: return emptyList()

        return dataArray.mapIndexedNotNull { idx, element ->
            val obj: JsonObject = element as? JsonObject ?: return@mapIndexedNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { null }
                ?: return@mapIndexedNotNull null
            val cmd = obj["cmd"]?.jsonPrimitive?.contentOrNull?.removePrefix("ffmpeg ")?.trim()
                ?: return@mapIndexedNotNull null
            val genreId = obj["tv_genre_id"]?.jsonPrimitive?.contentOrNull
            val logo = obj["logo"]?.jsonPrimitive?.contentOrNull?.ifBlank { null }
            val number = obj["number"]?.jsonPrimitive?.intOrNull ?: (idx + 1)
            val archiveDuration = obj["tv_archive_duration"]?.jsonPrimitive?.intOrNull ?: 0

            Channel(
                playlistId = playlistId,
                name = name,
                groupTitle = genres[genreId] ?: "Live TV",
                streamUrl = cmd,
                mediaType = MediaType.LIVE,
                logoUrl = logo,
                epgChannelId = obj["xmltv_id"]?.jsonPrimitive?.contentOrNull?.ifBlank { null },
                channelNumber = number,
                sortOrder = idx,
                catchupDays = archiveDuration / 24,
                userAgent = userAgent,
            )
        }
    }

    private fun performHandshake(
        endpoint: String,
        macAddress: String,
        userAgent: String?,
    ): String {
        val body = executePortalGet(
            url = "$endpoint?type=stb&action=handshake&token=&JsHttpRequest=1-xml",
            macAddress = macAddress,
            token = null,
            userAgent = userAgent,
        )
        val root = json.parseToJsonElement(body).jsonObject
        return root["js"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
            ?: throw IOException("Stalker portal handshake did not return a token")
    }

    private fun fetchGenres(
        endpoint: String,
        macAddress: String,
        token: String,
        userAgent: String?,
    ): Map<String, String> {
        val body = runCatching {
            executePortalGet(
                url = "$endpoint?type=itv&action=get_genres&JsHttpRequest=1-xml",
                macAddress = macAddress,
                token = token,
                userAgent = userAgent,
            )
        }.getOrNull() ?: return emptyMap()

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return emptyMap()
        val array = root["js"]?.jsonArray ?: return emptyMap()

        return buildMap {
            array.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                put(id, title)
            }
        }
    }

    private fun executePortalGet(
        url: String,
        macAddress: String,
        token: String?,
        userAgent: String?,
    ): String {
        val builder = Request.Builder()
            .url(url)
            .header("Cookie", "mac=${macAddress.uppercase()}; stb_lang=en; timezone=UTC")
            .header("User-Agent", userAgent?.ifBlank { null } ?: DEFAULT_STB_USER_AGENT)
            .header("X-User-Agent", "Model: MAG250; Link: WiFi")

        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }

        okHttpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Stalker portal HTTP ${response.code}")
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun normalizeEndpoint(portalUrl: String): String {
        val trimmed = portalUrl.trimEnd('/')
        return when {
            trimmed.endsWith(".php", ignoreCase = true) -> trimmed
            trimmed.endsWith("/c", ignoreCase = true) -> "${trimmed.removeSuffix("/c")}/portal.php"
            else -> "$trimmed/portal.php"
        }
    }

    companion object {
        private const val DEFAULT_STB_USER_AGENT =
            "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3"
    }
}
