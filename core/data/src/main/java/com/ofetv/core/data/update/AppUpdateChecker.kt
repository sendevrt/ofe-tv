package com.ofetv.core.data.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class GitHubReleaseAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val body: String = "",
    val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

data class UpdateInfo(
    val latestVersion: String,
    val isUpdateAvailable: Boolean,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val releasePageUrl: String,
)

/**
 * Checks GitHub Releases for newer sideloadable APK builds and triggers the
 * Android system package installer without requiring an app store.
 */
@Singleton
class AppUpdateChecker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun checkForUpdate(
        currentVersion: String = CURRENT_APP_VERSION,
        repoSlug: String = DEFAULT_REPO_SLUG,
    ): UpdateInfo = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repoSlug/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "OFE-TV/$currentVersion")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GitHub Releases API returned HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            parseReleaseJson(body, currentVersion)
        }
    }

    suspend fun downloadAndPromptInstall(apkUrl: String): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updatesDir, "ofe-tv-update.apk")

        val request = Request.Builder().url(apkUrl).get().build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to download APK: HTTP ${response.code}")
            }
            val input = response.body?.byteStream() ?: throw IOException("Empty APK stream")
            FileOutputStream(apkFile).use { output ->
                input.copyTo(output)
            }
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        apkFile
    }

    fun parseReleaseJson(rawJson: String, currentVersion: String): UpdateInfo {
        val dto = json.decodeFromString<GitHubReleaseDto>(rawJson)
        val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        val cleanLatest = dto.tagName.trim().removePrefix("v").removePrefix("V")
        return UpdateInfo(
            latestVersion = cleanLatest.ifBlank { currentVersion },
            isUpdateAvailable = isNewerVersion(cleanLatest, currentVersion),
            releaseNotes = dto.body.trim(),
            apkDownloadUrl = apkAsset?.browserDownloadUrl?.ifBlank { null },
            releasePageUrl = dto.htmlUrl,
        )
    }

    companion object {
        const val DEFAULT_REPO_SLUG = "sendevrt/ofe-tv"
        const val CURRENT_APP_VERSION = "1.3.6"

        fun isNewerVersion(latest: String, current: String): Boolean {
            val lParts = parseSemverParts(latest)
            val cParts = parseSemverParts(current)
            val maxLen = maxOf(lParts.size, cParts.size)
            for (i in 0 until maxLen) {
                val l = lParts.getOrElse(i) { 0 }
                val c = cParts.getOrElse(i) { 0 }
                if (l != c) return l > c
            }
            return false
        }

        private fun parseSemverParts(version: String): List<Int> =
            version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .split(".")
                .map { it.toIntOrNull() ?: 0 }
    }
}
