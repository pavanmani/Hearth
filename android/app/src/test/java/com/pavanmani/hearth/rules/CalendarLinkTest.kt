package com.pavanmani.hearth.rules

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarLinkTest {
    private val start = "https://calendar.google.com/calendar/render?action=TEMPLATE"

    @Test
    fun `an all-day event ends the next day and has no time zone`() {
        assertEquals(
            "$start&text=Pay+rent+%26+bills&dates=20261231%2F20270101",
            googleCalendarUrl("Pay rent & bills", LocalDate.parse("2026-12-31")),
        )
    }

    @Test
    fun `a timed event has a duration and time zone`() {
        assertEquals(
            "$start&text=Dentist&dates=20261214T094500%2F20261214T101500&details=Bring+card&ctz=Asia%2FKolkata",
            googleCalendarUrl(
                title = "Dentist",
                date = LocalDate.parse("2026-12-14"),
                time = LocalTime.of(9, 45),
                details = "Bring card",
                zone = ZoneId.of("Asia/Kolkata"),
            ),
        )
    }
}
