package com.picklecallback.data.system

import com.picklecallback.domain.port.TimeProvider
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemTimeProvider internal constructor(
    private val zoneIdProvider: () -> ZoneId,
    private val clockMillisProvider: () -> Long,
) : TimeProvider {

    @Inject
    constructor() : this(
        zoneIdProvider = { ZoneId.systemDefault() },
        clockMillisProvider = { System.currentTimeMillis() },
    )

    override fun nowMillis(): Long = clockMillisProvider()

    override fun currentDayOfWeekIso(nowMillis: Long): Int =
        Instant.ofEpochMilli(nowMillis)
            .atZone(zoneIdProvider())
            .dayOfWeek
            .value

    override fun currentMinuteOfDay(nowMillis: Long): Int {
        val zoned = Instant.ofEpochMilli(nowMillis).atZone(zoneIdProvider())
        return zoned.hour * MINUTES_PER_HOUR + zoned.minute
    }

    override fun formatTimeHHmm(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis)
            .atZone(zoneIdProvider())
            .format(TIME_FORMATTER)

    private companion object {
        const val MINUTES_PER_HOUR = 60
        val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    }
}
