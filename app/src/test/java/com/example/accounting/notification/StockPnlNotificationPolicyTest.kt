package com.example.accounting.notification

import com.example.accounting.data.local.entity.StockHoldingEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 驗證每日股票損益通知週末略過規則：
 * 僅持有台股時週六、週日（台股休市）略過推播與查價；持有美股／混合持股或空持股則不略過。
 */
class StockPnlNotificationPolicyTest {

    private val twStock = StockHoldingEntity(
        symbol = "2330",
        resolvedSymbol = "2330.TW",
        name = "台積電",
        shares = 100.0,
        averageCost = 900.0,
        lastPrice = 1050.0,
        currency = "TWD"
    )

    private val twOtcBondEtf = StockHoldingEntity(
        symbol = "00679B",
        resolvedSymbol = "00679B.TWO",
        name = "元大美債20年",
        shares = 1000.0,
        averageCost = 30.0,
        lastPrice = 31.0,
        currency = "TWD"
    )

    private val usStock = StockHoldingEntity(
        symbol = "AAPL",
        resolvedSymbol = "AAPL",
        name = "Apple Inc.",
        shares = 10.0,
        averageCost = 215.0,
        lastPrice = 230.0,
        currency = "USD",
        exchangeRateToTwd = 32.5
    )

    private val friday = LocalDate.of(2026, 12, 11)   // Friday
    private val saturday = LocalDate.of(2026, 12, 12) // Saturday
    private val sunday = LocalDate.of(2026, 12, 13)   // Sunday
    private val monday = LocalDate.of(2026, 12, 14)   // Monday

    @Test
    fun taiwanOnlyHoldings_skipsOnSaturdayAndSunday_butSendsOnWeekdays() {
        val twPortfolio = listOf(twStock, twOtcBondEtf)

        assertTrue("僅持台股週六必須略過通知", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(twPortfolio, saturday))
        assertTrue("僅持台股週日必須略過通知", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(twPortfolio, sunday))
        assertFalse("僅持台股週五應正常發送", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(twPortfolio, friday))
        assertFalse("僅持台股週一應正常發送", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(twPortfolio, monday))
    }

    @Test
    fun mixedTaiwanAndUsHoldings_stillSendsOnWeekend() {
        val mixedPortfolio = listOf(twStock, usStock)

        assertFalse("同時持有台股與美股時週六仍應發送通知", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(mixedPortfolio, saturday))
        assertFalse("同時持有台股與美股時週日仍應發送通知", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(mixedPortfolio, sunday))
    }

    @Test
    fun usOnlyHoldings_andEmptyHoldings_doNotSkipOnWeekend() {
        assertFalse("僅持美股時週六應正常發送", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(listOf(usStock), saturday))
        assertFalse("僅持美股時週日應正常發送", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(listOf(usStock), sunday))
        assertFalse("空持股清單不可因 vacuous truth 誤判為僅持台股", StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(emptyList(), saturday))
    }

    @Test
    fun isTaiwanStockHolding_detectsByTwdCurrencyOrTwSuffix() {
        assertTrue(StockPnlNotificationPolicy.isTaiwanStockHolding(twStock))
        assertTrue(StockPnlNotificationPolicy.isTaiwanStockHolding(twOtcBondEtf))
        assertTrue(
            StockPnlNotificationPolicy.isTaiwanStockHolding(
                twStock.copy(currency = "", resolvedSymbol = "0050.TW")
            )
        )
        assertFalse(StockPnlNotificationPolicy.isTaiwanStockHolding(usStock))
    }
}
