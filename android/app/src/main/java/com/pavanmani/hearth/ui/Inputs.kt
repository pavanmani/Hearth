package com.pavanmani.hearth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.rules.parseRupees
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

// Boxes to type in or choose from, shared by the forms.

/** One line of text. */
@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        singleLine = true, shape = InputShape, colors = inputColors(), keyboardOptions = keyboard,
    )
}

/**
 * An amount in rupees. It holds what was typed; read it with parseRupees.
 *
 * @param startHere opens the keyboard on this box as soon as it appears.
 */
@Composable
fun AmountInput(text: String, onChange: (String) -> Unit, large: Boolean = false, placeholder: String = "0", startHere: Boolean = false) {
    val focus = remember { FocusRequester() }
    if (startHere) LaunchedEffect(Unit) { focus.requestFocus() }
    val style = if (large) TextStyle(fontFamily = Serif, fontSize = 30.sp, color = Ink, fontFeatureSettings = "lnum") else LocalTextStyle.current
    OutlinedTextField(
        text, onChange, Modifier.fillMaxWidth().focusRequester(focus),
        textStyle = style,
        prefix = { Text("₹ ", style = style, color = Muted) },
        placeholder = { Text(placeholder, style = style, color = Muted) },
        isError = text.isNotEmpty() && parseRupees(text) == null,
        singleLine = true, shape = InputShape, colors = inputColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** Looks like a text box, but opens something to choose from. The cross, if there is one, empties it. */
@Composable
fun PickerBox(
    text: String?,
    name: String,
    onOpen: () -> Unit,
    enabled: Boolean = true,
    onClear: (() -> Unit)? = null,
    placeholder: String = "None",
    isMenu: Boolean = false,
) {
    OutlinedButton(
        onOpen,
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = enabled,
        shape = InputShape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Surface),
        contentPadding = PaddingValues(start = 12.dp, end = if (isMenu) 12.dp else 0.dp),
    ) {
        Text(
            text ?: placeholder, Modifier.weight(1f),
            color = if (text == null) Muted else Ink, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (text != null && enabled && onClear != null) {
            IconButton(onClear) {
                Icon(painterResource(R.drawable.ic_x), "Clear $name", Modifier.size(16.dp), tint = Muted)
            }
        }
        if (isMenu) Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp).rotate(90f), tint = Muted)
    }
}

/** A box that opens a list with one choice. */
@Composable
fun <T> SelectBox(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
    placeholder: String = "Choose…",
) {
    var open by remember { mutableStateOf(false) }
    Box {
        PickerBox(
            options.find { it.first == selected }?.second, "choice", onOpen = { open = true },
            enabled = enabled, placeholder = placeholder, isMenu = true,
        )
        DropdownMenu(open, onDismissRequest = { open = false }, Modifier.heightIn(max = 420.dp)) {
            for ((value, label) in options) {
                DropdownMenuItem(
                    text = { Text(label, color = if (value == selected) Leaf else Ink) },
                    onClick = {
                        open = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

/** @param max the last day that can be chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateInput(date: LocalDate?, onChange: (LocalDate) -> Unit, onClear: (() -> Unit)? = null, max: LocalDate? = null, enabled: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    val pattern = if (date?.year == LocalDate.now().year) "EEE d MMM" else "d MMM yyyy"
    PickerBox(date?.format(pattern), "date", onOpen = { open = true }, enabled = enabled, onClear = onClear)
    if (!open) return

    // The picker counts dates as milliseconds in UTC, so convert with UTC and never the local time zone.
    fun LocalDate.toMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = (date ?: LocalDate.now()).toMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = max == null || utcTimeMillis <= max.toMillis()
            override fun isSelectableYear(year: Int) = max == null || year <= max.year
        },
    )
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
fun TimeInput(time: LocalTime?, enabled: Boolean, onChange: (LocalTime) -> Unit, onClear: (() -> Unit)? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    PickerBox(
        time?.toString().takeIf { enabled }, "time", enabled = enabled, onOpen = { open = true }, onClear = onClear,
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

/** A tick box with its explanation. Tapping anywhere on the line changes it. */
@Composable
fun CheckLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null)
        Column {
            Text(label, color = Ink)
            if (hint != null) Text(hint, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A small form that slides up from the bottom, over the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Paper) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(title, Modifier.semantics { heading() }, fontFamily = Serif, fontSize = 22.sp, color = Ink)
            content()
        }
    }
}
