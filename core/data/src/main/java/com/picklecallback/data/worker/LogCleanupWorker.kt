package com.picklecallback.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.domain.repository.CooldownRepository
import com.picklecallback.model.DefaultTemplates
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class LogCleanupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val callbackLogRepository: CallbackLogRepository,
    private val cooldownRepository: CooldownRepository,
    private val timeProvider: TimeProvider,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val now = timeProvider.nowMillis()
            val logCutoff = now - DefaultTemplates.LOG_RETENTION_MILLIS
            callbackLogRepository.deleteExpired(logCutoff)
            cooldownRepository.deleteExpired(now)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME: String = "pickle_callback_log_cleanup"
    }
}
