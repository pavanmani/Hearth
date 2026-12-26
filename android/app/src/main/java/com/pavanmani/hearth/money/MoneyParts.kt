package com.pavanmani.hearth.money

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.HoldingKind
import com.pavanmani.hearth.model.Recurring
import com.pavanmani.hearth.rules.RuleException
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.tidyTags
import com.pavanmani.hearth.ui.BigNumberStyle
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.ChipRow
import com.pavanmani.hearth.ui.ChoiceChip
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.LocalPage
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.Page
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.Paper
import com.pavanmani.hearth.ui.SelectBox
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.inputColors
import kotlin.math.abs
import kotlinx.coroutines.flow.map

// Pieces that several Money screens share.

enum class MoneySection(val label: String) {
    OVERVIEW("Overview"), ACTIVITY("Activity"), BILLS("Bills"), SUBSCRIPTIONS("Subscriptions"), GOALS("Goals"), ACCOUNTS("Accounts"), INVEST("Invest"),
}

/** Where Money's screens can lead. HearthUi connects each one to a screen. */
class MoneyLinks(
    val section: (MoneySection) -> Unit,
    val activity: (month: String?, accountId: String?, categoryId: String?, tag: String?) -> Unit,
    val entry: (id: String) -> Unit,
    val newEntry: (type: EntryType, accountId: String?, toAccountId: String?, holdingId: String?) -> Unit,
    val account: (id: String) -> Unit,
    val editAccount: (id: String?) -> Unit,
    val holding: (id: String) -> Unit,
    val editHolding: (id: String?) -> Unit,
    val recurring: (id: String) -> Unit,
    val newRecurring: (type: EntryType, toAccountId: String?, holdingId: String?) -> Unit,
    val newSubscription: () -> Unit,
    val goal: (id: String) -> Unit,
    val editGoal: (id: String?) -> Unit,
    val categories: () -> Unit,
)

/**
 * The frame of the main Money screens: the section's most important number, the section buttons,
 * and the + for a new entry.
 *
 * @param below goes under the number, still on the page's colour.
 */
@Composable
fun MoneyPage(
    current: MoneySection,
    links: MoneyLinks,
    label: String,
    paise: Long,
    numberColor: Color = Ink,
    action: @Composable () -> Unit = {},
    below: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Page(addLabel = "Add an entry", onAdd = { links.newEntry(EntryType.EXPENSE, null, null, null) }) {
        PageHeader("Money", action = action, joined = true) {
            BigNumber(label, paise, numberColor, below)
        }
        // The header's colour shows behind the rounded corners of the part below it.
        Column(Modifier.background(LocalPage.current.header).clip(SheetShape).background(Paper).padding(top = 20.dp)) {
            SectionButtons(current, links)
            content()
        }
    }
}

private val SheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

