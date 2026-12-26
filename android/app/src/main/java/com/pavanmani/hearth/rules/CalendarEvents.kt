package com.pavanmani.hearth.rules

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** One event from the phone's calendar. Hearth only shows it and never stores it. */
data class CalendarEvent(
    val id: Long,
    val title: String,
    val begin: Instant,
    val end: Instant,
    val firstDay: LocalDate,
    /** Null for an all-day event. */
    val startTime: LocalTime?,
    /** The same as [firstDay] unless it runs over several days. */
    val lastDay: LocalDate,
    val endTime: LocalTime?,
    val color: Int,
) {
    fun isOn(day: LocalDate) = day in firstDay..lastDay
}

/** Android keeps all-day events at midnight in UTC, whatever zone you are in. */
fun calendarEvent(id: Long, title: String, begin: Instant, end: Instant, allDay: Boolean, color: Int, zone: ZoneId): CalendarEvent {
    val from = begin.atZone(if (allDay) ZoneOffset.UTC else zone)
    val to = end.atZone(if (allDay) ZoneOffset.UTC else zone)
    // Something that ends at midnight was last seen the day before.
    val lastDay = if (to.toLocalTime() == LocalTime.MIDNIGHT) to.toLocalDate().minusDays(1) else to.toLocalDate()
    return CalendarEvent(
        id, title, begin, end,
        firstDay = from.toLocalDate(),
        startTime = if (allDay) null else from.toLocalTime(),
        lastDay = maxOf(lastDay, from.toLocalDate()),
        endTime = if (allDay) null else to.toLocalTime(),
        color = color,
    )
}

/** All-day events first, then by time. An event that began on an earlier day has no start time today. */
fun eventsOn(day: LocalDate, events: List<CalendarEvent>): List<CalendarEvent> =
    events.filter { it.isOn(day) }.sortedWith(compareBy({ if (it.firstDay < day) LocalTime.MIN else it.startTime ?: LocalTime.MIN }, { it.title }))

/** Such as "10:00 to 10:30", "All day" or "Until 14:00". */
fun eventTime(event: CalendarEvent, day: LocalDate): String {
    val starts = event.startTime.takeIf { event.firstDay == day }
    val ends = event.endTime.takeIf { event.lastDay == day }
    return when {
        starts != null && ends != null && ends != starts && ends != LocalTime.MIDNIGHT -> "$starts to $ends"
        starts != null -> "From $starts"
        ends != null && ends != LocalTime.MIDNIGHT -> "Until $ends"
        else -> "All day"
    }
}
