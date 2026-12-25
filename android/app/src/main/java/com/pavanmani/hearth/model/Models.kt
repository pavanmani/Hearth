package com.pavanmani.hearth.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

// Plain data the whole app shares. Names and meanings match backend/Hearth.Api/Data/Entities.cs.
// A "data class" only holds values; Kotlin writes equals(), copy() and toString() for us.
// A "?" after a type means the value may be missing (null).

enum class Diet { VEG, EGG }
enum class Role { MAIN, SIDE }
enum class Category { PAPPU, CURRY, FRY, PULUSU, RICE, EGG, SIDE }
enum class RecipeStatus { FAVOURITE, REGULAR, WANT_TO_TRY }

data class Recipe(
    val id: String,
    val name: String,
    val role: Role,
    val diet: Diet,
    val category: Category,
    val proteinG: Int,
    val status: RecipeStatus,
    val sourceUrl: String? = null,
    val notes: String? = null,
)

/** The lunch planned for one date. */
data class MealPlan(
    val date: LocalDate,
    val mainRecipeId: String?,
    val sideRecipeIds: List<String> = emptyList(),
)

enum class ActivityKind { CHECKBOX, TIMED }

/** A habit. */
data class Activity(
    val id: String,
    val name: String,
    val kind: ActivityKind,
    val targetMinutes: Int?,
    /** 0 = Sunday … 6 = Saturday */
    val weekdays: Set<Int>,
    val createdAt: Instant? = null,
)

/** What was done for one habit on one date. */
data class ActivityLog(
    val activityId: String,
    val date: LocalDate,
    val done: Boolean = false,
    val minutes: Int = 0,
)

data class Note(
    val id: String,
    val title: String,
    val body: String? = null,
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val done: Boolean = false,
    val pinned: Boolean = false,
    val createdAt: Instant,
)
