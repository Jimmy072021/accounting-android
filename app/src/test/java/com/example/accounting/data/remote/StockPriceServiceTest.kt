package com.example.accounting.data.remote

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A-01 + T-01：驗證 StockPriceService 之 TWSE MIS 解析、Yahoo Finance 備援解析、
 * HTTP 429 限流錯誤區分、英股/南非次級幣別單位換算與輸入格式驗證。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StockPriceServiceTest {

    @Test
    fun fetchQuote_prefersTwseOfficialPriceForTaiwanStock() = runBlocking {
        val twseJson = """
            {
              "msgArray": [
                {"ex": "tse", "n": "台積電", "z": "1045.00", "y": "1030.00", "b": "1040.00_1035.00"}
              ]
            }
        """.trimIndent()
        val service = StockPriceService { url ->
            if (url.contains("mis.twse.com.tw")) {
                HttpFetchResult(200, twseJson)
            } else {
                HttpFetchResult(500, null)
            }
        }

        val quote = service.fetchQuote("2330").getOrThrow()
        assertEquals("2330", quote.inputSymbol)
        assertEquals("2330.TW", quote.resolvedSymbol)
        assertEquals("台積電", quote.name)
        assertEquals(1045.0, quote.price, 0.0001)
        assertEquals(1030.0, quote.previousClose, 0.0001)
        assertEquals("TWD", quote.currency)
        assertEquals(1.0, quote.exchangeRateToTwd, 0.0001)
    }

    @Test
    fun fetchQuote_reportsClearRateLimitErrorOnHttp429() = runBlocking {
        val service = StockPriceService { url ->
            if (url.contains("mis.twse.com.tw")) {
                HttpFetchResult(200, """{"msgArray":[]}""")
            } else {
                HttpFetchResult(429, null)
            }
        }

        val result = service.fetchQuote("AAPL")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("429"))
    }

    @Test
    fun fetchQuote_convertsGlobalSubUnitCurrencyAndAppliesFxRate() = runBlocking {
        val service = StockPriceService { url ->
            when {
                url.contains("/v8/finance/chart/AZN.L") -> HttpFetchResult(
                    200,
                    """
                    {
                      "chart": {
                        "result": [{
                          "meta": {
                            "symbol": "AZN.L",
                            "shortName": "AstraZeneca",
                            "regularMarketPrice": 11500.0,
                            "previousClose": 11400.0,
                            "currency": "GBp"
                          }
                        }]
                      }
                    }
                    """.trimIndent()
                )
                url.contains("/v8/finance/chart/GBPTWD") -> HttpFetchResult(
                    200,
                    """
                    {
                      "chart": {
                        "result": [{
                          "meta": {
                            "symbol": "GBPTWD=X",
                            "regularMarketPrice": 41.2,
                            "previousClose": 41.0,
                            "currency": "TWD"
                          }
                        }]
                      }
                    }
                    """.trimIndent()
                )
                else -> HttpFetchResult(404, null)
            }
        }

        val quote = service.fetchQuote("AZN.L").getOrThrow()
        assertEquals("GBP", quote.currency)
        assertEquals(115.0, quote.price, 0.0001)
        assertEquals(114.0, quote.previousClose, 0.0001)
        assertEquals(41.2, quote.exchangeRateToTwd, 0.0001)
    }

    @Test
    fun fetchQuote_rejectsBlankAndInvalidTickerSymbols() = runBlocking {
        val service = StockPriceService { HttpFetchResult(404, null) }
        assertTrue(service.fetchQuote("   ").isFailure)
        assertTrue(service.fetchQuote("2330;DROP TABLE").isFailure)
        val parsed = StockPriceService.parseYahooChartResponse(
            """{"chart":{"result":[{"meta":{"symbol":"0050.TW","shortName":"元大台灣50","regularMarketPrice":195.5,"previousClose":194.0,"currency":"TWD"}}]}}""",
            "0050.TW"
        )
        assertNotNull(parsed)
        assertEquals(195.5, parsed!!.price, 0.0001)
    }

    @Test
    fun parseYahooChartResponse_derivesPrevCloseFromChangePercentWhenChartPrevCloseMatchesPrice() {
        val body = """
            {
              "chart": {
                "result": [{
                  "meta": {
                    "symbol": "NVDA",
                    "shortName": "NVIDIA",
                    "regularMarketPrice": 102.0,
                    "chartPreviousClose": 102.0,
                    "regularMarketChangePercent": 2.0,
                    "currency": "USD"
                  }
                }]
              }
            }
        """.trimIndent()

        val parsed = StockPriceService.parseYahooChartResponse(body, "NVDA")
        assertNotNull(parsed)
        assertEquals(102.0, parsed!!.price, 0.0001)
        assertEquals(100.0, parsed.previousClose, 0.0001)
    }

    @Test
    fun fetchQuote_fallsBackTo5dPriorTradingDayCloseWhenYahoo1dReturnsFlatPrevClose() = runBlocking {
        val service = StockPriceService { url ->
            when {
                url.contains("/v8/finance/chart/TSLA") && url.contains("range=1d") -> HttpFetchResult(
                    200,
                    """
                    {
                      "chart": {
                        "result": [{
                          "meta": {
                            "symbol": "TSLA",
                            "shortName": "Tesla",
                            "regularMarketPrice": 360.0,
                            "chartPreviousClose": 360.0,
                            "currency": "USD"
                          }
                        }]
                      }
                    }
                    """.trimIndent()
                )
                url.contains("/v8/finance/chart/TSLA") && url.contains("range=5d") -> HttpFetchResult(
                    200,
                    """
                    {
                      "chart": {
                        "result": [{
                          "meta": {"gmtoffset": -18000},
                          "timestamp": [1764800000, 1764886400, 1764972800],
                          "indicators": {
                            "quote": [{"close": [350.0, 355.0, 360.0]}]
                          }
                        }]
                      }
                    }
                    """.trimIndent()
                )
                url.contains("/v8/finance/chart/TWD%3DX") || url.contains("/v8/finance/chart/TWD=X") -> HttpFetchResult(
                    200,
                    """{"chart":{"result":[{"meta":{"symbol":"TWD=X","regularMarketPrice":32.5,"previousClose":32.4,"currency":"TWD"}}]}}"""
                )
                else -> HttpFetchResult(404, null)
            }
        }

        val quote = service.fetchQuote("TSLA").getOrThrow()
        assertEquals(360.0, quote.price, 0.0001)
        assertEquals(355.0, quote.previousClose, 0.0001)
    }

    @Test
    fun fetchTaiwanStock_usesTwseOfficialPrevCloseWhenYahooChartPrevCloseEqualsPrice() = runBlocking {
        val service = StockPriceService { url ->
            when {
                url.contains("mis.twse.com.tw") -> HttpFetchResult(
                    200,
                    """{"msgArray":[{"ex":"tse","n":"主動統一台股增長","z":"-","y":"21.42","b":"21.20_"}]}"""
                )
                url.contains("/v8/finance/chart/00981A.TW") && url.contains("range=1d") -> HttpFetchResult(
                    200,
                    """{"chart":{"result":[{"meta":{"symbol":"00981A.TW","shortName":"00981A","regularMarketPrice":21.26,"chartPreviousClose":21.26,"currency":"TWD"}}]}}"""
                )
                else -> HttpFetchResult(404, null)
            }
        }

        val quote = service.fetchQuote("00981A").getOrThrow()
        assertEquals(21.26, quote.price, 0.0001)
        assertEquals(21.42, quote.previousClose, 0.0001)
    }

    @Test
    fun fetchTaiwanStock_doesNotOverwriteWithPrevCloseOnlyFallbackWhenYahooRateLimited() = runBlocking {
        val service = StockPriceService { url ->
            if (url.contains("mis.twse.com.tw")) {
                HttpFetchResult(
                    200,
                    """{"msgArray":[{"ex":"tse","n":"元大台灣50","z":"-","y":"91.30","b":"-","a":"-"}]}"""
                )
            } else {
                HttpFetchResult(429, null)
            }
        }

        val result = service.fetchQuote("0050")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("429"))
    }
}
