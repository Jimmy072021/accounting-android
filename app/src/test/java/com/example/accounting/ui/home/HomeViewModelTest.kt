package com.example.accounting.ui.home

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.AppContainer
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.domain.util.DateAndCurrencyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import kotlin.time.Duration.Companion.seconds

/**
 * B2 + A13：驗證 HomeViewModel 月份切換、300ms 搜尋去彈跳與每日明細彙總。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HomeViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var database: AccountingDatabase
    private lateinit var appContainer: AppContainer
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val app = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(app, AccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        appContainer = AppContainer(app, databaseOverride = database)
        viewModel = HomeViewModel(appContainer)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun selectMonthAndDebouncedSearch_filtersTransactionsProperly() = runBlocking {
        appContainer.repository.ensureSeeded()
        val cashAccount = database.accountDao().getAllOnce().first { it.type == AccountType.CASH }
        val expenseCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }

        val targetMonth = YearMonth.of(2026, 10)
        val ts1 = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 10, 5))
        val ts2 = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 10, 8))

        appContainer.repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 150L,
            accountId = cashAccount.id,
            toAccountId = null,
            categoryId = expenseCat.id,
            timestamp = ts1,
            note = "手沖咖啡拿鐵"
        ).getOrThrow()
        appContainer.repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 420L,
            accountId = cashAccount.id,
            toAccountId = null,
            categoryId = expenseCat.id,
            timestamp = ts2,
            note = "捷運月票儲值"
        ).getOrThrow()

        viewModel.selectMonth(targetMonth)

        val monthState = withTimeout(5.seconds) {
            viewModel.uiState.first {
                it.selectedYearMonth == targetMonth && it.dailyGroups.size == 2
            }
        }
        assertEquals(570L, monthState.balanceSummary.totalExpense)

        // 開啟搜尋並輸入關鍵字，推動 300ms 去彈跳虛擬時鐘後驗證僅保留匹配交易
        viewModel.toggleSearch()
        viewModel.updateSearchQuery("咖啡")
        testDispatcher.scheduler.advanceTimeBy(350L)
        testDispatcher.scheduler.runCurrent()

        val filteredState = withTimeout(5.seconds) {
            viewModel.uiState.first { state ->
                state.isSearchActive &&
                    state.searchQuery == "咖啡" &&
                    state.dailyGroups.flatMap { it.transactions }.size == 1
            }
        }
        assertEquals("手沖咖啡拿鐵", filteredState.dailyGroups.first().transactions.first().transaction.note)

        // 關閉搜尋立即清空條件並恢復全部交易
        viewModel.toggleSearch()
        testDispatcher.scheduler.runCurrent()
        val resetState = withTimeout(5.seconds) {
            viewModel.uiState.first { !it.isSearchActive && it.dailyGroups.size == 2 }
        }
        assertFalse(resetState.isSearchActive)
        assertEquals("", resetState.searchQuery)
        assertTrue(resetState.dailyGroups.size == 2)
    }

    @Test
    fun cumulativeBalanceLockBreakdown_tracksOnlyLockedMoneyInsideCumulativeBalance() = runBlocking {
        appContainer.repository.ensureSeeded()
        val accounts = database.accountDao().getAllOnce()
        val cashAccount = accounts.first { it.type == AccountType.CASH }
        val incomeCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.INCOME }
        val expenseCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }

        // 新增一個有期初餘額 42,000 的鎖定帳戶（期初餘額不屬於本月累積可用結餘）
        appContainer.repository.addAccount(
            name = "緊急預備金",
            type = AccountType.BANK,
            bankCode = "812",
            initialBalance = 42_000L,
            iconKey = "savings",
            colorHex = 0xFF7B92A4,
            isLocked = true
        ).getOrThrow()
        val lockedAccount = database.accountDao().getAllOnce().first { it.isLocked }

        val nov = YearMonth.of(2026, 11)
        val dec = YearMonth.of(2026, 12)
        // 11 月收入 10,000、支出 4,886 → 累積結餘 5,114（全數在未鎖定帳戶）
        appContainer.repository.saveTransaction(
            type = TransactionType.INCOME,
            amount = 10_000L,
            accountId = cashAccount.id,
            toAccountId = null,
            categoryId = incomeCat.id,
            timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 5)),
            note = "薪資"
        ).getOrThrow()
        appContainer.repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 4_886L,
            accountId = cashAccount.id,
            toAccountId = null,
            categoryId = expenseCat.id,
            timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 10)),
            note = "日常開銷"
        ).getOrThrow()

        viewModel.selectMonth(dec)
        val noLockedInBalance = withTimeout(5.seconds) {
            viewModel.uiState.first {
                !it.isLoading &&
                    it.selectedYearMonth == dec &&
                    it.balanceSummary.cumulativeBalance == 5_114L
            }
        }
        // 鎖定帳戶雖有期初 42,000，但本月累積結餘 5,114 裡沒有任何鎖定的錢 → 應隱藏
        assertFalse(noLockedInBalance.balanceSummary.hasLockedBalance)
        assertEquals(0L, noLockedInBalance.balanceSummary.lockedBalance)
        assertEquals(5_114L, noLockedInBalance.balanceSummary.spendableBalance)

        // 12 月先解鎖並轉帳 2,000 至預備金帳戶，再重新鎖定 → 累積結餘仍是 5,114，其中 2,000 已鎖定、3,114 可動用
        appContainer.repository.toggleAccountLocked(lockedAccount).getOrThrow()
        val unlockedSavings = database.accountDao().getById(lockedAccount.id)!!
        appContainer.repository.saveTransaction(
            type = TransactionType.TRANSFER,
            amount = 2_000L,
            accountId = cashAccount.id,
            toAccountId = unlockedSavings.id,
            categoryId = null,
            timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 12, 3)),
            note = "轉存預備金"
        ).getOrThrow()
        appContainer.repository.toggleAccountLocked(unlockedSavings).getOrThrow()
        val relockedSavings = database.accountDao().getById(lockedAccount.id)!!

        val afterTransfer = withTimeout(5.seconds) {
            viewModel.uiState.first {
                !it.isLoading &&
                    it.selectedYearMonth == dec &&
                    it.balanceSummary.lockedBalance == 2_000L
            }
        }
        assertTrue(afterTransfer.balanceSummary.hasLockedBalance)
        assertEquals(5_114L, afterTransfer.balanceSummary.cumulativeBalance)
        assertEquals(3_114L, afterTransfer.balanceSummary.spendableBalance)
        assertEquals(2_000L, afterTransfer.balanceSummary.lockedBalance)

        // 切回 11 月（轉帳尚未發生）→ 不應顯示已鎖定
        viewModel.selectMonth(nov)
        val novState = withTimeout(5.seconds) {
            viewModel.uiState.first {
                !it.isLoading &&
                    it.selectedYearMonth == nov &&
                    !it.balanceSummary.hasLockedBalance
            }
        }
        assertEquals(5_114L, novState.balanceSummary.cumulativeBalance)
        assertEquals(0L, novState.balanceSummary.lockedBalance)
        assertEquals(5_114L, novState.balanceSummary.spendableBalance)

        // 切回 12 月並直接解鎖該帳戶 → hasLockedBalance 立即變回 false
        viewModel.selectMonth(dec)
        withTimeout(5.seconds) {
            viewModel.uiState.first {
                !it.isLoading &&
                    it.selectedYearMonth == dec &&
                    it.balanceSummary.hasLockedBalance
            }
        }
        appContainer.repository.toggleAccountLocked(relockedSavings).getOrThrow()

        val unlockedState = withTimeout(5.seconds) {
            viewModel.uiState.first {
                !it.isLoading &&
                    it.selectedYearMonth == dec &&
                    !it.balanceSummary.hasLockedBalance
            }
        }
        assertEquals(5_114L, unlockedState.balanceSummary.cumulativeBalance)
        assertEquals(0L, unlockedState.balanceSummary.lockedBalance)
        assertEquals(5_114L, unlockedState.balanceSummary.spendableBalance)
    }

    @Test
    fun rolloverBalanceCalculator_clampsLockedBalanceAndHidesWhenOverdraft() {
        val agg = com.example.accounting.data.local.model.MonthlyAggregate(
            totalIncome = 10_000L,
            livingAllowanceIncome = 10_000L,
            otherIncome = 0L,
            totalExpense = 5_000L
        )
        // lockedNetFlow 超過累積結餘時夾限於 cumulativeBalance（可動用 0、已鎖定 5,000）
        val clamped = com.example.accounting.domain.calculator.RolloverBalanceCalculator.calculate(
            carryOverBalance = 0L,
            monthlyAggregate = agg,
            lockedNetFlow = 8_000L
        )
        assertTrue(clamped.hasLockedBalance)
        assertEquals(5_000L, clamped.cumulativeBalance)
        assertEquals(5_000L, clamped.lockedBalance)
        assertEquals(0L, clamped.spendableBalance)

        // 透支時（cumulativeBalance <= 0）不顯示鎖定拆分
        val overdraft = com.example.accounting.domain.calculator.RolloverBalanceCalculator.calculate(
            carryOverBalance = -6_000L,
            monthlyAggregate = agg,
            lockedNetFlow = 2_000L
        )
        assertTrue(overdraft.isOverdraft)
        assertFalse(overdraft.hasLockedBalance)
        assertEquals(0L, overdraft.lockedBalance)
        assertEquals(-1_000L, overdraft.spendableBalance)
    }
}
