package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.model.PaymentCardRawStats
import com.example.accounting.domain.calculator.CardExpenseRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentCardDao {

    @Query(
        """
        SELECT c.*,
            COALESCE(a.name, '') AS linkedAccountName,
            COALESCE(a.initialBalance, 0)
            + COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = c.linkedAccountId AND t.type = 'INCOME'), 0)
            - COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = c.linkedAccountId AND t.type = 'EXPENSE'), 0)
            - COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = c.linkedAccountId AND t.type = 'TRANSFER'), 0)
            + COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.toAccountId = c.linkedAccountId AND t.type = 'TRANSFER'), 0)
            AS linkedAccountBalance,
            COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.cardId = c.id AND t.type = 'EXPENSE' AND t.yearMonth = :currentYearMonth), 0)
            AS monthlySpent,
            COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.cardId = c.id AND t.type = 'EXPENSE'), 0)
            AS totalSpent,
            COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.cardId = c.id AND t.type = 'EXPENSE' AND t.isRewardEligible = 1 AND t.yearMonth = :currentYearMonth), 0)
            AS monthlyRewardEligibleSpent,
            COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.cardId = c.id AND t.type = 'EXPENSE' AND t.isRewardEligible = 1), 0)
            AS totalRewardEligibleSpent,
            (SELECT COUNT(*) FROM transactions t WHERE t.cardId = c.id)
            AS transactionCount
        FROM payment_cards c
        LEFT JOIN accounts a ON c.linkedAccountId = a.id
        ORDER BY c.cardType ASC, c.id ASC
        """
    )
    fun observeCardsRawStats(currentYearMonth: Int): Flow<List<PaymentCardRawStats>>

    @Query(
        """
        SELECT cardId, yearMonth, amount, isRewardEligible
        FROM transactions
        WHERE cardId IS NOT NULL AND type = 'EXPENSE'
        """
    )
    fun observeCardExpenseRecords(): Flow<List<CardExpenseRecord>>

    @Query("SELECT * FROM payment_cards ORDER BY id ASC")
    suspend fun getAllOnce(): List<PaymentCardEntity>

    @Query("SELECT * FROM payment_cards WHERE id = :id")
    suspend fun getById(id: Long): PaymentCardEntity?

    @Query("SELECT COUNT(*) FROM payment_cards WHERE linkedAccountId = :accountId")
    suspend fun countByLinkedAccountId(accountId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(card: PaymentCardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(cards: List<PaymentCardEntity>)

    @Update
    suspend fun update(card: PaymentCardEntity)

    @Delete
    suspend fun delete(card: PaymentCardEntity)

    @Query("DELETE FROM payment_cards")
    suspend fun deleteAll()
}
