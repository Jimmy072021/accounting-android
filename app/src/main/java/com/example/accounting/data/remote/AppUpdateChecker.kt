package com.example.accounting.data.remote

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.notification.AppUpdateNotifier
import com.example.accounting.notification.AppUpdatePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val releaseNotesSummary: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkAssetName: String?
) {
    /** R1：若版本說明包含套件名稱異動／移轉提醒，優先導向 Release 頁面閱讀完整步驟，避免直接下載 APK 漏看警告 */
    val requiresManualMigration: Boolean
        get() = releaseNotesSummary.contains("移轉") ||
            releaseNotesSummary.contains("套件名稱") ||
            (releaseNotesSummary.contains("舊版") && releaseNotesSummary.contains("備份"))

    /** 點擊通知後優先直接開啟 `.apk` 下載連結；若含移轉提醒或未附 APK 則開啟 Release 說明頁面 */
    val preferredDownloadUrl: String
        get() = if (requiresManualMigration) {
            htmlUrl
        } else {
            apkDownloadUrl?.takeIf { it.isNotBlank() } ?: htmlUrl
        }
}

sealed class AppUpdateCheckResult {
    data class UpdateAvailable(
        val currentVersion: String,
        val release: AppReleaseInfo
    ) : AppUpdateCheckResult()

    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String
    ) : AppUpdateCheckResult()
}

/**
 * 透過 GitHub Releases 公開 HTTPS API 單向檢查最新正式版本（純本機零追蹤，不上傳任何個資或帳務）。
 */
object AppUpdateChecker {

    const val DEFAULT_LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/Jimmy072021/accounting-android/releases/latest"
    const val DEFAULT_RELEASES_PAGE_URL =
        "https://github.com/Jimmy072021/accounting-android/releases"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_RESPONSE_BYTES = 512 * 1024 // 512 KB 安全上限
    private const val STARTUP_CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L // 6 小時

