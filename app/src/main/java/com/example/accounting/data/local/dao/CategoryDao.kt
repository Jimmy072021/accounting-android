package com.example.accounting.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY sortOrder ASC, id ASC")
    fun observeByType(type: CategoryType): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    /**
     * D13：不再只依名稱「其他」尋找備援分類（使用者改名後會找不到）。
     * 優先順序：系統預設且 sortOrder = 99 的「其他」槽位 → 名稱為「其他」→ 任一非打平的預設分類 → 任一同類分類。
     */
    @Query(
        """
        SELECT * FROM categories WHERE type = :type
        ORDER BY CASE
            WHEN isDefault = 1 AND sortOrder = 99 THEN 0
            WHEN name = '其他' THEN 1
            WHEN isDefault = 1 AND sortOrder != 98 THEN 2
            ELSE 3
        END ASC, sortOrder DESC, id ASC
        LIMIT 1
        """
    )
    suspend fun getFallbackOtherCategory(type: CategoryType): CategoryEntity?

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE type = :type AND name = :name LIMIT 1")
    suspend fun findByTypeAndName(type: CategoryType, name: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity): Long

    // S10：與其他 DAO 一致採 REPLACE，避免還原重複 ID 時行為不一致
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}
