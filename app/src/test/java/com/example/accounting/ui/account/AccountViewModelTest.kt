package com.example.accounting.ui.account

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.AppContainer
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.calculator.TaiwanStockMarketValueRounding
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * B2：驗證 AccountViewModel 分頁切換、帳戶鎖定狀態切換與手動同步帳戶餘額流程。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AccountViewModelTest {

    private lateinit var database: AccountingDatabase
    private lateinit var appContainer: AppContainer
    private lateinit var viewModel: AccountViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val app = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(app, AccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        appContainer = AppContainer(app, databaseOverride = database)
        viewModel = AccountViewModel(appContainer)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun selectTabToggleAccountLockAndSyncNow_updatesUiState() = runBlocking {
        appContainer.repository.ensureSeeded()

        val loadedState = withTimeout(5_000L) {
            viewModel.uiState.first { it.accounts.isNotEmpty() }
        }
        val bankAccount = loadedState.accounts.first { it.account.type == AccountType.BANK }.account

        viewModel.selectTab(AssetSectionTab.STOCKS)
        val stocksTabState = withTimeout(5_000L) {
            viewModel.uiState.first { it.activeTab == AssetSectionTab.STOCKS }
        }
        assertEquals(AssetSectionTab.STOCKS, stocksTabState.activeTab)

        viewModel.selectTab(AssetSectionTab.ACCOUNTS)
        viewModel.toggleAccountLocked(bankAccount)
        withTimeout(5_000L) {
            viewModel.uiState.first { state ->
                state.accounts.firstOrNull { it.account.id == bankAccount.id }?.account?.isLocked == true
            }
        }
        val updatedBank = database.accountDao().getById(bankAccount.id)
        assertNotNull(updatedBank)
        assertTrue(updatedBank!!.isLocked)

        viewModel.syncAccountsNow()
        val syncedState = withTimeout(5_000L) {
            viewModel.uiState.first { it.accountsLastSyncedAt > 0L && !it.isSyncingAccounts }
        }
        assertTrue(syncedState.feedbackMessage.orEmpty().contains("同步"))
    }

    @Test
    fun updateStockValuationConfig_reactivelyUpdatesMarketValueAndFeeDiscount() = runBlocking {
        // 51 * 91.58 = 4670.58 -> FLOOR: 4670 (fee=6), HALF_UP + 2.8折: 4671 (fee=1)
        database.stockHoldingDao().insert(
            StockHoldingEntity(
                symbol = "0050",
                resolvedSymbol = "0050.TW",
                name = "元大台灣50",
                shares = 51.0,
                averageCost = 90.0,
                lastPrice = 91.58,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        )

        val initial = withTimeout(5_000L) {
            viewModel.uiState.first { it.stockPortfolio.items.isNotEmpty() }
        }
        assertEquals(4_670L, initial.stockPortfolio.totalMarketValueTwd)
        assertEquals(6L, initial.stockPortfolio.items.first().estimatedSellFeeTwd)

        viewModel.updateStockValuationConfig(
            StockValuationConfig(
                taiwanMarketValueRounding = TaiwanStockMarketValueRounding.HALF_UP,
                taiwanBrokerFeeDiscountZhe = 2.8
            )
        )

        val updated = withTimeout(5_000L) {
            viewModel.uiState.first { it.stockPortfolio.totalMarketValueTwd == 4_671L }
        }
        assertEquals(4_671L, updated.stockPortfolio.totalMarketValueTwd)
        assertEquals(1L, updated.stockPortfolio.items.first().estimatedSellFeeTwd)
        assertTrue(updated.feedbackMessage.orEmpty().contains("四捨五入"))
        assertTrue(updated.feedbackMessage.orEmpty().contains("2.8 折"))
    }
}
