package com.picklecallback.data.local.db.mapper

import com.picklecallback.data.local.db.entity.ActiveScheduleEntity
import com.picklecallback.data.local.db.entity.CallbackLogEntity
import com.picklecallback.data.local.db.entity.ExcludedNumberEntity
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.ExcludedNumber
import com.picklecallback.model.SkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntityMappersTest {

    @Test
    fun `CallbackLog round-trips through CallbackLogEntity for every CallbackStatus`() {
        CallbackStatus.entries.forEachIndexed { index, status ->
            val domain = CallbackLog(
                id = index.toLong() + 1L,
                callLogId = 100L + index,
                maskedNumber = "010-****-5678",
                occurredAt = 1_700_000_000_000L + index * 1000L,
                status = status,
                reason = if (status == CallbackStatus.SKIPPED) SkipReason.COOLDOWN.name else null,
                createdAt = 1_700_000_001_000L + index * 1000L,
            )

            val entity = domain.toEntity()
            assertEquals(status.name, entity.status)
            assertEquals(domain, entity.toDomain())
        }
    }

    @Test
    fun `CallbackLogEntity with unknown status safely falls back to FAILED`() {
        val entity = CallbackLogEntity(
            id = 42L,
            callLogId = 999L,
            maskedNumber = "010-****-1234",
            occurredAt = 1_700_000_000_000L,
            status = "UNKNOWN_FUTURE_STATUS",
            reason = null,
            createdAt = 1_700_000_000_500L,
        )

        val mapped = entity.toDomain()
        assertEquals(CallbackStatus.FAILED, mapped.status)
        assertNull(mapped.reason)
        assertEquals("010-****-1234", mapped.maskedNumber)
    }

    @Test
    fun `ActiveSchedule round-trips through ActiveScheduleEntity including overnight window`() {
        val domain = ActiveSchedule(
            id = 7L,
            label = "야간 수업",
            daysOfWeekMask = ActiveSchedule.WEEKDAYS_MASK,
            startMinute = 22 * 60,
            endMinute = 2 * 60,
            enabled = false,
        )

        val entity: ActiveScheduleEntity = domain.toEntity()
        assertEquals(domain, entity.toDomain())
    }

    @Test
    fun `ExcludedNumber round-trips through ExcludedNumberEntity`() {
        val domain = ExcludedNumber(
            id = 3L,
            normalizedNumber = "01012345678",
            memo = "가족",
            createdAt = 1_700_123_456_789L,
        )

        val entity: ExcludedNumberEntity = domain.toEntity()
        assertEquals(domain, entity.toDomain())
    }
}
