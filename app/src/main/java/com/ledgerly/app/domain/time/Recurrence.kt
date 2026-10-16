package com.ledgerly.app.domain.time

import com.ledgerly.app.data.db.Frequency
import java.time.LocalDate

/**
 * Next occurrence for a recurring rule. Monthly and yearly rules stay anchored to the start
 * date's day-of-month, clamped to short months (31 Jan → 28/29 Feb → 31 Mar), so a rule never
 * drifts earlier after a short month.
 */
object Recurrence {

    fun next(startEpochDay: Long, currentEpochDay: Long, frequency: Frequency): Long {
        val start = LocalDate.ofEpochDay(startEpochDay)
        val current = LocalDate.ofEpochDay(currentEpochDay)
        return when (frequency) {
            Frequency.DAILY -> current.plusDays(1)
            Frequency.WEEKLY -> current.plusWeeks(1)
            Frequency.MONTHLY -> {
                val m = java.time.YearMonth.from(current).plusMonths(1)
                m.atDay(minOf(start.dayOfMonth, m.lengthOfMonth()))
            }
            Frequency.YEARLY -> {
                val m = java.time.YearMonth.of(current.year + 1, start.monthValue)
                m.atDay(minOf(start.dayOfMonth, m.lengthOfMonth()))
            }
        }.toEpochDay()
    }

    /** The next [count] dates starting with [fromEpochDay], for an "Upcoming" preview. */
    fun upcoming(startEpochDay: Long, fromEpochDay: Long, frequency: Frequency, count: Int): List<Long> {
        val out = mutableListOf(fromEpochDay)
        while (out.size < count) out += next(startEpochDay, out.last(), frequency)
        return out
    }
}
