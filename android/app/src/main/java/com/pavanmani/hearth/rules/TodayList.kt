package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Note
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** One line on Today: a bill or a reminder. "Sealed" means these two are the only kinds there are. */
sealed interface TodayItem {
    val date: LocalDate

    data class Bill(val bill: Occurrence) : TodayItem {
        override val date get() = bill.dueDate
    }

    data class Reminder(val note: Note, override val date: LocalDate) : TodayItem
}

/** @param lateCount how many of [needsYou] are late. */
data class TodayList(val needsYou: List<TodayItem>, val lateCount: Int, val comingUp: List<TodayItem>)

/**
 * Bills and reminders in one list: late ones first, then today's. [TodayList.comingUp] has the bills
 * inside their reminder days and the reminders of the next 7 days.
 *
 * @param bills every due date worth showing, for example from needsAttention.
 */
fun todayList(bills: List<Occurrence>, notes: List<Note>, today: LocalDate): TodayList {
    val groups = groupNotes(notes, today)
    val reminders = (groups.overdue + groups.today + groups.upcoming).map { TodayItem.Reminder(it, it.dueDate!!) }
    val attention = needsAttention(bills, today)

    fun isLate(item: TodayItem) = when (item) {
        is TodayItem.Bill -> item.bill.status == BillStatus.OVERDUE
        is TodayItem.Reminder -> item.date < today
    }

    // Bills have no time, so they come before the day's reminders.
    fun time(item: TodayItem) = when (item) {
        is TodayItem.Bill -> LocalTime.MIN
        is TodayItem.Reminder -> item.note.dueTime ?: LocalTime.MAX
    }

    val all = (attention.map { TodayItem.Bill(it) } + reminders).sortedWith(compareBy({ !isLate(it) }, { it.date }, ::time))
    val (now, later) = all.partition { it.date <= today }
    return TodayList(now, now.count(::isLate), later)
}

/** @param varying unpaid items whose amount isn't known yet. */
data class StillToPay(val paise: Long, val count: Int, val varying: Int)

/** Everything unpaid up to the end of this month, including late bills from earlier months. */
fun stillToPay(all: List<Occurrence>, today: LocalDate): StillToPay {
    val monthEnd = YearMonth.from(today).atEndOfMonth()
    val open = all.filter { it.entry == null && it.item.type != EntryType.INCOME && it.dueDate <= monthEnd }
    return StillToPay(open.sumOf { it.item.amountPaise ?: 0 }, open.size, open.count { it.item.amountPaise == null })
}
