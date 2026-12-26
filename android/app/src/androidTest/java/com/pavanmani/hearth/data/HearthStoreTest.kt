package com.pavanmani.hearth.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pavanmani.hearth.model.MealPlan
import com.pavanmani.hearth.model.Note
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on an emulator or phone, against a real database file that is separate from the app's own. */
@RunWith(AndroidJUnit4::class)
class HearthStoreTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fileName = "store-test.db"
    private val today = LocalDate.of(2026, 12, 25)
    private lateinit var database: HearthDatabase
    private lateinit var store: HearthStore

    private fun open() {
        database = HearthDatabase.open(context, fileName)
        store = HearthStore(database)
    }

    @Before
    fun start() {
        context.deleteDatabase(fileName)
        open()
    }

    @After
    fun finish() {
        database.close()
        context.deleteDatabase(fileName)
    }

    @Test
    fun starterDataIsLoadedOnlyOnce() = runTest {
        store.setUpIfNew()
        store.delete(store.recipes.first().first())
        store.setUpIfNew()
        assertEquals(42, store.recipes.first().size)
        assertEquals(listOf("Gym", "Study"), store.activities.first().map { it.name })
    }

    @Test
    fun dataSurvivesClosingAndReopening() = runTest {
        store.setUpIfNew()
        val note = Note(title = "Dentist", dueDate = today, dueTime = LocalTime.of(9, 45))
        store.save(note)
        store.updateProfile { it.copy(proteinTargetG = 30, eggWeekdays = setOf(0, 3)) }
        database.close()
        open()
        assertEquals(note, store.notes.first().single().copy(updatedAt = note.updatedAt))
        assertEquals(30, store.profile.first().proteinTargetG)
        assertEquals(setOf(0, 3), store.profile.first().eggWeekdays)
    }

    @Test
    fun oneRowPerDay() = runTest {
        store.setEggDay(today, true)
        store.setEggDay(today, false)
        assertEquals(listOf(false), store.daySettings.first().map { it.isEggDay })

        repeat(2) { store.updateLog("study", today) { it.copy(minutes = it.minutes + 15) } }
        assertEquals(listOf(30), store.activityLogs.first().map { it.minutes })
    }

    @Test
    fun deletingADishTakesItOutOfLunchesAndKeepsAMark() = runTest {
        store.setUpIfNew()
        val (dish, other) = store.recipes.first()
        store.setLunch(today, dish.id, listOf(other.id))
        store.setLunch(today.plusDays(1), other.id, listOf(dish.id))
        store.delete(dish)
        val plans: List<MealPlan> = store.mealPlans.first()
        assertEquals(listOf(null, other.id), plans.map { it.mainRecipeId })
        assertEquals(listOf(listOf(other.id), emptyList()), plans.map { it.sideRecipeIds })
        assertTrue(store.recipes.first().none { it.id == dish.id })
        assertNotNull(database.dao().allRecipes().single { it.id == dish.id }.deletedAt)
    }

    @Test
    fun deletingAHabitDeletesItsHistory() = runTest {
        store.setUpIfNew()
        val (gym, study) = store.activities.first()
        store.updateLog(gym.id, today) { it.copy(done = true) }
        store.updateLog(study.id, today) { it.copy(minutes = 60) }
        store.delete(gym)
        assertEquals(listOf(study.id), store.activityLogs.first().map { it.activityId })
    }

    @Test
    fun aBackupRestoresEverythingAndReplacesWhatWasThere() = runTest {
        store.setUpIfNew()
        val dish = store.recipes.first().first()
        store.setLunch(today, dish.id, emptyList())
        store.setEggDay(today, true)
        store.updateLog(store.activities.first().first().id, today) { it.copy(done = true) }
        store.save(Note(title = "Keep me"))
        store.delete(Note(title = "Deleted"))
        val backup = store.exportBackup()

        // A fresh install, with something in it that the backup should replace.
        finish()
        open()
        store.setUpIfNew()
        store.save(Note(title = "Replace me"))
        store.restoreBackup(backup)

        fun contents(text: String) = decodeBackup(text).copy(exportedAt = Instant.EPOCH) // ignore when it was made
        assertEquals(contents(backup), contents(store.exportBackup()))
        assertEquals(listOf("Keep me"), store.notes.first().map { it.title })
    }

    @Test
    fun aBadBackupChangesNothing() = runTest {
        store.setUpIfNew()
        store.setEggDay(today, true)
        val good = decodeBackup(store.exportBackup())
        // Two settings for one day break a database rule partway through the restore.
        val twice = good.copy(daySettings = good.daySettings + good.daySettings.map { it.copy(id = "other") }, recipes = emptyList())
        for (bad in listOf("not a backup", encodeBackup(twice))) {
            val result = runCatching { store.restoreBackup(bad) }
            assertTrue(result.exceptionOrNull() is BackupException)
            assertEquals(43, store.recipes.first().size)
            assertEquals(1, store.daySettings.first().size)
        }
    }
}
