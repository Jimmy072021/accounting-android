package com.example.accounting.data.repository

import androidx.room.withTransaction
import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.DefaultSeedData
import com.example.accounting.data.local.TransactionType
import com.example.accounting.domain.util.DateAndCurrencyUtils
import kotlin.math.roundToLong

/**
 * 負責完整 JSON 備份／還原、完整 CSV 報表匯出與資料庫重置，由 [AccountingRepository] 委派呼叫。
 */
internal class AccountingBackupAndExportHelper(
    private val database: AccountingDatabase,
    private val seedDefaultSubcategoriesIfEmpty: suspend () -> Unit,
    private val onTransactionsChanged: () -> Unit
) {
    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val subcategoryDao = database.subcategoryDao()
    private val transactionDao = database.transactionDao()
    private val stockHoldingDao = database.stockHoldingDao()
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
                recurringExpenses = recurringExpenseDao.getAllOnce(),
                transactions = transactionDao.getAllOnce(),
                manualRewards = manualRewardDao.getAllOnce()
            )
        }
        return FullBackupSerializer.encode(snapshot)
    }

    fun parseFullBackupJson(rawJson: String): Result<FullBackupSnapshot> =
        FullBackupSerializer.decode(rawJson)

    suspend fun restoreFromFullBackup(snapshot: FullBackupSnapshot): Result<FullBackupSnapshot> = runCatching {
        require(snapshot.accounts.isNotEmpty() || snapshot.categories.isNotEmpty()) {
            "備份檔中沒有有效的帳戶或分類資料，無法還原"
        }

        database.withTransaction {
            // 先依外鍵相依順序（子表 -> 父表）清空既有資料
            transactionDao.deleteAll()
            recurringExpenseDao.deleteAll()
            manualRewardDao.deleteAll()
            paymentCardDao.deleteAll()
            stockHoldingDao.deleteAll()
            subcategoryDao.deleteAll()
            categoryDao.deleteAll()
            accountDao.deleteAll()

            // 再依父表 -> 子表順序還原，並驗證外鍵參照完整性
            val accountsToInsert = snapshot.accounts.ifEmpty { DefaultSeedData.defaultAccounts() }
            accountDao.insertAll(accountsToInsert)
            val validAccountIds = accountDao.getAllOnce().map { it.id }.toSet()

            val categoriesToInsert = snapshot.categories.ifEmpty { DefaultSeedData.defaultCategories() }
            categoryDao.insertAll(categoriesToInsert)
            val validCategoryIds = categoryDao.getAllOnce().map { it.id }.toSet()

            val validSubcategories = snapshot.subcategories.filter { it.categoryId in validCategoryIds }
            if (validSubcategories.isNotEmpty()) {
                subcategoryDao.insertAll(validSubcategories)
            }
            val validSubcategoryIds = subcategoryDao.getAllOnce().map { it.id }.toSet()

            val validCards = snapshot.paymentCards.filter { it.linkedAccountId in validAccountIds }
            if (validCards.isNotEmpty()) {
                paymentCardDao.insertAll(validCards)
            }
            val validCardIds = paymentCardDao.getAllOnce().map { it.id }.toSet()

            if (snapshot.stockHoldings.isNotEmpty()) {
                stockHoldingDao.insertAll(snapshot.stockHoldings)
            }

            val validRecurring = snapshot.recurringExpenses
                .filter { it.accountId in validAccountIds }
                .map { rec ->
                    rec.copy(
                        categoryId = rec.categoryId?.takeIf { it in validCategoryIds },
                        cardId = rec.cardId?.takeIf { it in validCardIds }
                    )
                }
            if (validRecurring.isNotEmpty()) {
                recurringExpenseDao.insertAll(validRecurring)
            }

            val validTransactions = snapshot.transactions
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
            if (validTransactions.isNotEmpty()) {
                transactionDao.insertAll(validTransactions)
            }

            if (snapshot.manualRewards.isNotEmpty()) {
                manualRewardDao.insertAll(snapshot.manualRewards)
            }
        }
        onTransactionsChanged()
        snapshot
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
                    escapeCsvCell(tx.amount.toString(), neutralizeFormula = false),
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
                        escapeCsvCell(acc.bankCode.orEmpty(), neutralizeFormula = false),
                        escapeCsvCell(acc.initialBalance.toString(), neutralizeFormula = false),
                        escapeCsvCell(item.currentBalance.toString(), neutralizeFormula = false),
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
                    escapeCsvCell(card.bankCode.orEmpty(), neutralizeFormula = false),
                    escapeCsvCell(card.lastFourDigits, neutralizeFormula = false),
                    escapeCsvCell(card.creditLimit.toString(), neutralizeFormula = false),
                    escapeCsvCell(linkedName),
                    escapeCsvCell(card.rewardType.displayName),
                    escapeCsvCell(card.rewardRatePercent.toString(), neutralizeFormula = false),
                    escapeCsvCell(card.rewardName)
                ).joinToString(",")
            )
        }

        // 4. 股票持股
        sb.appendLine()
        sb.appendLine("【股票持股】")
        sb.appendLine("代碼,報價代碼,名稱,股數,平均成本,最新現價,幣別,換算匯率,約當台幣市值")
        stocks.forEach { stock ->
            val twdValue = (stock.shares * stock.lastPrice * stock.exchangeRateToTwd).roundToLong()
            sb.appendLine(
                listOf(
                    escapeCsvCell(stock.symbol, neutralizeFormula = false),
                    escapeCsvCell(stock.resolvedSymbol, neutralizeFormula = false),
                    escapeCsvCell(stock.name),
                    escapeCsvCell(stock.shares.toString(), neutralizeFormula = false),
                    escapeCsvCell(stock.averageCost.toString(), neutralizeFormula = false),
                    escapeCsvCell(stock.lastPrice.toString(), neutralizeFormula = false),
                    escapeCsvCell(stock.currency),
                    escapeCsvCell(stock.exchangeRateToTwd.toString(), neutralizeFormula = false),
                    escapeCsvCell(twdValue.toString(), neutralizeFormula = false)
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
                    escapeCsvCell(rec.amount.toString(), neutralizeFormula = false),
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
        onTransactionsChanged()
    }

    companion object {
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
