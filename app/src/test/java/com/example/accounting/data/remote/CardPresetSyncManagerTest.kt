package com.example.accounting.data.remote

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.domain.calculator.CardRewardPresetsCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * S-01 + T-01：驗證 CardPresetSyncManager 的 SHA-256 釘選防竄改、空規則拒絕覆寫與 compareAndSet 並發防重入。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CardPresetSyncManagerTest {

    private lateinit var context: Context

    private val validCatalogJson = """
        {
          "schemaVersion": 1,
          "updatedAt": "2026-12-08",
          "updatedLabel": "測試卡片回饋庫",
          "cardPresets": [
            {
              "id": "test_card_1",
              "name": "測試回饋卡",
              "bankCode": "822",
              "bankName": "中國信託",
              "cardType": "CREDIT",
              "rewardType": "CASHBACK",
              "rewardRatePercent": 3.0,
              "rewardName": "現金回饋",
              "note": "測試用卡片"
            }
          ]
        }
    """.trimIndent()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("card_reward_presets_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        CardRewardPresetsCatalog.resetToBuiltIn()
    }

    @After
    fun tearDown() {
        CardRewardPresetsCatalog.resetToBuiltIn()
    }

    @Test
    fun syncNow_verifiesSha256PinAndRejectsTamperedPayload() = runBlocking {
        val goodHash = RewardExclusionRuleManager.sha256Hex(validCatalogJson)
        val manager = CardPresetSyncManager(context) { validCatalogJson }

        // 錯誤的 SHA-256 釘選必須拒絕載入
        val wrongHash = "0".repeat(64)
        val failed = manager.updateUrlAndSync(
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/main/card_presets.json#sha256=$wrongHash"
        )
        assertTrue(failed.isFailure)
        assertTrue(failed.exceptionOrNull()?.message.orEmpty().contains("SHA-256"))

        // 正確的 SHA-256 釘選應成功同步並更新 lastSyncedSha256
        val ok = manager.updateUrlAndSync(
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/main/card_presets.json#sha256=$goodHash"
        )
        assertTrue(ok.isSuccess)
        assertEquals(goodHash, manager.lastSyncedSha256.value)
        assertEquals(1, ok.getOrThrow().presets.size)
    }

    @Test
    fun syncNow_rejectsEmptyPresetsWithoutOverwritingBuiltIn() = runBlocking {
        val builtInCount = CardRewardPresetsCatalog.activeCatalog.value.presets.size
        val emptyJson = """{"schemaVersion": 1, "updatedAt": "2026-12-08", "cardPresets": []}"""
        val emptyHash = RewardExclusionRuleManager.sha256Hex(emptyJson)
        val manager = CardPresetSyncManager(context) { emptyJson }

        val res = manager.updateUrlAndSync(
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/0123456789abcdef0123456789abcdef01234567/card_presets.json#sha256=$emptyHash"
        )
        assertTrue(res.isFailure)
        assertEquals(builtInCount, CardRewardPresetsCatalog.activeCatalog.value.presets.size)
    }

    @Test
    fun syncNow_preventsConcurrentDuplicateNetworkFetchesViaCompareAndSet() = runBlocking {
        val fetchCount = AtomicInteger(0)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val goodHash = RewardExclusionRuleManager.sha256Hex(validCatalogJson)

        // 設定與測試資料吻合的釘選網址再測試並發 syncNow
        context.getSharedPreferences("card_reward_presets_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString(
                "presets_url",
                "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/0123456789abcdef0123456789abcdef01234567/card_presets.json#sha256=$goodHash"
            )
            .commit()
        val pinnedManager = CardPresetSyncManager(context) {
            fetchCount.incrementAndGet()
            entered.countDown()
            release.await(3, TimeUnit.SECONDS)
            validCatalogJson
        }

        val first = async(Dispatchers.Default) { pinnedManager.syncNow() }
        assertTrue(entered.await(2, TimeUnit.SECONDS))
        val second = async(Dispatchers.Default) { pinnedManager.syncNow() }
        val third = async(Dispatchers.Default) { pinnedManager.syncNow() }
        // 等待 second / third 碰到 compareAndSet 立即返回後再釋放 first
        assertTrue(second.await().isSuccess)
        assertTrue(third.await().isSuccess)
        release.countDown()

        val firstResult = first.await()
        assertTrue(firstResult.isSuccess)
        assertEquals("並發同步期間僅應發起一次實際網路下載", 1, fetchCount.get())
    }

    @Test
    fun f4_defaultPresetsUrl_isPinnedToCommitShaAndSha256AndUpgradesLegacyMainUrl() {
        assertTrue(CardPresetSyncManager.DEFAULT_PRESETS_URL.contains("/${CardPresetSyncManager.DEFAULT_RULES_COMMIT_SHA}/"))
        assertEquals(
            CardPresetSyncManager.DEFAULT_PRESETS_SHA256,
            RewardExclusionRuleManager.extractSha256PinFromUrl(CardPresetSyncManager.DEFAULT_PRESETS_URL)
        )

        context.getSharedPreferences("card_reward_presets_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("presets_url", CardPresetSyncManager.LEGACY_UNPINNED_PRESETS_URL)
            .commit()

        val upgradedManager = CardPresetSyncManager(context) { validCatalogJson }
        assertEquals(CardPresetSyncManager.DEFAULT_PRESETS_URL, upgradedManager.configuredUrl.value)
    }
}
