package com.pavanmani.hearth.rules

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupReminderTest {
    private val start = LocalDate.of(2026, 12, 25)

    private fun due(daysLater: Long, exportedAfter: Long? = null) =
        isBackupDue(exportedAfter?.let(start::plusDays), start, start.plusDays(daysLater))

    @Test
    fun `asks for a first backup after a week`() {
        assertEquals(false, due(6))
        assertEquals(true, due(7))
    }

    @Test
    fun `asks again when the last backup is over 30 days old`() {
        assertEquals(false, due(32, exportedAfter = 2))
        assertEquals(true, due(33, exportedAfter = 2))
    }
}
