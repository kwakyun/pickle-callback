package com.picklecallback.pipeline.handoff

import com.picklecallback.domain.handoff.CallbackHandoffStrategy
import com.picklecallback.pipeline.notification.CallbackNotificationManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Default [CallbackHandoffStrategy] implementation that posts a local notification
 * launching the internal translucent [PickleHandoffActivity] to copy the prompt and open Pickle.
 */
@Singleton
class NotificationClipboardHandoff @Inject constructor(
    private val notificationManager: CallbackNotificationManager,
) : CallbackHandoffStrategy {

    override suspend fun trigger(
        prompt: String,
        maskedNumber: String,
        occurredAtMillis: Long,
        isTest: Boolean,
    ) {
        notificationManager.showHandoffNotification(
            prompt = prompt,
            maskedNumber = maskedNumber,
            occurredAtMillis = occurredAtMillis,
            isTest = isTest,
        )
    }
}
