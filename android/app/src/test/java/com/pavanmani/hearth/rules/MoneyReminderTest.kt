package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Recurring
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyReminderTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 7, 13)
    private val time = LocalTime.of(21, 30)

    private fun at(date: LocalDate, clock: String): Instant = date.atTime(LocalTime.parse(clock)).atZone(zone).toInstant()

    @Test
    fun `goes off once a night`() {
        assertFalse(isMoneyReminderDue(time, since = at(today, "12:00"), now = at(today, "21:29"), zone))
        assertTrue(isMoneyReminderDue(time, since = at(today, "12:00"), now = at(today, "21:30"), zone))
        assertFalse(isMoneyReminderDue(time, since = at(today, "21:30"), now = at(today, "21:31"), zone))
    }

    @Test
    fun `is shown late the same evening, but not the next day`() {
        assertTrue(isMoneyReminderDue(time, since = at(today, "12:00"), now = at(today, "23:00"), zone))
        assertFalse(isMoneyReminderDue(time, since = at(today, "12:00"), now = at(today.plusDays(1), "08:00"), zone))
    }

    @Test
    fun `the next one is tonight or tomorrow night`() {
        assertEquals(at(today, "21:30"), nextMoneyReminder(time, at(today, "12:00"), zone))
        assertEquals(at(today.plusDays(1), "21:30"), nextMoneyReminder(time, at(today, "21:30"), zone))
    }

    @Test
    fun `says what the day looked like`() {
        assertEquals("Nothing logged today. Anything to add?", moneyReminderText(emptyList(), emptyList(), today))

        val lunch = Entry(date = today, type = EntryType.EXPENSE, amountPaise = 124_000, accountId = "bank")
        val rent = Recurring(name = "Rent", accountId = "bank", firstDue = today.plusDays(1), amountPaise = 2_000_000)
        val netflix = Recurring(name = "Netflix", accountId = "bank", firstDue = today.minusDays(1), amountPaise = 64_900)
        val entries = listOf(lunch)
        val bills = occurrences(listOf(rent, netflix), entries, today.plusDays(1), today) { it.firstDue }
        assertEquals("Today: ₹1,240 in 1 entry · 1 bill overdue · Rent due tomorrow", moneyReminderText(entries, bills, today))
    }
}
