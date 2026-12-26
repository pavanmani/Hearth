package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.GoalAllocation
import com.pavanmani.hearth.model.GoalStatus
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Where a goal stands today.
 *
 * @param monthlyPaise what to set aside each month to be on time, or null without a date.
 * @param leftThisMonthPaise the part of it that isn't set aside yet this month.
 */
data class GoalProgress(val savedPaise: Long, val leftPaise: Long, val monthlyPaise: Long?, val leftThisMonthPaise: Long)

fun savedFor(goal: Goal, allocations: List<GoalAllocation>): Long =
    allocations.filter { it.goalId == goal.id }.sumOf { it.amountPaise }

/**
 * The monthly amount is what was left at the start of this month, shared over the months up to and
 * including the target's. So setting this month's money aside doesn't change this month's amount.
 */
fun goalProgress(goal: Goal, allocations: List<GoalAllocation>, today: LocalDate): GoalProgress {
    val mine = allocations.filter { it.goalId == goal.id }
    val month = YearMonth.from(today)
    val saved = mine.sumOf { it.amountPaise }
    val left = (goal.targetPaise - saved).coerceAtLeast(0)
    if (goal.targetDate == null || goal.status == GoalStatus.BOUGHT) return GoalProgress(saved, left, null, 0)

    val thisMonth = mine.filter { YearMonth.from(it.date) >= month }.sumOf { it.amountPaise }
    val leftAtStart = (goal.targetPaise - (saved - thisMonth)).coerceAtLeast(0)
    // A date that has passed counts as this month.
    val months = (ChronoUnit.MONTHS.between(month, YearMonth.from(goal.targetDate)) + 1).coerceAtLeast(1)
    val monthly = roundUpToRupee(leftAtStart, months)
    return GoalProgress(saved, left, monthly, (monthly - thisMonth).coerceIn(0, left))
}

/** [paise] / [parts], rounded up to a whole rupee (100 paise). */
private fun roundUpToRupee(paise: Long, parts: Long): Long {
    val size = parts * 100
    return (paise + size - 1) / size * 100
}

/** Everything set aside for goals you haven't bought yet. */
fun setAsideTotal(goals: List<Goal>, allocations: List<GoalAllocation>): Long =
    goals.filter { it.status == GoalStatus.SAVING }.sumOf { savedFor(it, allocations) }
