package com.pavanmani.hearth.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.meals.EggDaySwitch
import com.pavanmani.hearth.meals.LunchPlanner
import com.pavanmani.hearth.meals.ProteinMeter
import com.pavanmani.hearth.meals.lunchPlanner
import com.pavanmani.hearth.meals.saveLunch
import com.pavanmani.hearth.money.MoneyAttention
import com.pavanmani.hearth.money.moneyData
import com.pavanmani.hearth.notes.NoteRow
import com.pavanmani.hearth.reminders.NotificationPrompt
import com.pavanmani.hearth.rules.groupNotes
import com.pavanmani.hearth.rules.isBackupDue
import com.pavanmani.hearth.rules.isScheduledOn
import com.pavanmani.hearth.rules.nextReminder
import com.pavanmani.hearth.tracker.ActivityRow
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.LeafSoft
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.Serif
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.rememberToday
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The first screen: lunch, bills that need you, habits and reminders for today. */
@Composable
fun TodayScreen(
    app: HearthApp,
    onSettings: () -> Unit,
    onLunch: (LocalDate) -> Unit,
    onEditActivity: (String) -> Unit,
    onEditNote: (String?) -> Unit,
    onAllHabits: () -> Unit,
    onAllNotes: () -> Unit,
    onBill: (String) -> Unit,
    onAllBills: () -> Unit,
) {
    val today = rememberToday()
    val planner = lunchPlanner(app) ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 28.dp, bottom = 20.dp)) {
            Column(Modifier.weight(1f)) {
                Text(today.format("EEEE"), color = Muted, style = MaterialTheme.typography.labelLarge)
                Text(
                    today.format("d MMMM"),
                    Modifier.semantics { heading() },
                    fontFamily = Serif, fontSize = 34.sp, lineHeight = 42.sp, color = Ink,
                )
            }
            IconButton(onSettings) { Icon(painterResource(R.drawable.ic_settings), "Settings", tint = Muted) }
        }
        BackupReminder(app, planner, today, onSettings)
        Lunch(app, planner, today, onOpen = { onLunch(today) })
        moneyData(app)?.let { MoneyAttention(app, it, "Money", onOpen = onBill, onAll = onAllBills) }
        Habits(app, today, onEditActivity, onAllHabits)
        ComingUp(app, today, onEditNote, onAllNotes)
    }
}

@Composable
private fun BackupReminder(app: HearthApp, planner: LunchPlanner, today: LocalDate, onSettings: () -> Unit) {
    val lastExport by app.lastExport.collectAsStateWithLifecycle()
    val startedOn = planner.profile.createdAt.atZone(ZoneId.systemDefault()).toLocalDate()
    if (!isBackupDue(lastExport, startedOn, today)) return
    Panel(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("It's time to back up your data.", Modifier.weight(1f), color = Ink)
            TextButton(onSettings) { Text("Back up") }
        }
    }
}

@Composable
private fun Lunch(app: HearthApp, planner: LunchPlanner, today: LocalDate, onOpen: () -> Unit) {
    val isEggDay = planner.isEggDay(today)
    val main = planner.main(today)
    val sides = planner.sides(today)
    val color by animateColorAsState(if (isEggDay) Yolk.copy(alpha = 0.7f) else LeafSoft, label = "lunch box")
    Column(
        Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
            .fillMaxWidth()
            .background(color, RoundedCornerShape(24.dp))
            .padding(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Today's lunch", color = Muted, style = MaterialTheme.typography.labelLarge)
            EggDaySwitch(isEggDay, onChange = { app.change { app.store.setEggDay(today, it) } })
        }
        if (main != null) {
            Text(main.name, Modifier.padding(top = 16.dp), fontFamily = Serif, fontSize = 30.sp, lineHeight = 34.sp, color = Ink)
            if (sides.isNotEmpty()) Text("with ${sides.joinToString { it.name }}", color = Muted)
            Column(Modifier.padding(top = 16.dp)) {
                ProteinMeter(planner.protein(today), planner.profile.proteinTargetG)
            }
            TextButton(onOpen, contentPadding = PaddingValues(end = 12.dp)) { Text("Change lunch") }
        } else {
            Text("Nothing planned yet", Modifier.padding(vertical = 16.dp), fontFamily = Serif, fontSize = 24.sp, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Suggest a dish", icon = R.drawable.ic_shuffle, onClick = {
                    val suggestion = planner.suggest(today)
                    if (suggestion.main != null) app.saveLunch(today, suggestion.main, suggestion.sides)
                })
                TextButton(onOpen) { Text("Choose myself") }
            }
        }
    }
}

@Composable
private fun Habits(app: HearthApp, today: LocalDate, onEdit: (String) -> Unit, onAll: () -> Unit) {
    val activities by app.store.activities.collectAsStateWithLifecycle(initialValue = null)
    val loadedLogs by app.store.activityLogs.collectAsStateWithLifecycle(initialValue = null)
    val due = (activities ?: return).filter { it.active && it.isScheduledOn(today) }
    val logs = (loadedLogs ?: return).groupBy { it.activityId }
    val seeAll = @Composable { TextButton(onAll) { Text("All habits") } }

    if (due.isEmpty()) EmptySection("Habits", "Nothing scheduled today.", seeAll)
    PanelSection("Habits", due, seeAll) { activity ->
        ActivityRow(
            activity = activity,
            logsByDate = logs[activity.id].orEmpty().associateBy { it.date },
            date = today,
            today = today,
            showWeek = false,
            onOpen = { onEdit(activity.id) },
            onChange = { change -> app.change { app.store.updateLog(activity.id, today, change) } },
        )
    }
}

@Composable
private fun ComingUp(app: HearthApp, today: LocalDate, onEdit: (String?) -> Unit, onAll: () -> Unit) {
    val notes by app.store.notes.collectAsStateWithLifecycle(initialValue = null)
    val loaded = notes ?: return
    val groups = groupNotes(loaded, today)
    val soon = (groups.overdue + groups.today + groups.upcoming).take(8)
    val seeAll = @Composable { TextButton(onAll) { Text("All notes") } }

    NotificationPrompt(needed = nextReminder(loaded, Instant.now(), ZoneId.systemDefault()) != null)
    if (soon.isEmpty()) {
        EmptySection("Coming up", "No reminders this week.", seeAll) {
            TextButton({ onEdit(null) }) { Text("Add one") }
        }
    }
    PanelSection("Coming up", soon, seeAll) { note ->
        NoteRow(
            note, today,
            onToggle = { done -> app.change { app.store.save(note.copy(done = done)) } },
            onOpen = { onEdit(note.id) },
        )
    }
}

@Composable
private fun EmptySection(
    title: String,
    message: String,
    action: @Composable () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        SectionTitle(title, action)
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, color = Muted)
            extra()
        }
    }
}
