package com.pavanmani.hearth.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pavanmani.hearth.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Building blocks that several screens share, matching frontend/src/components/ui.tsx.

/** Today's date, checked again whenever the app comes back to the front. */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    return today
}

/** For example `date.format("EEE d MMM")` gives "Fri 25 Dec". */
fun LocalDate.format(pattern: String): String = format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

@Composable
fun PageHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            if (onBack != null) {
                TextButton(onClick = onBack, contentPadding = PaddingValues(end = 12.dp)) {
                    Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = null, Modifier.size(18.dp))
                    Text("Back")
                }
            }
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, color = Ink)
            if (subtitle != null) Text(subtitle, color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
        action()
    }
}

/** The main button of a screen, with an optional icon. */
/** The quieter button, for the choice beside or below the main one. */
@Composable
fun SecondaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(onClick, modifier, enabled, colors = ButtonDefaults.outlinedButtonColors(containerColor = Surface)) { Text(label, color = Leaf) }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    Button(onClick, modifier.heightIn(min = 44.dp), enabled, contentPadding = PaddingValues(horizontal = 16.dp)) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text)
    }
}

/** A white panel with thin lines between its rows, under an optional heading. */
@Composable
fun <T> PanelSection(
    title: String?,
    items: List<T>,
    action: @Composable () -> Unit = {},
    row: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        if (title != null) SectionTitle(title, action)
        Panel {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = Line)
                row(item)
            }
        }
    }
}

/** A white box with rounded corners. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface), content = content)
}

@Composable
fun SectionTitle(title: String, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.semantics { heading() }, color = Muted, style = MaterialTheme.typography.labelLarge)
        action()
    }
}

/** One chip in a row of filters or choices. */
@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected, onClick, { Text(label) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Surface,
            labelColor = Ink,
            selectedContainerColor = Leaf,
            selectedLabelColor = Color.White,
        ),
    )
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, placeholder: String = "Search recipes") {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp), tint = Muted) },
        singleLine = true, shape = InputShape, colors = inputColors(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
}

val dayNames = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
val mondayFirst = listOf(1, 2, 3, 4, 5, 6, 0)

/** Seven buttons, Monday to Sunday, that can each be on or off. Days count from 0 = Sunday. */
@Composable
fun WeekdayButtons(chosen: Set<Int>, onColor: Color, onTextColor: Color, onChange: (Set<Int>) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (day in mondayFirst) {
            val on = day in chosen
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(shape)
                    .background(if (on) onColor else Surface)
                    .border(1.dp, if (on) onColor else Line, shape)
                    .toggleable(on, role = Role.Checkbox) { onChange(if (it) chosen + day else chosen - day) }
                    .semantics { contentDescription = dayNames[day] },
                contentAlignment = Alignment.Center,
            ) {
                Text(dayNames[day].take(1), color = if (on) onTextColor else Muted, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** A round tick box. The area you can tap is at least 48 dp, even when the circle is smaller. */
@Composable
fun RoundCheck(checked: Boolean, label: String, onChange: (Boolean) -> Unit, size: Dp = 28.dp) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .background(if (checked) Leaf else Surface, CircleShape)
                .border(2.dp, if (checked) Leaf else Line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(size * 0.55f), tint = Color.White)
        }
    }
}

/** A form label with its input underneath. */
@Composable
fun Field(label: String, modifier: Modifier = Modifier, hint: String? = null, content: @Composable () -> Unit) {
    Column(modifier) {
        Text(label, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = Ink)
        content()
        if (hint != null) {
            Text(hint, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

val InputShape = RoundedCornerShape(8.dp)

@Composable
fun inputColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Surface,
    unfocusedContainerColor = Surface,
    unfocusedPlaceholderColor = Muted,
    focusedPlaceholderColor = Muted,
)

/** Two or more choices side by side, one of them chosen. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().background(LeafSoft, CircleShape).padding(4.dp).selectableGroup()) {
        for ((value, label) in options) {
            val isSelected = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Surface else Color.Transparent)
                    .selectable(isSelected, role = Role.RadioButton, onClick = { onSelect(value) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (isSelected) Leaf else Muted, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** The Save button at the end of a form, plus Delete when [deleteQuestion] is given. */
@Composable
fun FormButtons(
    saveLabel: String,
    canSave: Boolean,
    onSave: () -> Unit,
    deleteQuestion: String?,
    onDelete: () -> Unit,
) {
    var asking by remember { mutableStateOf(false) }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PrimaryButton(saveLabel, onSave, Modifier.weight(1f), enabled = canSave)
        if (deleteQuestion != null) {
            OutlinedButton(onClick = { asking = true }, Modifier.heightIn(min = 44.dp)) { Text("Delete", color = Chili) }
        }
    }
    if (asking && deleteQuestion != null) {
        AlertDialog(
            onDismissRequest = { asking = false },
            text = { Text(deleteQuestion, color = Ink) },
            confirmButton = {
                TextButton(onClick = { asking = false; onDelete() }) {
                    Text("Delete", color = Chili, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}
