package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Note
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** When a reminder with a date but no time goes off. */
val ALL_DAY_REMINDER_TIME: LocalTime = LocalTime.of(9, 0)

/** The moment this note should notify, or null when it has no date or is done. */
fun Note.remindAt(zone: ZoneId): Instant? {
    if (done || dueDate == null) return null
    return dueDate.atTime(dueTime ?: ALL_DAY_REMINDER_TIME).atZone(zone).toInstant()
}

/**
 * Reminders that came due after [since], up to and including [now].
 * A note last changed after its moment is left out: you were looking at it, so you already know.
 */
fun remindersDue(notes: List<Note>, since: Instant, now: Instant, zone: ZoneId): List<Note> = notes.filter { note ->
    val time = note.remindAt(zone)
    time != null && time > since && time <= now && note.updatedAt <= time
}

/** The next moment any reminder is due after [now], or null when there is none. */
fun nextReminder(notes: List<Note>, now: Instant, zone: ZoneId): Instant? =
    notes.mapNotNull { it.remindAt(zone) }.filter { it > now }.minOrNull()
