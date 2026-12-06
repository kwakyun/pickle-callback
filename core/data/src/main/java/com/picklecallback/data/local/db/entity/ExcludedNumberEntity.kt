package com.picklecallback.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for user-specified phone numbers excluded from automatic SMS replies.
 */
@Entity(
    tableName = "excluded_numbers",
    indices = [
        Index(value = ["normalized_number"], unique = true),
    ],
)
data class ExcludedNumberEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "normalized_number")
    val normalizedNumber: String,
    @ColumnInfo(name = "memo")
    val memo: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
