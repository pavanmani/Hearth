package com.pavanmani.hearth.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.now
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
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

/** The main button of a screen, with an optional icon. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    Button(onClick, modifier.heightIn(min = 48.dp), enabled, contentPadding = PaddingValues(horizontal = 18.dp)) { ButtonLabel(text, icon) }
}

/** The quieter button, for the choice beside or below the main one. Use [color] Surface where there is no white card behind it. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    color: Color = Fill,
) {
    Button(
        onClick, modifier.heightIn(min = 48.dp), enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = Ink, disabledContainerColor = color, disabledContentColor = Muted.copy(alpha = 0.6f),
        ),
        contentPadding = PaddingValues(horizontal = 18.dp),
    ) { ButtonLabel(text, icon) }
}

@Composable
private fun ButtonLabel(text: String, icon: Int?) {
    if (icon != null) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, textAlign = TextAlign.Center)
}

/** A small square with an icon, in the colour of the section it belongs to. */
@Composable
fun IconTile(@DrawableRes icon: Int, style: PageStyle) {
    Box(Modifier.size(40.dp).background(style.color, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint = style.onColor)
    }
}

/** A small rounded label, such as "Egg day". */
@Composable
fun Tag(text: String, color: Color = Fill) {
    Text(
        text, Modifier.background(color, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
        color = Ink, style = MaterialTheme.typography.labelLarge, maxLines = 1,
    )
}

/** A white panel with thin lines between its rows, under an optional heading. */
@Composable
fun <T> PanelSection(
    title: String?,
    items: List<T>,
    action: @Composable () -> Unit = {},
    color: Color = Surface,
    row: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        if (title != null) SectionTitle(title, action)
        Panel(color = color) {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Line)
                row(item)
            }
        }
    }
}

val PanelShape = RoundedCornerShape(24.dp)

/** A white box with rounded corners. */
@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = Surface, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(PanelShape).background(color), content = content)
}

@Composable
fun SectionTitle(title: String, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleLarge)
        // A text button has 12 dp of space inside it. This lines its words up with the card below.
        Box(Modifier.offset(x = 12.dp)) { action() }
    }
}

/** One chip in a row of filters or choices. */
@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected, onClick, { Text(label, Modifier.padding(horizontal = 8.dp)) },
        Modifier.height(46.dp),
        shape = CircleShape,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Surface,
            labelColor = Ink,
            selectedContainerColor = Leaf,
            selectedLabelColor = Color.White,
        ),
    )
}

/** Chips in one line that scrolls sideways, right up to the edge of a screen with 20 dp margins. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, chips: @Composable RowScope.() -> Unit) {
    Row(
        modifier.reachEdges(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        Arrangement.spacedBy(8.dp), content = chips,
    )
}

/** Draws something wider than the space it was given, by [by] on each side. */
fun Modifier.reachEdges(by: Dp) = layout { content, limits ->
    val extra = by.roundToPx()
    val placed = content.measure(limits.copy(minWidth = limits.maxWidth + 2 * extra, maxWidth = limits.maxWidth + 2 * extra))
    layout(limits.maxWidth, placed.height) { placed.place(-extra, 0) }
}

/** Seven days side by side, one of them chosen. [mark] may give a day a small dot. */
@Composable
fun DayStrip(dates: List<LocalDate>, chosen: LocalDate?, onChoose: (LocalDate) -> Unit, mark: (LocalDate) -> Color? = { null }) {
    Row(Modifier.fillMaxWidth().clip(PanelShape).background(Surface).padding(horizontal = 6.dp, vertical = 6.dp).selectableGroup()) {
        for (date in dates) {
            val isChosen = date == chosen
            Column(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (isChosen) Leaf else Color.Transparent)
                    .selectable(isChosen, role = Role.RadioButton, onClick = { onChoose(date) })
                    .clearAndSetSemantics { contentDescription = date.format("EEEE d MMMM") }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date.format("EEE"), color = if (isChosen) Color.White else Muted, style = MaterialTheme.typography.bodySmall)
                Text(date.format("d"), color = if (isChosen) Color.White else Ink, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                mark(date)?.let { Box(Modifier.padding(top = 4.dp).size(6.dp).background(if (isChosen) LeafBright else it, CircleShape)) }
            }
        }
    }
}

/** Arrows to the one before and after, with what is showing between them. [unit] is what one step is, such as "week". */
@Composable
fun StepButtons(unit: String, onBack: () -> Unit, onNext: () -> Unit, canGoOn: Boolean = true, content: @Composable () -> Unit) {
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        // An icon sits in the middle of its 48 dp button, so move it left to line up with the text above.
        IconButton(onBack, Modifier.offset(x = (-14).dp)) { Icon(painterResource(R.drawable.ic_chevron_left), "Previous $unit", tint = Ink) }
        Box(Modifier.offset(x = (-14).dp)) { content() }
        IconButton(onNext, Modifier.offset(x = (-14).dp), enabled = canGoOn) {
            Icon(painterResource(R.drawable.ic_chevron_right), "Next $unit", tint = Ink.copy(alpha = if (canGoOn) 1f else 0.3f))
        }
    }
}

/** Such as "2 days late". */
fun lateLabel(date: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(date, today)
    return if (days == 1L) "1 day late" else "$days days late"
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
    val shape = RoundedCornerShape(16.dp)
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
fun RoundCheck(checked: Boolean, label: String, onChange: (Boolean) -> Unit, size: Dp = 32.dp) {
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
                .border(2.dp, if (checked) Leaf else Ring, CircleShape),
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

val InputShape = RoundedCornerShape(16.dp)

/** @param edge the line around the box, or Unspecified for the usual one. */
@Composable
fun inputColors(color: Color = Surface, edge: Color = Color.Unspecified) = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = color,
    unfocusedContainerColor = color,
    errorContainerColor = color,
    unfocusedBorderColor = edge,
    focusedBorderColor = edge,
    unfocusedPlaceholderColor = Muted,
    focusedPlaceholderColor = Muted,
)

/** Two or more choices side by side, one of them chosen. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, track: Color = Surface) {
    Row(Modifier.fillMaxWidth().background(track, CircleShape).padding(4.dp).selectableGroup()) {
        for ((value, label) in options) {
            val isSelected = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Leaf else Color.Transparent)
                    .selectable(isSelected, role = Role.RadioButton, onClick = { onSelect(value) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (isSelected) Color.White else Ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

/** The Save button of a form, plus Delete when [deleteQuestion] is given, or [other] when it is not. */
@Composable
fun FormButtons(
    saveLabel: String,
    canSave: Boolean,
    onSave: () -> Unit,
    deleteQuestion: String?,
    onDelete: () -> Unit,
    problem: String? = null,
    other: @Composable RowScope.() -> Unit = {},
) {
    var asking by remember { mutableStateOf(false) }
    Column {
        if (problem != null) Text(problem, Modifier.padding(bottom = 10.dp), color = Chili, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (deleteQuestion == null) {
                other()
            } else {
                TextButton(onClick = { asking = true }, Modifier.heightIn(min = 48.dp)) { Text("Delete", color = Chili) }
            }
            PrimaryButton(saveLabel, onSave, Modifier.weight(1f), enabled = canSave)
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
