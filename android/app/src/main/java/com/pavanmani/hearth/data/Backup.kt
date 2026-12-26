@file:UseSerializers(InstantSerializer::class)

package com.pavanmani.hearth.data

import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.ActivityLog
import com.pavanmani.hearth.model.DaySetting
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.GoalAllocation
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.HoldingValue
import com.pavanmani.hearth.model.InstantSerializer
import com.pavanmani.hearth.model.MealPlan
import com.pavanmani.hearth.model.MoneyCategory
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.Profile
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.Recurring
import com.pavanmani.hearth.model.Row
import java.time.DateTimeException
import java.time.Instant
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Raise this when the backup's contents change, and teach [decodeBackup] to read the older version. */
const val BACKUP_VERSION = 3

/** The contents of a backup file. Rows marked as deleted are included. */
@Serializable
data class Backup(
    val formatVersion: Int = BACKUP_VERSION,
    val exportedAt: Instant,
    val profiles: List<Profile>,
    val recipes: List<Recipe>,
    val daySettings: List<DaySetting>,
    val mealPlans: List<MealPlan>,
    val activities: List<Activity>,
    val activityLogs: List<ActivityLog>,
    val notes: List<Note>,
    /** Missing only in version 1 files, which are from before Money existed. */
    val money: MoneyBackup? = null,
) {
    fun tables(): List<List<Row>> =
        listOf(profiles, recipes, daySettings, mealPlans, activities, activityLogs, notes) + money?.tables().orEmpty()
}

@Serializable
data class MoneyBackup(
    val accounts: List<Account>,
    val categories: List<MoneyCategory>,
    val holdings: List<Holding>,
    val holdingValues: List<HoldingValue>,
    val recurring: List<Recurring>,
    val entries: List<Entry>,
    /** Missing in version 2 files, which are from before goals existed. */
    val goals: List<Goal> = emptyList(),
    val goalAllocations: List<GoalAllocation> = emptyList(),
) {
    fun tables(): List<List<Row>> = listOf(accounts, categories, holdings, holdingValues, recurring, entries, goals, goalAllocations)

    /** False if something points at a row that isn't in the file, such as an entry whose account is missing. */
    fun isWhole(): Boolean {
        val ids = tables().flatten().map { it.id }.toSet()
        val references = categories.map { it.parentId } +
            holdingValues.map { it.holdingId } +
            recurring.flatMap { listOf(it.accountId, it.toAccountId, it.holdingId, it.categoryId) } +
            entries.flatMap { listOf(it.accountId, it.toAccountId, it.holdingId, it.categoryId, it.recurringId) } +
            goals.map { it.entryId } +
            goalAllocations.map { it.goalId }
        return ids.containsAll(references.filterNotNull())
    }
}

/** The message is written for the person using the app. */
class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

@OptIn(ExperimentalSerializationApi::class)
private val json = Json {
    prettyPrint = true
    encodeDefaults = true
    // proteinG is written as "protein_g", the way the server's API spells it.
    namingStrategy = JsonNamingStrategy.SnakeCase
}

fun encodeBackup(backup: Backup): String = json.encodeToString(backup)

fun decodeBackup(text: String): Backup {
    val backup = try {
        val file = json.parseToJsonElement(text).jsonObject
        val version = file.getValue("format_version").jsonPrimitive.int
        if (version > BACKUP_VERSION) {
            throw BackupException("This backup was made by a newer version of the app. Update the app, then try again.")
        }
        json.decodeFromJsonElement(Backup.serializer(), file).also {
            if (version >= 2 && it.money == null) throw notABackup()
            // Missing goals would otherwise be read as "no goals".
            val money = file["money"] as? JsonObject
            if (version >= 3 && money?.keys?.containsAll(listOf("goals", "goal_allocations")) != true) throw notABackup()
        }
    } catch (e: IllegalArgumentException) { // not JSON, or a value of the wrong type
        throw notABackup(e)
    } catch (e: NoSuchElementException) { // no version number
        throw notABackup(e)
    } catch (e: DateTimeException) { // a date or time that doesn't exist
        throw notABackup(e)
    }

    val hasDuplicates = backup.tables().any { rows -> rows.distinctBy { it.id }.size != rows.size }
    if (backup.profiles.size != 1 || hasDuplicates || backup.money?.isWhole() == false) throw notABackup()
    return backup
}

fun notABackup(cause: Throwable? = null) =
    BackupException("This file isn't a complete backup, so nothing was changed.", cause)
