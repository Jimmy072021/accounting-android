package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.accounting.data.local.entity.ManualRewardEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ManualRewardDao {

    @Query("SELECT * FROM manual_rewards ORDER BY timestamp DESC, id DESC")
    fun observeAll(): Flow<List<ManualRewardEntity>>

    @Query("SELECT * FROM manual_rewards ORDER BY id ASC")
    suspend fun getAllOnce(): List<ManualRewardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ManualRewardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<ManualRewardEntity>)

    @Update
    suspend fun update(entry: ManualRewardEntity)

    @Delete
    suspend fun delete(entry: ManualRewardEntity)

    @Query("DELETE FROM manual_rewards")
    suspend fun deleteAll()
}
