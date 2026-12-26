package com.pavanmani.hearth.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.ActivityLog
import com.pavanmani.hearth.model.DaySetting
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.GoalAllocation
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.HoldingValue
import com.pavanmani.hearth.model.MealPlan
import com.pavanmani.hearth.model.MoneyCategory
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.Profile
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.Recurring
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

/**
 * The database file on the phone. Room writes the code that talks to SQLite.
 *
 * When a table changes, raise the version and add a migration, or existing data can't be opened.
 */
@Database(
    entities = [
        Profile::class, Recipe::class, DaySetting::class, MealPlan::class,
        Activity::class, ActivityLog::class, Note::class,
        Account::class, MoneyCategory::class, Holding::class, HoldingValue::class, Recurring::class, Entry::class,
        Goal::class, GoalAllocation::class,
    ],
    version = 3,
    // Room compares the files in app/schemas and works out the change itself. Version 2 added Money,
    // and version 3 added goals, subscriptions and reminders in the calendar.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
@ColumnTypeConverters(Converters::class)
abstract class HearthDatabase : RoomDatabase() {
    abstract fun dao(): HearthDao
    abstract fun moneyDao(): MoneyDao

    companion object {
        /** The file name deliberately avoids the app's name, so a rename keeps the data. */
        fun open(context: Context, fileName: String = "planner.db"): HearthDatabase =
            Room.databaseBuilder<HearthDatabase>(context, fileName)
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}

/**
 * The questions we ask the database. We write the SQL and Room checks it while compiling.
 *
 * A Flow is a live result: it sends a new list each time the table changes, so screens stay current.
 * A suspend function may take a moment, and waits without freezing the screen.
 */
@Dao
interface HearthDao {
    @Query("SELECT * FROM profiles WHERE deletedAt IS NULL LIMIT 1") fun watchProfile(): Flow<Profile?>
    @Query("SELECT * FROM recipes WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE") fun watchRecipes(): Flow<List<Recipe>>
    @Query("SELECT * FROM day_settings WHERE deletedAt IS NULL ORDER BY date") fun watchDaySettings(): Flow<List<DaySetting>>
    @Query("SELECT * FROM meal_plans WHERE deletedAt IS NULL ORDER BY date") fun watchMealPlans(): Flow<List<MealPlan>>
    @Query("SELECT * FROM activities WHERE deletedAt IS NULL ORDER BY sortOrder, createdAt") fun watchActivities(): Flow<List<Activity>>
    @Query("SELECT * FROM activity_logs WHERE deletedAt IS NULL ORDER BY date") fun watchActivityLogs(): Flow<List<ActivityLog>>
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY createdAt") fun watchNotes(): Flow<List<Note>>

    // Everything, including rows marked as deleted. Used for backups and for changes across tables.
    @Query("SELECT * FROM profiles") suspend fun allProfiles(): List<Profile>
    @Query("SELECT * FROM recipes") suspend fun allRecipes(): List<Recipe>
    @Query("SELECT * FROM day_settings") suspend fun allDaySettings(): List<DaySetting>
    @Query("SELECT * FROM meal_plans") suspend fun allMealPlans(): List<MealPlan>
    @Query("SELECT * FROM activities") suspend fun allActivities(): List<Activity>
    @Query("SELECT * FROM activity_logs") suspend fun allActivityLogs(): List<ActivityLog>
    @Query("SELECT * FROM notes") suspend fun allNotes(): List<Note>

    @Query("SELECT * FROM day_settings WHERE date = :date") suspend fun daySetting(date: LocalDate): DaySetting?
    @Query("SELECT * FROM meal_plans WHERE date = :date AND slot = 'lunch'") suspend fun lunch(date: LocalDate): MealPlan?
    @Query("SELECT * FROM activity_logs WHERE activityId = :activityId AND date = :date")
    suspend fun activityLog(activityId: String, date: LocalDate): ActivityLog?

    // Upsert = update the row with this id, or insert it if there is none.
    @Upsert suspend fun saveProfiles(rows: List<Profile>)
    @Upsert suspend fun saveRecipes(rows: List<Recipe>)
    @Upsert suspend fun saveDaySettings(rows: List<DaySetting>)
    @Upsert suspend fun saveMealPlans(rows: List<MealPlan>)
    @Upsert suspend fun saveActivities(rows: List<Activity>)
    @Upsert suspend fun saveActivityLogs(rows: List<ActivityLog>)
    @Upsert suspend fun saveNotes(rows: List<Note>)

    // Really empties the tables. Only restoring a backup does this.
    @Query("DELETE FROM profiles") suspend fun clearProfiles()
    @Query("DELETE FROM recipes") suspend fun clearRecipes()
    @Query("DELETE FROM day_settings") suspend fun clearDaySettings()
    @Query("DELETE FROM meal_plans") suspend fun clearMealPlans()
    @Query("DELETE FROM activities") suspend fun clearActivities()
    @Query("DELETE FROM activity_logs") suspend fun clearActivityLogs()
    @Query("DELETE FROM notes") suspend fun clearNotes()
}

/** SQLite only knows numbers and text, so these turn our other types into those and back. */
class Converters {
    @ColumnTypeConverter fun instantToLong(value: Instant?): Long? = value?.toEpochMilli()
    @ColumnTypeConverter fun longToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @ColumnTypeConverter fun dateToText(value: LocalDate?): String? = value?.toString()
    @ColumnTypeConverter fun textToDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @ColumnTypeConverter fun timeToText(value: LocalTime?): String? = value?.toString()
    @ColumnTypeConverter fun textToTime(value: String?): LocalTime? = value?.let(LocalTime::parse)

    @ColumnTypeConverter fun idsToText(value: List<String>): String = value.joinToString(",")
    @ColumnTypeConverter fun textToIds(value: String): List<String> = value.split(",").filter { it.isNotEmpty() }

    @ColumnTypeConverter fun weekdaysToText(value: Set<Int>): String = value.sorted().joinToString(",")
    @ColumnTypeConverter fun textToWeekdays(value: String): Set<Int> =
        value.split(",").filter { it.isNotEmpty() }.map { it.toInt() }.toSet()
}
