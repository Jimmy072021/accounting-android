package com.example.accounting.data.backup

import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.data.local.entity.TransactionSplitEntity
import com.example.accounting.domain.calculator.AssetAllocationTarget
import com.example.accounting.domain.calculator.StockDividendCalculator
import java.math.BigDecimal

/**
 * 完整帳本備份快照，涵蓋所有資料庫表格與資產配置目標：
 * 銀行/現金帳戶、大分類、小分類、信用卡/簽帳卡、股票持股、除權息配息紀錄、固定開支、交易明細、交易拆分明細、手動回饋紀錄與資產配置目標。
 */
data class FullBackupSnapshot(
    val backupVersion: Int = CURRENT_BACKUP_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val subcategories: List<SubcategoryEntity> = emptyList(),
    val paymentCards: List<PaymentCardEntity> = emptyList(),
    val stockHoldings: List<StockHoldingEntity> = emptyList(),
    val stockDividends: List<StockDividendEntity> = emptyList(),
    val recurringExpenses: List<RecurringExpenseEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val transactionSplits: List<TransactionSplitEntity> = emptyList(),
    val manualRewards: List<ManualRewardEntity> = emptyList(),
    val assetAllocationTarget: AssetAllocationTarget? = null
) {
    val regularAccountCount: Int
        get() = accounts.count { it.type != AccountType.CREDIT_CARD }

    companion object {
        const val CURRENT_BACKUP_VERSION = 3
        const val APP_SIGNATURE = "com.example.accounting.backup"
    }
}

/**
 * 純 Kotlin JSON 完整備份序列化與反序列化工具，無外部依賴，可直接於 Android 與 JVM 單元測試執行。
 */
object FullBackupSerializer {

    const val MAX_BACKUP_BYTES = 50 * 1024 * 1024          // B2：明文 JSON 大小上限 50 MB
    const val MAX_ENCRYPTED_FILE_BYTES = 70 * 1024 * 1024  // B2：加密封裝檔上限 70 MB（保留 Base64 膨脹餘裕）
    const val BACKUP_SIZE_WARNING_BYTES = 35 * 1024 * 1024 // B2：接近上限提醒門檻 35 MB
    const val MAX_MONETARY_AMOUNT = 99_999_999_999L // 11 位數金額上限（999 億），防止 SQLite SUM() 64 位元溢位
    const val MAX_STOCK_HOLDINGS = 500
    private const val MAX_STOCK_NUMERIC = 100_000_000_000.0
    private val MAX_STOCK_DECIMAL = BigDecimal("100000000000")
    private const val MAX_JSON_DEPTH = 32          // JSON 巢狀層數上限，防止惡意檔案造成 StackOverflowError
    private const val MAX_NAME_LENGTH = 60
    private const val MAX_NOTE_LENGTH = 500
    private const val MAX_SYMBOL_LENGTH = 20

