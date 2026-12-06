package com.picklecallback.domain.handoff

/**
 * Strategy interface for handing off a missed-call callback request to the Pickle AI agent.
 *
 * Bound via Hilt `@Binds` so the default notification + clipboard + launcher implementation
 * can later be swapped for a direct Pickle public API implementation without touching domain logic.
 */
interface CallbackHandoffStrategy {
    /**
     * Triggers handoff to Pickle for a missed call or UI test run.
     *
     * Privacy invariant: [prompt] contains the target phone number and must NEVER be stored in
     * Room DB, DataStore, or written to Logcat. For notification-based handoff, [maskedNumber]
     * should be displayed in the notification content while [prompt] is passed ephemerally via an
     * explicit `PendingIntent` targeting a non-exported internal Activity.
     *
     * @param prompt Fully populated Pickle agent prompt text.
     * @param maskedNumber Masked phone number (e.g., "010-****-5678") safe for notification display.
     * @param occurredAtMillis Epoch timestamp when the missed call occurred.
     * @param isTest True when triggered from the UI "테스트 알림 보내기" action (no SMS sent).
     */
    suspend fun trigger(
        prompt: String,
        maskedNumber: String,
        occurredAtMillis: Long,
        isTest: Boolean = false,
    )
}
