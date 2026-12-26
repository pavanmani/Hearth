package com.pavanmani.hearth.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Message
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Recurring
import com.pavanmani.hearth.rules.BillStatus
import com.pavanmani.hearth.rules.MonthTotals
import com.pavanmani.hearth.rules.Occurrence
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.groupBills
import com.pavanmani.hearth.rules.monthTotals
import com.pavanmani.hearth.rules.paiseToInput
import com.pavanmani.hearth.rules.parseRupees
import com.pavanmani.hearth.ui.AmountInput
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.LeafSoft
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.Sheet
import com.pavanmani.hearth.ui.format
import java.time.LocalDate
import java.time.YearMonth

/** Bills, income, card payments and SIPs, by when they are due. */
@Composable
fun BillsScreen(app: HearthApp, links: MoneyLinks) {
    val data = moneyData(app) ?: return
    val month = YearMonth.from(data.today)
    val all = data.occurrences(month.plusMonths(1).atEndOfMonth())
    val groups = groupBills(all, data.today)
    val totals = monthTotals(all.filter { YearMonth.from(it.dueDate) == month })

    MoneyPage(
        "Bills", MoneySection.BILLS, links,
        subtitle = "${data.today.format("MMMM")}: ${describe(totals)}",
        action = { TextButton({ links.newRecurring(EntryType.EXPENSE, null, null) }) { Text("Add a bill") } },
    ) {
        if (data.recurring.isEmpty()) {
            Hint("Add rent, EMIs, card bills, salary, SIPs and subscriptions. Hearth works out each due date and reminds you on Today.")
        }
        val sections = listOf(
            "Overdue" to groups.overdue,
            "To confirm" to groups.unconfirmed,
            "Due this week" to groups.thisWeek,
            "Later this month" to groups.laterThisMonth,
            "Next month" to groups.nextMonth,
            "Paid recently" to groups.paidRecently,
        )
        for ((title, bills) in sections) {
            PanelSection(title, bills) { bill -> BillRow(app, data, bill, onOpen = { links.recurring(bill.item.id) }) }
        }
        PanelSection("Everything that repeats", data.recurring.sortedByDescending { it.active }) { item ->
            RecurringRow(data, item, onOpen = { links.recurring(item.id) })
        }
    }
}

private fun describe(totals: MonthTotals): String {
    val varying = if (totals.varyingUnpaid > 0) " + ${totals.varyingUnpaid} varying" else ""
    val income = totals.incomeExpectedPaise + totals.incomeReceivedPaise
    val received = if (income > 0) " · income ${formatRupees(totals.incomeReceivedPaise)} of ${formatRupees(income)}" else ""
    return "${formatRupees(totals.toPayPaise)} to pay$varying · ${formatRupees(totals.paidPaise)} paid$received"
}

@Composable
fun RecurringRow(data: MoneyData, item: Recurring, onOpen: () -> Unit) {
    val next = data.occurrences(data.today.plusYears(2), listOf(item)).find { !it.status.isSettled }
    val amount = item.amountPaise?.let(::formatRupees) ?: "Varies"
    MoneyRow(
        item.name + if (item.active) "" else " (paused)",
        amount + (next?.let { " · next ${it.dueDate.format("d MMM")}" } ?: ""),
        onOpen,
    ) {}
}

private fun dueText(bill: Occurrence, today: LocalDate): String {
    val day = when (bill.dueDate) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        today.minusDays(1) -> "yesterday"
        else -> bill.dueDate.format("d MMM")
    }
    return when (bill.status) {
        BillStatus.OVERDUE -> "Overdue · was due $day"
        BillStatus.UNCONFIRMED -> "Entered by autopay for $day · did it go through?"
        BillStatus.PAID -> (if (bill.item.type == EntryType.INCOME) "Received " else "Paid ") + (bill.entry?.date ?: bill.dueDate).format("d MMM")
        BillStatus.SKIPPED -> "Skipped (due $day)"
        BillStatus.DUE, BillStatus.UPCOMING -> "Due $day"
    }
}

private fun verb(item: Recurring) = when (item.type) {
    EntryType.INCOME -> "Mark received"
    EntryType.INVEST -> "Mark invested"
    else -> "Mark paid"
}

