package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.MealPlan
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.RecipeStatus
import com.pavanmani.hearth.model.Role
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MealSuggestionsTest {
    private val random = Random(1) // a fixed seed gives the same "random" picks on every run
    private val day = LocalDate.parse("2026-12-14")
    private var nextId = 0

    private fun recipe(
        role: Role = Role.MAIN,
        diet: Diet = Diet.VEG,
        category: Category = Category.CURRY,
        proteinG: Int = 5,
    ) = Recipe("r${nextId++}", "x", role, diet, category, proteinG, RecipeStatus.REGULAR)

    private val pappu = recipe(category = Category.PAPPU)
    private val fry = recipe(category = Category.FRY)
    private val eggCurry = recipe(category = Category.EGG, diet = Diet.EGG)
    private val dishes = listOf(pappu, fry, eggCurry)

    private fun main(isEggDay: Boolean, plans: List<MealPlan> = emptyList(), recipes: List<Recipe> = dishes) =
        suggestMain(recipes, plans, day, isEggDay, noRepeatDays = 10, random = random)

    @Test
    fun `never suggests egg dishes on a veg day`() {
        repeat(50) { assertEquals(Diet.VEG, main(isEggDay = false)?.diet) }
    }

    @Test
    fun `can suggest egg dishes on an egg day`() {
        assertTrue(List(200) { main(isEggDay = true) }.contains(eggCurry))
    }

    @Test
    fun `skips dishes planned within the no-repeat window, before or after`() {
        val plans = listOf(MealPlan(day.minusDays(6), pappu.id), MealPlan(day.plusDays(6), fry.id))
        repeat(30) { assertEquals(eggCurry, main(isEggDay = true, plans)) }
    }

    @Test
    fun `falls back to the least recently used dish when everything is recent`() {
        val plans = listOf(MealPlan(day.minusDays(1), pappu.id), MealPlan(day.minusDays(4), fry.id))
        assertEquals(fry, main(isEggDay = false, plans))
    }

    @Test
    fun `makes the neighbouring days' category less likely`() {
        val recipes = listOf(pappu, recipe(category = Category.PAPPU), fry)
        val plans = listOf(MealPlan(day.minusDays(1), pappu.id))
        val pappuCount = (1..400).count { main(isEggDay = false, plans, recipes)?.category == Category.PAPPU }
        assertTrue("picked pappu $pappuCount times", pappuCount < 120)
    }

    @Test
    fun `offers egg sides only on egg days`() {
        val sides = listOf(
            recipe(Role.SIDE, Diet.EGG, proteinG = 12),
            recipe(Role.SIDE, proteinG = 8),
            recipe(Role.SIDE, proteinG = 9),
        )
        repeat(50) {
            val picked = suggestSides(recipe(proteinG = 3), sides, isEggDay = false, proteinTargetG = 25, random = random)
            assertTrue(picked.none { it.diet == Diet.EGG })
        }
    }

    @Test
    fun `adds no sides when the main already meets the target`() {
        val sides = listOf(recipe(Role.SIDE, proteinG = 12))
        assertEquals(emptyList<Recipe>(), suggestSides(recipe(proteinG = 30), sides, true, 25))
    }

    @Test
    fun `adds at most two different sides`() {
        val sides = List(3) { recipe(Role.SIDE, proteinG = 9) }
        val picked = suggestSides(recipe(proteinG = 0), sides, true, 100, random = random)
        assertEquals(2, picked.toSet().size)
        assertEquals(2, picked.size)
    }

    @Test
    fun `rarely repeats the side used the day before`() {
        val paneer = recipe(Role.SIDE, proteinG = 14)
        val curd = recipe(Role.SIDE, proteinG = 8)
        val main = recipe(proteinG = 15)
        // Without the penalty paneer would win about 64% of the time; with it, about 30%.
        val repeats = (1..400).count {
            suggestSides(main, listOf(paneer, curd), false, 25, setOf(paneer.id), random).first() == paneer
        }
        assertTrue("repeated $repeats times", repeats < 180)
    }

    @Test
    fun `fills a week without repeating a main`() {
        val categories = listOf(Category.PAPPU, Category.CURRY, Category.FRY, Category.PULUSU)
        val recipes = List(12) { recipe(category = categories[it % 4]) }
        val week = List(7) { DayToPlan(day.plusDays(it.toLong()), isEggDay = false) }
        val planned = planDays(week, recipes, emptyList(), 10, 25, random)
        assertEquals(7, planned.size)
        assertEquals(7, planned.map { it.suggestion.main }.toSet().size)
    }

    @Test
    fun `leaves days that already have a main`() {
        val recipes = listOf(recipe(), recipe())
        val days = listOf(DayToPlan(day, false), DayToPlan(day.plusDays(1), false))
        val planned = planDays(days, recipes, listOf(MealPlan(day, recipes[0].id)), 10, 25, random)
        assertEquals(listOf(day.plusDays(1)), planned.map { it.date })
        assertEquals(recipes[1], planned.single().suggestion.main)
    }

    @Test
    fun `adds up a lunch's protein and ignores deleted recipes`() {
        val main = recipe(proteinG = 15)
        val side = recipe(Role.SIDE, proteinG = 8)
        val byId = listOf(main, side).associateBy { it.id }
        assertEquals(23, lunchProtein(MealPlan(day, main.id, listOf(side.id, "deleted")), byId))
        assertEquals(0, lunchProtein(null, byId))
    }
}
