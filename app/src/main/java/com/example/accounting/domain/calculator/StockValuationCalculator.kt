package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.StockHoldingEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

/**
 * 台股市值（現值）進位方式：
 * - [FLOOR]：無條件捨去至整數元（多數台股券商預設）
 * - [HALF_UP]：四捨五入至整數元（適用以四捨五入呈現現值的券商）
 */
enum class TaiwanStockMarketValueRounding(
    val storageKey: String,
    val label: String,
    val description: String,
    val roundingMode: RoundingMode
) {
    FLOOR(
        storageKey = "FLOOR",
        label = "無條件捨去",
        description = "多數台股券商預設，小數直接捨去至整數元",
        roundingMode = RoundingMode.FLOOR
    ),
    HALF_UP(
        storageKey = "HALF_UP",
        label = "四捨五入",
        description = "小數達 0.5 進位 1 元，若券商現值多 1 元可改選此項",
        roundingMode = RoundingMode.HALF_UP
    );

    companion object {
        val DEFAULT: TaiwanStockMarketValueRounding = FLOOR

        fun fromStorageKey(key: String?): TaiwanStockMarketValueRounding =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * 台股估值與券商試算偏好設定（進位規則 + 賣出手續費折數）。
 */
data class StockValuationConfig(
    val taiwanMarketValueRounding: TaiwanStockMarketValueRounding = TaiwanStockMarketValueRounding.DEFAULT,
    val taiwanBrokerFeeDiscountZhe: Double = DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE
) {
    val safeFeeDiscountZhe: Double
        get() = taiwanBrokerFeeDiscountZhe
            .takeIf { it.isFinite() }
            ?.coerceIn(MIN_TAIWAN_FEE_DISCOUNT_ZHE, DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE)
            ?: DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE

    val feeDiscountMultiplier: BigDecimal
        get() = BigDecimal.valueOf(safeFeeDiscountZhe).movePointLeft(1)

    val hasFeeDiscount: Boolean
        get() = safeFeeDiscountZhe < DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE - 0.0001

    val formattedDiscountLabel: String
        get() = if (!hasFeeDiscount) {
            "無折扣"
        } else {
            val text = if (safeFeeDiscountZhe % 1.0 == 0.0) {
                safeFeeDiscountZhe.toInt().toString()
            } else {
                String.format(Locale.US, "%.2f", safeFeeDiscountZhe).trimEnd('0').trimEnd('.')
            }
            "$text 折"
        }

    val formattedSummaryTag: String
        get() = "${taiwanMarketValueRounding.label} · $formattedDiscountLabel"

    fun sanitized(): StockValuationConfig = copy(
        taiwanBrokerFeeDiscountZhe = safeFeeDiscountZhe
    )

    companion object {
        const val MIN_TAIWAN_FEE_DISCOUNT_ZHE = 0.1
        const val DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE = 10.0
        val DEFAULT = StockValuationConfig()
    }
}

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
    val lotCount: Int = 0,
    val unrealizedPnlTwd: Long,
    val unrealizedPnlPercent: Double,
    val dailyChange: Double,
    val dailyChangePercent: Double,
    val dailyPnlTwd: Long = 0L,
    val hasDailyChange: Boolean = false,
    val allocationPercent: Double = 0.0,
    val receivedDividendNetTwd: Long = 0L,
    val totalPnlWithDividendsTwd: Long = unrealizedPnlTwd,
    val totalReturnWithDividendsPercent: Double = unrealizedPnlPercent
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
    val totalReceivedDividendNetTwd: Long = 0L,
    val totalPnlWithDividendsTwd: Long = 0L,
    val totalReturnWithDividendsPercent: Double = 0.0,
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
    const val TAIWAN_ETF_TAX_RATE = 0.001       // 台股 ETF／ETN／TDR 賣出證交稅 0.1%
    const val TAIWAN_STOCK_TAX_RATE = 0.003     // 台股一般個股賣出證交稅 0.3%
    const val TAIWAN_MIN_SELL_FEE_TWD = 1L      // 零股／電子下單最低手續費 NT$1
    const val TAIWAN_MIN_WHOLE_LOT_SELL_FEE_TWD = 20L // 整股（1 張以上）法定最低手續費 NT$20
    private const val MAX_LOTS_COUNT = 500
    private const val LOT_SUM_TOLERANCE = 0.001

    private val TAIWAN_BROKER_FEE_RATE_BD = BigDecimal("0.001425")
    private val LOT_DELIMITER_REGEX = Regex("[,，、;；+\\s]+")

    /**
     * 解析使用者輸入或截圖辨識的分批股數明細（支援逗號、頓號、加號、空白、換行分隔）。
     */
    fun parseLotSharesSpec(spec: String): List<Double> {
        if (spec.isBlank()) return emptyList()
        return spec.trim()
            .split(LOT_DELIMITER_REGEX)
            .asSequence()
            .map { it.trim().removeSuffix("股").trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { token -> token.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } }
            .take(MAX_LOTS_COUNT)
            .toList()
    }

    /**
     * 將分批股數清單格式化為標準儲存字串（例如 `"4, 4, 4, 4, 5, 5"`）。
     */
    fun formatLotSharesSpec(lots: List<Double>): String {
        return lots
            .asSequence()
            .filter { it.isFinite() && it > 0.0 }
            .take(MAX_LOTS_COUNT)
            .joinToString(", ") { lot ->
                if (lot % 1.0 == 0.0) {
                    lot.toLong().toString()
                } else {
                    String.format(Locale.US, "%.4f", lot).trimEnd('0').trimEnd('.')
                }
            }
    }

    /**
     * 判斷是否為台股 ETF（代碼以 00 開頭，如 0050、0056、00878、00981A、00679B）。
     */
    fun isTaiwanEtf(symbol: String): Boolean = TaiwanStockTaxRules.isTaiwanEtf(symbol)

    /**
     * 判斷是否為台股 ETN（代碼以 02 開頭之 5–6 碼數字，如 020000、020038，證交稅 0.1%）。
     */
    fun isTaiwanEtn(symbol: String): Boolean = TaiwanStockTaxRules.isTaiwanEtn(symbol)

    /**
     * 判斷是否為台灣存託憑證 TDR（代碼以 91 開頭之 4–6 碼數字，如 9103、910322，證交稅 0.1%）。
     */
    fun isTaiwanTdr(symbol: String): Boolean = TaiwanStockTaxRules.isTaiwanTdr(symbol)

    /**
     * 判斷是否適用 0.1% 優惠證交稅（ETF／ETN／TDR）。
     */
    fun isTaiwanReducedTaxSecurity(symbol: String): Boolean =
        TaiwanStockTaxRules.isTaiwanReducedTaxSecurity(symbol)

    /**
     * F3：判斷該標的於 [asOfDate] 是否符合債券 ETF 免徵證交稅（已納入生效日期、主動式債券 ETF 與槓桿／反向排除）。
     */
    fun isTaiwanBondEtf(
        symbol: String,
        asOfDate: LocalDate = TaiwanStockTaxRules.todayTaipei()
    ): Boolean = TaiwanStockTaxRules.isBondEtfTaxExempt(symbol, asOfDate)

    /**
     * 對齊台灣券商 App 的未實現損益算法：預估賣出時會扣除的「賣出手續費」與「證券交易稅」。
     * 採十進位 BigDecimal 無條件捨去，避免二進位浮點數誤差導致稅費少計 1 元。
     * 支援自訂台股券商手續費折數（[feeDiscountZhe] = 10.0 表原價、2.8 表 2.8 折）
     * 與帶生效日之資料驅動證交稅規則（[TaiwanStockTaxRules]）。
     * 整股（[shares] >= 1000）採用法定最低手續費 NT$20，零股採用 NT$1。
     * 非台幣持股（例如美股）回傳 (0L, 0L)。
     */
    fun estimateTaiwanSellCosts(
        symbol: String,
        currency: String,
        marketValueTwd: Long,
        shares: Double = 0.0,
        feeDiscountZhe: Double = StockValuationConfig.DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE,
        asOfDate: LocalDate = TaiwanStockTaxRules.todayTaipei()
    ): Pair<Long, Long> {
        if (!currency.equals("TWD", ignoreCase = true) || marketValueTwd <= 0L) {
            return 0L to 0L
        }
        val marketValueBd = BigDecimal.valueOf(marketValueTwd)
        val minFeeTwd = if (shares.isFinite() && shares >= 1_000.0) {
            TAIWAN_MIN_WHOLE_LOT_SELL_FEE_TWD
        } else {
            TAIWAN_MIN_SELL_FEE_TWD
        }
        val clampedDiscount = feeDiscountZhe
            .takeIf { it.isFinite() }
            ?.coerceIn(
                StockValuationConfig.MIN_TAIWAN_FEE_DISCOUNT_ZHE,
                StockValuationConfig.DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE
            )
            ?: StockValuationConfig.DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE
        val discountMultiplier = BigDecimal.valueOf(clampedDiscount).movePointLeft(1)
        val sellFee = maxOf(
            minFeeTwd,
            marketValueBd.multiply(TAIWAN_BROKER_FEE_RATE_BD)
                .multiply(discountMultiplier)
                .setScale(0, RoundingMode.FLOOR)
                .toLong()
        )
        val taxRateBd = TaiwanStockTaxRules.resolveTaxRate(symbol, asOfDate)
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

    fun evaluate(
        holding: StockHoldingEntity,
        config: StockValuationConfig = StockValuationConfig.DEFAULT,
        receivedDividendNetTwd: Long = 0L
    ): StockHoldingValuation {
        val sharesBd = holding.shares.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ZERO
        val avgCostBd = holding.averageCost.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ZERO
        val shares = sharesBd.toDouble()
        val lastPrice = holding.lastPrice.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val avgCost = avgCostBd.toDouble()
        val prevClose = holding.previousClose.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val rate = holding.exchangeRateToTwd.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val isTwd = holding.currency.equals("TWD", ignoreCase = true)
        val sanitizedConfig = config.sanitized()
        val twRoundingMode = sanitizedConfig.taiwanMarketValueRounding.roundingMode

        val lastPriceBd = BigDecimal.valueOf(lastPrice)
        val rateBd = BigDecimal.valueOf(rate)

        val exactMarketValueOriginal = sharesBd.multiply(lastPriceBd)
        val marketValueOriginal = exactMarketValueOriginal.toDouble()
        val exactMarketValueTwd = exactMarketValueOriginal.multiply(rateBd)

        val parsedLots = parseLotSharesSpec(holding.lotSharesSpec)
        val activeLots = if (
            isTwd &&
            shares > 0.0 &&
            lastPrice > 0.0 &&
            parsedLots.size >= 2 &&
            abs(parsedLots.sum() - shares) <= LOT_SUM_TOLERANCE
        ) {
            parsedLots
        } else {
            emptyList()
        }

        val resolvedSymbolForTax = holding.symbol.ifBlank { holding.resolvedSymbol }
        val lotMarketValues = if (activeLots.isNotEmpty()) {
            activeLots.map { lotShares ->
                BigDecimal.valueOf(lotShares)
                    .multiply(lastPriceBd)
                    .multiply(rateBd)
                    .setScale(0, twRoundingMode)
                    .toLong()
            }
        } else {
            emptyList()
        }

        // 台股券商市值：依使用者設定之進位方式（預設無條件捨去，可改四捨五入）；若有分批股數則逐筆取整後加總
        // 外幣持股換算台幣則採四捨五入
        val rawMarketValueTwd = when {
            lotMarketValues.isNotEmpty() -> lotMarketValues.sum()
            isTwd -> exactMarketValueTwd.setScale(0, twRoundingMode).toLong()
            else -> exactMarketValueTwd.setScale(0, RoundingMode.HALF_UP).toLong()
        }
        val appliedMarketValueAdjustmentTwd = if (shares > 0.0 && lastPrice > 0.0) {
            holding.marketValueAdjustmentTwd
        } else {
            0L
        }
        val marketValueTwd = (rawMarketValueTwd + appliedMarketValueAdjustmentTwd).coerceAtLeast(0L)

        // 若有分批股數，即使同時啟用市值微調仍維持逐筆估算賣出稅費，避免切換校準時跳脫分批手續費算法
        val sellCosts = if (lotMarketValues.isNotEmpty()) {
            var totalFee = 0L
            var totalTax = 0L
            lotMarketValues.forEachIndexed { idx, lotMv ->
                val (fee, tax) = estimateTaiwanSellCosts(
                    symbol = resolvedSymbolForTax,
                    currency = holding.currency,
                    marketValueTwd = lotMv,
                    shares = activeLots[idx],
                    feeDiscountZhe = sanitizedConfig.taiwanBrokerFeeDiscountZhe
                )
                totalFee += fee
                totalTax += tax
            }
            totalFee to totalTax
        } else {
            estimateTaiwanSellCosts(
                symbol = resolvedSymbolForTax,
                currency = holding.currency,
                marketValueTwd = marketValueTwd,
                shares = shares,
                feeDiscountZhe = sanitizedConfig.taiwanBrokerFeeDiscountZhe
            )
        }
        val sellFeeTwd = sellCosts.first
        val sellTaxTwd = sellCosts.second
        val sellCostTwd = sellFeeTwd + sellTaxTwd

        // 僅在「同時具有有效平均成本與有效現價」時才計算未實現損益，避免離線尚無現價時誤顯示 -100% 虧損
        val hasValidCostComparison = avgCost > 0.0 && lastPrice > 0.0
        val costBasisTwd = if (avgCostBd > BigDecimal.ZERO) {
            sharesBd.multiply(avgCostBd)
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

        val safeReceivedDividend = receivedDividendNetTwd.coerceAtLeast(0L)
        val totalPnlWithDividends = if (hasValidCostComparison) {
            unrealizedPnlTwd + safeReceivedDividend
        } else {
            safeReceivedDividend
        }
        val totalReturnWithDividendsPct = if (hasValidCostComparison && costBasisTwd > 0L) {
            (totalPnlWithDividends.toDouble() / costBasisTwd.toDouble()) * 100.0
        } else {
            unrealizedPnlPercent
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
            lotCount = activeLots.size,
            unrealizedPnlTwd = unrealizedPnlTwd,
            unrealizedPnlPercent = unrealizedPnlPercent,
            dailyChange = dailyChange,
            dailyChangePercent = dailyChangePercent,
            dailyPnlTwd = dailyPnlTwd,
            hasDailyChange = hasPrevClose,
            receivedDividendNetTwd = safeReceivedDividend,
            totalPnlWithDividendsTwd = totalPnlWithDividends,
            totalReturnWithDividendsPercent = totalReturnWithDividendsPct
        )
    }

    fun summarize(
        holdings: List<StockHoldingEntity>,
        config: StockValuationConfig = StockValuationConfig.DEFAULT,
        receivedDividendsByHoldingId: Map<Long, Long> = emptyMap()
    ): StockPortfolioSummary {
        val rawEvaluated = holdings.map { holding ->
            evaluate(
                holding = holding,
                config = config,
                receivedDividendNetTwd = receivedDividendsByHoldingId[holding.id] ?: 0L
            )
        }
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
        val totalReceivedDividend = evaluated.sumOf { it.receivedDividendNetTwd }
        val totalPnlWithDiv = if (withCost.isNotEmpty()) {
            withCost.sumOf { it.totalPnlWithDividendsTwd } +
                evaluated.filterNot { it.hasCostBasis }.sumOf { it.receivedDividendNetTwd }
        } else {
            totalReceivedDividend
        }
        val totalReturnWithDivPct = if (totalCost > 0L) {
            (totalPnlWithDiv.toDouble() / totalCost.toDouble()) * 100.0
        } else {
            0.0
        }

        val withDaily = evaluated.filter { it.hasDailyChange && it.holding.shares > BigDecimal.ZERO }
        val totalDailyPnl = withDaily.sumOf { it.dailyPnlTwd }
        val totalPrevMarketValue = withDaily.sumOf { item ->
            val rate = item.holding.exchangeRateToTwd.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
            item.holding.sharesDouble * item.holding.previousClose * rate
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
            totalReceivedDividendNetTwd = totalReceivedDividend,
            totalPnlWithDividendsTwd = totalPnlWithDiv,
            totalReturnWithDividendsPercent = totalReturnWithDivPct,
            totalDailyPnlTwd = totalDailyPnl,
            totalDailyChangePercent = totalDailyChangePct,
            hasAnyCostBasis = withCost.isNotEmpty(),
            hasAnyDailyChange = withDaily.isNotEmpty(),
            latestUpdatedAt = latestUpdated
        )
    }
}
