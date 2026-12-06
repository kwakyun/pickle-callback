package com.picklecallback.model

/**
 * Immutable 24-hour missed-call handling log entry.
 *
 * Privacy invariant: [maskedNumber] must ALWAYS be masked (e.g., "010-****-5678").
 * Raw caller phone numbers must NEVER be stored in this model or persisted to storage.
 */
data class CallbackLog(
    val id: Long = 0L,
    val callLogId: Long,
    val maskedNumber: String,
    val occurredAt: Long,
    val status: CallbackStatus,
    val reason: String? = null,
    val createdAt: Long,
)
