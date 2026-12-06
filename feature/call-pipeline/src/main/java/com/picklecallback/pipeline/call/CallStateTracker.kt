package com.picklecallback.pipeline.call

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thread-safe state tracker for telephony `PHONE_STATE` broadcasts.
 *
 * Detects a `RINGING -> IDLE` transition that did NOT pass through `OFFHOOK`,
 * indicating a missed or directly rejected incoming call. Safely absorbs duplicate
 * `RINGING` and duplicate `IDLE` broadcasts emitted on Android 9+.
 */
@Singleton
class CallStateTracker @Inject constructor() {

    private val lock = Any()
    private var wasRinging: Boolean = false
    private var wasOffhook: Boolean = false

    /**
     * Records a `TelephonyManager.EXTRA_STATE` value and returns `true` only when
     * an unanswered incoming call just finished (`RINGING -> IDLE` without `OFFHOOK`).
     */
    fun onPhoneStateChanged(state: String?): Boolean = synchronized(lock) {
        when (state) {
            STATE_RINGING -> {
                wasRinging = true
                false
            }

            STATE_OFFHOOK -> {
                wasOffhook = true
                false
            }

            STATE_IDLE -> {
                val isMissedOrRejected = wasRinging && !wasOffhook
                wasRinging = false
                wasOffhook = false
                isMissedOrRejected
            }

            else -> false
        }
    }

    /**
     * Resets tracked telephony state.
     */
    fun reset() = synchronized(lock) {
        wasRinging = false
        wasOffhook = false
    }

    companion object {
        const val STATE_IDLE: String = "IDLE"
        const val STATE_RINGING: String = "RINGING"
        const val STATE_OFFHOOK: String = "OFFHOOK"
    }
}
