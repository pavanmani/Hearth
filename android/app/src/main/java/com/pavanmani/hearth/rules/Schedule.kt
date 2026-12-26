package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Recurring
import java.net.URLEncoder
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

// Ported from backend/Hearth.Api/Money/Schedule.cs, Autopost.cs and Rupees.cs. Keep them in step.
//
// Due dates are worked out, never stored: only what happened (an entry) is stored. So editing a bill
// moves its future dates and leaves its history where it was.

/** The first three come from the entry that settled the date; the rest come from the calendar. */
enum class BillStatus {
    PAID, UNCONFIRMED, SKIPPED, OVERDUE, DUE, UPCOMING;

    val isSettled get() = this == PAID || this == UNCONFIRMED || this == SKIPPED
}

/** One due date of a recurring item, with the entry that settled it, if any. */
data class Occurrence(val item: Recurring, val dueDate: LocalDate, val status: BillStatus, val entry: Entry?)

/**
 * The due dates up to and including [to]. Each is counted from the first one, so a bill
 * due on the 31st falls on 28 February and goes back to the 31st in March.
 */
fun Recurring.dueDates(to: LocalDate): List<LocalDate> {
    if (!active) return emptyList()
    val last = minOf(to, endsOn ?: to)
    val every = everyMonths?.toLong() ?: return listOf(firstDue).filter { it <= last }
    // A sequence makes dates one at a time, and takeWhile stops it.
    return generateSequence(0L) { it + every }.map(firstDue::plusMonths).takeWhile { it <= last }.toList()
}

fun Recurring.isDueOn(date: LocalDate): Boolean = date in copy(active = true).dueDates(date)

/**
 * Every due date up to [to], oldest first. Unsettled dates from before the item was added ([startsOn])
 * are left out rather than shown as overdue. An entry on a date that is no longer a due date is kept.
 */
fun occurrences(
    items: List<Recurring>,
    entries: List<Entry>,
    to: LocalDate,
    today: LocalDate,
    startsOn: (Recurring) -> LocalDate,
): List<Occurrence> {
    val entriesByItem = entries.filter { it.recurringId != null && it.dueDate != null }.groupBy { it.recurringId }
    return items.flatMap { item ->
        val settled = entriesByItem[item.id].orEmpty()
            .filter { it.dueDate!! <= to }
            .map { Occurrence(item, it.dueDate!!, statusOf(it), it) }
        val settledDates = settled.map { it.dueDate }.toSet()
        val open = item.dueDates(to)
            .filter { it !in settledDates && it >= startsOn(item) }
            .map { Occurrence(item, it, statusOn(it, item, today), entry = null) }
        settled + open
    }.sortedWith(compareBy({ it.dueDate }, { it.item.name }))
}

private fun statusOf(entry: Entry) = when (entry.status) {
    EntryStatus.CONFIRMED -> BillStatus.PAID
    EntryStatus.UNCONFIRMED -> BillStatus.UNCONFIRMED
    EntryStatus.SKIPPED -> BillStatus.SKIPPED
}

private fun statusOn(date: LocalDate, item: Recurring, today: LocalDate) = when {
    date < today -> BillStatus.OVERDUE
    date <= today.plusDays(item.remindDays.toLong()) -> BillStatus.DUE
    else -> BillStatus.UPCOMING
}

/** The sections of the Bills screen. */
data class BillGroups(
    val overdue: List<Occurrence>,
    val unconfirmed: List<Occurrence>,
    val thisWeek: List<Occurrence>,
    val laterThisMonth: List<Occurrence>,
    val nextMonth: List<Occurrence>,
    /** Paid or skipped in the last 30 days, newest first. */
    val paidRecently: List<Occurrence>,
)

fun groupBills(all: List<Occurrence>, today: LocalDate): BillGroups {
    val weekEnd = today.plusDays(6)
    val monthEnd = YearMonth.from(today).atEndOfMonth()
    val nextMonthEnd = YearMonth.from(today).plusMonths(1).atEndOfMonth()
    val open = all.filter { it.status == BillStatus.DUE || it.status == BillStatus.UPCOMING }
    val later = open.filter { it.dueDate > weekEnd }
    fun settledOn(bill: Occurrence) = bill.entry?.date ?: bill.dueDate
    return BillGroups(
        overdue = all.filter { it.status == BillStatus.OVERDUE },
        unconfirmed = all.filter { it.status == BillStatus.UNCONFIRMED },
        thisWeek = open.filter { it.dueDate <= weekEnd },
        laterThisMonth = later.filter { it.dueDate <= monthEnd },
        nextMonth = later.filter { it.dueDate > monthEnd && it.dueDate <= nextMonthEnd },
        paidRecently = all
            .filter { it.status == BillStatus.PAID || it.status == BillStatus.SKIPPED }
            .filter { settledOn(it) in today.minusDays(30)..today }
            .sortedByDescending(::settledOn),
    )
}

