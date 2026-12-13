package com.example.accounting.data.remote

import android.content.Context
import androidx.core.content.edit
import com.example.accounting.domain.calculator.CardPresetCatalogSet
import com.example.accounting.domain.calculator.CardRewardPresetsCatalog
import com.example.accounting.domain.util.runCatchingCancellable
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
 * 負責從獨立 GitHub Raw HTTPS JSON（`card_presets.json`）自動同步台灣各銀行卡片回饋範本庫，
 * 離線或檔案尚未建立時自動使用內建全台灣銀行卡片庫，絕不影響離線操作。
 * 支援透過 `#sha256=<64-hex>` 或 [setExpectedSha256] 釘選內容雜湊值驗證完整性（S12 + S-01）。
 */
class CardPresetSyncManager internal constructor(
    context: Context,
    private val httpFetcher: (String) -> String
) {

    constructor(context: Context) : this(context, ::defaultFetchHttpsJson)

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
        val saved = prefs.getString(KEY_PRESETS_URL, null)?.trim()
        // F4：自動將舊版未釘選的 main 預設網址升級為釘選 commit SHA 與 #sha256= 的安全預設網址
        return if (saved.isNullOrBlank() || saved == LEGACY_UNPINNED_PRESETS_URL) {
            DEFAULT_PRESETS_URL
        } else {
            saved
        }
    }

    fun setExpectedSha256(sha256Hex: String?) {
        val normalized = sha256Hex?.trim()?.lowercase().orEmpty()
        require(normalized.isEmpty() || RewardExclusionRuleManager.SHA256_HEX_REGEX.matches(normalized)) {
            "SHA-256 釘選值必須為 64 碼十六進位字串"
        }
        prefs.edit { putString(KEY_PINNED_SHA256, normalized) }
    }

    fun loadCachedCatalog() {
        val cachedJson = prefs.getString(KEY_CACHED_JSON, null) ?: return
        val expectedPin = resolveExpectedSha256(_configuredUrl.value)
        if (expectedPin != null && RewardExclusionRuleManager.sha256Hex(cachedJson) != expectedPin) {
            CardRewardPresetsCatalog.resetToBuiltIn()
            return
        }
        CardRewardPresetsCatalog.parseCatalogJson(cachedJson, isFromRemote = true)
            .onSuccess { CardRewardPresetsCatalog.applyCatalog(it) }
            .onFailure { CardRewardPresetsCatalog.resetToBuiltIn() }
    }

    suspend fun syncIfStale(maxAgeMillis: Long = DEFAULT_SYNC_INTERVAL_MS): Result<CardPresetCatalogSet> {
        val now = System.currentTimeMillis()
        val last = _lastSyncedAt.value
        val hasCache = !prefs.getString(KEY_CACHED_JSON, null).isNullOrBlank()
        if (hasCache && last > 0L && (now - last) < maxAgeMillis) {
            return Result.success(CardRewardPresetsCatalog.activeCatalog.value)
        }
        return syncNow()
    }

    suspend fun updateUrlAndSync(rawUrl: String): Result<CardPresetCatalogSet> {
        val normalized = RewardExclusionRuleManager.normalizeAndValidateUrl(rawUrl)
            .getOrElse { return Result.failure(it) }
        prefs.edit { putString(KEY_PRESETS_URL, normalized) }
        _configuredUrl.value = normalized
        return syncNow()
    }

    suspend fun resetToDefaultUrlAndSync(): Result<CardPresetCatalogSet> {
        prefs.edit {
            putString(KEY_PRESETS_URL, DEFAULT_PRESETS_URL)
            remove(KEY_PINNED_SHA256)
        }
        _configuredUrl.value = DEFAULT_PRESETS_URL
        return syncNow()
    }

    suspend fun syncNow(): Result<CardPresetCatalogSet> = withContext(Dispatchers.IO) {
        // S-01：改用原子 compareAndSet 防止並發重複發起同步與交錯寫入快取
        if (!_isSyncing.compareAndSet(expect = false, update = true)) {
            return@withContext Result.success(CardRewardPresetsCatalog.activeCatalog.value)
        }
        try {
            runCatchingCancellable {
                val configured = RewardExclusionRuleManager.normalizeAndValidateUrl(_configuredUrl.value).getOrThrow()
                val expectedPin = resolveExpectedSha256(configured)
                val rawJson = httpFetcher(RewardExclusionRuleManager.stripHashFragment(configured))
                val actualHash = RewardExclusionRuleManager.sha256Hex(rawJson)
                if (expectedPin != null) {
                    require(actualHash.equals(expectedPin, ignoreCase = true)) {
                        "遠端卡片庫 SHA-256 驗證不符，已拒絕載入"
                    }
                }
                val parsed = CardRewardPresetsCatalog.parseCatalogJson(rawJson, isFromRemote = true).getOrThrow()
                require(parsed.presets.isNotEmpty()) {
                    "遠端卡片庫內容為空，已拒絕覆寫本機預設卡片庫"
                }
                val now = System.currentTimeMillis()
                prefs.edit {
                    putString(KEY_CACHED_JSON, rawJson)
                    putLong(KEY_LAST_SYNCED_AT, now)
                    putString(KEY_LAST_SHA256, actualHash)
                }
                _lastSyncedAt.value = now
                _lastSyncedSha256.value = actualHash
                CardRewardPresetsCatalog.applyCatalog(parsed)
                parsed
            }
        } finally {
            _isSyncing.value = false
        }
    }

    private fun resolveExpectedSha256(urlWithOptionalFragment: String): String? {
        RewardExclusionRuleManager.extractSha256PinFromUrl(urlWithOptionalFragment)?.let { return it }
        return prefs.getString(KEY_PINNED_SHA256, null)?.trim()?.lowercase()?.takeIf {
            RewardExclusionRuleManager.SHA256_HEX_REGEX.matches(it)
        }
    }

    companion object {
        internal const val LEGACY_UNPINNED_PRESETS_URL =
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/main/card_presets.json"

        const val DEFAULT_RULES_COMMIT_SHA = "9a0ef3778c18292408470857c2599292311e431e"
        const val DEFAULT_PRESETS_SHA256 =
            "0848e2fb12ab37fde27ea1dc3a62b8ef28260ec72daf798f62374ef643242c29"

        // F4：預設規則檔以完整 40 碼 commit SHA 與 #sha256= 內容雜湊雙重釘選，避免可變分支遭未預期替換
        const val DEFAULT_PRESETS_URL =
            "https://raw.githubusercontent.com/Jimmy072021/accounting-rules/$DEFAULT_RULES_COMMIT_SHA/card_presets.json#sha256=$DEFAULT_PRESETS_SHA256"

        private const val PREFS_NAME = "card_reward_presets_prefs"
        private const val KEY_PRESETS_URL = "presets_url"
        private const val KEY_CACHED_JSON = "cached_json"
        private const val KEY_LAST_SYNCED_AT = "last_synced_at"
        private const val KEY_LAST_SHA256 = "last_sha256"
        private const val KEY_PINNED_SHA256 = "pinned_sha256"
        private const val DEFAULT_SYNC_INTERVAL_MS = 12L * 60L * 60L * 1000L

        private val ALLOWED_HOSTS = setOf(
            "raw.githubusercontent.com",
            "gist.githubusercontent.com"
        )

        private fun defaultFetchHttpsJson(urlString: String): String {
            val uri = URI(urlString)
            val host = uri.host?.lowercase().orEmpty()
            require(uri.scheme.equals("https", ignoreCase = true) && host in ALLOWED_HOSTS) {
                "僅允許從受信任的 GitHub HTTPS 來源下載卡片回饋庫"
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
                require(code in 200..299) {
                    if (code == 404) {
                        "尚未在 GitHub 找到 card_presets.json（HTTP 404），目前先使用內建全台灣銀行卡片庫"
                    } else {
                        "無法下載卡片回饋庫（HTTP $code），目前使用本機卡片庫"
                    }
                }
                val maxBytes = CardRewardPresetsCatalog.MAX_CATALOG_JSON_BYTES
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        require(total <= maxBytes) { "遠端卡片回饋庫超過 256 KB 上限，已中止下載" }
                        out.write(buffer, 0, read)
                    }
                }
                return out.toString(Charsets.UTF_8.name())
            } finally {
                conn.disconnect()
            }
        }
    }
}
