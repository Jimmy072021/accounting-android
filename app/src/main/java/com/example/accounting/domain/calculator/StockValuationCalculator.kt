package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.StockHoldingEntity
import java.math.BigDecimal
import java.math.RoundingMode

data class StockHoldingValuation(
    val holding: StockHoldingEntity,
    val marketValueOriginal: Double,
    val marketValueTwd: Long,
    val costBasisTwd: Long,
    val hasCostBasis: Boolean,
    val estimatedSellFeeTwd: Long = 0L,
    val estimatedSellTaxTwd: Long = 0L,
    val marketValueAdjustmentTwd: Long = 0L,
    val pnlAdjustmentTwd: Long = 0L,
    val unrealizedPnlTwd: Long,
    val unrealizedPnlPercent: Double,
    val dailyChange: Double,
    val dailyChangePercent: Double,
    val dailyPnlTwd: Long = 0L,
    val hasDailyChange: Boolean = false,
    val allocationPercent: Double = 0.0
) {
    val estimatedSellCostTwd: Long
        get() = estimatedSellFeeTwd + estimatedSellTaxTwd
}

data class StockPortfolioSummary(
    val items: List<StockHoldingValuation> = emptyList(),
    val totalMarketValueTwd: Long = 0L,
    val totalCostBasisTwd: Long = 0L,
    val totalEstimatedSellCostTwd: Long = 0L,
    val totalUnrealizedPnlTwd: Long = 0L,
    val totalUnrealizedPnlPercent: Double = 0.0,
    val totalDailyPnlTwd: Long = 0L,
    val totalDailyChangePercent: Double = 0.0,
    val hasAnyCostBasis: Boolean = false,
    val hasAnyDailyChange: Boolean = false,
    val latestUpdatedAt: Long = 0L
) {
    val largestHolding: StockHoldingValuation?
        get() = items.maxByOrNull { it.marketValueTwd }?.takeIf { it.marketValueTwd > 0L }
}

object StockValuationCalculator {

    const val TAIWAN_BROKER_FEE_RATE = 0.001425 // 台股法定券商手續費率 0.1425%
    const val TAIWAN_ETF_TAX_RATE = 0.001       // 台股 ETF 賣出證交稅 0.1%
    const val TAIWAN_STOCK_TAX_RATE = 0.003     // 台股一般個股賣出證交稅 0.3%
    const val TAIWAN_MIN_SELL_FEE_TWD = 1L      // 零股／電子下單最低手續費 NT$1

    private val TAIWAN_BROKER_FEE_RATE_BD = BigDecimal("0.001425")
    private val TAIWAN_ETF_TAX_RATE_BD = BigDecimal("0.001")
    private val TAIWAN_STOCK_TAX_RATE_BD = BigDecimal("0.003")

    /**
     * 判斷是否為台股 ETF／ETN（代碼以 00 開頭，如 0050、0056、00878、00981A、00679B）。
     */
    fun isTaiwanEtf(symbol: String): Boolean {
        val base = symbol.trim().uppercase().substringBefore(".")
        return base.startsWith("00") && base.length >= 4
    }

    /**
     * 判斷是否為台股債券 ETF（以 00 開頭且尾碼為 B，如 00679B、00687B，依現行法規免徵證交稅）。
     */
    fun isTaiwanBondEtf(symbol: String): Boolean {
        val base = symbol.trim().uppercase().substringBefore(".")
        return isTaiwanEtf(base) && base.endsWith("B")
    }

    /**
     * 對齊台灣券商 App 的未實現損益算法：預估賣出時會扣除的「賣出手續費」與「證券交易稅」。
     * 採十進位 BigDecimal 無條件捨去，避免二進位浮點數誤差導致稅費少計 1 元。
     * 非台幣持股（例如美股）回傳 (0L, 0L)。
     */
    fun estimateTaiwanSellCosts(
        symbol: String,
        currency: String,
        marketValueTwd: Long
    ): Pair<Long, Long> {
        if (!currency.equals("TWD", ignoreCase = true) || marketValueTwd <= 0L) {
            return 0L to 0L
        }
        val marketValueBd = BigDecimal.valueOf(marketValueTwd)
        val sellFee = maxOf(
            TAIWAN_MIN_SELL_FEE_TWD,
            marketValueBd.multiply(TAIWAN_BROKER_FEE_RATE_BD)
                .setScale(0, RoundingMode.FLOOR)
                .toLong()
        )
        val taxRateBd = when {
            isTaiwanBondEtf(symbol) -> BigDecimal.ZERO
            isTaiwanEtf(symbol) -> TAIWAN_ETF_TAX_RATE_BD
            else -> TAIWAN_STOCK_TAX_RATE_BD
        }
        val sellTax = marketValueBd.multiply(taxRateBd)
            .setScale(0, RoundingMode.FLOOR)
            .toLong()
        return sellFee to sellTax
    }

