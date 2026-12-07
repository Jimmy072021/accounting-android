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

    @Query("SELECT * FROM stock_holdings ORDER BY (shares * lastPrice * exchangeRateToTwd) DESC, id ASC")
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

    @Delete
    suspend fun delete(holding: StockHoldingEntity)

    @Query("DELETE FROM stock_holdings")
    suspend fun deleteAll()
}
