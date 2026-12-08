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
            + COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = a.id AND t.type = 'INCOME'), 0)
            - COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = a.id AND t.type = 'EXPENSE'), 0)
            - COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = a.id AND t.type = 'TRANSFER'), 0)
            + COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.toAccountId = a.id AND t.type = 'TRANSFER'), 0)
            AS currentBalance,
            (SELECT COUNT(*) FROM transactions t WHERE t.accountId = a.id OR t.toAccountId = a.id) AS transactionCount
        FROM accounts a
        ORDER BY a.sortOrder ASC, a.id ASC
        """
    )
    fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>>

    @Query(
        """
        SELECT a.*,
            a.initialBalance
            + COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = a.id AND t.type = 'INCOME'), 0)
            - COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = a.id AND t.type = 'EXPENSE'), 0)
            - COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.accountId = a.id AND t.type = 'TRANSFER'), 0)
            + COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.toAccountId = a.id AND t.type = 'TRANSFER'), 0)
            AS currentBalance,
            (SELECT COUNT(*) FROM transactions t WHERE t.accountId = a.id OR t.toAccountId = a.id) AS transactionCount
        FROM accounts a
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
