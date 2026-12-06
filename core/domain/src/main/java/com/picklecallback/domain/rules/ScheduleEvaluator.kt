package com.picklecallback.domain.rules

import com.picklecallback.model.ActiveSchedule
import javax.inject.Inject

/**
 * Evaluates recurring weekly [ActiveSchedule] windows, including overnight schedules that span midnight.
 */
class ScheduleEvaluator @Inject constructor() {

    /**
     * Returns the first enabled [ActiveSchedule] in [schedules] active at ([isoDayOfWeek], [minuteOfDay]),
     * or `null` if none match.
     *
     * @param schedules Configured schedules (disabled entries are ignored).
     * @param isoDayOfWeek ISO-8601 day of week (`1` = Monday .. `7` = Sunday).
     * @param minuteOfDay Minute of day in `0..1439`.
     */
    fun findActiveSchedule(
        schedules: List<ActiveSchedule>,
        isoDayOfWeek: Int,
        minuteOfDay: Int,
    ): ActiveSchedule? {
        require(isoDayOfWeek in 1..7) { "ISO day of week must be in 1..7, got $isoDayOfWeek" }
        require(minuteOfDay in 0..MAX_MINUTE_OF_DAY) {
            "Minute of day must be in 0..$MAX_MINUTE_OF_DAY, got $minuteOfDay"
        }

        val todayBit = ActiveSchedule.bitForIsoDayOfWeek(isoDayOfWeek)
        val previousDayIso = if (isoDayOfWeek == 1) 7 else isoDayOfWeek - 1
        val previousDayBit = ActiveSchedule.bitForIsoDayOfWeek(previousDayIso)

        return schedules.firstOrNull { schedule ->
            isScheduleActive(
                schedule = schedule,
                todayBit = todayBit,
                previousDayBit = previousDayBit,
                minuteOfDay = minuteOfDay,
            )
        }
    }

    /**
     * Returns `true` if at least one enabled schedule in [schedules] is active at ([isoDayOfWeek], [minuteOfDay]).
     */
    fun isActive(
        schedules: List<ActiveSchedule>,
        isoDayOfWeek: Int,
        minuteOfDay: Int,
    ): Boolean = findActiveSchedule(schedules, isoDayOfWeek, minuteOfDay) != null

    private fun isScheduleActive(
        schedule: ActiveSchedule,
        todayBit: Int,
        previousDayBit: Int,
        minuteOfDay: Int,
    ): Boolean {
        if (!schedule.enabled || schedule.daysOfWeekMask == 0) {
            return false
        }
        if (schedule.startMinute !in 0..MAX_MINUTE_OF_DAY || schedule.endMinute !in 0..MAX_MINUTE_OF_DAY) {
            return false
        }

        return when {
            schedule.startMinute < schedule.endMinute -> {
                val isTodayEnabled = (schedule.daysOfWeekMask and todayBit) != 0
                isTodayEnabled && minuteOfDay in schedule.startMinute until schedule.endMinute
            }
            schedule.endMinute < schedule.startMinute -> {
                val isEveningPartActive =
                    (schedule.daysOfWeekMask and todayBit) != 0 && minuteOfDay >= schedule.startMinute
                val isOvernightRolloverActive =
                    (schedule.daysOfWeekMask and previousDayBit) != 0 && minuteOfDay < schedule.endMinute
                isEveningPartActive || isOvernightRolloverActive
            }
            else -> false
        }
    }

    companion object {
        private const val MAX_MINUTE_OF_DAY = 1439
    }
}
