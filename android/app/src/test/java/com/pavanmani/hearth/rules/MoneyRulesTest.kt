package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.HoldingValue
import com.pavanmani.hearth.model.MoneyCategory
import com.pavanmani.hearth.model.Recurring
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

// The same cases as backend/Hearth.Api.Tests/Money, so both apps have to give the same answers.

private fun d(text: String) = LocalDate.parse(text)

private fun account(kind: AccountKind, opening: Long = 0, openedOn: String = "2027-01-01", statementDay: Int? = null, dueDay: Int? = null) =
    Account(name = kind.name, kind = kind, openingBalancePaise = opening, openingDate = d(openedOn), statementDay = statementDay, dueDay = dueDay)

private fun entry(
    type: EntryType,
    amount: Long,
    date: String,
    account: Account = account(AccountKind.BANK),
    to: Account? = null,
    holding: Holding? = null,
    category: MoneyCategory? = null,
    tags: List<String> = emptyList(),
    status: EntryStatus = EntryStatus.CONFIRMED,
) = Entry(
    date = d(date), type = type, amountPaise = amount, accountId = account.id, toAccountId = to?.id,
    holdingId = holding?.id, categoryId = category?.id, tags = tags, status = status,
)

class LedgerTest {
    private val bank = account(AccountKind.BANK)

    @Test
    fun `the balance counts every type, but not skipped entries or ones before the opening date`() {
        val bank = account(AccountKind.BANK, 1_00_000_00, "2027-01-10")
        val card = account(AccountKind.CARD, -5_000_00)
        val fund = Holding(name = "Fund")
        val entries = listOf(
            entry(EntryType.EXPENSE, 500_00, "2027-01-05", bank),
            entry(EntryType.INCOME, 90_000_00, "2027-01-31", bank),
            entry(EntryType.EXPENSE, 1_200_00, "2027-02-01", bank),
            entry(EntryType.TRANSFER, 5_000_00, "2027-02-02", bank, to = card),
            entry(EntryType.INVEST, 10_000_00, "2027-02-05", bank, holding = fund),
            entry(EntryType.REDEEM, 2_000_00, "2027-02-06", bank, holding = fund),
            entry(EntryType.ADJUSTMENT, -300_00, "2027-02-07", bank),
            entry(EntryType.EXPENSE, 999_00, "2027-02-08", bank, status = EntryStatus.SKIPPED),
        )
        assertEquals(1_75_500_00, balance(bank, entries))
        assertEquals(0, balance(card, entries))
    }

    @Test
    fun `loan payments lower what is owed`() {
        val loan = account(AccountKind.LOAN, -5_00_000_00)
        assertEquals(-4_80_000_00, balance(loan, listOf(entry(EntryType.TRANSFER, 20_000_00, "2027-02-05", bank, to = loan))))
    }

    @Test
    fun `a card statement counts spending up to its day, less payments after`() {
        val card = account(AccountKind.CARD, statementDay = 5, dueDay = 25)
        val entries = listOf(
            entry(EntryType.EXPENSE, 3_000_00, "2027-02-20", card),
            entry(EntryType.EXPENSE, 2_000_00, "2027-03-05", card), // on the day: in this statement
            entry(EntryType.EXPENSE, 1_000_00, "2027-03-06", card), // the next one
            entry(EntryType.TRANSFER, 1_500_00, "2027-03-10", bank, to = card),
        )
        assertEquals(
            CardStatement(d("2027-03-05"), d("2027-03-25"), 5_000_00, 1_500_00, 3_500_00, estimated = false),
            cardStatement(card, entries, d("2027-03-12")),
        )
        assertEquals(4_500_00, owed(balance(card, entries)))
    }

    @Test
    fun `before the statement day, last month's statement counts`() {
        val card = account(AccountKind.CARD, -2_000_00, statementDay = 20, dueDay = 8)
        val statement = cardStatement(card, emptyList(), d("2027-03-10"))!!
        assertEquals(listOf(d("2027-02-20"), d("2027-03-08")), listOf(statement.statementDate, statement.dueDate))
        assertEquals(2_000_00, statement.amountDuePaise)
    }

    @Test
    fun `a card added after its statement closed uses today's balance`() {
        val card = account(AccountKind.CARD, -7_000_00, "2027-03-08", statementDay = 5, dueDay = 25)
        val statement = cardStatement(card, emptyList(), d("2027-03-10"))!!
        assertTrue(statement.estimated)
        assertEquals(7_000_00, statement.amountDuePaise)
    }

