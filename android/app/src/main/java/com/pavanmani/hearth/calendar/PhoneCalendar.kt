package com.pavanmani.hearth.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import androidx.core.content.edit
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.rules.CalendarEvent
import com.pavanmani.hearth.rules.calendarEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

val CALENDAR_PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

/** One calendar on the phone, such as your own Google calendar or a shared one. */
data class CalendarInfo(val id: Long, val name: String, val account: String, val canEdit: Boolean, val isPrimary: Boolean)

/**
 * @param show whether Today shows events.
 * @param chosen the calendars to show, or null until you choose: then the ones you can edit.
 * @param writeTo where reminders are copied, or null for your main calendar.
 */
data class CalendarSettings(val show: Boolean, val chosen: Set<Long>?, val writeTo: Long?)

/**
 * Reads and writes the calendar that Android keeps on the phone for every app. Google Calendar syncs
 * it in the background, so Hearth itself never goes online.
 *
 * A "content resolver" is how one app asks another for data: a query with columns, like a database.
 * These settings and links belong to this phone, so they aren't part of backups.
 */
class PhoneCalendar(private val app: Context) {
    private val resolver = app.contentResolver
    private val preferences = app.getSharedPreferences("calendar", Context.MODE_PRIVATE)
    private val oneAtATime = Mutex()

    val settings = MutableStateFlow(readSettings())

    private fun readSettings() = CalendarSettings(
        show = preferences.getBoolean("show", false),
        chosen = preferences.getStringSet("chosen", null)?.map { it.toLong() }?.toSet(),
        writeTo = preferences.getLong("write_to", -1).takeIf { it >= 0 },
    )

    fun save(new: CalendarSettings) {
        preferences.edit {
            putBoolean("show", new.show)
            if (new.chosen != null) putStringSet("chosen", new.chosen.map { it.toString() }.toSet())
            putLong("write_to", new.writeTo ?: -1)
        }
        settings.value = new
    }

