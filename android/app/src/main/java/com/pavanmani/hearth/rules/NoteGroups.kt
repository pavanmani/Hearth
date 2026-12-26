package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Note
import java.time.LocalDate
import java.time.LocalTime

// Ported from frontend/src/features/notes/group.ts. Keep the two in step.

data class NoteGroups(
    val overdue: List<Note>,
    val today: List<Note>,
    val upcoming: List<Note>,
    val later: List<Note>,
    val undated: List<Note>,
    val done: List<Note>,
)

/** Overdue, today, next 7 days, later, undated (pinned first), done. */
fun groupNotes(notes: List<Note>, today: LocalDate): NoteGroups {
    val (done, open) = notes.partition { it.done }
    // Earliest first; on the same day, notes without a time come last.
    val dated = open
        .filter { it.dueDate != null }
        .sortedWith(compareBy({ it.dueDate }, { it.dueTime ?: LocalTime.MAX }))
    val weekEnd = today.plusDays(7)

    fun dueWhen(test: (LocalDate) -> Boolean) = dated.filter { note -> note.dueDate?.let(test) == true }

    return NoteGroups(
        overdue = dueWhen { it < today },
        today = dueWhen { it == today },
        upcoming = dueWhen { it > today && it <= weekEnd },
        later = dueWhen { it > weekEnd },
        undated = open
            .filter { it.dueDate == null }
            .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.createdAt }),
        done = done.sortedByDescending { it.createdAt },
    )
}
