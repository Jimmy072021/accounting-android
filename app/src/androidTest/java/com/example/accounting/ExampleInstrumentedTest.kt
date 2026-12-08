package com.example.accounting

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.domain.calculator.StockValuationCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

/**
 * 真機／模擬器 Instrumentation 冒煙測試：
 * 驗證正式 applicationId、加密備份在 Android 裝置上的 JCE round-trip 與股票估值核心。
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {

    @Test
    fun appContextUsesProductionApplicationId() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("io.github.jimmy072021.accounting", appContext.packageName)
    }

    @Test
    fun backupCryptoRoundTripWorksOnAndroidRuntime() {
        val payload = """{"version":1,"accounts":[]}"""
        val password = "InstrumentedTestPassword123!"
        val encrypted = BackupCrypto.encrypt(payload, password.toCharArray()).getOrThrow()
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))
        val decrypted = BackupCrypto.decrypt(encrypted, password.toCharArray()).getOrThrow()
        assertEquals(payload, decrypted)
    }

    @Test
    fun stockValuationCalculatesTaiwanStockOnDevice() {
        val holding = StockHoldingEntity(
            id = 1L,
            symbol = "2330",
            resolvedSymbol = "2330.TW",
            name = "台積電",
            shares = BigDecimal("1000"),
            averageCost = BigDecimal("900"),
            lastPrice = 1000.0,
            currency = "TWD",
            exchangeRateToTwd = 1.0
        )
        val valuation = StockValuationCalculator.evaluate(holding)
        assertEquals(1_000_000L, valuation.marketValueTwd)
        assertTrue(valuation.unrealizedPnlTwd > 0L)
    }
}
