package com.picklecallback.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for 24-hour missed-call handling logs.
 *
 * Privacy invariant: stores ONLY masked phone numbers (e.g., "010-****-5678"), never raw numbers.
 */
@Entity(
    tableName = "callback_logs",
    indices = [
        Index(value = ["call_log_id"], unique = true),
        Index(value = ["created_at"]),
        Index(value = ["occurred_at"]),
    ],
)
data class CallbackLogEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "call_log_id")
    val callLogId: Long,
    @ColumnInfo(name = "masked_number")
    val maskedNumber: String,
    @ColumnInfo(name = "occurred_at")
    val occurredAt: Long,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "reason")
    val reason: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
