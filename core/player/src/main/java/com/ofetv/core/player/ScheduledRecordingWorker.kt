package com.ofetv.core.player

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ofetv.core.data.db.RecordingDao
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.data.preferences.UserPreferencesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DvrScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun scheduleProgramRecording(
        channel: Channel,
        program: EpgProgram,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val delayMs = computeDelayMs(program.startEpochMs, nowMs)
        val durationMs = computeDurationMs(program.startEpochMs, program.endEpochMs, nowMs)

        val input = Data.Builder()
            .putString(KEY_CHANNEL_NAME, channel.name)
            .putString(KEY_PROGRAM_TITLE, program.title)
            .putString(KEY_STREAM_URL, channel.streamUrl)
            .putString(KEY_USER_AGENT, channel.userAgent)
            .putString(KEY_REFERRER, channel.referrer)
            .putLong(KEY_DURATION_MS, durationMs)
            .build()

        val request = OneTimeWorkRequestBuilder<ScheduledRecordingWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .build()

        WorkManager.getInstance(context).enqueue(request)
        return delayMs
    }

    companion object {
        const val KEY_CHANNEL_NAME = "channel_name"
        const val KEY_PROGRAM_TITLE = "program_title"
        const val KEY_STREAM_URL = "stream_url"
        const val KEY_USER_AGENT = "user_agent"
        const val KEY_REFERRER = "referrer"
        const val KEY_DURATION_MS = "duration_ms"

        fun computeDelayMs(startEpochMs: Long, nowMs: Long): Long =
            (startEpochMs - nowMs).coerceAtLeast(0L)

        fun computeDurationMs(startEpochMs: Long, endEpochMs: Long, nowMs: Long): Long {
            val effectiveStart = maxOf(startEpochMs, nowMs)
            return (endEpochMs - effectiveStart).coerceIn(60_000L, 6L * 60 * 60 * 1000)
        }
    }
}

@HiltWorker
class ScheduledRecordingWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val dvrRecordingManager: DvrRecordingManager,
    private val recordingDao: RecordingDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val smbUploader: SmbRecordingUploader,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val channelName = inputData.getString(DvrScheduler.KEY_CHANNEL_NAME) ?: return Result.failure()
        val programTitle = inputData.getString(DvrScheduler.KEY_PROGRAM_TITLE) ?: "Scheduled Recording"
        val streamUrl = inputData.getString(DvrScheduler.KEY_STREAM_URL) ?: return Result.failure()
        val durationMs = inputData.getLong(DvrScheduler.KEY_DURATION_MS, 30L * 60 * 1000)

        val channel = Channel(
            playlistId = 0L,
            name = channelName,
            groupTitle = "Scheduled",
            streamUrl = streamUrl,
            userAgent = inputData.getString(DvrScheduler.KEY_USER_AGENT),
            referrer = inputData.getString(DvrScheduler.KEY_REFERRER),
        )

        val recordingId = dvrRecordingManager.startRecording(channel, programTitle)
        delay(durationMs)
        dvrRecordingManager.stopRecording(recordingId)

        // Optionally upload completed recording to configured SMB share
        val smbConfig = preferencesRepository.preferences.first().smbConfig
        if (smbConfig.enabled && smbConfig.isConfigured()) {
            val entity = recordingDao.getById(recordingId)
            if (entity != null) {
                runCatching {
                    smbUploader.uploadFile(File(entity.filePath), smbConfig)
                }
            }
        }

        return Result.success()
    }
}
