package com.pavanmani.hearth.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.EntryStatus
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.inMonth
import com.pavanmani.hearth.rules.income
import com.pavanmani.hearth.rules.spend
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.SearchBox
import com.pavanmani.hearth.ui.SelectBox
import com.pavanmani.hearth.ui.format
import java.time.YearMonth

/** One month's entries. The last four parameters are the filters it opens with. */
@Composable
fun ActivityScreen(
    app: HearthApp, links: MoneyLinks,
    startMonth: YearMonth?, startAccount: String?, startCategory: String?, startTag: String?,
) {
    val data = moneyData(app) ?: return
    val thisMonth = YearMonth.from(data.today)
    var month by rememberSaveable { mutableStateOf(startMonth ?: thisMonth) }
    var accountId by rememberSaveable { mutableStateOf(startAccount) }
    var categoryId by rememberSaveable { mutableStateOf(startCategory) }
    var tag by rememberSaveable { mutableStateOf(startTag) }
    var type by rememberSaveable { mutableStateOf<EntryType?>(null) }
    var search by rememberSaveable { mutableStateOf("") }

    val children = data.categories.filter { it.parentId == categoryId }.map { it.id }.toSet()
    val shown = data.entries.inMonth(month).filter {
        it.status != EntryStatus.SKIPPED &&
            (accountId == null || it.accountId == accountId || it.toAccountId == accountId) &&
            (categoryId == null || it.categoryId == categoryId || it.categoryId in children) &&
            (tag == null || tag in it.tags) &&
            (type == null || it.type == type) &&
            (search.isBlank() || it.mentions(search.trim(), data))
    }

    MoneyPage("Activity", MoneySection.ACTIVITY, links) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ month = month.minusMonths(1) }) {
                Icon(painterResource(R.drawable.ic_chevron_left), "Previous month", tint = Leaf)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(month.atDay(1).format("MMMM yyyy"), color = Ink, fontWeight = FontWeight.SemiBold)
                val received = shown.sumOf { it.income() }
                Text(
                    "Spent ${formatRupees(shown.sumOf { it.spend() })}" + if (received > 0) " · received ${formatRupees(received)}" else "",
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton({ month = month.plusMonths(1) }, enabled = month < thisMonth) {
                Icon(painterResource(R.drawable.ic_chevron_right), "Next month", tint = if (month < thisMonth) Leaf else Muted.copy(alpha = 0.3f))
            }
        }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            SearchBox(search, { search = it }, placeholder = "Search payee, note, tag")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filter("All accounts", data.accounts.map { it.id to it.name }, accountId, { accountId = it }, Modifier.weight(1f))
                val categories = CategoryKind.entries.flatMap(data::categoryTree).map { it.id to data.categoryPath(it.id)!! }
                Filter("All categories", categories, categoryId, { categoryId = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filter("All types", EntryType.entries.map { it to it.label }, type, { type = it }, Modifier.weight(1f))
                Filter("All tags", data.tags.map { it to "#$it" }, tag, { tag = it }, Modifier.weight(1f))
            }
            TextButton(links.categories) { Text("Edit categories") }
        }

        if (shown.isEmpty()) Text("No entries here. Tap + to add one.", Modifier.padding(horizontal = 20.dp), color = Muted)
        for ((date, entries) in shown.groupBy { it.date }) {
            PanelSection(if (date == data.today) "Today" else date.format("EEEE d MMM"), entries) { entry ->
                EntryRow(entry, data, onOpen = { links.entry(entry.id) })
            }
        }
    }
}

private fun Entry.mentions(text: String, data: MoneyData): Boolean =
    (listOf(payee, note, data.categoryPath(categoryId), data.accountName(accountId), data.holding(holdingId)?.name) + tags)
        .any { it != null && it.contains(text, ignoreCase = true) }

@Composable
private fun <T : Any> Filter(all: String, options: List<Pair<T, String>>, chosen: T?, onChange: (T?) -> Unit, modifier: Modifier) {
    Box(modifier) { SelectBox<T?>(listOf(null to all) + options, chosen, onChange) }
}
