package com.pavanmani.hearth.data

import androidx.room3.withWriteTransaction
import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.GoalAllocation
import com.pavanmani.hearth.model.GoalStatus
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.HoldingValue
import com.pavanmani.hearth.model.MoneyCategory
import com.pavanmani.hearth.model.Recurring
import com.pavanmani.hearth.model.Row
import com.pavanmani.hearth.model.now
import com.pavanmani.hearth.rules.PointsAt
import com.pavanmani.hearth.rules.RuleException
import com.pavanmani.hearth.rules.balance
import com.pavanmani.hearth.rules.cardStatement
import com.pavanmani.hearth.rules.checked
import com.pavanmani.hearth.rules.dueForAutopost
import com.pavanmani.hearth.rules.entryFor
import com.pavanmani.hearth.rules.isDueOn
import com.pavanmani.hearth.rules.nextDayAfter
import com.pavanmani.hearth.rules.reconcileAdjustment
import com.pavanmani.hearth.rules.savedFor
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

/** The day an item was added. Due dates from before then are ignored. */
fun startsOn(item: Recurring): LocalDate = item.createdAt.atZone(ZoneId.systemDefault()).toLocalDate()

/** What deleting did. Something still in use is archived instead, which keeps its history. */
enum class Removed { DELETED, ARCHIVED }

/**
 * The one place screens read and change Money. It follows backend/Hearth.Api/Money/MoneyService.cs.
 * A change that breaks a rule throws a [RuleException] and saves nothing.
 */
class MoneyStore(private val database: HearthDatabase) {
    private val dao = database.moneyDao()

    val accounts: Flow<List<Account>> = dao.watchAccounts()
    val categories: Flow<List<MoneyCategory>> = dao.watchCategories()
    val holdings: Flow<List<Holding>> = dao.watchHoldings()
    val holdingValues: Flow<List<HoldingValue>> = dao.watchHoldingValues()
    val recurring: Flow<List<Recurring>> = dao.watchRecurring()
    val entries: Flow<List<Entry>> = dao.watchEntries()
    val goals: Flow<List<Goal>> = dao.watchGoals()
    val allocations: Flow<List<GoalAllocation>> = dao.watchAllocations()

    /** Loads the starter categories, once. */
    suspend fun setUpIfNew() = database.withWriteTransaction {
        if (dao.allCategories().isEmpty()) dao.saveCategories(starterCategories())
    }

    // ---- Looking things up

    private fun <T : Row> List<T>.live() = filter { it.deletedAt == null }

    private fun <T : Row> List<T>.byId(id: String?, what: String): T? =
        if (id == null) null else live().find { it.id == id } ?: throw RuleException("That $what doesn't exist.")

    private suspend fun pointsAt(accountId: String, toAccountId: String?, holdingId: String?, categoryId: String?): PointsAt {
        val accounts = dao.allAccounts()
        return PointsAt(
            // An empty id means none has been chosen yet.
            account = accounts.byId(accountId.ifEmpty { null }, "account"),
            to = accounts.byId(toAccountId, "'to' account"),
            holding = dao.allHoldings().byId(holdingId, "investment"),
            category = dao.allCategories().byId(categoryId, "category"),
        )
    }

    private suspend fun checkedEntry(entry: Entry, newMoney: Boolean) =
        checked(entry, pointsAt(entry.accountId, entry.toAccountId, entry.holdingId, entry.categoryId), newMoney)

    private suspend fun checkedItem(item: Recurring) =
        checked(item, pointsAt(item.accountId, item.toAccountId, item.holdingId, item.categoryId))

    /** For a card's bill whose amount varies: what its last statement says is due. */
    private suspend fun statementAmount(item: Recurring, today: LocalDate): Long? {
        val card = dao.allAccounts().live().find { it.id == item.toAccountId && it.kind == AccountKind.CARD } ?: return null
        return cardStatement(card, dao.allEntries().live(), today)?.amountDuePaise
    }

    // ---- Accounts

    /** @param billFrom for a new card with a due day: also adds its monthly bill, paid from this account. */
    suspend fun save(account: Account, today: LocalDate, billFrom: String? = null) = database.withWriteTransaction {
        val tidy = checked(account).copy(updatedAt = now())
        dao.saveAccounts(listOf(tidy))
        if (billFrom != null) {
            val dueDay = tidy.dueDay ?: throw RuleException("Only a card with a due day can get a monthly bill.")
            val bill = Recurring(
                name = "${tidy.name} bill".take(80),
                type = EntryType.TRANSFER,
                accountId = billFrom,
                toAccountId = tidy.id,
                firstDue = nextDayAfter(dueDay, today.minusDays(1)),
            )
            dao.saveRecurring(listOf(checkedItem(bill)))
        }
    }

