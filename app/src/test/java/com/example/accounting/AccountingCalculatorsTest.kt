package com.example.accounting

import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TaiwanBankCatalog
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.CardPortfolioSummary
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.MonthlyAggregate
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.repository.AccountingRepository
import com.example.accounting.data.repository.calculateReconcilePlan
import com.example.accounting.domain.calculator.CardExpenseRecord
import com.example.accounting.domain.calculator.CardRewardCalculator
import com.example.accounting.domain.calculator.PieChartCalculator
import com.example.accounting.domain.calculator.RolloverBalanceCalculator
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.notification.StockPnlNotificationFormatter
import com.example.accounting.notification.StockPnlScheduler
import com.example.accounting.ui.components.buildExternalTransferNote
import com.example.accounting.ui.components.findPreferredCashAccount
import com.example.accounting.ui.home.calculateAvailableCashSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AccountingCalculatorsTest {

    @Test
    fun rolloverBalance_withPositiveCarryOverAndLivingAllowance_calculatesCorrectly() {
        val aggregate = MonthlyAggregate(
            totalIncome = 12_000L,
            livingAllowanceIncome = 10_000L,
            otherIncome = 2_000L,
            totalExpense = 8_500L
        )
        val summary = RolloverBalanceCalculator.calculate(
            carryOverBalance = 3_000L,
            monthlyAggregate = aggregate
        )

        assertEquals(3_000L, summary.carryOverBalance)
        assertEquals(3_500L, summary.monthlyNet)
        assertEquals(15_000L, summary.availableFunds)
        assertEquals(6_500L, summary.cumulativeBalance)
        assertFalse(summary.isOverdraft)
        assertEquals(0L, summary.overdraftAmount)
        assertEquals(8_500f / 15_000f, summary.spentProgress, 0.0001f)
    }

    @Test
    fun rolloverBalance_whenExpenseExceedsAvailableFunds_marksOverdraft() {
        val aggregate = MonthlyAggregate(
            totalIncome = 5_000L,
            livingAllowanceIncome = 5_000L,
            otherIncome = 0L,
            totalExpense = 7_200L
        )
        val summary = RolloverBalanceCalculator.calculate(
            carryOverBalance = 1_000L,
            monthlyAggregate = aggregate
        )

        assertEquals(-1_200L, summary.cumulativeBalance)
        assertTrue(summary.isOverdraft)
        assertEquals(1_200L, summary.overdraftAmount)
        assertEquals(1f, summary.spentProgress, 0.0001f)
    }

    @Test
    fun pieChart_overviewOverdraft_clampsBalanceToZeroAndReportsOverdraft() {
        val summary = RolloverBalanceCalculator.calculate(
            carryOverBalance = 0L,
            monthlyAggregate = MonthlyAggregate(
                totalIncome = 4_000L,
                livingAllowanceIncome = 4_000L,
                otherIncome = 0L,
                totalExpense = 6_000L
            )
        )

        val chart = PieChartCalculator.buildOverviewChart(summary)
        assertFalse(chart.isEmpty)
        assertTrue(chart.isOverdraft)
        assertEquals(2_000L, chart.overdraftAmount)

        val balanceSlice = chart.slices.first { it.id == "balance" }
        assertEquals(0L, balanceSlice.amount)
        assertEquals(0.0, balanceSlice.percentage, 0.001)
        assertEquals(0f, balanceSlice.sweepAngle, 0.001f)

        val percentSum = chart.slices.sumOf { it.percentage }
        assertEquals(100.0, percentSum, 0.001)
    }

    @Test
    fun pieChart_emptyMonth_returnsEmptyStateWithoutNaN() {
        val summary = RolloverBalanceCalculator.calculate(
            carryOverBalance = 0L,
            monthlyAggregate = MonthlyAggregate()
        )
        val chart = PieChartCalculator.buildOverviewChart(summary)
        assertTrue(chart.isEmpty)
        assertTrue(chart.slices.isEmpty())
    }

    @Test
    fun pieChart_expenseCategories_sumsPercentagesToExactly100() {
        val categories = listOf(
            CategoryExpenseSummary(1L, "餐飲", "restaurant", 0xFF8A9A86, 1_000L),
            CategoryExpenseSummary(2L, "交通", "commute", 0xFF7B92A4, 1_000L),
            CategoryExpenseSummary(3L, "日用品", "shopping_bag", 0xFFC49A76, 1_000L)
        )
        val chart = PieChartCalculator.buildExpenseCategoryChart(categories)
        assertFalse(chart.isEmpty)
        assertEquals(3, chart.slices.size)
        assertEquals(100.0, chart.slices.sumOf { it.percentage }, 0.001)
        assertEquals(360f, chart.slices.sumOf { it.sweepAngle.toDouble() }.toFloat(), 0.01f)
    }

    @Test
    fun stockValuation_twAndUsHoldings_convertsToTwdAndCalculatesPnl() {
        val twStock = StockHoldingEntity(
            id = 1L,
            symbol = "2330",
            resolvedSymbol = "2330.TW",
            name = "台積電",
            shares = 100.0,
            averageCost = 900.0,
            lastPrice = 1_000.0,
            previousClose = 980.0,
            currency = "TWD",
            exchangeRateToTwd = 1.0
        )
        val usStock = StockHoldingEntity(
            id = 2L,
            symbol = "AAPL",
            resolvedSymbol = "AAPL",
            name = "Apple Inc.",
            shares = 2.0,
            averageCost = 200.0,
            lastPrice = 220.0,
            previousClose = 215.0,
            currency = "USD",
            exchangeRateToTwd = 32.0
        )

        val portfolio = StockValuationCalculator.summarize(listOf(twStock, usStock))
        // 2330: 100 * 1000 = 100,000 TWD (預估賣出手續費 142 + 證交稅 300 = 442)
        // AAPL: 2 * 220 * 32 = 14,080 TWD (美股不扣台股稅費 = 0)
        assertEquals(114_080L, portfolio.totalMarketValueTwd)
        // Cost: 90,000 + 12,800 = 102,800 TWD -> 淨損益 = 114,080 - 442 - 102,800 = +10,838 TWD
        assertEquals(102_800L, portfolio.totalCostBasisTwd)
        assertEquals(442L, portfolio.totalEstimatedSellCostTwd)
        assertEquals(10_838L, portfolio.totalUnrealizedPnlTwd)
        // 今日漲跌：2330 (+20*100=+2000) + AAPL (+5*2*32=+320) = +2,320 TWD
        assertTrue(portfolio.hasAnyDailyChange)
        assertEquals(2_320L, portfolio.totalDailyPnlTwd)
        assertTrue(portfolio.hasAnyCostBasis)
    }

    @Test
    fun taiwanBankCatalog_searchesByCodeAndName() {
        assertTrue(TaiwanBankCatalog.banks.size >= 30)
        assertTrue(TaiwanBankCatalog.search("808").any { it.name == "玉山銀行" })
        assertTrue(TaiwanBankCatalog.search("中信").any { it.code == "822" })
        assertTrue(TaiwanBankCatalog.search("郵局").any { it.code == "700" })
        assertTrue(TaiwanBankCatalog.search("LINE").any { it.code == "824" })
    }

    @Test
    fun stockValuation_whenOfflinePriceIsZero_doesNotShowFakeFullLoss() {
        val offlineStock = StockHoldingEntity(
            id = 1L,
            symbol = "2330",
            resolvedSymbol = "2330.TW",
            name = "台積電",
            shares = 100.0,
            averageCost = 900.0,
            lastPrice = 0.0,
            previousClose = 0.0,
            currency = "TWD",
            exchangeRateToTwd = 1.0
        )

        val portfolio = StockValuationCalculator.summarize(listOf(offlineStock))
        val valuation = portfolio.items.single()
        assertEquals(0L, valuation.marketValueTwd)
        assertFalse(valuation.hasCostBasis)
        assertEquals(0L, valuation.unrealizedPnlTwd)
        assertEquals(0.0, valuation.unrealizedPnlPercent, 0.001)
        assertFalse(portfolio.hasAnyCostBasis)
        assertEquals(0L, portfolio.totalUnrealizedPnlTwd)
    }

    @Test
    fun stockValuation_withNonFiniteInputs_safelyClampsToZero() {
        val badStock = StockHoldingEntity(
            id = 1L,
            symbol = "BAD",
            resolvedSymbol = "BAD",
            name = "Bad Data",
            shares = Double.NaN,
            averageCost = Double.POSITIVE_INFINITY,
            lastPrice = Double.NaN,
            previousClose = Double.NEGATIVE_INFINITY,
            currency = "USD",
            exchangeRateToTwd = Double.NaN
        )

        val portfolio = StockValuationCalculator.summarize(listOf(badStock))
        val valuation = portfolio.items.single()
        assertEquals(0L, portfolio.totalMarketValueTwd)
        assertEquals(0L, portfolio.totalUnrealizedPnlTwd)
        assertEquals(0.0, valuation.dailyChange, 0.001)
        assertFalse(portfolio.hasAnyCostBasis)
    }

    @Test
    fun currencyUtils_handlesEdgeValuesSafely() {
        val minFormatted = DateAndCurrencyUtils.formatAmount(Long.MIN_VALUE, showCurrency = true)
        assertTrue(minFormatted.startsWith("-NT$"))
        assertFalse(minFormatted.contains("--"))
        assertEquals("0.0%", DateAndCurrencyUtils.formatPercentage(Double.NaN))
        assertEquals("0.0%", DateAndCurrencyUtils.formatPercentage(Double.POSITIVE_INFINITY))
    }

    @Test
    fun repositorySanitizers_escapeSqlLikeAndNeutralizeCsvFormulas() {
        assertEquals("100\\%\\_test\\\\a", AccountingRepository.escapeSqlLikeQuery("100%_test\\a"))
        assertEquals("'=SUM(A1:A2)", AccountingRepository.escapeCsvCell("=SUM(A1:A2)"))
        assertEquals("' +1+1", AccountingRepository.escapeCsvCell(" +1+1"))
        assertEquals("\"'=CMD(),evil\"", AccountingRepository.escapeCsvCell("=CMD(),evil"))
        assertEquals("1500", AccountingRepository.escapeCsvCell("1500", neutralizeFormula = false))
        assertEquals("午餐便當", AccountingRepository.escapeCsvCell("午餐便當"))
    }

    @Test
    fun findPreferredCashAccount_picksCashEvenWhenBankIsFirst() {
        val bank = AccountWithBalance(
            account = AccountEntity(id = 1L, name = "玉山銀行", type = AccountType.BANK, initialBalance = 10_000L),
            currentBalance = 10_000L,
            transactionCount = 0
        )
        val cash = AccountWithBalance(
            account = AccountEntity(id = 2L, name = "錢包現金", type = AccountType.CASH, initialBalance = 2_000L),
            currentBalance = 2_000L,
            transactionCount = 0
        )
        val chosen = findPreferredCashAccount(listOf(bank, cash))
        assertEquals(2L, chosen?.account?.id)
    }

    @Test
    fun paymentCardStats_debitCardDoesNotUseCreditLimitAndAccumulatesSpending() {
        val debitCard = PaymentCardWithStats(
            card = PaymentCardEntity(
                id = 1L,
                name = "玉山簽帳金融卡",
                cardType = CardType.DEBIT,
                bankCode = "808",
                linkedAccountId = 2L,
                creditLimit = 0L
            ),
            linkedAccountName = "玉山銀行",
            linkedAccountBalance = 18_500L,
            monthlySpent = 3_200L,
            totalSpent = 12_800L,
            transactionCount = 6
        )

        assertEquals(0L, debitCard.usedCreditLimit)
        assertEquals(0L, debitCard.remainingCreditLimit)
        assertFalse(debitCard.isOverCreditLimit)
        assertEquals(0f, debitCard.creditUsageProgress, 0.0001f)
    }

    @Test
    fun paymentCardStats_creditCardTracksRemainingLimitAndOverLimit() {
        val creditCard = PaymentCardWithStats(
            card = PaymentCardEntity(
                id = 2L,
                name = "國泰 CUBE 信用卡",
                cardType = CardType.CREDIT,
                bankCode = "013",
                linkedAccountId = 10L,
                creditLimit = 50_000L
            ),
            linkedAccountName = "國泰 CUBE 信用卡",
            linkedAccountBalance = -12_500L,
            monthlySpent = 12_500L,
            totalSpent = 40_000L,
            transactionCount = 15
        )

        assertEquals(12_500L, creditCard.usedCreditLimit)
        assertEquals(37_500L, creditCard.remainingCreditLimit)
        assertFalse(creditCard.isOverCreditLimit)
        assertEquals(0.25f, creditCard.creditUsageProgress, 0.0001f)

        val overLimitCard = creditCard.copy(linkedAccountBalance = -55_000L)
        assertEquals(55_000L, overLimitCard.usedCreditLimit)
        assertEquals(-5_000L, overLimitCard.remainingCreditLimit)
        assertTrue(overLimitCard.isOverCreditLimit)
        assertEquals(1f, overLimitCard.creditUsageProgress, 0.0001f)
    }

    @Test
    fun externalTransferNote_formatsOutgoingAndIncomingCounterpartyCleanly() {
        assertEquals("轉給家人", buildExternalTransferNote(isOutgoing = true, counterparty = "家人", userNote = ""))
        assertEquals("轉給朋友 · 晚餐分攤", buildExternalTransferNote(isOutgoing = true, counterparty = "朋友", userNote = "晚餐分攤"))
        assertEquals("家人轉入", buildExternalTransferNote(isOutgoing = false, counterparty = "家人", userNote = ""))
        assertEquals("父母轉入 · 12月生活費", buildExternalTransferNote(isOutgoing = false, counterparty = "父母", userNote = "12月生活費"))
        assertEquals("轉給他人", buildExternalTransferNote(isOutgoing = true, counterparty = "   ", userNote = ""))
    }

    @Test
    fun preferredCashAccount_skipsLockedAccountsAndReturnsNullWhenAllLocked() {
        val lockedCash = AccountWithBalance(
            account = AccountEntity(
                id = 1L,
                name = "現金",
                type = AccountType.CASH,
                initialBalance = 5_000L,
                isLocked = true
            ),
            currentBalance = 5_000L,
            transactionCount = 0
        )
        val lockedBank = AccountWithBalance(
            account = AccountEntity(
                id = 2L,
                name = "緊急預備金",
                type = AccountType.BANK,
                initialBalance = 100_000L,
                isLocked = true
            ),
            currentBalance = 100_000L,
            transactionCount = 0
        )
        val unlockedBank = AccountWithBalance(
            account = AccountEntity(
                id = 3L,
                name = "玉山銀行",
                type = AccountType.BANK,
                initialBalance = 20_000L,
                isLocked = false
            ),
            currentBalance = 20_000L,
            transactionCount = 0
        )

        val picked = findPreferredCashAccount(listOf(lockedCash, lockedBank, unlockedBank))
        assertEquals(3L, picked?.account?.id)

        val noneAvailable = findPreferredCashAccount(listOf(lockedCash, lockedBank))
        assertEquals(null, noneAvailable)
    }

    @Test
    fun availableCashSummary_sumsUnlockedCashAccountsAndExcludesBankOrLockedCash() {
        val accounts = listOf(
            AccountWithBalance(
                account = AccountEntity(id = 1L, name = "現金", type = AccountType.CASH, initialBalance = 3_000L),
                currentBalance = 2_450L,
                transactionCount = 4
            ),
            AccountWithBalance(
                account = AccountEntity(id = 2L, name = "零用錢包", type = AccountType.CASH, initialBalance = 1_000L),
                currentBalance = 550L,
                transactionCount = 2
            ),
            AccountWithBalance(
                account = AccountEntity(
                    id = 3L,
                    name = "緊急預備現金",
                    type = AccountType.CASH,
                    initialBalance = 10_000L,
                    isLocked = true
                ),
                currentBalance = 10_000L,
                transactionCount = 0
            ),
            AccountWithBalance(
                account = AccountEntity(id = 4L, name = "玉山銀行", type = AccountType.BANK, initialBalance = 50_000L),
                currentBalance = 50_000L,
                transactionCount = 5
            )
        )

        val summary = calculateAvailableCashSummary(accounts)
        assertEquals(3_000L, summary.availableCashBalance)
        assertEquals(2, summary.cashAccountCount)
        assertEquals(1, summary.lockedCashAccountCount)
    }

    @Test
    fun balanceRatioChart_calculatesRemainingPercentageAndHandlesOverdraft() {
        val normalSummary = RolloverBalanceCalculator.calculate(
            carryOverBalance = 2_000L,
            monthlyAggregate = MonthlyAggregate(
                totalIncome = 8_000L,
                livingAllowanceIncome = 8_000L,
                otherIncome = 0L,
                totalExpense = 3_500L
            )
        )
        val normalChart = PieChartCalculator.buildBalanceRatioChart(normalSummary)
        assertFalse(normalChart.isEmpty)
        assertFalse(normalChart.isOverdraft)
        assertEquals("結餘佔 65.0%", normalChart.centerTitle)
        assertEquals(6_500L, normalChart.centerAmount)
        val remainingSlice = normalChart.slices.first { it.id == "balance_remaining" }
        val spentSlice = normalChart.slices.first { it.id == "balance_spent" }
        assertEquals(65.0, remainingSlice.percentage, 0.001)
        assertEquals(35.0, spentSlice.percentage, 0.001)

        val overdraftSummary = RolloverBalanceCalculator.calculate(
            carryOverBalance = 0L,
            monthlyAggregate = MonthlyAggregate(
                totalIncome = 10_000L,
                livingAllowanceIncome = 10_000L,
                otherIncome = 0L,
                totalExpense = 12_000L
            )
        )
        val overdraftChart = PieChartCalculator.buildBalanceRatioChart(overdraftSummary)
        assertFalse(overdraftChart.isEmpty)
        assertTrue(overdraftChart.isOverdraft)
        assertEquals(2_000L, overdraftChart.overdraftAmount)
        assertEquals("結餘 0.0% · 透支", overdraftChart.centerTitle)
        assertEquals(0.0, overdraftChart.slices.first { it.id == "balance_remaining" }.percentage, 0.001)
        assertEquals(100.0, overdraftChart.slices.first { it.id == "balance_spent" }.percentage, 0.001)
    }

    @Test
    fun reconcilePlan_computesShortageSurplusAndBalancedCorrectly() {
        // 帳面 1850，實際只有 1600 -> 短少 250 -> 需補記支出 250
        val shortage = calculateReconcilePlan(currentBalance = 1_850L, targetBalance = 1_600L)
        assertFalse(shortage.isBalanced)
        assertEquals(-250L, shortage.difference)
        assertEquals(250L, shortage.absoluteDiff)
        assertEquals(TransactionType.EXPENSE, shortage.adjustmentType)

        // 帳面 1850，實際有 2100 -> 多出 250 -> 需補記收入 250
        val surplus = calculateReconcilePlan(currentBalance = 1_850L, targetBalance = 2_100L)
        assertFalse(surplus.isBalanced)
        assertEquals(250L, surplus.difference)
        assertEquals(250L, surplus.absoluteDiff)
        assertEquals(TransactionType.INCOME, surplus.adjustmentType)

        // 帳面與實際相同 -> 已平衡，不需調整
        val exact = calculateReconcilePlan(currentBalance = 1_850L, targetBalance = 1_850L)
        assertTrue(exact.isBalanced)
        assertEquals(0L, exact.difference)
        assertEquals(null, exact.adjustmentType)
    }

    @Test
    fun stockPnlNotificationFormatter_formatsProfitLossAndSchedule1330() {
        val profitSummary = StockValuationCalculator.summarize(
            listOf(
                StockHoldingEntity(
                    id = 1L,
                    symbol = "2330",
                    resolvedSymbol = "2330.TW",
                    name = "台積電",
                    shares = 100.0,
                    averageCost = 900.0,
                    lastPrice = 1080.0,
                    currency = "TWD",
                    exchangeRateToTwd = 1.0
                )
            )
        )
        val profitMsg = StockPnlNotificationFormatter.format(profitSummary)
        assertTrue(profitMsg.title.contains("賺"))
        // 2330: 108,000 - (153 + 324) - 90,000 = +17,523 (+19.47%)
        assertTrue(profitMsg.title.contains("+19.47%"))
        assertTrue(profitMsg.expandedBody.contains("台積電"))

        val lossSummary = StockValuationCalculator.summarize(
            listOf(
                StockHoldingEntity(
                    id = 2L,
                    symbol = "0050",
                    resolvedSymbol = "0050.TW",
                    name = "元大台灣50",
                    shares = 100.0,
                    averageCost = 200.0,
                    lastPrice = 180.0,
                    previousClose = 185.0,
                    currency = "TWD",
                    exchangeRateToTwd = 1.0
                )
            )
        )
        val lossMsg = StockPnlNotificationFormatter.format(lossSummary)
        assertTrue(lossMsg.title.contains("賠"))
        // 0050 ETF: 18,000 - (25 + 18) - 20,000 = -2,043 (-10.22%)
        assertTrue(lossMsg.title.contains("-10.22%"))
        assertTrue(lossMsg.shortBody.contains("今日"))

        // 驗證 13:30 排程：13:00 時排今天 13:30；13:30 時排明天 13:30
        val zone = java.time.ZoneId.of("Asia/Taipei")
        val beforeClose = java.time.ZonedDateTime.of(2026, 12, 7, 13, 0, 0, 0, zone)
        val triggerSameDay = StockPnlScheduler.computeNextTriggerMillis(13, 30, beforeClose)
        val expectedSameDay = java.time.ZonedDateTime.of(2026, 12, 7, 13, 30, 0, 0, zone)
            .toInstant().toEpochMilli()
        assertEquals(expectedSameDay, triggerSameDay)

        val atClose = java.time.ZonedDateTime.of(2026, 12, 7, 13, 30, 0, 0, zone)
        val triggerNextDay = StockPnlScheduler.computeNextTriggerMillis(13, 30, atClose)
        val expectedNextDay = java.time.ZonedDateTime.of(2026, 12, 8, 13, 30, 0, 0, zone)
            .toInstant().toEpochMilli()
        assertEquals(expectedNextDay, triggerNextDay)
    }

    @Test
    fun stockTotalCostInput_derivesExactPerShareCostAndAlignsTaiwanBrokeragePnl() {
        // 0050 ETF: 51 * 91.65 = 4674.15 -> 4674, 賣出手續費 6, ETF證交稅(0.1%) 4 -> 損益 4674 - 10 - 4700 = -36
        val avg0050 = StockValuationCalculator.calculateAverageCostFromTotalCost(4_700.0, 51.0)
        val eval0050 = StockValuationCalculator.evaluate(
            StockHoldingEntity(
                id = 1L,
                symbol = "0050",
                resolvedSymbol = "0050.TW",
                name = "元大台灣50",
                shares = 51.0,
                averageCost = avg0050,
                lastPrice = 91.65,
                previousClose = 96.40,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        )
        assertEquals(4_700L, eval0050.costBasisTwd)
        assertEquals(4_674L, eval0050.marketValueTwd)
        assertEquals(6L, eval0050.estimatedSellFeeTwd)
        assertEquals(4L, eval0050.estimatedSellTaxTwd)
        assertEquals(-36L, eval0050.unrealizedPnlTwd)
        assertEquals((-36.0 / 4_700.0) * 100.0, eval0050.unrealizedPnlPercent, 0.0001)
        assertEquals(-4.9274, eval0050.dailyChangePercent, 0.01)

        // 0056 ETF: 26 * 46.57 = 1210.82 -> 1210, 賣出手續費 1, ETF證交稅 1 -> 損益 1210 - 2 - 1431 = -223
        val avg0056 = StockValuationCalculator.calculateAverageCostFromTotalCost(1_431.0, 26.0)
        val eval0056 = StockValuationCalculator.evaluate(
            StockHoldingEntity(
                id = 2L,
                symbol = "0056",
                resolvedSymbol = "0056.TW",
                name = "元大高股息",
                shares = 26.0,
                averageCost = avg0056,
                lastPrice = 46.57,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        )
        assertEquals(1_431L, eval0056.costBasisTwd)
        assertEquals(1_210L, eval0056.marketValueTwd)
        assertEquals(1L, eval0056.estimatedSellFeeTwd)
        assertEquals(1L, eval0056.estimatedSellTaxTwd)
        assertEquals(-223L, eval0056.unrealizedPnlTwd)

        // 00981A 主動式 ETF: 4 * 21.3 = 85.2 -> 85, 最低賣出手續費 1, 證交稅 0 -> 損益 85 - 1 - 118 = -34 (-28.81%，完全對齊券商)
        val avg00981A = StockValuationCalculator.calculateAverageCostFromTotalCost(118.0, 4.0)
        val eval00981A = StockValuationCalculator.evaluate(
            StockHoldingEntity(
                id = 3L,
                symbol = "00981A",
                resolvedSymbol = "00981A.TW",
                name = "主動統一台股增長",
                shares = 4.0,
                averageCost = avg00981A,
                lastPrice = 21.3,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        )
        assertEquals(118L, eval00981A.costBasisTwd)
        assertEquals(85L, eval00981A.marketValueTwd)
        assertEquals(1L, eval00981A.estimatedSellFeeTwd)
        assertEquals(0L, eval00981A.estimatedSellTaxTwd)
        assertEquals(-34L, eval00981A.unrealizedPnlTwd)
        assertEquals(-28.8135, eval00981A.unrealizedPnlPercent, 0.01)

        // 債券 ETF (00679B)：2026-12-31 前免徵證交稅，僅收賣出手續費；2027-01-01 起依現行法定期間回復 0.1% 證交稅
        val bondCostsExempt = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "00679B",
            currency = "TWD",
            marketValueTwd = 30_000L,
            asOfDate = LocalDate.of(2026, 12, 31)
        )
        assertEquals(42L, bondCostsExempt.first)
        assertEquals(0L, bondCostsExempt.second)

        val bondCostsPostExpiry = StockValuationCalculator.estimateTaiwanSellCosts(
            symbol = "00679B",
            currency = "TWD",
            marketValueTwd = 30_000L,
            asOfDate = LocalDate.of(2027, 1, 1)
        )
        assertEquals(42L, bondCostsPostExpiry.first)
        assertEquals(30L, bondCostsPostExpiry.second)
    }

    @Test
    fun stockBrokerageCalibration_alignsExactMarketValueAndPnlAndTracksFuturePriceChanges() {
        val avg0050 = StockValuationCalculator.calculateAverageCostFromTotalCost(4_700.0, 51.0)
        val raw0050 = StockValuationCalculator.evaluate(
            StockHoldingEntity(
                id = 1L,
                symbol = "0050",
                resolvedSymbol = "0050.TW",
                name = "元大台灣50",
                shares = 51.0,
                averageCost = avg0050,
                lastPrice = 91.65,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        )
        // 0050 市值校準：4,670 - 4,674 = -4；損益在市值校準後為 -40，券商 -42 -> 損益微調 -2
        val mvAdj0050 = StockValuationCalculator.calculateMarketValueAdjustment(4_670L, raw0050.marketValueTwd)
        assertEquals(-4L, mvAdj0050)
        val mvOnly0050 = StockValuationCalculator.evaluate(raw0050.holding.copy(marketValueAdjustmentTwd = mvAdj0050))
        assertEquals(4_670L, mvOnly0050.marketValueTwd)
        assertEquals(-40L, mvOnly0050.unrealizedPnlTwd)

        val pnlAdj0050 = StockValuationCalculator.calculatePnlAdjustment(-42L, mvOnly0050.unrealizedPnlTwd)
        assertEquals(-2L, pnlAdj0050)

        val calibrated0050Entity = raw0050.holding.copy(
            marketValueAdjustmentTwd = mvAdj0050,
            pnlAdjustmentTwd = pnlAdj0050
        )
        val calibrated0050 = StockValuationCalculator.evaluate(calibrated0050Entity)
        assertEquals(4_670L, calibrated0050.marketValueTwd)
        assertEquals(-42L, calibrated0050.unrealizedPnlTwd)
        assertEquals(-0.8936, calibrated0050.unrealizedPnlPercent, 0.01)

        // 0056 市值與損益雙重校準：市值 1,210 -> 1,208 (-2)，累積損益 -> -230 (-16.07%)
        val avg0056 = StockValuationCalculator.calculateAverageCostFromTotalCost(1_431.0, 26.0)
        val raw0056 = StockValuationCalculator.evaluate(
            StockHoldingEntity(
                id = 2L,
                symbol = "0056",
                resolvedSymbol = "0056.TW",
                name = "元大高股息",
                shares = 26.0,
                averageCost = avg0056,
                lastPrice = 46.57,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        )
        val mvAdj0056 = StockValuationCalculator.calculateMarketValueAdjustment(1_208L, raw0056.marketValueTwd)
        assertEquals(-2L, mvAdj0056)
        val mvOnly0056 = StockValuationCalculator.evaluate(raw0056.holding.copy(marketValueAdjustmentTwd = mvAdj0056))
        val pnlAdj0056 = StockValuationCalculator.calculatePnlAdjustment(-230L, mvOnly0056.unrealizedPnlTwd)
        assertEquals(-5L, pnlAdj0056)
        val calibrated0056Entity = raw0056.holding.copy(
            marketValueAdjustmentTwd = mvAdj0056,
            pnlAdjustmentTwd = pnlAdj0056
        )

        val entity00981A = StockHoldingEntity(
            id = 3L,
            symbol = "00981A",
            resolvedSymbol = "00981A.TW",
            name = "主動統一台股增長",
            shares = 4.0,
            averageCost = StockValuationCalculator.calculateAverageCostFromTotalCost(118.0, 4.0),
            lastPrice = 21.3,
            currency = "TWD",
            exchangeRateToTwd = 1.0
        )

        // 三檔總合完全對齊券商：總市值 4670 + 1208 + 85 = 5,963；總損益 -42 - 230 - 34 = -306
        val summary = StockValuationCalculator.summarize(
            listOf(calibrated0050Entity, calibrated0056Entity, entity00981A)
        )
        assertEquals(5_963L, summary.totalMarketValueTwd)
        assertEquals(-306L, summary.totalUnrealizedPnlTwd)

        // 驗證持股比例 % 與最大持股：0050 (78.32%)、0056 (20.26%)、00981A (1.43%)，加總 100%
        assertEquals("0050", summary.largestHolding?.holding?.symbol)
        val item0050 = summary.items.first { it.holding.symbol == "0050" }
        val item0056 = summary.items.first { it.holding.symbol == "0056" }
        val item00981A = summary.items.first { it.holding.symbol == "00981A" }
        assertEquals((4_670.0 / 5_963.0) * 100.0, item0050.allocationPercent, 0.01)
        assertEquals((1_208.0 / 5_963.0) * 100.0, item0056.allocationPercent, 0.01)
        assertEquals((85.0 / 5_963.0) * 100.0, item00981A.allocationPercent, 0.01)
        assertEquals(100.0, summary.items.sumOf { it.allocationPercent }, 0.001)

        // 驗證隔天 0050 股價上漲至 95.00 時，市值與損益皆動態跟隨上漲（非寫死）
        val nextDay0050 = StockValuationCalculator.evaluate(
            calibrated0050Entity.copy(lastPrice = 95.00)
        )
        // 51 * 95 = 4845 -> 校準後市值 4841；fee=6, tax=4 -> 4841 - 10 - 4700 - 2 = +129
        assertEquals(4_841L, nextDay0050.marketValueTwd)
        assertEquals(129L, nextDay0050.unrealizedPnlTwd)
    }

    @Test
    fun cardRewards_calculatesPointsAndCashbackCorrectly() {
        val ctbcLinePay = PaymentCardWithStats(
            card = PaymentCardEntity(
                id = 1L,
                name = "中信 LINE Pay 簽帳卡",
                cardType = CardType.DEBIT,
                bankCode = "822",
                linkedAccountId = 2L,
                rewardType = CardRewardType.POINTS,
                rewardRatePercent = 1.0,
                rewardName = "LINE POINTS"
            ),
            linkedAccountName = "中國信託",
            linkedAccountBalance = 15_000L,
            monthlySpent = 3_500L,
            totalSpent = 24_800L,
            transactionCount = 12
        )
        val cashbackCard = PaymentCardWithStats(
            card = PaymentCardEntity(
                id = 2L,
                name = "永豐大戶卡",
                cardType = CardType.CREDIT,
                bankCode = "807",
                linkedAccountId = 10L,
                creditLimit = 50_000L,
                rewardType = CardRewardType.CASHBACK,
                rewardRatePercent = 2.0,
                rewardName = "現金回饋"
            ),
            linkedAccountName = "永豐大戶卡",
            linkedAccountBalance = -5_000L,
            monthlySpent = 5_000L,
            totalSpent = 18_000L,
            transactionCount = 8
        )

        assertTrue(ctbcLinePay.hasReward)
        assertEquals(35L, ctbcLinePay.monthlyRewardAmount)
        assertEquals(248L, ctbcLinePay.totalRewardAmount)
        assertEquals("1% LINE POINTS", ctbcLinePay.formatRewardBadge())
        assertEquals("35 LINE POINTS", ctbcLinePay.formatMonthlyReward())

        assertTrue(cashbackCard.hasReward)
        assertEquals(100L, cashbackCard.monthlyRewardAmount)
        assertEquals(360L, cashbackCard.totalRewardAmount)
        assertEquals("NT$100", cashbackCard.formatMonthlyReward())

        val summary = CardPortfolioSummary(
            cards = listOf(ctbcLinePay, cashbackCard),
            totalMonthlySpent = 8_500L,
            totalAccumulatedSpent = 42_800L,
            totalCreditLimit = 50_000L,
            totalCreditUsed = 5_000L
        )
        assertTrue(summary.hasAnyRewardCards)
        assertEquals(100L, summary.totalMonthlyCashback)
        assertEquals(360L, summary.totalAccumulatedCashback)
        assertEquals(35L, summary.totalMonthlyPoints)
        assertEquals(248L, summary.totalAccumulatedPoints)
    }

    @Test
    fun dailyAverageExpense_usesElapsedDaysForCurrentMonthAndFullDaysForPastMonth() {
        val today = java.time.LocalDate.of(2026, 12, 7)

        // 當月（12月，已過 7 天，共 31 天）：14,004 / 7 = 2,000.57 -> 2,001；全月均攤 14,004 / 31 = 451.74 -> 452
        val currentMonth = RolloverBalanceCalculator.calculateDailyAverage(
            totalExpense = 14_004L,
            yearMonth = java.time.YearMonth.of(2026, 12),
            today = today
        )
        assertTrue(currentMonth.isCurrentMonth)
        assertEquals(7, currentMonth.effectiveDays)
        assertEquals(31, currentMonth.daysInMonth)
        assertEquals(2_001L, currentMonth.dailyAverage)
        assertEquals(452L, currentMonth.fullMonthAverage)

        // 歷史月（11月，全月 30 天）：15,000 / 30 = 500
        val pastMonth = RolloverBalanceCalculator.calculateDailyAverage(
            totalExpense = 15_000L,
            yearMonth = java.time.YearMonth.of(2026, 11),
            today = today
        )
        assertFalse(pastMonth.isCurrentMonth)
        assertEquals(30, pastMonth.effectiveDays)
        assertEquals(30, pastMonth.daysInMonth)
        assertEquals(500L, pastMonth.dailyAverage)
        assertEquals(500L, pastMonth.fullMonthAverage)

        // 0 支出時應為 0
        val emptyMonth = RolloverBalanceCalculator.calculateDailyAverage(
            totalExpense = 0L,
            yearMonth = java.time.YearMonth.of(2026, 12),
            today = today
        )
        assertEquals(0L, emptyMonth.dailyAverage)
        assertEquals(0L, emptyMonth.fullMonthAverage)
    }

    @Test
    fun cardRewardExclusions_detectsTaiwanNonRewardMerchantsAndCalculatesEligibleSpendOnly() {
        // 驗證 2025-2026 台灣主要銀行與中信 LINE Pay 常見不回饋項目偵測
        assertEquals(
            "convenience_store",
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .detectExclusion("餐飲", "點心", "7-11 買咖啡")?.group?.id
        )
        assertEquals(
            "pxmart",
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .detectExclusion("日常", null, "大全聯採買日用品")?.group?.id
        )
        assertEquals(
            "telecom",
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .detectExclusion("電話費", null, "中華電信月租")?.group?.id
        )
        assertEquals(
            "utilities",
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .detectExclusion("帳單", null, "台電電費")?.group?.id
        )
        assertEquals(
            "taxes_and_fines",
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .detectExclusion("其他", null, "房屋稅繳稅")?.group?.id
        )
        assertEquals(
            "small_amount_platform",
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .detectExclusion("餐飲", "午餐", "麥當勞套餐")?.group?.id
        )
        assertEquals(
            "finance_europe_other",
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .detectExclusion("餘額打平", null, "")?.group?.id
        )
        // 一般餐廳消費應回傳 null（具回饋資格）
        assertEquals(
            null,
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .detectExclusion("餐飲", "晚餐", "巷口牛肉麵")
        )

        // 驗證只針對符合回饋的消費計算點數：本月刷 13,500，其中電話費 12,345 排除，僅 1,155 計 1% -> 12 點
        val ctbcWithExcluded = PaymentCardWithStats(
            card = PaymentCardEntity(
                id = 10L,
                name = "中信 LINE Pay 簽帳卡",
                cardType = CardType.DEBIT,
                bankCode = "822",
                linkedAccountId = 2L,
                rewardType = CardRewardType.POINTS,
                rewardRatePercent = 1.0,
                rewardName = "LINE POINTS"
            ),
            linkedAccountName = "中國信託",
            linkedAccountBalance = 20_000L,
            monthlySpent = 13_500L,
            totalSpent = 25_000L,
            monthlyRewardEligibleSpent = 1_155L,
            totalRewardEligibleSpent = 10_000L,
            transactionCount = 10
        )
        assertEquals(12_345L, ctbcWithExcluded.monthlyExcludedFromRewardSpent)
        assertEquals(15_000L, ctbcWithExcluded.totalExcludedFromRewardSpent)
        assertEquals(12L, ctbcWithExcluded.monthlyRewardAmount)
        assertEquals(100L, ctbcWithExcluded.totalRewardAmount)
    }

    @Test
    fun remoteRewardExclusionRules_normalizesGithubUrlsAndParsesJsonSafely() {
        val managerCompanion = com.example.accounting.data.remote.RewardExclusionRuleManager
        val expectedRaw = "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/main/reward_exclusions.json"

        // 直接輸入 Raw 網址
        assertEquals(expectedRaw, managerCompanion.normalizeAndValidateUrl(expectedRaw).getOrThrow())

        // S12：貼入 GitHub 永久連結（含 40 碼 commit SHA）時必須保留該 commit SHA 鎖定版本，不可降級改寫為可變的 main 分支
        val permalink =
            "https://github.com/Jimmy072021/accounting-rules/blob/94ed938e8e1b59a22645653cb7fed25cae944dac/reward_exclusions.json"
        val expectedPinnedRaw =
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/94ed938e8e1b59a22645653cb7fed25cae944dac/reward_exclusions.json"
        assertEquals(expectedPinnedRaw, managerCompanion.normalizeAndValidateUrl(permalink).getOrThrow())

        // 不安全的 HTTP、非白名單網域與非 .json 檔案必須被拒絕
        assertTrue(managerCompanion.normalizeAndValidateUrl("http://raw.githubusercontent.com/a/b/main/x.json").isFailure)
        assertTrue(managerCompanion.normalizeAndValidateUrl("https://evil.example.com/rules.json").isFailure)
        assertTrue(managerCompanion.normalizeAndValidateUrl("https://raw.githubusercontent.com/a/b/main/readme.md").isFailure)

        // 解析 JSON 並自動過濾單字元誤殺關鍵字（例如 "電"）
        val sampleJson = """
            {
              "schemaVersion": 1,
              "updatedAt": "2026-05-01",
              "updatedLabel": "2026 年 5 月更新",
              "bankNotes": ["測試提醒"],
              "groups": [
                {
                  "id": "custom_store",
                  "title": "測試排除商店",
                  "badge": "新制",
                  "summary": "測試描述",
                  "examples": "測試商店",
                  "keywords": ["電", "測試商店", "TESTSTORE"],
                  "hint": "測試不回饋"
                }
              ]
            }
        """.trimIndent()
        val parsed = com.example.accounting.domain.calculator.CardRewardExclusionRules
            .parseRuleSetJson(sampleJson, isFromRemote = true)
            .getOrThrow()
        assertEquals("2026-05-01", parsed.updatedAt)
        assertEquals(1, parsed.groups.size)
        assertEquals(listOf("測試商店", "teststore"), parsed.groups.first().keywords)

        // 空 groups 或不支援版本應回傳失敗，不覆蓋內建規則
        assertTrue(
            com.example.accounting.domain.calculator.CardRewardExclusionRules
                .parseRuleSetJson("""{"schemaVersion": 99, "groups": []}""").isFailure
        )

        // 驗證 schemaVersion 2（含 excludedGroups、rewardedGroups、coveredIssuers 與各銀行 rewarded/excluded）
        val v2Json = """
            {
              "schemaVersion": 2,
              "updatedAt": "2026-12-07",
              "updatedLabel": "2026 全台灣發卡銀行規則整理",
              "coveredIssuers": ["中國信託銀行", "國泰世華銀行"],
              "bankNotes": ["全行共通原則"],
              "bankSpecificNotes": [
                {
                  "bank": "中國信託銀行",
                  "bankCodes": ["822"],
                  "rewarded": ["一般餐廳與網購", "LINE Pay 簽帳卡 1%"],
                  "excluded": ["四大超商", "全聯與大全聯"]
                },
                {
                  "bank": "國泰世華銀行",
                  "note": "一般消費排除超商與全聯"
                }
              ],
              "rewardedGroups": [
                {
                  "id": "general_dining",
                  "title": "一般餐廳",
                  "badge": "核心回饋",
                  "summary": "實體餐廳與百貨",
                  "examples": "餐廳、百貨",
                  "keywords": ["餐廳", "百貨"],
                  "hint": "一般消費"
                }
              ],
              "excludedGroups": [
                {
                  "id": "convenience_store",
                  "title": "四大超商",
                  "badge": "地雷",
                  "summary": "四大超商均排除",
                  "examples": "7-11、全家",
                  "keywords": ["7-11", "全家"],
                  "hint": "超商不回饋"
                }
              ]
            }
        """.trimIndent()
        val parsedV2 = com.example.accounting.domain.calculator.CardRewardExclusionRules
            .parseRuleSetJson(v2Json, isFromRemote = true)
            .getOrThrow()
        assertEquals(2, parsedV2.schemaVersion)
        assertEquals(2, parsedV2.coveredIssuers.size)
        assertEquals(1, parsedV2.rewardedGroups.size)
        assertEquals(1, parsedV2.groups.size)
        assertEquals(2, parsedV2.bankSpecificNotes.size)
        assertEquals(listOf("822"), parsedV2.bankSpecificNotes[0].bankCodes)
        assertEquals(2, parsedV2.bankSpecificNotes[0].rewarded.size)
        assertEquals(2, parsedV2.bankSpecificNotes[0].excluded.size)
        // 未寫 bankCodes 時也能由銀行名稱自動推斷國泰世華代碼 013
        assertEquals(listOf("013"), parsedV2.bankSpecificNotes[1].bankCodes)
    }

    @Test
    fun cardPresetsCatalog_coversAllMajorTaiwanBanksAndParsesRemoteJsonSafely() {
        val builtIn = com.example.accounting.domain.calculator.CardRewardPresetsCatalog.builtInCatalog
        val coveredCodes = builtIn.presets.map { it.bankCode }.toSet()
        // 驗證涵蓋台灣主要民營、外商、八大公股、純網銀與中華郵政
        val requiredCodes = listOf(
            "822", "013", "808", "812", "012", "807",
            "810", "081", "052", "803", "017", "007",
            "008", "006", "009", "004", "005", "050",
            "103", "805", "809", "806", "011", "826",
            "824", "823", "048", "700"
        )
        requiredCodes.forEach { code ->
            assertTrue("Missing preset for Taiwan bank code $code", code in coveredCodes)
        }

        val ctbcDebits = com.example.accounting.domain.calculator.CardRewardPresetsCatalog.search(
            query = "822",
            cardTypeFilter = CardType.DEBIT
        )
        assertTrue(ctbcDebits.any { it.name.contains("LINE Pay") && it.rewardRatePercent == 1.0 })

        val samplePresetsJson = """
            {
              "schemaVersion": 1,
              "updatedAt": "2026-12-07",
              "updatedLabel": "2026 全台灣銀行卡片回饋庫",
              "cardPresets": [
                {
                  "id": "ctbc_linepay_debit",
                  "name": "中信 LINE Pay 簽帳金融卡",
                  "bankCode": "822",
                  "bankName": "中國信託",
                  "cardType": "DEBIT",
                  "rewardType": "POINTS",
                  "rewardRatePercent": 1.0,
                  "rewardName": "LINE POINTS",
                  "bonusHighlights": ["指定通路最高 15%"],
                  "exclusions": ["四大超商、全聯／大全聯不回饋"],
                  "note": "單筆四捨五入"
                }
              ]
            }
        """.trimIndent()
        val parsed = com.example.accounting.domain.calculator.CardRewardPresetsCatalog
            .parseCatalogJson(samplePresetsJson, isFromRemote = true)
            .getOrThrow()
        assertEquals(1, parsed.presets.size)
        assertEquals("822", parsed.presets.first().bankCode)
        assertEquals(CardType.DEBIT, parsed.presets.first().cardType)
        assertEquals(CardRewardType.POINTS, parsed.presets.first().rewardType)
        assertEquals(1.0, parsed.presets.first().rewardRatePercent, 0.001)
        assertEquals(1, parsed.presets.first().bonusHighlights.size)
        assertEquals(1, parsed.presets.first().exclusions.size)

        // 空陣列或異常版本須安全拒絕
        assertTrue(
            com.example.accounting.domain.calculator.CardRewardPresetsCatalog
                .parseCatalogJson("""{"schemaVersion": 1, "cardPresets": []}""").isFailure
        )
    }

    @Test
    fun discountedTransaction_computesOriginalAmountAndCalculatesCardRewardOnActualPaid() {
        // 原價 350 元，以 LINE POINTS 折抵 50 元，實付 300 元
        val partialDiscountTx = com.example.accounting.data.local.entity.TransactionEntity(
            id = 1L,
            type = TransactionType.EXPENSE,
            amount = 300L,
            discountAmount = 50L,
            discountLabel = "LINE POINTS",
            accountId = 2L,
            cardId = 10L,
            categoryId = 1L,
            timestamp = 1_765_000_000_000L,
            yearMonth = 202612,
            note = "聚餐折抵"
        )
        assertEquals(350L, partialDiscountTx.originalAmount)
        assertEquals(300L, partialDiscountTx.amount)

        // 全額折抵：原價 120 元，折抵 120 元，實付 0 元
        val fullDiscountTx = partialDiscountTx.copy(
            id = 2L,
            amount = 0L,
            discountAmount = 120L
        )
        assertEquals(120L, fullDiscountTx.originalAmount)
        assertEquals(0L, fullDiscountTx.amount)

        // 卡片回饋僅依實刷金額計算：300 * 1% = 3 點（全額折抵的 0 元不計回饋）
        val cardStats = PaymentCardWithStats(
            card = PaymentCardEntity(
                id = 10L,
                name = "中信 LINE Pay 簽帳卡",
                cardType = CardType.DEBIT,
                bankCode = "822",
                linkedAccountId = 2L,
                rewardType = CardRewardType.POINTS,
                rewardRatePercent = 1.0,
                rewardName = "LINE POINTS"
            ),
            linkedAccountName = "中國信託",
            linkedAccountBalance = 10_000L,
            monthlySpent = partialDiscountTx.amount + fullDiscountTx.amount,
            totalSpent = partialDiscountTx.amount + fullDiscountTx.amount,
            monthlyRewardEligibleSpent = partialDiscountTx.amount + fullDiscountTx.amount,
            totalRewardEligibleSpent = partialDiscountTx.amount + fullDiscountTx.amount,
            transactionCount = 2
        )
        assertEquals(300L, cardStats.monthlySpent)
        assertEquals(3L, cardStats.monthlyRewardAmount)
    }

    @Test
    fun cardRewardCalculator_supportsPercentageSpendPerUnitAndThresholds() {
        // 1. 花多少給一點：每消費 20 元給 1 點（未滿 20 元不給點）
        val spendPerPointCard = PaymentCardEntity(
            id = 20L,
            name = "紅利積點卡",
            cardType = CardType.CREDIT,
            linkedAccountId = 5L,
            creditLimit = 50_000L,
            rewardType = CardRewardType.POINTS,
            rewardName = "紅利點",
            rewardCalcMode = com.example.accounting.data.local.CardRewardCalcMode.SPEND_PER_UNIT,
            rewardSpendUnit = 20L,
            rewardUnitsPerSpend = 1.0,
            rewardBasis = com.example.accounting.data.local.CardRewardBasis.PER_TRANSACTION
        )
        val spendTxs = listOf(
            com.example.accounting.domain.calculator.CardExpenseRecord(20L, 202612, 19L, true),   // 未滿 20 -> 0 點
            com.example.accounting.domain.calculator.CardExpenseRecord(20L, 202612, 59L, true),   // 59 / 20 -> 2 點
            com.example.accounting.domain.calculator.CardExpenseRecord(20L, 202612, 100L, true),  // 100 / 20 -> 5 點
            com.example.accounting.domain.calculator.CardExpenseRecord(20L, 202612, 200L, false)  // 不回饋排除 -> 0 點
        )
        val spendBreakdown = com.example.accounting.domain.calculator.CardRewardCalculator.calculateForCard(
            card = spendPerPointCard,
            cardTransactions = spendTxs,
            currentYearMonth = 202612
        )
        assertEquals(7.0, spendBreakdown.monthlyRewardExact, 0.001)
        assertEquals(7.0, spendBreakdown.totalRewardExact, 0.001)
        val spendCardStats = PaymentCardWithStats(
            card = spendPerPointCard,
            linkedAccountName = "紅利積點卡",
            linkedAccountBalance = -378L,
            monthlySpent = 378L,
            totalSpent = 378L,
            transactionCount = 4,
            monthlyRewardEligibleSpent = 178L,
            totalRewardEligibleSpent = 178L,
            rewardBreakdown = spendBreakdown
        )
        assertEquals("每$20→1 紅利點", spendCardStats.formatRewardBadge())
        assertEquals("7 紅利點", spendCardStats.formatMonthlyReward())

        // 2. 單筆滿 100 才回饋 + 當月滿 3,000 才回饋（達標全額計）
        val thresholdFullCard = PaymentCardEntity(
            id = 21L,
            name = "滿額現金回饋卡",
            cardType = CardType.CREDIT,
            linkedAccountId = 6L,
            creditLimit = 60_000L,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 2.0,
            rewardName = "現金回饋",
            rewardCalcMode = com.example.accounting.data.local.CardRewardCalcMode.PERCENTAGE,
            rewardMinTxAmount = 100L,
            rewardMinMonthlySpend = 3_000L,
            rewardThresholdMode = com.example.accounting.data.local.CardRewardThresholdMode.FULL_WHEN_MET
        )
        // 當月：50（未達單筆100）+ 1,500 + 1,000 = 合格 2,500（未滿月門檻 3,000，還差 500 -> 當月回饋 0）
        // 上月：3,500（達月門檻 3,000 -> 上月回饋 3,500 * 2% = 70）
        val thresholdTxs = listOf(
            com.example.accounting.domain.calculator.CardExpenseRecord(21L, 202612, 50L, true),
            com.example.accounting.domain.calculator.CardExpenseRecord(21L, 202612, 1_500L, true),
            com.example.accounting.domain.calculator.CardExpenseRecord(21L, 202612, 1_000L, true),
            com.example.accounting.domain.calculator.CardExpenseRecord(21L, 202611, 3_500L, true)
        )
        val unmetBreakdown = com.example.accounting.domain.calculator.CardRewardCalculator.calculateForCard(
            card = thresholdFullCard,
            cardTransactions = thresholdTxs,
            currentYearMonth = 202612
        )
        assertFalse(unmetBreakdown.isMonthlyThresholdMet)
        assertEquals(2_500L, unmetBreakdown.monthlyQualifiedSpend)
        assertEquals(50L, unmetBreakdown.monthlyBelowMinTxSpend)
        assertEquals(500L, unmetBreakdown.monthlyThresholdShortfall)
        assertEquals(0.0, unmetBreakdown.monthlyRewardExact, 0.001)
        assertEquals(70.0, unmetBreakdown.totalRewardExact, 0.001)

        // 3. 僅超過門檻部分計算（月滿 3,000，本月刷 4,500 -> 僅就超過的 1,500 計 2% = 30）
        val excessOnlyCard = thresholdFullCard.copy(
            rewardMinTxAmount = 0L,
            rewardThresholdMode = com.example.accounting.data.local.CardRewardThresholdMode.EXCESS_ONLY
        )
        val excessBreakdown = com.example.accounting.domain.calculator.CardRewardCalculator.calculateForCard(
            card = excessOnlyCard,
            cardTransactions = listOf(
                com.example.accounting.domain.calculator.CardExpenseRecord(21L, 202612, 4_500L, true)
            ),
            currentYearMonth = 202612
        )
        assertTrue(excessBreakdown.isMonthlyThresholdMet)
        assertEquals(0L, excessBreakdown.monthlyThresholdShortfall)
        assertEquals(30.0, excessBreakdown.monthlyRewardExact, 0.001)
    }

    @Test
    fun cardRewardBasis_distinguishesPerTransactionVsMonthlyTotalAndPointsGrouping() {
        val base1PctCard = PaymentCardEntity(
            id = 30L,
            name = "中信 LINE Pay 簽帳卡",
            cardType = CardType.DEBIT,
            bankCode = "822",
            linkedAccountId = 2L,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "LINE POINTS",
            rewardCalcMode = com.example.accounting.data.local.CardRewardCalcMode.PERCENTAGE
        )
        // 兩筆 NT$49 + 一筆 NT$149（合計 NT$247）
        val txs = listOf(
            com.example.accounting.domain.calculator.CardExpenseRecord(30L, 202612, 49L, true),
            com.example.accounting.domain.calculator.CardExpenseRecord(30L, 202612, 49L, true),
            com.example.accounting.domain.calculator.CardExpenseRecord(30L, 202612, 149L, true)
        )

        // 1. 單筆四捨五入：49*1%=0.49->0, 49*1%=0.49->0, 149*1%=1.49->1 => 合計 1 點
        val perTxRound = com.example.accounting.domain.calculator.CardRewardCalculator.calculateForCard(
            card = base1PctCard.copy(
                rewardBasis = com.example.accounting.data.local.CardRewardBasis.PER_TRANSACTION,
                rewardRounding = com.example.accounting.data.local.CardRewardRounding.ROUND
            ),
            cardTransactions = txs,
            currentYearMonth = 202612
        )
        assertEquals(1.0, perTxRound.monthlyRewardExact, 0.001)

        // 2. D12 整月計算四捨五入：(49+49+149)=247 * 1% = 2.47 -> 四捨五入 2 點；跨月亦依各月各別進位後加總
        val monthlyRound = com.example.accounting.domain.calculator.CardRewardCalculator.calculateForCard(
            card = base1PctCard.copy(
                rewardBasis = com.example.accounting.data.local.CardRewardBasis.MONTHLY_TOTAL,
                rewardRounding = com.example.accounting.data.local.CardRewardRounding.ROUND
            ),
            cardTransactions = txs + listOf(
                com.example.accounting.domain.calculator.CardExpenseRecord(30L, 202611, 251L, true)
            ),
            currentYearMonth = 202612
        )
        assertEquals(2.0, monthlyRound.monthlyRewardExact, 0.001)
        // 202611: 251 * 1% = 2.51 -> 四捨五入 3 點；兩月合計 2 + 3 = 5 點
        assertEquals(5.0, monthlyRound.totalRewardExact, 0.001)

        // 3. 單筆無條件捨去：99*1%=0.99->0, 199*1%=1.99->1 => 合計 1 點
        val perTxFloor = com.example.accounting.domain.calculator.CardRewardCalculator.calculateForCard(
            card = base1PctCard.copy(
                rewardBasis = com.example.accounting.data.local.CardRewardBasis.PER_TRANSACTION,
                rewardRounding = com.example.accounting.data.local.CardRewardRounding.FLOOR
            ),
            cardTransactions = listOf(
                com.example.accounting.domain.calculator.CardExpenseRecord(30L, 202612, 99L, true),
                com.example.accounting.domain.calculator.CardExpenseRecord(30L, 202612, 199L, true)
            ),
            currentYearMonth = 202612
        )
        assertEquals(1.0, perTxFloor.monthlyRewardExact, 0.001)

        // 4. 花多少給一點（每 20 元給 1 點）：兩筆 15 元 -> 單筆 0 點，整月合併 (30/20) = 1 點
        val spendCard = base1PctCard.copy(
            rewardCalcMode = com.example.accounting.data.local.CardRewardCalcMode.SPEND_PER_UNIT,
            rewardSpendUnit = 20L,
            rewardUnitsPerSpend = 1.0
        )
        val twoSmallTxs = listOf(
            com.example.accounting.domain.calculator.CardExpenseRecord(30L, 202612, 15L, true),
            com.example.accounting.domain.calculator.CardExpenseRecord(30L, 202612, 15L, true)
        )
        assertEquals(
            0.0,
            com.example.accounting.domain.calculator.CardRewardCalculator.calculateMonthReward(
                spendCard.copy(rewardBasis = com.example.accounting.data.local.CardRewardBasis.PER_TRANSACTION),
                twoSmallTxs
            ),
            0.001
        )
        assertEquals(
            1.0,
            com.example.accounting.domain.calculator.CardRewardCalculator.calculateMonthReward(
                spendCard.copy(rewardBasis = com.example.accounting.data.local.CardRewardBasis.MONTHLY_TOTAL),
                twoSmallTxs
            ),
            0.001
        )

        // 5. 獨立回饋專區點數分組驗證（LINE POINTS 與 小樹點分開彙總）
        val card1 = PaymentCardWithStats(
            card = base1PctCard,
            linkedAccountName = "中國信託",
            linkedAccountBalance = 10_000L,
            monthlySpent = 2_000L,
            totalSpent = 5_000L,
            transactionCount = 4
        )
        val card2 = PaymentCardWithStats(
            card = base1PctCard.copy(id = 31L, name = "國泰 CUBE", rewardRatePercent = 3.0, rewardName = "小樹點"),
            linkedAccountName = "國泰 CUBE",
            linkedAccountBalance = -1_000L,
            monthlySpent = 1_000L,
            totalSpent = 4_000L,
            transactionCount = 2
        )
        val portfolio = CardPortfolioSummary(cards = listOf(card1, card2))
        assertEquals(2, portfolio.pointsGroups.size)
        assertEquals("小樹點", portfolio.pointsGroups[0].rewardName)
        assertEquals(30L, portfolio.pointsGroups[0].monthlyPoints)
        assertEquals(120L, portfolio.pointsGroups[0].totalPoints)
        assertEquals("LINE POINTS", portfolio.pointsGroups[1].rewardName)
        assertEquals(20L, portfolio.pointsGroups[1].monthlyPoints)
        assertEquals(50L, portfolio.pointsGroups[1].totalPoints)
    }

    @Test
    fun rewardHubSummary_mergesCardRewardsWithManualAdditionsAndDeductions() {
        val cashbackCard = PaymentCardWithStats(
            card = PaymentCardEntity(
                id = 40L,
                name = "永豐大戶現金卡",
                cardType = CardType.CREDIT,
                linkedAccountId = 8L,
                creditLimit = 80_000L,
                rewardType = CardRewardType.CASHBACK,
                rewardRatePercent = 2.0,
                rewardName = "現金回饋"
            ),
            linkedAccountName = "永豐大戶現金卡",
            linkedAccountBalance = -5_000L,
            monthlySpent = 5_000L,
            totalSpent = 10_000L,
            transactionCount = 5
        )
        val linePointsCard = PaymentCardWithStats(
            card = PaymentCardEntity(
                id = 41L,
                name = "中信 LINE Pay 卡",
                cardType = CardType.DEBIT,
                linkedAccountId = 2L,
                rewardType = CardRewardType.POINTS,
                rewardRatePercent = 1.0,
                rewardName = "LINE POINTS"
            ),
            linkedAccountName = "中國信託",
            linkedAccountBalance = 20_000L,
            monthlySpent = 3_000L,
            totalSpent = 8_000L,
            transactionCount = 4
        )
        val manuals = listOf(
            com.example.accounting.data.local.entity.ManualRewardEntity(
                id = 1L,
                rewardType = CardRewardType.CASHBACK,
                rewardName = "首刷禮",
                amount = 300L,
                yearMonth = 202612,
                note = "首刷加碼"
            ),
            com.example.accounting.data.local.entity.ManualRewardEntity(
                id = 2L,
                rewardType = CardRewardType.CASHBACK,
                rewardName = "上月活動",
                amount = 50L,
                yearMonth = 202611,
                note = "活動回饋"
            ),
            com.example.accounting.data.local.entity.ManualRewardEntity(
                id = 3L,
                rewardType = CardRewardType.POINTS,
                rewardName = "LINE POINTS",
                amount = 200L,
                yearMonth = 202612,
                note = "原有餘額"
            ),
            com.example.accounting.data.local.entity.ManualRewardEntity(
                id = 4L,
                rewardType = CardRewardType.POINTS,
                rewardName = "LINE POINTS",
                amount = -40L,
                yearMonth = 202612,
                note = "點數兌換"
            ),
            com.example.accounting.data.local.entity.ManualRewardEntity(
                id = 5L,
                rewardType = CardRewardType.POINTS,
                rewardName = "OPENPOINT",
                amount = 120L,
                yearMonth = 202611,
                note = "超商活動原有餘額"
            )
        )

        val hub = com.example.accounting.data.local.model.RewardHubSummary(
            cardPortfolio = CardPortfolioSummary(cards = listOf(cashbackCard, linePointsCard)),
            manualRewards = manuals,
            currentYearMonth = 202612
        )

        // 現金：卡片本月 100 + 手動本月 300 = 400；卡片累計 200 + 手動累計 350 = 550
        assertTrue(hub.hasAnyCashback)
        assertTrue(hub.hasAnyPoints)
        assertTrue(hub.hasAnyRewards)
        assertEquals(300L, hub.manualMonthlyCashback)
        assertEquals(350L, hub.manualTotalCashback)
        assertEquals(400L, hub.monthlyCashbackTotal)
        assertEquals(550L, hub.totalCashbackTotal)

        // 點數總計：卡片本月 30 + 手動本月 (200 - 40 = 160) = 190；卡片累計 80 + 手動累計 (200 - 40 + 120 = 280) = 360
        assertEquals(160L, hub.manualMonthlyPoints)
        assertEquals(280L, hub.manualTotalPoints)
        assertEquals(190L, hub.monthlyPointsTotal)
        assertEquals(360L, hub.totalPointsTotal)

        // 點數分組整合（包含僅由手動建立的 OPENPOINT）
        assertEquals(2, hub.mergedPointsGroups.size)
        val lineGroup = hub.mergedPointsGroups[0]
        assertEquals("LINE POINTS", lineGroup.rewardName)
        assertEquals(190L, lineGroup.monthlyPoints)
        assertEquals(240L, lineGroup.totalPoints)
        assertEquals(1, lineGroup.cardCount)
        assertEquals(2, lineGroup.manualEntryCount)

        val openGroup = hub.mergedPointsGroups[1]
        assertEquals("OPENPOINT", openGroup.rewardName)
        assertEquals(0L, openGroup.monthlyPoints)
        assertEquals(120L, openGroup.totalPoints)
        assertEquals(0, openGroup.cardCount)
        assertEquals(1, openGroup.manualEntryCount)
    }

    @Test
    fun legalClauses_discloseAllActualNetworkHostsAndTaiwanStatutoryProtections() {
        val privacyText = com.example.accounting.security.LegalClauses.privacyAndSecuritySections
            .flatMap { listOf(it.title) + it.bullets }
            .joinToString("\n")
        val disclaimerText = com.example.accounting.security.LegalClauses.financialDisclaimerSections
            .flatMap { listOf(it.title) + it.bullets }
            .joinToString("\n")

        // 隱私與安全政策必須如實揭露所有實際網路端點、換機傳輸、小工具界線與個資權利
        assertTrue(privacyText.contains("mis.twse.com.tw"))
        assertTrue(privacyText.contains("Yahoo Finance"))
        assertTrue(privacyText.contains("raw.githubusercontent.com"))
        assertTrue(privacyText.contains("gist.githubusercontent.com"))
        assertTrue(privacyText.contains("FLAG_SECURE"))
        assertTrue(privacyText.contains("桌面小工具"))
        assertTrue(privacyText.contains("個人資料保護法"))

        // 免責條款必須涵蓋投顧界線、回饋範本庫免責、商標指示性使用、民法222與消保法保留
        assertTrue(disclaimerText.contains("證券投資顧問"))
        assertTrue(disclaimerText.contains("GitHub"))
        assertTrue(disclaimerText.contains("商標"))
        assertTrue(disclaimerText.contains("民法"))
        assertTrue(disclaimerText.contains("222"))
        assertTrue(disclaimerText.contains("消費者保護法"))
        assertTrue(disclaimerText.contains("中華民國"))
    }

    @Test
    fun d2_cardRewardCalculator_bigDecimalAvoidsDoubleFloorOffByOne() {
        val trickyCases = listOf(
            Triple(2.8, 2_750L, 77.0),   // 2750 * 2.8% = 77.0（Double 下為 76.99999999999999）
            Triple(0.7, 11_000L, 77.0),  // 11000 * 0.7% = 77.0（Double 下為 76.99999999999999）
            Triple(0.57, 10_000L, 57.0)  // 10000 * 0.57% = 57.0（Double 下為 56.99999999999999）
        )
        trickyCases.forEach { (ratePercent, amount, expectedReward) ->
            val card = PaymentCardEntity(
                id = 99L,
                name = "精度測試卡",
                cardType = CardType.CREDIT,
                linkedAccountId = 1L,
                rewardType = CardRewardType.CASHBACK,
                rewardRatePercent = ratePercent,
                rewardCalcMode = CardRewardCalcMode.PERCENTAGE,
                rewardBasis = CardRewardBasis.PER_TRANSACTION,
                rewardRounding = CardRewardRounding.FLOOR
            )
            val reward = CardRewardCalculator.calculateMonthReward(
                card = card,
                monthTransactions = listOf(
                    CardExpenseRecord(
                        cardId = 99L,
                        yearMonth = 202612,
                        amount = amount,
                        isRewardEligible = true
                    )
                )
            )
            assertEquals(
                "rate=$ratePercent amount=$amount should floor accurately to $expectedReward",
                expectedReward,
                reward,
                0.0001
            )
        }
    }

    @Test
    fun d5_dateAndCurrencyUtils_pinsYearMonthToAsiaTaipeiRegardlessOfDeviceTimeZone() {
        val originalTz = java.util.TimeZone.getDefault()
        try {
            // 台北時間 2026-12-01 01:30 (+08:00) = 洛杉磯 2026-11-30 09:30 (-08:00)
            val taipeiDecFirst = java.time.ZonedDateTime.of(
                2026, 12, 1, 1, 30, 0, 0,
                java.time.ZoneId.of("Asia/Taipei")
            ).toInstant().toEpochMilli()

            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Los_Angeles"))
            assertEquals(202612, DateAndCurrencyUtils.timestampToYearMonthInt(taipeiDecFirst))
            assertEquals(
                java.time.LocalDate.of(2026, 12, 1),
                DateAndCurrencyUtils.timestampToLocalDate(taipeiDecFirst)
            )
        } finally {
            java.util.TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun cardRewardExclusionDisplayYear_advancesWithCalendarAndNewerRuleSet() {
        val rule2026 = com.example.accounting.domain.calculator.CardRewardExclusionRules.builtInRuleSet
            .copy(updatedAt = "2026-12-07")
        val rule2027 = rule2026.copy(updatedAt = "2027-01-01")
        val malformedRule = rule2026.copy(updatedAt = "invalid-date")

        // 2026 年搭配 2026 規則顯示 2026
        assertEquals(
            2026,
            com.example.accounting.domain.calculator.CardRewardExclusionRules.resolveDisplayYear(
                ruleSet = rule2026,
                today = java.time.LocalDate.of(2026, 12, 28)
            )
        )
        // 2026 年提前更新為 2027 規則時即顯示 2027
        assertEquals(
            2027,
            com.example.accounting.domain.calculator.CardRewardExclusionRules.resolveDisplayYear(
                ruleSet = rule2027,
                today = java.time.LocalDate.of(2026, 12, 28)
            )
        )
        // 跨入 2027 年時隨時間自動推進至 2027
        assertEquals(
            2027,
            com.example.accounting.domain.calculator.CardRewardExclusionRules.resolveDisplayYear(
                ruleSet = rule2026,
                today = java.time.LocalDate.of(2027, 1, 1)
            )
        )
        // 格式異常時退回當下年份
        assertEquals(
            2028,
            com.example.accounting.domain.calculator.CardRewardExclusionRules.resolveDisplayYear(
                ruleSet = malformedRule,
                today = java.time.LocalDate.of(2028, 3, 15)
            )
        )
    }
}
