package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** When the nightly money reminder goes off, unless you choose another time. */
val DEFAULT_MONEY_REMINDER_TIME: LocalTime = LocalTime.of(21, 30)

/** True when today's [time] came after [since], up to and including [now]. A night the phone was off is not made up for. */
fun isMoneyReminderDue(time: LocalTime, since: Instant, now: Instant, zone: ZoneId): Boolean {
    val tonight = now.atZone(zone).toLocalDate().atTime(time).atZone(zone).toInstant()
    return tonight > since && tonight <= now
}

/** The first moment after [now] when it is [time]. */
fun nextMoneyReminder(time: LocalTime, now: Instant, zone: ZoneId): Instant {
    val today = now.atZone(zone).toLocalDate()
    val tonight = today.atTime(time).atZone(zone).toInstant()
    return if (tonight > now) tonight else today.plusDays(1).atTime(time).atZone(zone).toInstant()
}

/** For example "Today: ₹1,240 in 4 entries · 2 to confirm · Rent due tomorrow". [bills] must reach tomorrow. */
fun moneyReminderText(entries: List<Entry>, bills: List<Occurrence>, today: LocalDate): String {
    val logged = entries.filter { it.date == today && it.status != EntryStatus.SKIPPED }
    val spent = logged.sumOf { it.spend() }
    val unconfirmed = bills.count { it.status == BillStatus.UNCONFIRMED }
    val overdue = bills.count { it.status == BillStatus.OVERDUE }
    val tomorrow = bills.filter { it.dueDate == today.plusDays(1) && !it.status.isSettled }.map { it.item.name }
    return listOfNotNull(
        when {
            logged.isEmpty() -> "Nothing logged today. Anything to add?"
            spent > 0 -> "Today: ${formatRupees(spent)} in ${count(logged.size, "entry", "entries")}"
            else -> "Today: ${count(logged.size, "entry", "entries")}"
        },
        if (unconfirmed > 0) "$unconfirmed to confirm" else null,
        if (overdue > 0) "${count(overdue, "bill", "bills")} overdue" else null,
        when (tomorrow.size) {
            0 -> null
            1, 2 -> "${tomorrow.joinToString(" and ")} due tomorrow"
            else -> "${tomorrow.size} bills due tomorrow"
        },
    ).joinToString(" · ")
}

private fun count(number: Int, one: String, many: String) = "$number ${if (number == 1) one else many}"
