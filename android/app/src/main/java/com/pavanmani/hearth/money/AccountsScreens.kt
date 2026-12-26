package com.pavanmani.hearth.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Message
import com.pavanmani.hearth.data.Removed
import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.now
import com.pavanmani.hearth.rules.BillStatus
import com.pavanmani.hearth.rules.CardStatement
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.netWorth
import com.pavanmani.hearth.rules.occurrences
import com.pavanmani.hearth.rules.owed
import com.pavanmani.hearth.rules.paiseToInput
import com.pavanmani.hearth.rules.parseRupees
import com.pavanmani.hearth.ui.AmountInput
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.FormPage
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.MoneyMid
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.Page
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.SelectBox
import com.pavanmani.hearth.ui.Sheet
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.TextInput
import com.pavanmani.hearth.ui.Turmeric
import com.pavanmani.hearth.ui.format
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.flow.map

private val groups = listOf(
    "Bank and cash" to listOf(AccountKind.BANK, AccountKind.CASH, AccountKind.WALLET),
    "Credit cards" to listOf(AccountKind.CARD),
    "Loans" to listOf(AccountKind.LOAN),
)

@Composable
fun AccountsScreen(app: HearthApp, links: MoneyLinks) {
    val data = moneyData(app) ?: return
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val (archived, open) = data.accounts.partition { it.archived }
    val worth = netWorth(data.accounts, data.balances, emptyList())
    val debts = -(worth.cardsPaise + worth.loansPaise)
    MoneyPage(
        MoneySection.ACCOUNTS, links, "In bank and cash", worth.bankCashPaise,
        numberColor = if (worth.bankCashPaise < 0) Chili else Ink,
        action = { SecondaryButton("Add an account", { links.editAccount(null) }, color = Surface) },
        below = { if (debts > 0) Text("${formatRupees(debts)} owed on cards and loans", color = OnHeader) },
    ) {
        if (open.isEmpty()) {
            Hint("Start with your bank accounts, cash, cards and loans, each with today's balance. Everything you log then keeps them up to date.")
        }
        for ((title, kinds) in groups) {
            PanelSection(title, open.filter { it.kind in kinds }) { AccountRow(data, it, onOpen = { links.account(it.id) }) }
        }
        if (archived.isNotEmpty()) {
            TextButton({ showArchived = !showArchived }, Modifier.padding(horizontal = 8.dp)) {
                Text("${if (showArchived) "Hide" else "Show"} archived (${archived.size})")
            }
            if (showArchived) PanelSection(null, archived) { AccountRow(data, it, onOpen = { links.account(it.id) }) }
        }
    }
}

@Composable
private fun AccountRow(data: MoneyData, account: Account, onOpen: () -> Unit) {
    val balance = data.balanceOf(account)
    val statement = data.statement(account)
    val detail = if (statement?.dueDate != null && statement.amountDuePaise > 0) {
        "${formatRupees(statement.amountDuePaise)} due ${statement.dueDate.format("d MMM")}"
    } else {
        account.institution ?: account.kind.label
    }
    Column(Modifier.clickable(onClick = onOpen)) {
        MoneyRow(account.name + (account.last4?.let { " •• $it" } ?: ""), detail, onClick = null) {
            if (account.kind.isDebt) {
                Amount(formatRupees(owed(balance)))
                Text("owed", color = Muted, style = MaterialTheme.typography.bodySmall)
            } else {
                Amount(formatRupees(balance), if (balance < 0) Chili else Ink)
            }
        }
        val limit = account.creditLimitPaise ?: 0
        if (limit > 0) {
            val used = owed(balance).toFloat() / limit
            Bar(used.coerceIn(0f, 1f), if (used > 0.75f) Chili else if (used > 0.3f) Turmeric else MoneyMid, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
        }
    }
}

/** One account: its balance, its card statement and bill, and its entries. */
@Composable
fun AccountScreen(app: HearthApp, accountId: String, links: MoneyLinks, onBack: () -> Unit) {
    val data = moneyData(app) ?: return
    val account = data.account(accountId)
    if (account == null) {
        PageHeader("Account not found", onBack = onBack)
        return
    }
    var reconciling by rememberSaveable { mutableStateOf(false) }
    val debt = account.kind.isDebt
    val balance = data.balanceOf(account)
    val statement = data.statement(account)
    val bill = data.recurring.find { it.toAccountId == account.id && it.active }

    Page {
        val about = listOfNotNull(account.kind.label, account.institution, account.last4?.let { "•• $it" }, if (account.archived) "archived" else null)
        PageHeader(account.name, about.joinToString(", "), onBack, action = { SecondaryButton("Edit", { links.editAccount(account.id) }, color = Surface) }) {
            BigNumber(
                if (debt) "You owe" else "Balance",
                if (debt) owed(balance) else balance,
                if (!debt && balance < 0) Chili else Ink,
            ) {
                if (statement != null) StatementText(statement, account, owed(balance))
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Reconcile", { reconciling = true }, color = Surface)
                    if (debt && !account.archived) {
                        SecondaryButton("Pay something now", { links.newEntry(EntryType.TRANSFER, null, account.id, null) }, color = Surface)
                    }
                }
                if (account.kind == AccountKind.CARD && bill == null && !account.archived) {
                    TextButton({ links.newRecurring(EntryType.TRANSFER, account.id, null) }) { Text("Add its monthly bill") }
                }
            }
        }
        if (bill != null) {
            val soon = data.occurrences(YearMonth.from(data.today).atEndOfMonth(), listOf(bill))
                .filter { !it.status.isSettled || it.status == BillStatus.UNCONFIRMED }
            PanelSection("Bill", soon) { BillRow(app, data, it, onOpen = { links.recurring(bill.id) }) }
        }
        val entries = data.entries.filter { (it.accountId == account.id || it.toAccountId == account.id) && it.status != EntryStatus.SKIPPED }
        PanelSection("Recent entries", entries.take(30), action = {
            TextButton({ links.activity(null, account.id, null, null) }) { Text("All") }
        }) { EntryRow(it, data, onOpen = { links.entry(it.id) }, showDate = true) }
        val opening = if (debt) "amount owed ${formatRupees(-account.openingBalancePaise)}" else "balance ${formatRupees(account.openingBalancePaise)}"
        Text(
            "Opening $opening on ${account.openingDate.format("d MMM yyyy")}.",
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp), color = Muted, style = MaterialTheme.typography.bodySmall,
        )
    }
    if (reconciling) ReconcileSheet(app, account, balance, onClose = { reconciling = false })
}

