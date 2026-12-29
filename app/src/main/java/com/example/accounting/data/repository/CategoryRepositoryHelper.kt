package com.example.accounting.data.repository

import androidx.room.withTransaction
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.domain.calculator.SubcategoryAutoClassifier
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.flow.Flow

/**
 * 負責大分類與小分類的新增、編輯、刪除（含交易安全改派至預設其他分類）與依備註自動歸類。
 */
internal class CategoryRepositoryHelper(
    private val database: AccountingDatabase,
    private val notifyLedgerDataChanged: () -> Unit
) {
    private val categoryDao = database.categoryDao()
    private val subcategoryDao = database.subcategoryDao()
    private val transactionDao = database.transactionDao()

    fun observeCategories(type: CategoryType): Flow<List<CategoryEntity>> =
        categoryDao.observeByType(type)

    fun observeAllCategories(): Flow<List<CategoryEntity>> =
        categoryDao.observeAll()

    suspend fun addCategory(
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: Long
    ): Result<Long> = runCatchingCancellable {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "分類名稱不可為空" }
        val duplicate = categoryDao.findByTypeAndName(type, trimmed)
        require(duplicate == null) { "「$trimmed」分類已存在" }

        val existing = categoryDao.getAllOnce().count { it.type == type }
        val insertedId = categoryDao.insert(
            CategoryEntity(
                name = trimmed,
                type = type,
                iconKey = iconKey,
                colorHex = colorHex,
                isDefault = false,
                isLivingAllowance = false,
                sortOrder = existing
            )
        )
        notifyLedgerDataChanged()
        insertedId
    }

    suspend fun updateCategory(category: CategoryEntity): Result<Unit> = runCatchingCancellable {
        val trimmed = category.name.trim()
        require(trimmed.isNotEmpty()) { "分類名稱不可為空" }
        val duplicate = categoryDao.findByTypeAndName(category.type, trimmed)
        require(duplicate == null || duplicate.id == category.id) { "「$trimmed」分類已存在" }
        categoryDao.update(category.copy(name = trimmed))
        notifyLedgerDataChanged()
    }

    suspend fun deleteCategory(category: CategoryEntity): Result<Unit> = runCatchingCancellable {
        require(!category.isDefault) { "系統預設分類無法刪除" }
        database.withTransaction {
            val fallback = categoryDao.getFallbackOtherCategory(category.type)
            if (fallback != null) {
                transactionDao.reassignCategory(category.id, fallback.id)
                transactionDao.reassignSplitCategory(category.id, fallback.id)
            }
            categoryDao.delete(category)
        }
        notifyLedgerDataChanged()
    }

    fun observeAllSubcategories(): Flow<List<SubcategoryEntity>> =
        subcategoryDao.observeAll()

    fun observeSubcategories(categoryId: Long): Flow<List<SubcategoryEntity>> =
        subcategoryDao.observeByCategory(categoryId)

    suspend fun addSubcategory(categoryId: Long, name: String): Result<Long> = runCatchingCancellable {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "小分類名稱不可為空" }
        require(categoryDao.getById(categoryId) != null) { "找不到對應的大分類" }
        val duplicate = subcategoryDao.findByCategoryAndName(categoryId, trimmed)
        require(duplicate == null) { "「$trimmed」小分類已存在" }
        val sortOrder = subcategoryDao.countByCategory(categoryId)
        val insertedId = subcategoryDao.insert(
            SubcategoryEntity(
                categoryId = categoryId,
                name = trimmed,
                sortOrder = sortOrder
            )
        )
        notifyLedgerDataChanged()
        insertedId
    }

    suspend fun deleteSubcategory(subcategory: SubcategoryEntity): Result<Unit> = runCatchingCancellable {
        subcategoryDao.delete(subcategory)
        notifyLedgerDataChanged()
    }

    suspend fun autoClassifyUncategorizedFromNotes(): Result<Int> = runCatchingCancellable {
        var updatedCount = 0
        database.withTransaction {
            val pending = transactionDao.getUncategorizedWithNoteOnce()
            if (pending.isEmpty()) return@withTransaction
            val subsByCategory = subcategoryDao.getAllOnce().groupBy { it.categoryId }
            val now = System.currentTimeMillis()
            pending.forEach { tx ->
                val catId = tx.categoryId ?: return@forEach
                val candidates = subsByCategory[catId].orEmpty()
                val match = SubcategoryAutoClassifier.matchFromNote(tx.note, candidates)
                if (match != null) {
                    transactionDao.updateSubcategory(tx.id, match.subcategory.id, now)
                    updatedCount += 1
                }
            }
        }
        if (updatedCount > 0) {
            notifyLedgerDataChanged()
        }
        updatedCount
    }
}
