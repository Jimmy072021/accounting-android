package com.example.accounting.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B2 + S12：驗證規則與卡片範本 URL 規範化、保留 40 碼 commit SHA 不降級為 main，
 * 以及 `#sha256=` 完整性雜湊釘選解析與拒絕非 HTTPS／非白名單網域。
 */
class RewardExclusionRuleManagerTest {

    private val sampleCommitSha = "0123456789abcdef0123456789abcdef01234567"
    private val sampleFileSha256 = "a".repeat(64)

    @Test
    fun normalizeUrl_preservesCommitShaAndSha256Fragment() {
        val blobUrl =
            "https://github.com/Jimmy072021/accounting-rules/blob/$sampleCommitSha/reward_exclusions.json#sha256=$sampleFileSha256"
        val normalized = RewardExclusionRuleManager.normalizeAndValidateUrl(blobUrl).getOrThrow()

        assertEquals(
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/$sampleCommitSha/reward_exclusions.json#sha256=$sampleFileSha256",
            normalized
        )
        assertEquals(sampleFileSha256, RewardExclusionRuleManager.extractSha256PinFromUrl(normalized))
        assertEquals(
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/$sampleCommitSha/reward_exclusions.json",
            RewardExclusionRuleManager.stripHashFragment(normalized)
        )
    }

    @Test
    fun normalizeUrl_acceptsUppercaseSha256AndNormalizesToLowercase() {
        val blobUrl =
            "https://github.com/Jimmy072021/accounting-rules/blob/$sampleCommitSha/card_presets.json#sha256=${sampleFileSha256.uppercase()}"
        val normalized = RewardExclusionRuleManager.normalizeAndValidateUrl(blobUrl).getOrThrow()

        assertTrue(normalized.contains("/$sampleCommitSha/"))
        assertEquals(sampleFileSha256, RewardExclusionRuleManager.extractSha256PinFromUrl(normalized))
    }

    @Test
    fun normalizeUrl_rejectsUntrustedHostsHttpAndMalformedSha256() {
        assertTrue(
            RewardExclusionRuleManager.normalizeAndValidateUrl(
                "http://raw.githubusercontent.com/user/repo/main/rules.json"
            ).isFailure
        )
        assertTrue(
            RewardExclusionRuleManager.normalizeAndValidateUrl(
                "https://evil.example.com/user/repo/main/rules.json"
            ).isFailure
        )
        assertTrue(
            RewardExclusionRuleManager.normalizeAndValidateUrl(
                "https://raw.githubusercontent.com/user/repo/main/rules.json#sha256=not-a-valid-hash"
            ).isFailure
        )
        assertNull(
            RewardExclusionRuleManager.extractSha256PinFromUrl(
                "https://raw.githubusercontent.com/user/repo/main/rules.json"
            )
        )
    }

    @Test
    fun sha256Hex_computesExpectedStandardDigest() {
        // SHA-256("") = e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            RewardExclusionRuleManager.sha256Hex("")
        )
    }

    @Test
    fun f4_defaultRulesUrl_isPinnedToCommitShaAndSha256() {
        assertTrue(
            RewardExclusionRuleManager.DEFAULT_RULES_URL.contains(
                "/${RewardExclusionRuleManager.DEFAULT_RULES_COMMIT_SHA}/"
            )
        )
        assertEquals(
            RewardExclusionRuleManager.DEFAULT_RULES_SHA256,
            RewardExclusionRuleManager.extractSha256PinFromUrl(RewardExclusionRuleManager.DEFAULT_RULES_URL)
        )
    }
}
