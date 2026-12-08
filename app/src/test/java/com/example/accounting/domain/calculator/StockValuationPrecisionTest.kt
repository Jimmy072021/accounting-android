package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.StockHoldingEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class StockValuationPrecisionTest {

    @Test
    fun `taiwan stock market value avoids IEEE 754 floor off-by-one bug`() {
        // 這些組合在二進位 Double 下都會出現 xxx.9999999999995，舊版 floor(Double) 會少 1 元
        val trickyCases = listOf(
            Triple(200.0, 18.95, 3_790L),
            Triple(200.0, 29.05, 5_810L),
            Triple(100.0, 1.15, 115L),
            Triple(100.0, 2.3, 230L),
            Triple(1_000.0, 57.3, 57_300L),
            Triple(20.0, 33.35, 667L)
        )

        trickyCases.forEach { (shares, price, expectedMarketValue) ->
            val valuation = StockValuationCalculator.evaluate(
                StockHoldingEntity(
                    symbol = "0050",
                    resolvedSymbol = "0050.TW",
                    name = "元大台灣50",
                    shares = shares,
                    averageCost = price,
                    lastPrice = price,
                    previousClose = price,
                    currency = "TWD",
                    exchangeRateToTwd = 1.0
                )
            )
            assertEquals(
                "Failed for shares=$shares, price=$price",
                expectedMarketValue,
                valuation.marketValueTwd
            )
        }
    }

    @Test
    fun `taiwan sell tax avoids IEEE 754 floor off-by-one bug`() {
        // 115_000 * 0.001 在 Double 下為 114.99999999999999，使用 BigDecimal 應精準為 115 元
        val (_, etfTax) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "0050",
            currency = "TWD",
            marketValueTwd = 115_000L
        )
        assertEquals(115L, etfTax)
    }

    @Test
    fun `taiwan odd-lot still floors genuine fractional cents`() {
        // 51 * 91.57 = 4670.07 -> 台股無條件捨去為 4670
        val valuation = StockValuationCalculator.evaluate(
            StockHoldingEntity(
                symbol = "0050",
                resolvedSymbol = "0050.TW",
                name = "元大台灣50",
                shares = 51.0,
                averageCost = 90.0,
                lastPrice = 91.57,
                previousClose = 91.0,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        )
        assertEquals(4_670L, valuation.marketValueTwd)
        // (91.57 - 91.0) * 51 = 29.07 -> 四捨五入 29
        assertEquals(29L, valuation.dailyPnlTwd)
    }
}