    suspend fun delete(account: Account): Removed = database.withWriteTransaction {
        val used = dao.allEntries().live().any { it.accountId == account.id || it.toAccountId == account.id } ||
            dao.allRecurring().live().any { it.accountId == account.id || it.toAccountId == account.id }
        val time = now()
        dao.saveAccounts(
            listOf(if (used) account.copy(archived = true, updatedAt = time) else account.copy(updatedAt = time, deletedAt = time)),
        )
        if (used) Removed.ARCHIVED else Removed.DELETED
    }

    /** Brings the account to its real balance. For a card or loan, [actualPaise] is what you owe. */
    suspend fun reconcile(account: Account, actualPaise: Long, date: LocalDate) = database.withWriteTransaction {
        if (account.kind == AccountKind.LOAN && actualPaise < 0) {
            throw RuleException("Enter what you still owe on the loan, as a positive amount.")
        }
        val adjustment = reconcileAdjustment(
            account = account,
            current = balance(account, dao.allEntries().live()),
            actual = if (account.kind.isDebt) -actualPaise else actualPaise,
            date = date,
            loanInterestCategoryId = dao.allCategories().live().find { it.key == LOAN_INTEREST && !it.archived }?.id,
        )
        if (adjustment != null) dao.saveEntries(listOf(checkedEntry(adjustment, newMoney = false)))
    }

    // ---- Categories

    suspend fun save(category: MoneyCategory) = database.withWriteTransaction {
        val all = dao.allCategories().live()
        val before = all.find { it.id == category.id }
        if (before != null && before.kind != category.kind && dao.allEntries().live().any { it.categoryId == category.id }) {
            throw RuleException("This category has entries, so it can't switch between spending and income.")
        }
        val children = all.filter { it.parentId == category.id }
        val time = now()
        val tidy = checked(category, all.find { it.id == category.parentId }, children.isNotEmpty()).copy(updatedAt = time)
        // Subcategories follow their parent into the archive.
        val alsoArchived = if (tidy.archived) children.map { it.copy(archived = true, updatedAt = time) } else emptyList()
        dao.saveCategories(alsoArchived + tidy)
    }

    /** Saves the order that a list of categories is now in. */
    suspend fun saveOrder(categories: List<MoneyCategory>) {
        val time = now()
        dao.saveCategories(categories.mapIndexed { index, category -> category.copy(sortOrder = index + 1, updatedAt = time) })
    }

    suspend fun delete(category: MoneyCategory): Removed = database.withWriteTransaction {
        val children = dao.allCategories().live().filter { it.parentId == category.id }
        val used = children.isNotEmpty() ||
            dao.allEntries().live().any { it.categoryId == category.id } ||
            dao.allRecurring().live().any { it.categoryId == category.id }
        val time = now()
        if (used) {
            dao.saveCategories((children + category).map { it.copy(archived = true, updatedAt = time) })
            Removed.ARCHIVED
        } else {
            dao.saveCategories(listOf(category.copy(updatedAt = time, deletedAt = time)))
            Removed.DELETED
        }
    }

    // ---- Entries

    /** Adds or edits an entry. Editing one the app entered by itself also confirms it. */
    suspend fun save(entry: Entry) = database.withWriteTransaction {
        val before = dao.allEntries().live().find { it.id == entry.id }
        if (before == null) {
            if (entry.type == EntryType.ADJUSTMENT) throw RuleException("Adjustments are made by reconciling an account.")
        } else {
            if (before.status == EntryStatus.SKIPPED) throw RuleException("This one was skipped. Undo the skip instead.")
            if (before.type != entry.type) {
                if (before.recurringId != null) throw RuleException("This entry pays a recurring item, so its type can't change.")
                if (before.type == EntryType.ADJUSTMENT || entry.type == EntryType.ADJUSTMENT) {
                    throw RuleException("An adjustment stays an adjustment. Delete it and add an entry instead.")
                }
            }
        }
        val moved = before == null || before.accountId != entry.accountId || before.toAccountId != entry.toAccountId
        val tidy = checkedEntry(entry.copy(status = EntryStatus.CONFIRMED), newMoney = moved)
        dao.saveEntries(listOf(tidy.copy(updatedAt = now())))
    }

    suspend fun delete(entry: Entry) {
        val time = now()
        dao.saveEntries(listOf(entry.copy(updatedAt = time, deletedAt = time)))
    }