/** One due date and what you can do about it. A known amount is paid in one tap, with Undo. */
@Composable
fun BillRow(app: HearthApp, data: MoneyData, bill: Occurrence, onOpen: () -> Unit) {
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val money = app.store.money
    val item = bill.item
    val amount = bill.entry?.takeIf { bill.status != BillStatus.SKIPPED }?.amountPaise ?: item.amountPaise ?: data.suggested(item)
    val undo: suspend () -> Unit = { money.undo(item, bill.dueDate) }

    fun pay() {
        if (amount == null || amount <= 0) {
            sheetOpen = true
        } else {
            app.change {
                money.pay(item, bill.dueDate, data.today)
                app.message.value = Message("${item.name}: ${formatRupees(amount)} ${if (item.type == EntryType.INCOME) "received" else "paid"}", undo)
            }
        }
    }

    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val skipped = bill.status == BillStatus.SKIPPED
                    Text(
                        item.name, Modifier.weight(1f, fill = false),
                        color = if (skipped) Muted else Ink, textDecoration = if (skipped) TextDecoration.LineThrough else null,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (item.autopay) Badge("Autopay", LeafSoft)
                }
                val late = bill.status == BillStatus.OVERDUE
                Text(
                    "${dueText(bill, data.today)} · ${amount?.let(::formatRupees) ?: "amount varies"}",
                    color = if (late) Chili else Muted, fontWeight = if (late) FontWeight.SemiBold else null,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            when (bill.status) {
                BillStatus.PAID, BillStatus.SKIPPED -> TextButton({ app.change(undo) }) { Text("Undo") }
                BillStatus.UNCONFIRMED -> {}
                else -> OutlinedIconButton(::pay) {
                    Icon(painterResource(R.drawable.ic_check), "${verb(item)}: ${item.name}", tint = Leaf)
                }
            }
        }
        if (bill.status == BillStatus.UNCONFIRMED) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Change or skip", { sheetOpen = true }, Modifier.weight(1f))
                PrimaryButton("Confirm", {
                    app.change {
                        money.pay(item, bill.dueDate, data.today)
                        app.message.value = Message("${item.name} confirmed")
                    }
                }, Modifier.weight(1f))
            }
        }
    }
    if (sheetOpen) PaySheet(app, data, bill, amount, onClose = { sheetOpen = false })
}

/** Pays, confirms or skips one due date, with your own amount, date and account. */
@Composable
fun PaySheet(app: HearthApp, data: MoneyData, bill: Occurrence, suggested: Long?, onClose: () -> Unit) {
    val saving = rememberSaving(app)
    val item = bill.item
    val income = item.type == EntryType.INCOME
    val confirming = bill.status == BillStatus.UNCONFIRMED
    var amount by rememberSaveable { mutableStateOf(paiseToInput(suggested?.takeIf { it > 0 })) }
    var date by rememberSaveable { mutableStateOf(bill.entry?.date ?: data.today) }
    var accountId by rememberSaveable { mutableStateOf(bill.entry?.accountId ?: item.accountId) }
    val paise = parseRupees(amount)?.takeIf { it > 0 }

    Sheet(item.name, onClose) {
        val statement = data.suggested(item)?.let { " · statement says ${formatRupees(it)}" } ?: ""
        Text("Due ${bill.dueDate.format("d MMMM")}$statement", color = Muted)
        Field(if (income) "Amount received" else "Amount paid") { AmountInput(amount, { amount = it }, large = true) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field("On", Modifier.weight(1f)) { DateInput(date, { date = it }, max = data.today) }
            Field(if (income) "Into" else "From", Modifier.weight(1f)) { AccountSelect(data, accountId, { accountId = it }) }
        }
        Problem(saving)
        PrimaryButton(
            if (confirming) "Confirm" else verb(item),
            { saving.run({ app.store.money.pay(item, bill.dueDate, data.today, paise, date, accountId) }, onClose) },
            Modifier.fillMaxWidth(), enabled = paise != null && !saving.busy,
        )
        SecondaryButton(
            if (confirming) "It didn't happen" else "Skip this time",
            {
                saving.run({ app.store.money.skip(item, bill.dueDate) }) {
                    app.message.value = Message("${item.name} skipped this time") { app.store.money.undo(item, bill.dueDate) }
                    onClose()
                }
            },
            Modifier.fillMaxWidth(), enabled = !saving.busy,
        )
    }
}
