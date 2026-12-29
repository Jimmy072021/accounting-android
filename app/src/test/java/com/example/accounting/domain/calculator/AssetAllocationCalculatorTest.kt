package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.StockHoldingEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AssetAllocationCalculatorTest {

    @Test
    fun targetValidation_enforcesExact100PercentSumAndThresholdRange() {
        assertTrue(AssetAllocationTarget(20, 30, 50, 0, 5).isValid)
        assertFalse(AssetAllocationTarget(20, 30, 49, 0, 5).isValid)
        assertFalse(AssetAllocationTarget(20, 30, 51, 0, 5).isValid)
        assertFalse(AssetAllocationTarget(-10, 60, 50, 0, 5).isValid)
        assertFalse(AssetAllocationTarget(20, 30, 50, 0, 0).isValid)
        assertFalse(AssetAllocationTarget(20, 30, 50, 0, 51).isValid)
        assertEquals(AssetAllocationTarget.DEFAULT, AssetAllocationTarget(10, 10, 10, 0, 5).sanitizedOrDefault())
    }

    @Test
    fun denominatorExcludesDebt_neverDilutesPositiveAssetPercentagesOrRebalance() {
        val target = AssetAllocationTarget(
            cashPercent = 20,
            stockPercent = 30,
            etfPercent = 50,
            debtPercent = 0,
            rebalanceThresholdPercent = 5
        )
        // 總資產 = 200,000 + 300,000 + 500,000 = 1,000,000（精準符合 20% / 30% / 50%）
        // 即使存在高達 400,000 的負債，也絕不可稀釋現金/個股/ETF 的佔比與再平衡分母
        val summary = AssetAllocationCalculator.calculate(
            cashTwd = 200_000L,
            stockTwd = 300_000L,
            etfTwd = 500_000L,
            debtTwd = 400_000L,
            target = target,
            newCapitalTwd = 100_000L
        )

        assertEquals(1_000_000L, summary.totalPositiveAssetsTwd)
        assertEquals(400_000L, summary.debtAmountTwd)
        assertEquals(600_000L, summary.netWorthTwd)
        assertEquals(40.0, summary.debtToAssetsPercent, 0.001)
        assertTrue("負債 40% > 目標 0% + 門檻 5%", summary.isDebtOverThreshold)

        val cashItem = summary.items.first { it.assetClass == AssetAllocationClass.CASH }
        val stockItem = summary.items.first { it.assetClass == AssetAllocationClass.TW_STOCK }
        val etfItem = summary.items.first { it.assetClass == AssetAllocationClass.ETF }

        assertEquals(20.0, cashItem.currentPercent, 0.001)
        assertEquals(30.0, stockItem.currentPercent, 0.001)
        assertEquals(50.0, etfItem.currentPercent, 0.001)
        assertFalse(cashItem.isOverThreshold)
        assertFalse(stockItem.isOverThreshold)
        assertFalse(etfItem.isOverThreshold)

        // 總額對齊模式也以 1,000,000 為分母 -> 差額皆為 0
        assertEquals(0L, cashItem.alignmentDeltaTwd)
        assertEquals(0L, stockItem.alignmentDeltaTwd)
        assertEquals(0L, etfItem.alignmentDeltaTwd)

        // 只加碼模式：原本已達目標，100,000 依目標權重 20/30/50 分配 -> 20,000 / 30,000 / 50,000
        assertEquals(20_000L, cashItem.suggestedAddTwd)
        assertEquals(30_000L, stockItem.suggestedAddTwd)
        assertEquals(50_000L, etfItem.suggestedAddTwd)
        assertEquals(100_000L, summary.items.sumOf { it.suggestedAddTwd })
    }

    @Test
    fun largestRemainderMethod_guaranteesZeroRoundingTailLossAcrossOddCapitals() {
        val target = AssetAllocationTarget(
            cashPercent = 33,
            stockPercent = 33,
            etfPercent = 34,
            debtPercent = 0,
            rebalanceThresholdPercent = 5
        )
        val oddCapitals = listOf(1L, 7L, 10_000L, 33_333L, 99_997L)
        oddCapitals.forEach { capital ->
            val summary = AssetAllocationCalculator.calculate(
                cashTwd = 100_000L,
                stockTwd = 50_000L,
                etfTwd = 20_000L,
                debtTwd = 0L,
                target = target,
                newCapitalTwd = capital
            )
            assertEquals(
                "新資金 $capital 的建議加碼總和必須嚴格等於 $capital（零尾差）",
                capital,
                summary.items.sumOf { it.suggestedAddTwd }
            )
            assertTrue(summary.items.all { it.suggestedAddTwd >= 0L })
        }
    }

    @Test
    fun thresholdBoundaryAndDeficitAddOnly_prioritizesUnderweightClasses() {
        val target = AssetAllocationTarget(
            cashPercent = 20,
            stockPercent = 30,
            etfPercent = 50,
            debtPercent = 0,
            rebalanceThresholdPercent = 5
        )
        // 現金 30%（+10% 超標）、個股 30%（0% 達標）、ETF 40%（-10% 低配）
        val summary = AssetAllocationCalculator.calculate(
            cashTwd = 300_000L,
            stockTwd = 300_000L,
            etfTwd = 400_000L,
            debtTwd = 0L,
            target = target,
            newCapitalTwd = 50_000L
        )
        val cash = summary.items.first { it.assetClass == AssetAllocationClass.CASH }
        val stock = summary.items.first { it.assetClass == AssetAllocationClass.TW_STOCK }
        val etf = summary.items.first { it.assetClass == AssetAllocationClass.ETF }

        assertTrue(cash.isOverThreshold)
        assertFalse(stock.isOverThreshold)
        assertTrue(etf.isOverThreshold)

        // 只加碼 50,000（新總額 1,050,000）：
        // 目標金額：現金 210,000（已超配，缺口 0）、個股 315,000（缺口 15,000）、ETF 525,000（缺口 125,000）
        // 因此現金建議加碼必為 0，50,000 全數分配給個股與 ETF（以 ETF 為主）
        assertEquals(0L, cash.suggestedAddTwd)
        assertTrue(etf.suggestedAddTwd > stock.suggestedAddTwd)
        assertEquals(50_000L, cash.suggestedAddTwd + stock.suggestedAddTwd + etf.suggestedAddTwd)
    }

    @Test
    fun classifyHolding_respectsOverrideAndDetectsTaiwanAndUsEtfs() {
        fun holding(symbol: String, override: String? = null) = StockHoldingEntity(
            symbol = symbol,
            resolvedSymbol = symbol,
            name = symbol,
            shares = BigDecimal.TEN,
            averageCost = BigDecimal.TEN,
            assetClassOverride = override
        )

        assertEquals(AssetAllocationClass.ETF, AssetAllocationCalculator.classifyHolding(holding("0050")))
        assertEquals(AssetAllocationClass.ETF, AssetAllocationCalculator.classifyHolding(holding("00981A")))
        assertEquals(AssetAllocationClass.ETF, AssetAllocationCalculator.classifyHolding(holding("00679B")))
        assertEquals(AssetAllocationClass.ETF, AssetAllocationCalculator.classifyHolding(holding("VOO")))
        assertEquals(AssetAllocationClass.ETF, AssetAllocationCalculator.classifyHolding(holding("QQQM")))
        assertEquals(AssetAllocationClass.TW_STOCK, AssetAllocationCalculator.classifyHolding(holding("2330")))
        assertEquals(AssetAllocationClass.TW_STOCK, AssetAllocationCalculator.classifyHolding(holding("AAPL")))

        // 手動覆寫優先於代碼自動判斷
        assertEquals(AssetAllocationClass.TW_STOCK, AssetAllocationCalculator.classifyHolding(holding("0050", override = "TW_STOCK")))
        assertEquals(AssetAllocationClass.ETF, AssetAllocationCalculator.classifyHolding(holding("2330", override = "ETF")))
    }
}
