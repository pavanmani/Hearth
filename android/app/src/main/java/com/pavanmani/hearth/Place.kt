package com.pavanmani.hearth

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Somewhere in the app that a notification or the widget can open. */
sealed interface Place {
    data object Today : Place
    data object Money : Place
    data object NewSpend : Place
    data object Bills : Place
    data class Reminder(val id: String) : Place
}

/** The address goes in the intent's data, such as "hearth:reminder/123". */
fun Place.intent(context: Context): Intent {
    val path = when (this) {
        Place.Today -> "today"
        Place.Money -> "money"
        Place.NewSpend -> "new-spend"
        Place.Bills -> "bills"
        is Place.Reminder -> "reminder/$id"
    }
    return Intent(context, MainActivity::class.java).setData("hearth:$path".toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}

fun placeIn(intent: Intent): Place? {
    val address = intent.data?.takeIf { it.scheme == "hearth" }?.schemeSpecificPart ?: return null
    val id = address.substringAfter("/", "")
    return when (address.substringBefore("/")) {
        "today" -> Place.Today
        "money" -> Place.Money
        "new-spend" -> Place.NewSpend
        "bills" -> Place.Bills
        "reminder" -> Place.Reminder(id)
        else -> null
    }
}
