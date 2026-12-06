package com.picklecallback.model

/**
 * Lifecycle status of a missed-call auto-reply record.
 */
enum class CallbackStatus {
    /** SMS dispatch requested; awaiting SmsSentReceiver confirmation. */
    SENDING,

    /** SMS sent successfully as confirmed by SmsSentReceiver. */
    SENT,

    /** SMS dispatch or delivery failed. */
    FAILED,

    /** Auto-reply was skipped according to filtering or cooldown rules. */
    SKIPPED,
}
