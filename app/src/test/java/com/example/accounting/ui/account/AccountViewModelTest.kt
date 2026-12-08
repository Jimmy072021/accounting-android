package com.example.accounting.ui.account

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.AppContainer
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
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
}
