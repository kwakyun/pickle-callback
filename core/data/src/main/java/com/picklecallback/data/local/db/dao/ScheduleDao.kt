package com.picklecallback.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.picklecallback.data.local.db.entity.ActiveScheduleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM active_schedules ORDER BY id ASC")
    fun observeSchedules(): Flow<List<ActiveScheduleEntity>>

    @Query("SELECT * FROM active_schedules WHERE enabled = 1 ORDER BY id ASC")
    suspend fun getEnabledSchedules(): List<ActiveScheduleEntity>

    @Upsert
    suspend fun upsert(entity: ActiveScheduleEntity): Long

    @Query("UPDATE active_schedules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM active_schedules WHERE id = :id")
    suspend fun delete(id: Long)
}