    @Test
    fun `day 31 becomes the last day of a short month`() {
        assertEquals(d("2027-02-28"), lastDayOnOrBefore(31, d("2027-03-15")))
        assertEquals(d("2027-03-31"), nextDayAfter(31, d("2027-03-01")))
        assertEquals(d("2027-04-30"), nextDayAfter(31, d("2027-03-31")))
    }

    @Test
    fun `money added after the last value makes a holding's value an estimate`() {
        val fund = Holding(name = "Fund", openingInvestedPaise = 1_00_000_00)
        val values = listOf(HoldingValue(fund.id, d("2027-01-31"), 1_10_000_00), HoldingValue(fund.id, d("2027-02-28"), 1_25_000_00))
        val entries = listOf(
            entry(EntryType.INVEST, 10_000_00, "2027-02-05", holding = fund),
            entry(EntryType.INVEST, 10_000_00, "2027-03-05", holding = fund),
            entry(EntryType.REDEEM, 5_000_00, "2027-03-06", holding = fund),
        )
        val summary = holdingSummary(fund, values, entries)
        assertEquals(HoldingSummary(1_15_000_00, 1_30_000_00, estimated = true, valueDate = d("2027-02-28")), summary)
        assertEquals(15_000_00, summary.gainPaise)
    }

    @Test
    fun `a holding with no value yet is worth what was invested`() {
        val summary = holdingSummary(Holding(name = "FD", openingInvestedPaise = 50_000_00), emptyList(), emptyList())
        assertEquals(HoldingSummary(50_000_00, 50_000_00, estimated = true, valueDate = null), summary)
    }

    @Test
    fun `net worth subtracts cards and loans`() {
        val accounts = listOf(AccountKind.BANK, AccountKind.CASH, AccountKind.CARD, AccountKind.LOAN).map { account(it) }
        val balances = accounts.map { it.id }.zip(listOf(80_000_00L, 2_000_00L, -12_000_00L, -3_00_000_00L)).toMap()
        val worth = netWorth(accounts, balances, listOf(HoldingSummary(0, 4_00_000_00, false, null)))
        assertEquals(NetWorth(82_000_00, 4_00_000_00, -12_000_00, -3_00_000_00), worth)
        assertEquals(1_70_000_00, worth.totalPaise)
    }

    @Test
    fun `owing more than expected on a loan is interest`() {
        val loan = account(AccountKind.LOAN)
        val interest = reconcileAdjustment(loan, -4_80_000_00, -4_83_000_00, d("2027-03-01"), "interest")!!
        assertEquals(listOf(-3_000_00L, "interest"), listOf(interest.amountPaise, interest.categoryId))
        assertNull(reconcileAdjustment(loan, 5, 5, d("2027-03-01"), "interest"))
        assertNull(reconcileAdjustment(bank, 100, 50, d("2027-03-01"), "interest")!!.categoryId)
    }
}

class ScheduleTest {
    private fun item(
        firstDue: String, every: Int? = 1, endsOn: String? = null, amount: Long? = 1000,
        type: EntryType = EntryType.EXPENSE, active: Boolean = true, autopay: Boolean = false,
    ) = Recurring(
        name = "Rent", type = type, amountPaise = amount, accountId = "bank", firstDue = d(firstDue),
        everyMonths = every, endsOn = endsOn?.let(::d), active = active, autopay = autopay,
    )

    private fun paid(item: Recurring, due: String, status: EntryStatus = EntryStatus.CONFIRMED, date: String = due) =
        entryFor(item, d(due), item.amountPaise ?: 0, status, d(date))

    private fun since(date: String): (Recurring) -> LocalDate = { d(date) }

    @Test
    fun `day 31 falls on the last day of February and goes back to 31`() {
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30").map(::d), item("2027-01-31").dueDates(d("2027-04-30")))
        assertEquals(listOf("2028-01-30", "2028-02-29", "2028-03-30").map(::d), item("2028-01-30").dueDates(d("2028-03-31")))
    }

