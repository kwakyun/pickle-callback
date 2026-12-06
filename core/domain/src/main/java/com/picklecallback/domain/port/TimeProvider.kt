package com.picklecallback.domain.port

/**
 * Port abstracting wall-clock time and local calendar calculations for deterministic domain testing.
 */
interface TimeProvider {
    /** Returns the current epoch timestamp in milliseconds. */
    fun nowMillis(): Long

    /**
     * Returns the ISO-8601 day of week for [nowMillis] in the system local timezone:
     * `1` = Monday, `2` = Tuesday, ..., `7` = Sunday.
     */
    fun currentDayOfWeekIso(nowMillis: Long): Int

    /**
     * Returns the minute of day (`0..1439`) for [nowMillis] in the system local timezone.
     */
    fun currentMinuteOfDay(nowMillis: Long): Int

    /**
     * Formats [epochMillis] as a 24-hour `"HH:mm"` string in the system local timezone (e.g., `"14:25"`).
     */
    fun formatTimeHHmm(epochMillis: Long): String
}
