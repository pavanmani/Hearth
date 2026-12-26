package com.pavanmani.hearth.notes

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.now
import com.pavanmani.hearth.rules.ALL_DAY_REMINDER_TIME
import com.pavanmani.hearth.rules.googleCalendarUrl
import com.pavanmani.hearth.ui.ChipRow
import com.pavanmani.hearth.ui.ChoiceChip
import com.pavanmani.hearth.ui.DateDialog
import com.pavanmani.hearth.ui.DayStrip
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.FormPage
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.TimeDialog
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.inputColors
import com.pavanmani.hearth.ui.rememberToday
import java.time.LocalDate
import java.time.LocalTime

/** Adds a reminder when [noteId] is null, otherwise edits that note. */
@Composable
fun NoteForm(app: HearthApp, noteId: String?, onDone: () -> Unit) {
    val notes by app.store.notes.collectAsStateWithLifecycle(initialValue = null)
    if (noteId == null) {
        NoteFields(app, null, onDone)
        return
    }
    val note = (notes ?: return).find { it.id == noteId }
    if (note == null) PageHeader("Note not found", onBack = onDone) else NoteFields(app, note, onDone)
}

@Composable
private fun NoteFields(app: HearthApp, existing: Note?, onDone: () -> Unit) {
    // What is typed stays here until you press Save.
    var title by rememberSaveable { mutableStateOf(existing?.title ?: "") }
    var body by rememberSaveable { mutableStateOf(existing?.body ?: "") }
    var date by rememberSaveable { mutableStateOf(if (existing == null) LocalDate.now() else existing.dueDate) }
    var time by rememberSaveable { mutableStateOf(existing?.dueTime) }
    var pinned by rememberSaveable { mutableStateOf(existing?.pinned ?: false) }

    fun save() {
        val note = (existing ?: Note(title = "")).copy(
            title = title.trim(),
            body = body.trim().ifEmpty { null },
            dueDate = date,
            dueTime = if (date == null) null else time,
            pinned = pinned,
        )
        app.change { app.store.save(note) }
        onDone()
    }

    val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    val nextDays = List(7) { rememberToday().plusDays(it.toLong()) }

    FormPage(
        if (existing == null) "New reminder" else "Edit note", onClose = onDone,
        buttons = {
            FormButtons(
                saveLabel = if (existing != null) "Save changes" else if (date == null) "Save note" else "Save reminder",
                canSave = title.isNotBlank(),
                onSave = ::save,
                deleteQuestion = existing?.let { "Delete \"${it.title}\"?" },
                onDelete = {
                    if (existing != null) app.change { app.store.delete(existing) }
                    onDone()
                },
            )
        },
        header = {
            Text("What for", Modifier.padding(top = 16.dp, bottom = 6.dp), color = OnHeader)
            OutlinedTextField(
                title, { title = it }, Modifier.fillMaxWidth().semantics { contentDescription = "What for" },
                placeholder = { Text("e.g. Renew gym membership") },
                singleLine = true, shape = CircleShape, colors = inputColors(edge = Color.Transparent), keyboardOptions = sentences,
            )
        },
    ) {
        Column {
            SectionTitle("Day") { TextButton({ pickingDate = true }) { Text("Other date") } }
            DayStrip(nextDays, date, onChoose = { date = it })
            val chosen = date
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                if (chosen != null && chosen !in nextDays) ChoiceChip(chosen.format("EEE d MMM yyyy"), selected = true, onClick = { pickingDate = true })
                ChoiceChip("No date, just a note", selected = chosen == null, onClick = { date = null })
            }
        }
        if (date != null) {
            Column {
                SectionTitle("Time") { TextButton({ pickingTime = true }) { Text("Other time") } }
                ChipRow {
                    ChoiceChip("Any time", time == null, onClick = { time = null })
                    for (choice in (usualTimes + listOfNotNull(time)).distinct().sorted()) {
                        ChoiceChip(choice.toString(), choice == time, onClick = { time = choice })
                    }
                }
                if (time == null) {
                    Text("Without a time, it reminds you at $ALL_DAY_REMINDER_TIME.", Modifier.padding(top = 6.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Field("Details") {
            OutlinedTextField(
                body, { body = it }, Modifier.fillMaxWidth(), placeholder = { Text("Optional") },
                minLines = 3, shape = InputShape, colors = inputColors(), keyboardOptions = sentences,
            )
        }
        Field("Pin to the top of Notes") {
            Segmented(listOf(false to "Not pinned", true to "Pinned"), pinned, onSelect = { pinned = it })
        }
        date?.let { day -> if (title.isNotBlank()) CalendarButton(app, title.trim(), body.trim(), day, time) }
    }
    if (pickingDate) DateDialog(date, { date = it }, onClose = { pickingDate = false })
    if (pickingTime) TimeDialog(time, { time = it }, onClose = { pickingTime = false })
}

private val usualTimes = listOf(LocalTime.of(8, 0), LocalTime.of(10, 0), LocalTime.of(18, 30), LocalTime.of(21, 0))

/** Hands a filled-in event to Google Calendar or the browser. Hearth itself never goes online. */
@Composable
private fun CalendarButton(app: HearthApp, title: String, details: String, date: LocalDate, time: LocalTime?) {
    val context = LocalContext.current
    SecondaryButton(
        "Add to Google Calendar",
        {
            val link = googleCalendarUrl(title, date, time, details)
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
            } catch (_: ActivityNotFoundException) {
                app.error.value = "No app on this phone can open Google Calendar."
            }
        },
        Modifier.fillMaxWidth(), icon = R.drawable.ic_calendar_plus, color = Surface,
    )
}
