package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.model.RecurringExpenseWithDetails
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringExpenseDao {

    @Transaction
    @Query("SELECT * FROM recurring_expenses ORDER BY isActive DESC, billingDay ASC, id ASC")
    fun observeAllWithDetails(): Flow<List<RecurringExpenseWithDetails>>

    @Query("SELECT * FROM recurring_expenses ORDER BY id ASC")
    suspend fun getAllOnce(): List<RecurringExpenseEntity>

    @Query("SELECT * FROM recurring_expenses WHERE id = :id")
    suspend fun getById(id: Long): RecurringExpenseEntity?

    @Query("SELECT * FROM recurring_expenses WHERE isActive = 1 AND autoRecord = 1")
    suspend fun getActiveAutoRecordOnce(): List<RecurringExpenseEntity>

    @Query("SELECT COUNT(*) FROM recurring_expenses WHERE accountId = :accountId")
    suspend fun countByAccountId(accountId: Long): Int

    @Query("UPDATE recurring_expenses SET lastPostedYearMonth = :yearMonth WHERE id = :id")
    suspend fun updateLastPostedYearMonth(id: Long, yearMonth: Int)

    @Query("UPDATE recurring_expenses SET accountId = :newAccountId WHERE cardId = :cardId AND accountId != :newAccountId")
    suspend fun reassignCardAccount(cardId: Long, newAccountId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RecurringExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<RecurringExpenseEntity>)

    @Update
    suspend fun update(entity: RecurringExpenseEntity)

    @Delete
    suspend fun delete(entity: RecurringExpenseEntity)

    @Query("DELETE FROM recurring_expenses")
    suspend fun deleteAll()
}
