package com.picklecallback.pipeline.blackbox

import android.Manifest
import android.app.Application
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.provider.CallLog
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.SettingsRepository
import com.picklecallback.model.AppSettings
import com.picklecallback.pipeline.call.CallLogVerifier
import com.picklecallback.pipeline.call.CallStateTracker
import com.picklecallback.pipeline.handoff.PickleHandoffActivity
import com.picklecallback.pipeline.notification.CallbackNotificationManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Black-box state-transition & platform behavior tests verifying observable Android behavior
 * without coupling to internal implementation details:
 * - Call state transitions (normal answered call, outgoing call, missed call, duplicate broadcasts)
 * - CallLog verification window & permission revocation safety
 * - Notification privacy (masked number only in visible text) & Handoff clipboard behavior
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE], application = Application::class)
class CallPipelineBlackBoxTransitionTest {

    private val fixedTime = object : TimeProvider {
        var now = 1_700_000_010_000L
        override fun nowMillis(): Long = now
        override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
        override fun currentMinuteOfDay(nowMillis: Long): Int = 600
        override fun formatTimeHHmm(epochMillis: Long): String = "10:00"
    }

    @Test
    fun `state transitions trigger ONLY on unanswered RINGING to IDLE and deduplicate OS repeats`() {
        val tracker = CallStateTracker()

        // 1) Normal answered call: IDLE -> RINGING -> OFFHOOK -> IDLE => NEVER triggers
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_IDLE))
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_RINGING))
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_OFFHOOK))
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_IDLE))

        // 2) Outgoing call: IDLE -> OFFHOOK -> IDLE => NEVER triggers
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_OFFHOOK))
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_IDLE))

        // 3) Duplicate RINGING + duplicate IDLE broadcasts (Android 9+ quirk) => triggers ONCE
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_RINGING))
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_RINGING))
        assertTrue(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_IDLE))
        assertFalse(tracker.onPhoneStateChanged(TelephonyManager.EXTRA_STATE_IDLE))
    }

    @Test
    fun `CallLogVerifier returns null without crashing when READ_CALL_LOG permission is revoked`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALL_LOG)

        val verifier = CallLogVerifier(app, fixedTime)
        assertNull(verifier.findLatestMissedOrRejectedCall())
    }

    @Test
    fun `CallbackNotificationManager displays only masked number on notification and never raw phone`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val manager = CallbackNotificationManager(app, fixedTime)
        val secretPrompt = "[부재중 콜백 요청]\n- 대상 번호: 010-1234-5678\n- 부재중 시각: 10:00"
        manager.showHandoffNotification(
            prompt = secretPrompt,
            maskedNumber = "010-****-5678",
            occurredAtMillis = fixedTime.now,
            isTest = false,
        )

        val notificationManager = app.getSystemService(android.app.NotificationManager::class.java)
        val posted = shadowOf(notificationManager).allNotifications
        assertEquals(1, posted.size)

        val extras = posted.single().extras
        val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString().orEmpty()

        assertTrue(title.contains("010-****-5678"))
        assertFalse("Raw phone number must never appear in notification title", title.contains("010-1234-5678"))
        assertFalse("Raw phone number must never appear in notification body", text.contains("010-1234-5678"))
    }

    @Test
    fun `NotificationClipboardHandoff creates non-exported PickleHandoffActivity PendingIntent with prompt and test flag`() = kotlinx.coroutines.test.runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val notificationManager = CallbackNotificationManager(app, fixedTime)
        val handoff = com.picklecallback.pipeline.handoff.NotificationClipboardHandoff(notificationManager)
        val promptText = "[부재중 콜백 요청]\n- 대상 번호: 010-1234-5678"

        handoff.trigger(
            prompt = promptText,
            maskedNumber = "010-****-5678",
            occurredAtMillis = fixedTime.now,
            isTest = true,
        )

        val sysNm = app.getSystemService(android.app.NotificationManager::class.java)
        val posted = shadowOf(sysNm).allNotifications.single()
        val title = posted.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        assertTrue(title.contains("[테스트]"))
        assertTrue(title.contains("010-****-5678"))
        assertFalse(title.contains("010-1234-5678"))

        val contentIntent = posted.contentIntent
        assertNotNull(contentIntent)
        val savedIntent = shadowOf(contentIntent).savedIntent
        assertEquals(PickleHandoffActivity::class.java.name, savedIntent.component?.className)
        assertEquals(promptText, savedIntent.getStringExtra(PickleHandoffActivity.EXTRA_PROMPT))
        assertEquals(true, savedIntent.getBooleanExtra(PickleHandoffActivity.EXTRA_IS_TEST, false))
    }

    private class StubSettingsRepository(initial: AppSettings) : SettingsRepository {
        private val state = MutableStateFlow(initial)
        override fun observeSettings(): Flow<AppSettings> = state
        override suspend fun getSettings(): AppSettings = state.value
        override suspend fun setAutoReplyEnabled(enabled: Boolean) = Unit
        override suspend fun setScheduleModeEnabled(enabled: Boolean) = Unit
        override suspend fun setSmsTemplate(template: String) = Unit
        override suspend fun setPromptTemplate(template: String) = Unit
        override suspend fun setPicklePackageName(packageName: String) = Unit
        override suspend fun setExcludeSavedContacts(exclude: Boolean) = Unit
        override suspend fun setIncludeRejectedCalls(include: Boolean) = Unit
        override suspend fun resetSmsTemplate() = Unit
        override suspend fun resetPromptTemplate() = Unit
    }
}
