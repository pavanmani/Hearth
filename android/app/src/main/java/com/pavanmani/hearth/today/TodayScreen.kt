package com.pavanmani.hearth.today

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Message
import com.pavanmani.hearth.R
import com.pavanmani.hearth.data.startsOn
import com.pavanmani.hearth.meals.LunchPlanner
import com.pavanmani.hearth.meals.lunchPlanner
import com.pavanmani.hearth.meals.saveLunch
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.now
import com.pavanmani.hearth.money.BillRow
import com.pavanmani.hearth.money.MoneyData
import com.pavanmani.hearth.money.moneyData
import com.pavanmani.hearth.notes.dueLabel
import com.pavanmani.hearth.notes.finish
import com.pavanmani.hearth.reminders.NotificationPrompt
import com.pavanmani.hearth.rules.CalendarEvent
import com.pavanmani.hearth.rules.StillToPay
import com.pavanmani.hearth.rules.TodayItem
import com.pavanmani.hearth.rules.TodayList
import com.pavanmani.hearth.rules.billsNear
import com.pavanmani.hearth.rules.eventTime
import com.pavanmani.hearth.rules.eventsOn
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.headline
import com.pavanmani.hearth.rules.inMonth
import com.pavanmani.hearth.rules.income
import com.pavanmani.hearth.rules.isBackupDue
import com.pavanmani.hearth.rules.isScheduledOn
import com.pavanmani.hearth.rules.nextReminder
import com.pavanmani.hearth.rules.occurrences
import com.pavanmani.hearth.rules.spend
import com.pavanmani.hearth.rules.stillToPay
import com.pavanmani.hearth.rules.todayList
import com.pavanmani.hearth.tracker.ActivityRow
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.FoodDrawing
import com.pavanmani.hearth.ui.IconTile
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.LeafBright
import com.pavanmani.hearth.ui.MoneyDark
import com.pavanmani.hearth.ui.MoneyStyle
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.NotesStyle
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.Page
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PanelShape
import com.pavanmani.hearth.ui.RoundCheck
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.TodayStyle
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.lateLabel
import com.pavanmani.hearth.ui.pullUp
import com.pavanmani.hearth.ui.rememberToday
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The first screen: what needs you first, then money, habits, lunch and what is coming up. */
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
    onMoney: () -> Unit,
) {
    val today = rememberToday()
    val planner = lunchPlanner(app) ?: return
    val data = moneyData(app) ?: return
    val loadedNotes by app.store.notes.collectAsStateWithLifecycle(initialValue = null)
    val notes = loadedNotes ?: return

    val bills = billsNear(data.recurring, data.entries, today, ::startsOn, atLeast = YearMonth.from(today).atEndOfMonth())
    val events by remember(today) { app.calendar.events(today, today.plusDays(7)) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val list = todayList(bills, notes, today, events)
    val row: @Composable (TodayItem) -> Unit = { item ->
        when (item) {
            is TodayItem.Bill -> BillRow(app, data, item.bill, onOpen = { onBill(item.bill.item.id) })
            is TodayItem.Reminder -> ReminderRow(app, item.note, today, onOpen = { onEditNote(item.note.id) })
            is TodayItem.Event -> EventRow(app, item.event, item.date, today)
        }
    }

    // The first card overlaps the header: what needs you, or Money when nothing does.
    val hasMoney = data.accounts.isNotEmpty()
    val clear = list.needsYou.isEmpty()
    val moneyCard = @Composable { MoneyCard(data, stillToPay(bills, today), titled = !clear, onMoney) }

    Page {
        PageHeader(
            today.format("EEEE"), today.format("d MMMM"),
            action = {
                IconButton(onSettings, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_settings), "Settings", tint = Ink) }
            },
        ) {
            Text(headline(list.needsYou.size), Modifier.padding(top = 20.dp), style = MaterialTheme.typography.headlineSmall, color = Ink)
            Text(underHeadline(list, today), color = OnHeader)
            Spacer(Modifier.height(if (clear && !hasMoney) 12.dp else 88.dp))
        }
        if (!clear) Box(Modifier.pullUp(96.dp)) { PanelSection(null, list.needsYou, row = row) }
        else if (hasMoney) Box(Modifier.pullUp(96.dp)) { moneyCard() }
        NotificationPrompt(needed = nextReminder(notes, Instant.now(), ZoneId.systemDefault()) != null)
        BackupReminder(app, planner, today, onSettings)
        if (!clear && hasMoney) moneyCard()
        PanelSection("On your calendar", eventsOn(today, events)) { EventRow(app, it, today, today) }
        Habits(app, today, onEditActivity, onAllHabits)
        Lunch(app, planner, today, onOpen = { onLunch(today) })
        ComingUp(list.comingUp, onAdd = { onEditNote(null) }, onAllNotes, row)
    }
}

