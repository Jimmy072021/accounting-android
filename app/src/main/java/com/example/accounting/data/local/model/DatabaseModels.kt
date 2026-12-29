package com.example.accounting.data.local.model

import androidx.room.Embedded
import androidx.room.Relation
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.data.local.entity.TransactionSplitEntity
import com.example.accounting.domain.calculator.CardRewardBreakdown
import com.example.accounting.domain.calculator.CardRewardCalculator
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

data class AccountWithBalance(
    @Embedded val account: AccountEntity,
    val currentBalance: Long,
    val transactionCount: Int
)

/** Room 原始查詢結果 DTO，再由 Repository 結合逐筆明細套用回饋門檻與滿額給點計算。 */
data class PaymentCardRawStats(
    @Embedded val card: PaymentCardEntity,
    val linkedAccountName: String,
    val linkedAccountBalance: Long,
    val monthlySpent: Long,
    val totalSpent: Long,
    val transactionCount: Int,
    val monthlyRewardEligibleSpent: Long = monthlySpent,
    val totalRewardEligibleSpent: Long = totalSpent
)

data class PaymentCardWithStats(
    val card: PaymentCardEntity,
    val linkedAccountName: String,
    val linkedAccountBalance: Long,
    val monthlySpent: Long,
    val totalSpent: Long,
    val transactionCount: Int,
    val monthlyRewardEligibleSpent: Long = monthlySpent,
    val totalRewardEligibleSpent: Long = totalSpent,
    val rewardBreakdown: CardRewardBreakdown? = null
) {
    /** 信用卡已使用額度（未繳金額）；簽帳金融卡不適用額度制回傳 0。 */
    val usedCreditLimit: Long
        get() = if (card.cardType == CardType.CREDIT) {
            (-linkedAccountBalance).coerceAtLeast(0L)
        } else {
            0L
        }

    /** 信用卡剩餘可用額度（若超刷可能為負值）。 */
    val remainingCreditLimit: Long
        get() = if (card.cardType == CardType.CREDIT) {
            card.creditLimit - usedCreditLimit
        } else {
            0L
        }

    val isOverCreditLimit: Boolean
        get() = card.cardType == CardType.CREDIT && card.creditLimit > 0L && usedCreditLimit > card.creditLimit

    val creditUsageProgress: Float
        get() = if (card.cardType == CardType.CREDIT && card.creditLimit > 0L) {
            (usedCreditLimit.toFloat() / card.creditLimit.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val hasReward: Boolean
        get() = CardRewardCalculator.hasActiveRewardRule(card)

    val hasThresholdRule: Boolean
        get() = card.rewardMinTxAmount > 0L || card.rewardMinMonthlySpend > 0L

    val effectiveRewardLabel: String
        get() = card.rewardName.trim().ifBlank {
            when (card.rewardType) {
                CardRewardType.CASHBACK -> "現金回饋"
                CardRewardType.POINTS -> "點數"
                CardRewardType.NONE -> ""
            }
        }

    val monthlyExcludedFromRewardSpent: Long
        get() = (monthlySpent - monthlyRewardEligibleSpent).coerceAtLeast(0L)

    val totalExcludedFromRewardSpent: Long
        get() = (totalSpent - totalRewardEligibleSpent).coerceAtLeast(0L)

    val monthlyBelowMinTxSpent: Long
        get() = rewardBreakdown?.monthlyBelowMinTxSpend ?: 0L

    val monthlyQualifiedSpend: Long
        get() = rewardBreakdown?.monthlyQualifiedSpend ?: monthlyRewardEligibleSpent

    val monthlyThresholdShortfall: Long
        get() = rewardBreakdown?.monthlyThresholdShortfall
            ?: if (card.rewardMinMonthlySpend > 0L) {
                (card.rewardMinMonthlySpend - monthlyRewardEligibleSpent).coerceAtLeast(0L)
            } else {
                0L
            }

    val isMonthlyThresholdMet: Boolean
        get() = rewardBreakdown?.isMonthlyThresholdMet
            ?: (card.rewardMinMonthlySpend <= 0L || monthlyRewardEligibleSpent >= card.rewardMinMonthlySpend)

    val monthlyRewardExact: Double
        get() = rewardBreakdown?.monthlyRewardExact
            ?: CardRewardCalculator.calculateAggregateFallback(card, monthlyRewardEligibleSpent)

    val totalRewardExact: Double
        get() = rewardBreakdown?.totalRewardExact
            ?: CardRewardCalculator.calculateAggregateFallback(card, totalRewardEligibleSpent)

    val monthlyRewardAmount: Long
        get() = monthlyRewardExact.roundToLong()

    val totalRewardAmount: Long
        get() = totalRewardExact.roundToLong()

    fun formatMonthlyReward(): String =
        formatCardReward(monthlyRewardExact, card.rewardType, card.rewardName)

    fun formatTotalReward(): String =
        formatCardReward(totalRewardExact, card.rewardType, card.rewardName)

    fun formatRewardBadge(): String {
        if (!hasReward) return ""
        return when (card.rewardCalcMode) {
            CardRewardCalcMode.PERCENTAGE -> {
                val rateText = formatRewardRate(card.rewardRatePercent)
                "$rateText% $effectiveRewardLabel"
            }
            CardRewardCalcMode.SPEND_PER_UNIT -> {
                val spendStr = NumberFormat.getNumberInstance(Locale.US).format(card.rewardSpendUnit)
                val unitStr = formatRewardRate(card.rewardUnitsPerSpend)
                val suffix = if (card.rewardType == CardRewardType.CASHBACK) {
                    "元"
                } else {
                    card.rewardName.trim().ifBlank { "點" }
                }
                "每$$spendStr→$unitStr $suffix"
            }
        }
    }

    fun formatThresholdSummary(): String {
        if (!hasThresholdRule) return ""
        val nf = NumberFormat.getNumberInstance(Locale.US)
        val parts = buildList {
            if (card.rewardMinTxAmount > 0L) {
                add("單筆滿 NT$${nf.format(card.rewardMinTxAmount)}")
            }
            if (card.rewardMinMonthlySpend > 0L) {
                add("月滿 NT$${nf.format(card.rewardMinMonthlySpend)}")
            }
        }
        val modeLabel = if (card.rewardThresholdMode == CardRewardThresholdMode.EXCESS_ONLY) {
            "僅超額計"
        } else {
            "達標全額計"
        }
        return "${parts.joinToString(" · ")}（$modeLabel）"
    }

    fun formatBasisBadge(): String {
        if (!hasReward) return ""
        return when (card.rewardBasis) {
            CardRewardBasis.PER_TRANSACTION -> when {
                card.rewardCalcMode == CardRewardCalcMode.SPEND_PER_UNIT -> "單筆滿額"
                card.rewardRounding == CardRewardRounding.FLOOR -> "單筆捨去"
                else -> "單筆四捨五入"
            }
            CardRewardBasis.MONTHLY_TOTAL -> when {
                card.rewardCalcMode == CardRewardCalcMode.SPEND_PER_UNIT -> "整月累計"
                card.rewardRounding == CardRewardRounding.FLOOR -> "整月捨去"
                else -> "整月計算"
            }
        }
    }
}

fun calculateCardRewardExact(
    spentAmount: Long,
    rewardType: CardRewardType,
    rewardRatePercent: Double
): Double {
    if (rewardType == CardRewardType.NONE ||
        !rewardRatePercent.isFinite() ||
        rewardRatePercent <= 0.0 ||
        spentAmount <= 0L
    ) {
        return 0.0
    }
    return (spentAmount.toDouble() * rewardRatePercent) / 100.0
}

fun formatRewardRate(ratePercent: Double): String {
    if (!ratePercent.isFinite() || ratePercent <= 0.0) return "0"
    return if (ratePercent % 1.0 == 0.0) {
        ratePercent.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", ratePercent).trimEnd('0').trimEnd('.')
    }
}

fun formatCardReward(
    exactReward: Double,
    rewardType: CardRewardType,
    rewardName: String = ""
): String {
    if (rewardType == CardRewardType.NONE || !exactReward.isFinite() || exactReward <= 0.0) {
        return when (rewardType) {
            CardRewardType.CASHBACK -> "NT$0"
            CardRewardType.POINTS -> {
                val unit = rewardName.trim().ifBlank { "點" }
                "0 $unit"
            }
            CardRewardType.NONE -> "0"
        }
    }
    val rounded = exactReward.roundToLong()
    val numberText = if (rounded == 0L && exactReward > 0.0) {
        String.format(Locale.US, "%.1f", exactReward)
    } else {
        NumberFormat.getNumberInstance(Locale.US).format(rounded)
    }
    return if (rewardType == CardRewardType.CASHBACK) {
        "NT$$numberText"
    } else {
        val unit = rewardName.trim().ifBlank { "點" }
        "$numberText $unit"
    }
}

data class CardPortfolioSummary(
    val cards: List<PaymentCardWithStats> = emptyList(),
    val totalMonthlySpent: Long = 0L,
    val totalAccumulatedSpent: Long = 0L,
    val totalCreditLimit: Long = 0L,
    val totalCreditUsed: Long = 0L
) {
    val creditCardCount: Int
        get() = cards.count { it.card.cardType == CardType.CREDIT }

    val debitCardCount: Int
        get() = cards.count { it.card.cardType == CardType.DEBIT }

    val hasAnyRewardCards: Boolean
        get() = cards.any { it.hasReward }

    val totalMonthlyCashback: Long
        get() = cards
            .filter { it.hasReward && it.card.rewardType == CardRewardType.CASHBACK }
            .sumOf { it.monthlyRewardAmount }

    val totalAccumulatedCashback: Long
        get() = cards
            .filter { it.hasReward && it.card.rewardType == CardRewardType.CASHBACK }
            .sumOf { it.totalRewardAmount }

    val totalMonthlyPoints: Long
        get() = cards
            .filter { it.hasReward && it.card.rewardType == CardRewardType.POINTS }
            .sumOf { it.monthlyRewardAmount }

    val totalAccumulatedPoints: Long
        get() = cards
            .filter { it.hasReward && it.card.rewardType == CardRewardType.POINTS }
            .sumOf { it.totalRewardAmount }

    val hasCashbackCards: Boolean
        get() = cards.any { it.hasReward && it.card.rewardType == CardRewardType.CASHBACK }

    val hasPointsCards: Boolean
        get() = cards.any { it.hasReward && it.card.rewardType == CardRewardType.POINTS }

    val rewardCards: List<PaymentCardWithStats>
        get() = cards.filter { it.hasReward }

    val pointsGroups: List<RewardPointsGroupSummary>
        get() = cards
            .filter { it.hasReward && it.card.rewardType == CardRewardType.POINTS }
            .groupBy { it.effectiveRewardLabel }
            .map { (name, groupCards) ->
                RewardPointsGroupSummary(
                    rewardName = name,
                    monthlyPoints = groupCards.sumOf { it.monthlyRewardAmount },
                    totalPoints = groupCards.sumOf { it.totalRewardAmount },
                    cardCount = groupCards.size
                )
            }
            .sortedByDescending { it.totalPoints }
}

data class RewardPointsGroupSummary(
    val rewardName: String,
    val monthlyPoints: Long,
    val totalPoints: Long,
    val cardCount: Int,
    val manualEntryCount: Int = 0
)

data class DiscountSavingsSummary(
    val monthlyDiscountSaved: Long = 0L,
    val totalDiscountSaved: Long = 0L
)

/**
 * 「回饋」專區整合總覽：自動合併「卡片刷卡回饋」與「使用者手動增減回饋」。
 */
data class RewardHubSummary(
    val cardPortfolio: CardPortfolioSummary = CardPortfolioSummary(),
    val manualRewards: List<ManualRewardEntity> = emptyList(),
    val discountSavings: DiscountSavingsSummary = DiscountSavingsSummary(),
    val currentYearMonth: Int = 0
) {
    val manualMonthlyCashback: Long
        get() = manualRewards
            .filter { it.rewardType == CardRewardType.CASHBACK && it.yearMonth == currentYearMonth }
            .sumOf { it.amount }

    val manualTotalCashback: Long
        get() = manualRewards
            .filter { it.rewardType == CardRewardType.CASHBACK }
            .sumOf { it.amount }

    val manualMonthlyPoints: Long
        get() = manualRewards
            .filter { it.rewardType == CardRewardType.POINTS && it.yearMonth == currentYearMonth }
            .sumOf { it.amount }

    val manualTotalPoints: Long
        get() = manualRewards
            .filter { it.rewardType == CardRewardType.POINTS }
            .sumOf { it.amount }

    val hasAnyCashback: Boolean
        get() = cardPortfolio.hasCashbackCards ||
            manualRewards.any { it.rewardType == CardRewardType.CASHBACK }

    val hasAnyPoints: Boolean
        get() = cardPortfolio.hasPointsCards ||
            manualRewards.any { it.rewardType == CardRewardType.POINTS }

    val hasAnyRewards: Boolean
        get() = cardPortfolio.hasAnyRewardCards || manualRewards.isNotEmpty()

    val monthlyCashbackTotal: Long
        get() = cardPortfolio.totalMonthlyCashback + manualMonthlyCashback

    val totalCashbackTotal: Long
        get() = cardPortfolio.totalAccumulatedCashback + manualTotalCashback

    val monthlyPointsTotal: Long
        get() = cardPortfolio.totalMonthlyPoints + manualMonthlyPoints

    val totalPointsTotal: Long
        get() = cardPortfolio.totalAccumulatedPoints + manualTotalPoints

    /** 依點數名稱整合卡片自動計算與手動增減的總點數（如 LINE POINTS、小樹點、OPENPOINT）。 */
    val mergedPointsGroups: List<RewardPointsGroupSummary>
        get() {
            val cardPointsByName = cardPortfolio.cards
                .filter { it.hasReward && it.card.rewardType == CardRewardType.POINTS }
                .groupBy { it.effectiveRewardLabel }
            val manualPointsByName = manualRewards
                .filter { it.rewardType == CardRewardType.POINTS }
                .groupBy { it.effectiveRewardLabel }

            val allNames = (cardPointsByName.keys + manualPointsByName.keys).distinct()
            return allNames.map { name ->
                val cards = cardPointsByName[name].orEmpty()
                val manuals = manualPointsByName[name].orEmpty()
                val monthly = cards.sumOf { it.monthlyRewardAmount } +
                    manuals.filter { it.yearMonth == currentYearMonth }.sumOf { it.amount }
                val total = cards.sumOf { it.totalRewardAmount } +
                    manuals.sumOf { it.amount }
                RewardPointsGroupSummary(
                    rewardName = name,
                    monthlyPoints = monthly,
                    totalPoints = total,
                    cardCount = cards.size,
                    manualEntryCount = manuals.size
                )
            }.sortedByDescending { it.totalPoints }
        }
}

data class TransactionWithDetails(
    @Embedded val transaction: TransactionEntity,
    @Relation(parentColumn = "accountId", entityColumn = "id")
    val account: AccountEntity,
    @Relation(parentColumn = "toAccountId", entityColumn = "id")
    val toAccount: AccountEntity?,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: CategoryEntity?,
    @Relation(parentColumn = "subcategoryId", entityColumn = "id")
    val subcategory: SubcategoryEntity? = null,
    @Relation(parentColumn = "cardId", entityColumn = "id")
    val card: PaymentCardEntity? = null,
    @Relation(parentColumn = "id", entityColumn = "parentTransactionId")
    val splits: List<TransactionSplitEntity> = emptyList()
) {
    val orderedSplits: List<TransactionSplitEntity>
        get() = splits.sortedWith(compareBy<TransactionSplitEntity> { it.sortOrder }.thenBy { it.id })

    val isSplit: Boolean
        get() = splits.isNotEmpty()

    val splitCount: Int
        get() = splits.size

    val reimbursableAmount: Long
        get() = splits.filter { it.isReimbursable }.sumOf { it.amount }

    val pendingReimbursableAmount: Long
        get() = splits.filter { it.isReimbursable && !it.isSettled }.sumOf { it.amount }

    val settledReimbursableAmount: Long
        get() = splits.filter { it.isReimbursable && it.isSettled }.sumOf { it.amount }

    val hasSettledSplits: Boolean
        get() = splits.any { it.isSettled }

    /** 個人實際消費額（扣除應收代墊金額；非拆分交易維持原實付金額）。 */
    val personalExpenseAmount: Long
        get() = (transaction.amount - reimbursableAmount).coerceAtLeast(0L)
}

/** 代墊追蹤清單項目：整合拆分明細與母筆交易、分類資訊。 */
data class ReimbursableSplitWithParent(
    @Embedded val split: TransactionSplitEntity,
    @Relation(parentColumn = "parentTransactionId", entityColumn = "id")
    val parentTransaction: TransactionEntity,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: CategoryEntity? = null,
    @Relation(parentColumn = "subcategoryId", entityColumn = "id")
    val subcategory: SubcategoryEntity? = null
)

data class MonthlyAggregate(
    val totalIncome: Long = 0L,
    val livingAllowanceIncome: Long = 0L,
    val otherIncome: Long = 0L,
    val totalExpense: Long = 0L
)

data class CategoryExpenseSummary(
    val categoryId: Long,
    val categoryName: String,
    val iconKey: String,
    val colorHex: Long,
    val totalAmount: Long
)
