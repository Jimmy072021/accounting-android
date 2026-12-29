package com.example.accounting.data.repository

import androidx.room.withTransaction
import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.DefaultSeedData
import com.example.accounting.data.local.TransactionType
import com.example.accounting.domain.calculator.AssetAllocationTarget
import com.example.accounting.domain.calculator.StockDividendCalculator
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable

/**
 * D14 + N7：完整還原回報，精確記錄實際寫入的快照、因外鍵或重複 ID 被略過的筆數，
 * 以及還原前自動留存於本機私有目錄的安全快照路徑。
 */
data class RestoreBackupReport(
    val restoredSnapshot: FullBackupSnapshot,
    val droppedSubcategories: Int = 0,
    val droppedCards: Int = 0,
    val droppedRecurringExpenses: Int = 0,
    val droppedTransactions: Int = 0,
    val droppedTransactionSplits: Int = 0,
    val droppedStockDividends: Int = 0,
    val duplicateIdsCollapsed: Int = 0,
    val preRestoreSnapshotPath: String? = null
) {
    val totalDroppedCount: Int
        get() = droppedSubcategories + droppedCards + droppedRecurringExpenses +
            droppedTransactions + droppedTransactionSplits + droppedStockDividends

    val regularAccountCount: Int
        get() = restoredSnapshot.regularAccountCount

    val paymentCardCount: Int
        get() = restoredSnapshot.paymentCards.size

    val stockHoldingCount: Int
        get() = restoredSnapshot.stockHoldings.size

    val transactionCount: Int
        get() = restoredSnapshot.transactions.size
}

/**
 * 負責完整 JSON 備份／還原、完整 CSV 報表匯出與資料庫重置，由 [AccountingRepository] 委派呼叫。
 */
