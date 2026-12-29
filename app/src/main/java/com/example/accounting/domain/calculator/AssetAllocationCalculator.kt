package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.StockHoldingEntity
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

enum class AssetAllocationClass(
    val storageKey: String,
    val label: String,
    val colorHex: Long,
    val iconKey: String
) {
    CASH("CASH", "現金與活存", 0xFF67896B, "account_balance_wallet"),
    TW_STOCK("TW_STOCK", "個股", 0xFF7B92A4, "trending_up"),
    ETF("ETF", "ETF", 0xFFC49A76, "pie_chart"),
    DEBT("DEBT", "負債", 0xFFC47D72, "credit_card");

    companion object {
        val POSITIVE_ASSET_CLASSES: List<AssetAllocationClass> = listOf(CASH, TW_STOCK, ETF)

        fun fromOverrideKey(key: String?): AssetAllocationClass? = when (key?.trim()?.uppercase()) {
            "ETF" -> ETF
            "TW_STOCK", "STOCK" -> TW_STOCK
            else -> null
        }
    }
}

enum class RebalanceMode(val label: String) {
    ADD_ONLY("只加碼不賣出"),
    FULL_ALIGNMENT("總額對齊")
}

/**
 * 資產配置目標權重設定（百分比整數加總須嚴格等於 100%）。
 */
data class AssetAllocationTarget(
    val cashPercent: Int = 20,
    val stockPercent: Int = 30,
    val etfPercent: Int = 50,
    val debtPercent: Int = 0,
    val rebalanceThresholdPercent: Int = 5
) {
    val totalWeightPercent: Int
        get() = cashPercent + stockPercent + etfPercent + debtPercent

    val isValid: Boolean
        get() = cashPercent in 0..100 &&
            stockPercent in 0..100 &&
            etfPercent in 0..100 &&
            debtPercent in 0..100 &&
            totalWeightPercent == 100 &&
            rebalanceThresholdPercent in MIN_THRESHOLD_PERCENT..MAX_THRESHOLD_PERCENT

    fun targetPercentFor(assetClass: AssetAllocationClass): Int = when (assetClass) {
        AssetAllocationClass.CASH -> cashPercent
        AssetAllocationClass.TW_STOCK -> stockPercent
        AssetAllocationClass.ETF -> etfPercent
        AssetAllocationClass.DEBT -> debtPercent
    }

    fun sanitizedOrDefault(): AssetAllocationTarget = if (isValid) this else DEFAULT

    companion object {
        const val MIN_THRESHOLD_PERCENT = 1
        const val MAX_THRESHOLD_PERCENT = 50
        val DEFAULT = AssetAllocationTarget()
    }
}

data class AssetClassAllocationItem(
    val assetClass: AssetAllocationClass,
    val currentAmountTwd: Long,
    val currentPercent: Double,
    val targetPercent: Int,
    val deviationPercent: Double,
    val isOverThreshold: Boolean,
    val suggestedAddTwd: Long,
    val alignmentTargetTwd: Long,
    val alignmentDeltaTwd: Long
)

data class AssetAllocationSummary(
    val items: List<AssetClassAllocationItem> = emptyList(),
    val target: AssetAllocationTarget = AssetAllocationTarget.DEFAULT,
    val totalPositiveAssetsTwd: Long = 0L,
    val debtAmountTwd: Long = 0L,
    val debtToAssetsPercent: Double = 0.0,
    val isDebtOverThreshold: Boolean = false,
    val netWorthTwd: Long = 0L,
    val newCapitalTwd: Long = 0L,
    val pieChart: PieChartUiModel = PieChartUiModel()
) {
    val hasAnyOverThreshold: Boolean
        get() = items.any { it.isOverThreshold } || isDebtOverThreshold
}

/**
 * 資產配置與再平衡純計算引擎：
 * - 分母定義：總資產 = 現金 + 個股 + ETF（嚴格不含負債，避免負債稀釋投資部位佔比）。
 * - 負債獨立計算於 `netWorthTwd = totalPositiveAssetsTwd - debtAmountTwd` 與負債比摘要列。
 * - 再平衡金額一律以最大餘額法（Largest Remainder Method）輸出 `Long` 整數元，保證無尾差遺失。
 */
