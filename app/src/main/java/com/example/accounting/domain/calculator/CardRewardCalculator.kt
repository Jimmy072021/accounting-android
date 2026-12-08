package com.example.accounting.domain.calculator

import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.entity.PaymentCardEntity
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 輕量卡片消費投影，供 Room 查詢後在記憶體中精準計算各月份／單筆門檻與花多少給一點回饋。
 */
data class CardExpenseRecord(
    val cardId: Long,
    val yearMonth: Int,
    val amount: Long,
    val isRewardEligible: Boolean
)

/**
 * 單張卡片的回饋結算明細。
 */
data class CardRewardBreakdown(
    val monthlyQualifiedSpend: Long = 0L,
    val monthlyBelowMinTxSpend: Long = 0L,
    val monthlyThresholdShortfall: Long = 0L,
    val isMonthlyThresholdMet: Boolean = true,
    val monthlyRewardExact: Double = 0.0,
    val totalRewardExact: Double = 0.0
)

/**
 * 刷卡回饋計算引擎：
 * 1. 支援「依百分比 (%)」與「每消費 N 元給 M 點／元」（花多少給一點）。
 * 2. 支援「單筆計算」與「整月合併計算」，以及「四捨五入」與「無條件捨去」。
 * 3. 支援「單筆最低門檻」與「當月累計最低門檻」（達門檻全額計／僅超過部分計）。
 */
object CardRewardCalculator {

    fun hasActiveRewardRule(card: PaymentCardEntity): Boolean {
        if (card.rewardType == CardRewardType.NONE) return false
        return when (card.rewardCalcMode) {
            CardRewardCalcMode.PERCENTAGE ->
                card.rewardRatePercent.isFinite() && card.rewardRatePercent > 0.0
            CardRewardCalcMode.SPEND_PER_UNIT ->
                card.rewardSpendUnit > 0L &&
                    card.rewardUnitsPerSpend.isFinite() &&
                    card.rewardUnitsPerSpend > 0.0
        }
    }

    fun calculateForCard(
        card: PaymentCardEntity,
        cardTransactions: List<CardExpenseRecord>,
        currentYearMonth: Int
    ): CardRewardBreakdown {
        val minTx = card.rewardMinTxAmount.coerceAtLeast(0L)
        val minMonthly = card.rewardMinMonthlySpend.coerceAtLeast(0L)

        val currentMonthTxs = cardTransactions.filter { it.yearMonth == currentYearMonth && it.amount > 0L }
        var monthlyQualifiedSpend = 0L
        var monthlyBelowMinTxSpend = 0L
        currentMonthTxs.forEach { tx ->
            if (tx.isRewardEligible) {
                if (minTx > 0L && tx.amount < minTx) {
                    monthlyBelowMinTxSpend += tx.amount
                } else {
                    monthlyQualifiedSpend += tx.amount
                }
            }
        }

        val monthlyShortfall = if (minMonthly > 0L) {
            (minMonthly - monthlyQualifiedSpend).coerceAtLeast(0L)
        } else {
            0L
        }
        val isMonthlyMet = minMonthly <= 0L || monthlyQualifiedSpend >= minMonthly

        if (!hasActiveRewardRule(card)) {
            return CardRewardBreakdown(
                monthlyQualifiedSpend = monthlyQualifiedSpend,
                monthlyBelowMinTxSpend = monthlyBelowMinTxSpend,
                monthlyThresholdShortfall = monthlyShortfall,
                isMonthlyThresholdMet = isMonthlyMet,
                monthlyRewardExact = 0.0,
                totalRewardExact = 0.0
            )
        }

        val monthlyReward = calculateMonthReward(card, currentMonthTxs)
        val totalReward = cardTransactions
            .filter { it.amount > 0L }
            .groupBy { it.yearMonth }
            .values
            .sumOf { monthTxs -> calculateMonthReward(card, monthTxs) }

        return CardRewardBreakdown(
            monthlyQualifiedSpend = monthlyQualifiedSpend,
            monthlyBelowMinTxSpend = monthlyBelowMinTxSpend,
            monthlyThresholdShortfall = monthlyShortfall,
            isMonthlyThresholdMet = isMonthlyMet,
            monthlyRewardExact = monthlyReward,
            totalRewardExact = totalReward
        )
    }

