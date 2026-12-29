package com.ofetv.core.epg

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

object EpgTimeOffsetHelper {
    fun applyOffset(programs: List<EpgProgram>, offsetHours: Int): List<EpgProgram> {
        if (offsetHours == 0) return programs
        val deltaMs = offsetHours * 3_600_000L
        return programs.map {
            it.copy(
                startEpochMs = it.startEpochMs + deltaMs,
                endEpochMs = it.endEpochMs + deltaMs,
            )
        }
    }
}

@Singleton
class ProgramReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun scheduleReminder(
        channel: Channel,
        program: EpgProgram,
        leadTimeMs: Long = 5L * 60 * 1000,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val triggerAt = (program.startEpochMs - leadTimeMs).coerceAtLeast(nowMs)
        val delayMs = (triggerAt - nowMs).coerceAtLeast(0L)

        val data = Data.Builder()
            .putString(KEY_CHANNEL_NAME, channel.name)
            .putString(KEY_PROGRAM_TITLE, program.title)
            .build()

        val request = OneTimeWorkRequestBuilder<ProgramReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueue(request)
        return delayMs
    }

    companion object {
        const val KEY_CHANNEL_NAME = "channel_name"
        const val KEY_PROGRAM_TITLE = "program_title"
    }
}

@HiltWorker
class ProgramReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val channelName = inputData.getString(ProgramReminderScheduler.KEY_CHANNEL_NAME) ?: return Result.failure()
        val programTitle = inputData.getString(ProgramReminderScheduler.KEY_PROGRAM_TITLE) ?: return Result.failure()

        ensureChannel()
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Starting Soon on $channelName")
            .setContentText(programTitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify((channelName + programTitle).hashCode(), notification)
        }
        return Result.success()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Program Reminders",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Notifications before scheduled TV programs start"
            }
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "ofe_tv_program_reminders"
    }
}
