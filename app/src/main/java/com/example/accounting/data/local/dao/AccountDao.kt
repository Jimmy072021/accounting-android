package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.model.AccountWithBalance
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Query(
        """
        SELECT a.*,
            a.initialBalance
            + COALESCE(src.netFlow, 0)
            + COALESCE(dst.inTransfer, 0)
            AS currentBalance,
            COALESCE(src.txCount, 0) + COALESCE(dst.inCount, 0) AS transactionCount
        FROM accounts a
        LEFT JOIN (
            SELECT
                accountId,
                SUM(
                    CASE
                        WHEN type = 'INCOME' THEN amount
                        WHEN type = 'EXPENSE' OR type = 'TRANSFER' THEN -amount
                        ELSE 0
                    END
                ) AS netFlow,
                COUNT(*) AS txCount
            FROM transactions
            GROUP BY accountId
        ) src ON src.accountId = a.id
        LEFT JOIN (
            SELECT
                toAccountId,
                SUM(CASE WHEN type = 'TRANSFER' THEN amount ELSE 0 END) AS inTransfer,
                SUM(CASE WHEN accountId != toAccountId THEN 1 ELSE 0 END) AS inCount
            FROM transactions
            WHERE toAccountId IS NOT NULL
            GROUP BY toAccountId
        ) dst ON dst.toAccountId = a.id
        ORDER BY a.sortOrder ASC, a.id ASC
        """
    )
    fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>>

    @Query(
        """
        SELECT a.*,
            a.initialBalance
            + COALESCE(src.netFlow, 0)
            + COALESCE(dst.inTransfer, 0)
            AS currentBalance,
            COALESCE(src.txCount, 0) + COALESCE(dst.inCount, 0) AS transactionCount
        FROM accounts a
        LEFT JOIN (
            SELECT
                accountId,
                SUM(
                    CASE
                        WHEN type = 'INCOME' THEN amount
                        WHEN type = 'EXPENSE' OR type = 'TRANSFER' THEN -amount
                        ELSE 0
                    END
                ) AS netFlow,
                COUNT(*) AS txCount
            FROM transactions
            GROUP BY accountId
        ) src ON src.accountId = a.id
        LEFT JOIN (
            SELECT
                toAccountId,
                SUM(CASE WHEN type = 'TRANSFER' THEN amount ELSE 0 END) AS inTransfer,
                SUM(CASE WHEN accountId != toAccountId THEN 1 ELSE 0 END) AS inCount
            FROM transactions
            WHERE toAccountId IS NOT NULL
            GROUP BY toAccountId
        ) dst ON dst.toAccountId = a.id
        ORDER BY a.sortOrder ASC, a.id ASC
        """
    )
    suspend fun getAccountsWithBalanceOnce(): List<AccountWithBalance>

    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM accounts WHERE type != 'CREDIT_CARD'")
    suspend fun countNonCreditCardAccounts(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity): Long

    // S10：與其他 DAO 一致採 REPLACE，避免還原重複 ID 時行為不一致
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<AccountEntity>)

    @Update
    suspend fun update(account: AccountEntity)

    @Delete
    suspend fun delete(account: AccountEntity)

    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun countTransactionsForAccount(accountId: Long): Int

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}
