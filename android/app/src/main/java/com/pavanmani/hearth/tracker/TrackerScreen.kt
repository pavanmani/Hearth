package com.pavanmani.hearth.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.ActivityKind
import com.pavanmani.hearth.model.ActivityLog
import com.pavanmani.hearth.rules.DayStatus
import com.pavanmani.hearth.rules.currentStreak
import com.pavanmani.hearth.rules.isComplete
import com.pavanmani.hearth.rules.isScheduledOn
import com.pavanmani.hearth.rules.lastDays
import com.pavanmani.hearth.rules.statusOn
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.ChiliSoft
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.LeafSoft
import com.pavanmani.hearth.ui.Line
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.Paper
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.RoundCheck
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.Turmeric
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.rememberToday
import java.time.LocalDate

/** "#1f4d3a" as a colour Compose can draw. */
fun hexColor(hex: String): Color = Color(hex.toColorInt())

/** @param onEdit opens the form for a habit, or for a new one when the id is null. */
@Composable
fun TrackerScreen(app: HearthApp, onEdit: (String?) -> Unit) {
    val loadedActivities by app.store.activities.collectAsStateWithLifecycle(initialValue = null)
    val loadedLogs by app.store.activityLogs.collectAsStateWithLifecycle(initialValue = null)
    val today = rememberToday()
    // Remembering "how many days ago" instead of a date means the screen moves on at midnight.
    var daysAgo by rememberSaveable { mutableLongStateOf(0L) }
    val date = today.minusDays(daysAgo)

    val activities = loadedActivities ?: return
    val logs = (loadedLogs ?: return).groupBy { it.activityId }
    val (active, paused) = activities.partition { it.active }
    val (planned, resting) = active.partition { it.isScheduledOn(date) }

    val row: @Composable (Activity) -> Unit = { activity ->
        ActivityRow(
            activity = activity,
            logsByDate = logs[activity.id].orEmpty().associateBy { it.date },
            date = date,
            today = today,
            onOpen = { onEdit(activity.id) },
            onChange = { change -> app.change { app.store.updateLog(activity.id, date, change) } },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("Tracker", "Tick things off as you do them") {
            PrimaryButton("Add", onClick = { onEdit(null) }, icon = R.drawable.ic_plus)
        }
        DayPicker(date, today, onPrevious = { daysAgo++ }, onNext = { daysAgo-- })
        if (active.isEmpty()) {
            Text(
                "Nothing to track yet. Add a habit like gym or an hour of study.",
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                color = Muted,
            )
        }
        PanelSection("Planned for this day", planned, row = row)
        PanelSection("Rest day for these", resting, row = row)
        PanelSection("Paused", paused) { activity ->
            Text(
                activity.name,
                Modifier.fillMaxWidth().clickable { onEdit(activity.id) }.padding(16.dp),
                color = Muted,
            )
        }
    }
}

@Composable
private fun DayPicker(date: LocalDate, today: LocalDate, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onPrevious) { Icon(painterResource(R.drawable.ic_chevron_left), "Previous day", tint = Leaf) }
        Text(
            when (date) {
                today -> "Today"
                today.minusDays(1) -> "Yesterday"
                else -> date.format("EEEE d MMM")
            },
            fontWeight = FontWeight.SemiBold,
            color = Ink,
        )
        val canGoOn = date < today
        IconButton(onNext, enabled = canGoOn) {
            Icon(painterResource(R.drawable.ic_chevron_right), "Next day", Modifier.alpha(if (canGoOn) 1f else 0.3f), tint = Leaf)
        }
    }
}

