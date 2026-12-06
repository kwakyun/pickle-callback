package com.picklecallback.domain.blackbox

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
import com.picklecallback.domain.rules.SmsLengthChecker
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
import com.picklecallback.model.SkipReason
import com.picklecallback.model.SmsSendResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Specification-driven Black-Box Test Suite covering:
 * - B1: Equivalence Partitioning (EP) & Boundary Value Analysis (BVA)
 * - B2: Decision Table Testing (DT-01 ~ DT-09)
 * - Privacy & Output Invariants (masking, hashing across formats, 24h retention boundary)
 */
class BlackBoxSpecificationTest {

    private lateinit var settingsRepo: InMemorySettingsRepo
    private lateinit var scheduleRepo: InMemoryScheduleRepo
    private lateinit var logRepo: InMemoryLogRepo
    private lateinit var exclusionRepo: InMemoryExclusionRepo
    private lateinit var cooldownRepo: InMemoryCooldownRepo
    private lateinit var contacts: InMemoryContacts
    private lateinit var smsOutbox: RecordingSmsOutbox
    private lateinit var handoffOutbox: RecordingHandoffOutbox
    private lateinit var clock: ControllableClock
    private lateinit var systemUnderTest: HandleMissedCallUseCase
    private lateinit var smsLengthChecker: SmsLengthChecker

    @Before
    fun setUp() {
        settingsRepo = InMemorySettingsRepo(
            AppSettings(
                autoReplyEnabled = true,
                scheduleModeEnabled = false,
                excludeSavedContacts = true,
                includeRejectedCalls = false,
            ),
        )
        scheduleRepo = InMemoryScheduleRepo()
        logRepo = InMemoryLogRepo()
        exclusionRepo = InMemoryExclusionRepo()
        cooldownRepo = InMemoryCooldownRepo()
        contacts = InMemoryContacts()
        smsOutbox = RecordingSmsOutbox()
        handoffOutbox = RecordingHandoffOutbox()
        clock = ControllableClock(
            nowMillis = 1_700_000_000_000L,
            isoDayOfWeek = 1, // Monday
            minuteOfDay = 10 * 60, // 10:00
            hhMm = "10:00",
        )
        val normalizer = PhoneNormalizer()
        smsLengthChecker = SmsLengthChecker()
        systemUnderTest = HandleMissedCallUseCase(
            settingsRepository = settingsRepo,
            scheduleRepository = scheduleRepo,
            callbackLogRepository = logRepo,
            exclusionRepository = exclusionRepo,
            cooldownRepository = cooldownRepo,
            contactLookup = contacts,
            localSaltProvider = object : LocalSaltProvider {
                override suspend fun getOrCreateSalt(): String = "spec-test-random-salt-64hex"
            },
            smsSender = smsOutbox,
            callbackHandoffStrategy = handoffOutbox,
            timeProvider = clock,
            phoneNormalizer = normalizer,
            phoneMasker = PhoneMasker(),
            phoneHasher = PhoneHasher(),
            scheduleEvaluator = ScheduleEvaluator(),
            buildPicklePromptUseCase = BuildPicklePromptUseCase(normalizer, clock),
        )
    }

    // =========================================================================
    // B1-EP: Caller Phone Number Equivalence Partitions
    // =========================================================================

    @Test
    fun `EP valid Korean 010 formats all dispatch SMS, mask log, and format prompt phone`() = runTest {
        val validFormats = listOf(
            "010-1234-5678",
            "01012345678",
            "+82-10-1234-5678",
            "+82 10 1234 5678",
            "821012345678",
        )

        validFormats.forEachIndexed { idx, inputNumber ->
            // Advance past 10m cooldown for each independent partition check
            clock.nowMillis += (idx + 1) * 700_000L

            val result = systemUnderTest(
                MissedCallCandidate(
                    callLogId = (idx + 1).toLong(),
                    rawNumber = inputNumber,
                    occurredAt = clock.nowMillis,
                    isRejected = false,
                ),
            )

            assertTrue("Expected Dispatched for '$inputNumber', got $result", result is HandleMissedCallResult.Dispatched)
            val lastSms = smsOutbox.sent.last()
            assertEquals("01012345678", lastSms.destination)
            assertEquals(DefaultTemplates.DEFAULT_SMS_TEMPLATE, lastSms.message)

            val lastHandoff = handoffOutbox.events.last()
            assertEquals("010-****-5678", lastHandoff.maskedNumber)
            assertTrue(lastHandoff.prompt.contains("010-1234-5678"))
            assertFalse(lastHandoff.isTest)
        }

        // Privacy invariant: logs store ONLY masked numbers, never raw numbers
        assertTrue(logRepo.allLogs().all { it.maskedNumber == "010-****-5678" })
    }

