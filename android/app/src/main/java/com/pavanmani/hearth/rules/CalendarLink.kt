package com.pavanmani.hearth.rules

import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// Ported from frontend/src/features/notes/gcal.ts. Keep the two in step.

private val DAY = DateTimeFormatter.ofPattern("yyyyMMdd")
private val DAY_AND_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

/** A Google Calendar "create event" link, pre-filled. Opening it needs internet; making it does not. */
fun googleCalendarUrl(
    title: String,
    date: LocalDate,
    time: LocalTime? = null,
    details: String? = null,
    durationMinutes: Long = 30,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val dates = if (time != null) {
        val start = date.atTime(time)
        "${start.format(DAY_AND_TIME)}/${start.plusMinutes(durationMinutes).format(DAY_AND_TIME)}"
    } else {
        // An all-day event ends on the next day.
        "${date.format(DAY)}/${date.plusDays(1).format(DAY)}"
    }
    val params = buildMap {
        put("action", "TEMPLATE")
        put("text", title)
        put("dates", dates)
        if (!details.isNullOrEmpty()) put("details", details)
        if (time != null) put("ctz", zone.id)
    }
    val query = params.entries.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
    return "https://calendar.google.com/calendar/render?$query"
}
