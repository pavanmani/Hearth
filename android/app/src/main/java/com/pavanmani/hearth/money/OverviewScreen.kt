package com.pavanmani.hearth.money

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.rules.MonthFlow
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.formatRupeesShort
import com.pavanmani.hearth.rules.inMonth
import com.pavanmani.hearth.rules.income
import com.pavanmani.hearth.rules.needsAttention
import com.pavanmani.hearth.rules.netWorth
import com.pavanmani.hearth.rules.owed
import com.pavanmani.hearth.rules.spend
import com.pavanmani.hearth.rules.spendByCategory
import com.pavanmani.hearth.rules.spendByTag
import com.pavanmani.hearth.rules.trend
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.LeafSoft
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.format
import java.time.YearMonth

/** Money's first screen: what you have, what needs you, and where this month's money went. */
@Composable
fun OverviewScreen(app: HearthApp, links: MoneyLinks) {
    val data = moneyData(app) ?: return
    val month = YearMonth.from(data.today)
    MoneyPage("Money", MoneySection.OVERVIEW, links, subtitle = data.today.format("MMMM yyyy")) {
        if (data.accounts.isEmpty()) {
            Hint("Start in Accounts: add your bank accounts, cash, cards and loans with today's balances. Then log spending with the + button.")
        }
        NetWorthBox(data)
        AccountStrip(data, onOpen = links.account)
        MoneyAttention(app, data, "Needs you", onOpen = { links.recurring(it) }, onAll = { links.section(MoneySection.BILLS) })
        ThisMonth(data, month)
        WhereItWent(data, month, links)
        SixMonths(trend(data.entries, month, 6))
    }
}

@Composable
private fun NetWorthBox(data: MoneyData) {
    // Archived accounts still count, because the money is still yours. Archived investments don't.
    val worth = netWorth(data.accounts, data.balances, data.holdings.filter { !it.archived }.map(data::summary))
    val parts = listOf(
        "Bank and cash" to worth.bankCashPaise,
        "Investments" to worth.investmentsPaise,
        "Cards owed" to worth.cardsPaise,
        "Loans" to worth.loansPaise,
    ).filter { it.second != 0L }
    BigNumber("Net worth", worth.totalPaise, if (worth.totalPaise < 0) Chili else Ink) {
        for ((label, paise) in parts) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                Text(label, color = Muted)
                Text(formatRupees(paise), color = Ink)
            }
        }
    }
}

