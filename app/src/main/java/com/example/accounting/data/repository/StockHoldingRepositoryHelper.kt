package com.example.accounting.data.repository

import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.remote.StockPriceService
import com.example.accounting.data.remote.StockQuote
import com.example.accounting.domain.calculator.StockDividendCalculator
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 股票持股庫存、即時報價同步與 OCR 批次匯入之資料存取協作模組。
 */
internal class StockHoldingRepositoryHelper(
    database: AccountingDatabase,
    private val stockPriceService: StockPriceService,
    private val onLedgerDataChanged: () -> Unit,
    private val stockValuationConfigProvider: () -> StockValuationConfig = { StockValuationConfig.DEFAULT }
) {
    private val stockHoldingDao = database.stockHoldingDao()
    private val stockDividendDao = database.stockDividendDao()
    private val stockRefreshMutex = Mutex()

    fun observeStockHoldings(): Flow<List<StockHoldingEntity>> =
        stockHoldingDao.observeAll()

    suspend fun getStockPortfolioSummaryOnce(): StockPortfolioSummary {
        val holdings = stockHoldingDao.getAllOnce()
        val receivedDividendsByHolding = StockDividendCalculator.sumReceivedNetDividendsByHolding(
            stockDividendDao.getAllOnce()
        )
        return StockValuationCalculator.summarize(
            holdings = holdings,
            config = stockValuationConfigProvider(),
            receivedDividendsByHoldingId = receivedDividendsByHolding
        )
    }

    suspend fun lookupStockQuote(symbolInput: String): Result<StockQuote> =
        stockPriceService.fetchQuote(symbolInput)

    suspend fun saveStockHolding(
        id: Long = 0L,
        symbolInput: String,
        customName: String,
        shares: Double,
        averageCost: Double,
        marketValueAdjustmentTwd: Long = 0L,
        pnlAdjustmentTwd: Long = 0L,
        lotSharesSpec: String = "",
        custodianBank: String? = null,
        dividendFrequency: String? = null,
        assetClassOverride: String? = null,
        preserveExistingMetadataWhenNull: Boolean = false,
        prefetchedQuote: StockQuote? = null
    ): Result<StockHoldingEntity> = runCatchingCancellable {
        val normalizedSymbol = symbolInput.trim().uppercase()
        require(normalizedSymbol.isNotEmpty()) { "請輸入股票代碼" }
        require(shares.isFinite() && shares > 0.0) { "持股股數必須大於 0" }
        require(averageCost.isFinite() && averageCost >= 0.0) { "平均成本不可為負數" }

        val existing = if (id != 0L) stockHoldingDao.getById(id) else null
        val isSameSymbol = existing != null && (
            existing.symbol.equals(normalizedSymbol, ignoreCase = true) ||
                existing.resolvedSymbol.equals(normalizedSymbol, ignoreCase = true) ||
                existing.symbol.equals(normalizedSymbol.substringBefore("."), ignoreCase = true)
            )
        val fallbackExisting = existing?.takeIf { isSameSymbol }

        val quote = prefetchedQuote ?: stockPriceService.fetchQuote(normalizedSymbol).getOrNull()
        val displaySymbol = quote?.inputSymbol ?: fallbackExisting?.symbol ?: normalizedSymbol.substringBefore(".")
        val resolvedSymbol = quote?.resolvedSymbol ?: fallbackExisting?.resolvedSymbol ?: normalizedSymbol
        val resolvedName = customName.trim().ifBlank { quote?.name ?: fallbackExisting?.name ?: displaySymbol }
        val normalizedLotsSpec = StockValuationCalculator.formatLotSharesSpec(
            StockValuationCalculator.parseLotSharesSpec(lotSharesSpec)
        )
        val resolvedCustodian = custodianBank?.trim()?.take(40)?.ifEmpty { null }
            ?: if (preserveExistingMetadataWhenNull) existing?.custodianBank else null
        val resolvedFrequency = dividendFrequency?.trim()?.uppercase()?.take(20)?.ifEmpty { null }
            ?: if (preserveExistingMetadataWhenNull) existing?.dividendFrequency else null
        val resolvedAssetOverride = assetClassOverride?.trim()?.uppercase()?.take(20)?.ifEmpty { null }
            ?: if (preserveExistingMetadataWhenNull) existing?.assetClassOverride else null

        val entity = StockHoldingEntity(
            id = id,
            symbol = displaySymbol,
            resolvedSymbol = resolvedSymbol,
            name = resolvedName,
            shares = shares,
            averageCost = averageCost,
            lastPrice = quote?.price ?: fallbackExisting?.lastPrice ?: 0.0,
            previousClose = quote?.previousClose ?: fallbackExisting?.previousClose ?: 0.0,
            currency = quote?.currency ?: fallbackExisting?.currency ?: "TWD",
            exchangeRateToTwd = quote?.exchangeRateToTwd ?: fallbackExisting?.exchangeRateToTwd ?: 1.0,
            marketValueAdjustmentTwd = marketValueAdjustmentTwd,
            pnlAdjustmentTwd = pnlAdjustmentTwd,
            lotSharesSpec = normalizedLotsSpec,
            custodianBank = resolvedCustodian,
            dividendFrequency = resolvedFrequency,
            assetClassOverride = resolvedAssetOverride,
            lastUpdatedAt = quote?.fetchedAt ?: fallbackExisting?.lastUpdatedAt ?: 0L,
            createdAt = existing?.createdAt ?: System.currentTimeMillis()
        )
        val saved = if (id == 0L) {
            val newId = stockHoldingDao.insert(entity)
            entity.copy(id = newId)
        } else {
            stockHoldingDao.update(entity)
            entity
        }
        onLedgerDataChanged()
        saved
    }

    suspend fun importRecognizedStocks(
        items: List<AccountingRepository.StockOcrImportRequest>,
        applyBrokerageCalibration: Boolean
    ): Result<Pair<Int, Int>> = runCatchingCancellable {
        require(items.isNotEmpty()) { "請至少勾選一檔辨識到的持股" }
        val existingList = stockHoldingDao.getAllOnce()
        var updatedCount = 0
        var createdCount = 0

        items.forEach { item ->
            val normalizedCode = item.symbol.trim().uppercase().substringBefore(".")
            if (normalizedCode.isEmpty() || !item.shares.isFinite() || item.shares <= 0.0) {
                return@forEach
            }

            val existing = existingList.firstOrNull { holding ->
                holding.symbol.equals(normalizedCode, ignoreCase = true) ||
                    holding.resolvedSymbol.substringBefore(".").equals(normalizedCode, ignoreCase = true)
            }

            val quote = stockPriceService.fetchQuote(normalizedCode).getOrNull()
            val resolvedAvgCost = when {
                item.totalCostTwd != null && item.totalCostTwd > 0L ->
                    StockValuationCalculator.calculateAverageCostFromTotalCost(
                        totalCost = item.totalCostTwd.toDouble(),
                        shares = item.shares
                    )
                item.averageCost != null && item.averageCost > 0.0 -> item.averageCost
                else -> existing?.averageCostDouble ?: 0.0
            }

            val preservedLotSpec = existing?.lotSharesSpec.orEmpty().takeIf { spec ->
                val lots = StockValuationCalculator.parseLotSharesSpec(spec)
                lots.size >= 2 && kotlin.math.abs(lots.sum() - item.shares) <= 0.001
            }.orEmpty()

            val effectivePrice = quote?.price
                ?: item.price?.takeIf { it.isFinite() && it > 0.0 }
                ?: existing?.lastPrice
                ?: 0.0
            val calibrationPrice = item.price?.takeIf { it.isFinite() && it > 0.0 } ?: effectivePrice
            val effectiveCurrency = quote?.currency ?: existing?.currency ?: "TWD"
            val effectiveRate = quote?.exchangeRateToTwd ?: existing?.exchangeRateToTwd ?: 1.0
            val displaySymbol = quote?.inputSymbol ?: existing?.symbol ?: normalizedCode
            val resolvedSymbol = quote?.resolvedSymbol ?: existing?.resolvedSymbol ?: normalizedCode
            val resolvedName = item.name.trim().ifBlank {
                quote?.name ?: existing?.name ?: displaySymbol
            }

            var mvAdj = existing?.marketValueAdjustmentTwd ?: 0L
            var pnlAdj = existing?.pnlAdjustmentTwd ?: 0L

            if (applyBrokerageCalibration && calibrationPrice > 0.0) {
                val baseForCalibration = StockHoldingEntity(
                    symbol = displaySymbol,
                    resolvedSymbol = resolvedSymbol,
                    name = resolvedName,
                    shares = item.shares,
                    averageCost = resolvedAvgCost,
                    lastPrice = calibrationPrice,
                    previousClose = quote?.previousClose ?: existing?.previousClose ?: 0.0,
                    currency = effectiveCurrency,
                    exchangeRateToTwd = effectiveRate,
                    marketValueAdjustmentTwd = 0L,
                    pnlAdjustmentTwd = 0L,
                    lotSharesSpec = preservedLotSpec
                )
                val valuationConfig = stockValuationConfigProvider()
                val rawEval = StockValuationCalculator.evaluate(baseForCalibration, valuationConfig)
                if (item.marketValueTwd != null && item.marketValueTwd > 0L && rawEval.marketValueTwd > 0L) {
                    mvAdj = StockValuationCalculator.calculateMarketValueAdjustment(
                        targetBrokerageMarketValueTwd = item.marketValueTwd,
                        rawMarketValueTwd = rawEval.marketValueTwd
                    )
                }
                val mvOnlyEval = StockValuationCalculator.evaluate(
                    baseForCalibration.copy(marketValueAdjustmentTwd = mvAdj),
                    valuationConfig
                )
                if (item.unrealizedPnlTwd != null && mvOnlyEval.hasCostBasis) {
                    pnlAdj = StockValuationCalculator.calculatePnlAdjustment(
                        targetBrokeragePnlTwd = item.unrealizedPnlTwd,
                        rawUnrealizedPnlTwd = mvOnlyEval.unrealizedPnlTwd
                    )
                }
            }

            val entity = StockHoldingEntity(
                id = existing?.id ?: 0L,
                symbol = displaySymbol,
                resolvedSymbol = resolvedSymbol,
                name = resolvedName,
                shares = item.shares,
                averageCost = resolvedAvgCost,
                lastPrice = effectivePrice,
                previousClose = quote?.previousClose ?: existing?.previousClose ?: 0.0,
                currency = effectiveCurrency,
                exchangeRateToTwd = effectiveRate,
                marketValueAdjustmentTwd = mvAdj,
                pnlAdjustmentTwd = pnlAdj,
                lotSharesSpec = preservedLotSpec,
                custodianBank = existing?.custodianBank,
                dividendFrequency = existing?.dividendFrequency,
                assetClassOverride = existing?.assetClassOverride,
                lastUpdatedAt = quote?.fetchedAt ?: System.currentTimeMillis(),
                createdAt = existing?.createdAt ?: System.currentTimeMillis()
            )

            if (existing == null) {
                stockHoldingDao.insert(entity)
                createdCount += 1
            } else {
                stockHoldingDao.update(entity)
                updatedCount += 1
            }
        }

        if (updatedCount > 0 || createdCount > 0) {
            onLedgerDataChanged()
        }
        updatedCount to createdCount
    }

    suspend fun deleteStockHolding(holding: StockHoldingEntity): Result<Unit> = runCatchingCancellable {
        stockHoldingDao.delete(holding)
        onLedgerDataChanged()
    }

    private suspend fun refreshSingleStockPriceInternal(holding: StockHoldingEntity): Result<StockHoldingEntity> =
        runCatchingCancellable {
            val querySymbol = holding.resolvedSymbol.ifBlank { holding.symbol }
            val quote = stockPriceService.fetchQuote(
                rawInput = querySymbol,
                fallbackCurrency = holding.currency,
                fallbackExchangeRateToTwd = holding.exchangeRateToTwd
            ).getOrThrow()
            stockHoldingDao.updateMarketQuote(
                id = holding.id,
                symbol = quote.inputSymbol,
                resolvedSymbol = quote.resolvedSymbol,
                quoteName = quote.name,
                lastPrice = quote.price,
                previousClose = quote.previousClose,
                currency = quote.currency,
                exchangeRateToTwd = quote.exchangeRateToTwd,
                lastUpdatedAt = quote.fetchedAt
            )
            stockHoldingDao.getById(holding.id) ?: holding.copy(
                symbol = quote.inputSymbol,
                resolvedSymbol = quote.resolvedSymbol,
                name = if (holding.name.isBlank() || holding.name == holding.symbol) quote.name else holding.name,
                lastPrice = quote.price,
                previousClose = quote.previousClose,
                currency = quote.currency,
                exchangeRateToTwd = quote.exchangeRateToTwd,
                lastUpdatedAt = quote.fetchedAt
            )
        }

    suspend fun refreshSingleStockPrice(holding: StockHoldingEntity): Result<StockHoldingEntity> =
        refreshSingleStockPriceInternal(holding).also { result ->
            if (result.isSuccess) {
                onLedgerDataChanged()
            }
        }

    suspend fun refreshAllStockPrices(): Result<Pair<Int, Int>> = runCatchingCancellable {
        stockRefreshMutex.withLock {
            val holdings = stockHoldingDao.getAllOnce()
            if (holdings.isEmpty()) return@withLock (0 to 0)
            var successCount = 0
            var failCount = 0
            holdings.forEach { holding ->
                val res = refreshSingleStockPriceInternal(holding)
                if (res.isSuccess) successCount += 1 else failCount += 1
            }
            if (successCount > 0) {
                onLedgerDataChanged()
            }
            successCount to failCount
        }
    }

    suspend fun refreshAllStockPricesIfStale(
        staleThresholdMs: Long = 5 * 60 * 1000L
    ): Result<Pair<Int, Int>> = runCatchingCancellable {
        stockRefreshMutex.withLock {
            val holdings = stockHoldingDao.getAllOnce()
            if (holdings.isEmpty()) return@withLock (0 to 0)
            val now = System.currentTimeMillis()
            val staleHoldings = holdings.filter {
                it.lastUpdatedAt <= 0L || (now - it.lastUpdatedAt) >= staleThresholdMs
            }
            if (staleHoldings.isEmpty()) return@withLock (0 to 0)

            var successCount = 0
            var failCount = 0
            staleHoldings.forEach { holding ->
                val res = refreshSingleStockPriceInternal(holding)
                if (res.isSuccess) successCount += 1 else failCount += 1
            }
            if (successCount > 0) {
                onLedgerDataChanged()
            }
            successCount to failCount
        }
    }
}
