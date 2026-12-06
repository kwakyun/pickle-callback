package com.picklecallback.ui.rules

import com.picklecallback.model.ActiveSchedule
import java.util.Locale

internal data class DayOption(
    val bit: Int,
    val shortLabel: String,
)

internal object ScheduleFormatting {

    val allDays: List<DayOption> = listOf(
        DayOption(ActiveSchedule.MONDAY_BIT, "월"),
        DayOption(ActiveSchedule.TUESDAY_BIT, "화"),
        DayOption(ActiveSchedule.WEDNESDAY_BIT, "수"),
        DayOption(ActiveSchedule.THURSDAY_BIT, "목"),
        DayOption(ActiveSchedule.FRIDAY_BIT, "금"),
        DayOption(ActiveSchedule.SATURDAY_BIT, "토"),
        DayOption(ActiveSchedule.SUNDAY_BIT, "일"),
    )

    fun formatDaysMask(mask: Int): String {
        val normalizedMask = mask and ActiveSchedule.ALL_DAYS_MASK
        return when (normalizedMask) {
            0 -> "요일 미선택"
            ActiveSchedule.ALL_DAYS_MASK -> "매일"
            ActiveSchedule.WEEKDAYS_MASK -> "평일 (월~금)"
            ActiveSchedule.WEEKEND_MASK -> "주말 (토·일)"
            else -> allDays
                .filter { (normalizedMask and it.bit) != 0 }
                .joinToString("·") { it.shortLabel }
        }
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        val hour = clamped / 60
        val minute = clamped % 60
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    fun formatTimeRange(startMinute: Int, endMinute: Int): String {
        val start = formatMinuteOfDay(startMinute)
        val end = formatMinuteOfDay(endMinute)
        return if (endMinute < startMinute) {
            "$start ~ 익일 $end"
        } else {
            "$start ~ $end"
        }
    }
}
