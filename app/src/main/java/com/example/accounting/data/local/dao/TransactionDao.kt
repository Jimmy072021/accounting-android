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
import com.example.accounting.data.local.entity.TransactionSplitEntity
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.DiscountSavingsSummary
import com.example.accounting.data.local.model.MonthlyAggregate
import com.example.accounting.data.local.model.ReimbursableSplitWithParent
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
              OR EXISTS (
                  SELECT 1 FROM transaction_splits ts
                  LEFT JOIN categories sc ON ts.categoryId = sc.id
                  LEFT JOIN subcategories ss ON ts.subcategoryId = ss.id
                  WHERE ts.parentTransactionId = t.id
                    AND (
                        ts.note LIKE '%' || :query || '%' ESCAPE '\'
                        OR COALESCE(ts.counterpartyName, '') LIKE '%' || :query || '%' ESCAPE '\'
                        OR COALESCE(sc.name, '') LIKE '%' || :query || '%' ESCAPE '\'
                        OR COALESCE(ss.name, '') LIKE '%' || :query || '%' ESCAPE '\'
                    )
              )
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
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.isReimbursementSettlement = 0 THEN t.amount ELSE 0 END), 0) AS totalIncome,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.isReimbursementSettlement = 0 AND COALESCE(c.isLivingAllowance, 0) = 1 THEN t.amount ELSE 0 END), 0) AS livingAllowanceIncome,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.isReimbursementSettlement = 0 AND COALESCE(c.isLivingAllowance, 0) = 0 THEN t.amount ELSE 0 END), 0) AS otherIncome,
            COALESCE(SUM(
                CASE WHEN t.type = 'EXPENSE' THEN
                    MAX(0, t.amount - COALESCE((
                        SELECT SUM(ts.amount) FROM transaction_splits ts
                        WHERE ts.parentTransactionId = t.id AND ts.isReimbursable = 1
                    ), 0))
                ELSE 0 END
            ), 0) AS totalExpense
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.yearMonth = :yearMonth
        """
    )
    fun observeMonthlyAggregate(yearMonth: Int): Flow<MonthlyAggregate>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.isReimbursementSettlement = 0 THEN t.amount ELSE 0 END), 0)
            - COALESCE(SUM(
                CASE WHEN t.type = 'EXPENSE' THEN
                    MAX(0, t.amount - COALESCE((
                        SELECT SUM(ts.amount) FROM transaction_splits ts
                        WHERE ts.parentTransactionId = t.id AND ts.isReimbursable = 1
                    ), 0))
                ELSE 0 END
            ), 0)
        FROM transactions t
        WHERE t.yearMonth < :targetYearMonth
        """
    )
    fun observeCarryOverBalanceBefore(targetYearMonth: Int): Flow<Long>

    /**
     * 統計截至 [targetYearMonth]（含）止，透過交易與轉帳流入「已鎖定常規帳戶（非信用卡）」的累積淨額。
     * 不含帳戶建立時的期初餘額（initialBalance），用以精準對應「本月累積可用結餘」內是否有已鎖定資金。
     */
    @Query(
        """
        SELECT COALESCE(SUM(
            CASE
                WHEN t.type = 'INCOME' AND aFrom.isLocked = 1 AND aFrom.type != 'CREDIT_CARD'
                    THEN t.amount
                WHEN t.type = 'EXPENSE' AND aFrom.isLocked = 1 AND aFrom.type != 'CREDIT_CARD'
                    THEN -t.amount
                WHEN t.type = 'TRANSFER' THEN
                    (CASE WHEN aTo.isLocked = 1 AND aTo.type != 'CREDIT_CARD' THEN t.amount ELSE 0 END)
                    - (CASE WHEN aFrom.isLocked = 1 AND aFrom.type != 'CREDIT_CARD' THEN t.amount ELSE 0 END)
                ELSE 0
            END
        ), 0)
        FROM transactions t
        LEFT JOIN accounts aFrom ON t.accountId = aFrom.id
        LEFT JOIN accounts aTo ON t.toAccountId = aTo.id
        WHERE t.yearMonth <= :targetYearMonth
        """
    )
    fun observeLockedNetFlowUpTo(targetYearMonth: Int): Flow<Long>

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
        WHERE t.yearMonth = :yearMonth AND t.type = 'INCOME' AND t.isReimbursementSettlement = 0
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
          AND t.isReimbursementSettlement = 0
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
          AND (t.type != 'INCOME' OR t.isReimbursementSettlement = 0)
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

    @Query(
        """
        SELECT COALESCE(SUM(
            MAX(0, t.amount - COALESCE((
                SELECT SUM(ts.amount) FROM transaction_splits ts
                WHERE ts.parentTransactionId = t.id AND ts.isReimbursable = 1
            ), 0))
        ), 0)
        FROM transactions t
        WHERE t.yearMonth = :yearMonth AND t.type = 'EXPENSE'
        """
    )
    suspend fun getMonthlyExpenseOnce(yearMonth: Int): Long

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.isReimbursementSettlement = 0 THEN t.amount ELSE 0 END), 0) AS totalIncome,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.isReimbursementSettlement = 0 AND COALESCE(c.isLivingAllowance, 0) = 1 THEN t.amount ELSE 0 END), 0) AS livingAllowanceIncome,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.isReimbursementSettlement = 0 AND COALESCE(c.isLivingAllowance, 0) = 0 THEN t.amount ELSE 0 END), 0) AS otherIncome,
            COALESCE(SUM(
                CASE WHEN t.type = 'EXPENSE' THEN
                    MAX(0, t.amount - COALESCE((
                        SELECT SUM(ts.amount) FROM transaction_splits ts
                        WHERE ts.parentTransactionId = t.id AND ts.isReimbursable = 1
                    ), 0))
                ELSE 0 END
            ), 0) AS totalExpense
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.yearMonth = :yearMonth
        """
    )
    suspend fun getMonthlyAggregateOnce(yearMonth: Int): MonthlyAggregate

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.isReimbursementSettlement = 0 THEN t.amount ELSE 0 END), 0)
            - COALESCE(SUM(
                CASE WHEN t.type = 'EXPENSE' THEN
                    MAX(0, t.amount - COALESCE((
                        SELECT SUM(ts.amount) FROM transaction_splits ts
                        WHERE ts.parentTransactionId = t.id AND ts.isReimbursable = 1
                    ), 0))
                ELSE 0 END
            ), 0)
        FROM transactions t
        WHERE t.yearMonth < :targetYearMonth
        """
    )
    suspend fun getCarryOverBalanceBeforeOnce(targetYearMonth: Int): Long

    @Query(
        """
        SELECT COALESCE(SUM(
            MAX(0, t.amount - COALESCE((
                SELECT SUM(ts.amount) FROM transaction_splits ts
                WHERE ts.parentTransactionId = t.id AND ts.isReimbursable = 1
            ), 0))
        ), 0)
        FROM transactions t
        WHERE t.type = 'EXPENSE' AND t.timestamp >= :startMillis AND t.timestamp < :endMillis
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

    // ===== Transaction Splits（拆分與代墊明細） =====

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSplits(splits: List<TransactionSplitEntity>)

    @Query("SELECT * FROM transaction_splits WHERE parentTransactionId = :parentTransactionId ORDER BY sortOrder ASC, id ASC")
    suspend fun getSplitsByParentIdOnce(parentTransactionId: Long): List<TransactionSplitEntity>

    @Query("SELECT * FROM transaction_splits WHERE id = :splitId")
    suspend fun getSplitByIdOnce(splitId: Long): TransactionSplitEntity?

    @Query("SELECT * FROM transaction_splits WHERE settlementTransactionId = :settlementTransactionId")
    suspend fun getSplitsBySettlementTransactionIdOnce(settlementTransactionId: Long): List<TransactionSplitEntity>

    @Query("SELECT * FROM transaction_splits ORDER BY id ASC")
    suspend fun getAllSplitsOnce(): List<TransactionSplitEntity>

    @Transaction
    @Query(
        """
        SELECT ts.* FROM transaction_splits ts
        INNER JOIN transactions t ON ts.parentTransactionId = t.id
        WHERE ts.isReimbursable = 1 AND ts.isSettled = 0
        ORDER BY t.timestamp DESC, ts.sortOrder ASC, ts.id ASC
        """
    )
    fun observePendingReimbursableSplits(): Flow<List<ReimbursableSplitWithParent>>

    @Transaction
    @Query(
        """
        SELECT ts.* FROM transaction_splits ts
        INNER JOIN transactions t ON ts.parentTransactionId = t.id
        WHERE ts.isReimbursable = 1
        ORDER BY ts.isSettled ASC, t.timestamp DESC, ts.sortOrder ASC, ts.id ASC
        """
    )
    fun observeAllReimbursableSplits(): Flow<List<ReimbursableSplitWithParent>>

    @Query(
        """
        UPDATE transaction_splits
        SET isSettled = 1, settledAt = :settledAt, settlementTransactionId = :settlementTransactionId
        WHERE id = :splitId AND isReimbursable = 1
        """
    )
    suspend fun markSplitSettled(
        splitId: Long,
        settledAt: Long,
        settlementTransactionId: Long?
    ): Int

    @Query(
        """
        UPDATE transaction_splits
        SET isSettled = 0, settledAt = NULL, settlementTransactionId = NULL
        WHERE id = :splitId
        """
    )
    suspend fun markSplitUnsettled(splitId: Long): Int

    @Query("UPDATE transaction_splits SET categoryId = :fallbackCategoryId, subcategoryId = NULL WHERE categoryId = :oldCategoryId")
    suspend fun reassignSplitCategory(oldCategoryId: Long, fallbackCategoryId: Long)

    @Query("DELETE FROM transaction_splits WHERE parentTransactionId = :parentTransactionId")
    suspend fun deleteSplitsByParentId(parentTransactionId: Long)

    @Query("DELETE FROM transaction_splits")
    suspend fun deleteAllSplits()

    /**
     * 在單一資料庫交易內原子新增／更新母筆交易與其所有拆分明細。
     */
    @Transaction
    suspend fun upsertTransactionWithSplits(
        transaction: TransactionEntity,
        splits: List<TransactionSplitEntity>
    ): Long {
        val parentId = if (transaction.id == 0L) {
            insert(transaction)
        } else {
            update(transaction)
            transaction.id
        }
        deleteSplitsByParentId(parentId)
        if (splits.isNotEmpty()) {
            insertSplits(
                splits.mapIndexed { index, split ->
                    split.copy(
                        parentTransactionId = parentId,
                        sortOrder = index
                    )
                }
            )
        }
        return parentId
    }
}
