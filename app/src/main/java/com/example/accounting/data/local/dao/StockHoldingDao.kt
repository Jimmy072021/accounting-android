package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.accounting.data.local.entity.StockHoldingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StockHoldingDao {

    // D16：shares 已改為 TEXT 儲存精確十進位，排序時明確轉型為 REAL 以數值大小排序
    @Query("SELECT * FROM stock_holdings ORDER BY (CAST(shares AS REAL) * lastPrice * exchangeRateToTwd) DESC, id ASC")
    fun observeAll(): Flow<List<StockHoldingEntity>>

    @Query("SELECT * FROM stock_holdings ORDER BY id ASC")
    suspend fun getAllOnce(): List<StockHoldingEntity>

    @Query("SELECT * FROM stock_holdings WHERE id = :id")
    suspend fun getById(id: Long): StockHoldingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(holding: StockHoldingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(holdings: List<StockHoldingEntity>)

    @Update
    suspend fun update(holding: StockHoldingEntity)

    @Query(
        """
        UPDATE stock_holdings
        SET symbol = :symbol,
            resolvedSymbol = :resolvedSymbol,
            name = CASE WHEN TRIM(name) = '' OR name = symbol THEN :quoteName ELSE name END,
            lastPrice = :lastPrice,
            previousClose = CASE WHEN :previousClose > 0.0 THEN :previousClose ELSE previousClose END,
            currency = :currency,
            exchangeRateToTwd = :exchangeRateToTwd,
            lastUpdatedAt = :lastUpdatedAt
        WHERE id = :id
        """
    )
    suspend fun updateMarketQuote(
        id: Long,
        symbol: String,
        resolvedSymbol: String,
        quoteName: String,
        lastPrice: Double,
        previousClose: Double,
        currency: String,
        exchangeRateToTwd: Double,
        lastUpdatedAt: Long
    ): Int

    @Delete
    suspend fun delete(holding: StockHoldingEntity)

    @Query("DELETE FROM stock_holdings")
    suspend fun deleteAll()
}
