package com.pavanmani.hearth.money

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.data.startsOn
import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.GoalAllocation
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.HoldingValue
import com.pavanmani.hearth.model.MoneyCategory
import com.pavanmani.hearth.model.Recurring
import com.pavanmani.hearth.rules.CardStatement
import com.pavanmani.hearth.rules.GoalProgress
import com.pavanmani.hearth.rules.HoldingSummary
import com.pavanmani.hearth.rules.Occurrence
import com.pavanmani.hearth.rules.balance
import com.pavanmani.hearth.rules.cardStatement
import com.pavanmani.hearth.rules.goalProgress
import com.pavanmani.hearth.rules.holdingSummary
import com.pavanmani.hearth.rules.occurrences
import com.pavanmani.hearth.rules.setAsideTotal
import com.pavanmani.hearth.ui.rememberToday
import java.time.LocalDate

/** Everything in Money at one moment, with the answers the screens ask for most. */
class MoneyData(
    accounts: List<Account>,
    val categories: List<MoneyCategory>,
    val holdings: List<Holding>,
    val holdingValues: List<HoldingValue>,
    val recurring: List<Recurring>,
    /** Newest first. */
    val entries: List<Entry>,
    val goals: List<Goal>,
    /** Newest first. */
    val allocations: List<GoalAllocation>,
    val today: LocalDate,
) {
    /** Bank accounts first, then cash, wallets, cards and loans. */
    val accounts = accounts.sortedBy { it.kind }

    private val accountsById = accounts.associateBy { it.id }
    private val categoriesById = categories.associateBy { it.id }
    val balances: Map<String, Long> by lazy { accounts.associate { it.id to balance(it, entries) } }

    fun account(id: String?): Account? = accountsById[id]
    fun accountName(id: String?): String = accountsById[id]?.name ?: "Deleted account"
    fun holding(id: String?): Holding? = holdings.find { it.id == id }
    fun balanceOf(account: Account): Long = balances[account.id] ?: 0

    fun statement(account: Account): CardStatement? =
        if (account.kind == AccountKind.CARD) cardStatement(account, entries, today) else null

    fun summary(holding: Holding): HoldingSummary = holdingSummary(holding, holdingValues, entries)

    fun progress(goal: Goal): GoalProgress = goalProgress(goal, allocations, today)

    /** What goals hold back from the money in your accounts. */
    val setAside: Long by lazy { setAsideTotal(goals, allocations) }

    /** What is in your bank accounts, cash and wallets. */
    val inHand: Long by lazy { accounts.filter { !it.kind.isDebt }.sumOf(::balanceOf) }

    /** Every due date up to [to], from the day each item was added. */
    fun occurrences(to: LocalDate, items: List<Recurring> = recurring): List<Occurrence> =
        occurrences(items, entries, to, today, ::startsOn)

    /** For a card's bill that varies: what the statement says. */
    fun suggested(item: Recurring): Long? =
        if (item.amountPaise != null) null else account(item.toAccountId)?.let(::statement)?.amountDuePaise

    /** For example "Food › Groceries". */
    fun categoryPath(id: String?): String? {
        val category = categoriesById[id] ?: return null
        return listOfNotNull(categoriesById[category.parentId]?.name, category.name).joinToString(" › ")
    }

    /** Each top-level category followed by its subcategories. */
    fun categoryTree(kind: CategoryKind): List<MoneyCategory> {
        val children = categories.groupBy { it.parentId }
        return children[null].orEmpty().filter { it.kind == kind }.flatMap { listOf(it) + children[it.id].orEmpty() }
    }

    /** Your tags, the most used first. */
    val tags: List<String> by lazy {
        (entries.flatMap { it.tags } + recurring.flatMap { it.tags })
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
    }
}

/** The current Money, kept up to date, or null for a moment while it loads. */
@Composable
fun moneyData(app: HearthApp): MoneyData? {
    val money = app.store.money
    val accounts by money.accounts.collectAsStateWithLifecycle(initialValue = null)
    val categories by money.categories.collectAsStateWithLifecycle(initialValue = null)
    val holdings by money.holdings.collectAsStateWithLifecycle(initialValue = null)
    val values by money.holdingValues.collectAsStateWithLifecycle(initialValue = null)
    val recurring by money.recurring.collectAsStateWithLifecycle(initialValue = null)
    val entries by money.entries.collectAsStateWithLifecycle(initialValue = null)
    val goals by money.goals.collectAsStateWithLifecycle(initialValue = null)
    val allocations by money.allocations.collectAsStateWithLifecycle(initialValue = null)
    val today = rememberToday()
    return remember(accounts, categories, holdings, values, recurring, entries, goals, allocations, today) {
        MoneyData(
            accounts ?: return@remember null,
            categories ?: return@remember null,
            holdings ?: return@remember null,
            values ?: return@remember null,
            recurring ?: return@remember null,
            entries ?: return@remember null,
            goals ?: return@remember null,
            allocations ?: return@remember null,
            today,
        )
    }
}
