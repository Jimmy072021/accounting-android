package com.example.accounting.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `semantic version comparison handles multi-digit segments and v prefix`() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.7", "v1.0.8"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.9", "1.0.10"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.9", "1.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.8", "v1.0.8"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.10", "1.0.9"))
    }

    @Test
    fun `parseLatestReleaseJson prefers Accounting apk asset and summarizes body`() {
        val json = """
            {
              "tag_name": "v1.0.8",
              "name": "v1.0.8",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Jimmy072021/accounting-android/releases/tag/v1.0.8",
              "body": "### 更新重點\n- 修正股票 BigDecimal 精度\n- 新增新版本更新推播\n",
              "assets": [
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.0.8/SHA256SUMS.txt"
                },
                {
                  "name": "Accounting-1.0.8.apk",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.0.8/Accounting-1.0.8.apk"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateChecker.parseLatestReleaseJson(json).getOrThrow()
        assertEquals("1.0.8", release.versionName)
        assertEquals("Accounting-1.0.8.apk", release.apkAssetName)
        assertEquals(
            "https://github.com/Jimmy072021/accounting-android/releases/download/v1.0.8/Accounting-1.0.8.apk",
            release.preferredDownloadUrl
        )
        assertTrue(release.releaseNotesSummary.contains("修正股票"))
    }

    @Test
    fun `parseLatestReleaseJson rejects draft or prerelease and untrusted download urls`() {
        val prereleaseJson = """
            {
              "tag_name": "v1.0.9-rc1",
              "draft": false,
              "prerelease": true,
              "html_url": "https://github.com/Jimmy072021/accounting-android/releases/tag/v1.0.9-rc1",
              "assets": []
            }
        """.trimIndent()
        assertTrue(AppUpdateChecker.parseLatestReleaseJson(prereleaseJson).isFailure)

        val untrustedAssetJson = """
            {
              "tag_name": "v1.0.8",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Jimmy072021/accounting-android/releases/tag/v1.0.8",
              "assets": [
                {
                  "name": "Accounting-1.0.8.apk",
                  "browser_download_url": "https://evil.example.com/Accounting-1.0.8.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = AppUpdateChecker.parseLatestReleaseJson(untrustedAssetJson).getOrThrow()
        assertEquals(null, parsed.apkDownloadUrl)
        assertEquals(
            "https://github.com/Jimmy072021/accounting-android/releases/tag/v1.0.8",
            parsed.preferredDownloadUrl
        )
    }

    @Test
    fun `r1 migration warning release opens release page instead of direct apk download`() {
        val migrationReleaseJson = """
            {
              "tag_name": "v1.1.0",
              "name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Jimmy072021/accounting-android/releases/tag/v1.1.0",
              "body": "⚠️ 重要移轉提醒：v1.1.0 起更換全新套件名稱，舊版（v1.0.9 以下）更新前請務必先至「設定 → 完整備份」匯出資料！\n切勿直接移除舊版 App，請安裝新版並於設定還原備份確認資料完整後，再移除舊版 App。\n",
              "assets": [
                {
                  "name": "Accounting-1.1.0.apk",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.0/Accounting-1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateChecker.parseLatestReleaseJson(migrationReleaseJson).getOrThrow()
        assertTrue(release.requiresManualMigration)
        assertTrue(release.releaseNotesSummary.contains("完整備份"))
        assertEquals(
            "https://github.com/Jimmy072021/accounting-android/releases/tag/v1.1.0",
            release.preferredDownloadUrl
        )
    }

    @Test
    fun `semantic version comparison follows SemVer prerelease precedence`() {
        // beta / rc 版本應可升級至同版號正式版
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.4-beta.2", "1.1.4"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.4-rc.1", "v1.1.4"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.4-beta.1", "1.1.4-beta.2"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.4-beta.2", "1.1.4-beta.10"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.4-beta.2", "1.1.4-rc.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.3", "1.1.4-beta.1"))

        // 正式版不應被同版號預發版視為舊版
        assertFalse(AppUpdateChecker.isNewerVersion("1.1.4", "1.1.4-beta.2"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.1.4", "1.1.4-rc.1"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.1.4-beta.2", "1.1.4-beta.2"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.1.4-beta.10", "1.1.4-beta.2"))
    }

    @Test
    fun `parseLatestReleaseJson selects matching GMS or FOSS apk regardless of asset order`() {
        val fossFirstJson = """
            {
              "tag_name": "v1.1.4",
              "name": "v1.1.4",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Jimmy072021/accounting-android/releases/tag/v1.1.4",
              "body": "正式版更新",
              "assets": [
                {
                  "name": "Accounting-1.1.4-foss.apk",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.4/Accounting-1.1.4-foss.apk"
                },
                {
                  "name": "Accounting-1.1.4.apk",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.4/Accounting-1.1.4.apk"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.4/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()

        val gmsRelease = AppUpdateChecker.parseLatestReleaseJson(
            rawJson = fossFirstJson,
            preferFossFlavor = false
        ).getOrThrow()
        assertEquals("Accounting-1.1.4.apk", gmsRelease.apkAssetName)
        assertEquals(
            "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.4/Accounting-1.1.4.apk",
            gmsRelease.preferredDownloadUrl
        )

        val fossRelease = AppUpdateChecker.parseLatestReleaseJson(
            rawJson = fossFirstJson,
            preferFossFlavor = true
        ).getOrThrow()
        assertEquals("Accounting-1.1.4-foss.apk", fossRelease.apkAssetName)
        assertEquals(
            "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.4/Accounting-1.1.4-foss.apk",
            fossRelease.preferredDownloadUrl
        )
    }

    @Test
    fun `parseLatestReleaseJson extracts GitHub asset sha256 digest and trusted checksum url`() {
        val gmsSha = "a232632bbaa943bf9aa89e95793a2f4c8c9ad037ae2880cd3aab7497abdffa86"
        val fossSha = "16f57135e5ad3d90fcc33bba8cf30f76089b50597776dc0600d96d15e1d896f4"
        val json = """
            {
              "tag_name": "v1.1.6",
              "name": "v1.1.6",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Jimmy072021/accounting-android/releases/tag/v1.1.6",
              "body": "正式版更新",
              "assets": [
                {
                  "name": "Accounting-1.1.6.apk",
                  "digest": "sha256:${gmsSha.uppercase()}",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.6/Accounting-1.1.6.apk"
                },
                {
                  "name": "Accounting-1.1.6-foss.apk",
                  "digest": "sha256:$fossSha",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.6/Accounting-1.1.6-foss.apk"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.6/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()

        val gms = AppUpdateChecker.parseLatestReleaseJson(json, preferFossFlavor = false).getOrThrow()
        assertEquals(gmsSha, gms.apkSha256)
        assertEquals(
            "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.6/SHA256SUMS.txt",
            gms.checksumAssetUrl
        )

        val foss = AppUpdateChecker.parseLatestReleaseJson(json, preferFossFlavor = true).getOrThrow()
        assertEquals(fossSha, foss.apkSha256)
        assertEquals(
            "https://github.com/Jimmy072021/accounting-android/releases/download/v1.1.6/SHA256SUMS.txt",
            foss.checksumAssetUrl
        )
    }

    @Test
    fun `parseSha256FromChecksums parses multi-line SHA256SUMS and single-hash files accurately`() {
        val gmsSha = "a232632bbaa943bf9aa89e95793a2f4c8c9ad037ae2880cd3aab7497abdffa86"
        val fossSha = "16f57135e5ad3d90fcc33bba8cf30f76089b50597776dc0600d96d15e1d896f4"
        val sumsText = """
            $gmsSha  Accounting-1.1.6.apk
            $fossSha *Accounting-1.1.6-foss.apk
        """.trimIndent()

        assertEquals(gmsSha, AppUpdateChecker.parseSha256FromChecksums(sumsText, "Accounting-1.1.6.apk"))
        assertEquals(fossSha, AppUpdateChecker.parseSha256FromChecksums(sumsText, "Accounting-1.1.6-foss.apk"))
        assertEquals(null, AppUpdateChecker.parseSha256FromChecksums(sumsText, "Accounting-9.9.9.apk"))

        // 獨立單行 .sha256 檔案
        assertEquals(gmsSha, AppUpdateChecker.parseSha256FromChecksums("${gmsSha.uppercase()}\n", "Accounting-1.1.6.apk"))
        assertEquals(null, AppUpdateChecker.parseSha256FromChecksums("not-a-valid-sha", "Accounting-1.1.6.apk"))
    }
}
