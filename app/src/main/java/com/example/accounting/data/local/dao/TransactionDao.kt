package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.DiscountSavingsSummary
import com.example.accounting.data.local.model.MonthlyAggregate
import com.example.accounting.data.local.model.SubcategoryExpenseSummary
import com.example.accounting.data.local.model.TransactionWithDetails
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    /**
     * 啟動與切換月份快速路徑：無搜尋關鍵字時直接以 yearMonth 索引查詢，
     * 省去 5 張關聯表的無效 LEFT JOIN（詳情由 Room @Transaction 批次 IN 查詢補齊）。
     */
    @Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE yearMonth = :yearMonth
        ORDER BY timestamp DESC, id DESC
        """
    )
    fun observeMonthlyTransactionsAll(yearMonth: Int): Flow<List<TransactionWithDetails>>

    @Transaction
    @Query(
        """
        SELECT t.* FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        LEFT JOIN subcategories s ON t.subcategoryId = s.id
        LEFT JOIN accounts a ON t.accountId = a.id
        LEFT JOIN accounts ta ON t.toAccountId = ta.id
        LEFT JOIN payment_cards pc ON t.cardId = pc.id
        WHERE t.yearMonth = :yearMonth
          AND (
              :query = ''
              OR t.note LIKE '%' || :query || '%' ESCAPE '\'
              OR COALESCE(c.name, '') LIKE '%' || :query || '%' ESCAPE '\'
              OR COALESCE(s.name, '') LIKE '%' || :query || '%' ESCAPE '\'
              OR COALESCE(a.name, '') LIKE '%' || :query || '%' ESCAPE '\'
              OR COALESCE(ta.name, '') LIKE '%' || :query || '%' ESCAPE '\'
              OR COALESCE(pc.name, '') LIKE '%' || :query || '%' ESCAPE '\'
          )
        ORDER BY t.timestamp DESC, t.id DESC
        """
    )
    fun observeMonthlyTransactions(
        yearMonth: Int,
        query: String = ""
    ): Flow<List<TransactionWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE accountId = :accountId OR toAccountId = :accountId
        ORDER BY timestamp DESC, id DESC
        """
    )
    fun observeTransactionsByAccount(accountId: Long): Flow<List<TransactionWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE cardId = :cardId
        ORDER BY timestamp DESC, id DESC
        """
    )
    fun observeTransactionsByDebitCard(cardId: Long): Flow<List<TransactionWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE cardId = :cardId OR accountId = :creditAccountId OR toAccountId = :creditAccountId
        ORDER BY timestamp DESC, id DESC
        """
    )
    fun observeTransactionsByCreditCard(cardId: Long, creditAccountId: Long): Flow<List<TransactionWithDetails>>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' THEN t.amount ELSE 0 END), 0) AS totalIncome,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND COALESCE(c.isLivingAllowance, 0) = 1 THEN t.amount ELSE 0 END), 0) AS livingAllowanceIncome,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND COALESCE(c.isLivingAllowance, 0) = 0 THEN t.amount ELSE 0 END), 0) AS otherIncome,
            COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.amount ELSE 0 END), 0) AS totalExpense
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.yearMonth = :yearMonth
        """
    )
    fun observeMonthlyAggregate(yearMonth: Int): Flow<MonthlyAggregate>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0)
            - COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE 0 END), 0)
        FROM transactions
        WHERE yearMonth < :targetYearMonth
        """
    )
    fun observeCarryOverBalanceBefore(targetYearMonth: Int): Flow<Long>

    @Query(
        """
        SELECT
            COALESCE(c.id, -1) AS categoryId,
            COALESCE(c.name, '未分類') AS categoryName,
            COALESCE(c.iconKey, 'more_horiz') AS iconKey,
            COALESCE(c.colorHex, 4289112484) AS colorHex,
            SUM(t.amount) AS totalAmount
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.yearMonth = :yearMonth AND t.type = 'EXPENSE'
        GROUP BY c.id
        ORDER BY totalAmount DESC
        """
    )
    fun observeMonthlyExpenseByCategory(yearMonth: Int): Flow<List<CategoryExpenseSummary>>

    @Query(
        """
        SELECT
            COALESCE(c.id, -1) AS categoryId,
            COALESCE(c.name, '未分類') AS categoryName,
            COALESCE(c.iconKey, 'more_horiz') AS iconKey,
            COALESCE(c.colorHex, 4285434740) AS colorHex,
            SUM(t.amount) AS totalAmount
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.yearMonth = :yearMonth AND t.type = 'INCOME'
        GROUP BY c.id
        ORDER BY totalAmount DESC
        """
    )
    fun observeMonthlyIncomeByCategory(yearMonth: Int): Flow<List<CategoryExpenseSummary>>

    @Query(
        """
        SELECT
            COALESCE(c.id, -1) AS categoryId,
            COALESCE(c.name, '未分類') AS categoryName,
            COALESCE(s.id, -1) AS subcategoryId,
            COALESCE(s.name, '一般' || COALESCE(c.name, '支出')) AS subcategoryName,
            COALESCE(c.iconKey, 'more_horiz') AS iconKey,
            COALESCE(c.colorHex, 4289112484) AS colorHex,
            SUM(t.amount) AS totalAmount
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        LEFT JOIN subcategories s ON t.subcategoryId = s.id
        WHERE t.yearMonth = :yearMonth
          AND t.type = 'EXPENSE'
          AND COALESCE(t.categoryId, -1) = :categoryId
        GROUP BY COALESCE(s.id, -1)
        ORDER BY totalAmount DESC
        """
    )
    fun observeMonthlyExpenseBySubcategory(
        yearMonth: Int,
        categoryId: Long
    ): Flow<List<SubcategoryExpenseSummary>>

    @Query(
        """
        SELECT
            COALESCE(c.id, -1) AS categoryId,
            COALESCE(c.name, '未分類') AS categoryName,
            COALESCE(s.id, -1) AS subcategoryId,
            COALESCE(s.name, '一般' || COALESCE(c.name, '收入')) AS subcategoryName,
            COALESCE(c.iconKey, 'more_horiz') AS iconKey,
            COALESCE(c.colorHex, 4285434740) AS colorHex,
            SUM(t.amount) AS totalAmount
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        LEFT JOIN subcategories s ON t.subcategoryId = s.id
        WHERE t.yearMonth = :yearMonth
          AND t.type = 'INCOME'
          AND COALESCE(t.categoryId, -1) = :categoryId
        GROUP BY COALESCE(s.id, -1)
        ORDER BY totalAmount DESC
        """
    )
    fun observeMonthlyIncomeBySubcategory(
        yearMonth: Int,
        categoryId: Long
    ): Flow<List<SubcategoryExpenseSummary>>

    @Transaction
    @Query(
        """
        SELECT t.* FROM transactions t
        LEFT JOIN subcategories s ON t.subcategoryId = s.id
        WHERE t.yearMonth = :yearMonth
          AND t.type = :type
          AND COALESCE(t.categoryId, -1) = :categoryId
          AND COALESCE(s.id, -1) = :subcategoryId
        ORDER BY t.timestamp DESC, t.id DESC
        """
    )
    fun observeMonthlyTransactionsBySubcategory(
        yearMonth: Int,
        type: TransactionType,
        categoryId: Long,
        subcategoryId: Long
    ): Flow<List<TransactionWithDetails>>

    @Query(
        """
        SELECT
            COALESCE(c.id, -1) AS categoryId,
            COALESCE(c.name, '未分類') AS categoryName,
            COALESCE(s.id, -COALESCE(c.id, 1)) AS subcategoryId,
            COALESCE(s.name, COALESCE(c.name, '未分類')) AS subcategoryName,
            COALESCE(c.iconKey, 'more_horiz') AS iconKey,
            COALESCE(c.colorHex, 4289112484) AS colorHex,
            SUM(t.amount) AS totalAmount
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        LEFT JOIN subcategories s ON t.subcategoryId = s.id
        WHERE t.yearMonth = :yearMonth AND t.type = 'EXPENSE'
        GROUP BY COALESCE(c.id, -1), COALESCE(s.id, -1)
        ORDER BY totalAmount DESC
        """
    )
    fun observeMonthlyAllSubcategoryExpenses(yearMonth: Int): Flow<List<SubcategoryExpenseSummary>>

    @Query("UPDATE transactions SET categoryId = :fallbackCategoryId, subcategoryId = NULL WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, fallbackCategoryId: Long)

    @Query(
        """
        SELECT * FROM transactions
        WHERE type != 'TRANSFER'
          AND categoryId IS NOT NULL
          AND subcategoryId IS NULL
          AND TRIM(note) != ''
        """
    )
    suspend fun getUncategorizedWithNoteOnce(): List<TransactionEntity>

    @Query("UPDATE transactions SET subcategoryId = :subcategoryId, updatedAt = :updatedAt WHERE id = :transactionId")
    suspend fun updateSubcategory(transactionId: Long, subcategoryId: Long, updatedAt: Long)

    @Query("UPDATE transactions SET accountId = :newAccountId, updatedAt = :updatedAt WHERE cardId = :cardId AND type = 'EXPENSE' AND accountId != :newAccountId")
    suspend fun reassignCardExpenseAccount(cardId: Long, newAccountId: Long, updatedAt: Long): Int

    @Query("UPDATE transactions SET isRewardEligible = :isRewardEligible, updatedAt = :updatedAt WHERE id = :transactionId")
    suspend fun updateRewardEligible(transactionId: Long, isRewardEligible: Boolean, updatedAt: Long)

    @Query("SELECT * FROM transactions WHERE type = 'TRANSFER' AND (accountId = :accountId OR toAccountId = :accountId)")
    suspend fun getTransfersInvolvingAccountOnce(accountId: Long): List<TransactionEntity>

    @Query("DELETE FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun deleteByAccountId(accountId: Long)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Transaction
    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getWithDetailsByIdOnce(id: Long): TransactionWithDetails?

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE yearMonth = :yearMonth AND type = 'EXPENSE'")
    suspend fun getMonthlyExpenseOnce(yearMonth: Int): Long

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' THEN t.amount ELSE 0 END), 0) AS totalIncome,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND COALESCE(c.isLivingAllowance, 0) = 1 THEN t.amount ELSE 0 END), 0) AS livingAllowanceIncome,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND COALESCE(c.isLivingAllowance, 0) = 0 THEN t.amount ELSE 0 END), 0) AS otherIncome,
            COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.amount ELSE 0 END), 0) AS totalExpense
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.yearMonth = :yearMonth
        """
    )
    suspend fun getMonthlyAggregateOnce(yearMonth: Int): MonthlyAggregate

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0)
            - COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE 0 END), 0)
        FROM transactions
        WHERE yearMonth < :targetYearMonth
        """
    )
    suspend fun getCarryOverBalanceBeforeOnce(targetYearMonth: Int): Long

    @Query(
        """
        SELECT COALESCE(SUM(amount), 0) FROM transactions
        WHERE type = 'EXPENSE' AND timestamp >= :startMillis AND timestamp < :endMillis
        """
    )
    suspend fun getExpenseInRangeOnce(startMillis: Long, endMillis: Long): Long

    @Query(
        """
        SELECT COUNT(*) FROM transactions
        WHERE type = 'EXPENSE' AND timestamp >= :startMillis AND timestamp < :endMillis
        """
    )
    suspend fun getExpenseCountInRangeOnce(startMillis: Long, endMillis: Long): Int

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN yearMonth = :currentYearMonth THEN discountAmount ELSE 0 END), 0) AS monthlyDiscountSaved,
            COALESCE(SUM(discountAmount), 0) AS totalDiscountSaved
        FROM transactions
        WHERE type = 'EXPENSE' AND discountAmount > 0
        """
    )
    fun observeDiscountSavings(currentYearMonth: Int): Flow<DiscountSavingsSummary>

    @Query("SELECT * FROM transactions ORDER BY id ASC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Transaction
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
    suspend fun getAllWithDetailsOnce(): List<TransactionWithDetails>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}
