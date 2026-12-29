package com.ofetv.core.epg

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ofetv.core.data.repository.PlaylistRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class FullSyncReport(
    val channelsImported: Int,
    val epgProgramsImported: Int,
)

@Singleton
class MediaSyncCoordinator @Inject constructor(
    private val playlistRepository: PlaylistRepository,
    private val epgSyncService: EpgSyncService,
) {
    suspend fun syncPlaylistAndEpg(playlistId: Long): FullSyncReport {
        val summary = playlistRepository.syncPlaylist(playlistId)
        val epgCount = if (!summary.epgUrlToSync.isNullOrBlank()) {
            runCatching {
                epgSyncService.syncEpgUrl(summary.epgUrlToSync!!, summary.customUserAgent)
            }.getOrDefault(0)
        } else {
            0
        }
        return FullSyncReport(
            channelsImported = summary.channelsImported,
            epgProgramsImported = epgCount,
        )
    }

    suspend fun syncAllEnabled(): FullSyncReport {
        var totalChannels = 0
        var totalPrograms = 0
        playlistRepository.getEnabledPlaylistIds().forEach { id ->
            runCatching { syncPlaylistAndEpg(id) }.onSuccess { report ->
                totalChannels += report.channelsImported
                totalPrograms += report.epgProgramsImported
            }
        }
        return FullSyncReport(totalChannels, totalPrograms)
    }
}

@Singleton
class MediaSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun schedulePeriodicSync(intervalHours: Long = 12L) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<MediaSyncWorker>(intervalHours, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        private const val UNIQUE_SYNC_WORK_NAME = "ofe_tv_periodic_playlist_epg_sync"
    }
}

@HiltWorker
class MediaSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val syncCoordinator: MediaSyncCoordinator,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            syncCoordinator.syncAllEnabled()
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
