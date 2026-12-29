package com.ofetv.core.data.metadata

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class TmdbSearchResponseDto(
    val results: List<TmdbMediaItemDto> = emptyList(),
)

@Serializable
data class TmdbMediaItemDto(
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
)

data class VodMetadata(
    val title: String,
    val overview: String,
    val rating: Double,
    val releaseYear: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
)

/**
 * Optional TMDB metadata lookup client for VOD movies and series.
 * Requires a user-supplied TMDB API key configured in Settings.
 */
@Singleton
class TmdbMetadataClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cache = ConcurrentHashMap<String, VodMetadata>()

    suspend fun lookupByTitle(rawTitle: String, apiKey: String): VodMetadata? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext null
        val cleaned = normalizeTitle(rawTitle)
        if (cleaned.isBlank()) return@withContext null

        cache[cleaned]?.let { return@withContext it }

        val url = "https://api.themoviedb.org/3/search/multi".toHttpUrl()
            .newBuilder()
            .addQueryParameter("api_key", apiKey.trim())
            .addQueryParameter("query", cleaned)
            .addQueryParameter("include_adult", "false")
            .build()

        val request = Request.Builder().url(url).get().build()
        val rawJson = runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.string()
            }
        }.getOrNull() ?: return@withContext null

        parseFirstResult(rawJson)?.also { cache[cleaned] = it }
    }

    fun parseFirstResult(rawJson: String): VodMetadata? {
        val response = runCatching {
            json.decodeFromString<TmdbSearchResponseDto>(rawJson)
        }.getOrNull() ?: return null

        val best = response.results.firstOrNull { !it.title.isNullOrBlank() || !it.name.isNullOrBlank() }
            ?: return null

        val date = best.releaseDate?.ifBlank { null } ?: best.firstAirDate?.ifBlank { null }
        return VodMetadata(
            title = best.title ?: best.name.orEmpty(),
            overview = best.overview.orEmpty(),
            rating = best.voteAverage,
            releaseYear = date?.take(4),
            posterUrl = best.posterPath?.let { "$IMAGE_BASE_URL/w500$it" },
            backdropUrl = best.backdropPath?.let { "$IMAGE_BASE_URL/w1280$it" },
        )
    }

    companion object {
        private const val IMAGE_BASE_URL = "https://image.tmdb.org/t/p"

        fun normalizeTitle(rawTitle: String): String = rawTitle
            .replace(Regex("""\[[^\]]*]"""), " ")
            .replace(Regex("""\(\d{4}\)"""), " ")
            .replace(Regex("""\b(4K|UHD|FHD|HD|1080p|720p|2160p|HEVC|H\.?265|H\.?264)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
