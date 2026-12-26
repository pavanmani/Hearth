package com.pavanmani.hearth.money

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.AccountKind
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.HoldingKind
import com.pavanmani.hearth.rules.RuleException
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.tidyTags
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.ChoiceChip
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.LeafSoft
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.SelectBox
import com.pavanmani.hearth.ui.Serif
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.inputColors
import kotlin.math.abs

// Pieces that several Money screens share.

enum class MoneySection(val label: String) {
    OVERVIEW("Overview"), ACTIVITY("Activity"), BILLS("Bills"), ACCOUNTS("Accounts"), INVEST("Invest"),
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
    val categories: () -> Unit,
)

/** The frame of the five main Money screens: title, section buttons, and the + for a new entry. */
@Composable
fun MoneyPage(
    title: String,
    current: MoneySection,
    links: MoneyLinks,
    subtitle: String? = null,
    action: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            PageHeader(title, subtitle, action = action)
            Row(
                // The last sections start scrolled to the end, so the chosen one is on screen.
                Modifier.horizontalScroll(rememberScrollState(if (current >= MoneySection.ACCOUNTS) Int.MAX_VALUE else 0))
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (section in MoneySection.entries) {
                    ChoiceChip(section.label, section == current, onClick = { if (section != current) links.section(section) })
                }
            }
            content()
            Spacer(Modifier.height(72.dp)) // so the + never covers the last row
        }
        FloatingActionButton(
            onClick = { links.newEntry(EntryType.EXPENSE, null, null, null) },
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            shape = CircleShape, containerColor = Leaf, contentColor = Color.White,
        ) {
            Icon(painterResource(R.drawable.ic_plus), "Add an entry")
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
    Panel(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        Text(text, Modifier.padding(horizontal = 20.dp, vertical = 16.dp), color = Muted)
    }
}

/** The green box at the top of a screen with its one big number. */
@Composable
fun BigNumber(label: String, paise: Long, color: Color = Ink, content: @Composable ColumnScope.() -> Unit = {}) {
    Column(
        Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
            .fillMaxWidth()
            .background(LeafSoft, RoundedCornerShape(24.dp))
            .padding(20.dp),
    ) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelLarge)
        Text(
            formatRupees(paise), color = color,
            // "lnum" makes every digit the same height. This font's usual 0 looks like the letter o.
            style = TextStyle(fontFamily = Serif, fontSize = 34.sp, lineHeight = 42.sp, fontFeatureSettings = "lnum"),
        )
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        .map { it.id to it.name + (it.last4?.let { digits -> " ··$digits" } ?: "") }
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
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