    /**
     * 依使用者輸入的「總成本」與「持有股數」反推每股平均成本（保留完整 Double 精度，避免反算總成本產生誤差）。
     */
    fun calculateAverageCostFromTotalCost(totalCost: Double, shares: Double): Double {
        if (!totalCost.isFinite() || !shares.isFinite() || totalCost <= 0.0 || shares <= 0.0) {
            return 0.0
        }
        return totalCost / shares
    }

    /**
     * 依「每股平均成本」與「持有股數」換算總成本。
     */
    fun calculateTotalCostFromAverageCost(averageCost: Double, shares: Double): Double {
        if (!averageCost.isFinite() || !shares.isFinite() || averageCost <= 0.0 || shares <= 0.0) {
            return 0.0
        }
        return averageCost * shares
    }

    /**
     * 依使用者輸入的「券商目前顯示市值」與系統原始市值，反推應保存的市值校準微調值。
     */
    fun calculateMarketValueAdjustment(targetBrokerageMarketValueTwd: Long, rawMarketValueTwd: Long): Long =
        targetBrokerageMarketValueTwd - rawMarketValueTwd

    /**
     * 依使用者輸入的「券商目前累積損益」與系統原始試算損益，反推應保存的券商校準微調值。
     */
    fun calculatePnlAdjustment(targetBrokeragePnlTwd: Long, rawUnrealizedPnlTwd: Long): Long =
        targetBrokeragePnlTwd - rawUnrealizedPnlTwd

    fun evaluate(holding: StockHoldingEntity): StockHoldingValuation {
        val shares = holding.shares.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val lastPrice = holding.lastPrice.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val avgCost = holding.averageCost.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val prevClose = holding.previousClose.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val rate = holding.exchangeRateToTwd.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val isTwd = holding.currency.equals("TWD", ignoreCase = true)

        val sharesBd = BigDecimal.valueOf(shares)
        val lastPriceBd = BigDecimal.valueOf(lastPrice)
        val rateBd = BigDecimal.valueOf(rate)

        val exactMarketValueOriginal = sharesBd.multiply(lastPriceBd)
        val marketValueOriginal = exactMarketValueOriginal.toDouble()
        val exactMarketValueTwd = exactMarketValueOriginal.multiply(rateBd)

        // 台股券商市值採十進位無條件捨去至整數元（避免 Double 浮點數 xxx.9999999999995 造成少算 1 元）；
        // 外幣持股換算台幣則採四捨五入
        val rawMarketValueTwd = if (isTwd) {
            exactMarketValueTwd.setScale(0, RoundingMode.FLOOR).toLong()
        } else {
            exactMarketValueTwd.setScale(0, RoundingMode.HALF_UP).toLong()
        }
        val appliedMarketValueAdjustmentTwd = if (shares > 0.0 && lastPrice > 0.0) {
            holding.marketValueAdjustmentTwd
        } else {
            0L
        }
        val marketValueTwd = (rawMarketValueTwd + appliedMarketValueAdjustmentTwd).coerceAtLeast(0L)

        val sellCosts = estimateTaiwanSellCosts(
            symbol = holding.symbol.ifBlank { holding.resolvedSymbol },
            currency = holding.currency,
            marketValueTwd = marketValueTwd
        )
        val sellFeeTwd = sellCosts.first
        val sellTaxTwd = sellCosts.second
        val sellCostTwd = sellFeeTwd + sellTaxTwd

        // 僅在「同時具有有效平均成本與有效現價」時才計算未實現損益，避免離線尚無現價時誤顯示 -100% 虧損
        val hasValidCostComparison = avgCost > 0.0 && lastPrice > 0.0
        val costBasisTwd = if (avgCost > 0.0) {
            sharesBd.multiply(BigDecimal.valueOf(avgCost))
                .multiply(rateBd)
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()
        } else {
            0L
        }
        val rawUnrealizedPnlTwd = if (hasValidCostComparison) {
            marketValueTwd - sellCostTwd - costBasisTwd
        } else {
            0L
        }
        val appliedAdjustmentTwd = if (hasValidCostComparison) holding.pnlAdjustmentTwd else 0L
        val unrealizedPnlTwd = rawUnrealizedPnlTwd + appliedAdjustmentTwd
        val unrealizedPnlPercent = if (hasValidCostComparison) {
            if (costBasisTwd > 0L) {
                (unrealizedPnlTwd.toDouble() / costBasisTwd.toDouble()) * 100.0
            } else {
                ((lastPrice - avgCost) / avgCost) * 100.0
            }
        } else {
            0.0
        }

        val hasPrevClose = prevClose > 0.0 && lastPrice > 0.0
        val dailyChangeBd = if (hasPrevClose) {
            lastPriceBd.subtract(BigDecimal.valueOf(prevClose))
        } else {
            BigDecimal.ZERO
        }
        val dailyChange = dailyChangeBd.toDouble()
        val dailyChangePercent = if (hasPrevClose) {
            (dailyChange / prevClose) * 100.0
        } else {
            0.0
        }
        val dailyPnlTwd = if (hasPrevClose && shares > 0.0) {
            dailyChangeBd.multiply(sharesBd)
                .multiply(rateBd)
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()
        } else {
            0L
        }

        return StockHoldingValuation(
            holding = holding,
            marketValueOriginal = marketValueOriginal,
            marketValueTwd = marketValueTwd,
            costBasisTwd = costBasisTwd,
            hasCostBasis = hasValidCostComparison,
            estimatedSellFeeTwd = sellFeeTwd,
            estimatedSellTaxTwd = sellTaxTwd,
            marketValueAdjustmentTwd = appliedMarketValueAdjustmentTwd,
            pnlAdjustmentTwd = appliedAdjustmentTwd,
            unrealizedPnlTwd = unrealizedPnlTwd,
            unrealizedPnlPercent = unrealizedPnlPercent,
            dailyChange = dailyChange,
            dailyChangePercent = dailyChangePercent,
            dailyPnlTwd = dailyPnlTwd,
            hasDailyChange = hasPrevClose
        )
    }

