package com.picklecallback.domain.port

import com.picklecallback.model.SmsSendResult

/**
 * Port for sending an automatic SMS message through the device's telephony stack.
 */
interface SmsSender {
    /**
     * Sends [message] to [destinationNumber] and attaches [logId] to the sent-result PendingIntent
     * so asynchronous delivery confirmation can update the corresponding log entry.
     *
     * Implementations should automatically split multipart SMS when [message] exceeds 70 characters,
     * and must NOT log [destinationNumber] to Logcat.
     */
    suspend fun send(
        logId: Long,
        destinationNumber: String,
        message: String,
    ): SmsSendResult
}
