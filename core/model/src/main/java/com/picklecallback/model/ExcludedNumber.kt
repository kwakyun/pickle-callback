package com.picklecallback.model

/**
 * User-configured phone number excluded from automatic SMS replies.
 *
 * @property id Auto-generated database identifier (0L before insertion).
 * @property normalizedNumber Normalized phone number (e.g., "01012345678").
 * @property memo Optional user note describing who this number belongs to.
 * @property createdAt Epoch timestamp in milliseconds when the exclusion was added.
 */
data class ExcludedNumber(
    val id: Long = 0L,
    val normalizedNumber: String,
    val memo: String = "",
    val createdAt: Long = 0L,
)