private fun underHeadline(list: TodayList, today: LocalDate): String {
    if (list.needsYou.isNotEmpty()) {
        return if (list.lateCount == 0) "Nothing is late" else if (list.lateCount == 1) "1 is late" else "${list.lateCount} are late"
    }
    val next = list.comingUp.firstOrNull() ?: return "Nothing coming up this week"
    return "Next: ${next.name}, ${if (next.date == today.plusDays(1)) "tomorrow" else next.date.format("EEEE")}"
}

/** A dated note with its icon on the left and its tick on the right. Ticking it off can be undone. */
@Composable
private fun ReminderRow(app: HearthApp, note: Note, today: LocalDate, onOpen: () -> Unit) {
    val late = note.dueDate != null && note.dueDate < today
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = onOpen).heightIn(min = 72.dp).padding(start = 16.dp, end = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        IconTile(R.drawable.ic_notebook_pen, NotesStyle)
        Column(Modifier.weight(1f)) {
            Text(note.title, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (late) lateLabel(note.dueDate, today) else dueLabel(note, today).orEmpty(),
                color = if (late) Chili else Muted, fontWeight = if (late) FontWeight.SemiBold else null, style = MaterialTheme.typography.bodySmall,
            )
        }
        RoundCheck(note.done, "Mark ${note.title} done", onChange = { app.finish(note) })
    }
}