    @Test
    fun `EP non-target phone partitions never send SMS and record SKIPPED NON_MOBILE`() = runTest {
        val nonTargetNumbers = listOf(
            "02-123-4567",      // Seoul landline
            "031-987-6543",     // Regional landline
            "1588-0000",        // Representative number
            "070-1234-5678",    // VoIP
            "011-123-4567",     // Legacy mobile prefix
            "112",              // Emergency/short code
            "unknown",          // Restricted / unknown caller ID
        )

        nonTargetNumbers.forEachIndexed { idx, raw ->
            val result = systemUnderTest(
                MissedCallCandidate(
                    callLogId = 100L + idx,
                    rawNumber = raw,
                    occurredAt = clock.nowMillis,
                    isRejected = false,
                ),
            )
            assertEquals("Failed for '$raw'", HandleMissedCallResult.Skipped(SkipReason.NON_MOBILE), result)
        }

        assertTrue(smsOutbox.sent.isEmpty())
        assertTrue(handoffOutbox.events.isEmpty())
        assertEquals(nonTargetNumbers.size, logRepo.allLogs().count { it.status == CallbackStatus.SKIPPED })
    }

    // =========================================================================
    // B1-BVA: Boundary Value Analysis
    // =========================================================================

    @Test
    fun `BVA SMS character length boundaries at 0, 1, 68, 69, 70, 71, 134, 135`() = runTest {
        val defaultLen = DefaultTemplates.DEFAULT_SMS_TEMPLATE.length
        assertEquals(68, defaultLen)

        val cases = listOf(
            "" to Triple(0, false, 0),
            "가" to Triple(1, false, 1),
            DefaultTemplates.DEFAULT_SMS_TEMPLATE to Triple(68, false, 1),
            "가".repeat(69) to Triple(69, false, 1),
            "가".repeat(70) to Triple(70, false, 1),
            "가".repeat(71) to Triple(71, true, 2),
            "가".repeat(134) to Triple(134, true, 2),
            "가".repeat(135) to Triple(135, true, 3),
        )

        for ((text, expected) in cases) {
            val info = smsLengthChecker.inspect(text)
            assertEquals("Length mismatch for len=${text.length}", expected.first, info.length)
            assertEquals("OverLimit mismatch for len=${text.length}", expected.second, info.isOverLimit)
            assertEquals("Segment mismatch for len=${text.length}", expected.third, info.segmentCount)
        }

        // BVA 0-char / blank template fallback to 68-char default during dispatch
        settingsRepo.setSmsTemplate("   ")
        val res = systemUnderTest(MissedCallCandidate(500L, "010-2222-3333", clock.nowMillis, false))
        assertTrue(res is HandleMissedCallResult.Dispatched)
        assertEquals(DefaultTemplates.DEFAULT_SMS_TEMPLATE, smsOutbox.sent.single().message)
    }

    @Test
    fun `BVA 10-minute cooldown exact millisecond boundaries across different number formats`() = runTest {
        val t0 = 1_700_000_000_000L
        clock.nowMillis = t0

        // Initial missed call at t0 -> Dispatched
        val r1 = systemUnderTest(MissedCallCandidate(1L, "010-5555-6666", t0, false))
        assertTrue(r1 is HandleMissedCallResult.Dispatched)

        // +0ms same caller with +82 international format -> Blocked by cooldown
        val r2 = systemUnderTest(MissedCallCandidate(2L, "+82-10-5555-6666", t0, false))
        assertEquals(HandleMissedCallResult.Skipped(SkipReason.COOLDOWN), r2)

        // +599,999ms (9m 59.999s) -> Blocked by cooldown
        clock.nowMillis = t0 + 599_999L
        val r3 = systemUnderTest(MissedCallCandidate(3L, "01055556666", clock.nowMillis, false))
        assertEquals(HandleMissedCallResult.Skipped(SkipReason.COOLDOWN), r3)

        // +600,000ms (exact 10m 00.000s) -> Cooldown expired, Dispatched!
        clock.nowMillis = t0 + 600_000L
        val r4 = systemUnderTest(MissedCallCandidate(4L, "010-5555-6666", clock.nowMillis, false))
        assertTrue(r4 is HandleMissedCallResult.Dispatched)
        assertEquals(2, smsOutbox.sent.size)
    }

