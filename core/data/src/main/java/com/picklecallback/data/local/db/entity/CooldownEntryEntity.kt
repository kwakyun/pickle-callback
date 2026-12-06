package com.picklecallback.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for 10-minute duplicate SMS suppression (cooldown) entries.
 *
 * Privacy invariant: [numberHash] is a locally salted SHA-256 hash, never a raw phone number.
 */
@Entity(
    tableName = "cooldown_entries",
    indices = [
        Index(value = ["expires_at"]),
    ],
)
data class CooldownEntryEntity(
    @PrimaryKey
    @ColumnInfo(name = "number_hash")
    val numberHash: String,
    @ColumnInfo(name = "last_sent_at")
    val lastSentAt: Long,
    @ColumnInfo(name = "expires_at")
    val expiresAt: Long,
)
