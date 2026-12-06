package com.picklecallback.domain.whitebox

import com.picklecallback.domain.handoff.CallbackHandoffStrategy
import com.picklecallback.domain.port.ContactLookup
import com.picklecallback.domain.port.LocalSaltProvider
import com.picklecallback.domain.port.SmsSender
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.domain.repository.CooldownRepository
import com.picklecallback.domain.repository.ExclusionRepository
import com.picklecallback.domain.repository.ScheduleRepository
import com.picklecallback.domain.repository.SettingsRepository
import com.picklecallback.domain.rules.PhoneHasher
import com.picklecallback.domain.rules.PhoneMasker
import com.picklecallback.domain.rules.PhoneNormalizer
import com.picklecallback.domain.rules.ScheduleEvaluator
import com.picklecallback.domain.usecase.BuildPicklePromptUseCase
import com.picklecallback.domain.usecase.HandleMissedCallResult
import com.picklecallback.domain.usecase.HandleMissedCallUseCase
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.AppSettings
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.ExcludedNumber
import com.picklecallback.model.MissedCallCandidate
import com.picklecallback.model.SmsSendResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * White-box branch, MC/DC, and concurrency race-condition tests for `:core:domain`
 * targeting 95%+ line and 90%+ branch coverage.
 */
class DomainBranchWhiteBoxTest {

    private val normalizer = PhoneNormalizer()
    private val masker = PhoneMasker()
    private val evaluator = ScheduleEvaluator()

    @Test
    fun `PhoneMasker covers all 8 length and regional prefix branches`() {
        assertEquals("****", masker.mask(""))
        assertEquals("****", masker.mask("---"))
        assertEquals("*", masker.mask("1"))
        assertEquals("**", masker.mask("12"))
        assertEquals("1*2", masker.mask("112"))
        assertEquals("1**4", masker.mask("1234"))
        assertEquals("15****00", masker.mask("15880000"))
        assertEquals("02-***-4567", masker.mask("021234567"))
        assertEquals("02-****-5678", masker.mask("0212345678"))
        assertEquals("031-***-5678", masker.mask("0312345678"))
        assertEquals("010-****-5678", masker.mask("01012345678"))
        assertEquals("010-****-9999", masker.mask("010123456789999"))
    }

    @Test
    fun `PhoneNormalizer covers 82010 13-digit, mismatched-length 8210, and non-010 display branches`() {
        assertEquals("01012345678", normalizer.normalize("+82-010-1234-5678"))
        assertEquals("8210123", normalizer.normalize("+82-10-123"))
        assertEquals("82010123", normalizer.normalize("82010123"))
        assertEquals("021234567", normalizer.formatForDisplay("021234567"))
        assertEquals("010-1234-5678", normalizer.formatForDisplay("01012345678"))
    }

