package com.pavanmani.hearth.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.Recurring
import com.pavanmani.hearth.rules.RuleException
import com.pavanmani.hearth.rules.balance
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Money's changes, against a real database file that is separate from the app's own. */
@RunWith(AndroidJUnit4::class)
class MoneyStoreTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fileName = "money-test.db"
    private val today = LocalDate.of(2027, 3, 10)
    private val opened = LocalDate.of(2027, 1, 1)
    private val bank = Account(name = "Bank", openingBalancePaise = 1_00_000_00, openingDate = opened)
    private val card = Account(name = "Card", kind = AccountKind.CARD, openingDate = opened, statementDay = 5, dueDay = 25)
    private lateinit var database: HearthDatabase
    private lateinit var store: HearthStore
    private val money get() = store.money

    @Before
    fun start() {
        context.deleteDatabase(fileName)
        database = HearthDatabase.open(context, fileName)
        store = HearthStore(database)
    }

    @After
    fun finish() {
        database.close()
        context.deleteDatabase(fileName)
    }

    private suspend fun setUp() {
        store.setUpIfNew()
        money.save(bank, today)
        money.save(card, today)
    }

    private suspend fun balanceOf(account: Account) = balance(account, money.entries.first())
    private suspend fun entries() = money.entries.first()

    /** An item that was added on the accounts' opening date. */
    private fun item(name: String, firstDue: LocalDate, amount: Long?, autopay: Boolean = false, type: EntryType = EntryType.EXPENSE, to: String? = null) =
        Recurring(
            name = name, type = type, amountPaise = amount, accountId = bank.id, toAccountId = to, firstDue = firstDue,
            autopay = autopay, createdAt = opened.atStartOfDay(ZoneId.systemDefault()).toInstant(),
        )

    private suspend fun refused(work: suspend () -> Unit) {
        assertTrue(runCatching { work() }.exceptionOrNull() is RuleException)
    }

    @Test
    fun starterCategoriesAreLoadedOnce() = runTest {
        repeat(2) { store.setUpIfNew() }
        val categories = money.categories.first()
        assertEquals(34, categories.size)
        assertEquals(listOf("Loan interest"), categories.filter { it.key == LOAN_INTEREST }.map { it.name })
    }

    @Test
    fun entriesMoveBalancesAndBrokenRulesSaveNothing() = runTest {
        setUp()
        val lunch = Entry(date = today, amountPaise = 250_00, accountId = bank.id, tags = listOf("#Office"))
        money.save(lunch)
        assertEquals(99_750_00, balanceOf(bank))
        assertEquals(listOf("office"), entries().single().tags)

        refused { money.save(lunch.copy(id = "x", amountPaise = 0)) }
        refused { money.save(lunch.copy(id = "x", accountId = "")) }
        refused { money.save(lunch.copy(id = "x", type = EntryType.ADJUSTMENT)) }
        assertEquals(1, entries().size)

        money.delete(entries().single())
        assertEquals(1_00_000_00, balanceOf(bank))
    }

    @Test
    fun payUndoSkipAndPayAgainKeepsOneEntry() = runTest {
        setUp()
        val rent = item("Rent", LocalDate.of(2027, 3, 1), 20_000_00)
        money.save(rent)
        val due = rent.firstDue

        money.pay(rent, due, today)
        assertEquals(80_000_00, balanceOf(bank))
        refused { money.pay(rent, due, today) }
        refused { money.skip(rent, due) }
        refused { money.pay(rent, due.plusDays(1), today) } // not a due date

        money.undo(rent, due)
        assertEquals(1_00_000_00, balanceOf(bank))
        money.skip(rent, due)
        assertEquals(1_00_000_00, balanceOf(bank))
        money.undo(rent, due)
        money.pay(rent, due, today, amountPaise = 19_000_00)
        assertEquals(81_000_00, balanceOf(bank))
        assertEquals(1, database.moneyDao().allEntries().size)
    }

    @Test
    fun autopayIsEnteredOnceAndConfirmed() = runTest {
        setUp()
        val sip = item("Gym", LocalDate.of(2027, 1, 31), 1_000_00, autopay = true)
        money.save(sip)
        repeat(2) { money.enterAutopay(today) }
        assertEquals(listOf(LocalDate.of(2027, 2, 28), LocalDate.of(2027, 1, 31)), entries().map { it.date })
        assertTrue(entries().all { it.status == EntryStatus.UNCONFIRMED })

        money.pay(sip, sip.firstDue, today)
        val january = entries().single { it.dueDate == sip.firstDue }
        assertEquals(listOf(EntryStatus.CONFIRMED, sip.firstDue), listOf(january.status, january.date))

        // Undoing an autopay date enters it again, for you to look at.
        money.undo(sip, sip.firstDue)
        money.enterAutopay(today)
        assertEquals(EntryStatus.UNCONFIRMED, entries().single { it.dueDate == sip.firstDue }.status)
    }

    @Test
    fun aCardBillPaysWhatTheStatementSays() = runTest {
        setUp()
        money.save(Entry(date = LocalDate.of(2027, 3, 2), amountPaise = 3_000_00, accountId = card.id))
        money.save(Entry(date = LocalDate.of(2027, 3, 7), amountPaise = 900_00, accountId = card.id)) // the next statement
        money.save(card, today, billFrom = bank.id)
        val bill = money.recurring.first().single()
        assertEquals(listOf("Card bill", LocalDate.of(2027, 3, 25)), listOf(bill.name, bill.firstDue))

        money.pay(bill, bill.firstDue, today)
        assertEquals(97_000_00, balanceOf(bank))
        assertEquals(-900_00, balanceOf(card))
    }

    @Test
    fun reconcilingALoanFilesInterest() = runTest {
        setUp()
        val loan = Account(name = "Loan", kind = AccountKind.LOAN, openingBalancePaise = -5_00_000_00, openingDate = opened)
        money.save(loan, today)
        money.reconcile(loan, 5_03_000_00, today)
        money.reconcile(loan, 5_03_000_00, today) // already matches, so nothing is added
        val interest = money.categories.first().single { it.key == LOAN_INTEREST }
        assertEquals(listOf(-3_000_00L to interest.id), entries().map { it.amountPaise to it.categoryId })
        refused { money.reconcile(loan, -1, today) }
    }

    @Test
    fun thingsInUseAreArchivedNotDeleted() = runTest {
        setUp()
        val food = money.categories.first().single { it.name == "Food" }
        assertEquals(Removed.ARCHIVED, money.delete(food)) // it has subcategories
        assertTrue(money.categories.first().filter { it.parentId == food.id }.all { it.archived })
        assertEquals(Removed.DELETED, money.delete(money.categories.first().single { it.name == "Gifts" }))

        money.save(Entry(date = today, amountPaise = 100, accountId = bank.id))
        assertEquals(Removed.ARCHIVED, money.delete(bank))
        assertEquals(Removed.DELETED, money.delete(card))
        refused { money.save(Entry(date = today, amountPaise = 100, accountId = bank.id)) }
    }

    @Test
    fun deletingABillKeepsWhatItPaid() = runTest {
        setUp()
        val rent = item("Rent", LocalDate.of(2027, 2, 1), 20_000_00)
        money.save(rent)
        money.pay(rent, rent.firstDue, today)
        money.skip(rent, rent.firstDue.plusMonths(1))
        money.delete(rent)
        assertEquals(listOf(null), entries().map { it.recurringId })
        assertEquals(80_000_00, balanceOf(bank))
    }

    @Test
    fun aHoldingHasOneValuePerDay() = runTest {
        setUp()
        val fund = Holding(name = "Fund", openingInvestedPaise = 10_000_00)
        money.save(fund)
        money.setValue(fund, today, 11_000_00, today)
        money.setValue(fund, today, 12_000_00, today)
        assertEquals(listOf(12_000_00L), money.holdingValues.first().map { it.valuePaise })
        refused { money.setValue(fund, today.plusDays(1), 1, today) }
    }

    @Test
    fun backupsIncludeMoneyAndOldOnesLeaveItAlone() = runTest {
        setUp()
        val rent = item("Rent", LocalDate.of(2027, 3, 1), 20_000_00)
        money.save(rent)
        money.pay(rent, rent.firstDue, today)
        val fund = Holding(name = "Fund")
        money.save(fund)
        money.setValue(fund, today, 5_00, today)
        val backup = store.exportBackup()

        finish()
        start()
        store.setUpIfNew()
        store.restoreBackup(backup)
        fun contents(text: String) = decodeBackup(text).copy(exportedAt = Instant.EPOCH)
        assertEquals(contents(backup), contents(store.exportBackup()))
        assertEquals(80_000_00, balanceOf(bank))

        // A version 1 file has no Money in it.
        store.restoreBackup(encodeBackup(decodeBackup(backup).copy(formatVersion = 1, money = null)))
        assertEquals(80_000_00, balanceOf(bank))
    }
}
