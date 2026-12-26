package com.pavanmani.hearth.rules

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarEventsTest {
    private val india = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.parse("2026-12-26")

    private fun event(title: String, begin: String, end: String, allDay: Boolean = false) =
        calendarEvent(1, title, Instant.parse(begin), Instant.parse(end), allDay, 0, india)

    @Test
    fun `an all-day event stays on its own day in every zone`() {
        val holiday = event("Holiday", "2026-12-26T00:00:00Z", "2026-12-27T00:00:00Z", allDay = true)
        assertEquals(today to today, holiday.firstDay to holiday.lastDay)
        assertEquals("All day", eventTime(holiday, today))
    }

    @Test
    fun `times are in your own zone`() {
        val call = event("Call", "2026-12-26T04:30:00Z", "2026-12-26T05:00:00Z")
        assertEquals("10:00 to 10:30", eventTime(call, today))
    }

    @Test
    fun `an event over two days says when it starts and ends`() {
        val train = event("Train", "2026-12-26T16:30:00Z", "2026-12-27T01:30:00Z") // 22:00 to 07:00
        assertEquals("From 22:00", eventTime(train, today))
        assertEquals("Until 07:00", eventTime(train, today.plusDays(1)))
    }

    @Test
    fun `an event that ends at midnight isn't on the next day`() {
        val party = event("Party", "2026-12-26T14:30:00Z", "2026-12-26T18:30:00Z") // 20:00 to 00:00
        assertEquals(today, party.lastDay)
        assertEquals("From 20:00", eventTime(party, today))
    }

    @Test
    fun `today's events are apart from the ones coming up`() {
        val now = event("Now", "2026-12-26T04:30:00Z", "2026-12-26T05:00:00Z")
        val early = event("Early", "2026-12-26T01:30:00Z", "2026-12-26T02:00:00Z")
        val soon = event("Soon", "2026-12-28T04:30:00Z", "2026-12-28T05:00:00Z")
        val events = listOf(now, soon, early)
        assertEquals(listOf("Early", "Now"), eventsOn(today, events).map { it.title })
        val list = todayList(emptyList(), emptyList(), today, events)
        assertEquals(listOf("Soon"), list.comingUp.map { it.name })
        assertEquals(0, list.needsYou.size)
    }
}
