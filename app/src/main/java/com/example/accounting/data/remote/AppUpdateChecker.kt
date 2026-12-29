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
    val apkAssetName: String?,
    val apkSha256: String? = null,
    val checksumAssetUrl: String? = null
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
    private const val MAX_CHECKSUM_BYTES = 16 * 1024 // 16 KB SHA256SUMS 安全上限
    private const val MAX_TRUSTED_REDIRECTS = 3
    private const val STARTUP_CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L // 6 小時

    private val SHA256_DIGEST_REGEX = Regex("^(?:sha256:)?([0-9a-fA-F]{64})$", RegexOption.IGNORE_CASE)
    private val SHA256_LINE_REGEX = Regex("^([0-9a-fA-F]{64})\\s+\\*?(.+)$")
    private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")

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
     * 語意化版本比對（支援 SemVer 2.0.0 pre-release，例如：
     * `1.1.4` > `1.1.4-rc.1` > `1.1.4-beta.2` > `1.1.4-beta.1` > `1.1.3`）。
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
        val leftPre = parsePreReleaseParts(left)
        val rightPre = parsePreReleaseParts(right)
        return when {
            leftPre.isEmpty() && rightPre.isEmpty() -> 0
            leftPre.isEmpty() -> 1   // 正式版（無 pre-release）嚴格大於任何同版本號的測試版
            rightPre.isEmpty() -> -1
            else -> comparePreReleaseIdentifiers(leftPre, rightPre)
        }
    }

    fun isNewerVersion(currentVersion: String, latestVersion: String): Boolean =
        compareVersions(latestVersion, currentVersion) > 0

    internal fun parseNumericVersionParts(raw: String): List<Int> {
        val core = normalizeVersion(raw)
            .substringBefore('+')
            .substringBefore('-')
        if (core.isEmpty()) return listOf(0)
        return core.split('.').map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    internal fun parsePreReleaseParts(raw: String): List<String> {
        val withoutBuild = normalizeVersion(raw).substringBefore('+')
        val dashIdx = withoutBuild.indexOf('-')
        if (dashIdx < 0) return emptyList()
        val pre = withoutBuild.substring(dashIdx + 1).trim()
        if (pre.isEmpty()) return emptyList()
        return pre.split('.').filter { it.isNotEmpty() }
    }

    private fun comparePreReleaseIdentifiers(left: List<String>, right: List<String>): Int {
        val minLen = minOf(left.size, right.size)
        for (i in 0 until minLen) {
            val l = left[i]
            val r = right[i]
            if (l == r) continue
            val lNum = l.toLongOrNull()
            val rNum = r.toLongOrNull()
            return when {
                lNum != null && rNum != null -> lNum.compareTo(rNum)
                lNum != null -> -1 // SemVer 2.0.0：純數字識別段優先級低於含字母識別段
                rNum != null -> 1
                else -> l.compareTo(r, ignoreCase = true)
            }
        }
        return left.size.compareTo(right.size)
    }

    fun isTrustedDownloadUrl(urlString: String?): Boolean {
        if (urlString.isNullOrBlank()) return false
        val uri = runCatching { URI(urlString.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        return uri.scheme.equals("https", ignoreCase = true) && host in ALLOWED_DOWNLOAD_HOSTS
    }

    fun parseLatestReleaseJson(
        rawJson: String,
        preferFossFlavor: Boolean = !com.example.accounting.data.ocr.StockScreenshotOcrEngine.isOcrAvailableInBuild
    ): Result<AppReleaseInfo> = runCatching {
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
        val rawBody = root["body"] as? String
        val notesSummary = summarizeReleaseBody(rawBody)

        var bestApkUrl: String? = null
        var bestApkName: String? = null
        var bestApkSha256: String? = null
        var bestScore = -1
        val checksumAssets = mutableListOf<Pair<String, String>>()
        val assets = root["assets"] as? List<*>
        assets?.forEach { entry ->
            val asset = entry as? Map<*, *> ?: return@forEach
            val assetName = (asset["name"] as? String).orEmpty().trim()
            val downloadUrl = (asset["browser_download_url"] as? String).orEmpty().trim()
            if (!isTrustedDownloadUrl(downloadUrl)) return@forEach

            if (isChecksumAssetName(assetName)) {
                checksumAssets += assetName to downloadUrl
                return@forEach
            }
            if (!assetName.endsWith(".apk", ignoreCase = true)) return@forEach
            val isAccountingApk = assetName.startsWith("Accounting-", ignoreCase = true)
            val isFossAsset = assetName.contains("-foss", ignoreCase = true)
            val flavorMatches = (isFossAsset == preferFossFlavor)
            val score = when {
                isAccountingApk && flavorMatches -> 3
                flavorMatches -> 2
                isAccountingApk -> 1
                else -> 0
            }
            if (score > bestScore) {
                bestScore = score
                bestApkUrl = downloadUrl
                bestApkName = assetName
                bestApkSha256 = parseSha256Digest(asset["digest"] as? String)
            }
        }

        val resolvedChecksumUrl = selectPreferredChecksumAssetUrl(checksumAssets, bestApkName)
        val resolvedSha256 = bestApkSha256 ?: extractApkSha256FromText(rawBody, bestApkName)

        AppReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseName = releaseName,
            releaseNotesSummary = notesSummary,
            htmlUrl = htmlUrl,
            apkDownloadUrl = bestApkUrl,
            apkAssetName = bestApkName,
            apkSha256 = resolvedSha256,
            checksumAssetUrl = resolvedChecksumUrl
        )
    }

    internal fun parseSha256Digest(rawDigest: String?): String? {
        val trimmed = rawDigest?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return SHA256_DIGEST_REGEX.matchEntire(trimmed)?.groupValues?.get(1)?.lowercase()
    }

    internal fun parseSha256FromChecksums(checksumText: String, targetAssetName: String?): String? {
        if (checksumText.isBlank()) return null
        val targetLower = targetAssetName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val lines = checksumText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (lines.isEmpty()) return null

        if (targetLower != null) {
            lines.forEach { line ->
                val match = SHA256_LINE_REGEX.matchEntire(line) ?: return@forEach
                val hash = match.groupValues[1].lowercase()
                val fileName = match.groupValues[2].trim().substringAfterLast('/').lowercase()
                if (fileName == targetLower) {
                    return hash
                }
            }
        }

        // 針對單一 APK 的獨立 .sha256 檔（僅包含一行純 64 碼十六進位雜湊）
        if (lines.size == 1) {
            val single = lines.first()
            if (SHA256_HEX_REGEX.matches(single)) return single.lowercase()
            SHA256_LINE_REGEX.matchEntire(single)?.let { match ->
                val fileName = match.groupValues[2].trim().substringAfterLast('/').lowercase()
                if (targetLower == null || fileName == targetLower) {
                    return match.groupValues[1].lowercase()
                }
            }
        }
        return null
    }

    private fun extractApkSha256FromText(rawBody: String?, targetAssetName: String?): String? {
        if (rawBody.isNullOrBlank() || targetAssetName.isNullOrBlank()) return null
        val directMatch = parseSha256FromChecksums(rawBody, targetAssetName)
        if (directMatch != null) return directMatch

        val targetLower = targetAssetName.trim().lowercase()
        val hexInLineRegex = Regex("\\b([0-9a-fA-F]{64})\\b")
        rawBody.lineSequence().forEach { line ->
            if (line.lowercase().contains(targetLower)) {
                val hex = hexInLineRegex.find(line)?.groupValues?.get(1)?.lowercase()
                if (hex != null) return hex
            }
        }
        return null
    }

    private fun isChecksumAssetName(assetName: String): Boolean {
        val lower = assetName.lowercase()
        return lower == "sha256sums" ||
            lower == "sha256sums.txt" ||
            lower.endsWith(".sha256") ||
            lower.endsWith(".sha256.txt")
    }

    private fun selectPreferredChecksumAssetUrl(
        checksumAssets: List<Pair<String, String>>,
        targetApkName: String?
    ): String? {
        if (checksumAssets.isEmpty()) return null
        val targetLower = targetApkName?.trim()?.lowercase()
        if (!targetLower.isNullOrEmpty()) {
            checksumAssets.firstOrNull { entry ->
                val lower = entry.first.lowercase()
                lower == "$targetLower.sha256" || lower == "$targetLower.sha256.txt"
            }?.let { return it.second }
        }
        checksumAssets.firstOrNull { entry ->
            entry.first.equals("SHA256SUMS.txt", ignoreCase = true) ||
                entry.first.equals("SHA256SUMS", ignoreCase = true)
        }?.let { return it.second }
        return checksumAssets.first().second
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
            var release = parseLatestReleaseJson(rawJson).getOrThrow()
            // 若 Release API 資產未附帶 digest，安全嘗試從同版本受信任的 SHA256SUMS.txt 補齊官方雜湊值
            if (release.apkSha256.isNullOrBlank() &&
                !release.checksumAssetUrl.isNullOrBlank() &&
                !release.apkAssetName.isNullOrBlank()
            ) {
                val fetchedSha256 = runCatchingCancellable {
                    val checksumBody = fetchTrustedChecksumText(release.checksumAssetUrl)
                    parseSha256FromChecksums(checksumBody, release.apkAssetName)
                }.getOrNull()
                if (!fetchedSha256.isNullOrBlank()) {
                    release = release.copy(apkSha256 = fetchedSha256)
                }
            }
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

    /**
     * 安全讀取 GitHub Release 附帶的 `SHA256SUMS.txt` / `.sha256` 資產檔：
     * 關閉自動重導向並逐跳驗證 HTTPS 與白名單下載主機（最多 3 跳），且限制大小為 16 KB。
     */
    private fun fetchTrustedChecksumText(initialUrl: String): String {
        var currentUrl = initialUrl
        for (hop in 0..MAX_TRUSTED_REDIRECTS) {
            require(isTrustedDownloadUrl(currentUrl)) {
                "僅允許從受信任的 GitHub HTTPS 來源讀取 SHA-256 校驗檔"
            }
            val conn = (URL(currentUrl).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", "text/plain, */*;q=0.5")
                setRequestProperty("User-Agent", "MorandiAccounting-Android")
            }
            try {
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")?.trim().orEmpty()
                    require(location.isNotEmpty() && hop < MAX_TRUSTED_REDIRECTS) {
                        "SHA-256 校驗檔重導向異常"
                    }
                    val resolved = URI(currentUrl).resolve(location).toString()
                    require(isTrustedDownloadUrl(resolved)) {
                        "SHA-256 校驗檔重導向至非受信任主機，已中止讀取"
                    }
                    currentUrl = resolved
                    continue
                }
                require(code in 200..299) { "無法讀取 SHA-256 校驗檔（HTTP $code）" }
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4 * 1024)
                var total = 0
                conn.inputStream.use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        require(total <= MAX_CHECKSUM_BYTES) { "SHA-256 校驗檔超過安全大小限制" }
                        out.write(buffer, 0, read)
                    }
                }
                return out.toString(Charsets.UTF_8.name())
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("SHA-256 校驗檔重導向次數過多")
    }
}