    fun canRead() = allowed(Manifest.permission.READ_CALENDAR)
    fun canWrite() = canRead() && allowed(Manifest.permission.WRITE_CALENDAR)
    private fun allowed(permission: String) = app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Every calendar synced to the phone, the main one first. */
    suspend fun calendars(): List<CalendarInfo> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        val columns = arrayOf(
            Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.CALENDAR_ACCESS_LEVEL, Calendars.IS_PRIMARY,
        )
        resolver.query(Calendars.CONTENT_URI, columns, null, null, null).rows {
            CalendarInfo(
                it.getLong(0), it.getString(1) ?: "Calendar", it.getString(2).orEmpty(),
                canEdit = it.getInt(3) >= Calendars.CAL_ACCESS_CONTRIBUTOR, isPrimary = it.getInt(4) == 1,
            )
        }.sortedWith(compareBy({ !it.isPrimary }, { !it.canEdit }, { it.name }))
    }

    /** Your events from [from] to [to], sent again whenever a calendar changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun events(from: LocalDate, to: LocalDate): Flow<List<CalendarEvent>> = settings.flatMapLatest { chosen ->
        if (!chosen.show || !canRead()) flowOf(emptyList())
        else changes().map { readEvents(from, to, chosen.chosen) }.flowOn(Dispatchers.IO)
    }

    /** Sends something now, and each time any app changes the calendar. */
    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    private suspend fun readEvents(from: LocalDate, to: LocalDate, chosen: Set<Long>?): List<CalendarEvent> {
        val shown = chosen ?: calendars().filter { it.canEdit }.map { it.id }.toSet()
        val ours = links().values.map { it.eventId }.toSet() // already on Today as reminders
        val zone = ZoneId.systemDefault()
        // "Instances" has one row for each time a repeating event happens. A day either side covers all time zones.
        val range = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            ContentUris.appendId(it, to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli())
        }.build()
        val columns = arrayOf(
            Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY,
            Instances.DISPLAY_COLOR, Instances.CALENDAR_ID, Instances.SELF_ATTENDEE_STATUS, Instances.STATUS,
        )
        return resolver.query(range, columns, null, null, null).rows {
            val skip = it.getLong(6) !in shown || it.getLong(0) in ours ||
                it.getInt(7) == Attendees.ATTENDEE_STATUS_DECLINED || (!it.isNull(8) && it.getInt(8) == Events.STATUS_CANCELED)
            if (skip) null else calendarEvent(
                it.getLong(0), it.getString(1)?.ifBlank { null } ?: "No title",
                Instant.ofEpochMilli(it.getLong(2)), Instant.ofEpochMilli(it.getLong(3)), it.getInt(4) == 1, it.getInt(5), zone,
            )
        }.filterNotNull().filter { it.lastDay >= from && it.firstDay <= to }
    }

    // ---- Copying reminders to the calendar

    /** The event made for one reminder, and what we last wrote in it. */
    private data class Link(val eventId: Long, val written: Int, val title: String)

    private fun links(): Map<String, Link> = preferences.all.mapNotNull { (key, value) ->
        if (!key.startsWith(LINK)) return@mapNotNull null
        val (id, written, title) = (value as String).split("|", limit = 3)
        key.removePrefix(LINK) to Link(id.toLong(), written.toInt(), title)
    }.toMap()

    /** Where reminders go: the calendar you chose, or your main one. */
    suspend fun reminderCalendar(): CalendarInfo? {
        val editable = calendars().filter { it.canEdit }
        return editable.find { it.id == settings.value.writeTo } ?: editable.firstOrNull()
    }

    /**
     * Makes the calendar match the reminders: adds and changes events, and removes the ones whose
     * reminder was deleted or switched off. It only ever touches events that Hearth made.
     */
    suspend fun copyReminders(notes: List<Note>) = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            if (!canWrite()) return@withContext
            val links = links()
            val wanted = notes.filter { it.inCalendar && it.dueDate != null }
            for ((noteId, link) in links - wanted.map { it.id }.toSet()) {
                resolver.delete(Events.CONTENT_URI, OURS, ours(noteId, link))
                preferences.edit { remove(LINK + noteId) }
            }
            for (note in wanted) {
                val link = links[note.id]
                val values = eventFor(note)
                val written = listOf(note.title, note.body, note.dueDate, note.dueTime).hashCode()
                if (link?.written == written) continue
                val changed = if (link == null) 0 else resolver.update(Events.CONTENT_URI, values, OURS, ours(note.id, link))
                val eventId = if (changed > 0) link!!.eventId else {
                    values.put(Events.CALENDAR_ID, reminderCalendar()?.id ?: return@withContext)
                    resolver.insert(Events.CONTENT_URI, values)?.lastPathSegment?.toLongOrNull() ?: continue
                }
                preferences.edit { putString(LINK + note.id, "$eventId|$written|${note.title}") }
            }
        }
    }

    private fun ours(noteId: String, link: Link) = arrayOf(link.eventId.toString(), marker(noteId), link.title)

    private fun eventFor(note: Note) = ContentValues().apply {
        val date = note.dueDate!!
        val time = note.dueTime
        val zone = if (time == null) ZoneOffset.UTC else ZoneId.systemDefault()
        val start = date.atTime(time ?: LocalTime.MIDNIGHT).atZone(zone)
        val end = if (time == null) start.plusDays(1) else start.plusMinutes(30)
        put(Events.TITLE, note.title)
        put(Events.DESCRIPTION, note.body)
        put(Events.DTSTART, start.toInstant().toEpochMilli())
        put(Events.DTEND, end.toInstant().toEpochMilli())
        put(Events.ALL_DAY, if (time == null) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (time == null) "UTC" else zone.id)
        put(Events.CUSTOM_APP_PACKAGE, app.packageName)
        put(Events.CUSTOM_APP_URI, marker(note.id))
    }

    private fun marker(noteId: String) = "hearth:reminder/$noteId"

    /** Runs [read] on every row, then closes the result. */
    private fun <T> Cursor?.rows(read: (Cursor) -> T): List<T> = this?.use { cursor ->
        buildList { while (cursor.moveToNext()) add(read(cursor)) }
    }.orEmpty()

    private companion object {
        const val LINK = "note_"

        // An id alone isn't enough: if the calendar was reset, the same id could be someone else's event.
        const val OURS = "${Events._ID} = ? AND (${Events.CUSTOM_APP_URI} = ? OR ${Events.TITLE} = ?)"
    }
}