/** An event from the phone's calendar. Tapping it opens the calendar app. */
@Composable
private fun EventRow(app: HearthApp, event: CalendarEvent, day: LocalDate, today: LocalDate) {
    val context = LocalContext.current
    fun open() {
        val intent = Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin.toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end.toEpochMilli())
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            app.error.value = "No app on this phone can open that event."
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open in your calendar", onClick = ::open).heightIn(min = 72.dp).padding(16.dp, 12.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        IconTile(R.drawable.ic_calendar, TodayStyle)
        Column(Modifier.weight(1f)) {
            Text(event.title, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val on = when (day) {
                today -> ""
                today.plusDays(1) -> "Tomorrow, "
                else -> "${day.format("EEE d MMM")}, "
            }
            Text((on + eventTime(event, day)).replaceFirstChar { it.uppercase() }, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        // The colour of the calendar it comes from.
        Box(Modifier.padding(end = 8.dp).size(10.dp).background(Color(event.color), CircleShape))
    }
}

/** What is left to pay and how the month is going. Tapping it opens Money. */
@Composable
private fun MoneyCard(data: MoneyData, toPay: StillToPay, titled: Boolean, onOpen: () -> Unit) {
    val month = data.entries.inMonth(YearMonth.from(data.today))
    val received = month.sumOf { it.income() }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        if (titled) SectionTitle("Money") { TextButton(onOpen) { Text("See all") } }
        Row(
            Modifier.fillMaxWidth().clip(PanelShape).background(MoneyStyle.color).clickable(onClick = onOpen).padding(16.dp).height(IntrinsicSize.Min),
            Arrangement.spacedBy(16.dp),
        ) {
            val varying = if (toPay.varying > 0) ", ${toPay.varying} varying" else ""
            Figure("Still to pay", toPay.paise, if (toPay.count == 0) "nothing due" else (if (toPay.count == 1) "1 bill" else "${toPay.count} bills") + varying)
            VerticalDivider(color = MoneyDark.copy(alpha = 0.25f))
            Figure("Spent in ${data.today.format("MMMM")}", month.sumOf { it.spend() }, if (received > 0) "${formatRupees(received)} received" else "nothing received yet")
        }
    }
}

@Composable
private fun RowScope.Figure(label: String, paise: Long, detail: String) {
    Column(Modifier.weight(1f)) {
        Text(label, color = OnHeader, style = MaterialTheme.typography.bodySmall)
        // A large amount gets smaller letters, so it stays on one line.
        val amount = formatRupees(paise)
        Text(amount, color = Ink, maxLines = 1, style = MaterialTheme.typography.titleLarge.copy(fontSize = if (amount.length > 10) 18.sp else 23.sp))
        Text(detail, color = OnHeader, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun BackupReminder(app: HearthApp, planner: LunchPlanner, today: LocalDate, onSettings: () -> Unit) {
    val lastExport by app.lastExport.collectAsStateWithLifecycle()
    val startedOn = planner.profile.createdAt.atZone(ZoneId.systemDefault()).toLocalDate()
    if (!isBackupDue(lastExport, startedOn, today)) return
    Panel(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("It's time to back up your data.", Modifier.weight(1f), color = Ink)
            TextButton(onSettings) { Text("Back up") }
        }
    }
}

/** Today's lunch in one small card. The switch for egg days is on the page it opens. */
@Composable
private fun Lunch(app: HearthApp, planner: LunchPlanner, today: LocalDate, onOpen: () -> Unit) {
    val main = planner.main(today)
    val sides = planner.sides(today)

    fun suggest() {
        val new = planner.suggest(today, exclude = setOfNotNull(main?.id))
        if (new.main == null) {
            app.message.value = Message("No other dish fits today")
            return
        }
        app.saveLunch(today, new.main, sides.ifEmpty { new.sides })
        app.message.value = Message("Lunch: ${new.main.name}") { app.saveLunch(today, main, sides) }
    }

    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        SectionTitle("Lunch") { TextButton(::suggest) { Text(if (main == null) "Suggest a dish" else "Suggest another") } }
        Row(
            Modifier.fillMaxWidth().clip(PanelShape).background(LeafBright).clickable(onClick = onOpen).height(IntrinsicSize.Min).heightIn(min = 96.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(16.dp)) {
                Text(main?.name ?: "Nothing planned yet", color = Ink, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 2)
                val with = if (sides.isEmpty()) "" else "with ${sides.joinToString { it.name }}, "
                val short = planner.profile.proteinTargetG - planner.protein(today)
                val goal = if (short > 0) ", $short g short of your goal" else ""
                Text(
                    if (main == null) "Tap to choose one" else "$with${planner.protein(today)} g protein$goal",
                    Modifier.padding(top = 2.dp), color = OnHeader, style = MaterialTheme.typography.bodySmall,
                )
            }
            FoodDrawing(hasEgg = main?.diet == Diet.EGG, Modifier.width(116.dp).fillMaxHeight())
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
private fun ComingUp(items: List<TodayItem>, onAdd: () -> Unit, onAll: () -> Unit, row: @Composable (TodayItem) -> Unit) {
    val seeAll = @Composable { TextButton(onAll) { Text("All notes") } }
    if (items.isEmpty()) {
        EmptySection("Coming up", "Nothing this week.", seeAll) { TextButton(onAdd) { Text("Add a reminder") } }
    }
    PanelSection("Coming up", items.take(8), seeAll, row = row)
}

@Composable
private fun EmptySection(
    title: String,
    message: String,
    action: @Composable () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        SectionTitle(title, action)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(message, color = Muted)
            extra()
        }
    }
}
