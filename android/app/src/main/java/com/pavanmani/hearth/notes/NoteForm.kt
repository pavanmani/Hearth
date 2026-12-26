package com.pavanmani.hearth.notes

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.inputColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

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
                    DateInput(date, onChange = { date = it })
                }
                Field("Time", Modifier.weight(1f), hint = "Without a time, it reminds you at $ALL_DAY_REMINDER_TIME.") {
                    TimeInput(time, enabled = date != null, onChange = { time = it })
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

/** Looks like a text box, but opens a picker. The cross empties it. */
@Composable
private fun PickerBox(text: String?, name: String, enabled: Boolean, onOpen: () -> Unit, onClear: () -> Unit) {
    OutlinedButton(
        onOpen,
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = enabled,
        shape = InputShape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Surface),
        contentPadding = PaddingValues(start = 12.dp),
    ) {
        Text(text ?: "None", Modifier.weight(1f), color = if (text == null) Muted else Ink)
        if (text != null && enabled) {
            IconButton(onClear) {
                Icon(painterResource(R.drawable.ic_x), "Clear $name", Modifier.size(16.dp), tint = Muted)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateInput(date: LocalDate?, onChange: (LocalDate?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    PickerBox(date?.format("EEE d MMM"), "date", enabled = true, onOpen = { open = true }, onClear = { onChange(null) })
    if (!open) return

    // The picker counts dates as milliseconds in UTC, so convert with UTC and never the local time zone.
    val start = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val picker = rememberDatePickerState(initialSelectedDateMillis = start)
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(onClick = {
                picker.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                open = false
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
    ) {
        DatePicker(picker, Modifier.verticalScroll(rememberScrollState()))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeInput(time: LocalTime?, enabled: Boolean, onChange: (LocalTime?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    PickerBox(
        time?.toString().takeIf { enabled }, "time", enabled, onOpen = { open = true }, onClear = { onChange(null) },
    )
    if (!open) return

    val picker = rememberTimePickerState(initialHour = time?.hour ?: 9, initialMinute = time?.minute ?: 0)
    TimePickerDialog(
        title = { Text("Time", Modifier.padding(bottom = 16.dp)) },
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(onClick = {
                onChange(LocalTime.of(picker.hour, picker.minute))
                open = false
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
    ) {
        TimePicker(picker)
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