    // ---- Bills and other recurring items

    suspend fun save(item: Recurring) = database.withWriteTransaction {
        dao.saveRecurring(listOf(checkedItem(item).copy(updatedAt = now())))
    }

    /** What it already paid stays in your history, no longer linked to it. */
    suspend fun delete(item: Recurring) = database.withWriteTransaction {
        val time = now()
        dao.saveRecurring(listOf(item.copy(updatedAt = time, deletedAt = time)))
        dao.saveEntries(
            dao.allEntries().live().filter { it.recurringId == item.id }.map {
                if (it.status == EntryStatus.SKIPPED) {
                    it.copy(updatedAt = time, deletedAt = time)
                } else {
                    it.copy(recurringId = null, updatedAt = time)
                }
            },
        )
    }

    /**
     * Marks one due date paid or received, or confirms what the app entered by itself.
     * Without an amount it uses the entered one, then the item's, then the card statement's.
     */
    suspend fun pay(
        item: Recurring,
        dueDate: LocalDate,
        today: LocalDate,
        amountPaise: Long? = null,
        date: LocalDate? = null,
        accountId: String? = null,
    ) = database.withWriteTransaction {
        val before = liveEntryFor(item, dueDate)
        if (before?.status == EntryStatus.CONFIRMED) throw RuleException("This is already marked paid.")
        val unconfirmed = before?.takeIf { it.status == EntryStatus.UNCONFIRMED }
        val amount = amountPaise ?: unconfirmed?.amountPaise ?: item.amountPaise ?: statementAmount(item, today)
        if (amount == null || amount <= 0) throw RuleException("Enter the amount paid.")
        val paid = entryFor(item, dueDate, amount, EntryStatus.CONFIRMED, date ?: unconfirmed?.date ?: today)
        settle(checkedEntry(paid.copy(accountId = accountId ?: unconfirmed?.accountId ?: item.accountId), newMoney = true))
    }

    /** Marks one due date as not happening this time. */
    suspend fun skip(item: Recurring, dueDate: LocalDate) = database.withWriteTransaction {
        if (liveEntryFor(item, dueDate)?.status == EntryStatus.CONFIRMED) {
            throw RuleException("This is already paid. Undo the payment first.")
        }
        settle(entryFor(item, dueDate, 0, EntryStatus.SKIPPED))
    }

    /** Takes back a payment or skip. An autopay date that has passed is entered again, unconfirmed. */
    suspend fun undo(item: Recurring, dueDate: LocalDate) = database.withWriteTransaction {
        dao.entryFor(item.id, dueDate)?.let { delete(it) }
    }

    private suspend fun liveEntryFor(item: Recurring, dueDate: LocalDate): Entry? {
        val entry = dao.entryFor(item.id, dueDate)?.takeIf { it.deletedAt == null }
        if (entry == null && !item.isDueOn(dueDate)) throw RuleException("'${item.name}' isn't due on $dueDate.")
        return entry
    }

    /** Saves the entry for a due date, in place of any earlier (or deleted) one for the same date. */
    private suspend fun settle(entry: Entry) {
        val before = dao.entryFor(entry.recurringId!!, entry.dueDate!!)
        dao.saveEntries(listOf(entry.copy(id = before?.id ?: entry.id, createdAt = before?.createdAt ?: entry.createdAt, updatedAt = now())))
    }

    /**
     * Enters every autopay item that has come due, as unconfirmed, so balances stay right without you.
     * It's safe to run as often as you like. If the amount isn't known, the item stays due instead.
     */
    suspend fun enterAutopay(today: LocalDate) = database.withWriteTransaction {
        val accounts = dao.allAccounts().live().associateBy { it.id }
        for (due in dueForAutopost(dao.allRecurring().live(), dao.allEntries().live(), today, ::startsOn)) {
            val from = accounts[due.item.accountId] ?: continue
            if (from.archived || due.dueDate < from.openingDate) continue
            val amount = due.item.amountPaise ?: statementAmount(due.item, today) ?: continue
            if (amount > 0) settle(entryFor(due.item, due.dueDate, amount, EntryStatus.UNCONFIRMED))
        }
    }

    // ---- Investments

    suspend fun save(holding: Holding) = dao.saveHoldings(listOf(checked(holding).copy(updatedAt = now())))