    @Test
    fun `intervals cross the end of a year`() {
        val expected = mapOf(
            2 to listOf("2026-11-15", "2027-01-15", "2027-03-15"),
            3 to listOf("2026-11-15", "2027-02-15", "2027-05-15"),
            6 to listOf("2026-11-15", "2027-05-15", "2027-11-15"),
            12 to listOf("2026-11-15", "2027-11-15", "2028-11-15"),
        )
        for ((every, dates) in expected) assertEquals(dates.map(::d), item("2026-11-15", every).dueDates(d(dates.last())))
    }

    @Test
    fun `it stops at the end date, a one-off has one date, and a paused item has none`() {
        assertEquals(3, item("2027-01-05", endsOn = "2027-03-05").dueDates(d("2027-12-31")).size)
        assertEquals(listOf(d("2027-01-05")), item("2027-01-05", every = null).dueDates(d("2030-01-01")))
        assertEquals(emptyList<LocalDate>(), item("2027-01-05", active = false).dueDates(d("2030-01-01")))
        assertTrue(item("2027-01-31", active = false).isDueOn(d("2027-02-28")))
        assertFalse(item("2027-01-31").isDueOn(d("2027-02-27")))
    }

    @Test
    fun `the status comes from the entry, or else from the date`() {
        val rent = item("2027-01-01")
        val entries = listOf(paid(rent, "2027-01-01"), paid(rent, "2027-02-01", EntryStatus.SKIPPED))
        val all = occurrences(listOf(rent), entries, d("2027-05-31"), d("2027-03-29"), since("2026-12-01"))
        assertEquals(
            listOf(BillStatus.PAID, BillStatus.SKIPPED, BillStatus.OVERDUE, BillStatus.DUE, BillStatus.UPCOMING),
            all.map { it.status },
        )
        assertEquals(listOf(d("2027-03-01"), d("2027-04-01")), needsAttention(all, d("2027-03-29")).map { it.dueDate })
    }

    @Test
    fun `dates from before the item was added are ignored`() {
        val all = occurrences(listOf(item("2027-01-01")), emptyList(), d("2027-03-31"), d("2027-03-15"), since("2027-02-20"))
        assertEquals(listOf(d("2027-03-01") to BillStatus.OVERDUE), all.map { it.dueDate to it.status })
    }

    @Test
    fun `history stays on the old date when the due day changes, and when paused`() {
        val rent = item("2027-01-01")
        val january = paid(rent, "2027-01-01")
        fun shown(item: Recurring) =
            occurrences(listOf(item), listOf(january), d("2027-01-31"), d("2027-01-20"), since("2026-12-01")).map { it.dueDate to it.status }

        assertEquals(
            listOf(d("2027-01-01") to BillStatus.PAID, d("2027-01-05") to BillStatus.OVERDUE),
            shown(rent.copy(firstDue = d("2027-01-05"))),
        )
        assertEquals(listOf(d("2027-01-01") to BillStatus.PAID), shown(rent.copy(active = false)))
    }

    @Test
    fun `groups and month totals`() {
        val today = d("2027-03-10")
        val rent = item("2027-03-01", amount = 20_000_00)
        val phone = item("2027-03-12", amount = 499_00)
        val power = item("2027-03-25", amount = null)
        val salary = item("2027-03-31", amount = 90_000_00, type = EntryType.INCOME)
        val sip = item("2027-04-05", amount = 5_000_00, type = EntryType.INVEST)
        val all = occurrences(
            listOf(rent, phone, power, salary, sip), listOf(paid(rent, "2027-03-01", date = "2027-03-02")),
            d("2027-04-30"), today, since("2027-01-01"),
        )

        val groups = groupBills(all, today)
        assertEquals(listOf(phone), groups.thisWeek.map { it.item })
        assertEquals(listOf(power, salary), groups.laterThisMonth.map { it.item })
        assertTrue(sip in groups.nextMonth.map { it.item })
        assertEquals(listOf(rent), groups.paidRecently.map { it.item })
        assertEquals(MonthTotals(499_00, 1, 20_000_00, 90_000_00, 0), monthTotals(all.filter { it.dueDate.monthValue == 3 }))
    }

    @Test
    fun `autopay covers dates up to today that have no entry`() {
        val salary = item("2027-01-31", type = EntryType.INCOME, autopay = true)
        val due = dueForAutopost(listOf(salary, item("2027-01-01")), listOf(paid(salary, "2027-01-31")), d("2027-03-31"), since("2027-01-01"))
        assertEquals(listOf(d("2027-02-28"), d("2027-03-31")), due.map { it.dueDate })
    }