object AssetAllocationCalculator {

    private val COMMON_US_ETF_SYMBOLS = setOf(
        "VOO", "VTI", "VT", "VXUS", "VEA", "VWO", "VNQ", "BND", "BNDW", "VIG", "VYM",
        "SPY", "SPYG", "SPYV", "IVV", "QQQ", "QQQM", "DIA", "IWM",
        "SGOV", "SHY", "IEF", "TLT", "AGG", "SCHD", "JEPI", "JEPQ",
        "SOXX", "SMH", "XLK", "XLF", "XLV", "XLE", "ARKK"
    )

    /**
     * 判斷單一持股屬於 ETF 或個股（優先採用使用者手動覆寫，其次依台股 00/02 規則與常見美股 ETF 清單）。
     */
    fun classifyHolding(holding: StockHoldingEntity): AssetAllocationClass {
        AssetAllocationClass.fromOverrideKey(holding.assetClassOverride)?.let { return it }
        val primarySymbol = holding.symbol.ifBlank { holding.resolvedSymbol }
        val base = TaiwanStockTaxRules.normalizeBaseSymbol(primarySymbol)
        if (TaiwanStockTaxRules.isTaiwanEtf(base) || TaiwanStockTaxRules.isTaiwanEtn(base)) {
            return AssetAllocationClass.ETF
        }
        val resolvedBase = TaiwanStockTaxRules.normalizeBaseSymbol(holding.resolvedSymbol)
        if (TaiwanStockTaxRules.isTaiwanEtf(resolvedBase) || TaiwanStockTaxRules.isTaiwanEtn(resolvedBase)) {
            return AssetAllocationClass.ETF
        }
        if (base in COMMON_US_ETF_SYMBOLS || resolvedBase in COMMON_US_ETF_SYMBOLS) {
            return AssetAllocationClass.ETF
        }
        return AssetAllocationClass.TW_STOCK
    }

    /**
     * 從帳戶餘額、信用卡負債與股票估值彙整出資產配置與再平衡建議。
     */
    fun calculateFromPortfolio(
        regularAccountBalances: List<Long>,
        creditCardDebtTwd: Long,
        stockValuations: List<StockHoldingValuation>,
        target: AssetAllocationTarget = AssetAllocationTarget.DEFAULT,
        newCapitalTwd: Long = 0L
    ): AssetAllocationSummary {
        var cashPositive = 0L
        var accountOverdraftDebt = 0L
        regularAccountBalances.forEach { balance ->
            if (balance >= 0L) {
                cashPositive += balance
            } else {
                accountOverdraftDebt += (-balance)
            }
        }
        var stockTwd = 0L
        var etfTwd = 0L
        stockValuations.forEach { valuation ->
            val mv = valuation.marketValueTwd.coerceAtLeast(0L)
            if (mv <= 0L) return@forEach
            when (classifyHolding(valuation.holding)) {
                AssetAllocationClass.ETF -> etfTwd += mv
                else -> stockTwd += mv
            }
        }
        val totalDebt = creditCardDebtTwd.coerceAtLeast(0L) + accountOverdraftDebt
        return calculate(
            cashTwd = cashPositive,
            stockTwd = stockTwd,
            etfTwd = etfTwd,
            debtTwd = totalDebt,
            target = target,
            newCapitalTwd = newCapitalTwd
        )
    }

