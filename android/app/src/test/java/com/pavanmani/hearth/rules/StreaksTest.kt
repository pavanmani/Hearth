package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.Activity
import com.pavanmani.hearth.model.ActivityKind
import com.pavanmani.hearth.model.ActivityLog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreaksTest {
    private val gym = Activity("g", "Gym", ActivityKind.CHECKBOX, null, weekdays = (1..6).toSet(), createdAt = Instant.EPOCH)
    private val study = Activity("s", "Study", ActivityKind.TIMED, 60, weekdays = (0..6).toSet(), createdAt = Instant.EPOCH)

    // All in December 2026: the 12th is a Saturday, the 13th a Sunday.
    private fun dec(day: Int) = LocalDate.of(2026, 12, day)
    private fun log(day: Int, done: Boolean = false, minutes: Int = 0) = ActivityLog("", dec(day), done, minutes)
    private fun logs(vararg logs: ActivityLog) = logs.associateBy { it.date }

    @Test
    fun `skips rest days without breaking the streak`() {
        val logs = logs(log(11, done = true), log(12, done = true), log(14, done = true))
        assertEquals(3, gym.currentStreak(logs, today = dec(14)))
    }

    @Test
    fun `an unfinished today does not break the streak`() {
        val logs = logs(log(11, done = true), log(12, done = true))
        assertEquals(2, gym.currentStreak(logs, today = dec(14)))
        assertEquals(0, gym.currentStreak(logs, today = dec(15))) // Monday the 14th was missed
    }

    @Test
    fun `counts timed habits only when the target is met`() {
        assertFalse(study.isComplete(log(13, minutes = 45)))
        assertTrue(study.isComplete(log(13, minutes = 60)))
        assertEquals(1, study.currentStreak(logs(log(13, minutes = 60), log(12, minutes = 30)), today = dec(13)))
    }

    @Test
    fun `labels days`() {
        assertEquals(DayStatus.REST, gym.statusOn(dec(13), null, today = dec(14)))
        assertEquals(DayStatus.MISSED, gym.statusOn(dec(12), null, today = dec(14)))
        assertEquals(DayStatus.PARTIAL, study.statusOn(dec(12), log(12, minutes = 20), today = dec(14)))
        assertEquals(DayStatus.PENDING, study.statusOn(dec(14), null, today = dec(14)))
        assertEquals(DayStatus.PENDING, study.statusOn(dec(14), log(14, minutes = 20), today = dec(14)))
        assertEquals(DayStatus.DONE, gym.statusOn(dec(12), log(12, done = true), today = dec(14)))
    }

    @Test
    fun `days before the habit was created are rest, not missed`() {
        val createdAt = dec(12).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant()
        val newGym = gym.copy(createdAt = createdAt)
        assertEquals(DayStatus.REST, newGym.statusOn(dec(11), null, today = dec(12)))
        assertEquals(DayStatus.PENDING, newGym.statusOn(dec(12), null, today = dec(12)))
    }

    @Test
    fun `lists the last seven days, oldest first`() {
        assertEquals((8..14).map { dec(it) }, lastDays(dec(14)))
    }
}
