package com.tungnk123.dynamicwallpaper.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TimeOfDayTest {

    @Test
    fun fromHour_mapsEachBucketBoundary() {
        assertEquals(TimeOfDay.EVENING, TimeOfDay.fromHour(4))
        assertEquals(TimeOfDay.MORNING, TimeOfDay.fromHour(5))
        assertEquals(TimeOfDay.MORNING, TimeOfDay.fromHour(10))
        assertEquals(TimeOfDay.NOON, TimeOfDay.fromHour(11))
        assertEquals(TimeOfDay.NOON, TimeOfDay.fromHour(13))
        assertEquals(TimeOfDay.AFTERNOON, TimeOfDay.fromHour(14))
        assertEquals(TimeOfDay.AFTERNOON, TimeOfDay.fromHour(17))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.fromHour(18))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.fromHour(23))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.fromHour(0))
    }

    @Test
    fun now_readsBucketFromClock() {
        assertEquals(TimeOfDay.MORNING, TimeOfDay.now(millisAt(8, 30)))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.now(millisAt(20, 0)))
    }

    @Test
    fun millisUntilNextBoundary_pointsAtNextStartWithinDay() {
        // 08:00 -> next boundary is NOON at 11:00 == 3 hours.
        assertEquals(3 * HOUR, TimeOfDay.millisUntilNextBoundary(millisAt(8, 0)))
        // 15:00 -> next boundary EVENING at 18:00 == 3 hours.
        assertEquals(3 * HOUR, TimeOfDay.millisUntilNextBoundary(millisAt(15, 0)))
    }

    @Test
    fun millisUntilNextBoundary_wrapsPastMidnightToMorning() {
        // 22:00 -> next boundary is tomorrow MORNING at 05:00 == 7 hours.
        assertEquals(7 * HOUR, TimeOfDay.millisUntilNextBoundary(millisAt(22, 0)))
        // 02:00 -> MORNING at 05:00 same day == 3 hours.
        assertEquals(3 * HOUR, TimeOfDay.millisUntilNextBoundary(millisAt(2, 0)))
    }

    @Test
    fun millisUntilNextBoundary_isAlwaysPositive() {
        assertTrue(TimeOfDay.millisUntilNextBoundary(millisAt(5, 0)) > 0)
        assertTrue(TimeOfDay.millisUntilNextBoundary(millisAt(11, 0)) > 0)
    }

    private fun millisAt(hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.JULY)
            set(Calendar.DAY_OF_MONTH, 28)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private companion object {
        const val HOUR = 60L * 60L * 1000L
    }
}