    /**
     * 核心資產配置與雙模式再平衡計算。
     * 分母嚴格為 `totalPositiveAssetsTwd = cash + stock + etf`（不含負債）。
     */
    fun calculate(
        cashTwd: Long,
        stockTwd: Long,
        etfTwd: Long,
        debtTwd: Long = 0L,
        target: AssetAllocationTarget = AssetAllocationTarget.DEFAULT,
        newCapitalTwd: Long = 0L
    ): AssetAllocationSummary {
        val safeTarget = target.sanitizedOrDefault()
        val safeCash = cashTwd.coerceAtLeast(0L)
        val safeStock = stockTwd.coerceAtLeast(0L)
        val safeEtf = etfTwd.coerceAtLeast(0L)
        val safeDebt = debtTwd.coerceAtLeast(0L)
        val safeNewCapital = newCapitalTwd.coerceAtLeast(0L)

        // 分母嚴格為正向資產總額（現金 + 個股 + ETF），負債絕不稀釋投資部位佔比
        val totalPositiveAssets = safeCash + safeStock + safeEtf
        val netWorth = totalPositiveAssets - safeDebt

        val amountMap = mapOf(
            AssetAllocationClass.CASH to safeCash,
            AssetAllocationClass.TW_STOCK to safeStock,
            AssetAllocationClass.ETF to safeEtf
        )
        val positiveClasses = AssetAllocationClass.POSITIVE_ASSET_CLASSES

        // 正向資產目標權重（當 debtPercent == 0 時總和即為 100；若使用者有設 debtPercent > 0 則依比例正規化供正向資產試算）
        val rawPositiveWeights = positiveClasses.map { safeTarget.targetPercentFor(it).toDouble() }
        val positiveWeightSum = rawPositiveWeights.sum()

        // 模式二（總額對齊）：以最大餘額法計算各正向資產於目前總資產下的目標金額
        val alignmentTargets: List<Long> = if (totalPositiveAssets > 0L && positiveWeightSum > 0.0) {
            distributeByLargestRemainder(totalPositiveAssets, rawPositiveWeights)
        } else {
            List(positiveClasses.size) { 0L }
        }

        // 模式一（只加碼不賣出）：依投入後目標總額計算各類別缺口並以最大餘額法分配新資金，保證加總嚴格等於 safeNewCapital
        val suggestedAdds: List<Long> = if (safeNewCapital > 0L && positiveWeightSum > 0.0) {
            val projectedTotal = totalPositiveAssets + safeNewCapital
            val projectedTargets = distributeByLargestRemainder(projectedTotal, rawPositiveWeights)
            val deficits = positiveClasses.mapIndexed { idx, cls ->
                (projectedTargets[idx] - (amountMap[cls] ?: 0L)).coerceAtLeast(0L).toDouble()
            }
            if (deficits.sum() > 0.0) {
                distributeByLargestRemainder(safeNewCapital, deficits)
            } else {
                distributeByLargestRemainder(safeNewCapital, rawPositiveWeights)
            }
        } else {
            List(positiveClasses.size) { 0L }
        }

        val threshold = safeTarget.rebalanceThresholdPercent.toDouble()
        val items = positiveClasses.mapIndexed { idx, cls ->
            val currentAmount = amountMap[cls] ?: 0L
            val currentPct = if (totalPositiveAssets > 0L) {
                (currentAmount.toDouble() / totalPositiveAssets.toDouble()) * 100.0
            } else {
                0.0
            }
            val targetPct = safeTarget.targetPercentFor(cls)
            val deviation = currentPct - targetPct.toDouble()
            val overThreshold = totalPositiveAssets > 0L && abs(deviation) >= threshold - 1e-9
            val alignTarget = alignmentTargets[idx]
            AssetClassAllocationItem(
                assetClass = cls,
                currentAmountTwd = currentAmount,
                currentPercent = currentPct,
                targetPercent = targetPct,
                deviationPercent = deviation,
                isOverThreshold = overThreshold,
                suggestedAddTwd = suggestedAdds[idx],
                alignmentTargetTwd = alignTarget,
                alignmentDeltaTwd = alignTarget - currentAmount
            )
        }

        val debtToAssetsPercent = if (totalPositiveAssets > 0L) {
            (safeDebt.toDouble() / totalPositiveAssets.toDouble()) * 100.0
        } else {
            0.0
        }
        val isDebtOverThreshold = safeDebt > 0L &&
            (debtToAssetsPercent - safeTarget.debtPercent.toDouble()) >= threshold - 1e-9

        val pieChart = buildAllocationPieChart(items, totalPositiveAssets)

        return AssetAllocationSummary(
            items = items,
            target = safeTarget,
            totalPositiveAssetsTwd = totalPositiveAssets,
            debtAmountTwd = safeDebt,
            debtToAssetsPercent = debtToAssetsPercent,
            isDebtOverThreshold = isDebtOverThreshold,
            netWorthTwd = netWorth,
            newCapitalTwd = safeNewCapital,
            pieChart = pieChart
        )
    }

