package com.picklecallback

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.picklecallback.domain.port.CleanupScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application entry point configuring Hilt DI and custom WorkManager initialization
 * backed by [HiltWorkerFactory], and ensuring the 24-hour privacy cleanup worker is scheduled.
 */
@HiltAndroidApp
class PickleCallbackApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var cleanupScheduler: CleanupScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        cleanupScheduler.schedulePeriodicCleanup()
    }
}
