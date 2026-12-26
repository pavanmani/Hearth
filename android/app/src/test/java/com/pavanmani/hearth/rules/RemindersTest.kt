package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Note
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemindersTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 12, 26)
    private fun at(hour: Int, minute: Int = 0) = day.atTime(hour, minute).atZone(zone).toInstant()
    private fun note(time: LocalTime?, date: LocalDate? = day, done: Boolean = false, changed: Instant = at(0)) =
        Note(title = "x", dueDate = date, dueTime = time, done = done, createdAt = at(0), updatedAt = changed)

    private val timed = note(LocalTime.of(18, 30))
    private val allDay = note(null)

    @Test
    fun `a date without a time reminds at nine`() {
        assertEquals(at(9), allDay.remindAt(zone))
        assertEquals(at(18, 30), timed.remindAt(zone))
    }

    @Test
    fun `finished and undated notes never remind`() {
        assertNull(note(LocalTime.NOON, done = true).remindAt(zone))
        assertNull(note(null, date = null).remindAt(zone))
    }

    @Test
    fun `each reminder is due once`() {
        val notes = listOf(timed, allDay)
        assertEquals(listOf(allDay), remindersDue(notes, at(8), at(9), zone))
        assertEquals(emptyList<Note>(), remindersDue(notes, at(9), at(10), zone))
        // After the phone was off all day, both show.
        assertEquals(notes, remindersDue(notes, at(8), at(20), zone))
    }

    @Test
    fun `a note saved after its time does not remind`() {
        val late = note(LocalTime.of(10, 0), changed = at(11))
        assertEquals(emptyList<Note>(), remindersDue(listOf(late), at(8), at(12), zone))
    }

    @Test
    fun `finds the next reminder`() {
        val notes = listOf(timed, allDay)
        assertEquals(at(9), nextReminder(notes, at(8), zone))
        assertEquals(at(18, 30), nextReminder(notes, at(9), zone))
        assertNull(nextReminder(notes, at(19), zone))
    }
}