    /**
     * 最大餘額法（Largest Remainder Method）：
     * 將整數總額 [totalAmount] 依正權重 [weights] 分配為 `Long` 整數元清單，
     * 數學保證輸出清單總和嚴格等於 [totalAmount]（無尾差遺失）。
     */
    internal fun distributeByLargestRemainder(
        totalAmount: Long,
        weights: List<Double>
    ): List<Long> {
        if (weights.isEmpty()) return emptyList()
        if (totalAmount <= 0L) return List(weights.size) { 0L }
        val safeWeights = weights.map { if (it.isFinite() && it > 0.0) it else 0.0 }
        val weightSum = safeWeights.sum()
        if (weightSum <= 0.0) return List(weights.size) { 0L }

        val exactShares = safeWeights.map { (totalAmount.toDouble() * it) / weightSum }
        val floors = exactShares.map { floor(it).toLong() }.toMutableList()
        var remainder = totalAmount - floors.sum()

        if (remainder > 0L) {
            val rankedIndices = exactShares.indices
                .filter { safeWeights[it] > 0.0 }
                .sortedWith(
                    compareByDescending<Int> { exactShares[it] - floors[it].toDouble() }
                        .thenByDescending { safeWeights[it] }
                        .thenBy { it }
                )
            var cursor = 0
            while (remainder > 0L && rankedIndices.isNotEmpty()) {
                val targetIdx = rankedIndices[cursor % rankedIndices.size]
                floors[targetIdx] += 1L
                remainder -= 1L
                cursor++
            }
        }
        return floors
    }

    private fun buildAllocationPieChart(
        items: List<AssetClassAllocationItem>,
        totalPositiveAssetsTwd: Long
    ): PieChartUiModel {
        val positiveItems = items.filter { it.currentAmountTwd > 0L }
        if (totalPositiveAssetsTwd <= 0L || positiveItems.isEmpty()) {
            return PieChartUiModel(
                slices = emptyList(),
                isEmpty = true,
                centerTitle = "尚無資產資料",
                centerAmount = 0L
            )
        }
        val totalDouble = totalPositiveAssetsTwd.toDouble()
        // 以十分位最大餘額法計算百分比（加總 100.0%）與 360f 角度
        val exactTenths = positiveItems.map { (it.currentAmountTwd.toDouble() / totalDouble) * 1000.0 }
        val floorTenths = exactTenths.map { floor(it).toInt() }.toMutableList()
        val remTenths = 1000 - floorTenths.sum()
        if (remTenths > 0) {
            val order = exactTenths.indices.sortedByDescending { exactTenths[it] - floorTenths[it] }
            for (i in 0 until remTenths) {
                floorTenths[order[i % order.size]] += 1
            }
        }

        val slices = positiveItems.mapIndexed { idx, item ->
            val pct = floorTenths[idx] / 10.0
            val sweep = ((item.currentAmountTwd.toDouble() / totalDouble) * 360.0).toFloat()
            PieSlice(
                id = "asset_${item.assetClass.storageKey}",
                label = item.assetClass.label,
                amount = item.currentAmountTwd,
                percentage = pct,
                sweepAngle = sweep,
                colorHex = item.assetClass.colorHex,
                iconKey = item.assetClass.iconKey,
                subtitle = "目標 ${item.targetPercent}%"
            )
        }
        return PieChartUiModel(
            slices = slices,
            isEmpty = false,
            centerTitle = "總資產（不含負債）",
            centerAmount = totalPositiveAssetsTwd
        )
    }

    fun formatPercentDelta(delta: Double): String {
        val rounded = (delta * 10.0).roundToLong() / 10.0
        val sign = if (rounded > 0.0) "+" else ""
        return "$sign${String.format(java.util.Locale.US, "%.1f%%", rounded)}"
    }
}
