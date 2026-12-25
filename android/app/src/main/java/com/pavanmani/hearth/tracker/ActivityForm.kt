package com.pavanmani.hearth.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.ActivityKind
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.Line
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.inputColors

private val habitColors = listOf(
    "#1f4d3a" to "green", "#c98a0c" to "yellow", "#b8432b" to "red", "#3b6ea5" to "blue", "#7a5195" to "purple",
)
private val dayNames = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
private val mondayFirst = listOf(1, 2, 3, 4, 5, 6, 0)

/** Adds a habit when [activityId] is null, otherwise edits that habit. */
@Composable
fun ActivityForm(app: HearthApp, activityId: String?, onDone: () -> Unit) {
    val loaded by app.store.activities.collectAsStateWithLifecycle(initialValue = null)
    val activities = loaded ?: return
    val existing = activities.find { it.id == activityId }
    if (activityId != null && existing == null) {
        PageHeader("Habit not found", onBack = onDone)
    } else {
        ActivityFields(app, existing, nextSortOrder = (activities.maxOfOrNull { it.sortOrder } ?: -1) + 1, onDone)
    }
}

@Composable
private fun ActivityFields(app: HearthApp, existing: Activity?, nextSortOrder: Int, onDone: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: ActivityKind.CHECKBOX) }
    var minutes by rememberSaveable { mutableStateOf((existing?.targetMinutes ?: 30).toString()) }
    var weekdays by rememberSaveable { mutableStateOf(existing?.weekdays?.toList() ?: mondayFirst) }
    var color by rememberSaveable { mutableStateOf(existing?.color ?: habitColors.first().first) }
    var active by rememberSaveable { mutableStateOf(existing?.active ?: true) }

    // A day has 1,440 minutes; an empty or impossible goal can't be saved.
    val goal = minutes.toIntOrNull()?.takeIf { it in 1..1440 }

    fun save() {
        val activity = (existing ?: Activity(name = "", sortOrder = nextSortOrder)).copy(
            name = name.trim(),
            kind = kind,
            targetMinutes = if (kind == ActivityKind.TIMED) goal else null,
            weekdays = weekdays.toSet(),
            color = color,
            active = active,
        )
        app.change { app.store.save(activity) }
        onDone()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(if (existing == null) "New habit" else "Edit habit", onBack = onDone)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Field("Name") {
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("e.g. Gym, Study, Walk") },
                    singleLine = true, shape = InputShape, colors = inputColors(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            Field("How you log it") {
                Segmented(
                    listOf(ActivityKind.CHECKBOX to "Done / not done", ActivityKind.TIMED to "Minutes"),
                    kind,
                    onSelect = { kind = it },
                )
            }
            if (kind == ActivityKind.TIMED) {
                Field("Daily goal (minutes)") {
                    OutlinedTextField(
                        minutes, { text -> minutes = text.filter { it.isDigit() }.take(4) }, Modifier.fillMaxWidth(),
                        isError = goal == null,
                        singleLine = true, shape = InputShape, colors = inputColors(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            }
            Field("Days", hint = if (weekdays.isEmpty()) "Choose at least one day." else null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (day in mondayFirst) {
                        DayButton(dayNames[day], chosen = day in weekdays, Modifier.weight(1f)) { chosen ->
                            weekdays = if (chosen) weekdays + day else weekdays - day
                        }
                    }
                }
            }
            Field("Colour") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((hex, colorName) in habitColors) {
                        ColorButton(hex, colorName, chosen = hex == color, onClick = { color = hex })
                    }
                }
            }
            if (existing != null) {
                Field("Status") {
                    Segmented(listOf(true to "Tracking", false to "Paused"), active, onSelect = { active = it })
                }
            }
            FormButtons(
                saveLabel = if (existing == null) "Add habit" else "Save changes",
                canSave = name.isNotBlank() && weekdays.isNotEmpty() && (kind == ActivityKind.CHECKBOX || goal != null),
                onSave = ::save,
                deleteQuestion = existing?.let {
                    "Delete ${it.name} and all its history? To keep the history, pause it instead."
                },
                onDelete = {
                    if (existing != null) app.change { app.store.delete(existing) }
                    onDone()
                },
            )
        }
    }
}

@Composable
private fun DayButton(name: String, chosen: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .height(48.dp)
            .clip(shape)
            .background(if (chosen) Leaf else Surface)
            .border(1.dp, if (chosen) Leaf else Line, shape)
            .toggleable(chosen, role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1), color = if (chosen) Color.White else Muted, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ColorButton(hex: String, name: String, chosen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(hexColor(hex))
            .selectable(chosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (chosen) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), tint = Color.White)
    }
}
