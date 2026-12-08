package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.StockHoldingEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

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

    @Test
    fun `taiwan per-lot shares calculation aligns brokerage rounding across price changes`() {
        // 模擬 0056 分 6 筆定期定額（4, 4, 4, 4, 5, 5，共 26 股）：
        // 股價 46.50 時：4*46.5=186 (x4=744), 5*46.5=232.5->232 (x2=464)，合計 1,208（比 26*46.5=1,209 少 1 元）
        val at4650 = StockValuationCalculator.evaluate(
            StockHoldingEntity(
                symbol = "0056",
                resolvedSymbol = "0056.TW",
                name = "元大高股息",
                shares = 26.0,
                averageCost = 1_431.0 / 26.0,
                lastPrice = 46.50,
                currency = "TWD",
                exchangeRateToTwd = 1.0,
                lotSharesSpec = "4, 4, 4, 4, 5, 5"
            )
        )
        assertEquals(1_208L, at4650.marketValueTwd)
        assertEquals(6, at4650.lotCount)
        assertEquals(6L, at4650.estimatedSellFeeTwd)

        // 股價變為 46.57 時：4*46.57=186.28->186 (x4=744), 5*46.57=232.85->232 (x2=464)，合計仍精準為 1,208
        val at4657 = StockValuationCalculator.evaluate(
            at4650.holding.copy(lastPrice = 46.57)
        )
        assertEquals(1_208L, at4657.marketValueTwd)
        assertEquals(6, at4657.lotCount)

        // 若分批加總與總股數不符，安全回退為總股數公式避免異常市值
        val mismatched = StockValuationCalculator.evaluate(
            at4650.holding.copy(shares = BigDecimal("30"))
        )
        assertEquals(0, mismatched.lotCount)
        assertEquals(1_395L, mismatched.marketValueTwd)
    }

    @Test
    fun `d7 whole-lot uses NT20 minimum sell fee while odd-lot uses NT1`() {
        // 整股（1000 股）市值 10,000 元：10,000 * 0.001425 = 14.25 -> 最低手續費 NT$20
        val (wholeLotFee, _) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "2330",
            currency = "TWD",
            marketValueTwd = 10_000L,
            shares = 1_000.0
        )
        assertEquals(20L, wholeLotFee)

        // 零股（100 股）市值 1,000 元：1,000 * 0.001425 = 1.425 -> 最低手續費 NT$1
        val (oddLotFee, _) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "2330",
            currency = "TWD",
            marketValueTwd = 1_000L,
            shares = 100.0
        )
        assertEquals(1L, oddLotFee)
    }

    @Test
    fun `d7 ETN and TDR apply 0_1 percent reduced securities transaction tax`() {
        // ETN (02xxxx) 與 TDR (91xxxx) 均適用 0.1% 證交稅（100,000 -> 100 元）
        val (_, etnTax) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "020038",
            currency = "TWD",
            marketValueTwd = 100_000L,
            shares = 1_000.0
        )
        assertEquals(100L, etnTax)

        val (_, tdrTax) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "910322",
            currency = "TWD",
            marketValueTwd = 100_000L,
            shares = 1_000.0
        )
        assertEquals(100L, tdrTax)

        // 一般個股維持 0.3%（100,000 -> 300 元）
        val (_, stockTax) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "2330",
            currency = "TWD",
            marketValueTwd = 100_000L,
            shares = 1_000.0
        )
        assertEquals(300L, stockTax)
    }

    @Test
    fun `d8 normalizeSubUnitQuote converts GBp ZAc ILA by dividing by 100`() {
        val (gbpPrice, gbpPrev, gbpCur) = com.example.accounting.data.remote.StockPriceService.normalizeSubUnitQuote(
            price = 8450.0,
            previousClose = 8400.0,
            rawCurrency = "GBp"
        )
        assertEquals(84.5, gbpPrice, 0.0001)
        assertEquals(84.0, gbpPrev, 0.0001)
        assertEquals("GBP", gbpCur)

        val (zarPrice, _, zarCur) = com.example.accounting.data.remote.StockPriceService.normalizeSubUnitQuote(
            price = 12500.0,
            previousClose = 12400.0,
            rawCurrency = "ZAc"
        )
        assertEquals(125.0, zarPrice, 0.0001)
        assertEquals("ZAR", zarCur)

        val (ilsPrice, _, ilsCur) = com.example.accounting.data.remote.StockPriceService.normalizeSubUnitQuote(
            price = 320.0,
            previousClose = 310.0,
            rawCurrency = "ILA"
        )
        assertEquals(3.2, ilsPrice, 0.0001)
        assertEquals("ILS", ilsCur)

        // 一般主要幣別 GBP 不應被除以 100
        val (majorPrice, _, majorCur) = com.example.accounting.data.remote.StockPriceService.normalizeSubUnitQuote(
            price = 84.5,
            previousClose = 84.0,
            rawCurrency = "GBP"
        )
        assertEquals(84.5, majorPrice, 0.0001)
        assertEquals("GBP", majorCur)
    }

    @Test
    fun `taiwan market value HALF_UP rounding aligns brokers that round up fractional cents`() {
        // 51 * 91.58 = 4670.58 -> FLOOR=4670, HALF_UP=4671
        val holding = StockHoldingEntity(
            symbol = "0050",
            resolvedSymbol = "0050.TW",
            name = "元大台灣50",
            shares = 51.0,
            averageCost = 90.0,
            lastPrice = 91.58,
            currency = "TWD",
            exchangeRateToTwd = 1.0
        )

        val floorEval = StockValuationCalculator.evaluate(
            holding,
            StockValuationConfig(taiwanMarketValueRounding = TaiwanStockMarketValueRounding.FLOOR)
        )
        val halfUpEval = StockValuationCalculator.evaluate(
            holding,
            StockValuationConfig(taiwanMarketValueRounding = TaiwanStockMarketValueRounding.HALF_UP)
        )
        assertEquals(4_670L, floorEval.marketValueTwd)
        assertEquals(4_671L, halfUpEval.marketValueTwd)

        // 分批定期定額亦套用設定之進位規則：4*46.5=186(x4=744), 5*46.5=232.5 -> HALF_UP=233(x2=466) => 1210
        val lotHolding = StockHoldingEntity(
            symbol = "0056",
            resolvedSymbol = "0056.TW",
            name = "元大高股息",
            shares = 26.0,
            averageCost = 50.0,
            lastPrice = 46.50,
            currency = "TWD",
            exchangeRateToTwd = 1.0,
            lotSharesSpec = "4, 4, 4, 4, 5, 5"
        )
        val lotHalfUp = StockValuationCalculator.evaluate(
            lotHolding,
            StockValuationConfig(taiwanMarketValueRounding = TaiwanStockMarketValueRounding.HALF_UP)
        )
        assertEquals(1_210L, lotHalfUp.marketValueTwd)
        assertEquals(6, lotHalfUp.lotCount)
    }

    @Test
    fun `taiwan broker fee discount applies exact BigDecimal multiplier and respects minimum fee`() {
        // 2.8 折（口袋證券）：100,000 * 0.001425 * 0.28 = 39.9 -> 39 元（高於整股最低 20 元）
        val (wholeLot28Fee, wholeLotTax) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "0050",
            currency = "TWD",
            marketValueTwd = 100_000L,
            shares = 1_000.0,
            feeDiscountZhe = 2.8
        )
        assertEquals(39L, wholeLot28Fee)
        assertEquals(100L, wholeLotTax)

        // 零股 5,932 元、2.8 折：5,932 * 0.001425 * 0.28 = 2.366868 -> 2 元（無折扣為 8 元）
        val (oddLot28Fee, _) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "0050",
            currency = "TWD",
            marketValueTwd = 5_932L,
            shares = 60.0,
            feeDiscountZhe = 2.8
        )
        assertEquals(2L, oddLot28Fee)

        // 小額零股 1,000 元、2.8 折：1,000 * 0.001425 * 0.28 = 0.399 -> 仍套用零股最低 1 元
        val (tinyOddLot28Fee, _) = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "0050",
            currency = "TWD",
            marketValueTwd = 1_000L,
            shares = 10.0,
            feeDiscountZhe = 2.8
        )
        assertEquals(1L, tinyOddLot28Fee)

        // 異常折數安全夾擠至 [0.1, 10.0]
        assertEquals(0.1, StockValuationConfig(taiwanBrokerFeeDiscountZhe = -5.0).safeFeeDiscountZhe, 0.0001)
        assertEquals(10.0, StockValuationConfig(taiwanBrokerFeeDiscountZhe = 99.0).safeFeeDiscountZhe, 0.0001)
        assertEquals(10.0, StockValuationConfig(taiwanBrokerFeeDiscountZhe = Double.NaN).safeFeeDiscountZhe, 0.0001)
    }

    @Test
    fun `per-lot sell costs remain per-lot even when marketValueAdjustmentTwd is non-zero`() {
        val lotHolding = StockHoldingEntity(
            symbol = "0056",
            resolvedSymbol = "0056.TW",
            name = "元大高股息",
            shares = 26.0,
            averageCost = 50.0,
            lastPrice = 46.50,
            currency = "TWD",
            exchangeRateToTwd = 1.0,
            lotSharesSpec = "4, 4, 4, 4, 5, 5",
            marketValueAdjustmentTwd = 1L
        )
        val evaluated = StockValuationCalculator.evaluate(lotHolding)
        assertEquals(1_209L, evaluated.marketValueTwd)
        // 仍維持 6 筆逐筆最低手續費（6 元），不會因市值微調跳回整包 1 元
        assertEquals(6L, evaluated.estimatedSellFeeTwd)
    }
}
