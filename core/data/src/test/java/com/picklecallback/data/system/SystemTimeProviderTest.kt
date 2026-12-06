package com.picklecallback.data.system

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemTimeProviderTest {

    private val seoulZone = ZoneId.of("Asia/Seoul")

    private fun providerWithFixedClock(
        zoneId: ZoneId = seoulZone,
        fixedNowMillis: Long = 1_700_000_000_000L,
    ): SystemTimeProvider =
        SystemTimeProvider(
            zoneIdProvider = { zoneId },
            clockMillisProvider = { fixedNowMillis },
        )

    @Test
    fun `nowMillis returns clock value`() {
        val fixedMillis = 1_735_689_600_000L
        val provider = providerWithFixedClock(fixedNowMillis = fixedMillis)

        assertEquals(fixedMillis, provider.nowMillis())
    }

    @Test
    fun `currentDayOfWeekIso maps Monday through Sunday to 1 through 7`() {
        val provider = providerWithFixedClock(zoneId = seoulZone)
        // 2025-01-06 is a Monday in Asia/Seoul
        val mondayStart = ZonedDateTime.of(2025, 1, 6, 9, 0, 0, 0, seoulZone)

        for (dayOffset in 0L..6L) {
            val instantMillis = mondayStart.plusDays(dayOffset).toInstant().toEpochMilli()
            assertEquals((dayOffset + 1).toInt(), provider.currentDayOfWeekIso(instantMillis))
        }
    }

    @Test
    fun `currentMinuteOfDay computes exact minute across day boundaries`() {
        val provider = providerWithFixedClock(zoneId = seoulZone)

        val midnight = ZonedDateTime.of(2025, 3, 15, 0, 0, 0, 0, seoulZone).toInstant().toEpochMilli()
        val afternoon = ZonedDateTime.of(2025, 3, 15, 14, 25, 30, 0, seoulZone).toInstant().toEpochMilli()
        val endOfDay = ZonedDateTime.of(2025, 3, 15, 23, 59, 59, 0, seoulZone).toInstant().toEpochMilli()

        assertEquals(0, provider.currentMinuteOfDay(midnight))
        assertEquals(14 * 60 + 25, provider.currentMinuteOfDay(afternoon))
        assertEquals(23 * 60 + 59, provider.currentMinuteOfDay(endOfDay))
    }

    @Test
    fun `formatTimeHHmm formats 24-hour time with leading zeros`() {
        val provider = providerWithFixedClock(zoneId = seoulZone)

        val earlyMorning = ZonedDateTime.of(2025, 3, 15, 0, 5, 0, 0, seoulZone).toInstant().toEpochMilli()
        val morning = ZonedDateTime.of(2025, 3, 15, 9, 7, 0, 0, seoulZone).toInstant().toEpochMilli()
        val afternoon = ZonedDateTime.of(2025, 3, 15, 14, 25, 0, 0, seoulZone).toInstant().toEpochMilli()
        val lateNight = ZonedDateTime.of(2025, 3, 15, 23, 59, 0, 0, seoulZone).toInstant().toEpochMilli()

        assertEquals("00:05", provider.formatTimeHHmm(earlyMorning))
        assertEquals("09:07", provider.formatTimeHHmm(morning))
        assertEquals("14:25", provider.formatTimeHHmm(afternoon))
        assertEquals("23:59", provider.formatTimeHHmm(lateNight))
    }

    @Test
    fun `timezone offset affects day of week and formatted time accurately`() {
        // 2025-01-05 16:30 UTC is 2025-01-06 01:30 Asia/Seoul (Monday)
        val utcInstant = ZonedDateTime.of(2025, 1, 5, 16, 30, 0, 0, ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli()

        val utcProvider = providerWithFixedClock(zoneId = ZoneId.of("UTC"))
        val seoulProvider = providerWithFixedClock(zoneId = seoulZone)

        assertEquals(7, utcProvider.currentDayOfWeekIso(utcInstant))
        assertEquals("16:30", utcProvider.formatTimeHHmm(utcInstant))

        assertEquals(1, seoulProvider.currentDayOfWeekIso(utcInstant))
        assertEquals("01:30", seoulProvider.formatTimeHHmm(utcInstant))
        assertEquals(90, seoulProvider.currentMinuteOfDay(utcInstant))
    }
}
