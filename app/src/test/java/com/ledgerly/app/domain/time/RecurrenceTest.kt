package com.ledgerly.app.domain.time

import com.ledgerly.app.data.db.Frequency
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day).toEpochDay()

    @Test
    fun `monthly stays anchored to the start day through short months`() {
        val start = d(2026, 1, 31)
        val feb = Recurrence.next(start, start, Frequency.MONTHLY)
        assertEquals(d(2026, 2, 28), feb)
        assertEquals(d(2026, 3, 31), Recurrence.next(start, feb, Frequency.MONTHLY))
    }

    @Test
    fun `daily weekly and yearly`() {
        val start = d(2028, 2, 29)
        assertEquals(d(2028, 3, 1), Recurrence.next(start, start, Frequency.DAILY))
        assertEquals(d(2028, 3, 7), Recurrence.next(start, start, Frequency.WEEKLY))
        assertEquals(d(2029, 2, 28), Recurrence.next(start, start, Frequency.YEARLY))
    }

    @Test
    fun `upcoming lists the next dates`() {
        val start = d(2026, 10, 5)
        assertEquals(listOf(d(2026, 10, 5), d(2026, 11, 5), d(2026, 12, 5)), Recurrence.upcoming(start, start, Frequency.MONTHLY, 3))
    }
}
