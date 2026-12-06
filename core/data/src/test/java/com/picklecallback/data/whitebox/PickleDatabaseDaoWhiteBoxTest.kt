package com.picklecallback.data.whitebox

import android.app.Application
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.picklecallback.data.local.db.PickleDatabase
import com.picklecallback.data.repository.CallbackLogRepositoryImpl
import com.picklecallback.data.repository.CooldownRepositoryImpl
import com.picklecallback.data.repository.ExclusionRepositoryImpl
import com.picklecallback.data.repository.ScheduleRepositoryImpl
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * White-box integration tests executing real Room SQLite queries, indices, and conflict
 * strategies (`OnConflictStrategy.IGNORE`, `@Upsert`) on an in-memory [PickleDatabase].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE], application = Application::class)
class PickleDatabaseDaoWhiteBoxTest {

    private lateinit var db: PickleDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, PickleDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `CallbackLogDao SQLite UNIQUE index returns -1 on duplicate call_log_id and enforces cutoff ordering`() = runTest {
        val repo = CallbackLogRepositoryImpl(db.callbackLogDao())

        val id1 = repo.insert(
            CallbackLog(
                callLogId = 100L,
                maskedNumber = "010-****-1111",
                occurredAt = 2_000L,
                status = CallbackStatus.SENDING,
                createdAt = 1_000L,
            ),
        )
        val id2 = repo.insert(
            CallbackLog(
                callLogId = 200L,
                maskedNumber = "010-****-2222",
                occurredAt = 5_000L,
                status = CallbackStatus.SENT,
                createdAt = 3_000L,
            ),
        )
        val duplicateId = repo.insert(
            CallbackLog(
                callLogId = 100L,
                maskedNumber = "010-****-1111",
                occurredAt = 9_000L,
                status = CallbackStatus.SENT,
                createdAt = 9_000L,
            ),
        )

        assertTrue(id1 > 0L)
        assertTrue(id2 > 0L)
        assertEquals(-1L, duplicateId)
        assertTrue(repo.existsByCallLogId(100L))
        assertFalse(repo.existsByCallLogId(999L))

        repo.updateStatus(id1, CallbackStatus.FAILED, "SMS_ERROR_NO_SERVICE")

        // Cutoff at 2_000L filters out id1 (createdAt = 1_000L) in real SQLite WHERE clause
        val recentOnly = repo.observeRecentLogs(cutoffMillis = 2_000L).first()
        assertEquals(listOf(id2), recentOnly.map { it.id })

        // Cutoff at 1_000L includes both, ordered by occurred_at DESC (id2 then id1)
        val allVisible = repo.observeRecentLogs(cutoffMillis = 1_000L).first()
        assertEquals(listOf(id2, id1), allVisible.map { it.id })
        assertEquals(CallbackStatus.FAILED, allVisible.last().status)
        assertEquals("SMS_ERROR_NO_SERVICE", allVisible.last().reason)

        assertEquals(1, repo.deleteExpired(cutoffMillis = 2_000L))
        assertFalse(repo.existsByCallLogId(100L))
        assertTrue(repo.existsByCallLogId(200L))
    }

    @Test
    fun `ScheduleDao real Room Upsert preserves primary key on update and filters enabled schedules`() = runTest {
        val repo = ScheduleRepositoryImpl(db.scheduleDao())

        val createdId = repo.upsert(
            ActiveSchedule(
                label = "오전 회의",
                daysOfWeekMask = ActiveSchedule.WEEKDAYS_MASK,
                startMinute = 540,
                endMinute = 600,
                enabled = true,
            ),
        )
        assertTrue(createdId > 0L)

        // Room @Upsert returns -1L when updating an existing row; ScheduleRepositoryImpl must return createdId
        val updatedId = repo.upsert(
            ActiveSchedule(
                id = createdId,
                label = "오전 집중 근무",
                daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK,
                startMinute = 540,
                endMinute = 660,
                enabled = true,
            ),
        )
        assertEquals(createdId, updatedId)
        assertEquals("오전 집중 근무", repo.getEnabledSchedules().single().label)

        repo.setEnabled(createdId, false)
        assertTrue(repo.getEnabledSchedules().isEmpty())

        repo.delete(createdId)
        assertTrue(repo.observeSchedules().first().isEmpty())
    }

    @Test
    fun `ExcludedNumberDao and CooldownDao enforce SQLite UNIQUE and TTL expiration queries`() = runTest {
        var now = 10_000L
        val exclusionRepo = ExclusionRepositoryImpl(
            excludedNumberDao = db.excludedNumberDao(),
            timeProvider = object : TimeProvider {
                override fun nowMillis(): Long = now
                override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
                override fun currentMinuteOfDay(nowMillis: Long): Int = 0
                override fun formatTimeHHmm(epochMillis: Long): String = "00:00"
            },
        )

        val exId1 = exclusionRepo.add("01012345678", "가족")
        now = 50_000L
        val exId2 = exclusionRepo.add("01012345678", "어머니")
        assertEquals(exId1, exId2)
        val entry = exclusionRepo.observeExcludedNumbers().first().single()
        assertEquals("어머니", entry.memo)
        assertEquals(10_000L, entry.createdAt)

        val cooldownRepo = CooldownRepositoryImpl(db.cooldownDao())
        cooldownRepo.recordSent("sha256_hash_1", sentAtMillis = 1_000L, expiresAtMillis = 601_000L)
        assertTrue(cooldownRepo.isInCooldown("sha256_hash_1", nowMillis = 600_999L))
        assertFalse(cooldownRepo.isInCooldown("sha256_hash_1", nowMillis = 601_000L))
        assertEquals(1, cooldownRepo.deleteExpired(nowMillis = 601_000L))
    }
}
