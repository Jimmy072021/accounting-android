package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.accounting.data.local.entity.SubcategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SubcategoryDao {

    @Query("SELECT * FROM subcategories ORDER BY categoryId ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<SubcategoryEntity>>

    @Query("SELECT * FROM subcategories ORDER BY categoryId ASC, sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<SubcategoryEntity>

    @Query("SELECT * FROM subcategories WHERE categoryId = :categoryId ORDER BY sortOrder ASC, id ASC")
    fun observeByCategory(categoryId: Long): Flow<List<SubcategoryEntity>>

    @Query("SELECT * FROM subcategories WHERE categoryId = :categoryId AND name = :name LIMIT 1")
    suspend fun findByCategoryAndName(categoryId: Long, name: String): SubcategoryEntity?

    @Query("SELECT * FROM subcategories WHERE id = :id")
    suspend fun getById(id: Long): SubcategoryEntity?

    @Query("SELECT COUNT(*) FROM subcategories")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM subcategories WHERE categoryId = :categoryId")
    suspend fun countByCategory(categoryId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(subcategory: SubcategoryEntity): Long

    // S10：與其他 DAO 一致採 REPLACE，避免還原重複 ID 時行為不一致
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(subcategories: List<SubcategoryEntity>)

    @Update
    suspend fun update(subcategory: SubcategoryEntity)

    @Delete
    suspend fun delete(subcategory: SubcategoryEntity)

    @Query("DELETE FROM subcategories")
    suspend fun deleteAll()
}
