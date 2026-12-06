package com.picklecallback.model

/**
 * Ephemeral in-memory representation of a missed or rejected call read from CallLog.
 *
 * Privacy invariant: [rawNumber] is held only in memory during pipeline execution and must NEVER
 * be written to Room DB, DataStore, or Logcat. [toString] intentionally redacts [rawNumber].
 */
data class MissedCallCandidate(
    val callLogId: Long,
    val rawNumber: String,
    val occurredAt: Long,
    val isRejected: Boolean = false,
) {
    override fun toString(): String =
        "MissedCallCandidate(callLogId=$callLogId, rawNumber=[REDACTED], occurredAt=$occurredAt, isRejected=$isRejected)"
}
