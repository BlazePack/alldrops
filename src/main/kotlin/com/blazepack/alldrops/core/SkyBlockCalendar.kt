package com.blazepack.alldrops.core

/**
 * SkyBlock's in-game calendar. One SkyBlock year is 124 real hours, split into 12 months of
 * 31 days (20 real minutes each). Epoch and lengths match Hypixel's (and SkyHanni's SkyBlockTime).
 */
data class SkyBlockDate(val year: Int, val month: Int, val day: Int) {
    val monthName: String get() = SkyBlockCalendar.MONTHS[month - 1]
    override fun toString(): String = "$monthName $day, Year $year"
}

object SkyBlockCalendar {
    const val EPOCH_MILLIS = 1_559_829_300_000L
    const val YEAR_MILLIS = 124L * 60 * 60 * 1000
    const val MONTH_MILLIS = YEAR_MILLIS / 12
    const val DAY_MILLIS = MONTH_MILLIS / 31

    val MONTHS = listOf(
        "Early Spring", "Spring", "Late Spring", "Early Summer", "Summer", "Late Summer",
        "Early Autumn", "Autumn", "Late Autumn", "Early Winter", "Winter", "Late Winter",
    )

    fun at(realMillis: Long): SkyBlockDate {
        val t = (realMillis - EPOCH_MILLIS).coerceAtLeast(0)
        val year = (t / YEAR_MILLIS).toInt()
        val inYear = t % YEAR_MILLIS
        val month = (inYear / MONTH_MILLIS).toInt() + 1
        val day = ((inYear % MONTH_MILLIS) / DAY_MILLIS).toInt() + 1
        return SkyBlockDate(year, month, day)
    }

    /** Real time at which [date] begins. */
    fun start(date: SkyBlockDate): Long =
        EPOCH_MILLIS + date.year * YEAR_MILLIS + (date.month - 1) * MONTH_MILLIS + (date.day - 1) * DAY_MILLIS

    /**
     * Next real-time start of a window (inclusive day range in a month, or every month when
     * [month] is null) at or after [now]; returns the window's [start, end) if [now] is inside it.
     */
    fun nextWindow(now: Long, month: Int?, fromDay: Int, toDay: Int): LongRange {
        val today = at(now)
        val months = if (month == null) (1..12).toList() else listOf(month)
        for (yearOffset in 0..1) {
            for (m in months) {
                val y = today.year + yearOffset
                val s = start(SkyBlockDate(y, m, fromDay))
                val e = start(SkyBlockDate(y, m, toDay)) + DAY_MILLIS
                if (e > now) return s until e
            }
        }
        return LongRange.EMPTY
    }
}