    @Test
    fun `calendar links repeat on the last day of short months`() {
        assertNull(repeatRule(item("2027-01-31", every = null)))
        assertEquals("RRULE:FREQ=MONTHLY", repeatRule(item("2027-01-05")))
        assertEquals("RRULE:FREQ=MONTHLY;BYMONTHDAY=-1", repeatRule(item("2027-01-31")))
        assertEquals("RRULE:FREQ=MONTHLY;INTERVAL=3;BYMONTHDAY=30,-1;BYSETPOS=1", repeatRule(item("2027-01-30", every = 3)))
        assertEquals("RRULE:FREQ=YEARLY;UNTIL=20300101", repeatRule(item("2027-01-31", every = 12, endsOn = "2030-01-01")))
    }
}

class ReportsTest {
    private val food = MoneyCategory(name = "Food")
    private val groceries = MoneyCategory(name = "Groceries", parentId = food.id)
    private val eatingOut = MoneyCategory(name = "Eating out", parentId = food.id)
    private val fees = MoneyCategory(name = "Fees")
    private val categories = listOf(food, groceries, eatingOut, fees)
    private val entries = listOf(
        entry(EntryType.EXPENSE, 2_000_00, "2027-03-02", category = groceries, tags = listOf("home")),
        entry(EntryType.EXPENSE, 800_00, "2027-03-03", category = eatingOut, tags = listOf("office", "friday")),
        entry(EntryType.EXPENSE, 200_00, "2027-03-04", category = food),
        entry(EntryType.EXPENSE, 150_00, "2027-03-05"),
        entry(EntryType.ADJUSTMENT, -3_000_00, "2027-03-06", category = fees), // loan interest: spending
        entry(EntryType.ADJUSTMENT, 500_00, "2027-03-06"), // a correction: not spending
        entry(EntryType.TRANSFER, 9_000_00, "2027-03-07"),
        entry(EntryType.INVEST, 5_000_00, "2027-03-08"),
        entry(EntryType.EXPENSE, 700_00, "2027-03-09", category = groceries, status = EntryStatus.SKIPPED),
        entry(EntryType.INCOME, 90_000_00, "2027-03-31"),
        entry(EntryType.EXPENSE, 1_000_00, "2027-02-10", category = groceries),
    )
    private val march = entries.inMonth(YearMonth.of(2027, 3))

    @Test
    fun `subcategories add up into their category`() {
        val items = spendByCategory(march, categories)
        assertEquals(listOf("Fees" to 3_000_00L, "Food" to 3_000_00L, "Uncategorised" to 150_00L), items.map { it.name to it.amountPaise })
        assertEquals(listOf("Food"), items.filter { it.hasChildren }.map { it.name })
    }

    @Test
    fun `opening a category shows its parts`() = assertEquals(
        listOf("Groceries" to 2_000_00L, "Eating out" to 800_00L, "Food (general)" to 200_00L),
        spendByCategory(march, categories, food.id).map { it.name to it.amountPaise },
    )

    @Test
    fun `an entry counts under each of its tags`() = assertEquals(
        mapOf("No tag" to 3_350_00L, "#home" to 2_000_00L, "#friday" to 800_00L, "#office" to 800_00L),
        spendByTag(march).associate { it.name to it.amountPaise },
    )

    @Test
    fun `the trend lists months oldest first`() = assertEquals(
        listOf(
            MonthFlow(YearMonth.of(2027, 1), 0, 0),
            MonthFlow(YearMonth.of(2027, 2), 1_000_00, 0),
            MonthFlow(YearMonth.of(2027, 3), 6_150_00, 90_000_00),
        ),
        trend(entries, YearMonth.of(2027, 3), 3),
    )
}

class MoneyChecksTest {
    private val bank = account(AccountKind.BANK)
    private val archived = bank.copy(id = "old", archived = true)
    private val food = MoneyCategory(name = "Food")
    private val salary = MoneyCategory(name = "Salary", kind = CategoryKind.INCOME)

    private fun refused(work: () -> Unit) {
        assertThrows(RuleException::class.java) { work() }
    }

    private fun check(type: EntryType, at: PointsAt, amount: Long = 100, newMoney: Boolean = true, date: String = "2027-02-01") =
        checked(entry(type, amount, date), at, newMoney)

