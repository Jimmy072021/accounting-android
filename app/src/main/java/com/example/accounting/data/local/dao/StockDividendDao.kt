package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.accounting.data.local.entity.StockDividendEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StockDividendDao {

    @Query("SELECT * FROM stock_dividends ORDER BY exDividendDate DESC, id DESC")
    fun observeAll(): Flow<List<StockDividendEntity>>

    @Query("SELECT * FROM stock_dividends WHERE holdingId = :holdingId ORDER BY exDividendDate DESC, id DESC")
    fun observeByHolding(holdingId: Long): Flow<List<StockDividendEntity>>

    @Query("SELECT * FROM stock_dividends ORDER BY id ASC")
    suspend fun getAllOnce(): List<StockDividendEntity>

    @Query("SELECT * FROM stock_dividends WHERE holdingId = :holdingId ORDER BY exDividendDate DESC, id DESC")
    suspend fun getByHoldingOnce(holdingId: Long): List<StockDividendEntity>

    @Query("SELECT * FROM stock_dividends WHERE id = :id")
    suspend fun getById(id: Long): StockDividendEntity?

    @Query("SELECT * FROM stock_dividends WHERE recoveryTransactionId = :transactionId")
    suspend fun getByRecoveryTransactionIdOnce(transactionId: Long): List<StockDividendEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(dividend: StockDividendEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(dividends: List<StockDividendEntity>)

    @Update
    suspend fun update(dividend: StockDividendEntity)

    @Query(
        """
        UPDATE stock_dividends
        SET status = 'RECEIVED',
            depositAccountId = :depositAccountId,
            remittanceFee = :remittanceFee,
            healthInsuranceFee = :healthInsuranceFee,
            netAmount = :netAmount,
            paymentDate = COALESCE(:paymentDate, paymentDate),
            recoveryTransactionId = :recoveryTransactionId
        WHERE id = :dividendId
        """
    )
    suspend fun markReceived(
        dividendId: Long,
        depositAccountId: Long?,
        remittanceFee: Long,
        healthInsuranceFee: Long,
        netAmount: Long,
        paymentDate: Long?,
        recoveryTransactionId: Long?
    )

    @Query(
        """
        UPDATE stock_dividends
        SET status = 'ESTIMATED',
            recoveryTransactionId = NULL
        WHERE id = :dividendId
        """
    )
    suspend fun markEstimated(dividendId: Long)

    @Query(
        """
        UPDATE stock_dividends
        SET isReinvested = 1,
            reinvestedShares = :reinvestedShares
        WHERE id = :dividendId
        """
    )
    suspend fun markReinvested(dividendId: Long, reinvestedShares: Long)

    @Delete
    suspend fun delete(dividend: StockDividendEntity)

    @Query("DELETE FROM stock_dividends")
    suspend fun deleteAll()
}