    @Test
    fun `BVA normal and midnight-crossing schedule minute boundaries`() = runTest {
        settingsRepo.setScheduleModeEnabled(true)
        // Schedule A: Weekdays (Mon-Fri) 09:00 (540) ~ 12:00 (720)
        // Schedule B: Friday night 23:00 (1380) ~ 02:00 (120) crossing into Saturday morning
        scheduleRepo.upsert(
            ActiveSchedule(
                label = "오전 수업",
                daysOfWeekMask = ActiveSchedule.WEEKDAYS_MASK,
                startMinute = 9 * 60,
                endMinute = 12 * 60,
                enabled = true,
            ),
        )
        scheduleRepo.upsert(
            ActiveSchedule(
                label = "금요일 심야 집중",
                daysOfWeekMask = ActiveSchedule.FRIDAY_BIT, // Friday only
                startMinute = 23 * 60,
                endMinute = 2 * 60,
                enabled = true,
            ),
        )

        val probes = listOf(
            // (isoDay, hour, minute, expectedDispatched, label)
            Tuple5(1, 8, 59, false, "Mon 08:59 (1m before start)"),
            Tuple5(1, 9, 0, true, "Mon 09:00 (exact start)"),
            Tuple5(1, 11, 59, true, "Mon 11:59 (1m before end)"),
            Tuple5(1, 12, 0, false, "Mon 12:00 (exact end - exclusive)"),
            Tuple5(6, 10, 0, false, "Sat 10:00 (weekend outside weekday mask)"),
            Tuple5(5, 22, 59, false, "Fri 22:59 (1m before overnight start)"),
            Tuple5(5, 23, 0, true, "Fri 23:00 (exact overnight start)"),
            Tuple5(6, 0, 0, true, "Sat 00:00 (midnight wrap from Fri)"),
            Tuple5(6, 1, 59, true, "Sat 01:59 (1m before overnight end)"),
            Tuple5(6, 2, 0, false, "Sat 02:00 (exact overnight end)"),
            Tuple5(7, 1, 0, false, "Sun 01:00 (prev day is Sat, not Fri)"),
        )

        probes.forEachIndexed { idx, probe ->
            clock.nowMillis += 700_000L // avoid cooldown interference
            clock.isoDayOfWeek = probe.day
            clock.minuteOfDay = probe.hour * 60 + probe.min

            val outcome = systemUnderTest(
                MissedCallCandidate(
                    callLogId = 1000L + idx,
                    rawNumber = "010-7777-8888",
                    occurredAt = clock.nowMillis,
                    isRejected = false,
                ),
            )
            if (probe.expectedDispatched) {
                assertTrue("Expected Dispatched at ${probe.desc}, got $outcome", outcome is HandleMissedCallResult.Dispatched)
            } else {
                assertEquals("Expected Ignored at ${probe.desc}", HandleMissedCallResult.Ignored, outcome)
            }
        }
    }

    @Test
    fun `BVA 24-hour log retention boundary at exact cutoff`() = runTest {
        val now = 2_000_000_000_000L
        val cutoff = now - DefaultTemplates.LOG_RETENTION_MILLIS // now - 86,400,000ms

        logRepo.insert(CallbackLog(callLogId = 1L, maskedNumber = "010-****-0001", occurredAt = cutoff - 1L, status = CallbackStatus.SENT, createdAt = cutoff - 1L))
        logRepo.insert(CallbackLog(callLogId = 2L, maskedNumber = "010-****-0002", occurredAt = cutoff, status = CallbackStatus.SENT, createdAt = cutoff))
        logRepo.insert(CallbackLog(callLogId = 3L, maskedNumber = "010-****-0003", occurredAt = cutoff + 1L, status = CallbackStatus.SENT, createdAt = cutoff + 1L))

        val visibleBeforeDelete = logRepo.observeRecentLogs(cutoff).first()
        assertEquals(listOf(3L, 2L), visibleBeforeDelete.map { it.callLogId })

        val deletedCount = logRepo.deleteExpired(cutoff)
        assertEquals(1, deletedCount)
        assertFalse(logRepo.existsByCallLogId(1L))
        assertTrue(logRepo.existsByCallLogId(2L))
    }

    // =========================================================================
    // B2: Decision Table Testing (DT-01 ~ DT-09)
    // =========================================================================

