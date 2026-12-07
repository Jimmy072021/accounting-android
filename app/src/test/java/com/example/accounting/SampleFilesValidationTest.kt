package com.example.accounting

import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.CardRewardPresetsCatalog
import com.example.accounting.domain.util.DateAndCurrencyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

/**
 * 驗證專案根目錄 `samples/` 下的示範帳務檔與規則檔範例，確保它們始終與現行解析器相容。
 */
class SampleFilesValidationTest {

    private fun resolveSampleFile(fileName: String): File {
        val candidates = listOf(
            File("samples/$fileName"),
            File("../samples/$fileName")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("找不到範例檔案 samples/$fileName（目前工作目錄：${File(".").absolutePath}）")
    }

    @Test
    fun demoBackupSample_decodesCleanlyWithValidReferences() {
        val raw = resolveSampleFile("demo_backup.json").readText(Charsets.UTF_8)
        val result = FullBackupSerializer.decode(raw)
        assertTrue("demo_backup.json 解析失敗：${result.exceptionOrNull()}", result.isSuccess)

        val snapshot = result.getOrThrow()
        assertTrue("應包含示範帳戶", snapshot.accounts.size >= 4)
        assertTrue("應包含示範分類", snapshot.categories.size >= 6)
        assertTrue("應包含示範卡片", snapshot.paymentCards.size >= 3)
        assertTrue("應包含示範持股", snapshot.stockHoldings.size >= 3)
        assertTrue("應包含示範固定開支", snapshot.recurringExpenses.size >= 3)
        assertTrue("應包含示範交易", snapshot.transactions.size >= 10)
        assertTrue("應包含手動回饋", snapshot.manualRewards.isNotEmpty())

        val accountIds = snapshot.accounts.map { it.id }.toSet()
        val categoryIds = snapshot.categories.map { it.id }.toSet()
        val cardIds = snapshot.paymentCards.map { it.id }.toSet()

        snapshot.paymentCards.forEach { card ->
            assertTrue("卡片 ${card.name} 參照了不存在的帳戶 ${card.linkedAccountId}", card.linkedAccountId in accountIds)
        }

        val taipeiZone = ZoneId.of("Asia/Taipei")
        snapshot.transactions.forEach { tx ->
            assertTrue("交易 ${tx.id} 參照了不存在的帳戶 ${tx.accountId}", tx.accountId in accountIds)
            tx.toAccountId?.let { toId ->
                assertTrue("轉帳交易 ${tx.id} 參照了不存在的目標帳戶 $toId", toId in accountIds)
            }
            tx.categoryId?.let { catId ->
                assertTrue("交易 ${tx.id} 參照了不存在的分類 $catId", catId in categoryIds)
            }
            tx.cardId?.let { cardId ->
                assertTrue("交易 ${tx.id} 參照了不存在的卡片 $cardId", cardId in cardIds)
            }
            assertEquals(
                "交易 ${tx.id} 的 timestamp 與 yearMonth 不一致",
                tx.yearMonth,
                DateAndCurrencyUtils.timestampToYearMonthInt(tx.timestamp, taipeiZone)
            )
        }
    }

    @Test
    fun cardPresetsSample_parsesCleanly() {
        val raw = resolveSampleFile("card_presets.sample.json").readText(Charsets.UTF_8)
        val result = CardRewardPresetsCatalog.parseCatalogJson(raw, isFromRemote = true)
        assertTrue("card_presets.sample.json 解析失敗：${result.exceptionOrNull()}", result.isSuccess)
        assertTrue("應包含至少 2 張示範卡片", result.getOrThrow().presets.size >= 2)
    }

    @Test
    fun rewardExclusionsSample_parsesCleanly() {
        val raw = resolveSampleFile("reward_exclusions.sample.json").readText(Charsets.UTF_8)
        val result = CardRewardExclusionRules.parseRuleSetJson(raw, isFromRemote = true)
        assertTrue("reward_exclusions.sample.json 解析失敗：${result.exceptionOrNull()}", result.isSuccess)
        val ruleSet = result.getOrThrow()
        assertEquals(2, ruleSet.schemaVersion)
        assertTrue("應包含排除群組", ruleSet.groups.size >= 2)
        assertTrue("應包含一般消費回饋群組", ruleSet.rewardedGroups.isNotEmpty())
        assertTrue("應包含銀行專屬說明", ruleSet.bankSpecificNotes.isNotEmpty())
    }
}
