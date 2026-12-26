package com.pavanmani.hearth.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Message
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.now
import com.pavanmani.hearth.reminders.NotificationPrompt
import com.pavanmani.hearth.rules.groupNotes
import com.pavanmani.hearth.rules.nextReminder
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.ChiliSoft
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.NotesStyle
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.Page
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.RoundCheck
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.inputColors
import com.pavanmani.hearth.ui.lateLabel
import com.pavanmani.hearth.ui.rememberToday
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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

    fun toggle(note: Note, done: Boolean) = if (done) app.finish(note) else app.change { app.store.save(note.copy(done = false)) }

    val summary = listOfNotNull(
        if (groups.overdue.isEmpty()) null else "${groups.overdue.size} late",
        if (groups.today.isEmpty()) null else "${groups.today.size} today",
    ).joinToString(", ").ifEmpty { "Nothing due today" }

    Page {
        PageHeader("Notes", summary) {
            OutlinedTextField(
                value = quickTitle,
                onValueChange = { quickTitle = it },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                placeholder = { Text("Jot down a note") },
                singleLine = true,
                shape = CircleShape,
                colors = inputColors(edge = Color.Transparent),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { quickAdd() }),
                trailingIcon = {
                    val inside = Modifier.padding(horizontal = 4.dp)
                    if (quickTitle.isNotBlank()) PrimaryButton("Add", ::quickAdd, inside)
                    else SecondaryButton("Reminder", { onEdit(null) }, inside, icon = R.drawable.ic_plus, color = Yolk)
                },
            )
        }

        NotificationPrompt(needed = nextReminder(notes, Instant.now(), ZoneId.systemDefault()) != null)
        if (groups.done.size == notes.size) {
            Text(
                "Nothing here yet. Jot a note above, or add a dated reminder.",
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                color = Muted,
            )
        }
        Reminders("Reminders", groups.overdue + groups.today + groups.upcoming, today, ::toggle, onEdit)
        Reminders("Later", groups.later, today, ::toggle, onEdit)
        KeptNotes(groups.undated, ::toggle, onEdit)

        if (groups.done.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                TextButton(onClick = { showDone = !showDone }) { Text("${if (showDone) "Hide" else "Show"} ${groups.done.size} done") }
            }
            if (showDone) {
                PanelSection(null, groups.done) { note -> DoneRow(note, onToggle = { toggle(note, it) }, onOpen = { onEdit(note.id) }) }
            }
        }
    }
}

/** Marks a note done, with Undo. */
fun HearthApp.finish(note: Note) = change {
    store.save(note.copy(done = true))
    message.value = Message("${note.title} done") { store.save(note.copy(done = false)) }
}

/** Dated notes with their day on the left. */
@Composable
private fun Reminders(title: String, notes: List<Note>, today: LocalDate, onToggle: (Note, Boolean) -> Unit, onEdit: (String) -> Unit) {
    if (notes.isEmpty()) return
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        SectionTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            notes.forEachIndexed { index, note ->
                val date = note.dueDate ?: return@forEachIndexed
                val late = date < today
                val sameDay = index > 0 && notes[index - 1].dueDate == date
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!sameDay) {
                            // The month matters only when it isn't this one.
                            Text(date.format(if (YearMonth.from(date) == YearMonth.from(today)) "EEE" else "MMM"), color = Muted, style = MaterialTheme.typography.bodySmall)
                            Text(date.format("d"), color = if (late) Chili else Ink, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    Panel(Modifier.weight(1f), color = if (late) ChiliSoft else Surface) {
                        Row(
                            Modifier.clickable(onClickLabel = "Edit") { onEdit(note.id) }.heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                NoteTitle(note)
                                Text(
                                    if (late) lateLabel(date, today) else dueLabel(note, today).orEmpty(),
                                    color = if (late) Chili else Muted, fontWeight = if (late) FontWeight.SemiBold else null,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            RoundCheck(false, "Mark ${note.title} done", onChange = { onToggle(note, it) })
                        }
                    }
                }
            }
        }
    }
}

/** Notes without a date, two in a row. Pinned ones come first and are a stronger yellow. */
@Composable
private fun KeptNotes(notes: List<Note>, onToggle: (Note, Boolean) -> Unit, onEdit: (String) -> Unit) {
    if (notes.isEmpty()) return
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        SectionTitle("Kept notes")
        for (pair in notes.chunked(2)) {
            Row(Modifier.padding(bottom = 10.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                for (note in pair) {
                    Panel(Modifier.weight(1f).fillMaxHeight(), color = if (note.pinned) NotesStyle.color else Yolk) {
                        Column(Modifier.fillMaxWidth().weight(1f).clickable(onClickLabel = "Edit") { onEdit(note.id) }.padding(start = 16.dp, top = 14.dp, end = 12.dp)) {
                            NoteTitle(note)
                            note.body?.let { Text(it, color = OnHeader, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis) }
                        }
                        Box(Modifier.align(Alignment.End).padding(4.dp)) {
                            RoundCheck(false, "Mark ${note.title} done", onChange = { onToggle(note, it) }, size = 26.dp)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun NoteTitle(note: Note) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(note.title, Modifier.weight(1f, fill = false), color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (note.pinned) Icon(painterResource(R.drawable.ic_pin), "Pinned", Modifier.padding(start = 6.dp).size(16.dp), tint = Ink)
    }
}

@Composable
private fun DoneRow(note: Note, onToggle: (Boolean) -> Unit, onOpen: () -> Unit) {
    Row(
        Modifier.clickable(onClickLabel = "Edit", onClick = onOpen).heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(note.title, Modifier.weight(1f), color = Muted, textDecoration = TextDecoration.LineThrough, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RoundCheck(note.done, "Mark ${note.title} done", onToggle)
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