    fun summarize(holdings: List<StockHoldingEntity>): StockPortfolioSummary {
        val rawEvaluated = holdings.map { evaluate(it) }
        val totalMarketValue = rawEvaluated.sumOf { it.marketValueTwd }
        val evaluated = rawEvaluated.map { item ->
            val pct = if (totalMarketValue > 0L && item.marketValueTwd > 0L) {
                (item.marketValueTwd.toDouble() / totalMarketValue.toDouble()) * 100.0
            } else {
                0.0
            }
            item.copy(allocationPercent = pct)
        }
        val withCost = evaluated.filter { it.hasCostBasis }
        val totalCost = withCost.sumOf { it.costBasisTwd }
        val totalSellCost = withCost.sumOf { it.estimatedSellCostTwd }
        val totalPnl = withCost.sumOf { it.unrealizedPnlTwd }
        val totalPnlPercent = if (totalCost > 0L) {
            (totalPnl.toDouble() / totalCost.toDouble()) * 100.0
        } else {
            0.0
        }

        val withDaily = evaluated.filter { it.hasDailyChange && it.holding.shares > 0.0 }
        val totalDailyPnl = withDaily.sumOf { it.dailyPnlTwd }
        val totalPrevMarketValue = withDaily.sumOf { item ->
            val rate = item.holding.exchangeRateToTwd.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
            item.holding.shares * item.holding.previousClose * rate
        }
        val totalDailyChangePct = if (totalPrevMarketValue > 0.0) {
            (totalDailyPnl.toDouble() / totalPrevMarketValue) * 100.0
        } else {
            0.0
        }

        val latestUpdated = holdings.maxOfOrNull { it.lastUpdatedAt } ?: 0L

        return StockPortfolioSummary(
            items = evaluated,
            totalMarketValueTwd = totalMarketValue,
            totalCostBasisTwd = totalCost,
            totalEstimatedSellCostTwd = totalSellCost,
            totalUnrealizedPnlTwd = totalPnl,
            totalUnrealizedPnlPercent = totalPnlPercent,
            totalDailyPnlTwd = totalDailyPnl,
            totalDailyChangePercent = totalDailyChangePct,
            hasAnyCostBasis = withCost.isNotEmpty(),
            hasAnyDailyChange = withDaily.isNotEmpty(),
            latestUpdatedAt = latestUpdated
        )
    }
}
