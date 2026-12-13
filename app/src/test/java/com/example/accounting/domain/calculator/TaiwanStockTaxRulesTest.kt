package com.example.accounting.domain.calculator

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.data.remote.RewardExclusionRuleManager
import com.example.accounting.data.remote.StockTaxRuleSyncManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate

/**
 * F3：驗證資料驅動台股證交稅規則（生效日視窗、被動／主動式債券 ETF、槓桿／反向債券 ETF 排除與 SHA-256 遠端更新）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TaiwanStockTaxRulesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("stock_tax_rules_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        TaiwanStockTaxRules.resetToBuiltIn()
    }

    @After
    fun tearDown() {
        TaiwanStockTaxRules.resetToBuiltIn()
    }

    @Test
    fun builtInRules_respectsPassiveBondEtfEffectiveWindowAndFallbackAfterExpiry() {
        val inWindowDate = LocalDate.of(2026, 12, 31)
        val expiredDate = LocalDate.of(2027, 1, 1)

        // 2026-12-31 仍在現行法定停徵期間內 -> 0%
        assertEquals(0, BigDecimal.ZERO.compareTo(TaiwanStockTaxRules.resolveTaxRate("00679B", inWindowDate)))
        assertTrue(StockValuationCalculator.isTaiwanBondEtf("00679B", inWindowDate))
        assertEquals(0L, StockValuationCalculator.estimateTaiwanSellCosts("00679B", "TWD", 100_000L, asOfDate = inWindowDate).second)

        // 若 2027-01-01 尚未透過遠端規則更新延長期限，自動恢復一般 ETF 稅率 0.1%
        assertEquals(0, BigDecimal("0.001").compareTo(TaiwanStockTaxRules.resolveTaxRate("00679B", expiredDate)))
        assertFalse(StockValuationCalculator.isTaiwanBondEtf("00679B", expiredDate))
        assertEquals(100L, StockValuationCalculator.estimateTaiwanSellCosts("00679B", "TWD", 100_000L, asOfDate = expiredDate).second)
    }

    @Test
    fun builtInRules_neverExemptsLeveragedOrInverseBondEtfs() {
        val inWindowDate = LocalDate.of(2026, 12, 9)
        listOf("00680L", "00681R", "00688L", "00689R", "00679BL").forEach { symbol ->
            assertEquals(
                "槓桿／反向債券 ETF ($symbol) 不得適用停徵，應維持 0.1%",
                0,
                BigDecimal("0.001").compareTo(TaiwanStockTaxRules.resolveTaxRate(symbol, inWindowDate))
            )
            assertEquals(
                100L,
                StockValuationCalculator.estimateTaiwanSellCosts(symbol, "TWD", 100_000L, asOfDate = inWindowDate).second
            )
        }
    }

    @Test
    fun builtInRules_treatsActiveBondEtfAsTaxableUntilEnactedViaRuleUpdate() {
        val before2027 = LocalDate.of(2026, 12, 15)
        val in2027 = LocalDate.of(2027, 1, 15)

        // 內建預設尚未假設三讀通過，主動式債券 ETF (00980D) 維持 0.1%
        assertEquals(0, BigDecimal("0.001").compareTo(TaiwanStockTaxRules.resolveTaxRate("00980D", before2027)))
        assertEquals(0, BigDecimal("0.001").compareTo(TaiwanStockTaxRules.resolveTaxRate("00980D", in2027)))
    }

    @Test
    fun remoteRuleUpdate_extendsPassiveWindowAndEnablesActiveBondEtfWithSha256Verification() = runBlocking {
        val extendedJson = """
            {
              "schemaVersion": 1,
              "updatedAt": "2026-12-20",
              "updatedLabel": "2027 起債券 ETF 停徵延長至 2036（含主動式）",
              "standardStockTaxRate": 0.003,
              "reducedSecurityTaxRate": 0.001,
              "passiveBondEtfExemption": {
                "id": "tw_passive_bond_etf_exemption",
                "label": "被動式債券 ETF 停徵至 2036-12-31",
                "effectiveFrom": "2017-01-01",
                "effectiveUntil": "2036-12-31",
                "taxRate": 0.0
              },
              "activeBondEtfExemption": {
                "enabled": true,
                "id": "tw_active_bond_etf_exemption",
                "label": "主動式債券 ETF 自 2027-01-01 起停徵",
                "effectiveFrom": "2027-01-01",
                "effectiveUntil": "2036-12-31",
                "taxRate": 0.0
              },
              "passiveBondEtfSuffixes": ["B"],
              "activeBondEtfSuffixes": ["D"],
              "leveragedOrInverseSuffixes": ["L", "R"],
              "taxableOverrideSymbols": ["00680L", "00681R", "00999B"]
            }
        """.trimIndent()
        val goodHash = RewardExclusionRuleManager.sha256Hex(extendedJson)
        val commitSha = "0123456789abcdef0123456789abcdef01234567"
        val manager = StockTaxRuleSyncManager(context) { extendedJson }

        // 錯誤 SHA-256 必須拒絕套用
        val tampered = manager.updateUrlAndSync(
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/$commitSha/stock_tax_rules.json#sha256=${"0".repeat(64)}"
        )
        assertTrue(tampered.isFailure)
        assertFalse(TaiwanStockTaxRules.activeRuleSet.value.isFromRemote)

        // 正確 SHA-256 應套用並依生效日精準切換
        val ok = manager.updateUrlAndSync(
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/$commitSha/stock_tax_rules.json#sha256=$goodHash"
        )
        assertTrue(ok.isSuccess)
        assertTrue(TaiwanStockTaxRules.activeRuleSet.value.isFromRemote)

        val date2026 = LocalDate.of(2026, 12, 31)
        val date2027 = LocalDate.of(2027, 1, 2)

        // 被動式 00679B 延長後於 2027 仍為 0%
        assertEquals(0L, StockValuationCalculator.estimateTaiwanSellCosts("00679B", "TWD", 100_000L, asOfDate = date2027).second)
        // 主動式 00980D 於 2026-12-31 尚未生效為 0.1%，2027-01-02 生效後為 0%
        assertEquals(100L, StockValuationCalculator.estimateTaiwanSellCosts("00980D", "TWD", 100_000L, asOfDate = date2026).second)
        assertEquals(0L, StockValuationCalculator.estimateTaiwanSellCosts("00980D", "TWD", 100_000L, asOfDate = date2027).second)
        // 即使結尾為 B，列入 taxableOverrideSymbols 的 00999B 仍維持應稅 0.1%
        assertEquals(100L, StockValuationCalculator.estimateTaiwanSellCosts("00999B", "TWD", 100_000L, asOfDate = date2027).second)
        // 槓桿／反向維持 0.1%
        assertEquals(100L, StockValuationCalculator.estimateTaiwanSellCosts("00680L", "TWD", 100_000L, asOfDate = date2027).second)
    }

    @Test
    fun parseRuleSetJson_rejectsInvalidDatesAndOutOfBoundsRates() {
        val badDateRange = """
            {
              "schemaVersion": 1,
              "passiveBondEtfExemption": {
                "effectiveFrom": "2027-01-01",
                "effectiveUntil": "2026-12-31"
              }
            }
        """.trimIndent()
        assertTrue(TaiwanStockTaxRules.parseRuleSetJson(badDateRange, isFromRemote = true).isFailure)

        val absurdRate = """
            {
              "schemaVersion": 1,
              "standardStockTaxRate": 0.5,
              "passiveBondEtfExemption": {
                "effectiveFrom": "2017-01-01",
                "effectiveUntil": "2026-12-31"
              }
            }
        """.trimIndent()
        assertTrue(TaiwanStockTaxRules.parseRuleSetJson(absurdRate, isFromRemote = true).isFailure)
    }
}
