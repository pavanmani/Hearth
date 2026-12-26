package com.pavanmani.hearth.tracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.pavanmani.hearth.money.Bar
import com.pavanmani.hearth.rules.DayStatus
import com.pavanmani.hearth.rules.currentStreak
import com.pavanmani.hearth.rules.isComplete
import com.pavanmani.hearth.rules.isScheduledOn
import com.pavanmani.hearth.rules.lastDays
import com.pavanmani.hearth.rules.statusOn
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.ChiliSoft
import com.pavanmani.hearth.ui.EggText
import com.pavanmani.hearth.ui.IconTile
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.Page
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.Ring
import com.pavanmani.hearth.ui.RoundCheck
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.StepButtons
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.TrackerStyle
import com.pavanmani.hearth.ui.Turmeric
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.rememberToday
import java.time.LocalDate
import kotlinx.coroutines.flow.map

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

    Page(addLabel = "Add a habit", onAdd = { onEdit(null) }) {
        PageHeader("Tracker") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    StepButtons("day", onBack = { daysAgo++ }, onNext = { daysAgo-- }, canGoOn = date < today) {
                        Text(dayName(date, today), color = Ink, fontWeight = FontWeight.SemiBold)
                    }
                    val left = planned.filter { !it.isComplete(logs[it.id]?.find { log -> log.date == date }) }
                    if (planned.isNotEmpty()) {
                        Text("${planned.size - left.size} of ${planned.size} done", color = Ink, style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        if (planned.isEmpty()) "Nothing planned" else if (left.isEmpty()) "All done" else "Left: ${left.joinToString { it.name }}",
                        color = OnHeader, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                val done = planned.map { it.isComplete(logs[it.id]?.find { log -> log.date == date }) }
                if (done.isNotEmpty()) DayRing(done.count { it }, done.size, Modifier.padding(8.dp).size(112.dp))
            }
        }
        if (active.isEmpty()) {
            Text(
                "Nothing to track yet. Add a habit like gym or an hour of study.",
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                color = Muted,
            )
        }
        HabitCards("Habits", planned, row)
        HabitCards("Rest day for these", resting, row)
        PanelSection("Paused", paused) { activity ->
            Text(
                activity.name,
                Modifier.fillMaxWidth().clickable { onEdit(activity.id) }.padding(16.dp),
                color = Muted,
            )
        }
    }
}

private fun dayName(date: LocalDate, today: LocalDate) = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format("EEE d MMM")
}

/** Each habit in its own card. */
@Composable
private fun HabitCards(title: String, habits: List<Activity>, row: @Composable (Activity) -> Unit) {
    if (habits.isEmpty()) return
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        SectionTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (habit in habits) Panel { row(habit) }
        }
    }
}

/** A ring with one piece for each habit. The done ones are green. */
@Composable
private fun DayRing(done: Int, total: Int, modifier: Modifier) {
    Canvas(modifier) {
        val width = size.minDimension * 0.2f
        val edge = 1.5.dp.toPx()
        // An arc's line is drawn half inside and half outside its circle, so leave room for the outside half.
        val corner = Offset(width / 2 + edge, width / 2 + edge)
        val circle = Size(size.width - 2 * corner.x, size.height - 2 * corner.y)
        val piece = 360f / total
        val gap = if (total == 1) 0f else minOf(12f, piece / 4)
        for (index in 0 until total) {
            val start = -90f + index * piece + gap / 2
            // The outline is a slightly bigger arc behind.
            drawArc(RingEdge, start - 1, piece - gap + 2, false, corner, circle, style = Stroke(width + 2 * edge))
            drawArc(if (index < done) Leaf else Color.White, start, piece - gap, false, corner, circle, style = Stroke(width))
        }
    }
}

