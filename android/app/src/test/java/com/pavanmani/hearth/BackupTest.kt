package com.pavanmani.hearth

import com.pavanmani.hearth.data.Backup
import com.pavanmani.hearth.data.BackupException
import com.pavanmani.hearth.data.MoneyBackup
import com.pavanmani.hearth.data.decodeBackup
import com.pavanmani.hearth.data.encodeBackup
import com.pavanmani.hearth.data.starterActivities
import com.pavanmani.hearth.data.starterCategories
import com.pavanmani.hearth.data.starterRecipes
import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.Profile
import com.pavanmani.hearth.model.now
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val christmas = LocalDate.of(2026, 12, 25)
    private val bank = Account(name = "Bank", openingDate = christmas)
    private val money = MoneyBackup(
        accounts = listOf(bank),
        categories = starterCategories(),
        holdings = emptyList(),
        holdingValues = emptyList(),
        recurring = emptyList(),
        entries = listOf(Entry(date = christmas, amountPaise = 250_50, accountId = bank.id, tags = listOf("office", "lunch"))),
    )
    private val backup = Backup(
        exportedAt = now(),
        profiles = listOf(Profile()),
        recipes = starterRecipes(),
        daySettings = emptyList(),
        mealPlans = emptyList(),
        activities = starterActivities(),
        activityLogs = emptyList(),
        notes = listOf(Note(title = "Call, \"Amma\" 🌿", dueDate = LocalDate.of(2026, 12, 25), dueTime = LocalTime.of(18, 30))),
        money = money,
    )

    private fun assertRejected(text: String) {
        assertThrows(BackupException::class.java) { decodeBackup(text) }
    }

    @Test
    fun `reads back exactly what it wrote`() = assertEquals(backup, decodeBackup(encodeBackup(backup)))

    @Test
    fun `spells names and values the way the server does`() {
        val text = encodeBackup(backup)
        for (part in listOf("\"protein_g\": 12", "\"want_to_try\"", "\"due_time\": \"18:30\"", "\"amount_paise\": 25050")) {
            assertTrue(part, part in text)
        }
    }

    @Test
    fun `rejects files that are not complete backups`() {
        val text = encodeBackup(backup)
        assertRejected("")
        assertRejected("hello")
        assertRejected("[]")
        assertRejected("{}")
        assertRejected(text.dropLast(50))
        assertRejected(text.replace("2026-12-25\"", "2026-13-45\""))
        assertRejected(text.replace("\"format_version\": 3", "\"format_version\": 4"))
        assertRejected(encodeBackup(backup.copy(profiles = emptyList())))
        assertRejected(encodeBackup(backup.copy(notes = backup.notes + backup.notes)))
        assertRejected(encodeBackup(backup.copy(money = null))) // always there since version 2
        assertRejected(text.replace("\"goals\"", "\"gaols\"")) // always there since version 3
        assertRejected(encodeBackup(backup.copy(money = money.copy(accounts = emptyList())))) // an entry without its account
    }

    @Test
    fun `still reads backups from before Money`() {
        val old = backup.copy(formatVersion = 1, money = null)
        assertEquals(old, decodeBackup(encodeBackup(old)))
        val withoutTheLine = encodeBackup(old).replace(Regex(""",\s*"money": null"""), "")
        assertEquals(old, decodeBackup(withoutTheLine))
    }

    @Test
    fun `starter dishes match the web app and never include bitter gourd`() {
        val recipes = starterRecipes()
        assertEquals(43, recipes.size)
        assertEquals(8, recipes.count { it.diet == Diet.EGG })
        assertTrue(recipes.none { Regex("kakara|karela|bitter", RegexOption.IGNORE_CASE).containsMatchIn(it.name) })
    }
}
