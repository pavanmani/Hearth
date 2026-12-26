package com.pavanmani.hearth.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.reminders.NotificationPrompt
import com.pavanmani.hearth.rules.groupNotes
import com.pavanmani.hearth.rules.nextReminder
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.RoundCheck
import com.pavanmani.hearth.ui.Turmeric
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.inputColors
import com.pavanmani.hearth.ui.rememberToday
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** @param onEdit opens the form for a note, or for a new one when the id is null. */
@Composable
fun NotesScreen(app: HearthApp, onEdit: (String?) -> Unit) {
    // Compose redraws the screen by itself when any of these values change.
    val loaded by app.store.notes.collectAsStateWithLifecycle(initialValue = null)
    val today = rememberToday()
    var quickTitle by rememberSaveable { mutableStateOf("") } // rememberSaveable survives turning the phone
    var showDone by rememberSaveable { mutableStateOf(false) }

    val notes = loaded ?: return // still reading from the database
    val groups = groupNotes(notes, today)

    fun quickAdd() {
        val title = quickTitle.trim()
        if (title.isEmpty()) return
        app.change { app.store.save(Note(title = title)) }
        quickTitle = ""
    }

    val row: @Composable (Note) -> Unit = { note ->
        NoteRow(
            note = note,
            today = today,
            onToggle = { done -> app.change { app.store.save(note.copy(done = done)) } },
            onOpen = { onEdit(note.id) },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("Notes", "Reminders and things to remember") {
            PrimaryButton("Reminder", onClick = { onEdit(null) }, icon = R.drawable.ic_plus)
        }
        OutlinedTextField(
            value = quickTitle,
            onValueChange = { quickTitle = it },
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            placeholder = { Text("Jot down a note") },
            singleLine = true,
            shape = InputShape,
            colors = inputColors(),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { quickAdd() }),
            trailingIcon = {
                if (quickTitle.isNotBlank()) TextButton(onClick = ::quickAdd) { Text("Add") }
            },
        )

        NotificationPrompt(needed = nextReminder(notes, Instant.now(), ZoneId.systemDefault()) != null)
        if (groups.done.size == notes.size) {
            Text(
                "Nothing here yet. Jot a note above, or add a dated reminder.",
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                color = Muted,
            )
        }
        PanelSection("Overdue", groups.overdue, row = row)
        PanelSection("Today", groups.today, row = row)
        PanelSection("Next 7 days", groups.upcoming, row = row)
        PanelSection("Later", groups.later, row = row)
        PanelSection("Notes", groups.undated, row = row)

        if (groups.done.isNotEmpty()) {
            TextButton(onClick = { showDone = !showDone }, Modifier.padding(start = 8.dp)) {
                Text("${if (showDone) "Hide" else "Show"} ${groups.done.size} done")
            }
            if (showDone) PanelSection(null, groups.done, row = row)
        }
    }
}

@Composable
fun NoteRow(note: Note, today: LocalDate, onToggle: (Boolean) -> Unit, onOpen: () -> Unit) {
    val due = dueLabel(note, today)
    val overdue = !note.done && note.dueDate != null && note.dueDate < today
    Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundCheck(note.done, "Mark ${note.title} done", onToggle)
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .clickable(onClickLabel = "Edit", onClick = onOpen)
                .padding(start = 6.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    note.title,
                    Modifier.weight(1f, fill = false),
                    color = if (note.done) Muted else Ink,
                    textDecoration = if (note.done) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note.pinned) {
                    Icon(painterResource(R.drawable.ic_pin), "Pinned", Modifier.padding(start = 6.dp).size(14.dp), tint = Turmeric)
                }
            }
            val detail = if (overdue) "Overdue · $due" else due ?: note.body
            if (detail != null) {
                Text(
                    detail,
                    color = if (overdue) Chili else Muted,
                    fontWeight = if (overdue) FontWeight.SemiBold else null,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Such as "Today, 18:30" or "Mon 28 Dec"; null for a note without a date. */
fun dueLabel(note: Note, today: LocalDate): String? {
    val date = note.dueDate ?: return null
    val day = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> date.format("EEE d MMM")
    }
    return if (note.dueTime == null) day else "$day, ${note.dueTime}"
}