@Composable
private fun SectionButtons(current: MoneySection, links: MoneyLinks) {
    // Start scrolled far enough that the chosen section is on screen.
    val start = when {
        current < MoneySection.SUBSCRIPTIONS -> 0
        current == MoneySection.SUBSCRIPTIONS -> with(LocalDensity.current) { 180.dp.roundToPx() }
        else -> Int.MAX_VALUE
    }
    Row(
        Modifier.horizontalScroll(rememberScrollState(start))
            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
            .background(Surface, CircleShape)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        for (section in MoneySection.entries) {
            val chosen = section == current
            Box(
                Modifier
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(if (chosen) Leaf else Color.Transparent)
                    .selectable(chosen, role = Role.Tab, onClick = { if (!chosen) links.section(section) })
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) { Text(section.label, color = if (chosen) Color.White else Ink, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/**
 * Saves from a form. If a rule is broken the form stays open and shows why in [problem];
 * otherwise [run] goes on to `then`, usually closing the form.
 */
class Saving(private val app: HearthApp) {
    var problem by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    internal var onScreen = true

    fun run(work: suspend () -> Unit, then: () -> Unit) {
        if (busy) return // a double tap would save twice
        busy = true
        problem = null
        app.change {
            try {
                work()
                if (onScreen) then()
            } catch (e: RuleException) {
                problem = e.message
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun rememberSaving(app: HearthApp): Saving {
    val saving = remember { Saving(app) }
    DisposableEffect(saving) {
        onDispose { saving.onScreen = false }
    }
    return saving
}

@Composable
fun Problem(saving: Saving) {
    saving.problem?.let { Text(it, color = Chili, fontWeight = FontWeight.SemiBold) }
}

/** A quiet panel of text, for a screen with nothing on it yet. */
@Composable
fun Hint(text: String) {
    Panel(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        Text(text, Modifier.padding(horizontal = 20.dp, vertical = 16.dp), color = Muted)
    }
}

/** The one big number in a page's header. */
@Composable
fun BigNumber(label: String, paise: Long, color: Color = Ink, content: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.padding(top = 16.dp).fillMaxWidth()) {
        Text(label, color = OnHeader)
        Text(formatRupees(paise), color = color, style = BigNumberStyle, maxLines = 1)
        content()
    }
}

/** A row with text on the left and an amount on the right. */
@Composable
fun MoneyRow(
    title: String,
    detail: String?,
    onClick: (() -> Unit)?,
    badge: String? = null,
    end: @Composable ColumnScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (badge != null) Badge(badge)
            }
            if (!detail.isNullOrEmpty()) {
                Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(horizontalAlignment = Alignment.End, content = end)
    }
}

@Composable
fun Badge(text: String, color: Color = Yolk) {
    Text(
        text, Modifier.background(color, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
        color = Ink, style = MaterialTheme.typography.labelMedium, maxLines = 1,
    )
}

@Composable
fun Amount(text: String, color: Color = Ink) = Text(text, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1)

@Composable
fun EntryRow(entry: Entry, data: MoneyData, onOpen: () -> Unit, showDate: Boolean = false) {
    val isMove = entry.type == EntryType.TRANSFER
    val category = data.categoryPath(entry.categoryId)
    val title = when (entry.type) {
        EntryType.TRANSFER -> entry.payee ?: "To ${data.accountName(entry.toAccountId)}"
        EntryType.INVEST, EntryType.REDEEM -> data.holding(entry.holdingId)?.name ?: entry.type.label
        else -> entry.payee ?: category ?: entry.type.label
    }
    val details = listOfNotNull(
        if (showDate) entry.date.format("d MMM") else null,
        category.takeIf { it != title },
        if (isMove) "${data.accountName(entry.accountId)} → ${data.accountName(entry.toAccountId)}" else data.accountName(entry.accountId),
        entry.tags.joinToString(" ") { "#$it" }.ifEmpty { null },
    )
    val isIn = entry.type == EntryType.INCOME || entry.type == EntryType.REDEEM ||
        (entry.type == EntryType.ADJUSTMENT && entry.amountPaise >= 0)
    val sign = if (isMove) "" else if (isIn) "+" else "−"
    MoneyRow(
        title, details.joinToString(" · "), onOpen,
        badge = if (entry.status == EntryStatus.UNCONFIRMED) "To confirm" else null,
    ) {
        Amount(sign + formatRupees(abs(entry.amountPaise)), if (isIn) Leaf else Ink)
    }
}

/** @param chosen stays in the list even if it's archived, so old entries still show it. */
@Composable
fun CategorySelect(data: MoneyData, kind: CategoryKind, chosen: String?, onChange: (String?) -> Unit) {
    val options = data.categoryTree(kind)
        .filter { !it.archived || it.id == chosen }
        .map { it.id to data.categoryPath(it.id)!! }
    SelectBox(listOf(null to "No category") + options, chosen, onChange)
}

/** @param chosen stays in the list even if it's archived. */
@Composable
fun AccountSelect(data: MoneyData, chosen: String?, onChange: (String) -> Unit, except: String? = null, enabled: Boolean = true) {
    val options = data.accounts
        .filter { (!it.archived || it.id == chosen) && it.id != except }
        .map { it.id to it.name + (it.last4?.let { digits -> " •• $digits" } ?: "") }
    SelectBox(options, chosen, onSelect = { if (it != null) onChange(it) }, enabled = enabled)
}

@Composable
fun HoldingSelect(data: MoneyData, chosen: String?, onChange: (String) -> Unit) {
    val options = data.holdings.filter { !it.archived || it.id == chosen }.map { it.id to it.name }
    Field("Investment", hint = if (options.isEmpty()) "Add it under Invest first." else null) {
        SelectBox(options, chosen, onSelect = { if (it != null) onChange(it) })
    }
}

/** Type a tag and press Done, or tap one you've used before. Tapping a chosen tag removes it. */
@Composable
fun TagInput(tags: List<String>, typed: String, onTyped: (String) -> Unit, onChange: (List<String>) -> Unit, suggestions: List<String>) {
    fun add(text: String) {
        val more = try {
            tidyTags(tags + text)
        } catch (_: RuleException) {
            return // too long or too many: leave it in the box
        }
        onChange(more)
        onTyped("")
    }
    Column {
        OutlinedTextField(
            typed, { if (it.endsWith(",")) add(it) else onTyped(it) }, Modifier.fillMaxWidth(),
            placeholder = { Text("Add a tag, e.g. goa-trip") },
            singleLine = true, shape = InputShape, colors = inputColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add(typed) }),
        )
        val start = typed.trim().removePrefix("#").lowercase()
        val offered = suggestions.filter { it !in tags && it.startsWith(start) }.take(8)
        ChipRow(Modifier.padding(top = 8.dp)) {
            for (tag in tags) ChoiceChip("#$tag", selected = true, onClick = { onChange(tags - tag) })
            for (tag in offered) ChoiceChip("#$tag", selected = false, onClick = { add(tag) })
        }
    }
}

/** The tags to save, including one that was typed but not yet added. */
fun allTags(tags: List<String>, typed: String): List<String> = if (typed.isBlank()) tags else tags + typed

val EntryType.label
    get() = when (this) {
        EntryType.EXPENSE -> "Spent"
        EntryType.INCOME -> "Received"
        EntryType.TRANSFER -> "Transfer"
        EntryType.INVEST -> "Invested"
        EntryType.REDEEM -> "Redeemed"
        EntryType.ADJUSTMENT -> "Adjustment"
    }

val AccountKind.label
    get() = when (this) {
        AccountKind.BANK -> "Bank account"
        AccountKind.CASH -> "Cash"
        AccountKind.WALLET -> "Wallet"
        AccountKind.CARD -> "Credit card"
        AccountKind.LOAN -> "Loan"
    }

val HoldingKind.label
    get() = when (this) {
        HoldingKind.MUTUAL_FUND -> "Mutual fund"
        HoldingKind.STOCK -> "Stocks"
        HoldingKind.FD -> "Fixed deposit"
        HoldingKind.RD -> "Recurring deposit"
        HoldingKind.PPF -> "PPF"
        HoldingKind.EPF -> "EPF"
        HoldingKind.NPS -> "NPS"
        HoldingKind.GOLD -> "Gold"
        HoldingKind.BOND -> "Bonds"
        HoldingKind.OTHER -> "Other"
    }
