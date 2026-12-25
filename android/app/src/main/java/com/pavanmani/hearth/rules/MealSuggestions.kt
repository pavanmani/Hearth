package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.MealPlan
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.RecipeStatus
import com.pavanmani.hearth.model.Role
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.random.Random

// Ported from frontend/src/features/meals/suggest.ts. Keep the two in step.

data class Suggestion(val main: Recipe?, val sides: List<Recipe>)
data class DayToPlan(val date: LocalDate, val isEggDay: Boolean)
data class PlannedDay(val date: LocalDate, val suggestion: Suggestion)

/** A veg day allows only vegetarian dishes; an egg day allows both. */
fun Recipe.allowedOn(isEggDay: Boolean): Boolean = isEggDay || diet == Diet.VEG

private fun Recipe.statusWeight(): Double = when (status) {
    RecipeStatus.FAVOURITE -> 3.0
    RecipeStatus.REGULAR -> 2.0
    RecipeStatus.WANT_TO_TRY -> 1.2
}

/** Picks one item at random; an item with twice the weight is twice as likely. */
private fun <T> weightedPick(items: List<T>, random: Random, weight: (T) -> Double): T? {
    val total = items.sumOf(weight)
    if (items.isEmpty() || total <= 0) return null
    var roll = random.nextDouble() * total
    for (item in items) {
        roll -= weight(item)
        if (roll < 0) return item
    }
    return items.last()
}

/** @param exclude mains to skip, such as the dish being swapped for another. */
fun suggestMain(
    recipes: List<Recipe>,
    plans: List<MealPlan>,
    date: LocalDate,
    isEggDay: Boolean,
    noRepeatDays: Int,
    exclude: Set<String> = emptySet(),
    random: Random = Random.Default,
): Recipe? {
    val mains = recipes.filter { it.role == Role.MAIN && it.allowedOn(isEggDay) && it.id !in exclude }
    if (mains.isEmpty()) return null

    // For each dish, how many days away its nearest use is, before or after this date.
    val nearestUse = mutableMapOf<String, Long>()
    for (plan in plans) {
        val mainId = plan.mainRecipeId
        if (mainId == null || plan.date == date) continue
        val gap = abs(ChronoUnit.DAYS.between(date, plan.date))
        nearestUse[mainId] = minOf(gap, nearestUse[mainId] ?: Long.MAX_VALUE)
    }
    fun gapOf(recipe: Recipe) = nearestUse[recipe.id] ?: Long.MAX_VALUE

    // If every dish was used recently, fall back to the ones used longest ago.
    val pool = mains.filter { gapOf(it) > noRepeatDays }.ifEmpty {
        val longest = mains.maxOf { gapOf(it) }
        mains.filter { gapOf(it) == longest }
    }

    val recipesById = recipes.associateBy { it.id }
    val neighbourCategories = plans
        .filter { it.date == date.minusDays(1) || it.date == date.plusDays(1) }
        .mapNotNull { recipesById[it.mainRecipeId]?.category }
        .toSet()

    return weightedPick(pool, random) {
        it.statusWeight() * (if (it.category in neighbourCategories) 0.15 else 1.0)
    }
}

/** Adds up to two sides until the lunch reaches the protein target. */
fun suggestSides(
    main: Recipe?,
    recipes: List<Recipe>,
    isEggDay: Boolean,
    proteinTargetG: Int,
    recentSideIds: Set<String> = emptySet(),
    random: Random = Random.Default,
): List<Recipe> {
    var total = main?.proteinG ?: 0
    val picked = mutableListOf<Recipe>()
    val pool = recipes
        .filter { it.role == Role.SIDE && it.proteinG > 0 && it.allowedOn(isEggDay) }
        .toMutableList()

    while (total < proteinTargetG && picked.size < 2) {
        // Sides from the last couple of days are less likely, so the same one doesn't show up daily.
        val side = weightedPick(pool, random) {
            it.proteinG * it.statusWeight() * (if (it.id in recentSideIds) 0.25 else 1.0)
        } ?: break
        picked += side
        total += side.proteinG
        pool -= side
    }
    return picked
}

/** A whole lunch: one main plus any sides it needs. */
fun suggestLunch(
    recipes: List<Recipe>,
    plans: List<MealPlan>,
    date: LocalDate,
    isEggDay: Boolean,
    noRepeatDays: Int,
    proteinTargetG: Int,
    exclude: Set<String> = emptySet(),
    random: Random = Random.Default,
): Suggestion {
    val main = suggestMain(recipes, plans, date, isEggDay, noRepeatDays, exclude, random)
    val recentSideIds = plans
        .filter { it.date != date && abs(ChronoUnit.DAYS.between(date, it.date)) <= 2 }
        .flatMap { it.sideRecipeIds }
        .toSet()
    return Suggestion(main, suggestSides(main, recipes, isEggDay, proteinTargetG, recentSideIds, random))
}

/** Fills every date that has no main yet; each pick counts toward the next one's no-repeat check. */
fun planDays(
    days: List<DayToPlan>,
    recipes: List<Recipe>,
    plans: List<MealPlan>,
    noRepeatDays: Int,
    proteinTargetG: Int,
    random: Random = Random.Default,
): List<PlannedDay> {
    val allPlans = plans.toMutableList()
    val planned = mutableListOf<PlannedDay>()
    for (day in days) {
        if (allPlans.any { it.date == day.date && it.mainRecipeId != null }) continue
        val suggestion = suggestLunch(
            recipes, allPlans, day.date, day.isEggDay, noRepeatDays, proteinTargetG, random = random,
        )
        val main = suggestion.main ?: continue
        allPlans += MealPlan(day.date, main.id, suggestion.sides.map { it.id })
        planned += PlannedDay(day.date, suggestion)
    }
    return planned
}

/** Total protein, in grams, of a planned lunch. */
fun lunchProtein(plan: MealPlan?, recipesById: Map<String, Recipe>): Int {
    if (plan == null) return 0
    return (listOfNotNull(plan.mainRecipeId) + plan.sideRecipeIds).sumOf { recipesById[it]?.proteinG ?: 0 }
}
