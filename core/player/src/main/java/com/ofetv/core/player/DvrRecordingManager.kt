package com.ofetv.core.player

import android.content.Context
import android.os.Environment
import com.ofetv.core.data.db.RecordingDao
import com.ofetv.core.data.db.RecordingEntity
import com.ofetv.core.data.model.Channel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local DVR recording manager that captures live transport streams to app-external Movies storage
 * and tracks recording state in Room.
 */
@Singleton
class DvrRecordingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val recordingDao: RecordingDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    fun observeRecordings(): Flow<List<RecordingEntity>> = recordingDao.observeRecordings()

    fun isChannelRecording(recordingId: Long): Boolean = activeJobs[recordingId]?.isActive == true

    suspend fun startRecording(channel: Channel, programTitle: String? = null): Long {
        val dir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
            "OfeTvRecordings",
        ).apply { mkdirs() }

        val safeName = channel.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val startedAt = System.currentTimeMillis()
        val outputFile = File(dir, "${safeName}_$startedAt.ts")

        val recordingId = recordingDao.insert(
            RecordingEntity(
                channelName = channel.name,
                programTitle = programTitle?.ifBlank { null } ?: "Live Recording",
                streamUrl = channel.streamUrl,
                filePath = outputFile.absolutePath,
                startedAtEpochMs = startedAt,
                status = STATUS_RECORDING,
            ),
        )

        val job = scope.launch {
            var totalBytes = 0L
            try {
                val reqBuilder = Request.Builder().url(channel.streamUrl).get()
                channel.userAgent?.ifBlank { null }?.let { reqBuilder.header("User-Agent", it) }
                channel.referrer?.ifBlank { null }?.let { reqBuilder.header("Referer", it) }

                okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        recordingDao.updateProgress(
                            id = recordingId,
                            bytes = 0L,
                            status = STATUS_FAILED,
                            endedAt = System.currentTimeMillis(),
                        )
                        return@launch
                    }

                    val input = response.body?.byteStream() ?: return@launch
                    val buffer = ByteArray(16 * 1024)
                    var lastDbUpdate = System.currentTimeMillis()

                    FileOutputStream(outputFile).use { fos ->
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            fos.write(buffer, 0, read)
                            totalBytes += read
                            val now = System.currentTimeMillis()
                            if (now - lastDbUpdate >= 2_000L) {
                                recordingDao.updateProgress(recordingId, totalBytes, STATUS_RECORDING, 0L)
                                lastDbUpdate = now
                            }
                        }
                    }
                }

                recordingDao.updateProgress(
                    id = recordingId,
                    bytes = totalBytes,
                    status = STATUS_COMPLETED,
                    endedAt = System.currentTimeMillis(),
                )
            } catch (_: CancellationException) {
                recordingDao.updateProgress(
                    id = recordingId,
                    bytes = totalBytes,
                    status = STATUS_COMPLETED,
                    endedAt = System.currentTimeMillis(),
                )
            } catch (_: Exception) {
                recordingDao.updateProgress(
                    id = recordingId,
                    bytes = totalBytes,
                    status = if (totalBytes > 0L) STATUS_COMPLETED else STATUS_FAILED,
                    endedAt = System.currentTimeMillis(),
                )
            } finally {
                activeJobs.remove(recordingId)
            }
        }

        activeJobs[recordingId] = job
        return recordingId
    }

    fun stopRecording(recordingId: Long) {
        activeJobs.remove(recordingId)?.cancel()
    }

    suspend fun deleteRecording(recordingId: Long) {
        stopRecording(recordingId)
        recordingDao.getById(recordingId)?.let { entity ->
            runCatching { File(entity.filePath).delete() }
        }
        recordingDao.deleteById(recordingId)
    }

    companion object {
        const val STATUS_RECORDING = "RECORDING"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
    }
}