    @Test
    fun `ScheduleEvaluator covers argument guards, invalid schedule bounds, equal bounds, and Sunday-to-Monday rollover`() {
        assertThrows(IllegalArgumentException::class.java) {
            evaluator.findActiveSchedule(emptyList(), isoDayOfWeek = 0, minuteOfDay = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            evaluator.findActiveSchedule(emptyList(), isoDayOfWeek = 8, minuteOfDay = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            evaluator.findActiveSchedule(emptyList(), isoDayOfWeek = 1, minuteOfDay = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            evaluator.findActiveSchedule(emptyList(), isoDayOfWeek = 1, minuteOfDay = 1440)
        }

        val malformedSchedules = listOf(
            ActiveSchedule(label = "비활성", daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK, startMinute = 0, endMinute = 600, enabled = false),
            ActiveSchedule(label = "빈요일", daysOfWeekMask = 0, startMinute = 0, endMinute = 600, enabled = true),
            ActiveSchedule(label = "음수시작", daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK, startMinute = -1, endMinute = 600, enabled = true),
            ActiveSchedule(label = "초과시작", daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK, startMinute = 1440, endMinute = 600, enabled = true),
            ActiveSchedule(label = "음수종료", daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK, startMinute = 0, endMinute = -1, enabled = true),
            ActiveSchedule(label = "초과종료", daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK, startMinute = 0, endMinute = 1440, enabled = true),
            ActiveSchedule(label = "동일시각", daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK, startMinute = 500, endMinute = 500, enabled = true),
        )
        assertNull(evaluator.findActiveSchedule(malformedSchedules, isoDayOfWeek = 1, minuteOfDay = 500))
        assertFalse(evaluator.isActive(malformedSchedules, isoDayOfWeek = 1, minuteOfDay = 500))

        // Sunday 23:00 ~ Monday 02:00 checked on Monday (isoDayOfWeek == 1 -> previousDayIso == 7)
        val sundayOvernight = listOf(
            ActiveSchedule(
                label = "일요일 심야",
                daysOfWeekMask = ActiveSchedule.SUNDAY_BIT,
                startMinute = 23 * 60,
                endMinute = 2 * 60,
                enabled = true,
            ),
        )
        assertTrue(evaluator.isActive(sundayOvernight, isoDayOfWeek = 1, minuteOfDay = 90))
        assertFalse(evaluator.isActive(sundayOvernight, isoDayOfWeek = 1, minuteOfDay = 120))
    }

    @Test
    fun `BuildPicklePromptUseCase trims non-010 raw phone numbers when substituting placeholder`() {
        val timeProvider = object : TimeProvider {
            override fun nowMillis(): Long = 0L
            override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
            override fun currentMinuteOfDay(nowMillis: Long): Int = 0
            override fun formatTimeHHmm(epochMillis: Long): String = "09:15"
        }
        val useCase = BuildPicklePromptUseCase(normalizer, timeProvider)
        val rendered = useCase("번호={phone}, 시각={missed_time}", "  02-123-4567  ", 0L)
        assertEquals("번호=02-123-4567, 시각=09:15", rendered)
    }

    @Test
    fun `HandleMissedCallUseCase handles concurrent duplicate insert (-1L) on both SENDING and SKIPPED paths and immediate SMS failure`() = runTest {
        var insertReturnId = -1L
        val statusUpdates = mutableListOf<Triple<Long, CallbackStatus, String?>>()
        var handoffCount = 0

        val racingLogRepo = object : CallbackLogRepository {
            override fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLog>> = emptyFlow()
            override suspend fun existsByCallLogId(callLogId: Long): Boolean = false // passed pre-check before race
            override suspend fun insert(log: CallbackLog): Long = insertReturnId
            override suspend fun updateStatus(logId: Long, status: CallbackStatus, reason: String?) {
                statusUpdates += Triple(logId, status, reason)
            }
            override suspend fun deleteExpired(cutoffMillis: Long): Int = 0
        }

        val useCase = HandleMissedCallUseCase(
            settingsRepository = object : SettingsRepository {
                override fun observeSettings(): Flow<AppSettings> = emptyFlow()
                override suspend fun getSettings(): AppSettings = AppSettings(
                    autoReplyEnabled = true,
                    smsTemplate = "",
                    promptTemplate = "   ",
                )
                override suspend fun setAutoReplyEnabled(enabled: Boolean) = Unit
                override suspend fun setScheduleModeEnabled(enabled: Boolean) = Unit
                override suspend fun setSmsTemplate(template: String) = Unit
                override suspend fun setPromptTemplate(template: String) = Unit
                override suspend fun setPicklePackageName(packageName: String) = Unit
                override suspend fun setExcludeSavedContacts(exclude: Boolean) = Unit
                override suspend fun setIncludeRejectedCalls(include: Boolean) = Unit
                override suspend fun resetSmsTemplate() = Unit
                override suspend fun resetPromptTemplate() = Unit
            },
            scheduleRepository = object : ScheduleRepository {
                override fun observeSchedules(): Flow<List<ActiveSchedule>> = emptyFlow()
                override suspend fun getEnabledSchedules(): List<ActiveSchedule> = emptyList()
                override suspend fun upsert(schedule: ActiveSchedule): Long = 1L
                override suspend fun setEnabled(id: Long, enabled: Boolean) = Unit
                override suspend fun delete(id: Long) = Unit
            },
            callbackLogRepository = racingLogRepo,
            exclusionRepository = object : ExclusionRepository {
                override fun observeExcludedNumbers(): Flow<List<ExcludedNumber>> = emptyFlow()
                override suspend fun isExcluded(normalizedNumber: String): Boolean = false
                override suspend fun add(normalizedNumber: String, memo: String): Long = 1L
                override suspend fun delete(id: Long) = Unit
            },
            cooldownRepository = object : CooldownRepository {
                override suspend fun isInCooldown(numberHash: String, nowMillis: Long): Boolean = false
                override suspend fun recordSent(numberHash: String, sentAtMillis: Long, expiresAtMillis: Long) = Unit
                override suspend fun deleteExpired(nowMillis: Long): Int = 0
            },
            contactLookup = object : ContactLookup {
                override suspend fun isSavedInContacts(normalizedNumber: String): Boolean = false
            },
            localSaltProvider = object : LocalSaltProvider {
                override suspend fun getOrCreateSalt(): String = "salt"
            },
            smsSender = object : SmsSender {
                var result: SmsSendResult = SmsSendResult.Failed("RADIO_OFF")
                override suspend fun send(logId: Long, destinationNumber: String, message: String): SmsSendResult = result
            }.also { sender ->
                // First test race (-1L), then test SMS immediate failure (insertReturnId = 77L)
            },
            callbackHandoffStrategy = object : CallbackHandoffStrategy {
                override suspend fun trigger(prompt: String, maskedNumber: String, occurredAtMillis: Long, isTest: Boolean) {
                    handoffCount++
                    assertTrue(prompt.contains(DefaultTemplates.PLACEHOLDER_PHONE.let { "010-1234-5678" }))
                }
            },
            timeProvider = object : TimeProvider {
                override fun nowMillis(): Long = 1_000_000L
                override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
                override fun currentMinuteOfDay(nowMillis: Long): Int = 600
                override fun formatTimeHHmm(epochMillis: Long): String = "10:00"
            },
            phoneNormalizer = normalizer,
            phoneMasker = masker,
            phoneHasher = PhoneHasher(),
            scheduleEvaluator = evaluator,
            buildPicklePromptUseCase = BuildPicklePromptUseCase(
                normalizer,
                object : TimeProvider {
                    override fun nowMillis(): Long = 1_000_000L
                    override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
                    override fun currentMinuteOfDay(nowMillis: Long): Int = 600
                    override fun formatTimeHHmm(epochMillis: Long): String = "10:00"
                },
            ),
        )

        // 1) Concurrent duplicate insert (-1L) on SENDING path -> Ignored without sending SMS
        assertEquals(
            HandleMissedCallResult.Ignored,
            useCase(MissedCallCandidate(1L, "01012345678", 1_000_000L, false)),
        )

        // 2) Concurrent duplicate insert (-1L) on SKIPPED path (non-010) -> Ignored
        assertEquals(
            HandleMissedCallResult.Ignored,
            useCase(MissedCallCandidate(2L, "021234567", 1_000_000L, false)),
        )

        // 3) Normal insert (77L) + immediate SmsSendResult.Failed -> updates DB to FAILED and skips handoff
        insertReturnId = 77L
        val failedOutcome = useCase(MissedCallCandidate(3L, "01012345678", 1_000_000L, false))
        assertEquals(HandleMissedCallResult.Failed(77L, "RADIO_OFF"), failedOutcome)
        assertEquals(listOf(Triple(77L, CallbackStatus.FAILED, "RADIO_OFF")), statusUpdates)
        assertEquals(0, handoffCount)
    }
}
