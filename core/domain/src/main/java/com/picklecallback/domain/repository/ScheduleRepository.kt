package com.picklecallback.domain.repository

import com.picklecallback.model.ActiveSchedule
import kotlinx.coroutines.flow.Flow

/**
 * Persistence contract for recurring weekly auto-reply schedules.
 */
interface ScheduleRepository {
    /** Observes all configured schedules ordered consistently (e.g., by id ascending). */
    fun observeSchedules(): Flow<List<ActiveSchedule>>

    /** Returns a one-shot list of schedules where [ActiveSchedule.enabled] is true. */
    suspend fun getEnabledSchedules(): List<ActiveSchedule>

    /** Inserts a new schedule (when `id == 0L`) or updates an existing schedule, returning its row ID. */
    suspend fun upsert(schedule: ActiveSchedule): Long

    /** Toggles the enabled state of the schedule identified by [id]. */
    suspend fun setEnabled(id: Long, enabled: Boolean)

    /** Permanently deletes the schedule identified by [id]. */
    suspend fun delete(id: Long)
}
