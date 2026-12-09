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

internal data class HttpFetchResult(
    val statusCode: Int,
    val body: String? = null
)

class StockPriceService internal constructor(
    private val httpFetcher: (String) -> HttpFetchResult
) {

    constructor() : this(::defaultHttpGet)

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
        val twseOutcome = fetchFromTwseMis(inputSymbol, preferredSuffix)
        val twseInfo = twseOutcome.info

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

        var yahooRateLimited = false
        var yahooServerError = false
        var yahooQuote: YahooRawQuote? = null
        for (candidate in candidates) {
            val outcome = fetchFromYahooChart(candidate)
            if (outcome.rateLimited) yahooRateLimited = true
            if (outcome.serverError) yahooServerError = true
            if (outcome.quote != null) {
                yahooQuote = outcome.quote
                break
            }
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
            // 優先採用 Yahoo 與現價有差異之有效昨收；若 Yahoo 1d 換日延遲導致昨收誤等於現價，
            // 改採證交所／櫃買中心官方參考昨收價（y），避免當日漲跌誤顯示灰色 0.00 (0.00%)
            val yahooPrev = yahooQuote.previousClose.takeIf { it.isFinite() && it > 0.0 }
            val twsePrev = twseInfo?.previousClose?.takeIf { it.isFinite() && it > 0.0 }
            val consistentPrevClose = when {
                yahooPrev != null && kotlin.math.abs(yahooQuote.price - yahooPrev) > PRICE_EPSILON -> yahooPrev
                twsePrev != null && kotlin.math.abs(yahooQuote.price - twsePrev) > PRICE_EPSILON -> twsePrev
                else -> yahooPrev ?: twsePrev ?: 0.0
            }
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

        // 若 Yahoo 暫時限流或伺服器錯誤，且證交所當下既無成交價也無委買委賣價（僅剩昨收價），
        // 不得靜默以 price == previousClose 覆蓋既有持股造成灰色 0.00 (0.00%)，應回報錯誤保留原報價
        if (twseInfo != null &&
            twseInfo.fallbackPrice.isFinite() &&
            twseInfo.fallbackPrice > 0.0 &&
            (twseInfo.hasLiveQuote || (!yahooRateLimited && !yahooServerError))
        ) {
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

        if (yahooRateLimited || twseOutcome.rateLimited) {
            throw IllegalStateException("報價來源暫時限流（HTTP 429），請稍候數分鐘後再試")
        }
        if (yahooServerError || twseOutcome.serverError) {
            throw IllegalStateException("報價伺服器暫時無回應，請稍後再試或檢查網路連線")
        }
        throw IllegalStateException("查無股票代碼「$inputSymbol」，請確認代碼是否正確或檢查網路連線")
    }

    private fun fetchGlobalStock(
        symbol: String,
        fallbackCurrency: String?,
        fallbackExchangeRateToTwd: Double?
    ): StockQuote {
        val outcome = fetchFromYahooChart(symbol)
        val yahooQuote = outcome.quote ?: when {
            outcome.rateLimited -> throw IllegalStateException("Yahoo Finance 報價暫時限流（HTTP 429），請稍後再試")
            outcome.serverError -> throw IllegalStateException("無法連線至報價伺服器，請檢查網路連線後再試")
            else -> throw IllegalStateException("查無股票代碼「$symbol」，請確認代碼（例：2330、0050、AAPL）")
        }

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
        val fetched = fetchFromYahooChart(ticker).quote?.price?.takeIf { it.isFinite() && it > minReasonable }
        if (fetched != null) {
            cachedRates[currency] = CachedRate(fetched, now)
            return fetched
        }

        // 匯率抓取失敗時優先保留記憶體快取或既有持股舊匯率，絕不以 1.0 覆蓋或偽造匯率
        return cached?.rate ?: fallbackRate
    }

    internal data class TwseInfo(
        val exchange: String,
        val name: String,
        val latestTradePrice: Double?,
        val fallbackPrice: Double,
        val previousClose: Double,
        val hasLiveQuote: Boolean = latestTradePrice != null
    )

    private data class TwseFetchOutcome(
        val info: TwseInfo? = null,
        val rateLimited: Boolean = false,
        val serverError: Boolean = false
    )

    private fun fetchFromTwseMis(code: String, preferredSuffix: String?): TwseFetchOutcome {
        return runCatching {
            val encoded = URLEncoder.encode("tse_$code.tw|otc_$code.tw", "UTF-8")
            val url = "https://mis.twse.com.tw/stock/api/getStockInfo.jsp?ex_ch=$encoded&json=1&delay=0"
            val result = httpFetcher(url)
            if (result.statusCode == 429) return TwseFetchOutcome(rateLimited = true)
            if (result.statusCode !in 200..299 || result.body.isNullOrBlank()) {
                return TwseFetchOutcome(serverError = result.statusCode == 0 || result.statusCode >= 500)
            }
            TwseFetchOutcome(info = parseTwseMisResponse(result.body, preferredSuffix))
        }.getOrDefault(TwseFetchOutcome(serverError = true))
    }

    internal data class YahooRawQuote(
        val resolvedSymbol: String,
        val name: String,
        val price: Double,
        val previousClose: Double,
        val currency: String
    )

    private data class YahooFetchOutcome(
        val quote: YahooRawQuote? = null,
        val rateLimited: Boolean = false,
        val serverError: Boolean = false
    )

    private fun fetchFromYahooChart(symbol: String): YahooFetchOutcome {
        val hosts = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
        val encodedSymbol = URLEncoder.encode(symbol, "UTF-8")
        var sawRateLimit = false
        var sawServerError = false

        for (host in hosts) {
            val result = runCatching {
                val url = "https://$host/v8/finance/chart/$encodedSymbol?interval=1d&range=1d"
                httpFetcher(url)
            }.getOrElse {
                sawServerError = true
                continue
            }

            if (result.statusCode == 429) {
                sawRateLimit = true
                continue
            }
            if (result.statusCode !in 200..299 || result.body.isNullOrBlank()) {
                if (result.statusCode == 0 || result.statusCode >= 500) {
                    sawServerError = true
                }
                continue
            }

            val parsed = parseYahooChartResponse(result.body, symbol)
            if (parsed != null) {
                // 部分個股／ETF 於 range=1d 時 meta.chartPreviousClose 可能缺失或誤等於現價，
                // 補抓一次 range=5d 歷史日線取前一個交易日收盤價還原正確漲跌幅
                val enriched = if (
                    parsed.previousClose <= 0.0 ||
                    kotlin.math.abs(parsed.price - parsed.previousClose) <= PRICE_EPSILON
                ) {
                    val fiveDayPrev = runCatching {
                        val url5d = "https://$host/v8/finance/chart/$encodedSymbol?interval=1d&range=5d"
                        val res5d = httpFetcher(url5d)
                        if (res5d.statusCode in 200..299 && !res5d.body.isNullOrBlank()) {
                            extractPreviousTradingDayCloseFromChart(res5d.body, parsed.price)
                        } else {
                            null
                        }
                    }.getOrNull()
                    if (fiveDayPrev != null && fiveDayPrev > 0.0) {
                        parsed.copy(previousClose = fiveDayPrev)
                    } else {
                        parsed
                    }
                } else {
                    parsed
                }
                return YahooFetchOutcome(quote = enriched)
            }
        }
        return YahooFetchOutcome(
            quote = null,
            rateLimited = sawRateLimit,
            serverError = sawServerError
        )
    }

    companion object {
        private const val RATE_CACHE_TTL_MS = 10 * 60 * 1000L
        private const val MAX_RESPONSE_BYTES = 512 * 1024 // 512 KB 上限，防 OOM
        private const val PRICE_EPSILON = 1e-6
        private val ALLOWED_HOSTS = setOf(
            "mis.twse.com.tw",
            "query1.finance.yahoo.com",
            "query2.finance.yahoo.com"
        )

        internal fun parseTwseMisResponse(body: String, preferredSuffix: String?): TwseInfo? {
            return runCatching {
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
                    val bestAsk = obj.optString("a", "").substringBefore("_").toDoubleOrNull()
                        ?.takeIf { it.isFinite() && it > 0.0 }
                    val fallback = latest ?: bestBid ?: bestAsk ?: prevClose
                    val hasLiveQuote = latest != null || bestBid != null || bestAsk != null
                    if (name.isNotEmpty() || fallback > 0.0) {
                        parsedEntries.add(
                            TwseInfo(
                                exchange = exchange,
                                name = name,
                                latestTradePrice = latest,
                                fallbackPrice = fallback,
                                previousClose = prevClose,
                                hasLiveQuote = hasLiveQuote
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
                            .thenByDescending { it.hasLiveQuote }
                            .thenByDescending { it.previousClose > 0.0 }
                            .thenByDescending { it.name.isNotBlank() }
                    )
                    .first()
            }.getOrNull()
        }

        internal fun parseYahooChartResponse(body: String, fallbackSymbol: String): YahooRawQuote? {
            return runCatching {
                val root = JSONObject(body)
                val chart = root.optJSONObject("chart") ?: return null
                val results = chart.optJSONArray("result") ?: return null
                if (results.length() == 0) return null

                val first = results.optJSONObject(0) ?: return null
                val meta = first.optJSONObject("meta") ?: return null

                val price = meta.optDouble("regularMarketPrice", Double.NaN)
                val rawPrevClose = meta.optDouble("previousClose", Double.NaN)
                    .takeIf { it.isFinite() && it > 0.0 }
                    ?: meta.optDouble("regularMarketPreviousClose", Double.NaN)
                        .takeIf { it.isFinite() && it > 0.0 }
                    ?: meta.optDouble("chartPreviousClose", Double.NaN)
                        .takeIf { it.isFinite() && it > 0.0 }
                    ?: 0.0

                val effectivePrice = if (price.isFinite() && price > 0.0) price else rawPrevClose
                if (!effectivePrice.isFinite() || effectivePrice <= 0.0) return null

                // 若 previousClose / chartPreviousClose 缺失或因 Yahoo 1d 換日延遲而誤等於現價，
                // 依序由 regularMarketChangePercent、fulldayChange 與日線收盤序列反推正確昨收價
                val regChangePct = meta.optDouble("regularMarketChangePercent", Double.NaN)
                    .takeIf { it.isFinite() && kotlin.math.abs(it) > PRICE_EPSILON && it > -100.0 }
                val fullDayChange = meta.optDouble("fulldayChange", Double.NaN)
                    .takeIf { it.isFinite() && kotlin.math.abs(it) > PRICE_EPSILON }

                val prevClose = when {
                    rawPrevClose > 0.0 && kotlin.math.abs(effectivePrice - rawPrevClose) > PRICE_EPSILON -> rawPrevClose
                    regChangePct != null -> effectivePrice / (1.0 + regChangePct / 100.0)
                    fullDayChange != null && (effectivePrice - fullDayChange) > 0.0 -> effectivePrice - fullDayChange
                    else -> extractPreviousTradingDayCloseFromResult(first, effectivePrice) ?: rawPrevClose
                }

                val name = meta.optString("shortName", "")
                    .ifBlank { meta.optString("longName", "") }
                    .ifBlank { fallbackSymbol }
                val currency = meta.optString("currency", "TWD").ifBlank { "TWD" }

                YahooRawQuote(
                    resolvedSymbol = meta.optString("symbol", fallbackSymbol),
                    name = name,
                    price = effectivePrice,
                    previousClose = prevClose,
                    currency = currency
                )
            }.getOrNull()
        }

        internal fun extractPreviousTradingDayCloseFromChart(body: String, currentPrice: Double): Double? {
            return runCatching {
                val root = JSONObject(body)
                val chart = root.optJSONObject("chart") ?: return null
                val results = chart.optJSONArray("result") ?: return null
                if (results.length() == 0) return null
                val first = results.optJSONObject(0) ?: return null
                extractPreviousTradingDayCloseFromResult(first, currentPrice)
            }.getOrNull()
        }

        private fun extractPreviousTradingDayCloseFromResult(resultObj: JSONObject, currentPrice: Double): Double? {
            val meta = resultObj.optJSONObject("meta")
            val gmtoffsetSec = meta?.optLong("gmtoffset", 0L) ?: 0L
            val timestamps = resultObj.optJSONArray("timestamp")
            val closes = resultObj.optJSONObject("indicators")
                ?.optJSONArray("quote")
                ?.optJSONObject(0)
                ?.optJSONArray("close")
                ?: return null

            val validBars = mutableListOf<Pair<Long?, Double>>()
            for (i in 0 until closes.length()) {
                val closeVal = closes.optDouble(i, Double.NaN)
                if (closeVal.isFinite() && closeVal > 0.0) {
                    val ts = if (timestamps != null && i < timestamps.length()) {
                        timestamps.optLong(i, -1L).takeIf { it > 0L }
                    } else {
                        null
                    }
                    validBars.add(ts to closeVal)
                }
            }
            if (validBars.size < 2) return null

            val lastBar = validBars.last()
            val lastDay = lastBar.first?.let { (it + gmtoffsetSec) / 86_400L }
            // 優先取嚴格早於最新交易日之前一日收盤價
            if (lastDay != null) {
                for (i in validBars.lastIndex - 1 downTo 0) {
                    val barDay = validBars[i].first?.let { (it + gmtoffsetSec) / 86_400L }
                    if (barDay != null && barDay < lastDay) {
                        return validBars[i].second
                    }
                }
            }
            val secondLast = validBars[validBars.lastIndex - 1].second
            return secondLast.takeIf { kotlin.math.abs(currentPrice - it) > PRICE_EPSILON }
        }

        private fun defaultHttpGet(urlString: String): HttpFetchResult {
            val parsedUrl = URL(urlString)
            // 強制僅允許 HTTPS 且目標主機必須位於白名單內，防範 SSRF 與明文傳輸
            if (!parsedUrl.protocol.equals("https", ignoreCase = true)) return HttpFetchResult(0, null)
            val host = parsedUrl.host.lowercase()
            if (host !in ALLOWED_HOSTS) return HttpFetchResult(0, null)

            val connection = (parsedUrl.openConnection() as? HttpsURLConnection ?: return HttpFetchResult(0, null)).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = false // 防止重定向至非白名單或非 HTTPS 目標
                val userAgent = if (host == "mis.twse.com.tw") {
                    "AccountingAndroidApp/1.1"
                } else {
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
                }
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
            }
            return try {
                val code = connection.responseCode
                if (code in 200..299) {
                    val body = connection.inputStream.use { input ->
                        val buffer = ByteArray(8 * 1024)
                        val out = ByteArrayOutputStream()
                        var totalRead = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalRead += read
                            if (totalRead > MAX_RESPONSE_BYTES) return HttpFetchResult(code, null)
                            out.write(buffer, 0, read)
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                    HttpFetchResult(code, body)
                } else {
                    connection.errorStream?.close()
                    HttpFetchResult(code, null)
                }
            } finally {
                connection.disconnect()
            }
        }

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