@Composable
private fun AccountStrip(data: MoneyData, onOpen: (String) -> Unit) {
    val open = data.accounts.filter { !it.archived }
    if (open.isEmpty()) return
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (account in open) {
            val balance = data.balanceOf(account)
            val statement = data.statement(account)
            Panel(Modifier.width(160.dp).clickable { onOpen(account.id) }) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(account.name, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Amount(
                        formatRupees(if (account.kind.isDebt) owed(balance) else balance),
                        if (!account.kind.isDebt && balance < 0) Chili else Ink,
                    )
                    val note = when {
                        !account.kind.isDebt -> "balance"
                        statement?.dueDate != null && statement.amountDuePaise > 0 ->
                            "${formatRupeesShort(statement.amountDuePaise)} due ${statement.dueDate.format("d MMM")}"
                        else -> "owed"
                    }
                    Text(note, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
        }
    }
}

/** Bills and autopay that need you. Today shows this too. */
@Composable
fun MoneyAttention(app: HearthApp, data: MoneyData, title: String, onOpen: (String) -> Unit, onAll: () -> Unit) {
    val furthest = data.recurring.maxOfOrNull { it.remindDays } ?: 0
    val bills = needsAttention(data.occurrences(data.today.plusDays(furthest.toLong())), data.today)
    PanelSection(title, bills, action = { TextButton(onAll) { Text("All bills") } }) { bill ->
        BillRow(app, data, bill, onOpen = { onOpen(bill.item.id) })
    }
}

@Composable
private fun ThisMonth(data: MoneyData, month: YearMonth) {
    val entries = data.entries.inMonth(month)
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        SectionTitle("This month")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((label, paise) in listOf("Spent" to entries.sumOf { it.spend() }, "Received" to entries.sumOf { it.income() })) {
                Panel(Modifier.weight(1f)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text(formatRupees(paise), color = Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** This month's spending as bars, biggest first. A category with subcategories opens into them. */
@Composable
private fun WhereItWent(data: MoneyData, month: YearMonth, links: MoneyLinks) {
    var byTag by rememberSaveable { mutableStateOf(false) }
    var parentId by rememberSaveable { mutableStateOf<String?>(null) }
    val entries = data.entries.inMonth(month)
    val total = entries.sumOf { it.spend() }
    val items = if (byTag) spendByTag(entries) else spendByCategory(entries, data.categories, parentId)
    val biggest = items.maxOfOrNull { it.amountPaise }?.coerceAtLeast(1) ?: 1

    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        SectionTitle("Where it went")
        Segmented(listOf(false to "Categories", true to "Tags"), byTag, onSelect = { byTag = it; parentId = null })
        if (parentId != null) {
            TextButton({ parentId = null }) { Text("‹ All categories · ${data.categoryPath(parentId)}") }
        }
        if (items.isEmpty()) Text("No spending logged this month.", Modifier.padding(start = 4.dp, top = 12.dp), color = Muted)
        else Panel(Modifier.padding(top = 12.dp)) {
            for (item in items) {
                val share = if (!byTag && parentId == null && total > 0) "  ${Math.round(item.amountPaise * 100.0 / total)}%" else ""
                Column(
                    Modifier.fillMaxWidth().clickable {
                        if (item.hasChildren) parentId = item.id
                        else links.activity(month.toString(), null, item.id, item.name.takeIf { it.startsWith("#") && byTag }?.drop(1))
                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                        Text(item.name, Modifier.weight(1f), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatRupees(item.amountPaise), color = Ink)
                        if (share.isNotEmpty()) Text(share, color = Muted)
                    }
                    Bar((item.amountPaise.toFloat() / biggest).coerceIn(0.02f, 1f), Leaf, Modifier.padding(top = 6.dp))
                }
            }
            if (byTag) {
                Text(
                    "An entry with several tags counts under each, so these can add up to more than the total.",
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** @param share how much is filled, from 0 to 1. */
@Composable
fun Bar(share: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).background(LeafSoft, CircleShape)) {
        Box(Modifier.fillMaxWidth(share).height(8.dp).background(color, CircleShape))
    }
}

/** Spending in the last six months. Tap a month to read its numbers. */
@Composable
private fun SixMonths(months: List<MonthFlow>) {
    if (months.all { it.spendPaise == 0L }) return
    var chosen by rememberSaveable { mutableIntStateOf(months.lastIndex) }
    val biggest = months.maxOf { it.spendPaise }.coerceAtLeast(1)
    val current = months[chosen]
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        SectionTitle("Last six months")
        Panel {
            Column(Modifier.padding(16.dp)) {
                val received = if (current.incomePaise > 0) " · received ${formatRupees(current.incomePaise)}" else ""
                Text("${current.month.atDay(1).format("MMMM")}: spent ${formatRupees(current.spendPaise)}$received", color = Ink)
                Row(Modifier.padding(top = 12.dp)) {
                    months.forEachIndexed { index, month ->
                        val name = month.month.atDay(1).format("MMMM")
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .selectable(index == chosen, onClick = { chosen = index })
                                .semantics { contentDescription = "$name, spent ${formatRupees(month.spendPaise)}" },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.height(96.dp), contentAlignment = Alignment.BottomCenter) {
                                val height = if (month.spendPaise <= 0) 0f else (96f * month.spendPaise / biggest).coerceAtLeast(4f)
                                Box(
                                    Modifier.width(24.dp).height(height.dp)
                                        .background(if (index == chosen) Leaf else Leaf.copy(alpha = 0.45f), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                                )
                            }
                            Text(name.take(3), Modifier.padding(vertical = 4.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
