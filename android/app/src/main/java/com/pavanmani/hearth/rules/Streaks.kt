package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.ActivityKind
import com.pavanmani.hearth.model.ActivityLog
import java.time.LocalDate
import java.time.ZoneId

// Ported from frontend/src/features/tracker/streaks.ts. Keep the two in step.

enum class DayStatus { DONE, PARTIAL, MISSED, PENDING, REST }

fun Activity.isScheduledOn(date: LocalDate): Boolean = date.weekday() in weekdays

fun Activity.isComplete(log: ActivityLog?): Boolean = when {
    log == null -> false
    kind == ActivityKind.CHECKBOX -> log.done
    else -> log.minutes >= (targetMinutes ?: 1)
}

/** Local calendar day the habit was created, so earlier days don't count as missed. */
private fun Activity.startDate(): LocalDate? = createdAt?.atZone(ZoneId.systemDefault())?.toLocalDate()

fun Activity.statusOn(date: LocalDate, log: ActivityLog?, today: LocalDate): DayStatus {
    if (isComplete(log)) return DayStatus.DONE
    val start = startDate()
    if (!isScheduledOn(date) || (start != null && date < start)) return DayStatus.REST
    if (date == today) return DayStatus.PENDING
    val someTimeLogged = kind == ActivityKind.TIMED && log != null && log.minutes > 0
    return if (someTimeLogged) DayStatus.PARTIAL else DayStatus.MISSED
}

/**
 * Consecutive scheduled days completed, counting back from today.
 * Rest days are skipped; an unfinished today does not break the streak yet.
 */
fun Activity.currentStreak(
    logsByDate: Map<LocalDate, ActivityLog>,
    today: LocalDate,
    maxDays: Int = 366,
): Int {
    val start = startDate()
    var streak = 0
    for (daysAgo in 0 until maxDays) {
        val date = today.minusDays(daysAgo.toLong())
        val log = logsByDate[date]
        if (start != null && date < start && log == null) break
        if (isComplete(log)) {
            streak++
        } else if (isScheduledOn(date) && date != today) {
            break
        }
    }
    return streak
}

/** The last [count] days, oldest first, ending today. */
fun lastDays(today: LocalDate, count: Int = 7): List<LocalDate> =
    List(count) { today.minusDays((count - 1 - it).toLong()) }