    private val ALLOWED_API_HOSTS = setOf("api.github.com")
    private val ALLOWED_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            normalizeVersion(info.versionName.orEmpty()).ifBlank { "1.0.0" }
        }.getOrDefault("1.0.0")
    }

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").trim()

    /**
     * 語意化版本比對（例：`1.0.10` > `1.0.9` > `1.0.7`）。
     * 回傳 > 0 代表 [left] 較新，< 0 代表 [right] 較新，0 代表相同。
     */
    fun compareVersions(left: String, right: String): Int {
        val leftParts = parseNumericVersionParts(left)
        val rightParts = parseNumericVersionParts(right)
        val maxLen = maxOf(leftParts.size, rightParts.size)
        for (i in 0 until maxLen) {
            val l = leftParts.getOrElse(i) { 0 }
            val r = rightParts.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }
        return 0
    }

    fun isNewerVersion(currentVersion: String, latestVersion: String): Boolean =
        compareVersions(latestVersion, currentVersion) > 0

    internal fun parseNumericVersionParts(raw: String): List<Int> {
        val core = normalizeVersion(raw)
            .substringBefore('-')
            .substringBefore('+')
        if (core.isEmpty()) return listOf(0)
        return core.split('.').map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun isTrustedDownloadUrl(urlString: String?): Boolean {
        if (urlString.isNullOrBlank()) return false
        val uri = runCatching { URI(urlString.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        return uri.scheme.equals("https", ignoreCase = true) && host in ALLOWED_DOWNLOAD_HOSTS
    }

    fun parseLatestReleaseJson(rawJson: String): Result<AppReleaseInfo> = runCatching {
        val root = FullBackupSerializer.parseJsonObject(rawJson)
        val isDraft = (root["draft"] as? Boolean) ?: false
        val isPrerelease = (root["prerelease"] as? Boolean) ?: false
        require(!isDraft) { "最新發佈為草稿，略過更新檢查" }
        require(!isPrerelease) { "最新發佈為測試版，略過正式版更新" }

        val tagName = (root["tag_name"] as? String).orEmpty().trim()
        val versionName = normalizeVersion(tagName)
        require(versionName.isNotBlank() && versionName.any { it.isDigit() }) {
            "無法解析版本號"
        }

        val rawHtmlUrl = (root["html_url"] as? String).orEmpty().trim()
        val htmlUrl = if (isTrustedDownloadUrl(rawHtmlUrl)) rawHtmlUrl else DEFAULT_RELEASES_PAGE_URL

        val releaseName = (root["name"] as? String).orEmpty().trim().ifBlank { "v$versionName" }
        val notesSummary = summarizeReleaseBody(root["body"] as? String)

        var bestApkUrl: String? = null
        var bestApkName: String? = null
        val assets = root["assets"] as? List<*>
        assets?.forEach { entry ->
            val asset = entry as? Map<*, *> ?: return@forEach
            val assetName = (asset["name"] as? String).orEmpty().trim()
            val downloadUrl = (asset["browser_download_url"] as? String).orEmpty().trim()
            if (!assetName.endsWith(".apk", ignoreCase = true)) return@forEach
            if (!isTrustedDownloadUrl(downloadUrl)) return@forEach
            val isPreferred = assetName.startsWith("Accounting-", ignoreCase = true)
            if (bestApkUrl == null || isPreferred) {
                bestApkUrl = downloadUrl
                bestApkName = assetName
            }
        }

        AppReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseName = releaseName,
            releaseNotesSummary = notesSummary,
            htmlUrl = htmlUrl,
            apkDownloadUrl = bestApkUrl,
            apkAssetName = bestApkName
        )
    }

    internal fun summarizeReleaseBody(rawBody: String?): String {
        if (rawBody.isNullOrBlank()) return "點此下載最新正式版安裝檔（APK）。"
        val cleanedLines = rawBody
            .lineSequence()
            .map { line ->
                line.trim()
                    .removePrefix("###")
                    .removePrefix("##")
                    .removePrefix("#")
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .replace("**", "")
                    .replace("`", "")
                    .trim()
            }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("<!--") &&
                    !line.startsWith("|") &&
                    !line.startsWith("---") &&
                    !line.equals("Full Changelog", ignoreCase = true)
            }
            .take(2)
            .toList()
        if (cleanedLines.isEmpty()) return "點此下載最新正式版安裝檔（APK）。"
        val joined = cleanedLines.joinToString("；")
        return if (joined.length > 140) "${joined.take(137)}..." else joined
    }

    suspend fun checkForUpdate(
        context: Context,
        apiUrl: String = DEFAULT_LATEST_RELEASE_API_URL
    ): Result<AppUpdateCheckResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val currentVersion = getInstalledVersionName(context)
            val rawJson = fetchHttpsReleaseJson(apiUrl)
            val release = parseLatestReleaseJson(rawJson).getOrThrow()
            val now = System.currentTimeMillis()
            AppUpdatePreferences.recordCheckTimestamp(context, now)

            if (isNewerVersion(currentVersion, release.versionName)) {
                AppUpdatePreferences.saveLatestKnownRelease(context, release)
                AppUpdateCheckResult.UpdateAvailable(
                    currentVersion = currentVersion,
                    release = release
                )
            } else {
                AppUpdatePreferences.clearLatestKnownRelease(context)
                AppUpdateCheckResult.UpToDate(
                    currentVersion = currentVersion,
                    latestVersion = release.versionName
                )
            }
        }
    }

    /**
     * 背景或啟動時檢查更新：若使用者已開啟新版本通知且發現尚未通知過的新版本，發送系統推播。
     */
    suspend fun checkAndNotifyIfNeeded(
        context: Context,
        respectStartupCooldown: Boolean = false
    ): Result<AppUpdateCheckResult?> {
        val appContext = context.applicationContext
        if (!AppUpdatePreferences.isEnabled(appContext)) return Result.success(null)
        if (respectStartupCooldown) {
            val lastChecked = AppUpdatePreferences.getLastCheckedAt(appContext)
            if (lastChecked > 0L && (System.currentTimeMillis() - lastChecked) < STARTUP_CHECK_COOLDOWN_MS) {
                return Result.success(null)
            }
        }
        return checkForUpdate(appContext).map { result ->
            if (result is AppUpdateCheckResult.UpdateAvailable) {
                val lastNotified = AppUpdatePreferences.getLastNotifiedVersion(appContext)
                if (lastNotified != result.release.versionName) {
                    val sent = AppUpdateNotifier.showUpdateNotification(
                        context = appContext,
                        release = result.release
                    )
                    if (sent) {
                        AppUpdatePreferences.markVersionNotified(appContext, result.release.versionName)
                    }
                }
            }
            result
        }
    }

    private fun fetchHttpsReleaseJson(urlString: String): String {
        val uri = URI(urlString)
        val host = uri.host?.lowercase().orEmpty()
        require(uri.scheme.equals("https", ignoreCase = true) && host in ALLOWED_API_HOSTS) {
            "僅允許從受信任的 GitHub API HTTPS 來源檢查版本更新"
        }

        val conn = (URL(urlString).openConnection() as HttpsURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "MorandiAccounting-Android")
        }
        try {
            val code = conn.responseCode
            require(code in 200..299) { "GitHub 更新檢查失敗（HTTP $code）" }
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            conn.inputStream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    require(total <= MAX_RESPONSE_BYTES) { "遠端版本資訊超過安全大小限制" }
                    out.write(buffer, 0, read)
                }
            }
            return out.toString(Charsets.UTF_8.name())
        } finally {
            conn.disconnect()
        }
    }
}
