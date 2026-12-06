package com.picklecallback.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity for user-configured recurring weekly auto-reply schedules.
 */
@Entity(tableName = "active_schedules")
data class ActiveScheduleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "label")
    val label: String,
    @ColumnInfo(name = "days_of_week_mask")
    val daysOfWeekMask: Int,
    @ColumnInfo(name = "start_minute")
    val startMinute: Int,
    @ColumnInfo(name = "end_minute")
    val endMinute: Int,
    @ColumnInfo(name = "enabled")
    val enabled: Boolean,
)