    suspend fun delete(holding: Holding): Removed = database.withWriteTransaction {
        val used = dao.allEntries().live().any { it.holdingId == holding.id } ||
            dao.allRecurring().live().any { it.holdingId == holding.id }
        val time = now()
        if (used) {
            dao.saveHoldings(listOf(holding.copy(archived = true, updatedAt = time)))
            Removed.ARCHIVED
        } else {
            dao.saveHoldings(listOf(holding.copy(updatedAt = time, deletedAt = time)))
            dao.saveHoldingValues(
                dao.allHoldingValues().live().filter { it.holdingId == holding.id }.map { it.copy(updatedAt = time, deletedAt = time) },
            )
            Removed.DELETED
        }
    }

    /** Records what a holding is worth on a day, replacing that day's value if there was one. */
    suspend fun setValue(holding: Holding, date: LocalDate, valuePaise: Long, today: LocalDate) = database.withWriteTransaction {
        if (valuePaise < 0) throw RuleException("The value can't be negative.")
        if (date > today) throw RuleException("A value can't be for a future date.")
        val current = dao.holdingValue(holding.id, date) ?: HoldingValue(holding.id, date, valuePaise)
        dao.saveHoldingValues(listOf(current.copy(valuePaise = valuePaise, updatedAt = now(), deletedAt = null)))
    }

    // ---- Goals

    suspend fun save(goal: Goal) = dao.saveGoals(listOf(checked(goal).copy(updatedAt = now())))

    /** Also frees what was set aside. Anything you bought stays in your activity. */
    suspend fun delete(goal: Goal) = database.withWriteTransaction {
        val time = now()
        dao.saveGoals(listOf(goal.copy(updatedAt = time, deletedAt = time)))
        dao.saveAllocations(
            dao.allAllocations().live().filter { it.goalId == goal.id }.map { it.copy(updatedAt = time, deletedAt = time) },
        )
    }

    /** Sets money aside for a goal, or takes some back out when [amountPaise] is negative. */
    suspend fun setAside(goal: Goal, amountPaise: Long, date: LocalDate): GoalAllocation = database.withWriteTransaction {
        if (amountPaise == 0L) throw RuleException("Enter an amount above zero.")
        if (savedFor(goal, dao.allAllocations().live()) + amountPaise < 0) throw RuleException("You can't take out more than you set aside.")
        GoalAllocation(goalId = goal.id, date = date, amountPaise = amountPaise).also { dao.saveAllocations(listOf(it)) }
    }

    suspend fun delete(allocation: GoalAllocation) = database.withWriteTransaction {
        val left = dao.allAllocations().live().filter { it.goalId == allocation.goalId && it.id != allocation.id }
        if (left.sumOf { it.amountPaise } < 0) throw RuleException("Some of this money was taken out again. Delete that first.")
        val time = now()
        dao.saveAllocations(listOf(allocation.copy(updatedAt = time, deletedAt = time)))
    }

    /** Adds the real spend. A goal that is bought no longer holds any money back. */
    suspend fun buy(goal: Goal, entry: Entry) = database.withWriteTransaction {
        save(entry)
        dao.saveGoals(listOf(goal.copy(status = GoalStatus.BOUGHT, entryId = entry.id, updatedAt = now())))
    }

    suspend fun undoBuy(goal: Goal) = database.withWriteTransaction {
        dao.allEntries().live().find { it.id == goal.entryId }?.let { delete(it) }
        dao.saveGoals(listOf(goal.copy(status = GoalStatus.SAVING, entryId = null, updatedAt = now())))
    }

    // ---- Backups. HearthStore calls these inside its own transaction.

    internal suspend fun readEverything() = MoneyBackup(
        accounts = dao.allAccounts(),
        categories = dao.allCategories(),
        holdings = dao.allHoldings(),
        holdingValues = dao.allHoldingValues(),
        recurring = dao.allRecurring(),
        entries = dao.allEntries(),
        goals = dao.allGoals(),
        goalAllocations = dao.allAllocations(),
    )

    internal suspend fun replaceEverything(backup: MoneyBackup) {
        dao.clearAccounts()
        dao.clearCategories()
        dao.clearHoldings()
        dao.clearHoldingValues()
        dao.clearRecurring()
        dao.clearEntries()
        dao.clearGoals()
        dao.clearAllocations()
        dao.saveAccounts(backup.accounts)
        dao.saveCategories(backup.categories)
        dao.saveHoldings(backup.holdings)
        dao.saveHoldingValues(backup.holdingValues)
        dao.saveRecurring(backup.recurring)
        dao.saveEntries(backup.entries)
        dao.saveGoals(backup.goals)
        dao.saveAllocations(backup.goalAllocations)
    }
}
