package com.pavanmani.hearth.meals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.DaySetting
import com.pavanmani.hearth.model.MealPlan
import com.pavanmani.hearth.model.Profile
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.rules.DayToPlan
import com.pavanmani.hearth.rules.Suggestion
import com.pavanmani.hearth.rules.lunchProtein
import com.pavanmani.hearth.rules.planDays
import com.pavanmani.hearth.rules.suggestLunch
import com.pavanmani.hearth.rules.suggestSides
import com.pavanmani.hearth.rules.weekday
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.flow.map

val Category.label: String
    get() = when (this) {
        Category.PAPPU -> "Pappu & dal"
        Category.CURRY -> "Curry"
        Category.FRY -> "Fry & poriyal"
        Category.PULUSU -> "Pulusu & rasam"
        Category.RICE -> "Rice dish"
        Category.EGG -> "Egg dish"
        Category.SIDE -> "Side"
    }

/** Everything the lunch screens need to know, gathered from four tables. It only reads; HearthStore saves. */
class LunchPlanner(
    val recipes: List<Recipe>,
    private val plans: List<MealPlan>,
    daySettings: List<DaySetting>,
    val profile: Profile,
) {
    private val recipesById = recipes.associateBy { it.id }
    private val plansByDate = plans.associateBy { it.date }
    private val eggDays = daySettings.associate { it.date to it.isEggDay }

    /** A date's own switch wins over the default egg weekdays in Settings. */
    fun isEggDay(date: LocalDate): Boolean = eggDays[date] ?: (date.weekday() in profile.eggWeekdays)

    fun main(date: LocalDate): Recipe? = recipesById[plansByDate[date]?.mainRecipeId]
    fun sides(date: LocalDate): List<Recipe> =
        plansByDate[date]?.sideRecipeIds.orEmpty().mapNotNull { recipesById[it] }

    fun protein(date: LocalDate): Int = lunchProtein(plansByDate[date], recipesById)

    fun suggest(date: LocalDate, exclude: Set<String> = emptySet()): Suggestion = suggestLunch(
        recipes, plans, date, isEggDay(date), profile.noRepeatDays, profile.proteinTargetG, exclude,
    )

    fun suggestSidesFor(date: LocalDate): List<Recipe> =
        suggestSides(main(date), recipes, isEggDay(date), profile.proteinTargetG)

    fun fill(dates: List<LocalDate>) =
        planDays(dates.map { DayToPlan(it, isEggDay(it)) }, recipes, plans, profile.noRepeatDays, profile.proteinTargetG)

    /** Days from the nearest other lunch with this main until [date]; negative when that lunch comes later. */
    fun nearestUse(recipe: Recipe, date: LocalDate): Long? = plans
        .filter { it.mainRecipeId == recipe.id && it.date != date }
        .map { ChronoUnit.DAYS.between(it.date, date) }
        .minByOrNull { abs(it) }
}

/** Null until everything has been read from the database. */
@Composable
fun lunchPlanner(app: HearthApp): LunchPlanner? {
    val recipes by app.store.recipes.collectAsStateWithLifecycle(initialValue = null)
    val plans by app.store.mealPlans.collectAsStateWithLifecycle(initialValue = null)
    val days by app.store.daySettings.collectAsStateWithLifecycle(initialValue = null)
    val profile by app.store.profile.collectAsStateWithLifecycle(initialValue = null)
    return LunchPlanner(recipes ?: return null, plans ?: return null, days ?: return null, profile ?: return null)
}

/** Saves a lunch in the background. */
fun HearthApp.saveLunch(date: LocalDate, main: Recipe?, sides: List<Recipe>) =
    change { store.setLunch(date, main?.id, sides.map { it.id }) }
