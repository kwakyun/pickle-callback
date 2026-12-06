package com.picklecallback.data.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.picklecallback.domain.port.CleanupScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerCleanupScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : CleanupScheduler {

    override fun schedulePeriodicCleanup() {
        val cleanupRequest = PeriodicWorkRequestBuilder<LogCleanupWorker>(
            CLEANUP_INTERVAL_HOURS,
            TimeUnit.HOURS,
        ).build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            LogCleanupWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            cleanupRequest,
        )
    }

    companion object {
        const val CLEANUP_INTERVAL_HOURS: Long = 6L
    }
}
