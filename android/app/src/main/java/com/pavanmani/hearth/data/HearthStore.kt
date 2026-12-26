package com.pavanmani.hearth.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.ActivityLog
import com.pavanmani.hearth.model.DaySetting
import com.pavanmani.hearth.model.MealPlan
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.Profile
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.now
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The one place screens read and change data; they never touch the database themselves.
 * That keeps the sync fields correct everywhere, and lets sync be added here later.
 *
 * A write transaction makes several changes count as one: either all of them are saved or none.
 */
class HearthStore(private val database: HearthDatabase) {
    private val dao = database.dao()

    val money = MoneyStore(database)

    val profile: Flow<Profile> = dao.watchProfile().map { it ?: Profile() }
    val recipes: Flow<List<Recipe>> = dao.watchRecipes()
    val daySettings: Flow<List<DaySetting>> = dao.watchDaySettings()
    val mealPlans: Flow<List<MealPlan>> = dao.watchMealPlans()
    val activities: Flow<List<Activity>> = dao.watchActivities()
    val activityLogs: Flow<List<ActivityLog>> = dao.watchActivityLogs()
    val notes: Flow<List<Note>> = dao.watchNotes()

    /** First run only: creates the settings and loads the starter dishes and habits. */
    suspend fun setUpIfNew() = database.withWriteTransaction {
        if (dao.allProfiles().isEmpty()) {
            dao.saveRecipes(starterRecipes())
            dao.saveActivities(starterActivities())
            dao.saveProfiles(listOf(Profile()))
        }
        money.setUpIfNew()
    }

    // Each of these adds the item, or replaces the one with the same id.
    suspend fun save(recipe: Recipe) = dao.saveRecipes(listOf(recipe.copy(updatedAt = now())))
    suspend fun save(activity: Activity) = dao.saveActivities(listOf(activity.copy(updatedAt = now())))
    suspend fun save(note: Note) = dao.saveNotes(listOf(note.copy(updatedAt = now())))

    suspend fun updateProfile(change: (Profile) -> Profile) = database.withWriteTransaction {
        val current = dao.allProfiles().firstOrNull() ?: Profile()
        dao.saveProfiles(listOf(change(current).copy(updatedAt = now())))
    }

    suspend fun setEggDay(date: LocalDate, isEggDay: Boolean) = database.withWriteTransaction {
        val current = dao.daySetting(date) ?: DaySetting(date, isEggDay)
        dao.saveDaySettings(listOf(current.copy(isEggDay = isEggDay, updatedAt = now(), deletedAt = null)))
    }

    suspend fun setLunch(date: LocalDate, mainRecipeId: String?, sideRecipeIds: List<String>) =
        database.withWriteTransaction {
            val current = dao.lunch(date) ?: MealPlan(date, mainRecipeId)
            dao.saveMealPlans(
                listOf(
                    current.copy(
                        mainRecipeId = mainRecipeId,
                        sideRecipeIds = sideRecipeIds,
                        updatedAt = now(),
                        deletedAt = null,
                    ),
                ),
            )
        }

    /** Changes one habit's log for one day, for example `{ it.copy(minutes = it.minutes + 15) }`. */
    suspend fun updateLog(activityId: String, date: LocalDate, change: (ActivityLog) -> ActivityLog) =
        database.withWriteTransaction {
            val current = dao.activityLog(activityId, date) ?: ActivityLog(activityId, date)
            dao.saveActivityLogs(listOf(change(current).copy(updatedAt = now(), deletedAt = null)))
        }

    /** Ticks off a note from its notification, where only the id is known. */
    suspend fun finishNote(id: String) = database.withWriteTransaction {
        val note = dao.allNotes().find { it.id == id && it.deletedAt == null }
        if (note != null) dao.saveNotes(listOf(note.copy(done = true, updatedAt = now())))
    }

    suspend fun delete(note: Note) {
        val time = now()
        dao.saveNotes(listOf(note.copy(updatedAt = time, deletedAt = time)))
    }

    /** Also takes the dish out of every lunch that uses it. */
    suspend fun delete(recipe: Recipe) = database.withWriteTransaction {
        val time = now()
        dao.saveRecipes(listOf(recipe.copy(updatedAt = time, deletedAt = time)))
        dao.saveMealPlans(
            dao.allMealPlans()
                .filter { it.mainRecipeId == recipe.id || recipe.id in it.sideRecipeIds }
                .map { plan ->
                    plan.copy(
                        mainRecipeId = plan.mainRecipeId.takeIf { it != recipe.id },
                        sideRecipeIds = plan.sideRecipeIds - recipe.id,
                        updatedAt = time,
                    )
                },
        )
    }

    /** Also deletes the habit's history. */
    suspend fun delete(activity: Activity) = database.withWriteTransaction {
        val time = now()
        dao.saveActivities(listOf(activity.copy(updatedAt = time, deletedAt = time)))
        dao.saveActivityLogs(
            dao.allActivityLogs()
                .filter { it.activityId == activity.id && it.deletedAt == null }
                .map { it.copy(updatedAt = time, deletedAt = time) },
        )
    }

    /** Everything in the app, as the text of a backup file. */
    suspend fun exportBackup(): String = encodeBackup(database.withReadTransaction { readEverything() })

    private suspend fun readEverything() = Backup(
        exportedAt = now(),
        profiles = dao.allProfiles(),
        recipes = dao.allRecipes(),
        daySettings = dao.allDaySettings(),
        mealPlans = dao.allMealPlans(),
        activities = dao.allActivities(),
        activityLogs = dao.allActivityLogs(),
        notes = dao.allNotes(),
        money = money.readEverything(),
    )

    /**
     * Replaces everything in the app with a backup.
     * The file is checked first, and if anything fails the current data stays as it was.
     * A backup from before Money existed leaves Money alone, because it can't say what was there.
     */
    suspend fun restoreBackup(text: String) {
        val backup = decodeBackup(text)
        database.withWriteTransaction {
            dao.clearProfiles()
            dao.clearRecipes()
            dao.clearDaySettings()
            dao.clearMealPlans()
            dao.clearActivities()
            dao.clearActivityLogs()
            dao.clearNotes()
            dao.saveProfiles(backup.profiles)
            dao.saveRecipes(backup.recipes)
            dao.saveDaySettings(backup.daySettings)
            dao.saveMealPlans(backup.mealPlans)
            dao.saveActivities(backup.activities)
            dao.saveActivityLogs(backup.activityLogs)
            dao.saveNotes(backup.notes)
            if (backup.money != null) money.replaceEverything(backup.money)

            // Upsert skips a row that breaks a rule, such as two plans for one day, without an error.
            // So compare the result with the file; throwing here undoes the whole restore.
            fun Backup.contents() = tables().map { it.toSet() }
            val saved = readEverything().let { if (backup.money == null) it.copy(money = null) else it }
            if (saved.contents() != backup.contents()) throw notABackup()
        }
    }
}