@Composable
private fun StatementText(statement: CardStatement, account: Account, owed: Long) {
    Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(4.dp)) {
        val note = if (statement.estimated) " (estimated: the card was added after it closed)" else ""
        Text("Statement ${statement.statementDate.format("d MMM")}: ${formatRupees(statement.statementPaise)}$note", color = Ink)
        val by = statement.dueDate?.let { " by ${it.format("d MMM")}" } ?: ""
        Text(if (statement.amountDuePaise > 0) "Still due: ${formatRupees(statement.amountDuePaise)}$by" else "Nothing left to pay on it.", color = Ink)
        account.creditLimitPaise?.let { Text("Available: ${formatRupees(it - owed)} of ${formatRupees(it)}", color = OnHeader) }
    }
}

@Composable
private fun ReconcileSheet(app: HearthApp, account: Account, balance: Long, onClose: () -> Unit) {
    val saving = rememberSaving(app)
    val debt = account.kind.isDebt
    val current = if (debt) owed(balance) else balance
    var actual by rememberSaveable { mutableStateOf(if (current >= 0) paiseToInput(current) else "") }
    val paise = parseRupees(actual)
    val who = when (account.kind) {
        AccountKind.LOAN -> "the lender shows"
        AccountKind.CARD -> "the card app shows"
        AccountKind.CASH -> "you really have"
        else -> "the bank or app shows"
    }
    Sheet("Reconcile", onClose) {
        Text(
            "Hearth says ${if (debt) "you owe" else "the balance is"} ${formatRupees(current)}. Type what $who. The difference is recorded as an adjustment" +
                if (account.kind == AccountKind.LOAN) ", and owing more counts as loan interest." else ".",
            color = Muted,
        )
        Field(if (debt) "Actual amount owed" else "Actual balance") { AmountInput(actual, { actual = it }, large = true) }
        Problem(saving)
        PrimaryButton("Save", {
            if (paise != null) {
                saving.run({ app.store.money.reconcile(account, paise, LocalDate.now()) }) {
                    app.message.value = Message(if (paise == current) "It already matches" else "Adjusted by ${formatRupees(abs(paise - current))}")
                    onClose()
                }
            }
        }, Modifier.fillMaxWidth(), enabled = paise != null && !saving.busy)
    }
}

/** Adds an account when [accountId] is null, otherwise edits that one. */
@Composable
fun AccountForm(app: HearthApp, accountId: String?, onDone: () -> Unit, onDeleted: () -> Unit) {
    val data = moneyData(app) ?: return
    val existing = data.account(accountId)
    if (accountId != null && existing == null) PageHeader("Account not found", onBack = onDone)
    else AccountFields(app, data, existing, onDone, onDeleted)
}

