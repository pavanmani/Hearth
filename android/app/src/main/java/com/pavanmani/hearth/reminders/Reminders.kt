package com.pavanmani.hearth.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.MainActivity
import com.pavanmani.hearth.Place
import com.pavanmani.hearth.R
import com.pavanmani.hearth.data.startsOn
import com.pavanmani.hearth.intent
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.rules.DEFAULT_MONEY_REMINDER_TIME
import com.pavanmani.hearth.rules.isMoneyReminderDue
import com.pavanmani.hearth.rules.moneyReminderText
import com.pavanmani.hearth.rules.nextMoneyReminder
import com.pavanmani.hearth.rules.nextReminder
import com.pavanmani.hearth.rules.occurrences
import com.pavanmani.hearth.rules.remindersDue
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CHANNEL = "reminders"
private const val LAST_CHECK = "last_check"
private const val ACTION_DONE = "com.pavanmani.hearth.DONE"
private const val NOTE_ID = "note_id"
private const val MONEY_CHANNEL = "money"
private const val MONEY_TIME = "money_time"

/**
 * Shows notes as notifications when they come due, and a nightly reminder to log the day's money.
 *
 * Android's alarm clock wakes the app at the right moment, even when it is closed. We only ever set
 * one alarm, for the next reminder; when it goes off we show what is due and set the following one.
 */
class Reminders(private val app: HearthApp) {
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val preferences = app.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val oneAtATime = Mutex()

    init {
        // A channel is a kind of notification that you can mute or change in the phone's settings.
        val channel = NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Notes with a date"
        notifications.createNotificationChannel(channel)
        val money = NotificationChannel(MONEY_CHANNEL, "Nightly money reminder", NotificationManager.IMPORTANCE_DEFAULT)
        notifications.createNotificationChannel(money)
    }

    /** When the nightly money reminder goes off, or null when it's switched off. A setting of this phone, not part of your data. */
    val moneyTime = MutableStateFlow(readMoneyTime())

    private fun readMoneyTime(): LocalTime? {
        val saved = preferences.getString(MONEY_TIME, null) ?: return DEFAULT_MONEY_REMINDER_TIME
        return if (saved == "off") null else LocalTime.parse(saved)
    }

    suspend fun setMoneyTime(time: LocalTime?) {
        check() // so a time that already passed today waits until tomorrow
        preferences.edit { putString(MONEY_TIME, time?.toString() ?: "off") }
        moneyTime.value = time
        check()
    }

    /** Shows whatever came due since the last check, and sets the alarm for whichever reminder is next. */
    suspend fun check() = oneAtATime.withLock {
        val notes = app.store.notes.first()
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        // If the clock was moved back, start again from now.
        val since = Instant.ofEpochMilli(preferences.getLong(LAST_CHECK, now.toEpochMilli())).coerceAtMost(now)

        // Nothing to remind you of until you have added an account.
        val moneyAt = moneyTime.value.takeIf { app.store.money.accounts.first().isNotEmpty() }

        remindersDue(notes, since, now, zone).forEach(::show)
        if (moneyAt != null && isMoneyReminderDue(moneyAt, since, now, zone)) showMoney(LocalDate.now())
        preferences.edit { putLong(LAST_CHECK, now.toEpochMilli()) }

        // Take away notifications for notes that were finished or deleted in the app.
        val open = notes.filter { !it.done }.map { it.id }.toSet()
        for (shown in notifications.activeNotifications) {
            val id = shown.tag ?: continue
            if (id !in open) notifications.cancel(id, 0)
        }

        val alarm = PendingIntent.getBroadcast(
            app, 0, Intent(app, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        // The widget says "today", so it has to change at midnight.
        val midnight = if (app.widget.isPlaced()) LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant() else null
        val next = listOfNotNull(nextReminder(notes, now, zone), moneyAt?.let { nextMoneyReminder(it, now, zone) }, midnight).minOrNull()
        if (next == null) {
            alarms.cancel(alarm)
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), alarm)
        }
    }

    private fun show(note: Note) {
        if (!canNotify(app)) return
        // Request codes keep one note's buttons apart from another's.
        val code = note.id.hashCode()
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val done = PendingIntent.getBroadcast(
            app, code,
            Intent(app, ReminderReceiver::class.java).setAction(ACTION_DONE).putExtra(NOTE_ID, note.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notebook_pen)
            .setColor(app.getColor(R.color.leaf))
            .setContentTitle(note.title)
            .setContentText(note.body)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Mark done", done)
            .build()
        notifications.notify(note.id, 0, notification)
    }

    private suspend fun showMoney(today: LocalDate) {
        if (!canNotify(app)) return
        val money = app.store.money
        val entries = money.entries.first()
        val tomorrow = today.plusDays(1)
        val text = moneyReminderText(entries, occurrences(money.recurring.first(), entries, tomorrow, today, ::startsOn), today)
        val open = PendingIntent.getActivity(
            app, 1, // apart from the notes' request code
            Place.Money.intent(app),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(app, MONEY_CHANNEL)
            .setSmallIcon(R.drawable.ic_wallet)
            .setColor(app.getColor(R.color.leaf))
            .setContentTitle("Settle today's money")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)) // shows long text in full
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        notifications.notify(0, notification)
    }
}

/** False until you allow notifications, or if you turn them off in the phone's settings. */
fun canNotify(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

/**
 * Android calls this when the alarm goes off, when "Mark done" is tapped, and after a restart,
 * an app update or a clock change, because those can lose the alarm or make it wrong.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as HearthApp
        val noteId = intent.getStringExtra(NOTE_ID).takeIf { intent.action == ACTION_DONE }
        val pending = goAsync() // keeps the app awake until finish()
        app.change {
            try {
                if (noteId != null) app.store.finishNote(noteId)
                app.enterAutopay()
                app.reminders.check()
                app.widget.refresh()
            } finally {
                pending.finish()
            }
        }
    }
}
