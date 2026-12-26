package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.GoalAllocation
import com.pavanmani.hearth.model.GoalStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class GoalsTest {
    private val today = LocalDate.parse("2026-12-26")
    private val phone = Goal(name = "Pixel", targetPaise = 1_10_000_00, targetDate = LocalDate.parse("2027-06-15"))

    private fun aside(rupees: Long, date: String, goal: Goal = phone) =
        GoalAllocation(goalId = goal.id, date = LocalDate.parse(date), amountPaise = rupees * 100)

    @Test
    fun `the monthly amount covers this month and the target's, rounded up to a rupee`() {
        // December to June is 7 months: 1,10,000 / 7 = 15,714.28...
        val progress = goalProgress(phone, emptyList(), today)
        assertEquals(GoalProgress(0, 1_10_000_00, 15_715_00, 15_715_00), progress)
    }

    @Test
    fun `setting money aside this month lowers what is left this month, not the monthly amount`() {
        val some = goalProgress(phone, listOf(aside(10_000, "2026-12-05")), today)
        assertEquals(15_715_00L, some.monthlyPaise)
        assertEquals(5_715_00L, some.leftThisMonthPaise)
        val more = goalProgress(phone, listOf(aside(20_000, "2026-12-05")), today)
        assertEquals(0L, more.leftThisMonthPaise)
        assertEquals(90_000_00L, more.leftPaise)
    }

    @Test
    fun `earlier savings lower the monthly amount, and taking money out raises it`() {
        val saved = listOf(aside(50_000, "2026-11-01"), aside(-10_000, "2026-11-20"))
        assertEquals(10_000_00L, goalProgress(phone, saved, today).monthlyPaise) // 70,000 over 7 months
    }

    @Test
    fun `a date that has passed asks for the rest now`() {
        val late = phone.copy(targetDate = LocalDate.parse("2026-10-01"))
        assertEquals(1_10_000_00L, goalProgress(late, emptyList(), today).leftThisMonthPaise)
    }

    @Test
    fun `a wish without a date and a goal that is reached ask for nothing`() {
        assertEquals(null, goalProgress(phone.copy(targetDate = null), emptyList(), today).monthlyPaise)
        assertEquals(0L, goalProgress(phone, listOf(aside(1_20_000, "2026-11-01")), today).leftThisMonthPaise)
    }

    @Test
    fun `only goals you are still saving for hold money back`() {
        val bought = Goal(name = "Bike", targetPaise = 100, status = GoalStatus.BOUGHT)
        val all = listOf(aside(500, "2026-12-01"), aside(900, "2026-12-01", bought))
        assertEquals(500_00L, setAsideTotal(listOf(phone, bought), all))
    }
}
