package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.MoneyCategory
import com.pavanmani.hearth.model.Recurring
import java.net.URI
import java.net.URISyntaxException

// Ported from backend/Hearth.Api/Money/Validation.cs. Keep the two in step.
//
// Each check returns the row tidied up (spaces trimmed, empty text removed), or throws a
// RuleException whose message is written for the person using the app.

class RuleException(message: String) : Exception(message)

private fun rule(ok: Boolean, message: String) {
    if (!ok) throw RuleException(message)
}

private fun name(text: String): String {
    val name = text.trim()
    rule(name.isNotEmpty(), "Give a name.")
    rule(name.length <= 80, "Keep the name to 80 characters.")
    return name
}

private fun optional(text: String?, max: Int = 500): String? {
    val value = text?.trim().orEmpty()
    rule(value.length <= max, "Keep it to $max characters.")
    return value.ifEmpty { null }
}

/** Lower case, without '#', blanks or repeats. A comma starts a new tag. */
fun tidyTags(tags: List<String>): List<String> {
    val tidy = tags.flatMap { it.split(",") }
        .map { it.trim().trimStart('#').trim().lowercase() }
        .filter { it.isNotEmpty() }
        .distinct()
    rule(tidy.size <= 10, "Use at most 10 tags.")
    rule(tidy.all { it.length <= 30 }, "Keep each tag to 30 characters.")
    return tidy
}

fun checked(account: Account): Account {
    val tidy = account.copy(
        name = name(account.name),
        institution = optional(account.institution, 80),
        last4 = optional(account.last4),
        notes = optional(account.notes),
    )
    rule(tidy.last4 == null || Regex("[0-9]{4}").matches(tidy.last4), "Last 4 digits only: never store a full account or card number.")
    if (tidy.kind != AccountKind.CARD) {
        rule(
            tidy.creditLimitPaise == null && tidy.statementDay == null && tidy.dueDay == null,
            "Credit limit, statement day and due day are for cards only.",
        )
    }
    rule(tidy.kind != AccountKind.LOAN || tidy.openingBalancePaise <= 0, "Enter what you owe on the loan, as a positive amount.")
    rule((tidy.creditLimitPaise ?: 0) >= 0, "The credit limit can't be negative.")
    rule(listOfNotNull(tidy.statementDay, tidy.dueDay).all { it in 1..31 }, "Days of the month run from 1 to 31.")
    return tidy
}

fun checked(category: MoneyCategory, parent: MoneyCategory?, hasChildren: Boolean): MoneyCategory {
    val tidy = category.copy(name = name(category.name))
    if (tidy.parentId == null) return tidy
    if (parent == null) throw RuleException("That parent category doesn't exist.")
    rule(parent.id != tidy.id, "A category can't be its own parent.")
    rule(parent.parentId == null, "Subcategories go one level deep: pick a top-level category as the parent.")
    rule(parent.kind == tidy.kind, "A subcategory must be the same kind (spending or income) as its parent.")
    rule(!hasChildren, "This category has subcategories, so it can't become one itself.")
    return tidy
}

fun checked(holding: Holding): Holding {
    rule(holding.openingInvestedPaise >= 0, "The amount invested can't be negative.")
    return holding.copy(
        name = name(holding.name),
        institution = optional(holding.institution, 80),
        notes = optional(holding.notes),
    )
}

/** The rows that an entry or recurring item points at, already looked up. */
data class PointsAt(
    val account: Account?,
    val to: Account? = null,
    val holding: Holding? = null,
    val category: MoneyCategory? = null,
)

/** @param newMoney false when editing an old entry without moving it, which archived accounts allow. */
private fun checkShape(type: EntryType, at: PointsAt, newMoney: Boolean) {
    val (account, to, holding, category) = at
    if (account == null) throw RuleException("Choose an account.")
    fun open(it: Account) = rule(!newMoney || !it.archived, "'${it.name}' is archived. Unarchive it to add entries.")
    open(account)
    when (type) {
        EntryType.EXPENSE, EntryType.INCOME -> {
            rule(to == null && holding == null, "Only transfers have a 'to' account, and only investments a holding.")
            val spending = type == EntryType.EXPENSE
            val kind = if (spending) CategoryKind.EXPENSE else CategoryKind.INCOME
            rule(category == null || category.kind == kind, if (spending) "Pick a spending category." else "Pick an income category.")
        }
        EntryType.TRANSFER -> {
            if (to == null) throw RuleException("Choose the account the money goes to.")
            rule(to.id != account.id, "A transfer needs two different accounts.")
            open(to)
            rule(holding == null && category == null, "A transfer moves your own money, so it has no category.")
        }
        EntryType.INVEST, EntryType.REDEEM -> {
            rule(holding != null, "Choose the investment.")
            rule(to == null && category == null, "An investment entry has no category or 'to' account.")
        }
        EntryType.ADJUSTMENT -> {
            rule(to == null && holding == null, "An adjustment belongs to one account.")
            rule(category == null || category.kind == CategoryKind.EXPENSE, "Pick a spending category.")
        }
    }
    rule(category == null || !category.archived || !newMoney, "'${category?.name}' is archived.")
}

fun checked(entry: Entry, at: PointsAt, newMoney: Boolean): Entry {
    if (entry.type == EntryType.ADJUSTMENT) {
        rule(entry.amountPaise != 0L, "An adjustment needs an amount.")
    } else if (entry.status != EntryStatus.SKIPPED) {
        rule(entry.amountPaise > 0, "Enter an amount above zero.")
    }
    checkShape(entry.type, at, newMoney)
    rule(
        entry.date >= at.account!!.openingDate,
        "'${at.account.name}' starts on ${at.account.openingDate}: earlier entries are inside its opening balance.",
    )
    return entry.copy(tags = tidyTags(entry.tags), payee = optional(entry.payee, 120), note = optional(entry.note))
}

fun checked(item: Recurring, at: PointsAt): Recurring {
    rule(item.type != EntryType.REDEEM && item.type != EntryType.ADJUSTMENT, "This type can't repeat.")
    rule(item.amountPaise == null || item.amountPaise > 0, "Enter an amount above zero, or leave it empty if it varies.")
    rule(item.everyMonths == null || item.everyMonths in listOf(1, 2, 3, 6, 12), "Repeat every 1, 2, 3, 6 or 12 months.")
    rule(item.endsOn == null || item.endsOn >= item.firstDue, "The end date is before the first due date.")
    rule(!item.isSubscription || (item.type == EntryType.EXPENSE && item.everyMonths != null), "A subscription is a bill that repeats.")
    rule(item.remindDays in 0..30, "Remind between 0 and 30 days before.")
    val link = optional(item.link)
    rule(link == null || isWebAddress(link), "The link must be a web address (https://…).")
    checkShape(item.type, at, newMoney = true)
    return item.copy(name = name(item.name), link = link, tags = tidyTags(item.tags), notes = optional(item.notes))
}

fun checked(goal: Goal): Goal {
    rule(goal.targetPaise > 0, "Enter what it costs.")
    val link = optional(goal.link)
    rule(link == null || isWebAddress(link), "The link must be a web address (https://…).")
    return goal.copy(name = name(goal.name), link = link, notes = optional(goal.notes))
}

private fun isWebAddress(text: String): Boolean = try {
    val address = URI(text)
    address.scheme?.lowercase() in listOf("http", "https") && !address.host.isNullOrEmpty()
} catch (e: URISyntaxException) {
    false
}
