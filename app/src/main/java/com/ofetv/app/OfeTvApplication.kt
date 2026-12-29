package com.ofetv.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.ofetv.core.data.analytics.AnalyticsTracker
import com.ofetv.core.epg.MediaSyncScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class OfeTvApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var syncScheduler: MediaSyncScheduler

    @Inject
    lateinit var analyticsTracker: AnalyticsTracker

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        analyticsTracker.initialize()
        syncScheduler.schedulePeriodicSync()
    }
}
