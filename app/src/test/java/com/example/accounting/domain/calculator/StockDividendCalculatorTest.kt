package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class StockDividendCalculatorTest {

    @Test
    fun estimateGrossAndFees_matchTaiwanConventions() {
        // 1,000 股 × 1.07 元 = 1,070 元
        assertEquals(1_070L, StockDividendCalculator.estimateGrossDividendTwd(1_000L, 1.07))
        // 無條件捨去（不四捨五入）：100 股 × 1.079 = 107.9 -> 107
        assertEquals(107L, StockDividendCalculator.estimateGrossDividendTwd(100L, 1.079))

        // 二代健保門檻：單筆 < 20,000 為 0，>= 20,000 依 2.11% 無條件捨去
        assertEquals(0L, StockDividendCalculator.estimateHealthInsuranceFeeTwd(19_999L))
        assertEquals(422L, StockDividendCalculator.estimateHealthInsuranceFeeTwd(20_000L))
        assertEquals(527L, StockDividendCalculator.estimateHealthInsuranceFeeTwd(25_000L))

        // 實領淨額不得低於 0
        assertEquals(1_060L, StockDividendCalculator.calculateNetDividendTwd(1_070L, 10L, 0L))
        assertEquals(0L, StockDividendCalculator.calculateNetDividendTwd(5L, 10L, 0L))
    }

    @Test
    fun suggestRemittanceFee_detectsSameBankVsCrossBank() {
        // 保管銀行「中國信託」配「中信活存」-> 同行免匯費 0
        assertEquals(0L, StockDividendCalculator.suggestRemittanceFeeTwd("中國信託", "中信活存", "822"))
        // 保管銀行「華南銀行」配「國泰世華」-> 跨行 10 元
        assertEquals(10L, StockDividendCalculator.suggestRemittanceFeeTwd("華南銀行", "國泰世華", "013"))
        // 未設定保管銀行 -> 預設 0
        assertEquals(0L, StockDividendCalculator.suggestRemittanceFeeTwd(null, "玉山銀行", "808"))
    }

    @Test
    fun stockValuation_includesReceivedDividendsInTotalReturnOnly() {
        val holding = StockHoldingEntity(
            id = 10L,
            symbol = "0056",
            resolvedSymbol = "0056.TW",
            name = "元大高股息",
            shares = BigDecimal("1000"),
            averageCost = BigDecimal("35.0"),
            lastPrice = 36.0,
            previousClose = 35.8,
            currency = "TWD",
            exchangeRateToTwd = 1.0
        )
        val dividends = listOf(
            StockDividendEntity(
                id = 1L,
                holdingId = 10L,
                symbol = "0056",
                exDividendDate = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 4, 15)),
                sharesHeldAtExDate = 1_000L,
                dividendPerShare = 1.07,
                grossAmount = 1_070L,
                remittanceFee = 10L,
                healthInsuranceFee = 0L,
                netAmount = 1_060L,
                status = StockDividendEntity.STATUS_RECEIVED
            ),
            // 預估尚未入帳不得計入含息報酬
            StockDividendEntity(
                id = 2L,
                holdingId = 10L,
                symbol = "0056",
                exDividendDate = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 7, 15)),
                sharesHeldAtExDate = 1_000L,
                dividendPerShare = 1.07,
                grossAmount = 1_070L,
                remittanceFee = 10L,
                healthInsuranceFee = 0L,
                netAmount = 1_060L,
                status = StockDividendEntity.STATUS_ESTIMATED
            )
        )
        val receivedMap = StockDividendCalculator.sumReceivedNetDividendsByHolding(dividends)
        assertEquals(mapOf(10L to 1_060L), receivedMap)

        val summary = StockValuationCalculator.summarize(
            holdings = listOf(holding),
            config = StockValuationConfig.DEFAULT,
            receivedDividendsByHoldingId = receivedMap
        )
        val item = summary.items.single()
        // 含息總損益必須精確等於未實現損益 + 已入帳實領淨股利（1,060），不含未入帳預估配息
        assertEquals(1_060L, item.receivedDividendNetTwd)
        assertEquals(item.unrealizedPnlTwd + 1_060L, item.totalPnlWithDividendsTwd)
        assertEquals(
            item.totalPnlWithDividendsTwd.toDouble() / item.costBasisTwd.toDouble() * 100.0,
            item.totalReturnWithDividendsPercent,
            0.001
        )
        assertEquals(1_060L, summary.totalReceivedDividendNetTwd)
        assertEquals(summary.totalUnrealizedPnlTwd + 1_060L, summary.totalPnlWithDividendsTwd)
    }

    @Test
    fun annualSummaryRemindersAndReinvestment_workAccurately() {
        val today = LocalDate.of(2026, 7, 15)
        val exTomorrow = StockDividendEntity(
            id = 1L,
            holdingId = 1L,
            symbol = "0050",
            exDividendDate = DateAndCurrencyUtils.localDateToTimestamp(today.plusDays(1)),
            sharesHeldAtExDate = 500L,
            dividendPerShare = 2.0,
            grossAmount = 1_000L,
            remittanceFee = 10L,
            netAmount = 990L,
            status = StockDividendEntity.STATUS_ESTIMATED
        )
        val payToday = StockDividendEntity(
            id = 2L,
            holdingId = 2L,
            symbol = "0056",
            exDividendDate = DateAndCurrencyUtils.localDateToTimestamp(today.minusDays(20)),
            paymentDate = DateAndCurrencyUtils.localDateToTimestamp(today),
            sharesHeldAtExDate = 1_000L,
            dividendPerShare = 1.0,
            grossAmount = 1_000L,
            remittanceFee = 0L,
            netAmount = 1_000L,
            status = StockDividendEntity.STATUS_ESTIMATED
        )
        val received = StockDividendEntity(
            id = 3L,
            holdingId = 1L,
            symbol = "0050",
            exDividendDate = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 1, 17)),
            paymentDate = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 2, 18)),
            sharesHeldAtExDate = 500L,
            dividendPerShare = 3.0,
            grossAmount = 1_500L,
            remittanceFee = 10L,
            healthInsuranceFee = 0L,
            netAmount = 1_490L,
            status = StockDividendEntity.STATUS_RECEIVED
        )

        val reminders = StockDividendCalculator.findUpcomingReminders(
            dividends = listOf(exTomorrow, payToday, received),
            custodianByHoldingId = mapOf(1L to "中國信託", 2L to "華南銀行"),
            today = today
        )
        assertEquals(2, reminders.size)
        assertTrue(reminders.any { it.dividend.id == 1L && it.kind == DividendReminderKind.EX_DIVIDEND_TOMORROW && it.custodianBank == "中國信託" })
        assertTrue(reminders.any { it.dividend.id == 2L && it.kind == DividendReminderKind.PAYMENT_TODAY && it.custodianBank == "華南銀行" })

        val annual = StockDividendCalculator.summarizeAnnualDividends(
            dividends = listOf(exTomorrow, payToday, received),
            year = 2026
        )
        assertEquals(1, annual.receivedCount)
        assertEquals(1_490L, annual.receivedNetTwd)
        assertEquals(10L, annual.totalFeesTwd)
        assertEquals(2, annual.estimatedCount)
        assertEquals(1_990L, annual.estimatedNetTwd)

        // 股利再投入：原 100 股 @ 50.0（成本 5,000）+ 再投入 25 股花 1,000 -> 125 股 @ 48.0
        val (newShares, newAvg) = StockDividendCalculator.calculateReinvestedPosition(
            currentShares = BigDecimal("100"),
            currentAverageCost = BigDecimal("50"),
            reinvestedShares = 25L,
            reinvestTotalCostOriginal = BigDecimal("1000")
        )
        assertEquals(0, newShares.compareTo(BigDecimal("125")))
        assertEquals(0, newAvg.compareTo(BigDecimal("48")))
    }
}