    fun encode(snapshot: FullBackupSnapshot, prettyPrint: Boolean = false): String {
        val root = linkedMapOf<String, Any?>(
            "app" to FullBackupSnapshot.APP_SIGNATURE,
            "backupVersion" to snapshot.backupVersion,
            "exportedAt" to snapshot.exportedAt,
            "accounts" to snapshot.accounts.map { acc ->
                linkedMapOf<String, Any?>(
                    "id" to acc.id,
                    "name" to acc.name,
                    "type" to acc.type.name,
                    "bankCode" to acc.bankCode,
                    "initialBalance" to acc.initialBalance,
                    "iconKey" to acc.iconKey,
                    "colorHex" to acc.colorHex,
                    "isLocked" to acc.isLocked,
                    "sortOrder" to acc.sortOrder,
                    "createdAt" to acc.createdAt
                )
            },
            "categories" to snapshot.categories.map { cat ->
                linkedMapOf<String, Any?>(
                    "id" to cat.id,
                    "name" to cat.name,
                    "type" to cat.type.name,
                    "iconKey" to cat.iconKey,
                    "colorHex" to cat.colorHex,
                    "isDefault" to cat.isDefault,
                    "isLivingAllowance" to cat.isLivingAllowance,
                    "sortOrder" to cat.sortOrder
                )
            },
            "subcategories" to snapshot.subcategories.map { sub ->
                linkedMapOf<String, Any?>(
                    "id" to sub.id,
                    "categoryId" to sub.categoryId,
                    "name" to sub.name,
                    "sortOrder" to sub.sortOrder
                )
            },
            "paymentCards" to snapshot.paymentCards.map { card ->
                linkedMapOf<String, Any?>(
                    "id" to card.id,
                    "name" to card.name,
                    "cardType" to card.cardType.name,
                    "bankCode" to card.bankCode,
                    "lastFourDigits" to card.lastFourDigits,
                    "linkedAccountId" to card.linkedAccountId,
                    "creditLimit" to card.creditLimit,
                    "colorHex" to card.colorHex,
                    "rewardType" to card.rewardType.name,
                    "rewardRatePercent" to card.rewardRatePercent,
                    "rewardName" to card.rewardName,
                    "rewardCalcMode" to card.rewardCalcMode.name,
                    "rewardSpendUnit" to card.rewardSpendUnit,
                    "rewardUnitsPerSpend" to card.rewardUnitsPerSpend,
                    "rewardMinTxAmount" to card.rewardMinTxAmount,
                    "rewardMinMonthlySpend" to card.rewardMinMonthlySpend,
                    "rewardThresholdMode" to card.rewardThresholdMode.name,
                    "rewardBasis" to card.rewardBasis.name,
                    "rewardRounding" to card.rewardRounding.name,
                    "createdAt" to card.createdAt
                )
            },
            "stockHoldings" to snapshot.stockHoldings.map { stock ->
                linkedMapOf<String, Any?>(
                    "id" to stock.id,
                    "symbol" to stock.symbol,
                    "resolvedSymbol" to stock.resolvedSymbol,
                    "name" to stock.name,
                    "shares" to stock.shares.stripTrailingZeros().toPlainString(),
                    "averageCost" to stock.averageCost.stripTrailingZeros().toPlainString(),
                    "lastPrice" to stock.lastPrice,
                    "previousClose" to stock.previousClose,
                    "currency" to stock.currency,
                    "exchangeRateToTwd" to stock.exchangeRateToTwd,
                    "marketValueAdjustmentTwd" to stock.marketValueAdjustmentTwd,
                    "pnlAdjustmentTwd" to stock.pnlAdjustmentTwd,
                    "lotSharesSpec" to stock.lotSharesSpec,
                    "custodianBank" to stock.custodianBank,
                    "dividendFrequency" to stock.dividendFrequency,
                    "assetClassOverride" to stock.assetClassOverride,
                    "lastUpdatedAt" to stock.lastUpdatedAt,
                    "createdAt" to stock.createdAt
                )
            },
            "stockDividends" to snapshot.stockDividends.map { div ->
                linkedMapOf<String, Any?>(
                    "id" to div.id,
                    "holdingId" to div.holdingId,
                    "symbol" to div.symbol,
                    "exDividendDate" to div.exDividendDate,
                    "paymentDate" to div.paymentDate,
                    "sharesHeldAtExDate" to div.sharesHeldAtExDate,
                    "dividendPerShare" to div.dividendPerShare,
                    "grossAmount" to div.grossAmount,
                    "remittanceFee" to div.remittanceFee,
                    "healthInsuranceFee" to div.healthInsuranceFee,
                    "netAmount" to div.netAmount,
                    "status" to div.status,
                    "isReinvested" to div.isReinvested,
                    "reinvestedShares" to div.reinvestedShares,
                    "depositAccountId" to div.depositAccountId,
                    "recoveryTransactionId" to div.recoveryTransactionId,
                    "note" to div.note
                )
            },
            "recurringExpenses" to snapshot.recurringExpenses.map { rec ->
                linkedMapOf<String, Any?>(
                    "id" to rec.id,
                    "name" to rec.name,
                    "amount" to rec.amount,
                    "billingDay" to rec.billingDay,
                    "accountId" to rec.accountId,
                    "cardId" to rec.cardId,
                    "categoryId" to rec.categoryId,
                    "note" to rec.note,
                    "isActive" to rec.isActive,
                    "autoRecord" to rec.autoRecord,
                    "lastPostedYearMonth" to rec.lastPostedYearMonth,
                    "createdAt" to rec.createdAt
                )
            },
            "transactions" to snapshot.transactions.map { tx ->
                linkedMapOf<String, Any?>(
                    "id" to tx.id,
                    "type" to tx.type.name,
                    "amount" to tx.amount,
                    "accountId" to tx.accountId,
                    "toAccountId" to tx.toAccountId,
                    "categoryId" to tx.categoryId,
                    "subcategoryId" to tx.subcategoryId,
                    "cardId" to tx.cardId,
                    "timestamp" to tx.timestamp,
                    "yearMonth" to tx.yearMonth,
                    "note" to tx.note,
                    "isRewardEligible" to tx.isRewardEligible,
                    "discountAmount" to tx.discountAmount,
                    "discountLabel" to tx.discountLabel,
                    "isReimbursementSettlement" to tx.isReimbursementSettlement,
                    "createdAt" to tx.createdAt,
                    "updatedAt" to tx.updatedAt
                )
            },
            "transactionSplits" to snapshot.transactionSplits.map { split ->
                linkedMapOf<String, Any?>(
                    "id" to split.id,
                    "parentTransactionId" to split.parentTransactionId,
                    "categoryId" to split.categoryId,
                    "subcategoryId" to split.subcategoryId,
                    "amount" to split.amount,
                    "note" to split.note,
                    "isReimbursable" to split.isReimbursable,
                    "counterpartyName" to split.counterpartyName,
                    "isSettled" to split.isSettled,
                    "settledAt" to split.settledAt,
                    "settlementTransactionId" to split.settlementTransactionId,
                    "sortOrder" to split.sortOrder
                )
            },
            "manualRewards" to snapshot.manualRewards.map { reward ->
                linkedMapOf<String, Any?>(
                    "id" to reward.id,
                    "rewardType" to reward.rewardType.name,
                    "rewardName" to reward.rewardName,
                    "amount" to reward.amount,
                    "timestamp" to reward.timestamp,
                    "yearMonth" to reward.yearMonth,
                    "note" to reward.note,
                    "createdAt" to reward.createdAt
                )
            },
            "assetAllocationTarget" to snapshot.assetAllocationTarget?.takeIf { it.isValid }?.let { target ->
                linkedMapOf<String, Any?>(
                    "cashPercent" to target.cashPercent,
                    "stockPercent" to target.stockPercent,
                    "etfPercent" to target.etfPercent,
                    "debtPercent" to target.debtPercent,
                    "rebalanceThresholdPercent" to target.rebalanceThresholdPercent
                )
            }
        )
        return StringBuilder().apply {
            writeJsonValue(root, indent = 0, prettyPrint = prettyPrint)
        }.toString()
    }

