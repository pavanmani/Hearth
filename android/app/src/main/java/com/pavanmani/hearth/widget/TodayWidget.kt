package com.pavanmani.hearth.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Place
import com.pavanmani.hearth.R
import com.pavanmani.hearth.data.startsOn
import com.pavanmani.hearth.intent
import com.pavanmani.hearth.money.dueText
import com.pavanmani.hearth.notes.dueLabel
import com.pavanmani.hearth.rules.BillStatus
import com.pavanmani.hearth.rules.TodayItem
import com.pavanmani.hearth.rules.TodayList
import com.pavanmani.hearth.rules.billsNear
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.headline
import com.pavanmani.hearth.rules.todayList
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.TodayStyle
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.lateLabel
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** What the widget draws. */
private class WidgetContent(val list: TodayList, val today: LocalDate, val showAmounts: Boolean)

/**
 * The home screen widget. It is drawn by the launcher, not by our app, so it uses Glance: the same way
 * of writing as Compose, but with its own small set of parts (GlanceModifier, and Row, Text from androidx.glance).
 */
class TodayWidget : GlanceAppWidget() {
    // One layout for each size; Android picks the biggest that fits.
    override val sizeMode = SizeMode.Responsive(ROWS.keys)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as HearthApp
        val money = app.store.money
        val content = combine(app.store.notes, money.recurring, money.entries, app.widget.showAmounts) { notes, recurring, entries, amounts ->
            val today = LocalDate.now()
            WidgetContent(todayList(billsNear(recurring, entries, today, ::startsOn), notes, today), today, amounts)
        }
        val first = content.first()
        provideContent {
            val now by content.collectAsState(first)
            Draw(context, now)
        }
    }

    @Composable
    private fun Draw(context: Context, content: WidgetContent) {
        val rows = ROWS[LocalSize.current] ?: 0
        val items = content.list.needsYou
        Column(
            GlanceModifier.fillMaxSize().background(TodayStyle.header).cornerRadius(28.dp).padding(14.dp)
                .clickable(actionStartActivity(Place.Today.intent(context))),
            verticalAlignment = if (rows == 0) Alignment.CenterVertically else Alignment.Top,
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight().padding(start = 4.dp)) {
                    Text(headline(items.size), style = words(Ink, 18, FontWeight.Bold), maxLines = 2)
                    if (rows > 0) Text(content.today.format("EEEE, d MMMM"), style = words(Muted, 13), maxLines = 1)
                }
                Box(
                    GlanceModifier.size(48.dp).background(Leaf).cornerRadius(24.dp).clickable(actionStartActivity(Place.NewSpend.intent(context))),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(ImageProvider(R.drawable.ic_plus), "Add a spend", GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(ColorProvider(Color.White)))
                }
            }
            if (rows > 0) {
                // The last line says how many didn't fit.
                val shown = if (items.size > rows) items.take(rows - 1) else items
                for (item in shown) Line(context, item, content)
                if (items.size > shown.size) {
                    Text("and ${items.size - shown.size} more", GlanceModifier.padding(start = 4.dp, top = 8.dp), style = words(Muted, 13))
                } else if (items.isEmpty()) {
                    val next = content.list.comingUp.firstOrNull()
                    val text = next?.let { "Next: ${it.name}, ${it.date.format("EEEE")}" } ?: "Nothing coming up this week"
                    Text(text, GlanceModifier.padding(start = 4.dp, top = 8.dp), style = words(Muted, 14), maxLines = 2)
                }
            }
        }
    }

    @Composable
    private fun Line(context: Context, item: TodayItem, content: WidgetContent) {
        val late = item.date < content.today
        val (detail, place) = when (item) {
            is TodayItem.Bill -> {
                val amount = item.bill.item.amountPaise?.takeIf { content.showAmounts }?.let { ", ${formatRupees(it)}" }.orEmpty()
                val due = if (item.bill.status == BillStatus.UNCONFIRMED) "To confirm" else dueText(item.bill, content.today)
                due + amount to Place.Bills
            }
            is TodayItem.Reminder ->
                (if (late) lateLabel(item.date, content.today) else dueLabel(item.note, content.today).orEmpty()) to Place.Reminder(item.note.id)
            is TodayItem.Event -> return // events never need you
        }
        Row(
            GlanceModifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp).clickable(actionStartActivity(place.intent(context))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(item.name, GlanceModifier.defaultWeight(), style = words(Ink, 15, FontWeight.Medium), maxLines = 1)
            Text(detail, GlanceModifier.padding(start = 8.dp), style = words(if (late) Chili else Muted, 13, if (late) FontWeight.Medium else FontWeight.Normal), maxLines = 1)
        }
    }

    private fun words(color: Color, size: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = weight)

    private companion object {
        /** How many lines fit under the headline at each size. */
        val ROWS = mapOf(
            DpSize(110.dp, 48.dp) to 0,
            DpSize(180.dp, 135.dp) to 2,
            DpSize(180.dp, 165.dp) to 3,
            DpSize(180.dp, 195.dp) to 4,
            DpSize(180.dp, 255.dp) to 6,
        )
    }
}

/** Android calls this when a widget is added, resized or has to be drawn again. */
class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TodayWidget()

    /** The first widget was added: set the alarm that changes it at midnight. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val app = context.applicationContext as HearthApp
        app.change { app.reminders.check() }
    }
}

/** What the rest of the app can do with the widget. The setting belongs to this phone, so it isn't in backups. */
class WidgetSettings(private val app: Context) {
    private val preferences = app.getSharedPreferences("widget", Context.MODE_PRIVATE)

    /** Off at first, because anyone can see your home screen. */
    val showAmounts = MutableStateFlow(preferences.getBoolean("show_amounts", false))

    suspend fun setShowAmounts(show: Boolean) {
        preferences.edit { putBoolean("show_amounts", show) }
        showAmounts.value = show
        refresh()
    }

    suspend fun refresh() = TodayWidget().updateAll(app)

    suspend fun isPlaced(): Boolean = GlanceAppWidgetManager(app).getGlanceIds(TodayWidget::class.java).isNotEmpty()

    /** Asks the home screen to add the widget. False if it can't. */
    suspend fun add(): Boolean = GlanceAppWidgetManager(app).requestPinGlanceAppWidget(TodayWidgetReceiver::class.java)
}
