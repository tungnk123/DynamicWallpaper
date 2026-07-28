package com.tungnk123.dynamicwallpaper.time

import java.util.Calendar

/**
 * The four parts of the day the wallpaper adapts to. Boundaries are hour-of-day
 * ranges on a 24h clock. Kept pure so the mapping can be unit-tested without a device.
 *
 * MORNING   05:00 – 10:59
 * NOON      11:00 – 13:59
 * AFTERNOON 14:00 – 17:59
 * EVENING   18:00 – 04:59 (wraps past midnight)
 */
enum class TimeOfDay(val startHour: Int) {
    MORNING(5),
    NOON(11),
    AFTERNOON(14),
    EVENING(18);

    companion object {
        /** Ordered by start hour so boundary math can walk them. */
        private val ordered = listOf(MORNING, NOON, AFTERNOON, EVENING)

        /** Which bucket the given hour-of-day (0..23) falls into. */
        fun fromHour(hour: Int): TimeOfDay = when (hour) {
            in 5..10 -> MORNING
            in 11..13 -> NOON
            in 14..17 -> AFTERNOON
            else -> EVENING // 18..23 and 0..4
        }

        /** Current bucket for the supplied clock time (defaults to now). */
        fun now(timeMillis: Long = System.currentTimeMillis()): TimeOfDay {
            val cal = Calendar.getInstance().apply { timeInMillis = timeMillis }
            return fromHour(cal.get(Calendar.HOUR_OF_DAY))
        }

        /**
         * Milliseconds from [timeMillis] until the next bucket boundary. Used to
         * schedule a single wake-up instead of polling. Always > 0.
         */
        fun millisUntilNextBoundary(timeMillis: Long = System.currentTimeMillis()): Long {
            val cal = Calendar.getInstance().apply { timeInMillis = timeMillis }
            val hour = cal.get(Calendar.HOUR_OF_DAY)

            // Next start hour strictly after the current hour, wrapping to tomorrow's MORNING.
            val nextStart = ordered.map { it.startHour }.firstOrNull { it > hour }
            val target = Calendar.getInstance().apply {
                timeInMillis = timeMillis
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (nextStart != null) {
                    set(Calendar.HOUR_OF_DAY, nextStart)
                } else {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, MORNING.startHour)
                }
            }
            return (target.timeInMillis - timeMillis).coerceAtLeast(1L)
        }
    }
}
