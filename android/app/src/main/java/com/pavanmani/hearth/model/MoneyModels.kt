@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class)

package com.pavanmani.hearth.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

// Money's tables. Names and meanings match backend/Hearth.Api/Data/Entities.cs.
//
// Amounts are whole paise in a Long, never a decimal number: 0.1 + 0.2 isn't exactly 0.3 in
// floating point, and money has to add up exactly.

@Serializable
enum class AccountKind {
    @SerialName("bank") BANK,
    @SerialName("cash") CASH,
    @SerialName("wallet") WALLET,
    @SerialName("card") CARD,
    @SerialName("loan") LOAN;

    /** Cards and loans hold what you owe, so their balances are negative. */
    val isDebt get() = this == CARD || this == LOAN
}

@Serializable
enum class CategoryKind { @SerialName("expense") EXPENSE, @SerialName("income") INCOME }

@Serializable
enum class HoldingKind {
    @SerialName("mutual_fund") MUTUAL_FUND,
    @SerialName("stock") STOCK,
    @SerialName("fd") FD,
    @SerialName("rd") RD,
    @SerialName("ppf") PPF,
    @SerialName("epf") EPF,
    @SerialName("nps") NPS,
    @SerialName("gold") GOLD,
    @SerialName("bond") BOND,
    @SerialName("other") OTHER,
}

@Serializable
enum class EntryType {
    @SerialName("expense") EXPENSE,
    @SerialName("income") INCOME,
    /** Between two of your own accounts, such as paying a card bill. */
    @SerialName("transfer") TRANSFER,
    @SerialName("invest") INVEST,
    @SerialName("redeem") REDEEM,
    /** Made by reconciling. The only type whose amount can be negative. */
    @SerialName("adjustment") ADJUSTMENT,
}

@Serializable
enum class EntryStatus {
    @SerialName("confirmed") CONFIRMED,
    /** Entered by the app on an autopay date. It counts, but you haven't checked it yet. */
    @SerialName("unconfirmed") UNCONFIRMED,
    /** Marks a due date that didn't happen. It isn't money. */
    @SerialName("skipped") SKIPPED,
}

@Serializable
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey override val id: String = newId(),
    val name: String,
    val kind: AccountKind = AccountKind.BANK,
    val institution: String? = null,
    /** The last 4 digits only, never a full number. */
    val last4: String? = null,
    /** Negative for a card or loan: what you owed on the opening date. */
    val openingBalancePaise: Long = 0,
    val openingDate: LocalDate,
    val creditLimitPaise: Long? = null,
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val notes: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** A spending or income category. (`Category` is taken: it's the kind of dish.) */
@Serializable
@Entity(tableName = "categories")
data class MoneyCategory(
    @PrimaryKey override val id: String = newId(),
    val name: String,
    val kind: CategoryKind = CategoryKind.EXPENSE,
    /** Set on a subcategory. They go one level deep. */
    val parentId: String? = null,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    /** A fixed name for a category the app itself uses, whatever you rename it to. */
    val key: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** An investment. What it's worth is typed in by hand, as [HoldingValue]s. */
@Serializable
@Entity(tableName = "holdings")
data class Holding(
    @PrimaryKey override val id: String = newId(),
    val name: String,
    val kind: HoldingKind = HoldingKind.MUTUAL_FUND,
    val institution: String? = null,
    val openingInvestedPaise: Long = 0,
    val maturityDate: LocalDate? = null,
    val archived: Boolean = false,
    val notes: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** What a holding was worth on one day. */
@Serializable
@Entity(tableName = "holding_values", indices = [Index("holdingId", "date", unique = true)])
data class HoldingValue(
    val holdingId: String,
    val date: LocalDate,
    val valuePaise: Long,
    @PrimaryKey override val id: String = newId(),
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** A bill, salary, SIP or subscription. Its due dates are worked out, never stored. */
@Serializable
@Entity(tableName = "recurring")
data class Recurring(
    @PrimaryKey override val id: String = newId(),
    val name: String,
    val type: EntryType = EntryType.EXPENSE,
    /** Null when it varies. */
    val amountPaise: Long? = null,
    val accountId: String,
    val toAccountId: String? = null,
    val holdingId: String? = null,
    val categoryId: String? = null,
    val tags: List<String> = emptyList(),
    val firstDue: LocalDate,
    /** 1, 2, 3, 6 or 12. Null for a one-off. */
    val everyMonths: Int? = 1,
    val endsOn: LocalDate? = null,
    val remindDays: Int = 3,
    /** The app enters it by itself on the due date, for you to confirm. */
    val autopay: Boolean = false,
    /** Also shown under Subscriptions. It is paid and reminded about like any other bill. */
    @ColumnInfo(defaultValue = "0") val isSubscription: Boolean = false,
    val active: Boolean = true,
    val link: String? = null,
    val notes: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

@Serializable
enum class GoalStatus { @SerialName("saving") SAVING, @SerialName("bought") BOUGHT }

/** Something you want to buy. Without a [targetDate] it is a wish, with no monthly amount. */
@Serializable
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey override val id: String = newId(),
    val name: String,
    val targetPaise: Long,
    val targetDate: LocalDate? = null,
    val status: GoalStatus = GoalStatus.SAVING,
    /** The spend that was added when you bought it. */
    val entryId: String? = null,
    val link: String? = null,
    val notes: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** Money set aside for a goal, or taken back out when negative. It only labels money: no account changes. */
@Serializable
@Entity(tableName = "goal_allocations", indices = [Index("goalId")])
data class GoalAllocation(
    @PrimaryKey override val id: String = newId(),
    val goalId: String,
    val date: LocalDate,
    val amountPaise: Long,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row

/** One movement of money. The server calls it a transaction. */
@Serializable
@Entity(tableName = "transactions", indices = [Index("recurringId", "dueDate", unique = true)])
data class Entry(
    @PrimaryKey override val id: String = newId(),
    val date: LocalDate,
    val type: EntryType = EntryType.EXPENSE,
    val amountPaise: Long,
    val accountId: String,
    val toAccountId: String? = null,
    val holdingId: String? = null,
    val categoryId: String? = null,
    val tags: List<String> = emptyList(),
    val payee: String? = null,
    val note: String? = null,
    /** With [dueDate]: which bill this settles, and for which date. */
    val recurringId: String? = null,
    val dueDate: LocalDate? = null,
    val status: EntryStatus = EntryStatus.CONFIRMED,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val deletedAt: Instant? = null,
) : Row
