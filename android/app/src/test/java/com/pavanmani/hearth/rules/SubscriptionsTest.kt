package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Recurring
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SubscriptionsTest {
    private fun item(rupees: Long?, every: Int, subscription: Boolean = true, active: Boolean = true) = Recurring(
        name = "x", amountPaise = rupees?.times(100), accountId = "bank", firstDue = LocalDate.parse("2026-12-01"),
        everyMonths = every, isSubscription = subscription, active = active,
    )

    @Test
    fun `yearly and quarterly plans are spread over the months`() {
        val cost = subscriptionCost(listOf(item(199, 1), item(1_499, 12), item(300, 3)))
        assertEquals(SubscriptionCost(monthlyPaise = 423_91, yearlyPaise = 5_087_00, varying = 0), cost)
    }

    @Test
    fun `paused ones and ordinary bills don't count, and varying ones are counted apart`() {
        val cost = subscriptionCost(listOf(item(199, 1, active = false), item(20_000, 1, subscription = false), item(null, 1)))
        assertEquals(SubscriptionCost(0, 0, varying = 1), cost)
    }
}
