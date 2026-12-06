package com.picklecallback.pipeline.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.pipeline.handoff.PickleHandoffActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Creates and posts high-priority local notifications that bridge a missed call to
 * [PickleHandoffActivity] when tapped.
 *
 * Privacy invariant:
 * - Notification title and body display ONLY [maskedNumber] and formatted time.
 * - The populated [prompt] is passed ephemerally via an explicit immutable [PendingIntent]
 *   targeting the non-exported [PickleHandoffActivity], and expires automatically after 24 hours.
 * - Neither raw numbers nor [prompt] are ever written to Logcat or storage.
 */
@Singleton
class CallbackNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timeProvider: TimeProvider,
) {

    private val notificationIdGenerator = AtomicInteger(BASE_NOTIFICATION_ID)

    fun ensureChannel() {
        val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = CHANNEL_DESCRIPTION
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun showHandoffNotification(
        prompt: String,
        maskedNumber: String,
        occurredAtMillis: Long,
        isTest: Boolean = false,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return
            }
        }

        val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel()

        val notificationId = if (isTest) {
            TEST_NOTIFICATION_ID
        } else {
            notificationIdGenerator.incrementAndGet()
        }

        val handoffIntent = Intent(context, PickleHandoffActivity::class.java).apply {
            putExtra(PickleHandoffActivity.EXTRA_PROMPT, prompt)
            putExtra(PickleHandoffActivity.EXTRA_IS_TEST, isTest)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            handoffIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val formattedTime = timeProvider.formatTimeHHmm(occurredAtMillis)
        val title = if (isTest) {
            "[테스트] 피클 콜백 알림 ($maskedNumber)"
        } else {
            "부재중 피클 콜백 ($maskedNumber)"
        }
        val body = if (isTest) {
            "$formattedTime 테스트 · 탭하여 프롬프트 복사 후 피클 실행"
        } else {
            "$formattedTime 부재중 · 탭하여 프롬프트 복사 후 피클 실행"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_call_missed)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setTimeoutAfter(DefaultTemplates.LOG_RETENTION_MILLIS)
            .setContentIntent(pendingIntent)
            .setWhen(occurredAtMillis)
            .setShowWhen(true)

        if (!isTest) {
            builder
                .setGroup(GROUP_KEY_MISSED_CALLBACK)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        }

        val notification = builder.build()

        try {
            val existingMissedCount = if (!isTest) {
                notificationManager.activeNotifications.count { sbn ->
                    sbn.id != SUMMARY_NOTIFICATION_ID && sbn.id != TEST_NOTIFICATION_ID
                }
            } else {
                0
            }

            notificationManager.notify(notificationId, notification)

            if (!isTest && existingMissedCount >= 1) {
                val totalCount = existingMissedCount + 1
                val summaryText = "미확인 부재중 콜백 ${totalCount}건 · 펼쳐서 개별 프롬프트를 복사하세요"
                val summaryNotification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.sym_call_missed)
                    .setContentTitle("부재중 피클 콜백 (${totalCount}건)")
                    .setContentText(summaryText)
                    .setStyle(
                        NotificationCompat.InboxStyle()
                            .setSummaryText("부재중 콜백 ${totalCount}건"),
                    )
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_CALL)
                    .setGroup(GROUP_KEY_MISSED_CALLBACK)
                    .setGroupSummary(true)
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                    .setAutoCancel(true)
                    .build()
                notificationManager.notify(SUMMARY_NOTIFICATION_ID, summaryNotification)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS permission rejected while posting notification")
        }
    }

    companion object {
        private const val TAG = "CallbackNotificationMgr"
        const val CHANNEL_ID: String = "pickle_callback_handoff"
        const val GROUP_KEY_MISSED_CALLBACK: String = "com.picklecallback.group.MISSED_CALLBACK"
        private const val CHANNEL_NAME: String = "부재중 피클 콜백"
        private const val CHANNEL_DESCRIPTION: String = "부재중 전화 발생 시 피클 AI 콜백 프롬프트 복사 및 실행 알림"
        private const val SUMMARY_NOTIFICATION_ID: Int = 10_000
        private const val BASE_NOTIFICATION_ID: Int = 10_000
        private const val TEST_NOTIFICATION_ID: Int = 900_001
    }
}
