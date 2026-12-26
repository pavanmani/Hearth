package com.pavanmani.hearth.rules

import kotlin.math.abs
import kotlin.math.roundToLong

// Ported from frontend/src/features/money/format.ts. Keep the two in step.

/** ₹1,23,456 when whole, or ₹1,234.50. */
fun formatRupees(paise: Long): String {
    val rupees = (abs(paise) / 100).toString()
    // Indian grouping: the last three digits, then pairs.
    val pairs = rupees.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    val grouped = if (pairs.isEmpty()) rupees else "$pairs,${rupees.takeLast(3)}"
    val rest = abs(paise) % 100
    val decimals = if (rest == 0L) "" else "." + rest.toString().padStart(2, '0')
    return (if (paise < 0) "−₹" else "₹") + grouped + decimals
}

/** For tight spaces: ₹1.2L, ₹45.6K, ₹820. */
fun formatRupeesShort(paise: Long): String {
    val rupees = abs(paise) / 100.0
    val text = when {
        rupees >= 1_00_00_000 -> short(rupees / 1_00_00_000) + "Cr"
        rupees >= 1_00_000 -> short(rupees / 1_00_000) + "L"
        rupees >= 1_000 -> short(rupees / 1_000) + "K"
        else -> rupees.roundToLong().toString()
    }
    return (if (paise < 0) "−₹" else "₹") + text
}

private fun short(number: Double): String {
    if (number >= 100) return number.roundToLong().toString()
    val tenths = (number * 10).roundToLong()
    return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}

private val AMOUNT = Regex("""(\d*)(?:\.(\d{0,2}))?""")

/** What was typed in an amount box ("1,234.50", "₹ 500", ".5") as paise, or null if it isn't an amount. */
fun parseRupees(input: String): Long? {
    val match = AMOUNT.matchEntire(input.replace(Regex("""[₹,\s]"""), "")) ?: return null
    val (rupees, paise) = match.destructured
    if (rupees.isEmpty() && paise.isEmpty()) return null
    if (rupees.length > 13) return null // far beyond any real amount, and safe to add up
    return (rupees.ifEmpty { "0" }).toLong() * 100 + paise.padEnd(2, '0').toLong()
}

/** The text an amount box starts with: "1234.50", or "1234" when whole. */
fun paiseToInput(paise: Long?): String {
    if (paise == null) return ""
    val rest = abs(paise) % 100
    return "${abs(paise) / 100}" + if (rest == 0L) "" else "." + rest.toString().padStart(2, '0')
}
