package com.pavanmani.hearth.notes

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.rules.ALL_DAY_REMINDER_TIME
import com.pavanmani.hearth.rules.googleCalendarUrl
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.TimeInput
import com.pavanmani.hearth.ui.inputColors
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(if (existing == null) "New reminder" else "Edit note", onBack = onDone)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            Field("Title") {
                OutlinedTextField(
                    title, { title = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("e.g. Renew gym membership") },
                    singleLine = true, shape = InputShape, colors = inputColors(), keyboardOptions = sentences,
                )
            }
            Field("Details") {
                OutlinedTextField(
                    body, { body = it }, Modifier.fillMaxWidth(),
                    minLines = 4, shape = InputShape, colors = inputColors(), keyboardOptions = sentences,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("Date", Modifier.weight(1f), hint = "Clear it for a plain note.") {
                    DateInput(date, onChange = { date = it }, onClear = { date = null })
                }
                Field("Time", Modifier.weight(1f), hint = "Without a time, it reminds you at $ALL_DAY_REMINDER_TIME.") {
                    TimeInput(time, enabled = date != null, onChange = { time = it }, onClear = { time = null })
                }
            }
            Field("Pin to the top of Notes") {
                Segmented(listOf(false to "Not pinned", true to "Pinned"), pinned, onSelect = { pinned = it })
            }
            date?.let { day -> if (title.isNotBlank()) CalendarButton(app, title.trim(), body.trim(), day, time) }
            FormButtons(
                saveLabel = if (existing == null) "Save reminder" else "Save changes",
                canSave = title.isNotBlank(),
                onSave = ::save,
                deleteQuestion = existing?.let { "Delete \"${it.title}\"?" },
                onDelete = {
                    if (existing != null) app.change { app.store.delete(existing) }
                    onDone()
                },
            )
        }
    }
}

/** Hands a filled-in event to Google Calendar or the browser. Hearth itself never goes online. */
@Composable
private fun CalendarButton(app: HearthApp, title: String, details: String, date: LocalDate, time: LocalTime?) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            val link = googleCalendarUrl(title, date, time, details)
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
            } catch (_: ActivityNotFoundException) {
                app.error.value = "No app on this phone can open Google Calendar."
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Surface),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_calendar_plus), contentDescription = null, Modifier.size(18.dp))
            Text("Add to Google Calendar")
        }
    }
}
