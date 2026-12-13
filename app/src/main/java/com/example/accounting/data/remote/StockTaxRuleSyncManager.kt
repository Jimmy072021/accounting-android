package com.example.accounting.data.remote

import android.content.Context
import androidx.core.content.edit
import com.example.accounting.domain.calculator.TaiwanStockTaxRuleSet
import com.example.accounting.domain.calculator.TaiwanStockTaxRules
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
 * F3 + F4：負責從受信任的 GitHub Raw HTTPS JSON（`stock_tax_rules.json`）同步台股證交稅規則
 * （含債券 ETF 停徵期限延長、主動式債券 ETF 與槓桿／反向 ETF 排除清單），
 * 完整沿用白名單網域、停用重新導向、256 KB 大小上限與 `#sha256=` 雜湊釘選驗證。
 * 離線或遠端尚未提供檔案時自動安全退回內建規則，絕不影響計算與離線操作。
 */
class StockTaxRuleSyncManager internal constructor(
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

    private fun loadConfiguredUrl(): String =
        prefs.getString(KEY_RULES_URL, null)?.trim().orEmpty()

    fun setExpectedSha256(sha256Hex: String?) {
        val normalized = sha256Hex?.trim()?.lowercase().orEmpty()
        require(normalized.isEmpty() || RewardExclusionRuleManager.SHA256_HEX_REGEX.matches(normalized)) {
            "SHA-256 釘選值必須為 64 碼十六進位字串"
        }
        prefs.edit { putString(KEY_PINNED_SHA256, normalized) }
    }

    fun loadCachedRules() {
        val cachedJson = prefs.getString(KEY_CACHED_JSON, null) ?: return
        val expectedPin = resolveExpectedSha256(_configuredUrl.value)
        if (expectedPin != null && RewardExclusionRuleManager.sha256Hex(cachedJson) != expectedPin) {
            TaiwanStockTaxRules.resetToBuiltIn()
            return
        }
        TaiwanStockTaxRules.parseRuleSetJson(cachedJson, isFromRemote = true)
            .onSuccess { TaiwanStockTaxRules.applyRuleSet(it) }
            .onFailure { TaiwanStockTaxRules.resetToBuiltIn() }
    }

    suspend fun syncIfStale(maxAgeMillis: Long = DEFAULT_SYNC_INTERVAL_MS): Result<TaiwanStockTaxRuleSet> {
        // 未設定遠端 URL 時僅使用內建日期化規則，不發起無效網路請求
        if (_configuredUrl.value.isBlank()) {
            return Result.success(TaiwanStockTaxRules.activeRuleSet.value)
        }
        val now = System.currentTimeMillis()
        val last = _lastSyncedAt.value
        val hasCache = !prefs.getString(KEY_CACHED_JSON, null).isNullOrBlank()
        if (hasCache && last > 0L && (now - last) < maxAgeMillis) {
            return Result.success(TaiwanStockTaxRules.activeRuleSet.value)
        }
        return syncNow()
    }

    suspend fun updateUrlAndSync(rawUrl: String): Result<TaiwanStockTaxRuleSet> {
        val normalized = RewardExclusionRuleManager.normalizeAndValidateUrl(rawUrl)
            .getOrElse { return Result.failure(it) }
        prefs.edit { putString(KEY_RULES_URL, normalized) }
        _configuredUrl.value = normalized
        return syncNow()
    }

    fun clearRemoteUrlAndResetToBuiltIn() {
        prefs.edit {
            remove(KEY_RULES_URL)
            remove(KEY_CACHED_JSON)
            remove(KEY_LAST_SYNCED_AT)
            remove(KEY_LAST_SHA256)
            remove(KEY_PINNED_SHA256)
        }
        _configuredUrl.value = ""
        _lastSyncedAt.value = 0L
        _lastSyncedSha256.value = ""
        TaiwanStockTaxRules.resetToBuiltIn()
    }

    suspend fun syncNow(): Result<TaiwanStockTaxRuleSet> = withContext(Dispatchers.IO) {
        val currentUrl = _configuredUrl.value.trim()
        if (currentUrl.isBlank()) {
            return@withContext Result.success(TaiwanStockTaxRules.activeRuleSet.value)
        }
        if (!_isSyncing.compareAndSet(expect = false, update = true)) {
            return@withContext Result.success(TaiwanStockTaxRules.activeRuleSet.value)
        }
        try {
            runCatchingCancellable {
                val configured = RewardExclusionRuleManager.normalizeAndValidateUrl(currentUrl).getOrThrow()
                val expectedPin = resolveExpectedSha256(configured)
                val rawJson = httpFetcher(RewardExclusionRuleManager.stripHashFragment(configured))
                val actualHash = RewardExclusionRuleManager.sha256Hex(rawJson)
                if (expectedPin != null) {
                    require(actualHash.equals(expectedPin, ignoreCase = true)) {
                        "遠端台股稅率規則 SHA-256 驗證不符，已拒絕載入"
                    }
                }
                val parsed = TaiwanStockTaxRules.parseRuleSetJson(rawJson, isFromRemote = true).getOrThrow()
                val now = System.currentTimeMillis()
                prefs.edit {
                    putString(KEY_CACHED_JSON, rawJson)
                    putLong(KEY_LAST_SYNCED_AT, now)
                    putString(KEY_LAST_SHA256, actualHash)
                }
                _lastSyncedAt.value = now
                _lastSyncedSha256.value = actualHash
                TaiwanStockTaxRules.applyRuleSet(parsed)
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
        private const val PREFS_NAME = "stock_tax_rules_prefs"
        private const val KEY_RULES_URL = "tax_rules_url"
        private const val KEY_CACHED_JSON = "cached_json"
        private const val KEY_LAST_SYNCED_AT = "last_synced_at"
        private const val KEY_LAST_SHA256 = "last_sha256"
        private const val KEY_PINNED_SHA256 = "pinned_sha256"
        private const val DEFAULT_SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L

        private val ALLOWED_HOSTS = setOf(
            "raw.githubusercontent.com",
            "gist.githubusercontent.com"
        )

        private fun defaultFetchHttpsJson(urlString: String): String {
            val uri = URI(urlString)
            val host = uri.host?.lowercase().orEmpty()
            require(uri.scheme.equals("https", ignoreCase = true) && host in ALLOWED_HOSTS) {
                "僅允許從受信任的 GitHub HTTPS 來源下載台股稅率規則"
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
                require(code in 200..299) { "無法下載台股稅率規則檔（HTTP $code），目前使用內建規則" }
                val maxBytes = TaiwanStockTaxRules.MAX_RULES_JSON_BYTES
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        require(total <= maxBytes) { "遠端台股稅率規則檔超過 256 KB 上限，已中止下載" }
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