/** What needs you: overdue, still unconfirmed 3 days after its date, or inside its reminder days. */
fun needsAttention(all: List<Occurrence>, today: LocalDate): List<Occurrence> =
    all.filter { it.status == BillStatus.OVERDUE } +
        all.filter { it.status == BillStatus.UNCONFIRMED && it.dueDate <= today.minusDays(3) } +
        all.filter { it.status == BillStatus.DUE }

/** The due dates that Today and the widget need: up to [atLeast], or further for the bill with the earliest reminder. */
fun billsNear(
    items: List<Recurring>,
    entries: List<Entry>,
    today: LocalDate,
    startsOn: (Recurring) -> LocalDate,
    atLeast: LocalDate = today,
): List<Occurrence> {
    val furthest = today.plusDays((items.maxOfOrNull { it.remindDays } ?: 0).toLong())
    return occurrences(items, entries, maxOf(furthest, atLeast), today, startsOn)
}

data class MonthTotals(
    val toPayPaise: Long,
    /** Unpaid items whose amount varies. They are counted, not guessed. */
    val varyingUnpaid: Int,
    val paidPaise: Long,
    val incomeExpectedPaise: Long,
    val incomeReceivedPaise: Long,
)

/** Totals for the occurrences due in one month. */
fun monthTotals(inMonth: List<Occurrence>): MonthTotals {
    val (income, out) = inMonth.filter { it.status != BillStatus.SKIPPED }.partition { it.item.type == EntryType.INCOME }
    fun settled(list: List<Occurrence>) = list.sumOf { it.entry?.amountPaise ?: 0 }
    fun expected(list: List<Occurrence>) = list.filter { it.entry == null }.sumOf { it.item.amountPaise ?: 0 }
    return MonthTotals(
        toPayPaise = expected(out),
        varyingUnpaid = out.count { it.entry == null && it.item.amountPaise == null },
        paidPaise = settled(out),
        incomeExpectedPaise = expected(income),
        incomeReceivedPaise = settled(income),
    )
}

/** Autopay dates up to today that have no entry yet. */
fun dueForAutopost(
    items: List<Recurring>,
    entries: List<Entry>,
    today: LocalDate,
    startsOn: (Recurring) -> LocalDate,
): List<Occurrence> =
    occurrences(items.filter { it.autopay && it.active }, entries, today, today, startsOn).filter { it.entry == null }

/** The entry that settles one due date. */
fun entryFor(item: Recurring, dueDate: LocalDate, amountPaise: Long, status: EntryStatus, date: LocalDate = dueDate) = Entry(
    date = date,
    type = item.type,
    amountPaise = amountPaise,
    accountId = item.accountId,
    toAccountId = item.toAccountId,
    holdingId = item.holdingId,
    categoryId = item.categoryId,
    tags = item.tags,
    payee = item.name,
    recurringId = item.id,
    dueDate = dueDate,
    status = status,
)

private val DAY = DateTimeFormatter.ofPattern("yyyyMMdd")

/** A Google Calendar "create event" link that repeats like the item. */
fun recurringCalendarUrl(item: Recurring): String {
    val details = listOfNotNull(item.amountPaise?.let(::formatRupees) ?: "Amount varies", item.notes, item.link)
    val url = googleCalendarUrl(item.name, item.firstDue, details = details.joinToString("\n"))
    val rule = repeatRule(item) ?: return url
    return url + "&recur=" + URLEncoder.encode(rule, "UTF-8")
}

/**
 * How a calendar should repeat it. A plain "day 31" would skip short months, where Hearth uses the
 * month's last day. So -1 means the last day, and "30,-1 with BYSETPOS=1" means the 30th or the last day.
 */
fun repeatRule(item: Recurring): String? {
    val every = item.everyMonths ?: return null
    val day = item.firstDue.dayOfMonth
    val parts = buildList {
        if (every == 12) {
            add("FREQ=YEARLY")
        } else {
            add("FREQ=MONTHLY")
            if (every > 1) add("INTERVAL=$every")
            if (day == 31) add("BYMONTHDAY=-1") else if (day > 28) add("BYMONTHDAY=$day,-1;BYSETPOS=1")
        }
        item.endsOn?.let { add("UNTIL=${it.format(DAY)}") }
    }
    return "RRULE:" + parts.joinToString(";")
}