internal class AccountingBackupAndExportHelper(
    private val database: AccountingDatabase,
    private val seedDefaultSubcategoriesIfEmpty: suspend () -> Unit,
    private val onTransactionsChanged: () -> Unit,
    private val savePreRestoreSnapshot: (suspend (String) -> String?)? = null,
    private val clearPreRestoreSnapshots: (suspend () -> Unit)? = null,
    private val stockValuationConfigProvider: () -> StockValuationConfig = { StockValuationConfig.DEFAULT },
    private val assetAllocationTargetProvider: () -> AssetAllocationTarget = { AssetAllocationTarget.DEFAULT },
    private val onRestoreAssetAllocationTarget: ((AssetAllocationTarget) -> Unit)? = null
) {
    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val subcategoryDao = database.subcategoryDao()
    private val transactionDao = database.transactionDao()
    private val stockHoldingDao = database.stockHoldingDao()
    private val stockDividendDao = database.stockDividendDao()
    private val paymentCardDao = database.paymentCardDao()
    private val recurringExpenseDao = database.recurringExpenseDao()
    private val manualRewardDao = database.manualRewardDao()

    suspend fun buildFullBackupJson(): String {
        val snapshot = database.withTransaction {
            FullBackupSnapshot(
                backupVersion = FullBackupSnapshot.CURRENT_BACKUP_VERSION,
                exportedAt = System.currentTimeMillis(),
                accounts = accountDao.getAllOnce(),
                categories = categoryDao.getAllOnce(),
                subcategories = subcategoryDao.getAllOnce(),
                paymentCards = paymentCardDao.getAllOnce(),
                stockHoldings = stockHoldingDao.getAllOnce(),
                stockDividends = stockDividendDao.getAllOnce(),
                recurringExpenses = recurringExpenseDao.getAllOnce(),
                transactions = transactionDao.getAllOnce(),
                transactionSplits = transactionDao.getAllSplitsOnce(),
                manualRewards = manualRewardDao.getAllOnce(),
                assetAllocationTarget = assetAllocationTargetProvider().sanitizedOrDefault()
            )
        }
        return FullBackupSerializer.encode(snapshot)
    }

    fun parseFullBackupJson(rawJson: String): Result<FullBackupSnapshot> =
        FullBackupSerializer.decode(rawJson)

    /**
     * D14 + S10 + N7：
     * 1. 驗證 `backupVersion` 合法性。
     * 2. 若注入了 [savePreRestoreSnapshot]，在清空資料前自動將目前帳本存成一份安全快照。
     * 3. 統一去重重複 ID（以最後一筆為準，與 REPLACE 一致），統計被外鍵過濾掉的無效紀錄筆數。
     * 4. 回傳實際還原後的快照與過濾統計（而非原封不動回傳輸入 snapshot）。
     */
    suspend fun restoreFromFullBackup(snapshot: FullBackupSnapshot): Result<RestoreBackupReport> =
        runCatchingCancellable {
            require(snapshot.backupVersion in 1..FullBackupSnapshot.CURRENT_BACKUP_VERSION) {
                if (snapshot.backupVersion > FullBackupSnapshot.CURRENT_BACKUP_VERSION) {
                    "此備份檔版本過新（v${snapshot.backupVersion}），請先更新 App 後再還原"
                } else {
                    "備份檔版本號無效（v${snapshot.backupVersion}），無法還原"
                }
            }
            require(snapshot.accounts.isNotEmpty() || snapshot.categories.isNotEmpty()) {
                "備份檔中沒有有效的帳戶或分類資料，無法還原"
            }

            // N7：還原覆寫前先於內部私有儲存空間自動建立還原前安全快照
            val preRestorePath = savePreRestoreSnapshot?.let { writer ->
                val currentJson = buildFullBackupJson()
                writer(currentJson)
            }

            var droppedSubs = 0
            var droppedCards = 0
            var droppedRecurring = 0
            var droppedTransactions = 0
            var droppedTransactionSplits = 0
            var droppedStockDividends = 0
            var duplicateIdsCollapsed = 0
            lateinit var actualRestored: FullBackupSnapshot

            database.withTransaction {
                // 先依外鍵相依順序（子表 -> 父表）清空既有資料
                stockDividendDao.deleteAll()
                transactionDao.deleteAllSplits()
                transactionDao.deleteAll()
                recurringExpenseDao.deleteAll()
                manualRewardDao.deleteAll()
                paymentCardDao.deleteAll()
                stockHoldingDao.deleteAll()
                subcategoryDao.deleteAll()
                categoryDao.deleteAll()
                accountDao.deleteAll()

                // S10：對所有表以相同策略去重正數 ID（保留最後一筆，與 OnConflictStrategy.REPLACE 一致）
                val (dedupAccounts, dupAcc) = deduplicateByPositiveId(
                    snapshot.accounts.ifEmpty { DefaultSeedData.defaultAccounts() }
                ) { it.id }
                duplicateIdsCollapsed += dupAcc
                accountDao.insertAll(dedupAccounts)
                val insertedAccounts = accountDao.getAllOnce()
                val validAccountIds = insertedAccounts.map { it.id }.toSet()

                val (dedupCategories, dupCat) = deduplicateByPositiveId(
                    snapshot.categories.ifEmpty { DefaultSeedData.defaultCategories() }
                ) { it.id }
                duplicateIdsCollapsed += dupCat
                categoryDao.insertAll(dedupCategories)
                val insertedCategories = categoryDao.getAllOnce()
                val validCategoryIds = insertedCategories.map { it.id }.toSet()

                val (dedupSubs, dupSub) = deduplicateByPositiveId(snapshot.subcategories) { it.id }
                duplicateIdsCollapsed += dupSub
                val validSubcategories = dedupSubs.filter { it.categoryId in validCategoryIds }
                droppedSubs = dedupSubs.size - validSubcategories.size
                if (validSubcategories.isNotEmpty()) {
                    subcategoryDao.insertAll(validSubcategories)
                }
                val insertedSubcategories = subcategoryDao.getAllOnce()
                val validSubcategoryIds = insertedSubcategories.map { it.id }.toSet()

                val (dedupCards, dupCard) = deduplicateByPositiveId(snapshot.paymentCards) { it.id }
                duplicateIdsCollapsed += dupCard
                val validCards = dedupCards.filter { it.linkedAccountId in validAccountIds }
                droppedCards = dedupCards.size - validCards.size
                if (validCards.isNotEmpty()) {
                    paymentCardDao.insertAll(validCards)
                }
                val insertedCards = paymentCardDao.getAllOnce()
                val validCardIds = insertedCards.map { it.id }.toSet()

                val (dedupStocks, dupStock) = deduplicateByPositiveId(snapshot.stockHoldings) { it.id }
                duplicateIdsCollapsed += dupStock
                if (dedupStocks.isNotEmpty()) {
                    stockHoldingDao.insertAll(dedupStocks)
                }
                val insertedStocks = stockHoldingDao.getAllOnce()
                val validStockIds = insertedStocks.map { it.id }.toSet()

                val (dedupRecurring, dupRec) = deduplicateByPositiveId(snapshot.recurringExpenses) { it.id }
                duplicateIdsCollapsed += dupRec
                val validRecurring = dedupRecurring
                    .filter { it.accountId in validAccountIds }
                    .map { rec ->
                        rec.copy(
                            categoryId = rec.categoryId?.takeIf { it in validCategoryIds },
                            cardId = rec.cardId?.takeIf { it in validCardIds }
                        )
                    }
                droppedRecurring = dedupRecurring.size - validRecurring.size
                if (validRecurring.isNotEmpty()) {
                    recurringExpenseDao.insertAll(validRecurring)
                }
                val insertedRecurring = recurringExpenseDao.getAllOnce()

                val (dedupTx, dupTx) = deduplicateByPositiveId(snapshot.transactions) { it.id }
                duplicateIdsCollapsed += dupTx
                val validTransactions = dedupTx
                    .filter { tx ->
                        tx.accountId in validAccountIds &&
                            (tx.toAccountId == null || tx.toAccountId in validAccountIds)
                    }
                    .map { tx ->
                        tx.copy(
                            categoryId = tx.categoryId?.takeIf { it in validCategoryIds },
                            subcategoryId = tx.subcategoryId?.takeIf { it in validSubcategoryIds },
                            cardId = tx.cardId?.takeIf { it in validCardIds }
                        )
                    }
                droppedTransactions = dedupTx.size - validTransactions.size
                if (validTransactions.isNotEmpty()) {
                    transactionDao.insertAll(validTransactions)
                }
                val insertedTransactions = transactionDao.getAllOnce()
                val validTransactionIds = insertedTransactions.map { it.id }.toSet()

                val (dedupSplits, dupSplits) = deduplicateByPositiveId(snapshot.transactionSplits) { it.id }
                duplicateIdsCollapsed += dupSplits
                val validSplits = dedupSplits
                    .filter { split ->
                        split.parentTransactionId in validTransactionIds && split.amount > 0L
                    }
                    .map { split ->
                        val resolvedCategoryId = split.categoryId?.takeIf { it in validCategoryIds }
                        val resolvedSubcategoryId = split.subcategoryId?.takeIf { it in validSubcategoryIds }
                        val resolvedSettlementTxId = split.settlementTransactionId
                            ?.takeIf { split.isSettled && it in validTransactionIds }
                        split.copy(
                            categoryId = resolvedCategoryId,
                            subcategoryId = resolvedSubcategoryId,
                            settlementTransactionId = resolvedSettlementTxId
                        )
                    }
                droppedTransactionSplits = dedupSplits.size - validSplits.size
                if (validSplits.isNotEmpty()) {
                    transactionDao.insertSplits(validSplits)
                }
                val insertedSplits = transactionDao.getAllSplitsOnce()

                val (dedupDividends, dupDividends) = deduplicateByPositiveId(snapshot.stockDividends) { it.id }
                duplicateIdsCollapsed += dupDividends
                val validDividends = dedupDividends
                    .filter { div -> div.holdingId in validStockIds }
                    .map { div ->
                        div.copy(
                            depositAccountId = div.depositAccountId?.takeIf { it in validAccountIds },
                            recoveryTransactionId = div.recoveryTransactionId
                                ?.takeIf { div.isReceived && it in validTransactionIds }
                        )
                    }
                droppedStockDividends = dedupDividends.size - validDividends.size
                if (validDividends.isNotEmpty()) {
                    stockDividendDao.insertAll(validDividends)
                }
                val insertedDividends = stockDividendDao.getAllOnce()

                val (dedupRewards, dupRew) = deduplicateByPositiveId(snapshot.manualRewards) { it.id }
                duplicateIdsCollapsed += dupRew
                if (dedupRewards.isNotEmpty()) {
                    manualRewardDao.insertAll(dedupRewards)
                }
                val insertedRewards = manualRewardDao.getAllOnce()

                actualRestored = FullBackupSnapshot(
                    backupVersion = snapshot.backupVersion,
                    exportedAt = snapshot.exportedAt,
                    accounts = insertedAccounts,
                    categories = insertedCategories,
                    subcategories = insertedSubcategories,
                    paymentCards = insertedCards,
                    stockHoldings = insertedStocks,
                    stockDividends = insertedDividends,
                    recurringExpenses = insertedRecurring,
                    transactions = insertedTransactions,
                    transactionSplits = insertedSplits,
                    manualRewards = insertedRewards,
                    assetAllocationTarget = snapshot.assetAllocationTarget?.takeIf { it.isValid }
                )
            }
            snapshot.assetAllocationTarget?.takeIf { it.isValid }?.let { restoredTarget ->
                onRestoreAssetAllocationTarget?.invoke(restoredTarget)
            }
            onTransactionsChanged()
            RestoreBackupReport(
                restoredSnapshot = actualRestored,
                droppedSubcategories = droppedSubs,
                droppedCards = droppedCards,
                droppedRecurringExpenses = droppedRecurring,
                droppedTransactions = droppedTransactions,
                droppedTransactionSplits = droppedTransactionSplits,
                droppedStockDividends = droppedStockDividends,
                duplicateIdsCollapsed = duplicateIdsCollapsed,
                preRestoreSnapshotPath = preRestorePath
            )
        }

    suspend fun buildExportCsv(): String {
        val transactions = transactionDao.getAllWithDetailsOnce()
        val accountsWithBalance = accountDao.getAccountsWithBalanceOnce()
        val accountsById = accountsWithBalance.associateBy { it.account.id }
        val cards = paymentCardDao.getAllOnce()
        val cardsById = cards.associateBy { it.id }
        val stocks = stockHoldingDao.getAllOnce()
        val categories = categoryDao.getAllOnce()
        val categoriesById = categories.associateBy { it.id }
        val subcategoriesByCategory = subcategoryDao.getAllOnce().groupBy { it.categoryId }
        val recurringExpenses = recurringExpenseDao.getAllOnce()

        val sb = StringBuilder()
        sb.append('\uFEFF')

        // 1. 交易明細
        sb.appendLine("【交易明細】")
        sb.appendLine("日期時間,類型,分類,小分類,金額,帳戶,轉入帳戶,刷卡卡片,備註")
        transactions.forEach { item ->
            val tx = item.transaction
            val dateStr = DateAndCurrencyUtils.formatCsvDateTime(tx.timestamp)
            val typeStr = tx.type.displayName
            val categoryStr = if (tx.type == TransactionType.TRANSFER) "帳戶轉帳" else (item.category?.name ?: "未分類")
            val subcategoryStr = if (tx.type == TransactionType.TRANSFER) "" else item.subcategory?.name.orEmpty()
            val accountStr = item.account.name
            val toAccountStr = item.toAccount?.name.orEmpty()
            val cardStr = item.card?.name.orEmpty()
            val noteStr = tx.note
            sb.appendLine(
                listOf(
                    escapeCsvCell(dateStr),
                    escapeCsvCell(typeStr),
                    escapeCsvCell(categoryStr),
                    escapeCsvCell(subcategoryStr),
                    escapeCsvCell(tx.amount.toString()),
                    escapeCsvCell(accountStr),
                    escapeCsvCell(toAccountStr),
                    escapeCsvCell(cardStr),
                    escapeCsvCell(noteStr)
                ).joinToString(",")
            )
        }

        // 2. 銀行與現金帳戶
        sb.appendLine()
        sb.appendLine("【銀行與現金帳戶】")
        sb.appendLine("帳戶名稱,類型,銀行代碼,初始餘額,目前餘額,是否鎖定")
        accountsWithBalance
            .filter { it.account.type != AccountType.CREDIT_CARD }
            .forEach { item ->
                val acc = item.account
                sb.appendLine(
                    listOf(
                        escapeCsvCell(acc.name),
                        escapeCsvCell(acc.type.displayName),
                        escapeCsvCell(acc.bankCode.orEmpty()),
                        escapeCsvCell(acc.initialBalance.toString()),
                        escapeCsvCell(item.currentBalance.toString()),
                        escapeCsvCell(if (acc.isLocked) "已鎖定" else "正常")
                    ).joinToString(",")
                )
            }

        // 3. 信用卡與簽帳金融卡
        sb.appendLine()
        sb.appendLine("【信用卡與簽帳金融卡】")
        sb.appendLine("卡片名稱,卡片類型,銀行代碼,末四碼,信用額度,綁定帳戶,回饋類型,回饋比例(%),回饋名稱")
        cards.forEach { card ->
            val linkedName = accountsById[card.linkedAccountId]?.account?.name.orEmpty()
            sb.appendLine(
                listOf(
                    escapeCsvCell(card.name),
                    escapeCsvCell(card.cardType.displayName),
                    escapeCsvCell(card.bankCode.orEmpty()),
                    escapeCsvCell(card.lastFourDigits),
                    escapeCsvCell(card.creditLimit.toString()),
                    escapeCsvCell(linkedName),
                    escapeCsvCell(card.rewardType.displayName),
                    escapeCsvCell(card.rewardRatePercent.toString()),
                    escapeCsvCell(card.rewardName)
                ).joinToString(",")
            )
        }

        // 4. 股票持股（N3：改用 StockValuationCalculator 與 App 顯示一致，包含分批零股、校準值與已領配息）
        sb.appendLine()
        sb.appendLine("【股票持股】")
        sb.appendLine("代碼,報價代碼,名稱,股數,平均成本,最新現價,幣別,換算匯率,約當台幣市值")
        val valuationConfig = stockValuationConfigProvider()
        val receivedDividendsByHolding = StockDividendCalculator.sumReceivedNetDividendsByHolding(
            stockDividendDao.getAllOnce()
        )
        stocks.forEach { stock ->
            val twdValue = StockValuationCalculator.evaluate(
                holding = stock,
                config = valuationConfig,
                receivedDividendNetTwd = receivedDividendsByHolding[stock.id] ?: 0L
            ).marketValueTwd
            sb.appendLine(
                listOf(
                    escapeCsvCell(stock.symbol),
                    escapeCsvCell(stock.resolvedSymbol),
                    escapeCsvCell(stock.name),
                    escapeCsvCell(stock.shares.toString()),
                    escapeCsvCell(stock.averageCost.toString()),
                    escapeCsvCell(stock.lastPrice.toString()),
                    escapeCsvCell(stock.currency),
                    escapeCsvCell(stock.exchangeRateToTwd.toString()),
                    escapeCsvCell(twdValue.toString())
                ).joinToString(",")
            )
        }

        // 5. 收支分類與小分類
        sb.appendLine()
        sb.appendLine("【收支分類與小分類】")
        sb.appendLine("收支類型,大分類,小分類列表,生活費分類")
        categories.forEach { cat ->
            val subs = subcategoriesByCategory[cat.id].orEmpty().joinToString(" / ") { it.name }
            sb.appendLine(
                listOf(
                    escapeCsvCell(cat.type.displayName),
                    escapeCsvCell(cat.name),
                    escapeCsvCell(subs),
                    escapeCsvCell(if (cat.isLivingAllowance) "是" else "否")
                ).joinToString(",")
            )
        }

        // 6. 固定開支與訂閱
        sb.appendLine()
        sb.appendLine("【固定開支與訂閱】")
        sb.appendLine("項目名稱,金額,每月扣款日,扣款帳戶,刷卡卡片,分類,狀態,自動入帳,備註")
        recurringExpenses.forEach { rec ->
            val accName = accountsById[rec.accountId]?.account?.name.orEmpty()
            val cardName = rec.cardId?.let { cardsById[it]?.name }.orEmpty()
            val catName = rec.categoryId?.let { categoriesById[it]?.name }.orEmpty()
            sb.appendLine(
                listOf(
                    escapeCsvCell(rec.name),
                    escapeCsvCell(rec.amount.toString()),
                    escapeCsvCell("${rec.billingDay}日"),
                    escapeCsvCell(accName),
                    escapeCsvCell(cardName),
                    escapeCsvCell(catName),
                    escapeCsvCell(if (rec.isActive) "啟用" else "暫停"),
                    escapeCsvCell(if (rec.autoRecord) "是" else "否"),
                    escapeCsvCell(rec.note)
                ).joinToString(",")
            )
        }

        return sb.toString()
    }

    suspend fun resetAllData() {
        database.withTransaction {
            stockDividendDao.deleteAll()
            transactionDao.deleteAllSplits()
            transactionDao.deleteAll()
            recurringExpenseDao.deleteAll()
            manualRewardDao.deleteAll()
            paymentCardDao.deleteAll()
            stockHoldingDao.deleteAll()
            accountDao.deleteAll()
            subcategoryDao.deleteAll()
            categoryDao.deleteAll()
            accountDao.insertAll(DefaultSeedData.defaultAccounts())
            categoryDao.insertAll(DefaultSeedData.defaultCategories())
            seedDefaultSubcategoriesIfEmpty()
        }
        // P2：重置所有資料時同步永久刪除所有還原前安全快照
        clearPreRestoreSnapshots?.invoke()
        onTransactionsChanged()
    }

    companion object {
        private val PURE_NUMBER_REGEX = Regex("^-?\\d+(?:\\.\\d+)?$")

        private fun <T> deduplicateByPositiveId(
            items: List<T>,
            idSelector: (T) -> Long
        ): Pair<List<T>, Int> {
            val result = ArrayList<T>(items.size)
            val indexById = HashMap<Long, Int>()
            var collapsed = 0
            items.forEach { item ->
                val id = idSelector(item)
                if (id > 0L) {
                    val prevIndex = indexById[id]
                    if (prevIndex != null) {
                        result[prevIndex] = item
                        collapsed += 1
                    } else {
                        indexById[id] = result.size
                        result.add(item)
                    }
                } else {
                    result.add(item)
                }
            }
            return result to collapsed
        }

        /**
         * S5：對所有欄位啟用試算表公式注入中和（`=`、`+`、`-`、`@`、`\t`、`\r`），
         * 僅純數值字面量（例如 `-500` 或 `91.3`）豁免以免破壞負數餘額的數值格式。
         */
        internal fun escapeCsvCell(value: String, neutralizeFormula: Boolean = true): String {
            val safeValue = if (neutralizeFormula && isFormulaTrigger(value)) {
                "'$value"
            } else {
                value
            }
            val needsQuotes = safeValue.contains(',') ||
                safeValue.contains('"') ||
                safeValue.contains('\n') ||
                safeValue.contains('\r')
            return if (needsQuotes) {
                "\"${safeValue.replace("\"", "\"\"")}\""
            } else {
                safeValue
            }
        }

        private fun isFormulaTrigger(value: String): Boolean {
            if (value.isEmpty()) return false
            if (PURE_NUMBER_REGEX.matches(value)) return false
            val firstNonSpace = value.firstOrNull { it != ' ' } ?: return false
            return firstNonSpace == '=' ||
                firstNonSpace == '+' ||
                firstNonSpace == '-' ||
                firstNonSpace == '@' ||
                value[0] == '\t' ||
                value[0] == '\r'
        }
    }
}
