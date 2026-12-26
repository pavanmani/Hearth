package com.pavanmani.hearth.money

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Message
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.paiseToInput
import com.pavanmani.hearth.rules.parseRupees
import com.pavanmani.hearth.ui.AmountInput
import com.pavanmani.hearth.ui.ChoiceChip
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.TextInput
import java.time.LocalDate

/** What a new entry starts with, for example when you tap "Invest" on a fund. */
data class EntryStart(
    val type: EntryType = EntryType.EXPENSE,
    val accountId: String? = null,
    val toAccountId: String? = null,
    val holdingId: String? = null,
)

/** Adds an entry when [entryId] is null, otherwise edits that one. */
@Composable
fun EntryForm(app: HearthApp, entryId: String?, start: EntryStart, onDone: () -> Unit) {
    val data = moneyData(app) ?: return
    val existing = data.entries.find { it.id == entryId }
    when {
        entryId != null && existing == null -> PageHeader("Entry not found", onBack = onDone)
        data.accounts.all { it.archived } && existing == null -> Column {
            PageHeader("New entry", onBack = onDone)
            Hint("Add an account first, under Money › Accounts. Then log entries against it.")
        }
        else -> EntryFields(app, data, existing, start, onDone)
    }
}

@Composable
private fun EntryFields(app: HearthApp, data: MoneyData, existing: Entry?, start: EntryStart, onDone: () -> Unit) {
    val saving = rememberSaving(app)
    // A new entry starts with the account you used last.
    val open = data.accounts.filter { !it.archived }.map { it.id }
    val lastUsed = data.entries.maxByOrNull { it.createdAt }?.accountId?.takeIf { it in open }

    var type by rememberSaveable { mutableStateOf(existing?.type ?: start.type) }
    var amount by rememberSaveable { mutableStateOf(paiseToInput(existing?.amountPaise)) }
    var accountId by rememberSaveable { mutableStateOf(existing?.accountId ?: start.accountId ?: lastUsed ?: open.firstOrNull()) }
    var toAccountId by rememberSaveable { mutableStateOf(existing?.toAccountId ?: start.toAccountId) }
    var holdingId by rememberSaveable { mutableStateOf(existing?.holdingId ?: start.holdingId) }
    var categoryId by rememberSaveable { mutableStateOf(existing?.categoryId) }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: LocalDate.now()) }
    var payee by rememberSaveable { mutableStateOf(existing?.payee ?: "") }
    var tags by rememberSaveable { mutableStateOf(existing?.tags ?: emptyList()) }
    var typedTag by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }

    val paise = parseRupees(amount)?.takeIf { it > 0 }
    val isAdjustment = type == EntryType.ADJUSTMENT
    val isTransfer = type == EntryType.TRANSFER
    val investing = type == EntryType.INVEST || type == EntryType.REDEEM
    val kind = if (type == EntryType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE

    fun save(another: Boolean) {
        val typed = paise ?: return
        val entry = (existing ?: Entry(date = date, amountPaise = 0, accountId = "")).copy(
            type = type,
            // A correction downwards stays one.
            amountPaise = if (isAdjustment && existing != null && existing.amountPaise < 0) -typed else typed,
            accountId = accountId.orEmpty(),
            toAccountId = toAccountId.takeIf { isTransfer },
            holdingId = holdingId.takeIf { investing },
            categoryId = categoryId.takeIf { !isTransfer && !investing },
            date = date,
            payee = payee,
            tags = allTags(tags, typedTag),
            note = note,
        )
        saving.run({ app.store.money.save(entry) }) {
            app.message.value = Message("Saved ${formatRupees(typed)}", undo = if (existing == null) ({ app.store.money.delete(entry) }) else null)
            if (another) {
                amount = ""; categoryId = null; payee = ""; tags = emptyList(); typedTag = ""; note = ""
            } else {
                onDone()
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(
            if (existing == null) "New entry" else "Edit entry",
            subtitle = if (existing?.status == EntryStatus.UNCONFIRMED) "Entered by autopay. Saving confirms it." else null,
            onBack = onDone,
        )
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp), Arrangement.spacedBy(20.dp)) {
            if (isAdjustment) {
                Text("A balance adjustment from reconciling. You can change its amount, date, category or note.", color = Muted)
            } else {
                val types = if (investing) listOf(EntryType.INVEST to "Invest", EntryType.REDEEM to "Redeem")
                else listOf(EntryType.EXPENSE, EntryType.INCOME, EntryType.TRANSFER).map { it to it.label }
                Segmented(types, type, onSelect = {
                    if (it != type) categoryId = null
                    type = it
                })
            }
            Field("Amount") { AmountInput(amount, { amount = it }, large = true, startHere = existing == null) }
            if (!isTransfer && !investing) {
                Field("Category", hint = if (isAdjustment) "Only adjustments with a category count as spending, for example loan interest." else null) {
                    Column {
                        if (!isAdjustment) RecentCategories(data, kind, categoryId, onChange = { categoryId = it })
                        CategorySelect(data, kind, categoryId, onChange = { categoryId = it })
                    }
                }
            }
            if (investing) HoldingSelect(data, holdingId, onChange = { holdingId = it })
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(if (type == EntryType.INCOME || type == EntryType.REDEEM) "Into" else "From", Modifier.weight(1f)) {
                    AccountSelect(data, accountId, { accountId = it }, enabled = !isAdjustment)
                }
                if (isTransfer) {
                    Field("To", Modifier.weight(1f)) { AccountSelect(data, toAccountId, { toAccountId = it }, except = accountId) }
                }
            }
            Field("Date") { DateInput(date, { date = it }, max = data.today) }
            if (!isAdjustment) {
                Field(if (type == EntryType.INCOME) "From whom" else "Paid to") { TextInput(payee, { payee = it }, "Optional") }
                Field("Tags") { TagInput(tags, typedTag, { typedTag = it }, { tags = it }, data.tags) }
            }
            Field("Note") { TextInput(note, { note = it }, "Optional") }
            Problem(saving)
            FormButtons(
                saveLabel = if (existing == null) "Save" else "Save changes",
                canSave = paise != null && !saving.busy,
                onSave = { save(another = false) },
                deleteQuestion = existing?.let { "Delete this entry? Your balances will change." },
                onDelete = { if (existing != null) saving.run({ app.store.money.delete(existing) }, onDone) },
            )
            if (existing == null) {
                TextButton({ save(another = true) }, Modifier.fillMaxWidth(), enabled = paise != null && !saving.busy) {
                    Text("Save and add another")
                }
            }
        }
    }
}

/** One-tap chips for the categories you used last. */
@Composable
private fun RecentCategories(data: MoneyData, kind: CategoryKind, chosen: String?, onChange: (String?) -> Unit) {
    val usable = data.categories.filter { it.kind == kind && !it.archived }.associateBy { it.id }
    val recent = data.entries.take(100).mapNotNull { usable[it.categoryId] }.distinct().take(6)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (category in recent) {
            val selected = category.id == chosen
            ChoiceChip(category.name, selected, onClick = { onChange(if (selected) null else category.id) })
        }
    }
}
