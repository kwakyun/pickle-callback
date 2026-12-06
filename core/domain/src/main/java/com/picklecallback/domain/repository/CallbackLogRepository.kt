package com.picklecallback.domain.repository

import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import kotlinx.coroutines.flow.Flow

/**
 * Persistence contract for 24-hour missed-call handling logs.
 *
 * Privacy invariant: implementations must store only masked phone numbers and enforce 24-hour retention.
 */
interface CallbackLogRepository {
    /**
     * Observes logs created at or after [cutoffMillis] (`createdAt >= cutoffMillis`),
     * ordered by [CallbackLog.occurredAt] descending.
     */
    fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLog>>

    /**
     * Returns true if a log entry with the given system CallLog [_ID][callLogId] already exists.
     * Used to prevent duplicate processing across repeated PHONE_STATE broadcasts.
     */
    suspend fun existsByCallLogId(callLogId: Long): Boolean

    /**
     * Inserts a new [CallbackLog] and returns its generated row ID.
     * If [CallbackLog.callLogId] conflicts with an existing record, implementations should avoid overwriting
     * and return `-1L` (e.g., `OnConflictStrategy.IGNORE`).
     */
    suspend fun insert(log: CallbackLog): Long

    /**
     * Updates the [status] and optional [reason] of an existing log entry identified by [logId].
     */
    suspend fun updateStatus(
        logId: Long,
        status: CallbackStatus,
        reason: String? = null,
    )

    /**
     * Permanently deletes all logs older than [cutoffMillis] (`createdAt < cutoffMillis`).
     *
     * @return Number of deleted rows.
     */
    suspend fun deleteExpired(cutoffMillis: Long): Int
}
