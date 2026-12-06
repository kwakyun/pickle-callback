package com.picklecallback.pipeline.whitebox

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.model.SmsSendResult
import com.picklecallback.pipeline.apps.AndroidInstalledAppProvider
import com.picklecallback.pipeline.call.CallLogVerifier
import com.picklecallback.pipeline.notification.CallbackNotificationManager
import com.picklecallback.pipeline.sms.AutoSmsSender
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/**
 * White-box branch coverage tests for `:feature:call-pipeline`:
 * - [CallLogVerifier] cursor/column/exception/type branches
 * - [AutoSmsSender] permission, validation, single-part vs multipart SMS dispatch
 * - [AndroidInstalledAppProvider] self-exclusion, deduplication, and case-insensitive sorting
 * - [CallbackNotificationManager] multi-notification group summary creation
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE], application = Application::class)
class PipelineInternalsWhiteBoxTest {

    private val timeProvider = object : TimeProvider {
        override fun nowMillis(): Long = 1_700_000_050_000L
        override fun currentDayOfWeekIso(nowMillis: Long): Int = 2
        override fun currentMinuteOfDay(nowMillis: Long): Int = 750
        override fun formatTimeHHmm(epochMillis: Long): String = "12:30"
    }

    @Test
    fun `CallLogVerifier covers MISSED, REJECTED, blank number, missing columns, empty cursor, and exception branches`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.READ_CALL_LOG)

        val provider = ControllableCallLogProvider()
        provider.attachInfo(context, ProviderInfo().apply { authority = CallLog.AUTHORITY })
        ShadowContentResolver.registerProviderInternal(CallLog.AUTHORITY, provider)

        val verifier = CallLogVerifier(context, timeProvider)

        // 1) MISSED_TYPE -> isRejected = false
        provider.mode = ControllableCallLogProvider.Mode.MISSED
        val missed = verifier.findLatestMissedOrRejectedCall()
        assertNotNull(missed)
        assertEquals(10L, missed!!.callLogId)
        assertEquals("010-1234-5678", missed.rawNumber)
        assertFalse(missed.isRejected)

        // 2) REJECTED_TYPE -> isRejected = true
        provider.mode = ControllableCallLogProvider.Mode.REJECTED
        val rejected = verifier.findLatestMissedOrRejectedCall()
        assertNotNull(rejected)
        assertTrue(rejected!!.isRejected)

        // 3) Blank number -> null
        provider.mode = ControllableCallLogProvider.Mode.BLANK_NUMBER
        assertNull(verifier.findLatestMissedOrRejectedCall())

        // 4) Missing columns -> null
        provider.mode = ControllableCallLogProvider.Mode.MISSING_COLUMNS
        assertNull(verifier.findLatestMissedOrRejectedCall())

        // 5) Empty cursor -> null
        provider.mode = ControllableCallLogProvider.Mode.EMPTY
        assertNull(verifier.findLatestMissedOrRejectedCall())

        // 6) SecurityException -> null
        provider.mode = ControllableCallLogProvider.Mode.THROW_SECURITY
        assertNull(verifier.findLatestMissedOrRejectedCall())

        // 7) RuntimeException -> null
        provider.mode = ControllableCallLogProvider.Mode.THROW_RUNTIME
        assertNull(verifier.findLatestMissedOrRejectedCall())
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R], application = Application::class)
    fun `AutoSmsSender covers permission denied, blank inputs, single-part, and multipart SMS dispatch on API 30`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val sender = AutoSmsSender(context)

        // 1) Permission denied
        shadowOf(context).denyPermissions(Manifest.permission.SEND_SMS)
        assertEquals(
            SmsSendResult.Failed(AutoSmsSender.ERROR_PERMISSION_DENIED),
            sender.send(1L, "01012345678", "안내 문자"),
        )

        // 2) Blank destination or blank message
        shadowOf(context).grantPermissions(Manifest.permission.SEND_SMS)
        assertEquals(
            SmsSendResult.Failed(AutoSmsSender.ERROR_INVALID_INPUT),
            sender.send(1L, "   ", "안내 문자"),
        )
        assertEquals(
            SmsSendResult.Failed(AutoSmsSender.ERROR_INVALID_INPUT),
            sender.send(1L, "01012345678", "   "),
        )

        // 3) Single-part 68-char SMS with active SIM subscription (subId = 1)
        org.robolectric.shadows.ShadowSubscriptionManager.setDefaultSmsSubscriptionId(1)
        val singleResult = sender.send(10L, "01012345678", "단문 안내 메시지입니다.")
        assertEquals(SmsSendResult.Dispatched, singleResult)
        @Suppress("DEPRECATION")
        val smsManager = SmsManager.getSmsManagerForSubscriptionId(1)
        val lastTextParams = shadowOf(smsManager).lastSentTextMessageParams
        assertNotNull(lastTextParams)
        assertEquals("01012345678", lastTextParams.destinationAddress)
        assertEquals("단문 안내 메시지입니다.", lastTextParams.text)

        // 4) Multipart long Korean SMS (> 70 UCS-2 chars)
        val longMessage = "가".repeat(160)
        val multiResult = sender.send(11L, "01099998888", longMessage)
        assertEquals(SmsSendResult.Dispatched, multiResult)
        val lastMultiParams = shadowOf(smsManager).lastSentMultipartTextMessageParams
        assertNotNull(lastMultiParams)
        assertEquals("01099998888", lastMultiParams.destinationAddress)
        assertTrue(lastMultiParams.parts.size >= 2)

        // 5) No-SIM fallback branch (INVALID_SUBSCRIPTION_ID) on API 30 -> caught safely as Failed
        org.robolectric.shadows.ShadowSubscriptionManager.setDefaultSmsSubscriptionId(
            android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID,
        )
        assertTrue(sender.send(14L, "01012345678", "무유심 분기") is SmsSendResult.Failed)
    }

    @Test
    fun `AutoSmsSender covers API 34 subscription-scoped dispatch and fallback exception branch`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.SEND_SMS)
        val sender = AutoSmsSender(context)

        // Valid subscription ID on API 34 -> createForSubscriptionId(1) -> Dispatched
        org.robolectric.shadows.ShadowSubscriptionManager.setDefaultSmsSubscriptionId(1)
        assertEquals(SmsSendResult.Dispatched, sender.send(12L, "01012345678", "API 34 정상 발송 검증"))

        // Invalid subscription ID on API 34 -> uninitialized base SmsManager -> caught safely as Failed
        org.robolectric.shadows.ShadowSubscriptionManager.setDefaultSmsSubscriptionId(
            android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID,
        )
        val fallback = sender.send(13L, "01012345678", "API 34 예외 안전 복구 검증")
        assertTrue(fallback is SmsSendResult.Failed)
    }

    @Test
    fun `AndroidInstalledAppProvider excludes own package, deduplicates, and sorts by label`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val spm = shadowOf(context.packageManager)

        fun registerLauncherActivity(pkg: String, cls: String, label: String) {
            val component = ComponentName(pkg, cls)
            val appInfo = ApplicationInfo().apply {
                packageName = pkg
                nonLocalizedLabel = label
            }
            val activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = cls
                applicationInfo = appInfo
                nonLocalizedLabel = label
            }
            spm.addOrUpdateActivity(activityInfo)
            val filter = IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            spm.addIntentFilterForActivity(component, filter)
        }

        // Self package must be excluded
        registerLauncherActivity(context.packageName, "${context.packageName}.Main", "SelfApp")
        // Duplicate activities under same package must collapse to one entry
        registerLauncherActivity("com.example.zeta", "com.example.zeta.A1", "Zeta Agent")
        registerLauncherActivity("com.example.zeta", "com.example.zeta.A2", "Zeta Duplicate")
        // Case-insensitive sort check ("alpha" before "Zeta Agent")
        registerLauncherActivity("com.example.alpha", "com.example.alpha.Main", "alpha pickle")

        val provider = AndroidInstalledAppProvider(context)
        val apps = provider.getLaunchableApps()
            .filter { it.packageName.startsWith("com.example.") || it.packageName == context.packageName }

        assertEquals(listOf("com.example.alpha", "com.example.zeta"), apps.map { it.packageName })
        assertEquals(listOf("alpha pickle", "Zeta Agent"), apps.map { it.label })
    }

    @Test
    fun `CallbackNotificationManager posts group summary notification when multiple missed calls accumulate`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val manager = CallbackNotificationManager(context, timeProvider)
        manager.showHandoffNotification("프롬프트1", "010-****-1111", timeProvider.nowMillis(), isTest = false)
        manager.showHandoffNotification("프롬프트2", "010-****-2222", timeProvider.nowMillis(), isTest = false)

        val sysNm = context.getSystemService(NotificationManager::class.java)
        val allPosted = shadowOf(sysNm).allNotifications
        // 2 child notifications + 1 group summary notification = 3
        assertEquals(3, allPosted.size)
        assertTrue(allPosted.any { (it.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0 })
    }

    class ControllableCallLogProvider : ContentProvider() {
        enum class Mode { MISSED, REJECTED, BLANK_NUMBER, MISSING_COLUMNS, EMPTY, THROW_SECURITY, THROW_RUNTIME }
        var mode: Mode = Mode.EMPTY

        private val cols = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.DATE,
            CallLog.Calls.TYPE,
        )

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor = when (mode) {
            Mode.MISSED -> MatrixCursor(cols).apply {
                addRow(arrayOf<Any?>((10L), " 010-1234-5678 ", 1_700_000_049_000L, CallLog.Calls.MISSED_TYPE))
            }
            Mode.REJECTED -> MatrixCursor(cols).apply {
                addRow(arrayOf<Any?>((11L), "01099998888", 1_700_000_049_000L, CallLog.Calls.REJECTED_TYPE))
            }
            Mode.BLANK_NUMBER -> MatrixCursor(cols).apply {
                addRow(arrayOf<Any?>((12L), "   ", 1_700_000_049_000L, CallLog.Calls.MISSED_TYPE))
            }
            Mode.MISSING_COLUMNS -> MatrixCursor(arrayOf(CallLog.Calls._ID)).apply {
                addRow(arrayOf(13L))
            }
            Mode.EMPTY -> MatrixCursor(cols)
            Mode.THROW_SECURITY -> throw SecurityException("no READ_CALL_LOG")
            Mode.THROW_RUNTIME -> throw IllegalStateException("provider crash")
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