    @Test
    fun `Decision Table DT-01 through DT-09 matches specification`() = runTest {
        scheduleRepo.upsert(
            ActiveSchedule(
                label = "근무",
                daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK,
                startMinute = 9 * 60,
                endMinute = 18 * 60,
                enabled = true,
            ),
        )
        exclusionRepo.add("01099990000", "스팸/제외")
        contacts.savedNumbers += "01088880000"

        // DT-01: Master OFF -> Ignored
        settingsRepo.setAutoReplyEnabled(false)
        assertEquals(
            HandleMissedCallResult.Ignored,
            systemUnderTest(MissedCallCandidate(10L, "01011112222", clock.nowMillis, isRejected = false)),
        )

        // Enable master switch for DT-02 ~ DT-09
        settingsRepo.setAutoReplyEnabled(true)

        // DT-02: Rejected call + includeRejectedCalls OFF -> Ignored
        settingsRepo.setIncludeRejectedCalls(false)
        assertEquals(
            HandleMissedCallResult.Ignored,
            systemUnderTest(MissedCallCandidate(20L, "01011112222", clock.nowMillis, isRejected = true)),
        )

        // DT-03: Rejected call + includeRejectedCalls ON -> Dispatched
        settingsRepo.setIncludeRejectedCalls(true)
        assertTrue(
            systemUnderTest(MissedCallCandidate(30L, "01011112222", clock.nowMillis, isRejected = true))
                is HandleMissedCallResult.Dispatched,
        )

        // DT-04: Schedule mode ON, outside schedule (22:00) -> Ignored
        settingsRepo.setScheduleModeEnabled(true)
        clock.minuteOfDay = 22 * 60
        assertEquals(
            HandleMissedCallResult.Ignored,
            systemUnderTest(MissedCallCandidate(40L, "01033334444", clock.nowMillis, isRejected = false)),
        )

        // Move back inside schedule (10:00) for DT-05 ~ DT-09
        clock.minuteOfDay = 10 * 60

        // DT-05: Non-010 landline -> SKIPPED(NON_MOBILE)
        assertEquals(
            HandleMissedCallResult.Skipped(SkipReason.NON_MOBILE),
            systemUnderTest(MissedCallCandidate(50L, "02-555-1234", clock.nowMillis, isRejected = false)),
        )

        // DT-06: Explicitly excluded number -> SKIPPED(EXCLUDED_NUMBER)
        assertEquals(
            HandleMissedCallResult.Skipped(SkipReason.EXCLUDED_NUMBER),
            systemUnderTest(MissedCallCandidate(60L, "010-9999-0000", clock.nowMillis, isRejected = false)),
        )

        // DT-07: Saved contact while excludeSavedContacts ON -> SKIPPED(SAVED_CONTACT)
        settingsRepo.setExcludeSavedContacts(true)
        assertEquals(
            HandleMissedCallResult.Skipped(SkipReason.SAVED_CONTACT),
            systemUnderTest(MissedCallCandidate(70L, "010-8888-0000", clock.nowMillis, isRejected = false)),
        )

        // DT-08: Repeat call within 10m from 01011112222 (dispatched in DT-03) -> SKIPPED(COOLDOWN)
        assertEquals(
            HandleMissedCallResult.Skipped(SkipReason.COOLDOWN),
            systemUnderTest(MissedCallCandidate(80L, "010-1111-2222", clock.nowMillis, isRejected = false)),
        )

        // DT-09: Fresh unknown 010 number inside active schedule -> Dispatched
        assertTrue(
            systemUnderTest(MissedCallCandidate(90L, "010-4444-5555", clock.nowMillis, isRejected = false))
                is HandleMissedCallResult.Dispatched,
        )
    }

    private data class Tuple5(
        val day: Int,
        val hour: Int,
        val min: Int,
        val expectedDispatched: Boolean,
        val desc: String,
    )

    // --- Minimal In-Memory Black-Box Test Doubles ---

    private class ControllableClock(
        var nowMillis: Long,
        var isoDayOfWeek: Int,
        var minuteOfDay: Int,
        var hhMm: String,
    ) : TimeProvider {
        override fun nowMillis(): Long = nowMillis
        override fun currentDayOfWeekIso(nowMillis: Long): Int = isoDayOfWeek
        override fun currentMinuteOfDay(nowMillis: Long): Int = minuteOfDay
        override fun formatTimeHHmm(epochMillis: Long): String = hhMm
    }

    private class InMemorySettingsRepo(initial: AppSettings) : SettingsRepository {
        private val flow = MutableStateFlow(initial)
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

