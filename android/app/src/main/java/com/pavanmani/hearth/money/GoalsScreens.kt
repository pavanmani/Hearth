package com.pavanmani.hearth.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Message
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.GoalStatus
import com.pavanmani.hearth.model.now
import com.pavanmani.hearth.rules.GoalProgress
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.goalProgress
import com.pavanmani.hearth.rules.paiseToInput
import com.pavanmani.hearth.rules.parseRupees
import com.pavanmani.hearth.ui.AmountInput
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.FormPage
import com.pavanmani.hearth.ui.IconTile
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.MoneyDark
import com.pavanmani.hearth.ui.MoneyStyle
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.Page
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.Sheet
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.TextInput
import com.pavanmani.hearth.ui.format
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.flow.map

/** What you are saving for, wishes without a date, and what you have bought. */
@Composable
fun GoalsScreen(app: HearthApp, links: MoneyLinks) {
    val data = moneyData(app) ?: return
    val (saving, bought) = data.goals.partition { it.status == GoalStatus.SAVING }
    val (dated, wishes) = saving.partition { it.targetDate != null }
    val monthly = dated.sumOf { data.progress(it).monthlyPaise ?: 0 }

    MoneyPage(
        MoneySection.GOALS, links, "Set aside for goals", data.setAside,
        action = { SecondaryButton("Add a goal", { links.editGoal(null) }, color = Surface) },
        below = {
            val free = "${formatRupees(data.inHand - data.setAside)} free to use"
            Text(if (monthly > 0) "$free, ${formatRupees(monthly)} a month keeps you on time" else free, color = OnHeader)
        },
    ) {
        if (data.goals.isEmpty()) {
            Hint("Add something you want, such as a phone or a trip, with its price. With a date too, Hearth works out how much to set aside each month.")
        }
        GoalCards(app, data, "Saving for", dated.sortedBy { it.targetDate }, links.goal)
        GoalCards(app, data, "Wishlist", wishes, links.goal)
        PanelSection("Bought", bought.sortedByDescending { it.updatedAt }) { goal ->
            MoneyRow(goal.name, null, onClick = { links.goal(goal.id) }) { Amount(formatRupees(data.spentOn(goal))) }
        }
    }
}

/** What it really cost, or the planned price if that entry is gone. */
private fun MoneyData.spentOn(goal: Goal): Long = entries.find { it.id == goal.entryId }?.amountPaise ?: goal.targetPaise

@Composable
private fun GoalCards(app: HearthApp, data: MoneyData, title: String, goals: List<Goal>, onOpen: (String) -> Unit) {
    if (goals.isEmpty()) return
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        SectionTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (goal in goals) key(goal.id) { GoalCard(app, data, goal, onOpen = { onOpen(goal.id) }) }
        }
    }
}

