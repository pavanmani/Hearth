package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.HoldingValue
import java.time.LocalDate
import java.time.YearMonth

// Ported from backend/Hearth.Api/Money/Ledger.cs. Keep the two in step.
//
// Every account uses one signed sum: money in is positive and money out is negative. So the balance
// of a card or loan is minus what you owe. Entries from before an account's opening date are already
// inside its opening balance, and skipped entries aren't money.

/** What this entry adds to (or takes from) one account. */
fun Entry.effectOn(accountId: String): Long {
    if (status == EntryStatus.SKIPPED) return 0
    var effect = 0L
    if (this.accountId == accountId) {
        effect += when (type) {
            EntryType.INCOME, EntryType.REDEEM, EntryType.ADJUSTMENT -> amountPaise
            EntryType.EXPENSE, EntryType.TRANSFER, EntryType.INVEST -> -amountPaise
        }
    }
    if (type == EntryType.TRANSFER && toAccountId == accountId) effect += amountPaise
    return effect
}

/** The balance at the end of [asOf], or with every entry when it's null. */
fun balance(account: Account, entries: List<Entry>, asOf: LocalDate? = null): Long =
    account.openingBalancePaise + entries
        .filter { it.date >= account.openingDate && (asOf == null || it.date <= asOf) }
        .sumOf { it.effectOn(account.id) }

/** The given day of this month, or the month's last day when it's shorter. */
private fun YearMonth.clamped(day: Int): LocalDate = atDay(minOf(day, lengthOfMonth()))

fun lastDayOnOrBefore(day: Int, today: LocalDate): LocalDate {
    val month = YearMonth.from(today)
    return month.clamped(day).takeIf { it <= today } ?: month.minusMonths(1).clamped(day)
}

fun nextDayAfter(day: Int, after: LocalDate): LocalDate {
    val month = YearMonth.from(after)
    return month.clamped(day).takeIf { it > after } ?: month.plusMonths(1).clamped(day)
}

/** What you owe on a card or loan now. Never negative. */
fun owed(balance: Long): Long = maxOf(0, -balance)

/** A card's last statement: what was owed when it closed, less what has been paid since. */
data class CardStatement(
    val statementDate: LocalDate,
    val dueDate: LocalDate?,
    val statementPaise: Long,
    val paidSincePaise: Long,
    val amountDuePaise: Long,
    /** The card was added after the statement closed, so the amount due is today's balance. */
    val estimated: Boolean,
)

/** Null when the card has no statement day. */
fun cardStatement(card: Account, entries: List<Entry>, today: LocalDate): CardStatement? {
    val statementDate = lastDayOnOrBefore(card.statementDay ?: return null, today)
    val dueDate = card.dueDay?.let { nextDayAfter(it, statementDate) }
    if (card.openingDate > statementDate) {
        val owed = owed(balance(card, entries))
        return CardStatement(statementDate, dueDate, owed, 0, owed, estimated = true)
    }
    val atClose = owed(balance(card, entries, statementDate))
    val paidSince = entries
        .filter { it.date > statementDate && it.date >= card.openingDate }
        .sumOf { maxOf(0, it.effectOn(card.id)) }
    return CardStatement(statementDate, dueDate, atClose, paidSince, maxOf(0, atClose - paidSince), estimated = false)
}

data class HoldingSummary(
    val investedPaise: Long,
    val valuePaise: Long,
    /** Money went in or out after the last value you typed, or you haven't typed one. */
    val estimated: Boolean,
    val valueDate: LocalDate?,
) {
    val gainPaise get() = valuePaise - investedPaise

    /** 0.1 means 10% up. */
    val gainRatio get() = if (investedPaise > 0) gainPaise.toDouble() / investedPaise else null
}

fun holdingSummary(holding: Holding, values: List<HoldingValue>, entries: List<Entry>): HoldingSummary {
    val flows = entries.filter {
        it.holdingId == holding.id && it.status != EntryStatus.SKIPPED &&
            (it.type == EntryType.INVEST || it.type == EntryType.REDEEM)
    }
    fun net(list: List<Entry>) = list.sumOf { if (it.type == EntryType.INVEST) it.amountPaise else -it.amountPaise }

    val invested = holding.openingInvestedPaise + net(flows)
    val latest = values.filter { it.holdingId == holding.id }.maxByOrNull { it.date }
        ?: return HoldingSummary(invested, invested, estimated = true, valueDate = null)
    val after = flows.filter { it.date > latest.date }
    return HoldingSummary(invested, maxOf(0, latest.valuePaise + net(after)), after.isNotEmpty(), latest.date)
}

data class NetWorth(val bankCashPaise: Long, val investmentsPaise: Long, val cardsPaise: Long, val loansPaise: Long) {
    val totalPaise get() = bankCashPaise + investmentsPaise + cardsPaise + loansPaise
}

fun netWorth(accounts: List<Account>, balances: Map<String, Long>, holdings: List<HoldingSummary>): NetWorth {
    fun total(matches: (AccountKind) -> Boolean) = accounts.filter { matches(it.kind) }.sumOf { balances[it.id] ?: 0 }
    return NetWorth(
        bankCashPaise = total { !it.isDebt },
        investmentsPaise = holdings.sumOf { it.valuePaise },
        cardsPaise = total { it == AccountKind.CARD },
        loansPaise = total { it == AccountKind.LOAN },
    )
}

/**
 * The entry that brings an account to its [actual] balance (negative when owed), or null if it already
 * matches. Owing more than expected on a loan is interest, so that counts as spending.
 */
fun reconcileAdjustment(
    account: Account,
    current: Long,
    actual: Long,
    date: LocalDate,
    loanInterestCategoryId: String?,
): Entry? {
    if (actual == current) return null
    val interest = account.kind == AccountKind.LOAN && actual < current
    return Entry(
        date = date,
        type = EntryType.ADJUSTMENT,
        amountPaise = actual - current,
        accountId = account.id,
        categoryId = if (interest) loanInterestCategoryId else null,
        note = if (interest) "Interest (reconciled)" else "Balance reconciled",
    )
}
