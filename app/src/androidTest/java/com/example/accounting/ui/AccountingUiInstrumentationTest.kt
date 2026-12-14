package com.example.accounting.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.calculator.TaiwanStockMarketValueRounding
import com.example.accounting.ui.account.StockValuationConfigDialog
import com.example.accounting.ui.security.AppLockOverlay
import com.example.accounting.ui.security.DatabaseRecoveryScreen
import com.example.accounting.ui.theme.AccountingTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * F5：核心 Jetpack Compose UI 自動化 Instrumentation 測試，
 * 涵蓋 App 鎖（指紋＋臉部辨識）、資料庫金鑰恢復雙重確認逃生閥與台股券商估值設定對話框。
 */
@RunWith(AndroidJUnit4::class)
class AccountingUiInstrumentationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appLockOverlay_showsUnlockPromptAndInvokesUnlockCallback() {
        var unlockClicked = false
        composeRule.setContent {
            AccountingTheme {
                AppLockOverlay(
                    errorMessage = "驗證失敗，請再試一次",
                    showUnlockAction = true,
                    showMissingCredentialFallback = false,
                    allowWeakBiometric = false,
                    onUnlockClick = { unlockClicked = true },
                    onDisableLockFallback = {}
                )
            }
        }

        composeRule.onNodeWithText("驗證失敗，請再試一次").assertIsDisplayed()
        composeRule.onNodeWithText("請使用指紋、強生物辨識或裝置密碼解鎖以檢視財務資訊").assertIsDisplayed()
        composeRule.onNodeWithText("驗證身分並解鎖").assertIsDisplayed().performClick()
        assertTrue("點擊解鎖按鈕應觸發 onUnlockClick 回呼", unlockClicked)
    }

    @Test
    fun appLockOverlay_showsWeakBiometricSubtitleWhenOptedIn() {
        composeRule.setContent {
            AccountingTheme {
                AppLockOverlay(
                    errorMessage = null,
                    showUnlockAction = true,
                    showMissingCredentialFallback = false,
                    allowWeakBiometric = true,
                    onUnlockClick = {},
                    onDisableLockFallback = {}
                )
            }
        }

        composeRule.onNodeWithText("請使用指紋、臉部辨識或裝置密碼解鎖以檢視財務資訊").assertIsDisplayed()
        composeRule.onNodeWithText("驗證身分並解鎖").assertIsDisplayed()
    }

    @Test
    fun databaseRecoveryScreen_requiresExactConfirmationPhraseBeforeReset() {
        var retryCalled = false
        var resetCalled = false

        composeRule.setContent {
            AccountingTheme {
                DatabaseRecoveryScreen(
                    errorMessage = "模擬 Keystore 金鑰解包異常",
                    onRetryUnlock = { retryCalled = true },
                    onRestoreFromBackup = { Result.success("ok") },
                    onResetCorruptedDatabase = {
                        resetCalled = true
                        Result.success(Unit)
                    }
                )
            }
        }

        composeRule.onNodeWithText("帳本加密金鑰暫時無法解鎖").assertIsDisplayed()
        composeRule.onNodeWithText("重新嘗試解鎖").performClick()
        composeRule.waitForIdle()
        assertTrue(retryCalled)

        composeRule.onNodeWithText("無法解鎖也無備份？展開進階選項").performClick()
        composeRule.onNodeWithText("隔離舊檔並重建空白帳本").performClick()

        // 未輸入「重建」前確認按鈕必須為停用狀態
        composeRule.onNodeWithText("確認重建").assertIsNotEnabled()
        composeRule.onNodeWithText("請輸入「重建」").performTextInput("重建")
        composeRule.onNodeWithText("確認重建").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertTrue("輸入正確確認詞後才可觸發重建回呼", resetCalled)
    }

    @Test
    fun stockValuationConfigDialog_selectsHalfUpAndBrokerDiscountPreset() {
        var confirmed: StockValuationConfig? = null

        composeRule.setContent {
            AccountingTheme {
                StockValuationConfigDialog(
                    currentConfig = StockValuationConfig.DEFAULT,
                    onDismiss = {},
                    onConfirm = { confirmed = it }
                )
            }
        }

        composeRule.onNodeWithText("四捨五入").performClick()
        composeRule.onNodeWithText("2.8 折 (口袋等)").performClick()
        composeRule.onNodeWithText("套用設定").performClick()

        assertEquals(TaiwanStockMarketValueRounding.HALF_UP, confirmed?.taiwanMarketValueRounding)
        assertEquals(2.8, confirmed?.taiwanBrokerFeeDiscountZhe ?: 0.0, 0.0001)
    }
}
