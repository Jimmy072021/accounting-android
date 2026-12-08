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
}
