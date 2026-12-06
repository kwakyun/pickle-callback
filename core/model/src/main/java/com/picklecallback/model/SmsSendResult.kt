package com.picklecallback.model

/**
 * Immediate result returned by [com.picklecallback.domain.port.SmsSender.send].
 */
sealed interface SmsSendResult {
    /**
     * SMS request was handed off to the OS telephony stack.
     * Asynchronous delivery confirmation arrives later via SmsSentReceiver.
     */
    data object Dispatched : SmsSendResult

    /**
     * SMS could not be dispatched immediately (e.g., missing SEND_SMS permission or telephony error).
     */
    data class Failed(val reason: String) : SmsSendResult
}
