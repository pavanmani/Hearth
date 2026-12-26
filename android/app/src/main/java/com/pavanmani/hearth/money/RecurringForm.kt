package com.pavanmani.hearth.money

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Recurring
import com.pavanmani.hearth.model.now
import com.pavanmani.hearth.rules.paiseToInput
import com.pavanmani.hearth.rules.parseRupees
import com.pavanmani.hearth.rules.recurringCalendarUrl
import com.pavanmani.hearth.ui.AmountInput
import com.pavanmani.hearth.ui.CheckLine
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.FormPage
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.SelectBox
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.TextInput
import com.pavanmani.hearth.ui.format
import java.time.LocalDate

private val kinds = listOf(
    EntryType.EXPENSE to "Bill", EntryType.INCOME to "Income", EntryType.TRANSFER to "Card/loan", EntryType.INVEST to "SIP",
)

private val repeats = listOf(
    1 to "Monthly", 2 to "Every 2 months", 3 to "Every 3 months", 6 to "Every 6 months", 12 to "Yearly", null to "One-off",
)

/** Adds a bill, income, card payment, SIP or [subscription] when [itemId] is null, otherwise edits that one. */
@Composable
fun RecurringForm(
    app: HearthApp, itemId: String?, start: EntryStart, onEntry: (String) -> Unit, onDone: () -> Unit, subscription: Boolean = false,
) {
    val data = moneyData(app) ?: return
    val existing = data.recurring.find { it.id == itemId }
    when {
        itemId != null && existing == null -> PageHeader("Not found", onBack = onDone)
        data.accounts.all { it.archived } && existing == null -> Column {
            PageHeader("New repeating item", onBack = onDone)
            Hint("Add an account first, under Money › Accounts.")
        }
        else -> RecurringFields(app, data, existing, start, onEntry, onDone, subscription)
    }
}

