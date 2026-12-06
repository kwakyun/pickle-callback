package com.picklecallback.data.repository

import com.picklecallback.data.local.db.dao.CallbackLogDao
import com.picklecallback.data.local.db.dao.CooldownDao
import com.picklecallback.data.local.db.dao.ExcludedNumberDao
import com.picklecallback.data.local.db.dao.ScheduleDao
import com.picklecallback.data.local.db.entity.ActiveScheduleEntity
import com.picklecallback.data.local.db.entity.CallbackLogEntity
import com.picklecallback.data.local.db.entity.CooldownEntryEntity
import com.picklecallback.data.local.db.entity.ExcludedNumberEntity
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryImplTest {

    @Test
    fun `CallbackLogRepositoryImpl enforces cutoff, conflict ignore, status update, and deletion`() = runTest {
        val dao = FakeCallbackLogDao()
        val repository = CallbackLogRepositoryImpl(dao)

        val oldLogId = repository.insert(
            CallbackLog(
                callLogId = 1L,
                maskedNumber = "010-****-1111",
                occurredAt = 1_000L,
                status = CallbackStatus.SENT,
                createdAt = 1_000L,
            ),
        )
        val recentLogId = repository.insert(
            CallbackLog(
                callLogId = 2L,
                maskedNumber = "010-****-2222",
                occurredAt = 5_000L,
                status = CallbackStatus.SENDING,
                createdAt = 5_000L,
            ),
        )
        val duplicateResult = repository.insert(
            CallbackLog(
                callLogId = 2L,
                maskedNumber = "010-****-2222",
                occurredAt = 5_100L,
                status = CallbackStatus.SENDING,
                createdAt = 5_100L,
            ),
        )

        assertTrue(oldLogId > 0L)
        assertTrue(recentLogId > 0L)
        assertEquals(-1L, duplicateResult)
        assertTrue(repository.existsByCallLogId(2L))
        assertFalse(repository.existsByCallLogId(999L))

        repository.updateStatus(recentLogId, CallbackStatus.SENT, null)

        val recent = repository.observeRecentLogs(cutoffMillis = 2_000L).first()
        assertEquals(1, recent.size)
        assertEquals(recentLogId, recent.first().id)
        assertEquals(CallbackStatus.SENT, recent.first().status)

        val deletedCount = repository.deleteExpired(cutoffMillis = 2_000L)
        assertEquals(1, deletedCount)
        assertFalse(repository.existsByCallLogId(1L))
        assertTrue(repository.existsByCallLogId(2L))
    }

    @Test
    fun `ScheduleRepositoryImpl returns existing id when Room Upsert updates and returns -1`() = runTest {
        val dao = FakeScheduleDao()
        val repository = ScheduleRepositoryImpl(dao)

        val insertedId = repository.upsert(
            ActiveSchedule(
                label = "수업 시간",
                daysOfWeekMask = ActiveSchedule.WEEKDAYS_MASK,
                startMinute = 9 * 60,
                endMinute = 12 * 60,
                enabled = true,
            ),
        )
        assertEquals(1L, insertedId)

        val updatedId = repository.upsert(
            ActiveSchedule(
                id = insertedId,
                label = "오전 수업",
                daysOfWeekMask = ActiveSchedule.WEEKDAYS_MASK,
                startMinute = 9 * 60,
                endMinute = 11 * 60,
                enabled = true,
            ),
        )
        assertEquals(insertedId, updatedId)
        assertEquals("오전 수업", repository.getEnabledSchedules().single().label)

        repository.setEnabled(insertedId, false)
        assertTrue(repository.getEnabledSchedules().isEmpty())
        assertEquals(1, repository.observeSchedules().first().size)

        repository.delete(insertedId)
        assertTrue(repository.observeSchedules().first().isEmpty())
    }

    @Test
    fun `ExclusionRepositoryImpl preserves id and createdAt when updating existing number memo`() = runTest {
        val dao = FakeExcludedNumberDao()
        var currentTime = 10_000L
        val repository = ExclusionRepositoryImpl(
            excludedNumberDao = dao,
            timeProvider = FakeTimeProvider { currentTime },
        )

        val firstId = repository.add("01012345678", "엄마")
        assertTrue(repository.isExcluded("01012345678"))

        currentTime = 20_000L
        val updatedId = repository.add("01012345678", "어머니")
        assertEquals(firstId, updatedId)

        val stored = repository.observeExcludedNumbers().first().single()
        assertEquals("어머니", stored.memo)
        assertEquals(10_000L, stored.createdAt)

        repository.delete(firstId)
        assertFalse(repository.isExcluded("01012345678"))
    }

    @Test
    fun `CooldownRepositoryImpl respects exact expiration boundary`() = runTest {
        val dao = FakeCooldownDao()
        val repository = CooldownRepositoryImpl(dao)

        repository.recordSent(
            numberHash = "hash_abc",
            sentAtMillis = 1_000L,
            expiresAtMillis = 601_000L,
        )

        assertTrue(repository.isInCooldown("hash_abc", nowMillis = 600_999L))
        assertFalse(repository.isInCooldown("hash_abc", nowMillis = 601_000L))
        assertFalse(repository.isInCooldown("hash_abc", nowMillis = 601_001L))

        assertEquals(0, repository.deleteExpired(nowMillis = 600_999L))
        assertEquals(1, repository.deleteExpired(nowMillis = 601_000L))
    }

    private class FakeTimeProvider(private val now: () -> Long) : TimeProvider {
        override fun nowMillis(): Long = now()
        override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
        override fun currentMinuteOfDay(nowMillis: Long): Int = 0
        override fun formatTimeHHmm(epochMillis: Long): String = "00:00"
    }

    private class FakeCallbackLogDao : CallbackLogDao {
        private var nextId = 1L
        private val items = MutableStateFlow<List<CallbackLogEntity>>(emptyList())

        override fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLogEntity>> =
            items.map { list ->
                list.filter { it.createdAt >= cutoffMillis }.sortedByDescending { it.occurredAt }
            }

        override suspend fun existsByCallLogId(callLogId: Long): Boolean =
            items.value.any { it.callLogId == callLogId }

        override suspend fun insert(entity: CallbackLogEntity): Long {
            if (items.value.any { it.callLogId == entity.callLogId }) return -1L
            val id = if (entity.id == 0L) nextId++ else entity.id
            items.value = items.value + entity.copy(id = id)
            return id
        }

        override suspend fun updateStatus(logId: Long, status: String, reason: String?) {
            items.value = items.value.map {
                if (it.id == logId) it.copy(status = status, reason = reason) else it
            }
        }

        override suspend fun deleteExpired(cutoffMillis: Long): Int {
            val before = items.value.size
            items.value = items.value.filterNot { it.createdAt < cutoffMillis }
            return before - items.value.size
        }
    }

    private class FakeScheduleDao : ScheduleDao {
        private var nextId = 1L
        private val items = MutableStateFlow<List<ActiveScheduleEntity>>(emptyList())

        override fun observeSchedules(): Flow<List<ActiveScheduleEntity>> =
            items.map { list -> list.sortedBy { it.id } }

        override suspend fun getEnabledSchedules(): List<ActiveScheduleEntity> =
            items.value.filter { it.enabled }.sortedBy { it.id }

        override suspend fun upsert(entity: ActiveScheduleEntity): Long {
            val exists = entity.id != 0L && items.value.any { it.id == entity.id }
            return if (exists) {
                items.value = items.value.map { if (it.id == entity.id) entity else it }
                -1L // Simulates Room @Upsert update return value
            } else {
                val id = if (entity.id == 0L) nextId++ else entity.id
                items.value = items.value + entity.copy(id = id)
                id
            }
        }

        override suspend fun setEnabled(id: Long, enabled: Boolean) {
            items.value = items.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        }

        override suspend fun delete(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
    }

    private class FakeExcludedNumberDao : ExcludedNumberDao {
        private var nextId = 1L
        private val items = MutableStateFlow<List<ExcludedNumberEntity>>(emptyList())

        override fun observeExcludedNumbers(): Flow<List<ExcludedNumberEntity>> =
            items.map { list -> list.sortedWith(compareByDescending<ExcludedNumberEntity> { it.createdAt }.thenByDescending { it.id }) }

        override suspend fun isExcluded(normalizedNumber: String): Boolean =
            items.value.any { it.normalizedNumber == normalizedNumber }

        override suspend fun findByNormalizedNumber(normalizedNumber: String): ExcludedNumberEntity? =
            items.value.firstOrNull { it.normalizedNumber == normalizedNumber }

        override suspend fun insertOrReplace(entity: ExcludedNumberEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            val filtered = items.value.filterNot { it.id == id || it.normalizedNumber == entity.normalizedNumber }
            items.value = filtered + entity.copy(id = id)
            return id
        }

        override suspend fun delete(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
    }

    private class FakeCooldownDao : CooldownDao {
        private val entries = LinkedHashMap<String, CooldownEntryEntity>()

        override suspend fun isInCooldown(hash: String, nowMillis: Long): Boolean {
            val entry = entries[hash] ?: return false
            return entry.expiresAt > nowMillis
        }

        override suspend fun upsert(entry: CooldownEntryEntity) {
            entries[entry.numberHash] = entry
        }

        override suspend fun deleteExpired(nowMillis: Long): Int {
            val expiredKeys = entries.values.filter { it.expiresAt <= nowMillis }.map { it.numberHash }
            expiredKeys.forEach { entries.remove(it) }
            return expiredKeys.size
        }
    }
}
