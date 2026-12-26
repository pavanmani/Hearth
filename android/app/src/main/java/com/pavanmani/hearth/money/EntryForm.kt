package com.pavanmani.hearth.money

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Message
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.now
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.paiseToInput
import com.pavanmani.hearth.rules.parseRupees
import com.pavanmani.hearth.ui.AmountInput
import com.pavanmani.hearth.ui.ChipRow
import com.pavanmani.hearth.ui.ChoiceChip
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.Fill
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.FormPage
import com.pavanmani.hearth.ui.FormRow
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.RowLine
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.Sheet
import com.pavanmani.hearth.ui.TextInput
import java.time.LocalDate
import kotlinx.coroutines.flow.map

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

    FormPage(
        if (existing == null) "New entry" else "Edit entry", onClose = onDone,
        subtitle = if (existing?.status == EntryStatus.UNCONFIRMED) "Entered by autopay. Saving confirms it." else null,
        buttons = {
            FormButtons(
                saveLabel = if (existing == null) "Save" else "Save changes",
                canSave = paise != null && !saving.busy,
                onSave = { save(another = false) },
                deleteQuestion = existing?.let { "Delete this entry? Your balances will change." },
                onDelete = { if (existing != null) saving.run({ app.store.money.delete(existing) }, onDone) },
                problem = saving.problem,
                other = {
                    SecondaryButton("Save, add another", { save(another = true) }, Modifier.weight(1f), enabled = paise != null && !saving.busy)
                },
            )
        },
        header = {
            Spacer(Modifier.height(16.dp))
            if (!isAdjustment) {
                val types = if (investing) listOf(EntryType.INVEST to "Invest", EntryType.REDEEM to "Redeem")
                else listOf(EntryType.EXPENSE, EntryType.INCOME, EntryType.TRANSFER).map { it to it.label }
                Segmented(types, type, track = Color(0xFFEFE1F6), onSelect = {
                    if (it != type) categoryId = null
                    type = it
                })
            }
            Text("Amount", Modifier.padding(top = 16.dp), color = OnHeader)
            // The box has space inside it, so move it left to line up with the title.
            Box(Modifier.offset(x = (-16).dp)) {
                AmountInput(amount, { amount = it }, large = true, startHere = existing == null, color = Color.Transparent)
            }
        },
    ) {
        if (isAdjustment) {
            Text("A balance adjustment from reconciling. You can change its amount, date, category or note.", color = Muted)
        }
        if (!isTransfer && !investing) {
            CategoryChips(data, kind, categoryId, onChange = { categoryId = it })
            if (isAdjustment) Text("Only adjustments with a category count as spending, for example loan interest.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        if (investing) HoldingSelect(data, holdingId, onChange = { holdingId = it })
        Panel {
            FormRow(if (type == EntryType.INCOME || type == EntryType.REDEEM) "Into" else "From") {
                AccountSelect(data, accountId, { accountId = it }, enabled = !isAdjustment)
            }
            if (isTransfer) {
                RowLine()
                FormRow("To") { AccountSelect(data, toAccountId, { toAccountId = it }, except = accountId) }
            }
            RowLine()
            FormRow("Date") { DateInput(date, { date = it }, max = data.today) }
            if (!isAdjustment) {
                RowLine()
                FormRow(if (type == EntryType.INCOME) "From whom" else "Paid to") { TextInput(payee, { payee = it }, "Optional") }
            }
            RowLine()
            FormRow("Note") { TextInput(note, { note = it }, "Optional") }
        }
        if (!isAdjustment) Field("Tags") { TagInput(tags, typedTag, { typedTag = it }, { tags = it }, data.tags) }
    }
}

/** One-tap chips: the categories you used last, then the others. "See all" has the subcategories too. */
@Composable
private fun CategoryChips(data: MoneyData, kind: CategoryKind, chosenId: String?, onChange: (String?) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val usable = data.categoryTree(kind).filter { !it.archived }
    val byId = usable.associateBy { it.id }
    val recent = data.entries.take(100).mapNotNull { byId[it.categoryId] }.distinct().take(6)
    val offered = (recent + usable.filter { it.parentId == null }).distinct()
    val chosen = data.categories.find { it.id == chosenId }

    Column {
        SectionTitle("Category") { TextButton({ showAll = true }) { Text("See all") } }
        ChipRow {
            // A category picked under "See all" comes first, so you can see it.
            for (category in if (chosen == null || chosen in offered) offered else listOf(chosen) + offered) {
                val selected = category.id == chosenId
                ChoiceChip(category.name, selected, onClick = { onChange(if (selected) null else category.id) })
            }
        }
    }
    if (showAll) {
        Sheet("Category", onClose = { showAll = false }) {
            Panel {
                for (category in listOf(null) + usable) {
                    val selected = category?.id == chosenId
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected, role = Role.RadioButton) { onChange(category?.id); showAll = false }
                            .background(if (selected) Fill else Color.Transparent)
                            .heightIn(min = 48.dp)
                            .padding(start = if (category?.parentId == null) 16.dp else 36.dp, end = 16.dp),
                        Arrangement.SpaceBetween, Alignment.CenterVertically,
                    ) {
                        Text(category?.name ?: "No category", color = Ink, fontWeight = if (category?.parentId == null) FontWeight.SemiBold else null)
                        if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = Leaf)
                    }
                }
            }
        }
    }
}
