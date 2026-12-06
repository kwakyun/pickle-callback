package com.picklecallback.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.picklecallback.data.local.db.entity.CallbackLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CallbackLogDao {
    @Query(
        """
        SELECT * FROM callback_logs
        WHERE created_at >= :cutoffMillis
        ORDER BY occurred_at DESC
        """,
    )
    fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLogEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM callback_logs WHERE call_log_id = :callLogId)")
    suspend fun existsByCallLogId(callLogId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: CallbackLogEntity): Long

    @Query("UPDATE callback_logs SET status = :status, reason = :reason WHERE id = :logId")
    suspend fun updateStatus(
        logId: Long,
        status: String,
        reason: String?,
    )

    @Query("DELETE FROM callback_logs WHERE created_at < :cutoffMillis")
    suspend fun deleteExpired(cutoffMillis: Long): Int
}