@Composable
private fun GoalCard(app: HearthApp, data: MoneyData, goal: Goal, onOpen: () -> Unit) {
    val progress = data.progress(goal)
    var adding by rememberSaveable { mutableStateOf(false) }
    Panel {
        Column(Modifier.clickable(onClick = onOpen).padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(R.drawable.ic_target, MoneyStyle)
                Column(Modifier.weight(1f)) {
                    Text(goal.name, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(paceText(goal, progress), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                SecondaryButton("Set aside", { adding = true }, Modifier.semantics { contentDescription = "Set aside for ${goal.name}" })
            }
            Bar((progress.savedPaise.toFloat() / goal.targetPaise).coerceIn(0f, 1f), MoneyDark, Modifier.padding(top = 14.dp))
            Text(
                "${formatRupees(progress.savedPaise)} of ${formatRupees(goal.targetPaise)}",
                Modifier.padding(top = 6.dp), color = Ink, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    if (adding) SetAsideSheet(app, data, goal, takeOut = false, onClose = { adding = false })
}

/** Such as "₹15,715 a month until June 2027". */
private fun paceText(goal: Goal, progress: GoalProgress): String {
    val by = goal.targetDate?.format("MMMM yyyy")
    return when {
        progress.leftPaise == 0L -> "All saved, ready to buy"
        by == null -> "No date yet"
        YearMonth.from(goal.targetDate) <= YearMonth.now() -> "${formatRupees(progress.leftPaise)} left, for $by"
        else -> "${formatRupees(progress.monthlyPaise ?: 0)} a month until $by"
    }
}

/** On Bills: this month's part of each goal, set aside in one tap, with Undo. */
@Composable
fun GoalsToFill(app: HearthApp, data: MoneyData, onOpen: (String) -> Unit) {
    val waiting = data.goals.map { it to data.progress(it).leftThisMonthPaise }.filter { it.second > 0 }
    PanelSection("Set aside this month", waiting) { (goal, paise) ->
        Row(
            Modifier.fillMaxWidth().clickable { onOpen(goal.id) }.heightIn(min = 72.dp).padding(16.dp, 12.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            IconTile(R.drawable.ic_target, MoneyStyle)
            Column(Modifier.weight(1f)) {
                Text(goal.name, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatRupees(paise), color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            SecondaryButton("Set aside", { app.setAside(goal, paise) }, Modifier.semantics { contentDescription = "Set aside for ${goal.name}" })
        }
    }
}

private fun HearthApp.setAside(goal: Goal, paise: Long) = change {
    val saved = store.money.setAside(goal, paise, LocalDate.now())
    message.value = Message("${formatRupees(paise)} set aside for ${goal.name}") { store.money.delete(saved) }
}

/** One goal: how far along it is, what you can do, and each time you added or took out money. */
@Composable
fun GoalScreen(app: HearthApp, goalId: String, links: MoneyLinks, onBack: () -> Unit) {
    val data = moneyData(app) ?: return
    val goal = data.goals.find { it.id == goalId }
    if (goal == null) {
        PageHeader("Goal not found", onBack = onBack)
        return
    }
    val progress = data.progress(goal)
    val bought = goal.status == GoalStatus.BOUGHT
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }

    Page {
        PageHeader(goal.name, null, onBack, action = { SecondaryButton("Edit", { links.editGoal(goal.id) }, color = Surface) }) {
            BigNumber(if (bought) "Bought for" else "Set aside", if (bought) data.spentOn(goal) else progress.savedPaise) {
                if (!bought) {
                    Text("of ${formatRupees(goal.targetPaise)}, ${formatRupees(progress.leftPaise)} left", color = OnHeader)
                    Bar((progress.savedPaise.toFloat() / goal.targetPaise).coerceIn(0f, 1f), MoneyDark, Modifier.padding(vertical = 12.dp))
                    Text(paceText(goal, progress), color = OnHeader)
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Set aside", { sheet = "add" }, color = Surface)
                        if (progress.savedPaise > 0) SecondaryButton("Take out", { sheet = "take" }, color = Surface)
                    }
                }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
            goal.notes?.let { Text(it, color = Ink) }
            if (!bought) {
                PrimaryButton("I bought it", { sheet = "buy" }, Modifier.fillMaxWidth())
            } else {
                goal.entryId?.takeIf { id -> data.entries.any { it.id == id } }?.let { id ->
                    SecondaryButton("See the spend", { links.entry(id) }, Modifier.fillMaxWidth(), color = Surface)
                }
                TextButton({ app.change { app.store.money.undoBuy(goal) } }, Modifier.fillMaxWidth()) { Text("I didn't buy it: delete the spend") }
            }
            goal.link?.let { OpenLink(app, "Open its page", it) }
        }
        PanelSection("Added and taken out", data.allocations.filter { it.goalId == goal.id }) { item ->
            MoneyRow(if (item.amountPaise < 0) "Taken out" else "Set aside", item.date.format("d MMM yyyy"), onClick = null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Amount((if (item.amountPaise < 0) "−" else "+") + formatRupees(abs(item.amountPaise)))
                    if (!bought) {
                        IconButton({ app.change { app.store.money.delete(item) } }) {
                            Icon(painterResource(R.drawable.ic_x), "Delete this line", Modifier.size(18.dp), tint = Muted)
                        }
                    }
                }
            }
        }
    }
    when (sheet) {
        "add" -> SetAsideSheet(app, data, goal, takeOut = false, onClose = { sheet = null })
        "take" -> SetAsideSheet(app, data, goal, takeOut = true, onClose = { sheet = null })
        "buy" -> BuySheet(app, data, goal, onClose = { sheet = null })
    }
}

@Composable
private fun SetAsideSheet(app: HearthApp, data: MoneyData, goal: Goal, takeOut: Boolean, onClose: () -> Unit) {
    val saving = rememberSaving(app)
    val progress = data.progress(goal)
    val suggested = if (takeOut) 0 else progress.leftThisMonthPaise
    var amount by rememberSaveable { mutableStateOf(paiseToInput(suggested.takeIf { it > 0 })) }
    val paise = parseRupees(amount)?.takeIf { it > 0 }
    Sheet(if (takeOut) "Take out" else "Set aside", onClose) {
        Text(
            if (takeOut) "${formatRupees(progress.savedPaise)} is set aside for ${goal.name}. What you take out is free to use again."
            else "This only labels the money for ${goal.name}. It stays in your account.",
            color = Muted,
        )
        Field("Amount", hint = if (suggested > 0) "${formatRupees(suggested)} keeps you on time this month." else null) {
            AmountInput(amount, { amount = it }, large = true)
        }
        if (!takeOut && paise != null && data.setAside + paise > data.inHand) {
            Text("That is more than the ${formatRupees(data.inHand)} you have in your accounts and cash.", color = Chili, fontWeight = FontWeight.SemiBold)
        }
        Problem(saving)
        PrimaryButton(if (takeOut) "Take out" else "Set aside", {
            if (paise != null) saving.run({ app.store.money.setAside(goal, if (takeOut) -paise else paise, data.today) }, onClose)
        }, Modifier.fillMaxWidth(), enabled = paise != null && !saving.busy)
    }
}

/** Adds the real spend, which also frees what was set aside. */
@Composable
private fun BuySheet(app: HearthApp, data: MoneyData, goal: Goal, onClose: () -> Unit) {
    val saving = rememberSaving(app)
    val open = data.accounts.filter { !it.archived }
    var amount by rememberSaveable { mutableStateOf(paiseToInput(goal.targetPaise)) }
    var date by rememberSaveable { mutableStateOf(data.today) }
    var accountId by rememberSaveable { mutableStateOf((open.find { it.kind == AccountKind.BANK } ?: open.firstOrNull())?.id) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    val paise = parseRupees(amount)?.takeIf { it > 0 }
    Sheet("You bought it", onClose) {
        if (open.isEmpty()) Text("Add an account first, under Money › Accounts.", color = Muted)
        Field("What it cost") { AmountInput(amount, { amount = it }, large = true) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field("On", Modifier.weight(1f)) { DateInput(date, { date = it }, max = data.today) }
            Field("From", Modifier.weight(1f)) { AccountSelect(data, accountId, { accountId = it }) }
        }
        Field("Category") { CategorySelect(data, CategoryKind.EXPENSE, categoryId, { categoryId = it }) }
        Problem(saving)
        PrimaryButton("Add the spend", {
            val entry = Entry(date = date, amountPaise = paise ?: 0, accountId = accountId.orEmpty(), categoryId = categoryId, payee = goal.name)
            saving.run({ app.store.money.buy(goal, entry) }) {
                app.message.value = Message("Enjoy your ${goal.name}!")
                onClose()
            }
        }, Modifier.fillMaxWidth(), enabled = paise != null && accountId != null && !saving.busy)
    }
}

/** Adds a goal when [goalId] is null, otherwise edits that one. */
@Composable
fun GoalForm(app: HearthApp, goalId: String?, onDone: () -> Unit, onDeleted: () -> Unit) {
    val data = moneyData(app) ?: return
    val existing = data.goals.find { it.id == goalId }
    if (goalId != null && existing == null) PageHeader("Goal not found", onBack = onDone)
    else GoalFields(app, data, existing, onDone, onDeleted)
}

@Composable
private fun GoalFields(app: HearthApp, data: MoneyData, existing: Goal?, onDone: () -> Unit, onDeleted: () -> Unit) {
    val saving = rememberSaving(app)
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var price by rememberSaveable { mutableStateOf(paiseToInput(existing?.targetPaise)) }
    var date by rememberSaveable { mutableStateOf(existing?.targetDate) }
    var link by rememberSaveable { mutableStateOf(existing?.link ?: "") }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    val paise = parseRupees(price)?.takeIf { it > 0 }
    val goal = (existing ?: remember { Goal(name = "", targetPaise = 0) })
        .copy(name = name, targetPaise = paise ?: 0, targetDate = date, link = link, notes = notes)

    FormPage(
        if (existing == null) "New goal" else "Edit goal", onClose = onDone,
        buttons = {
            FormButtons(
                problem = saving.problem,
                saveLabel = if (existing == null) "Save goal" else "Save changes",
                canSave = name.isNotBlank() && paise != null && !saving.busy,
                onSave = { saving.run({ app.store.money.save(goal) }, onDone) },
                deleteQuestion = existing?.let { "Delete \"${it.name}\"? The money set aside for it becomes free to use." },
                onDelete = { if (existing != null) saving.run({ app.store.money.delete(existing) }, onDeleted) },
            )
        },
    ) {
        Field("What do you want?") { TextInput(name, { name = it }, "e.g. Pixel 10 Pro") }
        Field("What does it cost?") { AmountInput(price, { price = it }) }
        val monthly = if (paise == null) null else goalProgress(goal, data.allocations, data.today).monthlyPaise
        Field(
            "When do you want it by?",
            hint = if (date == null) "Leave it empty for a wish without a date." else monthly?.let { "Set aside ${formatRupees(it)} a month to be on time." },
        ) { DateInput(date, { date = it }, onClear = { date = null }) }
        Field("Link", hint = "The shop's page, for example.") {
            TextInput(link, { link = it }, "https://", KeyboardOptions(keyboardType = KeyboardType.Uri))
        }
        Field("Notes") { TextInput(notes, { notes = it }) }
    }
}
