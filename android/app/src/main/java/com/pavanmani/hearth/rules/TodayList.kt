package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Note
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** One line on Today. "Sealed" means the kinds listed here are the only ones there are. */
sealed interface TodayItem {
    val date: LocalDate

    data class Bill(val bill: Occurrence) : TodayItem {
        override val date get() = bill.dueDate
    }

    data class Reminder(val note: Note, override val date: LocalDate) : TodayItem

    /** From the phone's calendar. It never "needs you", because there is nothing to tick off. */
    data class Event(val event: CalendarEvent) : TodayItem {
        override val date get() = event.firstDay
    }

    val name get() = when (this) {
        is Bill -> bill.item.name
        is Reminder -> note.title
        is Event -> event.title
    }
}

/** @param lateCount how many of [needsYou] are late. */
data class TodayList(val needsYou: List<TodayItem>, val lateCount: Int, val comingUp: List<TodayItem>)

/**
 * Bills and reminders in one list: late ones first, then today's. [TodayList.comingUp] has the bills
 * inside their reminder days and the reminders and events of the next 7 days.
 *
 * @param bills every due date worth showing, for example from needsAttention.
 */
fun todayList(bills: List<Occurrence>, notes: List<Note>, today: LocalDate, events: List<CalendarEvent> = emptyList()): TodayList {
    val groups = groupNotes(notes, today)
    val reminders = (groups.overdue + groups.today + groups.upcoming).map { TodayItem.Reminder(it, it.dueDate!!) }
    val attention = needsAttention(bills, today)

    fun isLate(item: TodayItem) = when (item) {
        is TodayItem.Bill -> item.bill.status == BillStatus.OVERDUE
        is TodayItem.Reminder -> item.date < today
        is TodayItem.Event -> false
    }

    // Bills have no time, so they come before the day's reminders.
    fun time(item: TodayItem) = when (item) {
        is TodayItem.Bill -> LocalTime.MIN
        is TodayItem.Reminder -> item.note.dueTime ?: LocalTime.MAX
        is TodayItem.Event -> item.event.startTime ?: LocalTime.MIN
    }

    val nextEvents = events.filter { it.firstDay in today.plusDays(1)..today.plusDays(7) }.map { TodayItem.Event(it) }
    val all = (attention.map { TodayItem.Bill(it) } + reminders + nextEvents).sortedWith(compareBy({ !isLate(it) }, { it.date }, ::time))
    val (now, later) = all.partition { it.date <= today }
    return TodayList(now, now.count(::isLate), later)
}

/** The line at the top of Today and of the widget. */
fun headline(count: Int) = when (count) {
    0 -> "All clear for today"
    1 -> "1 thing needs you"
    else -> "$count things need you"
}

/** @param varying unpaid items whose amount isn't known yet. */
data class StillToPay(val paise: Long, val count: Int, val varying: Int)

/** Everything unpaid up to the end of this month, including late bills from earlier months. */
fun stillToPay(all: List<Occurrence>, today: LocalDate): StillToPay {
    val monthEnd = YearMonth.from(today).atEndOfMonth()
    val open = all.filter { it.entry == null && it.item.type != EntryType.INCOME && it.dueDate <= monthEnd }
    return StillToPay(open.sumOf { it.item.amountPaise ?: 0 }, open.size, open.count { it.item.amountPaise == null })
}
