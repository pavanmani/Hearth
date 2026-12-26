@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class, LocalTimeSerializer::class)

package com.pavanmani.hearth.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

// The data the whole app shares. Names and meanings match backend/Hearth.Api/Data/Entities.cs.
//
// data class      only holds values; Kotlin writes equals(), copy() and toString() for us
// Type?           the value may be missing (null)
// @Entity         Room stores this class as a database table, one column per property
// @Serializable   it can be written to, and read from, a backup file

/** What every table has. The last three fields are there so a later sync can tell what changed. */
interface Row {
    val id: String
    val createdAt: Instant
    val updatedAt: Instant
    /** Set instead of removing the row, so a later sync can pass the deletion on. */
    val deletedAt: Instant?
}

fun newId(): String = UUID.randomUUID().toString()

/** The time now, in whole milliseconds because that is what the database keeps. */
fun now(): Instant = Instant.now().truncatedTo(ChronoUnit.MILLIS)

@Serializable
enum class Diet { @SerialName("veg") VEG, @SerialName("egg") EGG }

@Serializable
enum class Role { @SerialName("main") MAIN, @SerialName("side") SIDE }

@Serializable
enum class Category {
    @SerialName("pappu") PAPPU,
    @SerialName("curry") CURRY,
    @SerialName("fry") FRY,
    @SerialName("pulusu") PULUSU,
    @SerialName("rice") RICE,
    @SerialName("egg") EGG,
    @SerialName("side") SIDE,
}

@Serializable
enum class RecipeStatus {
    @SerialName("favourite") FAVOURITE,
    @SerialName("regular") REGULAR,
    @SerialName("want_to_try") WANT_TO_TRY,
}

@Serializable
enum class ActivityKind { @SerialName("checkbox") CHECKBOX, @SerialName("timed") TIMED }

/** The user's settings. There is exactly one. */
@Serializable
@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey override val id: String = newId(),
    val proteinTargetG: Int = 25,
    val noRepeatDays: Int = 10,
    /** 0 = Sunday … 6 = Saturday */
    val eggWeekdays: Set<Int> = emptySet(),
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

@Serializable
@Entity(tableName = "recipes")
data class Recipe(
    @PrimaryKey override val id: String = newId(),
    val name: String,
    val role: Role = Role.MAIN,
    val diet: Diet = Diet.VEG,
    val category: Category = Category.CURRY,
    val proteinG: Int = 0,
    val status: RecipeStatus = RecipeStatus.REGULAR,
    val sourceUrl: String? = null,
    val notes: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** Whether one date is an egg day. Dates without a row use the default egg weekdays. */
@Serializable
@Entity(tableName = "day_settings", indices = [Index("date", unique = true)])
data class DaySetting(
    val date: LocalDate,
    val isEggDay: Boolean,
    @PrimaryKey override val id: String = newId(),
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** The lunch planned for one date. */
@Serializable
@Entity(tableName = "meal_plans", indices = [Index("date", "slot", unique = true)])
data class MealPlan(
    val date: LocalDate,
    val mainRecipeId: String?,
    val sideRecipeIds: List<String> = emptyList(),
    val slot: String = "lunch",
    @PrimaryKey override val id: String = newId(),
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** A habit. */
@Serializable
@Entity(tableName = "activities")
data class Activity(
    @PrimaryKey override val id: String = newId(),
    val name: String,
    val kind: ActivityKind = ActivityKind.CHECKBOX,
    val targetMinutes: Int? = null,
    /** 0 = Sunday … 6 = Saturday */
    val weekdays: Set<Int> = (0..6).toSet(),
    val color: String = "#1f4d3a",
    val active: Boolean = true,
    val sortOrder: Int = 0,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** What was done for one habit on one date. */
@Serializable
@Entity(tableName = "activity_logs", indices = [Index("activityId", "date", unique = true)])
data class ActivityLog(
    val activityId: String,
    val date: LocalDate,
    val done: Boolean = false,
    val minutes: Int = 0,
    @PrimaryKey override val id: String = newId(),
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

@Serializable
@Entity(tableName = "notes")
data class Note(
    @PrimaryKey override val id: String = newId(),
    val title: String,
    val body: String? = null,
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val done: Boolean = false,
    val pinned: Boolean = false,
    /** Keep a copy of this reminder in the phone's calendar. */
    @ColumnInfo(defaultValue = "0") val inCalendar: Boolean = false,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row