@Composable
private fun RecurringFields(
    app: HearthApp, data: MoneyData, existing: Recurring?, start: EntryStart, onEntry: (String) -> Unit, onDone: () -> Unit,
    subscription: Boolean,
) {
    val saving = rememberSaving(app)
    val open = data.accounts.filter { !it.archived }
    val usualAccount = open.find { it.kind == AccountKind.BANK } ?: open.firstOrNull()

    var type by rememberSaveable { mutableStateOf(existing?.type ?: start.type) }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var amount by rememberSaveable { mutableStateOf(paiseToInput(existing?.amountPaise)) }
    var varies by rememberSaveable { mutableStateOf(existing != null && existing.amountPaise == null) }
    var accountId by rememberSaveable { mutableStateOf(existing?.accountId ?: usualAccount?.id) }
    var toAccountId by rememberSaveable { mutableStateOf(existing?.toAccountId ?: start.toAccountId) }
    var holdingId by rememberSaveable { mutableStateOf(existing?.holdingId ?: start.holdingId) }
    var categoryId by rememberSaveable { mutableStateOf(existing?.categoryId) }
    var firstDue by rememberSaveable { mutableStateOf(existing?.firstDue ?: LocalDate.now()) }
    var everyMonths by rememberSaveable { mutableStateOf(if (existing == null) 1 else existing.everyMonths) }
    var endsOn by rememberSaveable { mutableStateOf(existing?.endsOn) }
    var remindDays by rememberSaveable { mutableStateOf(existing?.remindDays ?: 3) }
    var autopay by rememberSaveable { mutableStateOf(existing?.autopay ?: subscription) }
    var isSubscription by rememberSaveable { mutableStateOf(existing?.isSubscription ?: subscription) }
    var active by rememberSaveable { mutableStateOf(existing?.active ?: true) }
    var tags by rememberSaveable { mutableStateOf(existing?.tags ?: emptyList()) }
    var typedTag by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf(existing?.link ?: "") }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }

    val paise = parseRupees(amount)?.takeIf { it > 0 }
    val hasCategory = type == EntryType.EXPENSE || type == EntryType.INCOME

    fun save() {
        val item = (existing ?: Recurring(name = "", accountId = "", firstDue = firstDue)).copy(
            type = type,
            name = name,
            amountPaise = if (varies) null else paise,
            accountId = accountId.orEmpty(),
            toAccountId = toAccountId.takeIf { type == EntryType.TRANSFER },
            holdingId = holdingId.takeIf { type == EntryType.INVEST },
            categoryId = categoryId.takeIf { hasCategory },
            firstDue = firstDue,
            everyMonths = everyMonths,
            endsOn = endsOn.takeIf { everyMonths != null },
            remindDays = remindDays,
            autopay = autopay,
            isSubscription = isSubscription && type == EntryType.EXPENSE && everyMonths != null,
            active = active,
            tags = allTags(tags, typedTag),
            link = link,
            notes = notes,
        )
        saving.run({ app.store.money.save(item) }, onDone)
    }

    FormPage(
        existing?.name ?: if (subscription) "New subscription" else "New repeating item", onClose = onDone,
        subtitle = if (existing?.active == false) (if (existing.isSubscription) "Cancelled" else "Paused") else null,
        after = { if (existing != null) History(data, existing, onEntry) },
        buttons = {
            FormButtons(
                problem = saving.problem,
                saveLabel = if (existing == null) "Save" else "Save changes",
                canSave = name.isNotBlank() && (varies || paise != null) && !saving.busy,
                onSave = ::save,
                deleteQuestion = existing?.let { "Delete \"${it.name}\"? Payments already made stay in your activity." },
                onDelete = { if (existing != null) saving.run({ app.store.money.delete(existing) }, onDone) },
            )
        },
    ) {
        if (!subscription && existing?.isSubscription != true) {
            Segmented(kinds, type, onSelect = {
                if (it != type) categoryId = null
                type = it
            })
        }
        Field("Name") {
            val example = when (type) {
                EntryType.INCOME -> "e.g. Salary"
                EntryType.INVEST -> "e.g. Flexi cap SIP"
                EntryType.TRANSFER -> "e.g. Home loan EMI"
                else -> if (isSubscription) "e.g. Netflix" else "e.g. Rent"
            }
            TextInput(name, { name = it }, example)
        }
        Field("Amount", hint = if (varies) "You type the amount when you pay it. Card bills suggest the statement amount." else null) {
            Column {
                if (!varies) AmountInput(amount, { amount = it })
                CheckLine("The amount varies (electricity, card bill)", varies, { varies = it })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(if (type == EntryType.INCOME) "Paid into" else "Paid from", Modifier.weight(1f)) {
                AccountSelect(data, accountId, { accountId = it })
            }
            if (type == EntryType.TRANSFER) {
                Field("To", Modifier.weight(1f)) { AccountSelect(data, toAccountId, { toAccountId = it }, except = accountId) }
            }
        }
        if (type == EntryType.INVEST) HoldingSelect(data, holdingId, { holdingId = it })
        if (hasCategory) {
            Field("Category") {
                CategorySelect(data, if (type == EntryType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE, categoryId, { categoryId = it })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(if (isSubscription) "Next renewal" else "First due", Modifier.weight(1f), hint = "Its day of the month repeats.") { DateInput(firstDue, { firstDue = it }) }
            Field("Repeats", Modifier.weight(1f)) { SelectBox(repeats, everyMonths, { everyMonths = it }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field("Ends on", Modifier.weight(1f), hint = "For an EMI's last month.") {
                DateInput(endsOn, { endsOn = it }, onClear = { endsOn = null }, enabled = everyMonths != null)
            }
            Field("Remind", Modifier.weight(1f), hint = "Days before, on Today.") {
                val days = (listOf(0, 1, 2, 3, 5, 7, 10, 14) + remindDays).distinct().sorted()
                SelectBox(days.map { it to if (it == 0) "On the day" else if (it == 1) "1 day" else "$it days" }, remindDays, { remindDays = it })
            }
        }
        if (type == EntryType.EXPENSE && everyMonths != null) {
            CheckLine("It's a subscription", isSubscription, { isSubscription = it }, hint = "Netflix, a gym, cloud storage: it also shows under Subscriptions.")
        }
        CheckLine(
            "Autopay or auto-debit", autopay, { autopay = it },
            hint = "Hearth enters it on the due date as \"to confirm\", so balances stay right and a failed debit still shows.",
        )
        Field("Tags") { TagInput(tags, typedTag, { typedTag = it }, { tags = it }, data.tags) }
        Field(if (isSubscription) "Where to manage or cancel it" else "Where to pay", hint = if (isSubscription) "Its account page." else "The bank or biller's page.") {
            TextInput(link, { link = it }, "https://", KeyboardOptions(keyboardType = KeyboardType.Uri))
        }
        Field("Notes", hint = "Consumer number, and so on.") { TextInput(notes, { notes = it }) }
        if (existing != null) {
            Field("Status") { Segmented(listOf(true to "Active", false to if (isSubscription) "Cancelled" else "Paused"), active, { active = it }) }
        }
        if (existing != null) {
            OpenLink(app, "Add to Google Calendar", recurringCalendarUrl(existing))
            existing.link?.let { OpenLink(app, if (isSubscription) "Manage or cancel" else "Open the payment page", it) }
        }
    }
}

/** Opens a link in another app. Hearth itself never goes online. */
@Composable
fun OpenLink(app: HearthApp, label: String, url: String) {
    val context = LocalContext.current
    SecondaryButton(
        label,
        {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (_: ActivityNotFoundException) {
                app.error.value = "No app on this phone can open that link."
            }
        },
        Modifier.fillMaxWidth(), color = Surface,
    )
}

@Composable
private fun History(data: MoneyData, item: Recurring, onEntry: (String) -> Unit) {
    val settled = data.entries.filter { it.recurringId == item.id }.sortedByDescending { it.dueDate }
    PanelSection("History", settled) { entry ->
        if (entry.status == EntryStatus.SKIPPED) {
            MoneyRow("Skipped", entry.dueDate?.let { "due ${it.format("d MMM yyyy")}" }, onClick = null) {}
        } else {
            EntryRow(entry, data, onOpen = { onEntry(entry.id) }, showDate = true)
        }
    }
}
