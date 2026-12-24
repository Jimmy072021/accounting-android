package com.example.accounting.data.repository

import androidx.room.withTransaction
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.data.local.model.RecurringExpenseWithDetails
import com.example.accounting.domain.calculator.RecurringExpenseSchedule
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.YearMonth

/**
 * 固定開支／訂閱費排程與自動入帳之資料存取協作模組。
 */
internal class RecurringExpenseRepositoryHelper(
    private val database: AccountingDatabase,
    private val onLedgerDataChanged: () -> Unit
) {
    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val paymentCardDao = database.paymentCardDao()
    private val recurringExpenseDao = database.recurringExpenseDao()
    private val recurringMutex = Mutex()

    fun observeRecurringExpenses(): Flow<List<RecurringExpenseWithDetails>> =
        recurringExpenseDao.observeAllWithDetails()

    suspend fun saveRecurringExpense(
        id: Long = 0L,
        name: String,
        amount: Long,
        billingDay: Int,
        accountId: Long,
        cardId: Long? = null,
        categoryId: Long?,
        note: String = "",
        isActive: Boolean = true,
        autoRecord: Boolean = true,
        postImmediatelyForCurrentMonth: Boolean = false,
        today: LocalDate = DateAndCurrencyUtils.currentDate()
    ): Result<Long> = runCatchingCancellable {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "請輸入固定開支名稱" }
        require(amount > 0L) { "金額必須大於 0" }
        require(billingDay in 1..31) { "扣款日必須介於 1 至 31 日" }

        val resolvedCard = if (cardId != null) {
            paymentCardDao.getById(cardId) ?: throw IllegalArgumentException("找不到指定的卡片")
        } else {
            null
        }
        val resolvedAccountId = resolvedCard?.linkedAccountId ?: accountId
        val targetAccount = accountDao.getById(resolvedAccountId)
            ?: throw IllegalArgumentException("找不到指定的扣款帳戶")
        require(!targetAccount.isLocked) { "帳戶「${targetAccount.name}」已鎖定不可動用，請先至帳戶頁解鎖" }

        val resolvedCategoryId = categoryId
            ?: categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)?.id
            ?: throw IllegalStateException("找不到支出分類")

        val savedId = recurringMutex.withLock {
            val currentYm = YearMonth.from(today)
            val currentYmInt = currentYm.toYearMonthInt()

            database.withTransaction {
                val existing = if (id != 0L) recurringExpenseDao.getById(id) else null
                val resumedAutoTracking = existing != null && (
                    (!existing.isActive && isActive) ||
                        (!existing.autoRecord && autoRecord)
                    )
                val initialLastPostedYm = when {
                    existing != null && resumedAutoTracking && !postImmediatelyForCurrentMonth ->
                        // D1：從暫停恢復或由手動切回自動入帳時，推進水位線以跳過暫停／手動期間，避免一次補扣整段歷史月份
                        maxOf(existing.lastPostedYearMonth, resumeWatermarkYearMonth(today, billingDay))
                    existing != null -> existing.lastPostedYearMonth
                    postImmediatelyForCurrentMonth -> currentYmInt
                    else -> {
                        val dueThisMonth = RecurringExpenseSchedule.effectiveBillingDate(currentYm, billingDay)
                        if (today.isAfter(dueThisMonth)) currentYmInt else 0
                    }
                }

                val entity = RecurringExpenseEntity(
                    id = id,
                    name = trimmedName,
                    amount = amount,
                    billingDay = billingDay,
                    accountId = resolvedAccountId,
                    cardId = resolvedCard?.id,
                    categoryId = resolvedCategoryId,
                    note = note.trim(),
                    isActive = isActive,
                    autoRecord = autoRecord,
                    lastPostedYearMonth = initialLastPostedYm,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
                val targetId = if (id == 0L) {
                    recurringExpenseDao.insert(entity)
                } else {
                    recurringExpenseDao.update(entity)
                    id
                }

                if (postImmediatelyForCurrentMonth && (existing == null || existing.lastPostedYearMonth < currentYmInt)) {
                    insertRecurringTransactionInternal(
                        entity = entity.copy(id = targetId),
                        targetYearMonth = currentYm,
                        fallbackCategoryId = resolvedCategoryId
                    )
                    recurringExpenseDao.updateLastPostedYearMonth(targetId, currentYmInt)
                }
                targetId
            }
        }
        onLedgerDataChanged()
        savedId
    }

    suspend fun toggleRecurringExpenseActive(
        item: RecurringExpenseEntity,
        today: LocalDate = DateAndCurrencyUtils.currentDate()
    ): Result<Unit> =
        recurringMutex.withLock {
            runCatchingCancellable {
                val latest = recurringExpenseDao.getById(item.id) ?: return@runCatchingCancellable
                val nextActive = !latest.isActive
                // D1：由暫停切回啟用時推進 lastPostedYearMonth，避免自動補記整個暫停期間的扣款
                val nextLastPosted = if (nextActive) {
                    maxOf(latest.lastPostedYearMonth, resumeWatermarkYearMonth(today, latest.billingDay))
                } else {
                    latest.lastPostedYearMonth
                }
                recurringExpenseDao.update(
                    latest.copy(
                        isActive = nextActive,
                        lastPostedYearMonth = nextLastPosted
                    )
                )
                onLedgerDataChanged()
            }
        }

    suspend fun deleteRecurringExpense(item: RecurringExpenseEntity): Result<Unit> = runCatchingCancellable {
        recurringExpenseDao.delete(item)
        onLedgerDataChanged()
    }

    suspend fun postRecurringExpenseForCurrentMonth(item: RecurringExpenseEntity): Result<Long> =
        recurringMutex.withLock {
            runCatchingCancellable {
                val currentYm = DateAndCurrencyUtils.currentYearMonth()
                val currentYmInt = currentYm.toYearMonthInt()
                val latest = recurringExpenseDao.getById(item.id)
                    ?: throw IllegalArgumentException("找不到此固定開支項目")
                require(latest.lastPostedYearMonth < currentYmInt) { "本月已完成入帳，無須重複記帳" }
                val linkedAccount = accountDao.getById(latest.accountId)
                    ?: throw IllegalArgumentException("找不到扣款帳戶")
                require(!linkedAccount.isLocked) { "帳戶「${linkedAccount.name}」已鎖定不可動用，無法扣款" }

                val fallbackCatId = latest.categoryId
                    ?: categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)?.id
                    ?: throw IllegalStateException("找不到支出分類")

                val txId = database.withTransaction {
                    val insertedTxId = insertRecurringTransactionInternal(
                        entity = latest,
                        targetYearMonth = currentYm,
                        fallbackCategoryId = fallbackCatId
                    )
                    recurringExpenseDao.updateLastPostedYearMonth(latest.id, currentYmInt)
                    insertedTxId
                }
                onLedgerDataChanged()
                txId
            }
        }

    suspend fun processDueRecurringExpenses(today: LocalDate = DateAndCurrencyUtils.currentDate()): Result<Int> =
        recurringMutex.withLock {
            runCatchingCancellable {
                val activeItems = recurringExpenseDao.getActiveAutoRecordOnce()
                val dueItems = activeItems.filter { RecurringExpenseSchedule.isDueForAutoPost(it, today) }
                if (dueItems.isEmpty()) return@runCatchingCancellable 0

                val fallbackOtherCatId = categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)?.id

                var postedCount = 0
                database.withTransaction {
                    dueItems.forEach { item ->
                        val latest = recurringExpenseDao.getById(item.id) ?: return@forEach
                        val dueMonths = RecurringExpenseSchedule.dueYearMonthsForAutoPost(latest, today)
                        if (dueMonths.isEmpty()) return@forEach
                        val linkedAccount = accountDao.getById(latest.accountId)
                        if (linkedAccount == null || linkedAccount.isLocked) return@forEach
                        val resolvedCatId = latest.categoryId ?: fallbackOtherCatId ?: return@forEach
                        dueMonths.forEach { ym ->
                            insertRecurringTransactionInternal(
                                entity = latest,
                                targetYearMonth = ym,
                                fallbackCategoryId = resolvedCatId
                            )
                            recurringExpenseDao.updateLastPostedYearMonth(latest.id, ym.toYearMonthInt())
                            postedCount += 1
                        }
                    }
                }
                if (postedCount > 0) {
                    onLedgerDataChanged()
                }
                postedCount
            }
        }

    private suspend fun insertRecurringTransactionInternal(
        entity: RecurringExpenseEntity,
        targetYearMonth: YearMonth,
        fallbackCategoryId: Long
    ): Long {
        val zone = DateAndCurrencyUtils.ACCOUNTING_ZONE_ID
        val billingDate = RecurringExpenseSchedule.effectiveBillingDate(targetYearMonth, entity.billingDay)
        val timestamp = billingDate.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val finalNote = if (entity.note.isBlank()) {
            "[固定開支] ${entity.name}"
        } else {
            "[固定開支] ${entity.name} · ${entity.note}"
        }
        return transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = entity.amount,
                accountId = entity.accountId,
                toAccountId = null,
                categoryId = entity.categoryId ?: fallbackCategoryId,
                cardId = entity.cardId,
                timestamp = timestamp,
                yearMonth = targetYearMonth.toYearMonthInt(),
                note = finalNote,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    /**
     * D1：恢復啟用或切回自動入帳時的水位線計算。
     * - 若本月扣款日已過（today > dueThisMonth）：推進至本月，下期從下個月開始扣款。
     * - 若本月扣款日尚未到或正好為今日（today <= dueThisMonth）：推進至上個月，本月仍可正常於扣款日入帳。
     */
    private fun resumeWatermarkYearMonth(today: LocalDate, billingDay: Int): Int {
        val currentYm = YearMonth.from(today)
        val dueThisMonth = RecurringExpenseSchedule.effectiveBillingDate(currentYm, billingDay)
        return if (today.isAfter(dueThisMonth)) {
            currentYm.toYearMonthInt()
        } else {
            currentYm.minusMonths(1).toYearMonthInt()
        }
    }
}
