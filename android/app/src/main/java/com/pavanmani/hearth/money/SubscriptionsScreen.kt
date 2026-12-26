package com.pavanmani.hearth.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Recurring
import com.pavanmani.hearth.rules.BillStatus
import com.pavanmani.hearth.rules.formatRupees
import com.pavanmani.hearth.rules.occurrences
import com.pavanmani.hearth.rules.subscriptionCost
import com.pavanmani.hearth.ui.IconTile
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.MoneyStyle
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.OnHeader
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.format
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.map

/** What you subscribe to, when each one renews, and what they cost together. */
@Composable
fun SubscriptionsScreen(app: HearthApp, links: MoneyLinks) {
    val data = moneyData(app) ?: return
    val all = data.recurring.filter { it.isSubscription }
    val cost = subscriptionCost(all)
    val renewals = all.filter { it.active }.map { it to data.nextRenewal(it) }.sortedBy { it.second ?: LocalDate.MAX }

    MoneyPage(
        MoneySection.SUBSCRIPTIONS, links, "Subscriptions each month", cost.monthlyPaise,
        action = { SecondaryButton("Add one", links.newSubscription, color = Surface) },
        below = {
            val varying = if (cost.varying > 0) ", plus ${cost.varying} with a varying amount" else ""
            Text("${formatRupees(cost.yearlyPaise)} a year$varying", color = OnHeader)
        },
    ) {
        if (all.isEmpty()) {
            Hint(
                "Add Netflix, your gym, cloud storage and the like. Hearth adds up what they cost and reminds you before each one renews. " +
                    "Already have one under Bills? Open it there and tick \"It's a subscription\".",
            )
        }
        val confirm = data.occurrences(data.today, all).filter { it.status == BillStatus.UNCONFIRMED || it.status == BillStatus.OVERDUE }
        PanelSection("Did these renew?", confirm) { bill -> BillRow(app, data, bill, onOpen = { links.recurring(bill.item.id) }) }
        PanelSection("Next renewals", renewals) { (item, date) ->
            SubscriptionRow(item, date, data.today, onOpen = { links.recurring(item.id) })
        }
        PanelSection("Cancelled", all.filter { !it.active }) { item ->
            SubscriptionRow(item, null, data.today, onOpen = { links.recurring(item.id) })
        }
    }
}

/** The first due date from today on that isn't paid or skipped yet. */
private fun MoneyData.nextRenewal(item: Recurring): LocalDate? =
    occurrences(today.plusYears(1).plusDays(1), listOf(item)).find { it.dueDate >= today && !it.status.isSettled }?.dueDate

@Composable
private fun SubscriptionRow(item: Recurring, next: LocalDate?, today: LocalDate, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = onOpen).heightIn(min = 72.dp).padding(16.dp, 12.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        IconTile(R.drawable.ic_repeat, MoneyStyle)
        Column(Modifier.weight(1f)) {
            Text(item.name, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val soon = next != null && next <= today.plusDays(item.remindDays.toLong())
            val text = listOfNotNull(next?.let { renewsIn(it, today) }, if (item.autopay && item.active) "autopay" else null)
            if (text.isNotEmpty()) {
                Text(
                    text.joinToString(", "), color = if (soon) Ink else Muted,
                    fontWeight = if (soon) FontWeight.SemiBold else null, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Amount(item.amountPaise?.let(::formatRupees) ?: "Varies")
            Text(howOften(item.everyMonths), color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun renewsIn(date: LocalDate, today: LocalDate): String = when (val days = ChronoUnit.DAYS.between(today, date)) {
    0L -> "Renews today"
    1L -> "Renews tomorrow"
    in 2..14 -> "Renews in $days days"
    else -> "Renews ${date.format(if (date.year == today.year) "d MMM" else "d MMM yyyy")}"
}

private fun howOften(everyMonths: Int?) = when (everyMonths) {
    1 -> "a month"
    12 -> "a year"
    else -> "every $everyMonths months"
}