    internal fun parseJsonObject(rawJson: String): Map<String, Any?> {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "JSON 內容為空" }
        val root = MiniJsonParser(trimmed).parseRoot() as? Map<*, *>
            ?: error("JSON 根節點必須是物件格式")
        @Suppress("UNCHECKED_CAST")
        return root as Map<String, Any?>
    }

    fun decode(rawJson: String): Result<FullBackupSnapshot> = runCatching {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "備份檔過大（超過 50 MB），請確認選擇正確的記帳備份檔"
        }
        val cleaned = rawJson.removePrefix("\uFEFF").trim()
        require(cleaned.isNotEmpty()) { "備份檔內容為空" }

        val parsed = MiniJsonParser(cleaned).parseRoot()
        val root = parsed as? Map<*, *>
            ?: error("備份檔格式不正確，請選擇本 App 匯出的 JSON 備份檔")

        val hasKnownTable = listOf("accounts", "categories", "transactions", "stockHoldings", "paymentCards")
            .any { root.containsKey(it) }
        require(hasKnownTable) { "此 JSON 檔案不是記帳 App 的完整備份檔" }

        val backupVersion = root.intOrDefault("backupVersion", FullBackupSnapshot.CURRENT_BACKUP_VERSION)
        // D14：檢查備份檔格式版本，拒絕高於本 App 支援版本或非法版本號，避免未知欄位遭靜默丟棄
        require(backupVersion in 1..FullBackupSnapshot.CURRENT_BACKUP_VERSION) {
            if (backupVersion > FullBackupSnapshot.CURRENT_BACKUP_VERSION) {
                "此備份檔為較新版本格式（v$backupVersion），本 App 目前僅支援至 v${FullBackupSnapshot.CURRENT_BACKUP_VERSION}，請先更新 App 後再還原"
            } else {
                "備份檔版本號無效（v$backupVersion），無法還原"
            }
        }
        val exportedAt = root.longOrDefault("exportedAt", System.currentTimeMillis())

        val accounts = root.objectList("accounts").map { obj ->
            AccountEntity(
                id = obj.longOrDefault("id", 0L),
                name = obj.stringOrDefault("name", "未命名帳戶").trim().take(MAX_NAME_LENGTH).ifEmpty { "未命名帳戶" },
                type = runCatching { AccountType.valueOf(obj.stringOrDefault("type", "CASH")) }
                    .getOrDefault(AccountType.OTHER),
                bankCode = obj.nullableString("bankCode")?.trim()?.take(12)?.ifEmpty { null },
                initialBalance = obj.longOrDefault("initialBalance", 0L)
                    .coerceIn(-MAX_MONETARY_AMOUNT, MAX_MONETARY_AMOUNT),
                iconKey = obj.stringOrDefault("iconKey", "wallet").trim().take(32).ifEmpty { "wallet" },
                colorHex = obj.longOrDefault("colorHex", 0xFF8A9A86),
                isLocked = obj.booleanOrDefault("isLocked", false),
                sortOrder = obj.intOrDefault("sortOrder", 0),
                createdAt = obj.longOrDefault("createdAt", System.currentTimeMillis())
            )
        }

        val categories = root.objectList("categories").map { obj ->
            CategoryEntity(
                id = obj.longOrDefault("id", 0L),
                name = obj.stringOrDefault("name", "未命名分類").trim().take(MAX_NAME_LENGTH).ifEmpty { "未命名分類" },
                type = runCatching { CategoryType.valueOf(obj.stringOrDefault("type", "EXPENSE")) }
                    .getOrDefault(CategoryType.EXPENSE),
                iconKey = obj.stringOrDefault("iconKey", "more").trim().take(32).ifEmpty { "more" },
                colorHex = obj.longOrDefault("colorHex", 0xFF9EA8A0),
                isDefault = obj.booleanOrDefault("isDefault", false),
                isLivingAllowance = obj.booleanOrDefault("isLivingAllowance", false),
                sortOrder = obj.intOrDefault("sortOrder", 0)
            )
        }

        val subcategories = root.objectList("subcategories").map { obj ->
            SubcategoryEntity(
                id = obj.longOrDefault("id", 0L),
                categoryId = obj.longOrDefault("categoryId", 0L),
                name = obj.stringOrDefault("name", "").trim().take(MAX_NAME_LENGTH),
                sortOrder = obj.intOrDefault("sortOrder", 0)
            )
        }.filter { it.categoryId > 0L && it.name.isNotBlank() }

        val paymentCards = root.objectList("paymentCards").map { obj ->
            val rewardType = runCatching { CardRewardType.valueOf(obj.stringOrDefault("rewardType", "NONE")) }
                .getOrDefault(CardRewardType.NONE)
            val rawRate = obj.doubleOrDefault("rewardRatePercent", 0.0)
            val safeRate = if (rewardType == CardRewardType.NONE || !rawRate.isFinite()) {
                0.0
            } else {
                rawRate.coerceIn(0.0, 100.0)
            }
            val safeRewardName = if (rewardType == CardRewardType.NONE) {
                ""
            } else {
                obj.stringOrDefault("rewardName", "").trim().take(24)
            }
            val rewardCalcMode = runCatching {
                CardRewardCalcMode.valueOf(obj.stringOrDefault("rewardCalcMode", "PERCENTAGE"))
            }.getOrDefault(CardRewardCalcMode.PERCENTAGE)
            val safeSpendUnit = if (rewardType == CardRewardType.NONE) {
                0L
            } else {
                obj.longOrDefault("rewardSpendUnit", 0L).coerceIn(0L, 1_000_000L)
            }
            val rawUnitsPerSpend = obj.doubleOrDefault("rewardUnitsPerSpend", 1.0)
            val safeUnitsPerSpend = if (rewardType == CardRewardType.NONE || !rawUnitsPerSpend.isFinite()) {
                1.0
            } else {
                rawUnitsPerSpend.coerceIn(0.0, 100_000.0)
            }
            val safeMinTx = if (rewardType == CardRewardType.NONE) {
                0L
            } else {
                obj.longOrDefault("rewardMinTxAmount", 0L).coerceIn(0L, 10_000_000L)
            }
            val safeMinMonthly = if (rewardType == CardRewardType.NONE) {
                0L
            } else {
                obj.longOrDefault("rewardMinMonthlySpend", 0L).coerceIn(0L, 100_000_000L)
            }
            val rewardThresholdMode = runCatching {
                CardRewardThresholdMode.valueOf(obj.stringOrDefault("rewardThresholdMode", "FULL_WHEN_MET"))
            }.getOrDefault(CardRewardThresholdMode.FULL_WHEN_MET)
            val defaultBasis = if (rewardCalcMode == CardRewardCalcMode.SPEND_PER_UNIT) {
                CardRewardBasis.PER_TRANSACTION
            } else {
                CardRewardBasis.MONTHLY_TOTAL
            }
            val rewardBasis = runCatching {
                CardRewardBasis.valueOf(obj.stringOrDefault("rewardBasis", defaultBasis.name))
            }.getOrDefault(defaultBasis)
            val rewardRounding = runCatching {
                CardRewardRounding.valueOf(obj.stringOrDefault("rewardRounding", "ROUND"))
            }.getOrDefault(CardRewardRounding.ROUND)
            PaymentCardEntity(
                id = obj.longOrDefault("id", 0L),
                name = obj.stringOrDefault("name", "未命名卡片").trim().take(MAX_NAME_LENGTH).ifEmpty { "未命名卡片" },
                cardType = runCatching { CardType.valueOf(obj.stringOrDefault("cardType", "DEBIT")) }
                    .getOrDefault(CardType.DEBIT),
                bankCode = obj.nullableString("bankCode")?.trim()?.take(12)?.ifEmpty { null },
                lastFourDigits = obj.stringOrDefault("lastFourDigits", "").filter { it.isDigit() }.take(4),
                linkedAccountId = obj.longOrDefault("linkedAccountId", 0L),
                creditLimit = obj.longOrDefault("creditLimit", 0L).coerceIn(0L, MAX_MONETARY_AMOUNT),
                colorHex = obj.longOrDefault("colorHex", 0xFF7B92A4),
                rewardType = rewardType,
                rewardRatePercent = safeRate,
                rewardName = safeRewardName,
                rewardCalcMode = rewardCalcMode,
                rewardSpendUnit = safeSpendUnit,
                rewardUnitsPerSpend = safeUnitsPerSpend,
                rewardMinTxAmount = safeMinTx,
                rewardMinMonthlySpend = safeMinMonthly,
                rewardThresholdMode = rewardThresholdMode,
                rewardBasis = rewardBasis,
                rewardRounding = rewardRounding,
                createdAt = obj.longOrDefault("createdAt", System.currentTimeMillis())
            )
        }.filter { it.linkedAccountId > 0L }

        val stockHoldings = root.objectList("stockHoldings").take(MAX_STOCK_HOLDINGS).map { obj ->
            val safeShares = obj.bigDecimalOrDefault("shares", BigDecimal.ZERO)
                .takeIf { it >= BigDecimal.ZERO }
                ?.coerceAtMost(MAX_STOCK_DECIMAL)
                ?.stripTrailingZeros()
                ?: BigDecimal.ZERO
            val safeAvgCost = obj.bigDecimalOrDefault("averageCost", BigDecimal.ZERO)
                .takeIf { it >= BigDecimal.ZERO }
                ?.coerceAtMost(MAX_STOCK_DECIMAL)
                ?.stripTrailingZeros()
                ?: BigDecimal.ZERO
            val safeLastPrice = obj.doubleOrDefault("lastPrice", 0.0)
                .takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(MAX_STOCK_NUMERIC) ?: 0.0
            val safePrevClose = obj.doubleOrDefault("previousClose", 0.0)
                .takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(MAX_STOCK_NUMERIC) ?: 0.0
            val safeRate = obj.doubleOrDefault("exchangeRateToTwd", 1.0)
                .takeIf { it.isFinite() && it > 0.0 }?.coerceAtMost(10_000.0) ?: 1.0
            StockHoldingEntity(
                id = obj.longOrDefault("id", 0L),
                symbol = obj.stringOrDefault("symbol", "").trim().uppercase().take(MAX_SYMBOL_LENGTH),
                resolvedSymbol = obj.stringOrDefault("resolvedSymbol", "").trim().uppercase().take(MAX_SYMBOL_LENGTH),
                name = obj.stringOrDefault("name", "").trim().take(MAX_NAME_LENGTH),
                shares = safeShares,
                averageCost = safeAvgCost,
                lastPrice = safeLastPrice,
                previousClose = safePrevClose,
                currency = obj.stringOrDefault("currency", "TWD").trim().uppercase().take(8).ifEmpty { "TWD" },
                exchangeRateToTwd = safeRate,
                marketValueAdjustmentTwd = obj.longOrDefault("marketValueAdjustmentTwd", 0L)
                    .coerceIn(-MAX_MONETARY_AMOUNT, MAX_MONETARY_AMOUNT),
                pnlAdjustmentTwd = obj.longOrDefault("pnlAdjustmentTwd", 0L)
                    .coerceIn(-MAX_MONETARY_AMOUNT, MAX_MONETARY_AMOUNT),
                lotSharesSpec = obj.stringOrDefault("lotSharesSpec", "").trim().take(2000),
                custodianBank = obj.nullableString("custodianBank")?.trim()?.take(40)?.ifEmpty { null },
                dividendFrequency = obj.nullableString("dividendFrequency")?.trim()?.uppercase()?.take(20)?.ifEmpty { null },
                assetClassOverride = obj.nullableString("assetClassOverride")?.trim()?.uppercase()?.take(20)?.ifEmpty { null },
                lastUpdatedAt = obj.longOrDefault("lastUpdatedAt", 0L).coerceAtLeast(0L),
                createdAt = obj.longOrDefault("createdAt", System.currentTimeMillis())
            )
        }.filter { it.symbol.isNotBlank() }

        val stockDividends = root.objectList("stockDividends").mapNotNull { obj ->
            val holdingId = obj.longOrDefault("holdingId", 0L)
            val symbol = obj.stringOrDefault("symbol", "").trim().uppercase().take(MAX_SYMBOL_LENGTH)
            val exDividendDate = obj.longOrDefault("exDividendDate", 0L)
            if (holdingId <= 0L || symbol.isBlank() || exDividendDate <= 0L) return@mapNotNull null
            val sharesHeld = obj.longOrDefault("sharesHeldAtExDate", 0L).coerceIn(0L, 100_000_000_000L)
            val divPerShare = obj.doubleOrDefault("dividendPerShare", 0.0)
                .takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(1_000_000.0) ?: 0.0
            val grossAmount = obj.longOrDefault("grossAmount", 0L).coerceIn(0L, MAX_MONETARY_AMOUNT)
            val remittanceFee = obj.longOrDefault("remittanceFee", 0L).coerceIn(0L, MAX_MONETARY_AMOUNT)
            val healthInsuranceFee = obj.longOrDefault("healthInsuranceFee", 0L).coerceIn(0L, MAX_MONETARY_AMOUNT)
            val fallbackNet = StockDividendCalculator.calculateNetDividendTwd(grossAmount, remittanceFee, healthInsuranceFee)
            val netAmount = obj.nullableLong("netAmount")?.coerceIn(0L, MAX_MONETARY_AMOUNT) ?: fallbackNet
            val statusRaw = obj.stringOrDefault("status", StockDividendEntity.STATUS_ESTIMATED).trim().uppercase()
            val status = if (statusRaw == StockDividendEntity.STATUS_RECEIVED) {
                StockDividendEntity.STATUS_RECEIVED
            } else {
                StockDividendEntity.STATUS_ESTIMATED
            }
            val isReceived = status == StockDividendEntity.STATUS_RECEIVED
            val isReinvested = isReceived && obj.booleanOrDefault("isReinvested", false)
            val reinvestedShares = if (isReinvested) {
                obj.nullableLong("reinvestedShares")?.coerceIn(1L, 100_000_000_000L)
            } else {
                null
            }
            StockDividendEntity(
                id = obj.longOrDefault("id", 0L),
                holdingId = holdingId,
                symbol = symbol,
                exDividendDate = exDividendDate,
                paymentDate = obj.nullableLong("paymentDate")?.takeIf { it > 0L },
                sharesHeldAtExDate = sharesHeld,
                dividendPerShare = divPerShare,
                grossAmount = grossAmount,
                remittanceFee = remittanceFee,
                healthInsuranceFee = healthInsuranceFee,
                netAmount = netAmount,
                status = status,
                isReinvested = isReinvested,
                reinvestedShares = reinvestedShares,
                depositAccountId = obj.nullableLong("depositAccountId")?.takeIf { it > 0L },
                recoveryTransactionId = if (isReceived) {
                    obj.nullableLong("recoveryTransactionId")?.takeIf { it > 0L }
                } else {
                    null
                },
                note = obj.stringOrDefault("note", "").trim().take(200)
            )
        }

        val recurringExpenses = root.objectList("recurringExpenses").map { obj ->
            RecurringExpenseEntity(
                id = obj.longOrDefault("id", 0L),
                name = obj.stringOrDefault("name", "未命名固定開支").trim().take(MAX_NAME_LENGTH).ifEmpty { "未命名固定開支" },
                amount = obj.longOrDefault("amount", 0L).coerceIn(0L, MAX_MONETARY_AMOUNT),
                billingDay = obj.intOrDefault("billingDay", 1).coerceIn(1, 31),
                accountId = obj.longOrDefault("accountId", 0L),
                cardId = obj.nullableLong("cardId"),
                categoryId = obj.nullableLong("categoryId"),
                note = obj.stringOrDefault("note", "").trim().take(MAX_NOTE_LENGTH),
                isActive = obj.booleanOrDefault("isActive", true),
                autoRecord = obj.booleanOrDefault("autoRecord", true),
                lastPostedYearMonth = obj.intOrDefault("lastPostedYearMonth", 0),
                createdAt = obj.longOrDefault("createdAt", System.currentTimeMillis())
            )
        }.filter { it.accountId > 0L && it.amount > 0L }

        val transactions = root.objectList("transactions").map { obj ->
            val type = runCatching { TransactionType.valueOf(obj.stringOrDefault("type", "EXPENSE")) }
                .getOrDefault(TransactionType.EXPENSE)
            val safeDiscount = if (type == TransactionType.EXPENSE) {
                obj.longOrDefault("discountAmount", 0L).coerceIn(0L, MAX_MONETARY_AMOUNT)
            } else {
                0L
            }
            val safeDiscountLabel = if (safeDiscount > 0L) {
                obj.stringOrDefault("discountLabel", "").trim().take(24)
            } else {
                ""
            }
            TransactionEntity(
                id = obj.longOrDefault("id", 0L),
                type = type,
                amount = obj.longOrDefault("amount", 0L).coerceIn(0L, MAX_MONETARY_AMOUNT),
                accountId = obj.longOrDefault("accountId", 0L),
                toAccountId = obj.nullableLong("toAccountId"),
                categoryId = obj.nullableLong("categoryId"),
                subcategoryId = obj.nullableLong("subcategoryId"),
                cardId = obj.nullableLong("cardId"),
                timestamp = obj.longOrDefault("timestamp", System.currentTimeMillis()),
                yearMonth = obj.intOrDefault("yearMonth", 0),
                note = obj.stringOrDefault("note", "").trim().take(MAX_NOTE_LENGTH),
                isRewardEligible = obj.booleanOrDefault("isRewardEligible", true),
                discountAmount = safeDiscount,
                discountLabel = safeDiscountLabel,
                isReimbursementSettlement = (type == TransactionType.INCOME) &&
                    obj.booleanOrDefault("isReimbursementSettlement", false),
                createdAt = obj.longOrDefault("createdAt", System.currentTimeMillis()),
                updatedAt = obj.longOrDefault("updatedAt", System.currentTimeMillis())
            )
        }.filter {
            it.accountId > 0L && (
                it.amount > 0L || (it.type == TransactionType.EXPENSE && it.discountAmount > 0L)
                )
        }

        val transactionSplits = root.objectList("transactionSplits").mapNotNull { obj ->
            val parentTxId = obj.longOrDefault("parentTransactionId", 0L)
            val amount = obj.longOrDefault("amount", 0L).coerceIn(0L, MAX_MONETARY_AMOUNT)
            if (parentTxId <= 0L || amount <= 0L) return@mapNotNull null
            val isReimbursable = obj.booleanOrDefault("isReimbursable", false)
            val isSettled = isReimbursable && obj.booleanOrDefault("isSettled", false)
            TransactionSplitEntity(
                id = obj.longOrDefault("id", 0L),
                parentTransactionId = parentTxId,
                categoryId = obj.nullableLong("categoryId"),
                subcategoryId = obj.nullableLong("subcategoryId"),
                amount = amount,
                note = obj.stringOrDefault("note", "").trim().take(200),
                isReimbursable = isReimbursable,
                counterpartyName = if (isReimbursable) {
                    obj.nullableString("counterpartyName")?.trim()?.take(40)?.ifEmpty { null }
                } else {
                    null
                },
                isSettled = isSettled,
                settledAt = if (isSettled) obj.nullableLong("settledAt") else null,
                settlementTransactionId = if (isSettled) obj.nullableLong("settlementTransactionId") else null,
                sortOrder = obj.intOrDefault("sortOrder", 0).coerceAtLeast(0)
            )
        }

        val manualRewards = root.objectList("manualRewards").mapNotNull { obj ->
            val type = runCatching {
                CardRewardType.valueOf(obj.stringOrDefault("rewardType", "POINTS"))
            }.getOrDefault(CardRewardType.POINTS).takeIf { it != CardRewardType.NONE }
                ?: CardRewardType.POINTS
            val amount = obj.longOrDefault("amount", 0L).coerceIn(-100_000_000L, 100_000_000L)
            if (amount == 0L) return@mapNotNull null
            ManualRewardEntity(
                id = obj.longOrDefault("id", 0L),
                rewardType = type,
                rewardName = obj.stringOrDefault("rewardName", "").trim().take(24),
                amount = amount,
                timestamp = obj.longOrDefault("timestamp", System.currentTimeMillis()),
                yearMonth = obj.intOrDefault("yearMonth", 202601),
                note = obj.stringOrDefault("note", "").trim().take(MAX_NOTE_LENGTH),
                createdAt = obj.longOrDefault("createdAt", System.currentTimeMillis())
            )
        }

        @Suppress("UNCHECKED_CAST")
        val assetAllocationTarget = (root["assetAllocationTarget"] as? Map<String, Any?>)?.let { obj ->
            val candidate = AssetAllocationTarget(
                cashPercent = obj.intOrDefault("cashPercent", AssetAllocationTarget.DEFAULT.cashPercent),
                stockPercent = obj.intOrDefault("stockPercent", AssetAllocationTarget.DEFAULT.stockPercent),
                etfPercent = obj.intOrDefault("etfPercent", AssetAllocationTarget.DEFAULT.etfPercent),
                debtPercent = obj.intOrDefault("debtPercent", AssetAllocationTarget.DEFAULT.debtPercent),
                rebalanceThresholdPercent = obj.intOrDefault(
                    "rebalanceThresholdPercent",
                    AssetAllocationTarget.DEFAULT.rebalanceThresholdPercent
                )
            )
            candidate.takeIf { it.isValid }
        }

        FullBackupSnapshot(
            backupVersion = backupVersion,
            exportedAt = exportedAt,
            accounts = accounts,
            categories = categories,
            subcategories = subcategories,
            paymentCards = paymentCards,
            stockHoldings = stockHoldings,
            stockDividends = stockDividends,
            recurringExpenses = recurringExpenses,
            transactions = transactions,
            transactionSplits = transactionSplits,
            manualRewards = manualRewards,
            assetAllocationTarget = assetAllocationTarget
        )
    }

    // ===== JSON Writer =====

    private fun StringBuilder.writeJsonValue(value: Any?, indent: Int, prettyPrint: Boolean) {
        when (value) {
            null -> append("null")
            is Boolean -> append(if (value) "true" else "false")
            is Int, is Long -> append(value.toString())
            is Double -> {
                if (value.isNaN() || value.isInfinite()) append("0.0") else append(value.toString())
            }
            is String -> writeEscapedString(value)
            is List<*> -> {
                if (value.isEmpty()) {
                    append("[]")
                } else if (prettyPrint) {
                    append("[\n")
                    value.forEachIndexed { idx, item ->
                        appendIndent(indent + 2)
                        writeJsonValue(item, indent + 2, prettyPrint = true)
                        if (idx < value.lastIndex) append(',')
                        append('\n')
                    }
                    appendIndent(indent)
                    append(']')
                } else {
                    append('[')
                    value.forEachIndexed { idx, item ->
                        writeJsonValue(item, indent = 0, prettyPrint = false)
                        if (idx < value.lastIndex) append(',')
                    }
                    append(']')
                }
            }
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    append("{}")
                } else if (prettyPrint) {
                    append("{\n")
                    val entries = value.entries.toList()
                    entries.forEachIndexed { idx, (k, v) ->
                        appendIndent(indent + 2)
                        writeEscapedString(k.toString())
                        append(": ")
                        writeJsonValue(v, indent + 2, prettyPrint = true)
                        if (idx < entries.lastIndex) append(',')
                        append('\n')
                    }
                    appendIndent(indent)
                    append('}')
                } else {
                    append('{')
                    val entries = value.entries.toList()
                    entries.forEachIndexed { idx, (k, v) ->
                        writeEscapedString(k.toString())
                        append(':')
                        writeJsonValue(v, indent = 0, prettyPrint = false)
                        if (idx < entries.lastIndex) append(',')
                    }
                    append('}')
                }
            }
            else -> writeEscapedString(value.toString())
        }
    }

    private fun StringBuilder.appendIndent(spaces: Int) {
        repeat(spaces) { append(' ') }
    }

    private fun StringBuilder.writeEscapedString(str: String) {
        append('"')
        for (ch in str) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u%04x".format(ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }

    // ===== Map Extraction Helpers =====

    @Suppress("UNCHECKED_CAST")
    private fun Map<*, *>.objectList(key: String): List<Map<*, *>> {
        val raw = this[key] as? List<*> ?: return emptyList()
        return raw.mapNotNull { it as? Map<*, *> }
    }

    private fun Map<*, *>.stringOrDefault(key: String, default: String): String =
        (this[key] as? String) ?: default

    private fun Map<*, *>.nullableString(key: String): String? =
        this[key] as? String

    private fun Map<*, *>.longOrDefault(key: String, default: Long): Long =
        nullableLong(key) ?: default

    private fun Map<*, *>.nullableLong(key: String): Long? = when (val v = this[key]) {
        is Long -> v
        is Int -> v.toLong()
        is Double -> v.toLong()
        is Number -> v.toLong()
        is String -> v.toLongOrNull()
        else -> null
    }

    private fun Map<*, *>.intOrDefault(key: String, default: Int): Int =
        nullableLong(key)?.toInt() ?: default

    private fun Map<*, *>.doubleOrDefault(key: String, default: Double): Double = when (val v = this[key]) {
        is Double -> v
        is Long -> v.toDouble()
        is Int -> v.toDouble()
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull() ?: default
        else -> default
    }

    private fun Map<*, *>.bigDecimalOrDefault(key: String, default: BigDecimal): BigDecimal =
        when (val v = this[key]) {
            is BigDecimal -> v
            is Long -> BigDecimal.valueOf(v)
            is Int -> BigDecimal.valueOf(v.toLong())
            is Double -> if (v.isFinite()) BigDecimal.valueOf(v) else default
            is Number -> v.toDouble().takeIf { it.isFinite() }?.let { BigDecimal.valueOf(it) } ?: default
            is String -> v.trim().toBigDecimalOrNull() ?: default
            else -> default
        }

    private fun Map<*, *>.booleanOrDefault(key: String, default: Boolean): Boolean = when (val v = this[key]) {
        is Boolean -> v
        is String -> v.toBooleanStrictOrNull() ?: default
        is Number -> v.toInt() != 0
        else -> default
    }

    // ===== Minimal RFC 8259 JSON Parser =====

    private class MiniJsonParser(private val input: String) {
        private var pos = 0
        private var depth = 0

        fun parseRoot(): Any? {
            skipWhitespace()
            val value = parseValue()
            skipWhitespace()
            if (pos != input.length) {
                error("JSON 結尾包含未預期的字元 (位置 $pos)")
            }
            return value
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) error("JSON 內容不完整")
            return when (input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> error("無法解析 JSON 字元 '${input[pos]}' (位置 $pos)")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            if (++depth > MAX_JSON_DEPTH) error("JSON 結構巢狀過深，已拒絕載入")
            try {
                expect('{')
                skipWhitespace()
                val map = linkedMapOf<String, Any?>()
                if (peek('}')) {
                    pos++
                    return map
                }
                while (true) {
                    skipWhitespace()
                    val key = parseString()
                    skipWhitespace()
                    expect(':')
                    val value = parseValue()
                    map[key] = value
                    skipWhitespace()
                    when {
                        peek(',') -> pos++
                        peek('}') -> {
                            pos++
                            return map
                        }
                        else -> error("JSON 物件缺少 ',' 或 '}' (位置 $pos)")
                    }
                }
            } finally {
                depth--
            }
        }

        private fun parseArray(): List<Any?> {
            if (++depth > MAX_JSON_DEPTH) error("JSON 結構巢狀過深，已拒絕載入")
            try {
                expect('[')
                skipWhitespace()
                val list = mutableListOf<Any?>()
                if (peek(']')) {
                    pos++
                    return list
                }
                while (true) {
                    list.add(parseValue())
                    skipWhitespace()
                    when {
                        peek(',') -> pos++
                        peek(']') -> {
                            pos++
                            return list
                        }
                        else -> error("JSON 陣列缺少 ',' 或 ']' (位置 $pos)")
                    }
                }
            } finally {
                depth--
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) error("JSON 字串跳脫不完整")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) error("JSON Unicode 跳脫不完整")
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> error("不支援的 JSON 跳脫字元 '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("JSON 字串未閉合")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek('-')) pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
            var isFloat = false
            if (peek('.')) {
                isFloat = true
                pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            if (peek('e') || peek('E')) {
                isFloat = true
                pos++
                if (peek('+') || peek('-')) pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            val token = input.substring(start, pos)
            return if (isFloat) {
                token.toDoubleOrNull() ?: error("無效的小數數值：$token")
            } else {
                token.toLongOrNull() ?: token.toDoubleOrNull() ?: error("無效的整數數值：$token")
            }
        }

        private fun parseLiteral(expected: String, result: Any?): Any? {
            if (!input.startsWith(expected, pos)) {
                error("無法解析 JSON 關鍵字 (位置 $pos)")
            }
            pos += expected.length
            return result
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos] in charArrayOf(' ', '\t', '\r', '\n')) {
                pos++
            }
        }

        private fun peek(expected: Char): Boolean = pos < input.length && input[pos] == expected

        private fun expect(expected: Char) {
            if (pos >= input.length || input[pos] != expected) {
                error("JSON 預期字元 '$expected' (位置 $pos)")
            }
            pos++
        }
    }
}
