package com.pavanmani.hearth.data

import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.MoneyCategory

// The same starter categories as backend/Hearth.Api/Money/MoneySeeder.cs. You can change them all in the app.

/** Marks the category where reconciling a loan files its interest. */
const val LOAN_INTEREST = "loan_interest"

private val spending = listOf(
    "Food" to listOf("Groceries", "Eating out", "Food delivery"),
    "Transport" to listOf("Fuel", "Cab/Auto", "Metro/Bus"),
    "Home" to listOf("Rent", "Maintenance", "Electricity", "Water", "Gas"),
    "Bills" to listOf("Phone", "Broadband", "OTT"),
    "Health" to emptyList(),
    "Shopping" to emptyList(),
    "Family" to emptyList(),
    "Travel" to emptyList(),
    "Education" to emptyList(),
    "Gifts" to emptyList(),
    "Fees" to listOf("Loan interest", "Card fees", "Bank charges"),
)

private val income = listOf("Salary", "Interest", "Dividends", "Refund", "Cashback", "Other income")

fun starterCategories(): List<MoneyCategory> {
    val spendingRows = spending.flatMapIndexed { index, (name, children) ->
        val parent = MoneyCategory(name = name, sortOrder = index + 1)
        listOf(parent) + children.mapIndexed { childIndex, child ->
            MoneyCategory(
                name = child,
                parentId = parent.id,
                sortOrder = childIndex + 1,
                key = if (child == "Loan interest") LOAN_INTEREST else null,
            )
        }
    }
    return spendingRows + income.mapIndexed { index, name ->
        MoneyCategory(name = name, kind = CategoryKind.INCOME, sortOrder = spending.size + index + 1)
    }
}
