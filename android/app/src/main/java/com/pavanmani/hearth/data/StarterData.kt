package com.pavanmani.hearth.data

import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.ActivityKind
import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.RecipeStatus
import com.pavanmani.hearth.model.Role

// The same starter data as frontend/src/data. Protein is a rough estimate per serving.
// Never add bitter gourd (kakarakaya, karela) here.

fun starterActivities(): List<Activity> = listOf(
    Activity(name = "Gym", weekdays = (1..6).toSet(), color = "#1f4d3a", sortOrder = 0),
    Activity(name = "Study", kind = ActivityKind.TIMED, targetMinutes = 60, color = "#3b6ea5", sortOrder = 1),
)

fun starterRecipes(): List<Recipe> = listOf(
    // Pappu & dal
    Recipe(name = "Tomato pappu", category = Category.PAPPU, proteinG = 12, status = RecipeStatus.FAVOURITE),
    Recipe(name = "Palakura pappu", category = Category.PAPPU, proteinG = 13),
    Recipe(name = "Gongura pappu", category = Category.PAPPU, proteinG = 12, status = RecipeStatus.FAVOURITE),
    Recipe(name = "Mamidikaya pappu", category = Category.PAPPU, proteinG = 11),
    Recipe(name = "Dosakaya pappu", category = Category.PAPPU, proteinG = 11),
    Recipe(name = "Sorakaya pappu", category = Category.PAPPU, proteinG = 11),
    Recipe(name = "Mudda pappu with avakaya", category = Category.PAPPU, proteinG = 12),
    Recipe(name = "Sambar", category = Category.PAPPU, proteinG = 9, status = RecipeStatus.FAVOURITE),
    // Curries
    Recipe(name = "Gutti vankaya kura", category = Category.CURRY, proteinG = 5, status = RecipeStatus.FAVOURITE),
    Recipe(name = "Vankaya tomato kura", category = Category.CURRY, proteinG = 4),
    Recipe(name = "Aloo tomato kura", category = Category.CURRY, proteinG = 4),
    Recipe(name = "Mixed veg kurma", category = Category.CURRY, proteinG = 6),
    Recipe(name = "Senagala kura (chana curry)", category = Category.CURRY, proteinG = 14),
    Recipe(name = "Rajma curry", category = Category.CURRY, proteinG = 13),
    Recipe(name = "Paneer curry", category = Category.CURRY, proteinG = 18),
    // Fries & poriyal
    Recipe(name = "Bendakaya vepudu", category = Category.FRY, proteinG = 3, status = RecipeStatus.FAVOURITE),
    Recipe(name = "Dondakaya vepudu", category = Category.FRY, proteinG = 3),
    Recipe(name = "Aloo fry", category = Category.FRY, proteinG = 3),
    Recipe(name = "Beans poriyal", category = Category.FRY, proteinG = 4),
    Recipe(name = "Cabbage poriyal", category = Category.FRY, proteinG = 4),
    // Pulusu & rasam
    Recipe(name = "Bendakaya pulusu", category = Category.PULUSU, proteinG = 4),
    Recipe(name = "Majjiga pulusu", category = Category.PULUSU, proteinG = 7),
    Recipe(name = "Chamagadda pulusu", category = Category.PULUSU, proteinG = 4),
    Recipe(name = "Ulavacharu", category = Category.PULUSU, proteinG = 10, status = RecipeStatus.WANT_TO_TRY),
    Recipe(name = "Tomato rasam", category = Category.PULUSU, proteinG = 3),
    // Rice dishes
    Recipe(name = "Pulihora", category = Category.RICE, proteinG = 6),
    Recipe(name = "Tomato rice", category = Category.RICE, proteinG = 6),
    Recipe(name = "Lemon rice", category = Category.RICE, proteinG = 6),
    Recipe(name = "Bisi bele bath", category = Category.RICE, proteinG = 12, status = RecipeStatus.WANT_TO_TRY),
    // Egg mains
    Recipe(name = "Kodiguddu pulusu", category = Category.EGG, proteinG = 14, diet = Diet.EGG, status = RecipeStatus.FAVOURITE),
    Recipe(name = "Egg masala curry", category = Category.EGG, proteinG = 14, diet = Diet.EGG),
    Recipe(name = "Guddu vepudu (egg fry)", category = Category.EGG, proteinG = 13, diet = Diet.EGG),
    Recipe(name = "Tomato egg curry", category = Category.EGG, proteinG = 13, diet = Diet.EGG),
    Recipe(name = "Egg bhurji", category = Category.EGG, proteinG = 13, diet = Diet.EGG),
    Recipe(name = "Egg fried rice", category = Category.RICE, proteinG = 12, diet = Diet.EGG, status = RecipeStatus.WANT_TO_TRY),
    // Sides
    Recipe(name = "Omelette", category = Category.SIDE, proteinG = 12, role = Role.SIDE, diet = Diet.EGG),
    Recipe(name = "Boiled eggs (2)", category = Category.SIDE, proteinG = 12, role = Role.SIDE, diet = Diet.EGG),
    Recipe(name = "Curd", category = Category.SIDE, proteinG = 8, role = Role.SIDE),
    Recipe(name = "Raita", category = Category.SIDE, proteinG = 6, role = Role.SIDE),
    Recipe(name = "Sprouts salad", category = Category.SIDE, proteinG = 9, role = Role.SIDE),
    Recipe(name = "Paneer bhurji", category = Category.SIDE, proteinG = 14, role = Role.SIDE),
    Recipe(name = "Roasted chana", category = Category.SIDE, proteinG = 7, role = Role.SIDE),
    Recipe(name = "Buttermilk", category = Category.SIDE, proteinG = 4, role = Role.SIDE),
)
