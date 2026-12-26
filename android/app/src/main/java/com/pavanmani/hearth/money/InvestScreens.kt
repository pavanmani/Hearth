package com.pavanmani.hearth.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.HoldingKind
import com.pavanmani.hearth.rules.HoldingSummary
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.paiseToInput
import com.pavanmani.hearth.rules.parseRupees
import com.pavanmani.hearth.ui.AmountInput
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.DateInput
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.FormPage
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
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
import com.pavanmani.hearth.ui.format
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.map

/** For example "+₹15,000 (+13.0%)", green for a gain and red for a loss. */
@Composable
private fun Gain(summary: HoldingSummary, style: TextStyle = MaterialTheme.typography.bodyLarge) {
    val sign = if (summary.gainPaise >= 0) "+" else "−"
    val percent = summary.gainRatio?.let { " ($sign${String.format(Locale.ENGLISH, "%.1f", abs(it) * 100)}%)" } ?: ""
    Text("$sign${formatRupees(abs(summary.gainPaise))}$percent", color = if (summary.gainPaise >= 0) Leaf else Chili, style = style)
}

@Composable
fun InvestScreen(app: HearthApp, links: MoneyLinks) {
    val data = moneyData(app) ?: return
    val (archived, open) = data.holdings.partition { it.archived }
    val summaries = open.associateWith(data::summary)
    val total = HoldingSummary(
        investedPaise = summaries.values.sumOf { it.investedPaise },
        valuePaise = summaries.values.sumOf { it.valuePaise },
        estimated = false, valueDate = null,
    )
    MoneyPage(
        MoneySection.INVEST, links, "Investments today", total.valuePaise,
        action = { SecondaryButton("Add", { links.editHolding(null) }, color = Surface, icon = R.drawable.ic_plus) },
        below = {
            if (open.isNotEmpty()) {
                Text("${formatRupees(total.investedPaise)} invested", color = OnHeader)
                Gain(total)
            }
        },
    ) {
        if (open.isEmpty()) {
            Hint("Add mutual funds, stocks, FDs, PPF, EPF, NPS or gold with how much you've put in. Update the value now and then; SIPs add to the amount invested.")
        }
        PanelSection("Holdings", open) { holding ->
            val summary = summaries.getValue(holding)
            val from = summary.valueDate?.let { "value from ${it.format("d MMM")}" + if (summary.estimated) " + later SIPs" else "" } ?: "no value yet"
            MoneyRow(holding.name, "${holding.kind.label} · $from", onClick = { links.holding(holding.id) }) {
                Amount(formatRupees(summary.valuePaise))
                if (summary.valueDate != null) Gain(summary, MaterialTheme.typography.bodySmall)
            }
        }
        PanelSection("Archived", archived) { MoneyRow(it.name, it.kind.label, onClick = { links.holding(it.id) }) {} }
    }
}

/** One investment: its value, its SIPs, and what went in and out. */
@Composable
fun HoldingScreen(app: HearthApp, holdingId: String, links: MoneyLinks, onBack: () -> Unit) {
    val data = moneyData(app) ?: return
    val holding = data.holding(holdingId)
    if (holding == null) {
        PageHeader("Investment not found", onBack = onBack)
        return
    }
    var updating by rememberSaveable { mutableStateOf(false) }
    val summary = data.summary(holding)

    Page {
        val about = listOfNotNull(holding.kind.label, holding.institution, if (holding.archived) "archived" else null)
        PageHeader(holding.name, about.joinToString(", "), onBack, action = { SecondaryButton("Edit", { links.editHolding(holding.id) }, color = Surface) }) {
            BigNumber(if (summary.estimated) "Value (estimated)" else "Value", summary.valuePaise) {
                Text("${formatRupees(summary.investedPaise)} invested", color = OnHeader)
                if (summary.valueDate != null) Gain(summary)
                val updated = summary.valueDate?.let { "Value last updated ${it.format("d MMM yyyy")}" } ?: "No value entered yet, so it shows what you put in"
                val matures = holding.maturityDate?.let { ", matures ${it.format("d MMM yyyy")}" } ?: ""
                Text(updated + matures, color = OnHeader, style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Update value", { updating = true }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Invest", { links.newEntry(EntryType.INVEST, null, null, holding.id) }, Modifier.weight(1f), color = Surface)
                SecondaryButton("Redeem", { links.newEntry(EntryType.REDEEM, null, null, holding.id) }, Modifier.weight(1f), color = Surface)
                SecondaryButton("Add a SIP", { links.newRecurring(EntryType.INVEST, null, holding.id) }, Modifier.weight(1f), color = Surface)
            }
        }
        PanelSection("SIPs", data.recurring.filter { it.holdingId == holding.id }) { sip ->
            RecurringRow(data, sip, onOpen = { links.recurring(sip.id) })
        }
        val entries = data.entries.filter { it.holdingId == holding.id && it.status != EntryStatus.SKIPPED }
        PanelSection("Invested and redeemed", entries) { EntryRow(it, data, onOpen = { links.entry(it.id) }, showDate = true) }
        PanelSection("Value history", data.holdingValues.filter { it.holdingId == holding.id }) { value ->
            MoneyRow(value.date.format("d MMM yyyy"), null, onClick = null) { Text(formatRupees(value.valuePaise), color = Ink) }
        }
    }
    if (updating) ValueSheet(app, data, holding, summary.valuePaise, onClose = { updating = false })
}

