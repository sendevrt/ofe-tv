package com.ofetv.core.data.parser

import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class XtreamSyncResult(
    val channels: List<Channel>,
    val epgUrl: String,
)

@Serializable
data class XtreamCategoryDto(
    @SerialName("category_id") val categoryId: String = "",
    @SerialName("category_name") val categoryName: String = "Uncategorized",
)

@Serializable
data class XtreamLiveStreamDto(
    @SerialName("num") val num: Int = 0,
    @SerialName("name") val name: String = "",
    @SerialName("stream_id") val streamId: Long = 0,
    @SerialName("stream_icon") val streamIcon: String? = null,
    @SerialName("epg_channel_id") val epgChannelId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("tv_archive") val tvArchive: Int = 0,
    @SerialName("tv_archive_duration") val tvArchiveDuration: Int = 0,
)

@Serializable
data class XtreamVodStreamDto(
    @SerialName("num") val num: Int = 0,
    @SerialName("name") val name: String = "",
    @SerialName("stream_id") val streamId: Long = 0,
    @SerialName("stream_icon") val streamIcon: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("container_extension") val containerExtension: String? = "mp4",
)

/**
 * Native client for Xtream Codes compatible portals.
 */
@Singleton
class XtreamCodesClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun fetchAll(
        serverUrl: String,
        username: String,
        password: String,
        playlistId: Long,
        userAgent: String? = null,
    ): XtreamSyncResult = withContext(Dispatchers.IO) {
        val base = serverUrl.trimEnd('/')

        val liveCategoriesJson = getAction(base, username, password, "get_live_categories", userAgent)
        val liveStreamsJson = getAction(base, username, password, "get_live_streams", userAgent)
        val vodCategoriesJson = runCatching {
            getAction(base, username, password, "get_vod_categories", userAgent)
        }.getOrDefault("[]")
        val vodStreamsJson = runCatching {
            getAction(base, username, password, "get_vod_streams", userAgent)
        }.getOrDefault("[]")

        val liveChannels = parseLiveStreamsJson(
            baseUrl = base,
            username = username,
            password = password,
            playlistId = playlistId,
            categoriesJson = liveCategoriesJson,
            streamsJson = liveStreamsJson,
            userAgent = userAgent,
        )

        val vodChannels = parseVodStreamsJson(
            baseUrl = base,
            username = username,
            password = password,
            playlistId = playlistId,
            categoriesJson = vodCategoriesJson,
            streamsJson = vodStreamsJson,
            startSortOrder = liveChannels.size,
            userAgent = userAgent,
        )

        val epgUrl = "$base/xmltv.php?username=$username&password=$password"
        XtreamSyncResult(
            channels = liveChannels + vodChannels,
            epgUrl = epgUrl,
        )
    }

    fun parseLiveStreamsJson(
        baseUrl: String,
        username: String,
        password: String,
        playlistId: Long,
        categoriesJson: String,
        streamsJson: String,
        userAgent: String? = null,
    ): List<Channel> {
        val base = baseUrl.trimEnd('/')
        val categoryMap = runCatching {
            json.decodeFromString<List<XtreamCategoryDto>>(categoriesJson)
                .associate { it.categoryId to it.categoryName }
        }.getOrDefault(emptyMap())

        val streams = json.decodeFromString<List<XtreamLiveStreamDto>>(streamsJson)
        return streams.mapIndexed { idx, dto ->
            Channel(
                playlistId = playlistId,
                name = dto.name.ifBlank { "Channel ${dto.streamId}" },
                groupTitle = categoryMap[dto.categoryId] ?: "Live TV",
                streamUrl = "$base/live/$username/$password/${dto.streamId}.ts",
                mediaType = MediaType.LIVE,
                logoUrl = dto.streamIcon?.ifBlank { null },
                epgChannelId = dto.epgChannelId?.ifBlank { null },
                channelNumber = if (dto.num > 0) dto.num else idx + 1,
                sortOrder = idx,
                catchupDays = if (dto.tvArchive == 1) dto.tvArchiveDuration else 0,
                catchupType = if (dto.tvArchive == 1) "xc" else null,
                userAgent = userAgent,
            )
        }
    }

    fun parseVodStreamsJson(
        baseUrl: String,
        username: String,
        password: String,
        playlistId: Long,
        categoriesJson: String,
        streamsJson: String,
        startSortOrder: Int = 0,
        userAgent: String? = null,
    ): List<Channel> {
        val base = baseUrl.trimEnd('/')
        val categoryMap = runCatching {
            json.decodeFromString<List<XtreamCategoryDto>>(categoriesJson)
                .associate { it.categoryId to it.categoryName }
        }.getOrDefault(emptyMap())

        val streams = json.decodeFromString<List<XtreamVodStreamDto>>(streamsJson)
        return streams.mapIndexed { idx, dto ->
            val ext = dto.containerExtension?.ifBlank { "mp4" } ?: "mp4"
            Channel(
                playlistId = playlistId,
                name = dto.name.ifBlank { "Movie ${dto.streamId}" },
                groupTitle = categoryMap[dto.categoryId] ?: "Movies",
                streamUrl = "$base/movie/$username/$password/${dto.streamId}.$ext",
                mediaType = MediaType.MOVIE,
                logoUrl = dto.streamIcon?.ifBlank { null },
                channelNumber = if (dto.num > 0) dto.num else idx + 1,
                sortOrder = startSortOrder + idx,
                userAgent = userAgent,
            )
        }
    }

    private fun getAction(
        baseUrl: String,
        username: String,
        password: String,
        action: String,
        userAgent: String?,
    ): String {
        val url = "$baseUrl/player_api.php".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("username", username)
            ?.addQueryParameter("password", password)
            ?.addQueryParameter("action", action)
            ?.build()
            ?: throw IOException("Invalid Xtream server URL: $baseUrl")

        val reqBuilder = Request.Builder().url(url).get()
        if (!userAgent.isNullOrBlank()) {
            reqBuilder.header("User-Agent", userAgent)
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Xtream API error ${response.code} for action=$action")
            }
            return response.body?.string().orEmpty()
        }
    }
}
