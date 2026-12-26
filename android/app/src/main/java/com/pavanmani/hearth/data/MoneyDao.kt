package com.pavanmani.hearth.data

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.pavanmani.hearth.model.Account
import com.pavanmani.hearth.model.Entry
import com.pavanmani.hearth.model.Goal
import com.pavanmani.hearth.model.GoalAllocation
import com.pavanmani.hearth.model.Holding
import com.pavanmani.hearth.model.HoldingValue
import com.pavanmani.hearth.model.MoneyCategory
import com.pavanmani.hearth.model.Recurring
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** The database questions for Money. It works like [HearthDao]. */
@Dao
interface MoneyDao {
    @Query("SELECT * FROM accounts WHERE deletedAt IS NULL ORDER BY sortOrder, name COLLATE NOCASE") fun watchAccounts(): Flow<List<Account>>
    @Query("SELECT * FROM categories WHERE deletedAt IS NULL ORDER BY sortOrder, name COLLATE NOCASE") fun watchCategories(): Flow<List<MoneyCategory>>
    @Query("SELECT * FROM holdings WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE") fun watchHoldings(): Flow<List<Holding>>
    @Query("SELECT * FROM holding_values WHERE deletedAt IS NULL ORDER BY date DESC") fun watchHoldingValues(): Flow<List<HoldingValue>>
    @Query("SELECT * FROM recurring WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE") fun watchRecurring(): Flow<List<Recurring>>
    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL ORDER BY date DESC, createdAt DESC") fun watchEntries(): Flow<List<Entry>>
    @Query("SELECT * FROM goals WHERE deletedAt IS NULL ORDER BY createdAt") fun watchGoals(): Flow<List<Goal>>
    @Query("SELECT * FROM goal_allocations WHERE deletedAt IS NULL ORDER BY date DESC, createdAt DESC") fun watchAllocations(): Flow<List<GoalAllocation>>

    // Everything, including rows marked as deleted.
    @Query("SELECT * FROM accounts") suspend fun allAccounts(): List<Account>
    @Query("SELECT * FROM categories") suspend fun allCategories(): List<MoneyCategory>
    @Query("SELECT * FROM holdings") suspend fun allHoldings(): List<Holding>
    @Query("SELECT * FROM holding_values") suspend fun allHoldingValues(): List<HoldingValue>
    @Query("SELECT * FROM recurring") suspend fun allRecurring(): List<Recurring>
    @Query("SELECT * FROM transactions") suspend fun allEntries(): List<Entry>
    @Query("SELECT * FROM goals") suspend fun allGoals(): List<Goal>
    @Query("SELECT * FROM goal_allocations") suspend fun allAllocations(): List<GoalAllocation>

    // These two may return a deleted row. Saving over it brings it back, because a date can have only one.
    @Query("SELECT * FROM transactions WHERE recurringId = :recurringId AND dueDate = :dueDate")
    suspend fun entryFor(recurringId: String, dueDate: LocalDate): Entry?
    @Query("SELECT * FROM holding_values WHERE holdingId = :holdingId AND date = :date")
    suspend fun holdingValue(holdingId: String, date: LocalDate): HoldingValue?

    @Upsert suspend fun saveAccounts(rows: List<Account>)
    @Upsert suspend fun saveCategories(rows: List<MoneyCategory>)
    @Upsert suspend fun saveHoldings(rows: List<Holding>)
    @Upsert suspend fun saveHoldingValues(rows: List<HoldingValue>)
    @Upsert suspend fun saveRecurring(rows: List<Recurring>)
    @Upsert suspend fun saveEntries(rows: List<Entry>)
    @Upsert suspend fun saveGoals(rows: List<Goal>)
    @Upsert suspend fun saveAllocations(rows: List<GoalAllocation>)

    // Really empties the tables. Only restoring a backup does this.
    @Query("DELETE FROM accounts") suspend fun clearAccounts()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM holdings") suspend fun clearHoldings()
    @Query("DELETE FROM holding_values") suspend fun clearHoldingValues()
    @Query("DELETE FROM recurring") suspend fun clearRecurring()
    @Query("DELETE FROM transactions") suspend fun clearEntries()
    @Query("DELETE FROM goals") suspend fun clearGoals()
    @Query("DELETE FROM goal_allocations") suspend fun clearAllocations()
}
