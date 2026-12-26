package com.pavanmani.hearth.money

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.rules.BillStatus
import com.pavanmani.hearth.rules.MonthFlow
import com.pavanmani.hearth.rules.NetWorth
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.formatRupeesShort
import com.pavanmani.hearth.rules.inMonth
import com.pavanmani.hearth.rules.income
import com.pavanmani.hearth.rules.needsAttention
import com.pavanmani.hearth.rules.netWorth
import com.pavanmani.hearth.rules.occurrences
import com.pavanmani.hearth.rules.owed
import com.pavanmani.hearth.rules.spend
import com.pavanmani.hearth.rules.spendByCategory
import com.pavanmani.hearth.rules.spendByTag
import com.pavanmani.hearth.rules.trend
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.ChiliSoft
import com.pavanmani.hearth.ui.Fill
import com.pavanmani.hearth.ui.IconTile
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.LateStyle
import com.pavanmani.hearth.ui.MoneyDark
import com.pavanmani.hearth.ui.MoneyMid
import com.pavanmani.hearth.ui.MoneyStyle
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.format
import java.time.YearMonth
import kotlinx.coroutines.flow.map

/** Money's first screen: what you have, what needs you, and where this month's money went. */
@Composable
fun OverviewScreen(app: HearthApp, links: MoneyLinks) {
    val data = moneyData(app) ?: return
    val month = YearMonth.from(data.today)
    // Archived accounts still count, because the money is still yours. Archived investments don't.
    val worth = netWorth(data.accounts, data.balances, data.holdings.filter { !it.archived }.map(data::summary))
    MoneyPage(
        MoneySection.OVERVIEW, links, "Net worth", worth.totalPaise,
        numberColor = if (worth.totalPaise < 0) Chili else Ink, below = { WorthParts(worth) },
    ) {
        if (data.accounts.isEmpty()) {
            Hint("Start in Accounts: add your bank accounts, cash, cards and loans with today's balances. Then log spending with the + button.")
        }
        SetAsideCard(data, onOpen = { links.section(MoneySection.GOALS) })
        BillsNeedYou(data, onOpen = { links.section(MoneySection.BILLS) })
        AccountStrip(data, onOpen = links.account)
        ThisMonth(data, month)
        WhereItWent(data, month, links)
        SixMonths(trend(data.entries, month, 6))
    }
}

@Composable
private fun WorthParts(worth: NetWorth) {
    val parts = listOf(
        "Bank, cash" to worth.bankCashPaise,
        "Invested" to worth.investmentsPaise,
        "Cards owed" to -worth.cardsPaise,
        "Loans owed" to -worth.loansPaise,
    ).filter { it.second != 0L }
    // Four parts look better as two rows of two.
    val perRow = if (parts.size == 4) 2 else 3
    for (row in parts.chunked(perRow)) {
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
            for ((label, paise) in row) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = OnHeader, style = MaterialTheme.typography.bodySmall)
                    Amount(formatRupees(paise))
                }
            }
        }
    }
}

/** How much of your money is spoken for by goals. */
@Composable
private fun SetAsideCard(data: MoneyData, onOpen: () -> Unit) {
    if (data.setAside == 0L) return
    val free = data.inHand - data.setAside
    Panel(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            for ((label, paise) in listOf("Free to use" to free, "Set aside for goals" to data.setAside)) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
                    Text(formatRupees(paise), color = if (paise < 0) Chili else Ink, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

/** One card that leads to Bills when something there is late, due or needs confirming. */
@Composable
private fun BillsNeedYou(data: MoneyData, onOpen: () -> Unit) {
    val furthest = data.recurring.maxOfOrNull { it.remindDays } ?: 0
    val bills = needsAttention(data.occurrences(data.today.plusDays(furthest.toLong())), data.today)
    val first = bills.firstOrNull() ?: return
    val late = first.status == BillStatus.OVERDUE
    Panel(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp), color = if (late) ChiliSoft else Surface) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(16.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            IconTile(R.drawable.ic_wallet, if (late) LateStyle else MoneyStyle)
            Column(Modifier.weight(1f)) {
                Text(if (bills.size == 1) "1 bill needs you" else "${bills.size} bills need you", color = Ink, fontWeight = FontWeight.SemiBold)
                Text(
                    "${first.item.name}: ${dueText(first, data.today)}",
                    color = if (late) Chili else Muted, fontWeight = if (late) FontWeight.SemiBold else null, style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(18.dp), tint = Ink)
        }
    }
}

@Composable
private fun AccountStrip(data: MoneyData, onOpen: (String) -> Unit) {
    val open = data.accounts.filter { !it.archived }
    if (open.isEmpty()) return
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp).height(IntrinsicSize.Max),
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

@Composable
private fun ThisMonth(data: MoneyData, month: YearMonth) {
    val entries = data.entries.inMonth(month)
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        SectionTitle(month.atDay(1).format("MMMM"))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((label, paise) in listOf("Spent" to entries.sumOf { it.spend() }, "Received" to entries.sumOf { it.income() })) {
                Panel(Modifier.weight(1f)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text(formatRupees(paise), color = Ink, style = MaterialTheme.typography.titleLarge)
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

    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        SectionTitle("Where it went")
        Segmented(listOf(false to "Categories", true to "Tags"), byTag, onSelect = { byTag = it; parentId = null })
        if (parentId != null) {
            TextButton({ parentId = null }) { Text("‹ All categories · ${data.categoryPath(parentId)}") }
        }
        if (items.isEmpty()) Text("No spending logged this month.", Modifier.padding(start = 4.dp, top = 12.dp), color = Muted)
        else Panel(Modifier.padding(top = 12.dp)) {
            Spacer(Modifier.height(6.dp))
            items.forEachIndexed { index, item ->
                val share = if (!byTag && parentId == null && total > 0) "  ${Math.round(item.amountPaise * 100.0 / total)}%" else ""
                Column(
                    Modifier.fillMaxWidth().clickable {
                        if (item.hasChildren) parentId = item.id
                        else links.activity(month.toString(), null, item.id, item.name.takeIf { it.startsWith("#") && byTag }?.drop(1))
                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                        Text(item.name, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatRupees(item.amountPaise), color = Ink)
                        if (share.isNotEmpty()) Text(share, color = Muted)
                    }
                    Bar((item.amountPaise.toFloat() / biggest).coerceIn(0.02f, 1f), if (index == 0) MoneyDark else if (item.id == null && !byTag) Color(0xFF7C8A82) else MoneyMid, Modifier.padding(top = 6.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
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
    Box(modifier.fillMaxWidth().height(8.dp).background(Fill, CircleShape)) {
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
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        SectionTitle("Spent each month")
        Panel {
            Column(Modifier.padding(16.dp)) {
                val received = if (current.incomePaise > 0) ", received ${formatRupees(current.incomePaise)}" else ""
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
                            Text(
                                if (month.spendPaise > 0) formatRupeesShort(month.spendPaise) else "",
                                color = if (index == chosen) Ink else Muted, fontSize = 12.sp, maxLines = 1,
                                fontWeight = if (index == chosen) FontWeight.Bold else null,
                            )
                            Box(Modifier.height(100.dp), contentAlignment = Alignment.BottomCenter) {
                                val height = if (month.spendPaise <= 0) 0f else (96f * month.spendPaise / biggest).coerceAtLeast(6f)
                                Box(
                                    Modifier.width(30.dp).height(height.dp)
                                        .background(if (index == chosen) MoneyDark else MoneyMid, RoundedCornerShape(9.dp)),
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
