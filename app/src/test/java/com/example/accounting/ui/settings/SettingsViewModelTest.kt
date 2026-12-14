package com.example.accounting.ui.settings

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.AppContainer
import com.example.accounting.data.backup.AutoBackupFrequency
import com.example.accounting.data.backup.AutoBackupPreferences
import com.example.accounting.data.backup.AutoBackupRetention
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.widget.WidgetTheme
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

/**
 * B2 + A9 + S8：驗證 SettingsViewModel 主題切換、深淺模式切換、小工具金額隱藏與 Beta 預設關閉。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettingsViewModelTest {

    private lateinit var database: AccountingDatabase
    private lateinit var appContainer: AppContainer
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val app = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(app, AccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        appContainer = AppContainer(app, databaseOverride = database)
        viewModel = SettingsViewModel(appContainer)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun themeDarkModeWidgetPrivacyAndStockOcrBeta_updateAndPersist() = runBlocking {
        // Stock OCR Beta 預設必須為關閉
        assertFalse(viewModel.uiState.value.stockOcrBetaEnabled)

        // 主題切換
        viewModel.selectTheme(WidgetTheme.MIST_BLUE)
        val themeState = withTimeout(5_000L) {
            viewModel.uiState.first { it.selectedTheme == WidgetTheme.MIST_BLUE }
        }
        assertEquals(WidgetTheme.MIST_BLUE, themeState.selectedTheme)

        // A9：深色模式切換
        viewModel.selectDarkThemeMode(AppSecurityPreferences.DARK_MODE_DARK)
        val darkState = withTimeout(5_000L) {
            viewModel.uiState.first { it.darkThemeMode == AppSecurityPreferences.DARK_MODE_DARK }
        }
        assertEquals(AppSecurityPreferences.DARK_MODE_DARK, darkState.darkThemeMode)

        // F-03 + S8：桌面小工具隱藏金額開關預設開啟，且可關閉並重新開啟持久化
        assertTrue(viewModel.uiState.value.widgetHideAmountsEnabled)
        viewModel.setWidgetHideAmountsEnabled(false)
        val showAmountState = withTimeout(5_000L) {
            viewModel.uiState.first { !it.widgetHideAmountsEnabled }
        }
        assertFalse(showAmountState.widgetHideAmountsEnabled)
        viewModel.setWidgetHideAmountsEnabled(true)
        val hideState = withTimeout(5_000L) {
            viewModel.uiState.first { it.widgetHideAmountsEnabled }
        }
        assertTrue(hideState.widgetHideAmountsEnabled)

        // F-01：允許 2D 臉部辨識（弱生物辨識）預設關閉，需主動開啟並持久化
        assertFalse(viewModel.uiState.value.appLockAllowWeakBiometricEnabled)
        viewModel.setAppLockAllowWeakBiometricEnabled(true)
        val weakOnState = withTimeout(5_000L) {
            viewModel.uiState.first { it.appLockAllowWeakBiometricEnabled }
        }
        assertTrue(weakOnState.appLockAllowWeakBiometricEnabled)
        assertTrue(AppSecurityPreferences.isAppLockAllowWeakBiometricEnabled(ApplicationProvider.getApplicationContext()))

        // MASVS-PRIVACY：背景自動更新預設開啟，並可由使用者關閉與持久化
        assertTrue(viewModel.uiState.value.backgroundSyncEnabled)
        viewModel.setBackgroundSyncEnabled(false)
        val syncOffState = withTimeout(5_000L) {
            viewModel.uiState.first { !it.backgroundSyncEnabled }
        }
        assertFalse(syncOffState.backgroundSyncEnabled)
        assertFalse(AppSecurityPreferences.isBackgroundSyncEnabled(ApplicationProvider.getApplicationContext()))

        // Beta 開關行為依建置變體區分（gms 啟用後提示不保證成功；foss 維持關閉）
        viewModel.setStockOcrBetaEnabled(true)
        if (com.example.accounting.data.ocr.StockScreenshotOcrEngine.isOcrAvailableInBuild) {
            val betaState = withTimeout(5_000L) {
                viewModel.uiState.first { it.stockOcrBetaEnabled }
            }
            assertTrue(betaState.feedbackMessage.orEmpty().contains("不一定會成功"))
        } else {
            assertFalse(viewModel.uiState.value.stockOcrBetaEnabled)
        }

        // 方案一自動加密備份：預設關閉、頻率與保留份數可持久化、未選資料夾前不得開啟
        val app = ApplicationProvider.getApplicationContext<Application>()
        AutoBackupPreferences.clearFolder(app)
        viewModel.refreshAutoBackupState()
        assertFalse(viewModel.autoBackupUiState.value.config.enabled)

        viewModel.setAutoBackupFrequency(AutoBackupFrequency.WEEKLY)
        val freqState = withTimeout(5_000L) {
            viewModel.autoBackupUiState.first { it.config.frequency == AutoBackupFrequency.WEEKLY }
        }
        assertEquals(AutoBackupFrequency.WEEKLY, freqState.config.frequency)

        viewModel.setAutoBackupRetention(AutoBackupRetention.FOURTEEN)
        val retState = withTimeout(5_000L) {
            viewModel.autoBackupUiState.first { it.config.retention == AutoBackupRetention.FOURTEEN }
        }
        assertEquals(AutoBackupRetention.FOURTEEN, retState.config.retention)

        viewModel.setAutoBackupEnabled(true)
        assertFalse("尚未選取資料夾前不可啟用自動備份", viewModel.autoBackupUiState.value.config.enabled)
    }
}
