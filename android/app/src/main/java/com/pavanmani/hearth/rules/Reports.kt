package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.MoneyCategory
import java.time.YearMonth

// Ported from backend/Hearth.Api/Money/Reports.cs. Keep the two in step.
//
// Spending is expenses, plus adjustments with a category (loan interest found by reconciling).
// Transfers, investments and plain corrections move money between your own places, so they don't count.

/** One bar of a chart. [id] is the category, or null for a tag or "Uncategorised". */
data class SpendItem(val id: String?, val name: String, val amountPaise: Long, val count: Int, val hasChildren: Boolean = false)

data class MonthFlow(val month: YearMonth, val spendPaise: Long, val incomePaise: Long)

fun Entry.spend(): Long = when {
    status == EntryStatus.SKIPPED -> 0
    type == EntryType.EXPENSE -> amountPaise
    type == EntryType.ADJUSTMENT && categoryId != null -> -amountPaise
    else -> 0
}

fun Entry.income(): Long = if (type == EntryType.INCOME && status != EntryStatus.SKIPPED) amountPaise else 0

fun List<Entry>.inMonth(month: YearMonth) = filter { YearMonth.from(it.date) == month }

/**
 * Spending by top-level category, subcategories included. With a [parentId], that category's
 * subcategories instead, plus what was filed on the category itself.
 */
fun spendByCategory(entries: List<Entry>, categories: List<MoneyCategory>, parentId: String? = null): List<SpendItem> {
    val byId = categories.associateBy { it.id }
    val parents = categories.mapNotNull { it.parentId }.toSet()
    fun top(id: String?) = byId[id]?.let { it.parentId ?: it.id }

    val spending = entries.filter { it.spend() != 0L }
    val groups = if (parentId == null) {
        spending.groupBy { top(it.categoryId) }
    } else {
        spending.filter { top(it.categoryId) == parentId }.groupBy { it.categoryId }
    }
    return groups.map { (id, list) ->
        val name = byId[id]?.name ?: "Uncategorised"
        SpendItem(
            id = id,
            name = if (parentId != null && id == parentId) "$name (general)" else name,
            amountPaise = list.sumOf { it.spend() },
            count = list.size,
            hasChildren = parentId == null && id in parents,
        )
    }.sortedWith(biggestFirst)
}

/** An entry with several tags counts under each, so the bars can add up to more than the total. */
fun spendByTag(entries: List<Entry>): List<SpendItem> =
    entries.filter { it.spend() != 0L }
        .flatMap { entry -> entry.tags.map { "#$it" }.ifEmpty { listOf("No tag") }.map { it to entry } }
        .groupBy({ it.first }, { it.second })
        .map { (tag, list) -> SpendItem(id = null, name = tag, amountPaise = list.sumOf { it.spend() }, count = list.size) }
        .sortedWith(biggestFirst)

private val biggestFirst = compareByDescending<SpendItem> { it.amountPaise }.thenBy { it.name }

/** The last [months] months, oldest first. */
fun trend(entries: List<Entry>, end: YearMonth, months: Int): List<MonthFlow> {
    val byMonth = entries.groupBy { YearMonth.from(it.date) }
    return (months - 1 downTo 0).map { back ->
        val month = end.minusMonths(back.toLong())
        val list = byMonth[month].orEmpty()
        MonthFlow(month, list.sumOf { it.spend() }, list.sumOf { it.income() })
    }
}