@Composable
private fun ValueSheet(app: HearthApp, data: MoneyData, holding: Holding, current: Long, onClose: () -> Unit) {
    val saving = rememberSaving(app)
    var value by rememberSaveable { mutableStateOf(paiseToInput(current)) }
    var date by rememberSaveable { mutableStateOf(data.today) }
    val paise = parseRupees(value)
    Sheet("Update value", onClose) {
        Field("Current value", hint = "From the fund, broker or bank app.") { AmountInput(value, { value = it }, large = true) }
        Field("As of") { DateInput(date, { date = it }, max = data.today) }
        Problem(saving)
        PrimaryButton(
            "Save", { if (paise != null) saving.run({ app.store.money.setValue(holding, date, paise, data.today) }, onClose) },
            Modifier.fillMaxWidth(), enabled = paise != null && !saving.busy,
        )
    }
}

/** Adds an investment when [holdingId] is null, otherwise edits that one. */
@Composable
fun HoldingForm(app: HearthApp, holdingId: String?, onDone: () -> Unit, onDeleted: () -> Unit) {
    val data = moneyData(app) ?: return
    val existing = data.holding(holdingId)
    if (holdingId != null && existing == null) PageHeader("Investment not found", onBack = onDone)
    else HoldingFields(app, existing, onDone, onDeleted)
}

@Composable
private fun HoldingFields(app: HearthApp, existing: Holding?, onDone: () -> Unit, onDeleted: () -> Unit) {
    val saving = rememberSaving(app)
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: HoldingKind.MUTUAL_FUND) }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var institution by rememberSaveable { mutableStateOf(existing?.institution ?: "") }
    var invested by rememberSaveable { mutableStateOf(paiseToInput(existing?.openingInvestedPaise)) }
    var maturity by rememberSaveable { mutableStateOf(existing?.maturityDate) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var archived by rememberSaveable { mutableStateOf(existing?.archived ?: false) }
    val paise = if (invested.isBlank()) 0 else parseRupees(invested)

    fun save() {
        val holding = (existing ?: Holding(name = "")).copy(
            kind = kind, name = name, institution = institution, openingInvestedPaise = paise ?: return,
            maturityDate = maturity, notes = notes, archived = archived,
        )
        saving.run({ app.store.money.save(holding) }, onDone)
    }

    FormPage(
        if (existing == null) "New investment" else "Edit investment", onClose = onDone,
        buttons = {
            FormButtons(
                problem = saving.problem,
                saveLabel = if (existing == null) "Add investment" else "Save changes",
                canSave = name.isNotBlank() && paise != null && !saving.busy,
                onSave = ::save,
                deleteQuestion = existing?.let { "Delete \"${it.name}\"? If it has entries or a SIP, it's archived instead." },
                onDelete = {
                    if (existing != null) saving.run({ app.tellRemoved(existing.name, app.store.money.delete(existing)) }, onDeleted)
                },
            )
        },
    ) {
        Field("Kind") { SelectBox(HoldingKind.entries.map { it to it.label }, kind, { kind = it }) }
        Field("Name") { TextInput(name, { name = it }, "e.g. Nifty 50 index fund") }
        Field("Held with") { TextInput(institution, { institution = it }, "e.g. your broker or bank") }
        Field("Invested so far", hint = "Before you started tracking here. Later SIPs and invest entries add to it.") {
            AmountInput(invested, { invested = it })
        }
        Field("Matures on") { DateInput(maturity, { maturity = it }, onClear = { maturity = null }) }
        Field("Notes") { TextInput(notes, { notes = it }, "Folio number, and so on") }
        if (existing != null) {
            Field("Status") { Segmented(listOf(false to "Holding", true to "Archived"), archived, { archived = it }) }
        }
    }
}