    /**
     * 計算單一月份的卡片精準回饋（整合商家排除、單筆/當月門檻、單筆/整月計算基準、四捨五入/無條件捨去）。
     */
    fun calculateMonthReward(
        card: PaymentCardEntity,
        monthTransactions: List<CardExpenseRecord>
    ): Double {
        if (!hasActiveRewardRule(card)) return 0.0
        val minTx = card.rewardMinTxAmount.coerceAtLeast(0L)
        val minMonthly = card.rewardMinMonthlySpend.coerceAtLeast(0L)
        val isExcessOnly = card.rewardThresholdMode == CardRewardThresholdMode.EXCESS_ONLY
        val isPerTx = card.rewardBasis == CardRewardBasis.PER_TRANSACTION

        val qualifiedTxs = monthTransactions.filter { tx ->
            tx.isRewardEligible && tx.amount > 0L && (minTx <= 0L || tx.amount >= minTx)
        }
        if (qualifiedTxs.isEmpty()) return 0.0

        val totalRawQualified = qualifiedTxs.sumOf { it.amount }
        if (minMonthly > 0L && totalRawQualified < minMonthly) {
            return 0.0
        }

        fun txEffectiveBase(tx: CardExpenseRecord): Long =
            if (minTx > 0L && isExcessOnly) {
                (tx.amount - minTx).coerceAtLeast(0L)
            } else {
                tx.amount
            }

        return when (card.rewardCalcMode) {
            CardRewardCalcMode.PERCENTAGE -> {
                if (isPerTx && !(minMonthly > 0L && isExcessOnly)) {
                    // 單筆計算：每筆消費單獨以 BigDecimal 乘以百分比並依規則進位／捨去後加總
                    qualifiedTxs.sumOf { tx ->
                        val rawBd = calculatePercentageRewardDecimal(txEffectiveBase(tx), card.rewardRatePercent)
                        applyRounding(rawBd, card.rewardRounding)
                    }
                } else {
                    // 整月計算（或月門檻僅計超額部分）：加總當月合格消費後以 BigDecimal 精確計算
                    val perTxSum = qualifiedTxs.sumOf { txEffectiveBase(it) }
                    val finalBase = if (minMonthly > 0L && isExcessOnly) {
                        (perTxSum - minMonthly).coerceAtLeast(0L)
                    } else {
                        perTxSum
                    }
                    val rawBd = calculatePercentageRewardDecimal(finalBase, card.rewardRatePercent)
                    if (card.rewardRounding == CardRewardRounding.FLOOR) {
                        rawBd.setScale(0, RoundingMode.FLOOR).toDouble()
                    } else {
                        rawBd.toDouble()
                    }
                }
            }

            CardRewardCalcMode.SPEND_PER_UNIT -> {
                val spendUnit = card.rewardSpendUnit
                val unitsPerSpend = card.rewardUnitsPerSpend
                if (spendUnit <= 0L || !unitsPerSpend.isFinite() || unitsPerSpend <= 0.0) {
                    0.0
                } else if (isPerTx && !(minMonthly > 0L && isExcessOnly)) {
                    // 單筆滿額給點：每筆各自無條件捨去後加總，不跨筆合併
                    qualifiedTxs.sumOf { tx ->
                        calculateSpendPerUnitReward(txEffectiveBase(tx), spendUnit, unitsPerSpend)
                    }
                } else {
                    // 整月合併給點（或月門檻僅計超額）：整月消費加總後再除以單位金額
                    val perTxSum = qualifiedTxs.sumOf { txEffectiveBase(it) }
                    val finalBase = if (minMonthly > 0L && isExcessOnly) {
                        (perTxSum - minMonthly).coerceAtLeast(0L)
                    } else {
                        perTxSum
                    }
                    calculateSpendPerUnitReward(finalBase, spendUnit, unitsPerSpend)
                }
            }
        }
    }

    /**
     * 供設定對話框或單筆試算使用：模擬單筆刷 `sampleAmount` 元可獲得多少回饋。
     */
    fun estimateSampleReward(
        card: PaymentCardEntity,
        sampleAmount: Long
    ): Double {
        if (sampleAmount <= 0L || !hasActiveRewardRule(card)) return 0.0
        val sampleTx = CardExpenseRecord(
            cardId = card.id,
            yearMonth = 0,
            amount = sampleAmount,
            isRewardEligible = true
        )
        return calculateMonthReward(card, listOf(sampleTx))
    }

    /**
     * 當缺乏逐筆明細（如純統計單元測試）時的回退計算。
     */
    fun calculateAggregateFallback(
        card: PaymentCardEntity,
        eligibleSpent: Long
    ): Double {
        if (eligibleSpent <= 0L || !hasActiveRewardRule(card)) return 0.0
        val minMonthly = card.rewardMinMonthlySpend.coerceAtLeast(0L)
        if (minMonthly > 0L && eligibleSpent < minMonthly) return 0.0

        val effectiveBase = if (minMonthly > 0L && card.rewardThresholdMode == CardRewardThresholdMode.EXCESS_ONLY) {
            (eligibleSpent - minMonthly).coerceAtLeast(0L)
        } else {
            eligibleSpent
        }

        return when (card.rewardCalcMode) {
            CardRewardCalcMode.PERCENTAGE -> {
                val rawBd = calculatePercentageRewardDecimal(effectiveBase, card.rewardRatePercent)
                if (card.rewardRounding == CardRewardRounding.FLOOR) {
                    rawBd.setScale(0, RoundingMode.FLOOR).toDouble()
                } else {
                    rawBd.toDouble()
                }
            }
            CardRewardCalcMode.SPEND_PER_UNIT ->
                calculateSpendPerUnitReward(effectiveBase, card.rewardSpendUnit, card.rewardUnitsPerSpend)
        }
    }

    fun calculatePercentageReward(amount: Long, ratePercent: Double): Double =
        calculatePercentageRewardDecimal(amount, ratePercent).toDouble()

    internal fun calculatePercentageRewardDecimal(amount: Long, ratePercent: Double): BigDecimal {
        if (amount <= 0L || !ratePercent.isFinite() || ratePercent <= 0.0) return BigDecimal.ZERO
        return BigDecimal.valueOf(amount)
            .multiply(BigDecimal.valueOf(ratePercent))
            .movePointLeft(2)
    }

    fun calculateSpendPerUnitReward(
        amount: Long,
        spendUnit: Long,
        unitsPerSpend: Double
    ): Double {
        if (amount <= 0L || spendUnit <= 0L || !unitsPerSpend.isFinite() || unitsPerSpend <= 0.0) return 0.0
        val steps = amount / spendUnit
        if (steps <= 0L) return 0.0
        return BigDecimal.valueOf(steps)
            .multiply(BigDecimal.valueOf(unitsPerSpend))
            .toDouble()
    }

    private fun applyRounding(value: BigDecimal, rounding: CardRewardRounding): Double {
        if (value <= BigDecimal.ZERO) return 0.0
        return when (rounding) {
            CardRewardRounding.ROUND -> value.setScale(0, RoundingMode.HALF_UP).toDouble()
            CardRewardRounding.FLOOR -> value.setScale(0, RoundingMode.FLOOR).toDouble()
        }
    }
}
