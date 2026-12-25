package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Note
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteGroupsTest {
    private fun note(
        title: String,
        due: String? = null,
        time: String? = null,
        done: Boolean = false,
        pinned: Boolean = false,
        created: String = "2026-12-01T00:00:00Z",
    ) = Note(
        id = title,
        title = title,
        dueDate = due?.let(LocalDate::parse),
        dueTime = time?.let(LocalTime::parse),
        done = done,
        pinned = pinned,
        createdAt = Instant.parse(created),
    )

    private fun List<Note>.titles() = map { it.title }

    @Test
    fun `sorts notes into overdue, today, next 7 days, later, undated and done`() {
        val groups = groupNotes(
            listOf(
                note("old", due = "2026-12-10"),
                note("now-any-time", due = "2026-12-12"),
                note("now-late", due = "2026-12-12", time = "18:00"),
                note("now-early", due = "2026-12-12", time = "08:00"),
                note("soon", due = "2026-12-19"),
                note("far", due = "2026-12-20"),
                note("idea"),
                note("newer idea", created = "2026-12-05T00:00:00Z"),
                note("pinned", pinned = true),
                note("finished", due = "2026-12-01", done = true),
            ),
            today = LocalDate.parse("2026-12-12"),
        )
        assertEquals(listOf("old"), groups.overdue.titles())
        assertEquals(listOf("now-early", "now-late", "now-any-time"), groups.today.titles())
        assertEquals(listOf("soon"), groups.upcoming.titles())
        assertEquals(listOf("far"), groups.later.titles())
        assertEquals(listOf("pinned", "newer idea", "idea"), groups.undated.titles())
        assertEquals(listOf("finished"), groups.done.titles())
    }
}
