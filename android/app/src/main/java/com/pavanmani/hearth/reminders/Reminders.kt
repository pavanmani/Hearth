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
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.rules.nextReminder
import com.pavanmani.hearth.rules.remindersDue
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CHANNEL = "reminders"
private const val LAST_CHECK = "last_check"
private const val ACTION_DONE = "com.pavanmani.hearth.DONE"
private const val NOTE_ID = "note_id"

/**
 * Shows notes as notifications when they come due.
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
    }

    /** Shows whatever came due since the last check, and sets the alarm for the next reminder. */
    suspend fun check() = oneAtATime.withLock {
        val notes = app.store.notes.first()
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        // If the clock was moved back, start again from now.
        val since = Instant.ofEpochMilli(preferences.getLong(LAST_CHECK, now.toEpochMilli())).coerceAtMost(now)

        remindersDue(notes, since, now, zone).forEach(::show)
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
        val next = nextReminder(notes, now, zone)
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
                app.reminders.check()
            } finally {
                pending.finish()
            }
        }
    }
}