    @Test
    fun `tags are tidied`() {
        assertEquals(listOf("goa-trip", "office", "food"), tidyTags(listOf(" #Goa-Trip ", "office", "OFFICE", " ", "#", "food,office")))
        refused { tidyTags(List(11) { "t$it" }) }
    }

    @Test
    fun `entry rules`() {
        check(EntryType.EXPENSE, PointsAt(bank, category = food))
        check(EntryType.INCOME, PointsAt(bank, category = salary))
        check(EntryType.EXPENSE, PointsAt(archived), newMoney = false) // editing old history is fine

        refused { check(EntryType.EXPENSE, PointsAt(bank, category = salary)) }
        refused { check(EntryType.EXPENSE, PointsAt(bank), amount = 0) }
        refused { check(EntryType.EXPENSE, PointsAt(null)) }
        refused { check(EntryType.EXPENSE, PointsAt(archived)) }
        refused { check(EntryType.EXPENSE, PointsAt(bank), date = "2026-12-31") } // before the account opened
        refused { check(EntryType.TRANSFER, PointsAt(bank)) }
        refused { check(EntryType.TRANSFER, PointsAt(bank, to = bank)) }
        refused { check(EntryType.TRANSFER, PointsAt(bank, to = account(AccountKind.CASH), category = food)) }
        refused { check(EntryType.INVEST, PointsAt(bank)) }
    }

    @Test
    fun `category rules`() {
        val groceries = MoneyCategory(name = "Groceries", parentId = food.id)
        checked(MoneyCategory(name = "Veg", parentId = food.id), food, hasChildren = false)
        refused { checked(MoneyCategory(name = "X", parentId = groceries.id), groceries, hasChildren = false) }
        refused { checked(MoneyCategory(name = "X", kind = CategoryKind.INCOME, parentId = food.id), food, hasChildren = false) }
        refused { checked(MoneyCategory(name = "X", parentId = food.id), food, hasChildren = true) }
        refused { checked(MoneyCategory(name = " "), null, hasChildren = false) }
    }

    @Test
    fun `account and recurring rules`() {
        checked(account(AccountKind.CARD, statementDay = 5, dueDay = 25).copy(last4 = "4242"))
        refused { checked(bank.copy(last4 = "1234567812345678")) }
        refused { checked(bank.copy(statementDay = 5)) }
        refused { checked(account(AccountKind.CARD, dueDay = 32)) }

        val rent = Recurring(name = "Rent", amountPaise = 100, accountId = bank.id, firstDue = d("2027-01-01"))
        checked(rent.copy(link = "https://example.com/pay"), PointsAt(bank))
        refused { checked(rent.copy(type = EntryType.REDEEM), PointsAt(bank)) }
        refused { checked(rent.copy(everyMonths = 4), PointsAt(bank)) }
        refused { checked(rent.copy(link = "javascript:alert(1)"), PointsAt(bank)) }
        refused { checked(rent.copy(endsOn = d("2026-01-01")), PointsAt(bank)) }
    }
}

class RupeesTest {
    @Test
    fun `uses Indian grouping, and paise only when there are some`() {
        assertEquals("₹1,23,456", formatRupees(1_23_456_00))
        assertEquals("₹12,34,56,789", formatRupees(12_34_56_789_00))
        assertEquals("₹1,234.50", formatRupees(1_234_50))
        assertEquals("₹0", formatRupees(0))
        assertEquals("−₹500", formatRupees(-500_00))
    }

    @Test
    fun `has a short form`() = assertEquals(
        listOf("₹1.3L", "₹45.6K", "₹820", "₹2Cr"),
        listOf(1_25_000_00L, 45_600_00L, 820_00L, 2_00_00_000_00L).map(::formatRupeesShort),
    )

    @Test
    fun `reads what people type and refuses the rest`() {
        val typed = mapOf("1,234.50" to 1_234_50L, "₹ 500" to 500_00L, ".5" to 50L, "12." to 12_00L, "0.07" to 7L)
        for ((text, paise) in typed) assertEquals(text, paise, parseRupees(text))
        for (bad in listOf("", "-5", "1.234", "abc", "1e5", ".", "₹", "9".repeat(30))) assertNull(bad, parseRupees(bad))
        for (paise in listOf(0L, 7L, 50L, 1_234_50L, 99_999_00L)) assertEquals(paise, parseRupees(paiseToInput(paise)))
    }
}