@Composable
private fun AccountFields(app: HearthApp, data: MoneyData, existing: Account?, onDone: () -> Unit, onDeleted: () -> Unit) {
    val saving = rememberSaving(app)
    val banks = data.accounts.filter { it.kind == AccountKind.BANK && !it.archived }

    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: AccountKind.BANK) }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var institution by rememberSaveable { mutableStateOf(existing?.institution ?: "") }
    var last4 by rememberSaveable { mutableStateOf(existing?.last4 ?: "") }
    var opening by rememberSaveable { mutableStateOf(paiseToInput(existing?.openingBalancePaise)) }
    var openingDate by rememberSaveable { mutableStateOf(existing?.openingDate ?: LocalDate.now()) }
    var limit by rememberSaveable { mutableStateOf(paiseToInput(existing?.creditLimitPaise)) }
    var statementDay by rememberSaveable { mutableStateOf(existing?.statementDay) }
    var dueDay by rememberSaveable { mutableStateOf(existing?.dueDay) }
    var billFrom by rememberSaveable { mutableStateOf(banks.firstOrNull()?.id) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var archived by rememberSaveable { mutableStateOf(existing?.archived ?: false) }

    val isCard = kind == AccountKind.CARD
    val openingPaise = if (opening.isBlank()) 0 else parseRupees(opening)
    val limitPaise = parseRupees(limit)

    fun save() {
        val amount = openingPaise ?: return
        // A card you had overpaid when you added it, or an overdrawn account, keeps its sign.
        val wasOpposite = existing != null && existing.openingBalancePaise != 0L && (existing.openingBalancePaise < 0) != kind.isDebt
        val account = (existing ?: Account(name = "", openingDate = openingDate)).copy(
            kind = kind,
            name = name,
            institution = institution,
            last4 = last4,
            openingBalancePaise = if (kind.isDebt != wasOpposite) -amount else amount,
            openingDate = openingDate,
            creditLimitPaise = limitPaise.takeIf { isCard },
            statementDay = statementDay.takeIf { isCard },
            dueDay = dueDay.takeIf { isCard },
            notes = notes,
            archived = archived,
        )
        val from = billFrom.takeIf { existing == null && isCard && dueDay != null }
        saving.run({ app.store.money.save(account, data.today, from) }, onDone)
    }

    FormPage(
        if (existing == null) "New account" else "Edit account", onClose = onDone,
        buttons = {
            FormButtons(
                problem = saving.problem,
                saveLabel = if (existing == null) "Add account" else "Save changes",
                canSave = name.isNotBlank() && openingPaise != null && (limit.isBlank() || limitPaise != null) && !saving.busy,
                onSave = ::save,
                deleteQuestion = existing?.let { "Delete \"${it.name}\"? If anything uses it, it's archived instead and keeps its history." },
                onDelete = {
                    if (existing != null) saving.run({ app.tellRemoved(existing.name, app.store.money.delete(existing)) }, onDeleted)
                },
            )
        },
    ) {
        Field("Kind") { SelectBox(AccountKind.entries.map { it to it.label }, kind, { kind = it }, enabled = existing == null) }
        Field("Name") {
            TextInput(name, { name = it }, if (isCard) "e.g. HDFC Millennia" else if (kind == AccountKind.LOAN) "e.g. Home loan" else "e.g. SBI savings")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(if (kind == AccountKind.LOAN) "Lender" else "Bank or app", Modifier.weight(1f)) { TextInput(institution, { institution = it }) }
            Field("Last 4 digits", Modifier.weight(1f), hint = "Never the full number.") {
                TextInput(last4, { text -> last4 = text.filter { it in '0'..'9' }.take(4) }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(if (kind.isDebt) "Amount owed" else "Balance", Modifier.weight(1f)) { AmountInput(opening, { opening = it }) }
            Field("As of", Modifier.weight(1f)) { DateInput(openingDate, { openingDate = it }, max = data.today) }
        }
        if (isCard) {
            Field("Credit limit") { AmountInput(limit, { limit = it }, placeholder = "Optional") }
            val days = listOf<Pair<Int?, String>>(null to "Not set") + (1..31).map { it to "$it" }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("Statement day", Modifier.weight(1f)) { SelectBox(days, statementDay, { statementDay = it }) }
                Field("Payment due day", Modifier.weight(1f)) { SelectBox(days, dueDay, { dueDay = it }) }
            }
            if (existing == null && dueDay != null) {
                Field("Its monthly bill", hint = "Shows under Bills each month with the statement amount.") {
                    SelectBox(listOf<Pair<String?, String>>(null to "Don't add a bill") + banks.map { it.id to "Paid from ${it.name}" }, billFrom, { billFrom = it })
                }
            }
        }
        Field("Notes") { TextInput(notes, { notes = it }) }
        if (existing != null) {
            Field("Status") { Segmented(listOf(false to "In use", true to "Archived"), archived, { archived = it }) }
        }
    }
}

/** Says whether something was deleted, or archived because it's in use. */
fun HearthApp.tellRemoved(name: String, removed: Removed) {
    message.value = Message(if (removed == Removed.ARCHIVED) "$name archived, because it's in use" else "$name deleted")
}
