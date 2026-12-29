package com.example.accounting.data.repository

import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import kotlin.math.abs

enum class ReconcileMode(val label: String) {
    RECORD_TRANSACTION("補記打平明細"),
    ADJUST_INITIAL_BALANCE("僅調期初餘額")
}

data class ReconcilePlan(
    val currentBalance: Long,
    val targetBalance: Long,
    val difference: Long
) {
    val isBalanced: Boolean
        get() = difference == 0L

    val absoluteDiff: Long
        get() = abs(difference)

    val adjustmentType: TransactionType?
        get() = when {
            difference > 0L -> TransactionType.INCOME
            difference < 0L -> TransactionType.EXPENSE
            else -> null
        }
}

fun calculateReconcilePlan(currentBalance: Long, targetBalance: Long): ReconcilePlan =
    ReconcilePlan(
        currentBalance = currentBalance,
        targetBalance = targetBalance,
        difference = targetBalance - currentBalance
    )

data class AccountSyncReport(
    val regularAccountCount: Int,
    val totalTransactionCount: Int,
    val repairedLegacyTransactions: Int,
    val syncedAt: Long = System.currentTimeMillis()
)

/** 新增／編輯交易表單傳入 Repository 的拆分明細草稿。 */
data class TransactionSplitDraft(
    val id: Long = 0L,
    val categoryId: Long?,
    val subcategoryId: Long? = null,
    val amount: Long,
    val note: String = "",
    val isReimbursable: Boolean = false,
    val counterpartyName: String? = null
)

/** 代墊結清操作回傳結果。 */
data class ReimbursableSettlementResult(
    val splitId: Long,
    val amount: Long,
    val settlementTransactionId: Long?
)

internal fun normalizeLegacyTransaction(
    tx: TransactionEntity,
    validAccountIds: Set<Long>,
    cardsById: Map<Long, PaymentCardEntity>,
    now: Long
): TransactionEntity? {
    val expectedYearMonth = DateAndCurrencyUtils.timestampToYearMonthInt(tx.timestamp)

    var resolvedCardId = tx.cardId
    var resolvedAccountId = tx.accountId
    var resolvedToAccountId = tx.toAccountId
    var resolvedCategoryId = tx.categoryId
    var resolvedSubcategoryId = tx.subcategoryId
    var resolvedDiscountAmount = tx.discountAmount
    var resolvedDiscountLabel = tx.discountLabel
    var resolvedRewardEligible = tx.isRewardEligible

    when (tx.type) {
        TransactionType.EXPENSE -> {
            resolvedToAccountId = null
            if (resolvedCardId != null) {
                val card = cardsById[resolvedCardId]
                if (card == null) {
                    resolvedCardId = null
                    resolvedRewardEligible = true
                } else if (card.linkedAccountId in validAccountIds && resolvedAccountId != card.linkedAccountId) {
                    resolvedAccountId = card.linkedAccountId
                }
            }
            if (resolvedDiscountAmount < 0L) {
                resolvedDiscountAmount = 0L
            }
            if (resolvedDiscountAmount == 0L && resolvedDiscountLabel.isNotEmpty()) {
                resolvedDiscountLabel = ""
            }
        }

        TransactionType.INCOME -> {
            resolvedToAccountId = null
            resolvedCardId = null
            resolvedRewardEligible = true
            resolvedDiscountAmount = 0L
            resolvedDiscountLabel = ""
        }

        TransactionType.TRANSFER -> {
            resolvedCardId = null
            resolvedCategoryId = null
            resolvedSubcategoryId = null
            resolvedRewardEligible = true
            resolvedDiscountAmount = 0L
            resolvedDiscountLabel = ""
        }
    }

    val changed = expectedYearMonth != tx.yearMonth ||
        resolvedCardId != tx.cardId ||
        resolvedAccountId != tx.accountId ||
        resolvedToAccountId != tx.toAccountId ||
        resolvedCategoryId != tx.categoryId ||
        resolvedSubcategoryId != tx.subcategoryId ||
        resolvedDiscountAmount != tx.discountAmount ||
        resolvedDiscountLabel != tx.discountLabel ||
        resolvedRewardEligible != tx.isRewardEligible

    return if (changed) {
        tx.copy(
            yearMonth = expectedYearMonth,
            cardId = resolvedCardId,
            accountId = resolvedAccountId,
            toAccountId = resolvedToAccountId,
            categoryId = resolvedCategoryId,
            subcategoryId = resolvedSubcategoryId,
            discountAmount = resolvedDiscountAmount,
            discountLabel = resolvedDiscountLabel,
            isRewardEligible = resolvedRewardEligible,
            updatedAt = now
        )
    } else {
        null
    }
}
