package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Recurring

/** @param varying subscriptions whose amount isn't fixed. They are counted, not guessed. */
data class SubscriptionCost(val monthlyPaise: Long, val yearlyPaise: Long, val varying: Int)

/** What it costs in a year, or null when the amount varies. */
fun Recurring.yearlyPaise(): Long? {
    val every = everyMonths ?: return null
    return amountPaise?.let { it * 12 / every }
}

/** What the subscriptions you are keeping cost. The monthly figure spreads a yearly one over 12 months. */
fun subscriptionCost(items: List<Recurring>): SubscriptionCost {
    val active = items.filter { it.isSubscription && it.active }
    val yearly = active.sumOf { it.yearlyPaise() ?: 0 }
    return SubscriptionCost(monthlyPaise = yearly / 12, yearlyPaise = yearly, varying = active.count { it.amountPaise == null })
}
