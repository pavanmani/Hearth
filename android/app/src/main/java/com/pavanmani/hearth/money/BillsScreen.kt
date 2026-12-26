package com.pavanmani.hearth.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.pavanmani.hearth.rules.StillToPay
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.groupBills
import com.pavanmani.hearth.rules.monthTotals
import com.pavanmani.hearth.rules.occurrences
import com.pavanmani.hearth.rules.paiseToInput
import com.pavanmani.hearth.rules.parseRupees
import com.pavanmani.hearth.rules.stillToPay
import com.pavanmani.hearth.ui.AmountInput
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.ChiliSoft
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.IconTile
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.LateStyle
import com.pavanmani.hearth.ui.MoneyStyle
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.PageStyle
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.Sheet
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.lateLabel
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

    val toPay = stillToPay(all, data.today)
    MoneyPage(
        MoneySection.BILLS, links, "Still to pay in ${data.today.format("MMMM")}", toPay.paise,
        action = { SecondaryButton("Add a bill", { links.newRecurring(EntryType.EXPENSE, null, null) }, color = Surface) },
        below = { Text(describe(totals, toPay), color = OnHeader) },
    ) {
        if (data.recurring.isEmpty()) {
            Hint("Add rent, EMIs, card bills, salary and SIPs. Hearth works out each due date and reminds you on Today.")
        }
        PanelSection("Late", groups.overdue, color = ChiliSoft) { bill ->
            BillRow(app, data, bill, onOpen = { links.recurring(bill.item.id) }, tile = LateStyle)
        }
        GoalsToFill(app, data, onOpen = links.goal)
        val sections = listOf(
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

private fun describe(totals: MonthTotals, toPay: StillToPay): String {
    val income = totals.incomeExpectedPaise + totals.incomeReceivedPaise
    return listOfNotNull(
        if (toPay.varying > 0) "plus ${toPay.varying} with a varying amount" else null,
        "${formatRupees(totals.paidPaise)} paid",
        if (income > 0) "${formatRupees(totals.incomeReceivedPaise)} of ${formatRupees(income)} income received" else null,
    ).joinToString(", ")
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

/** Such as "4 days late" or "Due tomorrow". */
fun dueText(bill: Occurrence, today: LocalDate): String {
    val day = when (bill.dueDate) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        today.minusDays(1) -> "yesterday"
        else -> bill.dueDate.format("d MMM")
    }
    return when (bill.status) {
        BillStatus.OVERDUE -> lateLabel(bill.dueDate, today)
        BillStatus.UNCONFIRMED -> "Did it go through? Autopay entered it for $day"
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
fun BillRow(app: HearthApp, data: MoneyData, bill: Occurrence, onOpen: () -> Unit, tile: PageStyle = MoneyStyle) {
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

    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = onOpen).heightIn(min = 72.dp).padding(16.dp, 12.dp), Arrangement.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(R.drawable.ic_wallet, tile)
            Column(Modifier.weight(1f)) {
                val skipped = bill.status == BillStatus.SKIPPED
                Text(
                    item.name, color = if (skipped) Muted else Ink, fontWeight = FontWeight.SemiBold,
                    textDecoration = if (skipped) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val late = bill.status == BillStatus.OVERDUE
                Text(
                    "${dueText(bill, data.today)}, ${amount?.let(::formatRupees) ?: "amount varies"}" + if (item.autopay && !bill.status.isSettled) ", autopay" else "",
                    color = if (late) Chili else Muted, fontWeight = if (late) FontWeight.SemiBold else null,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            // A screen reader says which bill the button is for.
            val named = Modifier.semantics { contentDescription = "${verb(item)}: ${item.name}" }
            when (bill.status) {
                BillStatus.PAID, BillStatus.SKIPPED -> TextButton({ app.change(undo) }) { Text("Undo") }
                BillStatus.UNCONFIRMED -> {}
                // Autopay enters itself on the day, so there is nothing to press before it.
                BillStatus.UPCOMING -> if (!item.autopay) SecondaryButton(verb(item), ::pay, named)
                BillStatus.OVERDUE, BillStatus.DUE -> PrimaryButton(verb(item), ::pay, named)
            }
        }
        if (bill.status == BillStatus.UNCONFIRMED) {
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Yes, confirm", {
                    app.change {
                        money.pay(item, bill.dueDate, data.today)
                        app.message.value = Message("${item.name} confirmed")
                    }
                }, Modifier.weight(1f))
                SecondaryButton("Change or skip", { sheetOpen = true }, Modifier.weight(1f))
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
            Modifier.fillMaxWidth(), enabled = !saving.busy, color = Surface,
        )
    }
}