/** @param onChange is given a function that turns the day's old log into the new one. */
@Composable
fun ActivityRow(
    activity: Activity,
    logsByDate: Map<LocalDate, ActivityLog>,
    date: LocalDate,
    today: LocalDate,
    showWeek: Boolean = true,
    onOpen: () -> Unit,
    onChange: ((ActivityLog) -> ActivityLog) -> Unit,
) {
    val log = logsByDate[date]
    val done = activity.isComplete(log)
    val scheduled = activity.isScheduledOn(date)
    val streak = activity.currentStreak(logsByDate, today)
    val target = activity.targetMinutes ?: 60
    val isTimed = activity.kind == ActivityKind.TIMED

    Column(Modifier.alpha(if (scheduled || done) 1f else 0.7f).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(width = 6.dp, height = 36.dp).background(hexColor(activity.color), CircleShape))
            Column(Modifier.weight(1f).clickable(onClickLabel = "Edit", onClick = onOpen)) {
                Text(
                    activity.name,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (streak > 0) {
                        Icon(painterResource(R.drawable.ic_flame), null, Modifier.padding(end = 4.dp).size(14.dp), tint = Turmeric)
                    }
                    Text(
                        when {
                            streak > 0 -> "$streak day streak"
                            !scheduled -> "Rest day"
                            isTimed -> "Goal $target min"
                            else -> "Not done yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
            if (isTimed) {
                MinuteButtons(activity.name, canRemove = (log?.minutes ?: 0) > 0) { added ->
                    onChange { it.copy(minutes = (it.minutes + added).coerceAtLeast(0)) }
                }
            } else {
                RoundCheck(done, "${activity.name} done", onChange = { ticked -> onChange { it.copy(done = ticked) } }, size = 44.dp)
            }
        }
        if (isTimed) MinutesBar(log?.minutes ?: 0, target, done, hexColor(activity.color))
        if (showWeek) WeekGrid(activity, logsByDate, today)
    }
}

@Composable
private fun MinuteButtons(name: String, canRemove: Boolean, onAdd: (Int) -> Unit) {
    val padding = PaddingValues(horizontal = 12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = { onAdd(-15) },
            Modifier.heightIn(min = 44.dp).semantics { contentDescription = "Remove 15 minutes of $name" },
            enabled = canRemove,
            contentPadding = padding,
        ) { Text("−15") }
        Button(
            onClick = { onAdd(15) },
            Modifier.heightIn(min = 44.dp).semantics { contentDescription = "Add 15 minutes of $name" },
            contentPadding = padding,
        ) { Text("+15") }
    }
}

@Composable
private fun MinutesBar(minutes: Int, target: Int, done: Boolean, color: Color) {
    Column(Modifier.padding(start = 18.dp, top = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = MaterialTheme.typography.bodySmall
            Text("$minutes of $target min", style = style, color = if (done) Leaf else Ink)
            if (done) Text("Done", style = style, color = Leaf, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(LeafSoft)) {
            val progress = (minutes.toFloat() / target).coerceIn(0f, 1f)
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(color, CircleShape))
        }
    }
}

/** One small box for each of the last seven days. */
@Composable
private fun WeekGrid(activity: Activity, logsByDate: Map<LocalDate, ActivityLog>, today: LocalDate) {
    Row(Modifier.padding(start = 18.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (day in lastDays(today)) {
            val (label, fill, edge) = when (activity.statusOn(day, logsByDate[day], today)) {
                DayStatus.DONE -> Triple("done", Leaf, Leaf)
                DayStatus.PARTIAL -> Triple("partly done", Yolk, Turmeric)
                DayStatus.MISSED -> Triple("missed", ChiliSoft, Chili.copy(alpha = 0.4f))
                DayStatus.PENDING -> Triple("not done yet", Surface, Line)
                DayStatus.REST -> Triple("rest day", Paper, Color.Transparent)
            }
            Column(
                // A screen reader says "Friday: done" instead of just "F".
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${day.format("EEEE")}: $label" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val shape = RoundedCornerShape(6.dp)
                Box(Modifier.fillMaxWidth().height(24.dp).background(fill, shape).border(1.dp, edge, shape))
                Text(
                    day.format("EEEEE"),
                    Modifier.padding(top = 4.dp),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = if (day == today) FontWeight.Bold else null,
                    color = if (day == today) Ink else Muted,
                )
            }
        }
    }
}
