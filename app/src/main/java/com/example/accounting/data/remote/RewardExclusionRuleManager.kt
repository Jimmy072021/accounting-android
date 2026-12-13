package com.example.accounting.data.remote

import android.content.Context
import androidx.core.content.edit
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.RewardExclusionRuleSet
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * 負責從 GitHub Raw HTTPS 來源自動同步「信用卡／簽帳卡不回饋規則 JSON」，
 * 並以本機快取保存，確保離線或遠端格式異常時仍可穩定使用內建或上次快取的規則。
 *
 * S12：
 * - 不再將使用者提供的 40 碼 commit SHA 永久連結偷改成浮動的 `main` 分支。
 * - 支援於網址加上 `#sha256=<64碼十六進位>` 或透過 [setExpectedSha256] 釘選雜湊值，
 *   下載後立即驗證 SHA-256，不符時拒絕套用並保留原安全清單。
 */
class RewardExclusionRuleManager(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configuredUrl = MutableStateFlow(loadConfiguredUrl())
    val configuredUrl: StateFlow<String> = _configuredUrl.asStateFlow()

    private val _lastSyncedAt = MutableStateFlow(prefs.getLong(KEY_LAST_SYNCED_AT, 0L))
    val lastSyncedAt: StateFlow<Long> = _lastSyncedAt.asStateFlow()

    private val _lastSyncedSha256 = MutableStateFlow(prefs.getString(KEY_LAST_SHA256, "").orEmpty())
    val lastSyncedSha256: StateFlow<String> = _lastSyncedSha256.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private fun loadConfiguredUrl(): String {
        val saved = prefs.getString(KEY_RULES_URL, null)?.trim()
        // F4：自動將舊版未釘選的 main 預設網址升級為釘選 commit SHA 與 #sha256= 的安全預設網址
        return if (saved.isNullOrBlank() || saved == LEGACY_UNPINNED_RULES_URL) {
            DEFAULT_RULES_URL
        } else {
            saved
        }
    }

    fun setExpectedSha256(sha256Hex: String?) {
        val normalized = sha256Hex?.trim()?.lowercase().orEmpty()
        require(normalized.isEmpty() || SHA256_HEX_REGEX.matches(normalized)) {
            "SHA-256 釘選值必須為 64 碼十六進位字串"
        }
        prefs.edit { putString(KEY_PINNED_SHA256, normalized) }
    }

    /**
     * 啟動時立即載入上次成功下載的本機快取（無需等網路），若快取損壞則自動退回內建清單。
     */
    fun loadCachedRules() {
        val cachedJson = prefs.getString(KEY_CACHED_JSON, null) ?: return
        val expectedPin = resolveExpectedSha256(_configuredUrl.value)
        if (expectedPin != null && sha256Hex(cachedJson) != expectedPin) {
            CardRewardExclusionRules.resetToBuiltIn()
            return
        }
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
        prefs.edit { putString(KEY_RULES_URL, normalized) }
        _configuredUrl.value = normalized
        return syncNow()
    }

    suspend fun resetToDefaultUrlAndSync(): Result<RewardExclusionRuleSet> {
        prefs.edit {
            putString(KEY_RULES_URL, DEFAULT_RULES_URL)
            remove(KEY_PINNED_SHA256)
        }
        _configuredUrl.value = DEFAULT_RULES_URL
        return syncNow()
    }

    suspend fun syncNow(): Result<RewardExclusionRuleSet> = withContext(Dispatchers.IO) {
        // S-01：改用原子 compareAndSet 防止背景排程與設定頁同時觸發重複同步
        if (!_isSyncing.compareAndSet(expect = false, update = true)) {
            return@withContext Result.success(CardRewardExclusionRules.activeRuleSet.value)
        }
        try {
            runCatchingCancellable {
                val configured = normalizeAndValidateUrl(_configuredUrl.value).getOrThrow()
                val expectedPin = resolveExpectedSha256(configured)
                val fetchUrl = stripHashFragment(configured)
                val rawJson = fetchHttpsJson(fetchUrl)
                val actualHash = sha256Hex(rawJson)
                if (expectedPin != null) {
                    require(actualHash.equals(expectedPin, ignoreCase = true)) {
                        "遠端規則檔 SHA-256 驗證不符，已拒絕載入（預期 ${expectedPin.take(12)}…，實際 ${actualHash.take(12)}…）"
                    }
                }
                val parsed = CardRewardExclusionRules.parseRuleSetJson(rawJson, isFromRemote = true).getOrThrow()
                val now = System.currentTimeMillis()
                prefs.edit {
                    putString(KEY_CACHED_JSON, rawJson)
                    putLong(KEY_LAST_SYNCED_AT, now)
                    putString(KEY_LAST_SHA256, actualHash)
                }
                _lastSyncedAt.value = now
                _lastSyncedSha256.value = actualHash
                CardRewardExclusionRules.applyRuleSet(parsed)
                parsed
            }
        } finally {
            _isSyncing.value = false
        }
    }

    private fun resolveExpectedSha256(urlWithOptionalFragment: String): String? {
        extractSha256PinFromUrl(urlWithOptionalFragment)?.let { return it }
        return prefs.getString(KEY_PINNED_SHA256, null)?.trim()?.lowercase()?.takeIf {
            SHA256_HEX_REGEX.matches(it)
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
        internal const val LEGACY_UNPINNED_RULES_URL =
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/main/reward_exclusions.json"

        const val DEFAULT_RULES_COMMIT_SHA = "9a0ef3778c18292408470857c2599292311e431e"
        const val DEFAULT_RULES_SHA256 =
            "279d8e8194330557fa4de00ad2e23ac80f60e9581ac140e14dee03c51902f30f"

        // F4：預設規則檔以完整 40 碼 commit SHA 與 #sha256= 內容雜湊雙重釘選，避免可變分支遭未預期替換
        const val DEFAULT_RULES_URL =
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/$DEFAULT_RULES_COMMIT_SHA/reward_exclusions.json#sha256=$DEFAULT_RULES_SHA256"

        private const val PREFS_NAME = "reward_exclusion_rules_prefs"
        private const val KEY_RULES_URL = "rules_url"
        private const val KEY_CACHED_JSON = "cached_json"
        private const val KEY_LAST_SYNCED_AT = "last_synced_at"
        private const val KEY_LAST_SHA256 = "last_sha256"
        private const val KEY_PINNED_SHA256 = "pinned_sha256"
        private const val DEFAULT_SYNC_INTERVAL_MS = 12L * 60L * 60L * 1000L // 12 小時

        private val ALLOWED_HOSTS = setOf(
            "raw.githubusercontent.com",
            "gist.githubusercontent.com"
        )

        private val GITHUB_BLOB_REGEX =
            Regex("^https://github\\.com/([^/]+)/([^/]+)/blob/([^/]+)/(.+)$", RegexOption.IGNORE_CASE)
        private val SHA256_FRAGMENT_REGEX =
            Regex("^sha256=([0-9a-fA-F]{64})$", RegexOption.IGNORE_CASE)
        internal val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")

        fun sha256Hex(content: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(content.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun extractSha256PinFromUrl(url: String): String? {
            val fragment = runCatching { URI(url).fragment }.getOrNull()?.trim() ?: return null
            return SHA256_FRAGMENT_REGEX.matchEntire(fragment)?.groupValues?.get(1)?.lowercase()
        }

        internal fun stripHashFragment(url: String): String = url.substringBefore('#')

        /**
         * S12：驗證並自動轉換 GitHub 網址：
         * - 支援直接貼 `raw.githubusercontent.com` / `gist.githubusercontent.com` 網址（可選附 `#sha256=<64-hex>` 釘選雜湊）
         * - 若貼上 GitHub `blob` 連結，原樣保留 ref（包含 40 碼 commit SHA，絕不再偷改成浮動 `main` 分支）。
         */
        fun normalizeAndValidateUrl(rawInput: String): Result<String> = runCatchingCancellable {
            val trimmed = rawInput.trim()
            require(trimmed.isNotEmpty()) { "請輸入 GitHub JSON 規則檔網址" }

            val basePart = trimmed.substringBefore('#')
            val fragmentPart = trimmed.substringAfter('#', missingDelimiterValue = "").trim()
            if (fragmentPart.isNotEmpty()) {
                require(SHA256_FRAGMENT_REGEX.matches(fragmentPart)) {
                    "網址 # 片段僅支援 #sha256=<64碼十六進位雜湊>"
                }
            }

            val convertedBase = GITHUB_BLOB_REGEX.matchEntire(basePart)?.let { match ->
                val owner = match.groupValues[1]
                val repo = match.groupValues[2]
                val ref = match.groupValues[3]
                val path = match.groupValues[4]
                // S12：完整保留原始 ref（若是 commit SHA 就釘死該 commit，不降級為 main）
                "https://raw.githubusercontent.com/$owner/$repo/$ref/$path"
            } ?: basePart

            val uri = URI(convertedBase)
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
            if (fragmentPart.isNotEmpty()) "$convertedBase#${fragmentPart.lowercase()}" else convertedBase
        }
    }
}
