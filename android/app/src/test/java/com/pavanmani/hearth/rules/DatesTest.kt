package com.pavanmani.hearth.rules

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DatesTest {
    private val sunday = LocalDate.parse("2026-12-13")

    @Test
    fun `weekdays count from Sunday as 0`() {
        assertEquals(0, sunday.weekday())
        assertEquals(1, sunday.plusDays(1).weekday())
        assertEquals(6, sunday.minusDays(1).weekday())
    }

    @Test
    fun `a week runs Monday to Sunday`() {
        val monday = LocalDate.parse("2026-12-07")
        assertEquals(List(7) { monday.plusDays(it.toLong()) }, sunday.weekDates())
        assertEquals(monday, monday.weekDates().first())
    }
}
