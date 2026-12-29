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
    fun accountLockSummary_reportsUnlockedAndLockedBalancesSeparately() = runBlocking {
        appContainer.repository.ensureSeeded()
        val accounts = database.accountDao().getAllOnce()
        val cashAccount = accounts.first { it.type == AccountType.CASH }

        // 新增一個鎖定中的儲蓄帳戶與一個未鎖定活存帳戶（外加信用卡帳戶不得計入）
        appContainer.repository.addAccount(
            name = "緊急預備金",
            type = AccountType.BANK,
            bankCode = "812",
            initialBalance = 42_000L,
            iconKey = "savings",
            colorHex = 0xFF7B92A4,
            isLocked = true
        ).getOrThrow()
        appContainer.repository.addAccount(
            name = "薪轉活存",
            type = AccountType.BANK,
            bankCode = "013",
            initialBalance = 18_500L,
            iconKey = "bank",
            colorHex = 0xFF8A9A86,
            isLocked = false
        ).getOrThrow()

        // 為現金帳戶補上一筆 1,500 收入
        val incomeCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.INCOME }
        appContainer.repository.saveTransaction(
            type = TransactionType.INCOME,
            amount = 1_500L,
            accountId = cashAccount.id,
            toAccountId = null,
            categoryId = incomeCat.id,
            timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 12, 10)),
            note = "零用金"
        ).getOrThrow()

        val lockedState = withTimeout(5.seconds) {
            viewModel.uiState.first {
                !it.isLoading &&
                    it.accountLockSummary.hasLockedAccounts &&
                    it.accountLockSummary.lockedBalance == 42_000L
            }
        }
        assertEquals(1, lockedState.accountLockSummary.lockedAccountCount)
        assertEquals(42_000L, lockedState.accountLockSummary.lockedBalance)
        assertEquals(20_000L, lockedState.accountLockSummary.unlockedBalance)

        // 解鎖後 hasLockedAccounts 應變回 false，全部歸入總可動用
        val lockedEntity = database.accountDao().getAllOnce().first { it.isLocked }
        appContainer.repository.toggleAccountLocked(lockedEntity).getOrThrow()

        val unlockedState = withTimeout(5.seconds) {
            viewModel.uiState.first {
                !it.isLoading && !it.accountLockSummary.hasLockedAccounts &&
                    it.accountLockSummary.unlockedBalance == 62_000L
            }
        }
        assertEquals(0, unlockedState.accountLockSummary.lockedAccountCount)
        assertEquals(0L, unlockedState.accountLockSummary.lockedBalance)
        assertEquals(62_000L, unlockedState.accountLockSummary.unlockedBalance)
    }
}
