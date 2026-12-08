package com.example.accounting.data.remote

import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection

data class StockQuote(
    val inputSymbol: String,
    val resolvedSymbol: String,
    val name: String,
    val price: Double,
    val previousClose: Double,
    val currency: String,
    val exchangeRateToTwd: Double,
    val fetchedAt: Long = System.currentTimeMillis()
)

class StockPriceService {

    private data class CachedRate(val rate: Double, val timestamp: Long)

    private val cachedRates = ConcurrentHashMap<String, CachedRate>()

    private val taiwanCodeRegex = Regex("^\\d{4,6}[A-Za-z]?$")
    private val validTickerRegex = Regex("^[A-Z0-9.\\-^=]{1,20}$")
    private val currencyCodeRegex = Regex("^[A-Z]{3}$")

    suspend fun fetchQuote(
        rawInput: String,
        fallbackCurrency: String? = null,
        fallbackExchangeRateToTwd: Double? = null
    ): Result<StockQuote> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val cleaned = rawInput.trim().uppercase()
            require(cleaned.isNotEmpty()) { "請輸入股票代碼（例：2330、0050、AAPL）" }
            require(validTickerRegex.matches(cleaned)) { "股票代碼格式不正確，僅限英數字、點號與連字號" }

            when {
                cleaned.endsWith(".TW") || cleaned.endsWith(".TWO") -> {
                    val baseCode = cleaned.substringBefore(".")
                    fetchTaiwanStock(inputSymbol = baseCode, preferredSuffix = cleaned.substringAfter("."))
                }
                taiwanCodeRegex.matches(cleaned) -> {
                    fetchTaiwanStock(inputSymbol = cleaned, preferredSuffix = null)
                }
                else -> {
                    fetchGlobalStock(
                        symbol = cleaned,
                        fallbackCurrency = fallbackCurrency,
                        fallbackExchangeRateToTwd = fallbackExchangeRateToTwd
                    )
                }
            }
        }
    }

    private fun fetchTaiwanStock(
        inputSymbol: String,
        preferredSuffix: String?
    ): StockQuote {
        val twseInfo = fetchFromTwseMis(inputSymbol, preferredSuffix)

        // 優先採用證交所 / 櫃買中心官方即時成交價與昨收價（與台灣券商 App 同步，避免 Yahoo 延遲報價）
        if (twseInfo != null &&
            twseInfo.latestTradePrice != null &&
            twseInfo.previousClose > 0.0 &&
            twseInfo.name.isNotBlank()
        ) {
            val suffix = if (twseInfo.exchange == "otc") "TWO" else "TW"
            return StockQuote(
                inputSymbol = inputSymbol,
                resolvedSymbol = "$inputSymbol.$suffix",
                name = twseInfo.name,
                price = twseInfo.latestTradePrice,
                previousClose = twseInfo.previousClose,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        }

        val candidates = when (preferredSuffix) {
            "TW" -> listOf("$inputSymbol.TW", "$inputSymbol.TWO")
            "TWO" -> listOf("$inputSymbol.TWO", "$inputSymbol.TW")
            else -> if (twseInfo?.exchange == "otc") {
                listOf("$inputSymbol.TWO", "$inputSymbol.TW")
            } else {
                listOf("$inputSymbol.TW", "$inputSymbol.TWO")
            }
        }

        val yahooQuote = candidates.firstNotNullOfOrNull { candidate ->
            fetchFromYahooChart(candidate)
        }

        // 若證交所有即時成交價但缺名稱或昨收，仍以證交所成交價為主、Yahoo 補齊缺漏欄位
        if (twseInfo != null && twseInfo.latestTradePrice != null) {
            val suffix = if (twseInfo.exchange == "otc") "TWO" else "TW"
            val prevClose = twseInfo.previousClose.takeIf { it.isFinite() && it > 0.0 }
                ?: yahooQuote?.previousClose
                ?: 0.0
            return StockQuote(
                inputSymbol = inputSymbol,
                resolvedSymbol = yahooQuote?.resolvedSymbol ?: "$inputSymbol.$suffix",
                name = twseInfo.name.ifBlank { yahooQuote?.name.orEmpty().ifBlank { inputSymbol } },
                price = twseInfo.latestTradePrice,
                previousClose = prevClose,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        }

        if (yahooQuote != null) {
            val chineseName = twseInfo?.name?.takeIf { it.isNotBlank() }
            // 當證交所 z 尚未成交（如盤前）改用 Yahoo 現價時，優先搭配 Yahoo 同交易日昨收，確保漲跌幅一致
            val consistentPrevClose = yahooQuote.previousClose.takeIf { it.isFinite() && it > 0.0 }
                ?: twseInfo?.previousClose?.takeIf { it.isFinite() && it > 0.0 }
                ?: 0.0
            return StockQuote(
                inputSymbol = inputSymbol,
                resolvedSymbol = yahooQuote.resolvedSymbol,
                name = chineseName ?: yahooQuote.name.ifBlank { inputSymbol },
                price = yahooQuote.price,
                previousClose = consistentPrevClose,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        }

        if (twseInfo != null && twseInfo.fallbackPrice.isFinite() && twseInfo.fallbackPrice > 0.0) {
            val suffix = if (twseInfo.exchange == "otc") "TWO" else "TW"
            return StockQuote(
                inputSymbol = inputSymbol,
                resolvedSymbol = "$inputSymbol.$suffix",
                name = twseInfo.name.ifBlank { inputSymbol },
                price = twseInfo.fallbackPrice,
                previousClose = twseInfo.previousClose,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        }

        throw IllegalStateException("查無股票代碼「$inputSymbol」，請確認代碼是否正確或檢查網路連線")
    }

    private fun fetchGlobalStock(
        symbol: String,
        fallbackCurrency: String?,
        fallbackExchangeRateToTwd: Double?
    ): StockQuote {
        val yahooQuote = fetchFromYahooChart(symbol)
            ?: throw IllegalStateException("查無股票代碼「$symbol」，請確認代碼（例：2330、0050、AAPL）")

        val (normalizedPrice, normalizedPrevClose, normalizedCurrency) = normalizeSubUnitQuote(
            price = yahooQuote.price,
            previousClose = yahooQuote.previousClose,
            rawCurrency = yahooQuote.currency
        )

        val validFallback = if (
            fallbackCurrency != null &&
            fallbackCurrency.equals(normalizedCurrency, ignoreCase = true) &&
            fallbackExchangeRateToTwd != null &&
            fallbackExchangeRateToTwd.isFinite() &&
            fallbackExchangeRateToTwd > 0.0
        ) {
            fallbackExchangeRateToTwd
        } else {
            null
        }

        val rateToTwd = resolveCurrencyRateToTwd(
            currency = normalizedCurrency,
            fallbackRate = validFallback
        ) ?: throw IllegalStateException("無法取得 $normalizedCurrency 兌台幣匯率，請稍後再試")

        return StockQuote(
            inputSymbol = symbol,
            resolvedSymbol = yahooQuote.resolvedSymbol,
            name = yahooQuote.name.ifBlank { symbol },
            price = normalizedPrice,
            previousClose = normalizedPrevClose,
            currency = normalizedCurrency,
            exchangeRateToTwd = rateToTwd
        )
    }

    private fun resolveCurrencyRateToTwd(
        currency: String,
        fallbackRate: Double?
    ): Double? {
        if (currency == "TWD") return 1.0
        if (!currencyCodeRegex.matches(currency)) return fallbackRate

        val now = System.currentTimeMillis()
        val cached = cachedRates[currency]
        if (cached != null && now - cached.timestamp < RATE_CACHE_TTL_MS) {
            return cached.rate
        }

        val ticker = if (currency == "USD") "TWD=X" else "${currency}TWD=X"
        val minReasonable = if (currency == "USD") 10.0 else 0.0
        val fetched = fetchFromYahooChart(ticker)?.price?.takeIf { it.isFinite() && it > minReasonable }
        if (fetched != null) {
            cachedRates[currency] = CachedRate(fetched, now)
            return fetched
        }

        // 匯率抓取失敗時優先保留記憶體快取或既有持股舊匯率，絕不以 1.0 覆蓋或偽造匯率
        return cached?.rate ?: fallbackRate
    }

    private data class TwseInfo(
        val exchange: String,
        val name: String,
        val latestTradePrice: Double?,
        val fallbackPrice: Double,
        val previousClose: Double
    )

    private fun fetchFromTwseMis(code: String, preferredSuffix: String?): TwseInfo? {
        return runCatching {
            val encoded = URLEncoder.encode("tse_$code.tw|otc_$code.tw", "UTF-8")
            val url = "https://mis.twse.com.tw/stock/api/getStockInfo.jsp?ex_ch=$encoded&json=1&delay=0"
            val body = httpGet(url) ?: return null
            val root = JSONObject(body)
            val arr = root.optJSONArray("msgArray") ?: return null

            val parsedEntries = mutableListOf<TwseInfo>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("n", "").trim()
                val exchange = obj.optString("ex", "tse").trim().lowercase()
                val latest = obj.optString("z", "").toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                val prevClose = obj.optString("y", "").toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                val bestBid = obj.optString("b", "").substringBefore("_").toDoubleOrNull()
                    ?.takeIf { it.isFinite() && it > 0.0 }
                val fallback = latest ?: bestBid ?: prevClose

                if (name.isNotEmpty() || fallback > 0.0) {
                    parsedEntries.add(
                        TwseInfo(
                            exchange = exchange,
                            name = name,
                            latestTradePrice = latest,
                            fallbackPrice = fallback,
                            previousClose = prevClose
                        )
                    )
                }
            }

            if (parsedEntries.isEmpty()) return null

            val preferredExchange = when (preferredSuffix) {
                "TW" -> "tse"
                "TWO" -> "otc"
                else -> null
            }

            parsedEntries
                .sortedWith(
                    compareByDescending<TwseInfo> { preferredExchange != null && it.exchange == preferredExchange }
                        .thenByDescending { it.latestTradePrice != null }
                        .thenByDescending { it.previousClose > 0.0 }
                        .thenByDescending { it.name.isNotBlank() }
                )
                .first()
        }.getOrNull()
    }

    private data class YahooRawQuote(
        val resolvedSymbol: String,
        val name: String,
        val price: Double,
        val previousClose: Double,
        val currency: String
    )

    private fun fetchFromYahooChart(symbol: String): YahooRawQuote? {
        val hosts = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
        val encodedSymbol = URLEncoder.encode(symbol, "UTF-8")

        for (host in hosts) {
            val parsed = runCatching {
                val url = "https://$host/v8/finance/chart/$encodedSymbol?interval=1d&range=1d"
                val body = httpGet(url) ?: return@runCatching null
                val root = JSONObject(body)
                val chart = root.optJSONObject("chart") ?: return@runCatching null
                val results = chart.optJSONArray("result") ?: return@runCatching null
                if (results.length() == 0) return@runCatching null

                val first = results.optJSONObject(0) ?: return@runCatching null
                val meta = first.optJSONObject("meta") ?: return@runCatching null

                val price = meta.optDouble("regularMarketPrice", Double.NaN)
                val prevClose = meta.optDouble("previousClose", Double.NaN)
                    .takeIf { it.isFinite() && it > 0.0 }
                    ?: meta.optDouble("chartPreviousClose", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                    ?: 0.0

                val effectivePrice = if (price.isFinite() && price > 0.0) price else prevClose
                if (!effectivePrice.isFinite() || effectivePrice <= 0.0) return@runCatching null

                val name = meta.optString("shortName", "")
                    .ifBlank { meta.optString("longName", "") }
                    .ifBlank { symbol }
                val currency = meta.optString("currency", "TWD").ifBlank { "TWD" }

                YahooRawQuote(
                    resolvedSymbol = meta.optString("symbol", symbol),
                    name = name,
                    price = effectivePrice,
                    previousClose = prevClose,
                    currency = currency
                )
            }.getOrNull()

            if (parsed != null) return parsed
        }
        return null
    }

    private fun httpGet(urlString: String): String? {
        val parsedUrl = URL(urlString)
        // 強制僅允許 HTTPS 且目標主機必須位於白名單內，防範 SSRF 與明文傳輸
        if (!parsedUrl.protocol.equals("https", ignoreCase = true)) return null
        if (parsedUrl.host.lowercase() !in ALLOWED_HOSTS) return null

        val connection = (parsedUrl.openConnection() as? HttpsURLConnection ?: return null).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = false // 防止重定向至非白名單或非 HTTPS 目標
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (connection.responseCode in 200..299) {
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8 * 1024)
                    val out = ByteArrayOutputStream()
                    var totalRead = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalRead += read
                        if (totalRead > MAX_RESPONSE_BYTES) return null
                        out.write(buffer, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                }
            } else {
                connection.errorStream?.close()
                null
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val RATE_CACHE_TTL_MS = 10 * 60 * 1000L
        private const val MAX_RESPONSE_BYTES = 512 * 1024 // 512 KB 上限，防 OOM
        private val ALLOWED_HOSTS = setOf(
            "mis.twse.com.tw",
            "query1.finance.yahoo.com",
            "query2.finance.yahoo.com"
        )

        /**
         * Yahoo Finance 會以次級幣別單位回傳部分市場報價（英股便士 GBp、南非分 ZAc、以色列阿高洛 ILA），
         * 必須在轉大寫前先除以 100 換算為主要幣別，避免市值放大 100 倍。
         */
        fun normalizeSubUnitQuote(
            price: Double,
            previousClose: Double,
            rawCurrency: String
        ): Triple<Double, Double, String> {
            val trimmed = rawCurrency.trim()
            return when (trimmed) {
                "GBp", "GBX" -> Triple(price / 100.0, previousClose / 100.0, "GBP")
                "ZAc", "ZAC" -> Triple(price / 100.0, previousClose / 100.0, "ZAR")
                "ILA" -> Triple(price / 100.0, previousClose / 100.0, "ILS")
                else -> Triple(price, previousClose, trimmed.uppercase().ifBlank { "TWD" })
            }
        }
    }
}
