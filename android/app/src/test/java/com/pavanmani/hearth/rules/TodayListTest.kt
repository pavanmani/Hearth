package com.pavanmani.hearth.rules

import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.model.Note
import com.pavanmani.hearth.model.Recurring
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayListTest {
    private val today = LocalDate.parse("2026-12-26")

    private fun bill(name: String, due: String, paise: Long? = 100_00, type: EntryType = EntryType.EXPENSE) =
        Recurring(name = name, type = type, amountPaise = paise, accountId = "bank", firstDue = LocalDate.parse(due), everyMonths = null, remindDays = 3)

    private fun dates(vararg items: Recurring) =
        occurrences(items.toList(), emptyList(), today.plusDays(40), today) { it.firstDue }

    private fun note(title: String, due: String?, time: String? = null) =
        Note(title = title, dueDate = due?.let(LocalDate::parse), dueTime = time?.let(LocalTime::parse))

    private fun names(items: List<TodayItem>) = items.map {
        when (it) {
            is TodayItem.Bill -> it.bill.item.name
            is TodayItem.Reminder -> it.note.title
        }
    }

    @Test
    fun `late things come first, then today's in order of time`() {
        val list = todayList(
            dates(bill("Rent", "2026-12-26"), bill("Electricity", "2026-12-22")),
            listOf(note("Call", "2026-12-26", "18:30"), note("Any time today", "2026-12-26"), note("Book", "2026-12-24"), note("Wi-Fi", null)),
            today,
        )
        assertEquals(listOf("Electricity", "Book", "Rent", "Call", "Any time today"), names(list.needsYou))
        assertEquals(2, list.lateCount)
        assertEquals(emptyList<TodayItem>(), list.comingUp)
    }

    @Test
    fun `later things are coming up, not needing you`() {
        val list = todayList(
            dates(bill("Netflix", "2026-12-28"), bill("Too far away", "2027-01-11")),
            listOf(note("Insurance", "2026-12-28", "09:00"), note("Next year", "2027-01-20"), note("Done", "2026-12-26").copy(done = true)),
            today,
        )
        assertEquals(emptyList<TodayItem>(), list.needsYou)
        assertEquals(listOf("Netflix", "Insurance"), names(list.comingUp))
    }

    @Test
    fun `still to pay counts late bills from last month, but not income or next month`() {
        val all = dates(
            bill("Old", "2026-11-30", 50_00), bill("Rent", "2026-12-31", 200_00), bill("Card", "2026-12-28", null),
            bill("Salary", "2026-12-31", 900_00, EntryType.INCOME), bill("January", "2027-01-05", 70_00),
        )
        assertEquals(StillToPay(250_00, count = 3, varying = 1), stillToPay(all, today))
    }
}
