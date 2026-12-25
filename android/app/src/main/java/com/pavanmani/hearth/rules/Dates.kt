package com.pavanmani.hearth.rules

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

// Extension functions: they add a function to an existing type, so we can write date.weekday().

/** 0 = Sunday … 6 = Saturday, the numbering Hearth stores. Java counts Monday = 1 … Sunday = 7. */
fun LocalDate.weekday(): Int = dayOfWeek.value % 7

/** The seven days, Monday first, of the week this date is in. */
fun LocalDate.weekDates(): List<LocalDate> {
    val monday = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return List(7) { monday.plusDays(it.toLong()) }
}
