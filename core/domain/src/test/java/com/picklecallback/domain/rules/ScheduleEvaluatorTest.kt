package com.picklecallback.domain.rules

import com.picklecallback.model.ActiveSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ScheduleEvaluatorTest {

    private lateinit var evaluator: ScheduleEvaluator

    @Before
    fun setUp() {
        evaluator = ScheduleEvaluator()
    }

    @Test
    fun `empty or disabled schedules are inactive`() {
        assertFalse(evaluator.isActive(emptyList(), isoDayOfWeek = 1, minuteOfDay = 600))
        assertNull(evaluator.findActiveSchedule(emptyList(), isoDayOfWeek = 1, minuteOfDay = 600))

        val disabled = ActiveSchedule(
            id = 1L,
            label = "수업 시간",
            daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK,
            startMinute = 0,
            endMinute = 1439,
            enabled = false,
        )
        assertFalse(evaluator.isActive(listOf(disabled), isoDayOfWeek = 1, minuteOfDay = 600))
    }

    @Test
    fun `same-day schedule uses half-open interval start inclusive end exclusive`() {
        val schedule = ActiveSchedule(
            id = 1L,
            label = "오전 수업",
            daysOfWeekMask = ActiveSchedule.MONDAY_BIT or ActiveSchedule.WEDNESDAY_BIT,
            startMinute = 9 * 60,
            endMinute = 12 * 60,
            enabled = true,
        )

        assertFalse(evaluator.isActive(listOf(schedule), isoDayOfWeek = 1, minuteOfDay = 8 * 60 + 59))
        assertTrue(evaluator.isActive(listOf(schedule), isoDayOfWeek = 1, minuteOfDay = 9 * 60))
        assertTrue(evaluator.isActive(listOf(schedule), isoDayOfWeek = 1, minuteOfDay = 11 * 60 + 59))
        assertFalse(evaluator.isActive(listOf(schedule), isoDayOfWeek = 1, minuteOfDay = 12 * 60))

        // Tuesday is not enabled
        assertFalse(evaluator.isActive(listOf(schedule), isoDayOfWeek = 2, minuteOfDay = 10 * 60))
        // Wednesday is enabled
        assertEquals(schedule, evaluator.findActiveSchedule(listOf(schedule), isoDayOfWeek = 3, minuteOfDay = 10 * 60))
    }

    @Test
    fun `overnight schedule spanning midnight checks previous day bit after midnight`() {
        // Friday 22:00 ~ Saturday 02:00
        val overnight = ActiveSchedule(
            id = 2L,
            label = "야간 집중",
            daysOfWeekMask = ActiveSchedule.FRIDAY_BIT,
            startMinute = 22 * 60,
            endMinute = 2 * 60,
            enabled = true,
        )

        // Friday evening
        assertFalse(evaluator.isActive(listOf(overnight), isoDayOfWeek = 5, minuteOfDay = 21 * 60 + 59))
        assertTrue(evaluator.isActive(listOf(overnight), isoDayOfWeek = 5, minuteOfDay = 22 * 60))
        assertTrue(evaluator.isActive(listOf(overnight), isoDayOfWeek = 5, minuteOfDay = 23 * 60 + 59))

        // Saturday early morning (rollover from Friday)
        assertTrue(evaluator.isActive(listOf(overnight), isoDayOfWeek = 6, minuteOfDay = 0))
        assertTrue(evaluator.isActive(listOf(overnight), isoDayOfWeek = 6, minuteOfDay = 1 * 60 + 59))
        assertFalse(evaluator.isActive(listOf(overnight), isoDayOfWeek = 6, minuteOfDay = 2 * 60))

        // Saturday evening is NOT enabled
        assertFalse(evaluator.isActive(listOf(overnight), isoDayOfWeek = 6, minuteOfDay = 22 * 60 + 30))

        // Friday early morning is NOT active because Thursday bit is not set
        assertFalse(evaluator.isActive(listOf(overnight), isoDayOfWeek = 5, minuteOfDay = 1 * 60))
    }

    @Test
    fun `overnight schedule wraps correctly from Sunday to Monday`() {
        // Sunday 22:00 ~ Monday 02:00
        val sundayNight = ActiveSchedule(
            id = 3L,
            label = "일요일 야간",
            daysOfWeekMask = ActiveSchedule.SUNDAY_BIT,
            startMinute = 22 * 60,
            endMinute = 2 * 60,
            enabled = true,
        )

        assertTrue(evaluator.isActive(listOf(sundayNight), isoDayOfWeek = 7, minuteOfDay = 22 * 60))
        assertTrue(evaluator.isActive(listOf(sundayNight), isoDayOfWeek = 1, minuteOfDay = 0))
        assertTrue(evaluator.isActive(listOf(sundayNight), isoDayOfWeek = 1, minuteOfDay = 1 * 60 + 59))
        assertFalse(evaluator.isActive(listOf(sundayNight), isoDayOfWeek = 1, minuteOfDay = 2 * 60))
        assertFalse(evaluator.isActive(listOf(sundayNight), isoDayOfWeek = 1, minuteOfDay = 23 * 60))
    }

    @Test
    fun `schedule ending at midnight 23_00 to 00_00 does not bleed into next day`() {
        val lateEvening = ActiveSchedule(
            id = 4L,
            label = "심야",
            daysOfWeekMask = ActiveSchedule.WEDNESDAY_BIT,
            startMinute = 23 * 60,
            endMinute = 0,
            enabled = true,
        )

        assertFalse(evaluator.isActive(listOf(lateEvening), isoDayOfWeek = 3, minuteOfDay = 22 * 60 + 59))
        assertTrue(evaluator.isActive(listOf(lateEvening), isoDayOfWeek = 3, minuteOfDay = 23 * 60))
        assertTrue(evaluator.isActive(listOf(lateEvening), isoDayOfWeek = 3, minuteOfDay = 23 * 60 + 59))
        assertFalse(evaluator.isActive(listOf(lateEvening), isoDayOfWeek = 4, minuteOfDay = 0))
    }

    @Test
    fun `equal start and end minute or empty day mask is inactive`() {
        val zeroDuration = ActiveSchedule(
            id = 5L,
            label = "빈 시간대",
            daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK,
            startMinute = 9 * 60,
            endMinute = 9 * 60,
            enabled = true,
        )
        val noDays = ActiveSchedule(
            id = 6L,
            label = "요일 없음",
            daysOfWeekMask = 0,
            startMinute = 9 * 60,
            endMinute = 18 * 60,
            enabled = true,
        )

        assertFalse(evaluator.isActive(listOf(zeroDuration, noDays), isoDayOfWeek = 1, minuteOfDay = 9 * 60))
    }

    @Test
    fun `findActiveSchedule returns first matching enabled schedule`() {
        val disabled = ActiveSchedule(1L, "비활성", ActiveSchedule.MONDAY_BIT, 9 * 60, 11 * 60, enabled = false)
        val nonMatching = ActiveSchedule(2L, "오후", ActiveSchedule.MONDAY_BIT, 14 * 60, 16 * 60, enabled = true)
        val matching = ActiveSchedule(3L, "오전 회의", ActiveSchedule.MONDAY_BIT, 9 * 60, 11 * 60, enabled = true)

        val result = evaluator.findActiveSchedule(
            schedules = listOf(disabled, nonMatching, matching),
            isoDayOfWeek = 1,
            minuteOfDay = 10 * 60,
        )
        assertEquals(matching, result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `invalid isoDayOfWeek throws IllegalArgumentException`() {
        evaluator.isActive(emptyList(), isoDayOfWeek = 0, minuteOfDay = 600)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `invalid minuteOfDay throws IllegalArgumentException`() {
        evaluator.isActive(emptyList(), isoDayOfWeek = 1, minuteOfDay = 1440)
    }
}