private val RingEdge = Color(0xFF4B6F89)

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

    Column(Modifier.clickable(onClickLabel = "Edit", onClick = onOpen).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(if (isTimed) R.drawable.ic_clock else if (streak > 0) R.drawable.ic_flame else R.drawable.ic_list_checks, TrackerStyle)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        activity.name, Modifier.weight(1f, fill = false),
                        color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Box(Modifier.size(8.dp).background(hexColor(activity.color), CircleShape))
                }
                val minutes = if (isTimed && (scheduled || log != null)) "${log?.minutes ?: 0} of $target min" else null
                val streakText = if (streak > 0) "$streak day streak" else null
                Text(
                    listOfNotNull(minutes, streakText).joinToString(", ").ifEmpty { if (scheduled) "Not done yet" else "Rest day" },
                    style = MaterialTheme.typography.bodySmall, color = Muted,
                )
            }
            if (isTimed) {
                MinuteButtons(activity.name, canRemove = (log?.minutes ?: 0) > 0, showRemove = showWeek) { added ->
                    onChange { it.copy(minutes = (it.minutes + added).coerceAtLeast(0)) }
                }
            } else {
                RoundCheck(done, "${activity.name} done", onChange = { ticked -> onChange { it.copy(done = ticked) } })
            }
        }
        if (showWeek) {
            if (isTimed) Bar(((log?.minutes ?: 0).toFloat() / target).coerceIn(0f, 1f), hexColor(activity.color), Modifier.padding(top = 14.dp))
            WeekGrid(activity, logsByDate, today)
        }
    }
}

@Composable
private fun MinuteButtons(name: String, canRemove: Boolean, showRemove: Boolean, onAdd: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showRemove) {
            SecondaryButton("−15", { onAdd(-15) }, Modifier.semantics { contentDescription = "Remove 15 minutes of $name" }, enabled = canRemove)
        }
        PrimaryButton(if (showRemove) "+15" else "+15 min", { onAdd(15) }, Modifier.semantics { contentDescription = "Add 15 minutes of $name" })
    }
}

/** One small circle for each of the last seven days. */
@Composable
private fun WeekGrid(activity: Activity, logsByDate: Map<LocalDate, ActivityLog>, today: LocalDate) {
    Row(Modifier.padding(top = 14.dp).fillMaxWidth(), Arrangement.SpaceBetween) {
        for (day in lastDays(today)) {
            val status = activity.statusOn(day, logsByDate[day], today)
            Column(
                // A screen reader says "Friday: done" instead of just "F".
                Modifier.clearAndSetSemantics { contentDescription = "${day.format("EEEE")}: ${statusName(status)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DayCircle(status)
                Text(
                    day.format("EEEEE"), Modifier.padding(top = 4.dp), fontSize = 12.sp, lineHeight = 15.sp,
                    fontWeight = if (day == today) FontWeight.Bold else null, color = if (day == today) Ink else Muted,
                )
            }
        }
    }
}

private fun statusName(status: DayStatus) = when (status) {
    DayStatus.DONE -> "done"
    DayStatus.PARTIAL -> "partly done"
    DayStatus.MISSED -> "missed"
    DayStatus.PENDING -> "not done yet"
    DayStatus.REST -> "rest day"
}

/** Every status has its own shape too, so it doesn't rely on colour alone. */
@Composable
private fun DayCircle(status: DayStatus) {
    val (fill, edge) = when (status) {
        DayStatus.DONE -> Leaf to Leaf
        DayStatus.PARTIAL -> Yolk to Turmeric
        DayStatus.MISSED -> ChiliSoft to Chili
        DayStatus.PENDING -> Surface to Ring
        DayStatus.REST -> Color.Transparent to Color.Transparent
    }
    Box(Modifier.size(28.dp).background(fill, CircleShape).border(1.5.dp, edge, CircleShape), contentAlignment = Alignment.Center) {
        when (status) {
            DayStatus.DONE -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(14.dp), tint = Color.White)
            DayStatus.MISSED -> Icon(painterResource(R.drawable.ic_x), null, Modifier.size(12.dp), tint = Chili)
            DayStatus.PARTIAL -> Box(Modifier.size(9.dp).background(EggText, CircleShape))
            DayStatus.REST -> Box(Modifier.size(width = 9.dp, height = 2.dp).background(Muted))
            DayStatus.PENDING -> {}
        }
    }
}