    private class InMemoryScheduleRepo : ScheduleRepository {
        private var nextId = 1L
        private val flow = MutableStateFlow<List<ActiveSchedule>>(emptyList())
        override fun observeSchedules(): Flow<List<ActiveSchedule>> = flow
        override suspend fun getEnabledSchedules(): List<ActiveSchedule> = flow.value.filter { it.enabled }
        override suspend fun upsert(schedule: ActiveSchedule): Long {
            val id = if (schedule.id == 0L) nextId++ else schedule.id
            flow.value = flow.value.filterNot { it.id == id } + schedule.copy(id = id)
            return id
        }
        override suspend fun setEnabled(id: Long, enabled: Boolean) {
            flow.value = flow.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        }
        override suspend fun delete(id: Long) {
            flow.value = flow.value.filterNot { it.id == id }
        }
    }

    private class InMemoryLogRepo : CallbackLogRepository {
        private var nextId = 1L
        private val flow = MutableStateFlow<List<CallbackLog>>(emptyList())
        fun allLogs(): List<CallbackLog> = flow.value
        override fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLog>> =
            flow.map { list -> list.filter { it.createdAt >= cutoffMillis }.sortedByDescending { it.occurredAt } }
        override suspend fun existsByCallLogId(callLogId: Long): Boolean = flow.value.any { it.callLogId == callLogId }
        override suspend fun insert(log: CallbackLog): Long {
            if (existsByCallLogId(log.callLogId)) return -1L
            val id = nextId++
            flow.value = flow.value + log.copy(id = id)
            return id
        }
        override suspend fun updateStatus(logId: Long, status: CallbackStatus, reason: String?) {
            flow.value = flow.value.map { if (it.id == logId) it.copy(status = status, reason = reason) else it }
        }
        override suspend fun deleteExpired(cutoffMillis: Long): Int {
            val before = flow.value.size
            flow.value = flow.value.filter { it.createdAt >= cutoffMillis }
            return before - flow.value.size
        }
    }

    private class InMemoryExclusionRepo : ExclusionRepository {
        private var nextId = 1L
        private val flow = MutableStateFlow<List<ExcludedNumber>>(emptyList())
        override fun observeExcludedNumbers(): Flow<List<ExcludedNumber>> = flow
        override suspend fun isExcluded(normalizedNumber: String): Boolean = flow.value.any { it.normalizedNumber == normalizedNumber }
        override suspend fun add(normalizedNumber: String, memo: String): Long {
            val id = nextId++
            flow.value = flow.value.filterNot { it.normalizedNumber == normalizedNumber } +
                ExcludedNumber(id, normalizedNumber, memo, id)
            return id
        }
        override suspend fun delete(id: Long) { flow.value = flow.value.filterNot { it.id == id } }
    }

    private class InMemoryCooldownRepo : CooldownRepository {
        private val map = mutableMapOf<String, Long>()
        override suspend fun isInCooldown(numberHash: String, nowMillis: Long): Boolean =
            (map[numberHash] ?: Long.MIN_VALUE) > nowMillis
        override suspend fun recordSent(numberHash: String, sentAtMillis: Long, expiresAtMillis: Long) {
            map[numberHash] = expiresAtMillis
        }
        override suspend fun deleteExpired(nowMillis: Long): Int {
            val expired = map.filterValues { it <= nowMillis }.keys.toList()
            expired.forEach { map.remove(it) }
            return expired.size
        }
    }

    private class InMemoryContacts : ContactLookup {
        val savedNumbers = mutableSetOf<String>()
        override suspend fun isSavedInContacts(normalizedNumber: String): Boolean = normalizedNumber in savedNumbers
    }

    private data class SentSmsRecord(val logId: Long, val destination: String, val message: String)

    private class RecordingSmsOutbox : SmsSender {
        val sent = mutableListOf<SentSmsRecord>()
        override suspend fun send(logId: Long, destinationNumber: String, message: String): SmsSendResult {
            sent += SentSmsRecord(logId, destinationNumber, message)
            return SmsSendResult.Dispatched
        }
    }

    private data class HandoffRecord(val prompt: String, val maskedNumber: String, val isTest: Boolean)

    private class RecordingHandoffOutbox : CallbackHandoffStrategy {
        val events = mutableListOf<HandoffRecord>()
        override suspend fun trigger(prompt: String, maskedNumber: String, occurredAtMillis: Long, isTest: Boolean) {
            events += HandoffRecord(prompt, maskedNumber, isTest)
        }
    }
}
