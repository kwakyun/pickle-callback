package com.picklecallback.model

/**
 * Recurring weekly time window during which auto-reply is active when schedule mode is enabled.
 *
 * @property id Auto-generated database identifier (0L for new schedules).
 * @property label Human-readable schedule name (e.g., "수업 시간").
 * @property daysOfWeekMask 7-bit mask where bit 0 = Monday .. bit 6 = Sunday.
 * @property startMinute Start minute of day in range 0..1439 (inclusive).
 * @property endMinute End minute of day in range 0..1439. If [endMinute] < [startMinute],
 *                     the schedule spans midnight into the following day.
 * @property enabled Whether this schedule is currently active.
 */
data class ActiveSchedule(
    val id: Long = 0L,
    val label: String,
    val daysOfWeekMask: Int,
    val startMinute: Int,
    val endMinute: Int,
    val enabled: Boolean = true,
) {
    companion object {
        const val MONDAY_BIT: Int = 1 shl 0
        const val TUESDAY_BIT: Int = 1 shl 1
        const val WEDNESDAY_BIT: Int = 1 shl 2
        const val THURSDAY_BIT: Int = 1 shl 3
        const val FRIDAY_BIT: Int = 1 shl 4
        const val SATURDAY_BIT: Int = 1 shl 5
        const val SUNDAY_BIT: Int = 1 shl 6

        const val WEEKDAYS_MASK: Int =
            MONDAY_BIT or TUESDAY_BIT or WEDNESDAY_BIT or THURSDAY_BIT or FRIDAY_BIT
        const val WEEKEND_MASK: Int = SATURDAY_BIT or SUNDAY_BIT
        const val ALL_DAYS_MASK: Int = WEEKDAYS_MASK or WEEKEND_MASK

        /**
         * Returns the bitmask flag corresponding to an ISO-8601 day of week (1 = Monday .. 7 = Sunday).
         */
        fun bitForIsoDayOfWeek(isoDayOfWeek: Int): Int {
            require(isoDayOfWeek in 1..7) { "ISO day of week must be in 1..7, got $isoDayOfWeek" }
            return 1 shl (isoDayOfWeek - 1)
        }
    }
}
