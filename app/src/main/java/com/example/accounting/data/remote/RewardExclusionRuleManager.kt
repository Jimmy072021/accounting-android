package com.example.accounting.data.remote

import android.content.Context
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.RewardExclusionRuleSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * 負責從 GitHub Raw HTTPS 來源自動同步「信用卡／簽帳卡不回饋規則 JSON」，
 * 並以本機快取保存，確保離線或遠端格式異常時仍可穩定使用內建或上次快取的規則。
 */
class RewardExclusionRuleManager(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configuredUrl = MutableStateFlow(loadConfiguredUrl())
    val configuredUrl: StateFlow<String> = _configuredUrl.asStateFlow()

    private val _lastSyncedAt = MutableStateFlow(prefs.getLong(KEY_LAST_SYNCED_AT, 0L))
    val lastSyncedAt: StateFlow<Long> = _lastSyncedAt.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private fun loadConfiguredUrl(): String {
        val saved = prefs.getString(KEY_RULES_URL, null)?.trim()
        return if (saved.isNullOrBlank()) DEFAULT_RULES_URL else saved
    }

    /**
     * 啟動時立即載入上次成功下載的本機快取（無需等網路），若快取損壞則自動退回內建清單。
     */
    fun loadCachedRules() {
        val cachedJson = prefs.getString(KEY_CACHED_JSON, null) ?: return
        CardRewardExclusionRules.parseRuleSetJson(cachedJson, isFromRemote = true)
            .onSuccess { CardRewardExclusionRules.applyRuleSet(it) }
            .onFailure { CardRewardExclusionRules.resetToBuiltIn() }
    }

    /**
     * 若距離上次同步超過 [maxAgeMillis]（預設 12 小時），自動在背景拉取最新 JSON。
     */
    suspend fun syncIfStale(maxAgeMillis: Long = DEFAULT_SYNC_INTERVAL_MS): Result<RewardExclusionRuleSet> {
        val now = System.currentTimeMillis()
        val last = _lastSyncedAt.value
        val hasCache = !prefs.getString(KEY_CACHED_JSON, null).isNullOrBlank()
        if (hasCache && last > 0L && (now - last) < maxAgeMillis) {
            return Result.success(CardRewardExclusionRules.activeRuleSet.value)
        }
        return syncNow()
    }

    suspend fun updateUrlAndSync(rawUrl: String): Result<RewardExclusionRuleSet> {
        val normalized = normalizeAndValidateUrl(rawUrl).getOrElse { return Result.failure(it) }
        prefs.edit().putString(KEY_RULES_URL, normalized).apply()
        _configuredUrl.value = normalized
        return syncNow()
    }

    suspend fun resetToDefaultUrlAndSync(): Result<RewardExclusionRuleSet> {
        prefs.edit().putString(KEY_RULES_URL, DEFAULT_RULES_URL).apply()
        _configuredUrl.value = DEFAULT_RULES_URL
        return syncNow()
    }

    suspend fun syncNow(): Result<RewardExclusionRuleSet> = withContext(Dispatchers.IO) {
        if (_isSyncing.value) {
            return@withContext Result.success(CardRewardExclusionRules.activeRuleSet.value)
        }
        _isSyncing.value = true
        try {
            val targetUrl = normalizeAndValidateUrl(_configuredUrl.value).getOrThrow()
            val rawJson = fetchHttpsJson(targetUrl)
            val parsed = CardRewardExclusionRules.parseRuleSetJson(rawJson, isFromRemote = true).getOrThrow()
            val now = System.currentTimeMillis()
            prefs.edit()
                .putString(KEY_CACHED_JSON, rawJson)
                .putLong(KEY_LAST_SYNCED_AT, now)
                .apply()
            _lastSyncedAt.value = now
            CardRewardExclusionRules.applyRuleSet(parsed)
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }

    private fun fetchHttpsJson(urlString: String): String {
        val parsedUri = URI(urlString)
        val host = parsedUri.host?.lowercase().orEmpty()
        require(parsedUri.scheme.equals("https", ignoreCase = true) && host in ALLOWED_HOSTS) {
            "僅允許從受信任的 GitHub HTTPS 來源下載規則檔"
        }

        val conn = (URL(urlString).openConnection() as HttpsURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("Accept", "application/json, text/plain;q=0.9")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "AccountingAndroidApp/1.0")
        }

        try {
            val code = conn.responseCode
            require(code in 200..299) { "無法下載規則檔（HTTP $code），請確認倉庫為公開且檔案存在" }
            val maxBytes = CardRewardExclusionRules.MAX_RULES_JSON_BYTES
            val out = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    require(total <= maxBytes) { "遠端規則檔超過 256 KB 上限，已中止下載" }
                    out.write(buffer, 0, read)
                }
            }
            return out.toString(Charsets.UTF_8.name())
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DEFAULT_RULES_URL =
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/main/reward_exclusions.json"

        private const val PREFS_NAME = "reward_exclusion_rules_prefs"
        private const val KEY_RULES_URL = "rules_url"
        private const val KEY_CACHED_JSON = "cached_json"
        private const val KEY_LAST_SYNCED_AT = "last_synced_at"
        private const val DEFAULT_SYNC_INTERVAL_MS = 12L * 60L * 60L * 1000L // 12 小時

        private val ALLOWED_HOSTS = setOf(
            "raw.githubusercontent.com",
            "gist.githubusercontent.com"
        )

        private val GITHUB_BLOB_REGEX =
            Regex("^https://github\\.com/([^/]+)/([^/]+)/blob/([^/]+)/(.+)$", RegexOption.IGNORE_CASE)
        private val COMMIT_SHA_REGEX = Regex("^[0-9a-fA-F]{40}$")

        /**
         * 驗證並自動轉換 GitHub 網址：
         * - 支援直接貼 `raw.githubusercontent.com` / `gist.githubusercontent.com` 網址
         * - 若使用者貼上一般 GitHub `blob` 網頁連結（或含 40 碼 commit 永久連結），
         *   會自動轉為對應的 Raw 網址（並將 commit 永久連結自動指向 `main` 分支，以支援日後自動更新）。
         */
        fun normalizeAndValidateUrl(rawInput: String): Result<String> = runCatching {
            val trimmed = rawInput.trim()
            require(trimmed.isNotEmpty()) { "請輸入 GitHub JSON 規則檔網址" }

            val converted = GITHUB_BLOB_REGEX.matchEntire(trimmed)?.let { match ->
                val owner = match.groupValues[1]
                val repo = match.groupValues[2]
                val rawRef = match.groupValues[3]
                val path = match.groupValues[4]
                // 永久連結含 40 碼 commit SHA 會鎖死在舊版，改轉 main 分支即可自動吃到後續更新
                val branchRef = if (COMMIT_SHA_REGEX.matches(rawRef)) "main" else rawRef
                "https://raw.githubusercontent.com/$owner/$repo/$branchRef/$path"
            } ?: trimmed

            val uri = URI(converted)
            require(uri.scheme.equals("https", ignoreCase = true)) {
                "安全考量僅支援 HTTPS 加密網址"
            }
            val host = uri.host?.lowercase().orEmpty()
            require(host in ALLOWED_HOSTS) {
                "為保護安全，僅允許 GitHub（raw.githubusercontent.com / gist.githubusercontent.com）來源"
            }
            require(!uri.path.isNullOrBlank() && uri.path.endsWith(".json", ignoreCase = true)) {
                "網址必須指向 .json 規則檔案"
            }
            converted
        }
    }
}
