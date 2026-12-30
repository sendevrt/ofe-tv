package com.ofetv.desktop.data

import com.ofetv.desktop.DesktopBuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DesktopLocalStorage(
    private val baseDir: File = File(System.getProperty("user.home"), ".ofe-tv"),
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val stateFile: File
    private val epgCacheFile: File

    init {
        baseDir.mkdirs()
        stateFile = File(baseDir, "state.json")
        epgCacheFile = File(baseDir, "epg_cache.json")
    }

    fun load(): DesktopStateStore {
        if (!stateFile.exists()) return DesktopStateStore()
        return runCatching {
            json.decodeFromString<DesktopStateStore>(stateFile.readText(Charsets.UTF_8))
        }.getOrDefault(DesktopStateStore())
    }

    fun save(state: DesktopStateStore) {
        runCatching {
            stateFile.writeText(json.encodeToString(state), Charsets.UTF_8)
        }
    }

    fun loadEpgCache(): Map<String, List<DesktopEpgProgram>> {
        if (!epgCacheFile.exists()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, List<DesktopEpgProgram>>>(epgCacheFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyMap())
    }

    fun saveEpgCache(epg: Map<String, List<DesktopEpgProgram>>) {
        runCatching {
            epgCacheFile.writeText(json.encodeToString(epg), Charsets.UTF_8)
        }
    }

    fun recordingsDirectory(): File {
        val os = System.getProperty("os.name").lowercase()
        val mediaRoot = if (os.contains("mac")) {
            File(System.getProperty("user.home"), "Movies")
        } else {
            File(System.getProperty("user.home"), "Videos")
        }
        return File(mediaRoot, "OfeTvRecordings").apply { mkdirs() }
    }
}

class DesktopDvrRecorder(
    private val okHttpClient: OkHttpClient,
    private val storage: DesktopLocalStorage,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun startRecording(
        channel: DesktopChannel,
        onUpdate: (DesktopRecording) -> Unit,
    ): DesktopRecording {
        val id = UUID.randomUUID().toString()
        val safeName = channel.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val startedAt = System.currentTimeMillis()
        val outFile = File(storage.recordingsDirectory(), "${safeName}_$startedAt.ts")
        val initial = DesktopRecording(
            id = id,
            channelName = channel.name,
            programTitle = "Live Recording",
            filePath = outFile.absolutePath,
            startedAtEpochMs = startedAt,
            status = "RECORDING",
        )
        onUpdate(initial)

        val job = scope.launch {
            var written = 0L
            try {
                val req = Request.Builder().url(channel.streamUrl).apply {
                    channel.userAgent?.ifBlank { null }?.let { header("User-Agent", it) }
                    channel.referrer?.ifBlank { null }?.let { header("Referer", it) }
                }.get().build()

                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        onUpdate(initial.copy(status = "FAILED", endedAtEpochMs = System.currentTimeMillis()))
                        return@launch
                    }
                    val input = resp.body?.byteStream() ?: return@launch
                    val buf = ByteArray(16 * 1024)
                    var lastEmit = System.currentTimeMillis()
                    FileOutputStream(outFile).use { fos ->
                        while (isActive) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            fos.write(buf, 0, r)
                            written += r
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 2_000L) {
                                onUpdate(initial.copy(bytesWritten = written))
                                lastEmit = now
                            }
                        }
                    }
                }
                onUpdate(initial.copy(bytesWritten = written, status = "COMPLETED", endedAtEpochMs = System.currentTimeMillis()))
            } catch (_: CancellationException) {
                onUpdate(initial.copy(bytesWritten = written, status = "COMPLETED", endedAtEpochMs = System.currentTimeMillis()))
            } catch (_: Exception) {
                onUpdate(
                    initial.copy(
                        bytesWritten = written,
                        status = if (written > 0L) "COMPLETED" else "FAILED",
                        endedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            } finally {
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
        return initial
    }

    fun stopRecording(id: String) {
        activeJobs.remove(id)?.cancel()
    }
}

/**
 * Lightweight, always-on anonymous PostHog HTTP client for macOS & Windows.
 * Automatically tags every event with `system = "ofe-tv-macos"` or `"ofe-tv-windows"`.
 */
class DesktopPostHogClient(private val okHttpClient: OkHttpClient) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val anonymousDistinctId = UUID.randomUUID().toString()

    fun systemTag(): String {
        val os = System.getProperty("os.name").lowercase()
        return when {
            os.contains("mac") -> "ofe-tv-macos"
            os.contains("win") -> "ofe-tv-windows"
            else -> "ofe-tv-desktop"
        }
    }

    fun track(event: String, properties: Map<String, String> = emptyMap()) {
        val apiKey = DesktopBuildConfig.POSTHOG_API_KEY.trim()
        if (apiKey.isEmpty()) return
        val host = DesktopBuildConfig.POSTHOG_HOST.trimEnd('/')

        val payload = buildJsonObject {
            put("api_key", apiKey)
            put("event", event)
            put("distinct_id", anonymousDistinctId)
            putJsonObject("properties") {
                put("system", systemTag())
                put("\$process_person_profile", false)
                put("app_version", DesktopBuildConfig.VERSION_NAME)
                properties.forEach { (k, v) -> put(k, v) }
            }
        }.toString()

        scope.launch {
            runCatching {
                val req = Request.Builder()
                    .url("$host/capture/")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                okHttpClient.newCall(req).execute().close()
            }
        }
    }
}
