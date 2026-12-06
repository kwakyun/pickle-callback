package com.picklecallback.domain.usecase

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
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.AppSettings
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.ExcludedNumber
import com.picklecallback.model.MissedCallCandidate
import com.picklecallback.model.SkipReason
import com.picklecallback.model.SmsSendResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HandleMissedCallUseCaseTest {

    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var scheduleRepository: FakeScheduleRepository
    private lateinit var callbackLogRepository: FakeCallbackLogRepository
    private lateinit var exclusionRepository: FakeExclusionRepository
    private lateinit var cooldownRepository: FakeCooldownRepository
    private lateinit var contactLookup: FakeContactLookup
    private lateinit var localSaltProvider: FakeLocalSaltProvider
    private lateinit var smsSender: FakeSmsSender
    private lateinit var handoffStrategy: FakeHandoffStrategy
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var phoneHasher: PhoneHasher
    private lateinit var useCase: HandleMissedCallUseCase

    @Before
    fun setUp() {
        settingsRepository = FakeSettingsRepository(
            AppSettings(
                autoReplyEnabled = true,
                scheduleModeEnabled = false,
                excludeSavedContacts = true,
                includeRejectedCalls = false,
            ),
        )
        scheduleRepository = FakeScheduleRepository()
        callbackLogRepository = FakeCallbackLogRepository()
        exclusionRepository = FakeExclusionRepository()
        cooldownRepository = FakeCooldownRepository()
        contactLookup = FakeContactLookup()
        localSaltProvider = FakeLocalSaltProvider("fixed-local-salt")
        smsSender = FakeSmsSender()
        handoffStrategy = FakeHandoffStrategy()
        timeProvider = FakeTimeProvider(
            nowMillisValue = 1_700_000_000_000L,
            dayOfWeekIso = 1,
            minuteOfDay = 14 * 60 + 25,
            formattedTime = "14:25",
        )
        val phoneNormalizer = PhoneNormalizer()
        phoneHasher = PhoneHasher()
        useCase = HandleMissedCallUseCase(
            settingsRepository = settingsRepository,
            scheduleRepository = scheduleRepository,
            callbackLogRepository = callbackLogRepository,
            exclusionRepository = exclusionRepository,
            cooldownRepository = cooldownRepository,
            contactLookup = contactLookup,
            localSaltProvider = localSaltProvider,
            smsSender = smsSender,
            callbackHandoffStrategy = handoffStrategy,
            timeProvider = timeProvider,
            phoneNormalizer = phoneNormalizer,
            phoneMasker = PhoneMasker(),
            phoneHasher = phoneHasher,
            scheduleEvaluator = ScheduleEvaluator(),
            buildPicklePromptUseCase = BuildPicklePromptUseCase(phoneNormalizer, timeProvider),
        )
    }

    @Test
    fun `ignores call when autoReplyEnabled is false`() = runTest {
        settingsRepository.update(AppSettings(autoReplyEnabled = false))

        val result = useCase(candidate())

        assertEquals(HandleMissedCallResult.Ignored, result)
        assertTrue(callbackLogRepository.logs.isEmpty())
        assertTrue(smsSender.sentRequests.isEmpty())
        assertTrue(handoffStrategy.triggers.isEmpty())
    }

    @Test
    fun `ignores rejected call when includeRejectedCalls is false`() = runTest {
        val result = useCase(candidate(isRejected = true))

        assertEquals(HandleMissedCallResult.Ignored, result)
        assertTrue(callbackLogRepository.logs.isEmpty())
        assertTrue(smsSender.sentRequests.isEmpty())
    }

    @Test
    fun `processes rejected call when includeRejectedCalls is true`() = runTest {
        settingsRepository.update(
            AppSettings(
                autoReplyEnabled = true,
                includeRejectedCalls = true,
            ),
        )

        val result = useCase(candidate(isRejected = true))

        assertTrue(result is HandleMissedCallResult.Dispatched)
        assertEquals(1, smsSender.sentRequests.size)
        assertEquals(1, handoffStrategy.triggers.size)
    }

    @Test
    fun `ignores call when scheduleModeEnabled and current time is outside active schedules`() = runTest {
        settingsRepository.update(
            AppSettings(
                autoReplyEnabled = true,
                scheduleModeEnabled = true,
            ),
        )
        scheduleRepository.schedules += ActiveSchedule(
            id = 1L,
            label = "오전 수업",
            daysOfWeekMask = ActiveSchedule.MONDAY_BIT,
            startMinute = 9 * 60,
            endMinute = 12 * 60,
            enabled = true,
        )
        timeProvider.dayOfWeekIso = 1
        timeProvider.minuteOfDay = 14 * 60 + 25

        val result = useCase(candidate())

        assertEquals(HandleMissedCallResult.Ignored, result)
        assertTrue(callbackLogRepository.logs.isEmpty())
        assertTrue(smsSender.sentRequests.isEmpty())
    }

    @Test
    fun `dispatches call inside overnight schedule rollover window`() = runTest {
        settingsRepository.update(
            AppSettings(
                autoReplyEnabled = true,
                scheduleModeEnabled = true,
            ),
        )
        // Sunday 22:00 ~ Monday 02:00
        scheduleRepository.schedules += ActiveSchedule(
            id = 1L,
            label = "야간",
            daysOfWeekMask = ActiveSchedule.SUNDAY_BIT,
            startMinute = 22 * 60,
            endMinute = 2 * 60,
            enabled = true,
        )
        timeProvider.dayOfWeekIso = 1 // Monday
        timeProvider.minuteOfDay = 1 * 60 + 15 // 01:15

        val result = useCase(candidate())

        assertTrue(result is HandleMissedCallResult.Dispatched)
        assertEquals(1, smsSender.sentRequests.size)
    }

    @Test
    fun `ignores duplicate callLogId already stored`() = runTest {
        callbackLogRepository.insert(
            CallbackLog(
                callLogId = 100L,
                maskedNumber = "010-****-5678",
                occurredAt = 1_700_000_000_000L,
                status = CallbackStatus.SENT,
                createdAt = 1_700_000_000_000L,
            ),
        )

        val result = useCase(candidate(callLogId = 100L))

        assertEquals(HandleMissedCallResult.Ignored, result)
        assertEquals(1, callbackLogRepository.logs.size)
        assertTrue(smsSender.sentRequests.isEmpty())
    }

    @Test
    fun `ignores concurrent duplicate insert when repository returns -1L`() = runTest {
        callbackLogRepository.simulateDuplicateInsertConflict = true

        val result = useCase(candidate(callLogId = 200L))

        assertEquals(HandleMissedCallResult.Ignored, result)
        assertTrue(smsSender.sentRequests.isEmpty())
        assertTrue(cooldownRepository.entries.isEmpty())
        assertTrue(handoffStrategy.triggers.isEmpty())
    }

    @Test
    fun `skips non-010 numbers and records masked NON_MOBILE log`() = runTest {
        val result = useCase(candidate(callLogId = 101L, rawNumber = "02-1234-5678"))

        assertEquals(HandleMissedCallResult.Skipped(SkipReason.NON_MOBILE), result)
        assertEquals(1, callbackLogRepository.logs.size)
        val log = callbackLogRepository.logs.single()
        assertEquals(CallbackStatus.SKIPPED, log.status)
        assertEquals(SkipReason.NON_MOBILE.name, log.reason)
        assertEquals("02-****-5678", log.maskedNumber)
        assertTrue(smsSender.sentRequests.isEmpty())
        assertFalse(contactLookup.wasCalled)
    }

    @Test
    fun `skips excluded number and records masked EXCLUDED_NUMBER log`() = runTest {
        exclusionRepository.excludedNumbers += "01012345678"

        val result = useCase(candidate(callLogId = 102L, rawNumber = "+82 10-1234-5678"))

        assertEquals(HandleMissedCallResult.Skipped(SkipReason.EXCLUDED_NUMBER), result)
        val log = callbackLogRepository.logs.single()
        assertEquals(CallbackStatus.SKIPPED, log.status)
        assertEquals(SkipReason.EXCLUDED_NUMBER.name, log.reason)
        assertEquals("010-****-5678", log.maskedNumber)
        assertTrue(smsSender.sentRequests.isEmpty())
        assertFalse(contactLookup.wasCalled)
    }

    @Test
    fun `skips saved contact when excludeSavedContacts is true`() = runTest {
        contactLookup.savedNumbers += "01012345678"

        val result = useCase(candidate(callLogId = 103L, rawNumber = "010-1234-5678"))

        assertEquals(HandleMissedCallResult.Skipped(SkipReason.SAVED_CONTACT), result)
        val log = callbackLogRepository.logs.single()
        assertEquals(CallbackStatus.SKIPPED, log.status)
        assertEquals(SkipReason.SAVED_CONTACT.name, log.reason)
        assertEquals("010-****-5678", log.maskedNumber)
        assertTrue(smsSender.sentRequests.isEmpty())
    }

    @Test
    fun `does not skip saved contact when excludeSavedContacts is false`() = runTest {
        settingsRepository.update(
            AppSettings(
                autoReplyEnabled = true,
                excludeSavedContacts = false,
            ),
        )
        contactLookup.savedNumbers += "01012345678"

        val result = useCase(candidate(callLogId = 104L, rawNumber = "010-1234-5678"))

        assertTrue(result is HandleMissedCallResult.Dispatched)
        assertFalse(contactLookup.wasCalled)
        assertEquals(1, smsSender.sentRequests.size)
    }

    @Test
    fun `enforces 10-minute cooldown boundary using salted SHA-256 hash`() = runTest {
        val t0 = 1_700_000_000_000L
        timeProvider.nowMillisValue = t0

        // First call -> dispatched
        val first = useCase(candidate(callLogId = 201L, rawNumber = "010-1234-5678", occurredAt = t0))
        assertTrue(first is HandleMissedCallResult.Dispatched)

        // Verify cooldown entry stores salted hash, NOT raw phone number
        val expectedHash = phoneHasher.hash("fixed-local-salt", "01012345678")
        assertTrue(cooldownRepository.entries.containsKey(expectedHash))
        assertFalse(cooldownRepository.entries.containsKey("01012345678"))
        assertEquals(t0 + DefaultTemplates.COOLDOWN_DURATION_MILLIS, cooldownRepository.entries[expectedHash])

        // 9m 59.999s later (still in cooldown) with +82 format -> SKIPPED(COOLDOWN)
        timeProvider.nowMillisValue = t0 + DefaultTemplates.COOLDOWN_DURATION_MILLIS - 1L
        val second = useCase(candidate(callLogId = 202L, rawNumber = "+821012345678", occurredAt = timeProvider.nowMillisValue))
        assertEquals(HandleMissedCallResult.Skipped(SkipReason.COOLDOWN), second)
        assertEquals(1, smsSender.sentRequests.size)

        // Exact 10m 00.000s later (cooldown expired) -> Dispatched again
        timeProvider.nowMillisValue = t0 + DefaultTemplates.COOLDOWN_DURATION_MILLIS
        val third = useCase(candidate(callLogId = 203L, rawNumber = "01012345678", occurredAt = timeProvider.nowMillisValue))
        assertTrue(third is HandleMissedCallResult.Dispatched)
        assertEquals(2, smsSender.sentRequests.size)
    }

    @Test
    fun `updates log to FAILED and skips handoff when SmsSender fails immediately`() = runTest {
        smsSender.nextResult = SmsSendResult.Failed("SMS_PERMISSION_DENIED")

        val result = useCase(candidate(callLogId = 301L, rawNumber = "010-1234-5678"))

        assertEquals(HandleMissedCallResult.Failed(logId = 1L, reason = "SMS_PERMISSION_DENIED"), result)
        val log = callbackLogRepository.logs.single()
        assertEquals(CallbackStatus.FAILED, log.status)
        assertEquals("SMS_PERMISSION_DENIED", log.reason)
        assertEquals("010-****-5678", log.maskedNumber)
        assertTrue(handoffStrategy.triggers.isEmpty())
    }

    @Test
    fun `dispatches SMS with normalized number and triggers handoff with populated prompt`() = runTest {
        val customSms = "테스트 안내 문자입니다."
        val customPrompt = "대상={phone}, 시각={missed_time}"
        settingsRepository.update(
            AppSettings(
                autoReplyEnabled = true,
                smsTemplate = customSms,
                promptTemplate = customPrompt,
            ),
        )

        val occurredAt = 1_700_000_000_000L
        val result = useCase(candidate(callLogId = 401L, rawNumber = "+82-10-1234-5678", occurredAt = occurredAt))

        assertEquals(HandleMissedCallResult.Dispatched(logId = 1L), result)

        val log = callbackLogRepository.logs.single()
        assertEquals(CallbackStatus.SENDING, log.status)
        assertNull(log.reason)
        assertEquals("010-****-5678", log.maskedNumber)
        assertEquals(occurredAt, log.occurredAt)

        val sms = smsSender.sentRequests.single()
        assertEquals(1L, sms.logId)
        assertEquals("01012345678", sms.destinationNumber)
        assertEquals(customSms, sms.message)

        val handoff = handoffStrategy.triggers.single()
        assertEquals("대상=010-1234-5678, 시각=14:25", handoff.prompt)
        assertEquals("010-****-5678", handoff.maskedNumber)
        assertEquals(occurredAt, handoff.occurredAtMillis)
        assertFalse(handoff.isTest)
    }

    private fun candidate(
        callLogId: Long = 1L,
        rawNumber: String = "010-1234-5678",
        occurredAt: Long = 1_700_000_000_000L,
        isRejected: Boolean = false,
    ): MissedCallCandidate = MissedCallCandidate(
        callLogId = callLogId,
        rawNumber = rawNumber,
        occurredAt = occurredAt,
        isRejected = isRejected,
    )

    private class FakeSettingsRepository(initial: AppSettings) : SettingsRepository {
        private val flow = MutableStateFlow(initial)
        fun update(settings: AppSettings) {
            flow.value = settings
        }

        override fun observeSettings(): Flow<AppSettings> = flow
        override suspend fun getSettings(): AppSettings = flow.value
        override suspend fun setAutoReplyEnabled(enabled: Boolean) { flow.value = flow.value.copy(autoReplyEnabled = enabled) }
        override suspend fun setScheduleModeEnabled(enabled: Boolean) { flow.value = flow.value.copy(scheduleModeEnabled = enabled) }
        override suspend fun setSmsTemplate(template: String) { flow.value = flow.value.copy(smsTemplate = template) }
        override suspend fun setPromptTemplate(template: String) { flow.value = flow.value.copy(promptTemplate = template) }
        override suspend fun setPicklePackageName(packageName: String) { flow.value = flow.value.copy(picklePackageName = packageName) }
        override suspend fun setExcludeSavedContacts(exclude: Boolean) { flow.value = flow.value.copy(excludeSavedContacts = exclude) }
        override suspend fun setIncludeRejectedCalls(include: Boolean) { flow.value = flow.value.copy(includeRejectedCalls = include) }
        override suspend fun resetSmsTemplate() { flow.value = flow.value.copy(smsTemplate = DefaultTemplates.DEFAULT_SMS_TEMPLATE) }
        override suspend fun resetPromptTemplate() { flow.value = flow.value.copy(promptTemplate = DefaultTemplates.DEFAULT_PROMPT_TEMPLATE) }
    }

    private class FakeScheduleRepository : ScheduleRepository {
        val schedules = mutableListOf<ActiveSchedule>()
        override fun observeSchedules(): Flow<List<ActiveSchedule>> = MutableStateFlow(schedules)
        override suspend fun getEnabledSchedules(): List<ActiveSchedule> = schedules.filter { it.enabled }
        override suspend fun upsert(schedule: ActiveSchedule): Long = schedule.id
        override suspend fun setEnabled(id: Long, enabled: Boolean) {}
        override suspend fun delete(id: Long) {}
    }

    private class FakeCallbackLogRepository : CallbackLogRepository {
        val logs = mutableListOf<CallbackLog>()
        var simulateDuplicateInsertConflict: Boolean = false
        private var nextId = 1L

        override fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLog>> =
            MutableStateFlow(logs.filter { it.createdAt >= cutoffMillis })

        override suspend fun existsByCallLogId(callLogId: Long): Boolean =
            logs.any { it.callLogId == callLogId }

        override suspend fun insert(log: CallbackLog): Long {
            if (simulateDuplicateInsertConflict || logs.any { it.callLogId == log.callLogId }) {
                return -1L
            }
            val assignedId = nextId++
            logs += log.copy(id = assignedId)
            return assignedId
        }

        override suspend fun updateStatus(logId: Long, status: CallbackStatus, reason: String?) {
            val index = logs.indexOfFirst { it.id == logId }
            if (index >= 0) {
                logs[index] = logs[index].copy(status = status, reason = reason)
            }
        }

        override suspend fun deleteExpired(cutoffMillis: Long): Int {
            val before = logs.size
            logs.removeAll { it.createdAt < cutoffMillis }
            return before - logs.size
        }
    }

    private class FakeExclusionRepository : ExclusionRepository {
        val excludedNumbers = mutableSetOf<String>()
        override fun observeExcludedNumbers(): Flow<List<ExcludedNumber>> = MutableStateFlow(emptyList())
        override suspend fun isExcluded(normalizedNumber: String): Boolean = normalizedNumber in excludedNumbers
        override suspend fun add(normalizedNumber: String, memo: String): Long = 1L
        override suspend fun delete(id: Long) {}
    }

    private class FakeCooldownRepository : CooldownRepository {
        val entries = mutableMapOf<String, Long>() // numberHash -> expiresAtMillis

        override suspend fun isInCooldown(numberHash: String, nowMillis: Long): Boolean {
            val expiresAt = entries[numberHash] ?: return false
            return expiresAt > nowMillis
        }

        override suspend fun recordSent(numberHash: String, sentAtMillis: Long, expiresAtMillis: Long) {
            entries[numberHash] = expiresAtMillis
        }

        override suspend fun deleteExpired(nowMillis: Long): Int {
            val expired = entries.filterValues { it <= nowMillis }.keys
            expired.forEach { entries.remove(it) }
            return expired.size
        }
    }

    private class FakeContactLookup : ContactLookup {
        val savedNumbers = mutableSetOf<String>()
        var wasCalled: Boolean = false

        override suspend fun isSavedInContacts(normalizedNumber: String): Boolean {
            wasCalled = true
            return normalizedNumber in savedNumbers
        }
    }

    private class FakeLocalSaltProvider(private val salt: String) : LocalSaltProvider {
        override suspend fun getOrCreateSalt(): String = salt
    }

    private data class SentSmsRequest(
        val logId: Long,
        val destinationNumber: String,
        val message: String,
    )

    private class FakeSmsSender : SmsSender {
        val sentRequests = mutableListOf<SentSmsRequest>()
        var nextResult: SmsSendResult = SmsSendResult.Dispatched

        override suspend fun send(logId: Long, destinationNumber: String, message: String): SmsSendResult {
            sentRequests += SentSmsRequest(logId, destinationNumber, message)
            return nextResult
        }
    }

    private data class HandoffTrigger(
        val prompt: String,
        val maskedNumber: String,
        val occurredAtMillis: Long,
        val isTest: Boolean,
    )

    private class FakeHandoffStrategy : CallbackHandoffStrategy {
        val triggers = mutableListOf<HandoffTrigger>()

        override suspend fun trigger(
            prompt: String,
            maskedNumber: String,
            occurredAtMillis: Long,
            isTest: Boolean,
        ) {
            triggers += HandoffTrigger(prompt, maskedNumber, occurredAtMillis, isTest)
        }
    }

    private class FakeTimeProvider(
        var nowMillisValue: Long,
        var dayOfWeekIso: Int,
        var minuteOfDay: Int,
        var formattedTime: String,
    ) : TimeProvider {
        override fun nowMillis(): Long = nowMillisValue
        override fun currentDayOfWeekIso(nowMillis: Long): Int = dayOfWeekIso
        override fun currentMinuteOfDay(nowMillis: Long): Int = minuteOfDay
        override fun formatTimeHHmm(epochMillis: Long): String = formattedTime
    }
}
