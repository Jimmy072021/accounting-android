package com.example.accounting.data.repository

import androidx.room.withTransaction
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.DefaultSeedData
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
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.DiscountSavingsSummary
import com.example.accounting.data.local.model.MonthlyAggregate
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.RecurringExpenseWithDetails
import com.example.accounting.data.local.model.ReimbursableSplitWithParent
import com.example.accounting.data.local.model.SubcategoryExpenseSummary
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.data.remote.StockPriceService
import com.example.accounting.data.remote.StockQuote
import com.example.accounting.domain.calculator.AssetAllocationTarget
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

class AccountingRepository(
    private val database: AccountingDatabase,
    private val stockPriceService: StockPriceService = StockPriceService(),
    private val onTransactionsChanged: () -> Unit = {},
    private val savePreRestoreSnapshot: (suspend (String) -> String?)? = null,
    private val clearPreRestoreSnapshots: (suspend () -> Unit)? = null,
    stockValuationConfigProvider: () -> StockValuationConfig = { StockValuationConfig.DEFAULT },
    assetAllocationTargetProvider: () -> AssetAllocationTarget = { AssetAllocationTarget.DEFAULT },
    onRestoreAssetAllocationTarget: ((AssetAllocationTarget) -> Unit)? = null
) {
    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val subcategoryDao = database.subcategoryDao()
    private val transactionDao = database.transactionDao()
    private val stockDividendDao = database.stockDividendDao()
    private val paymentCardDao = database.paymentCardDao()
    private val recurringExpenseDao = database.recurringExpenseDao()
    private val accountSyncMutex = Mutex()

    /** N1：本行程是否已完成過一次全量舊版資料掃描，完成後自動同步不再重複掃描全部交易 */
    @Volatile
    private var legacyRepairScanCompleted = false

    /**
     * A5：移除舊版 ledgerRevision + flatMapLatest 的手動刷新機制。
     * Room 的 Flow 查詢會自動追蹤所有引用資料表（含子查詢）並在寫入後重新發送，
     * 此處僅負責通知桌面小工具等 Room 以外的觀察者。
     */
    private fun notifyLedgerDataChanged() {
        onTransactionsChanged()
    }

    /** 已由 Application 的一次性修復旗標確認完成時呼叫，避免每次進入帳戶頁都全量掃描 */
    fun markLegacyRepairScanCompleted() {
        legacyRepairScanCompleted = true
    }

    private val categoryHelper = CategoryRepositoryHelper(
        database = database,
        notifyLedgerDataChanged = ::notifyLedgerDataChanged
    )

    private val backupAndExportHelper = AccountingBackupAndExportHelper(
        database = database,
        seedDefaultSubcategoriesIfEmpty = ::seedDefaultSubcategoriesIfEmpty,
        onTransactionsChanged = ::notifyLedgerDataChanged,
        savePreRestoreSnapshot = savePreRestoreSnapshot,
        clearPreRestoreSnapshots = clearPreRestoreSnapshots,
        stockValuationConfigProvider = stockValuationConfigProvider,
        assetAllocationTargetProvider = assetAllocationTargetProvider,
        onRestoreAssetAllocationTarget = onRestoreAssetAllocationTarget
    )

    private val paymentCardHelper = PaymentCardRepositoryHelper(
        database = database,
        deleteAccountTransactionsSafely = ::deleteAccountTransactionsSafely,
        saveCreditCardBillTransfer = { fromAccountId, toAccountId, amount, note ->
            saveTransaction(
                type = TransactionType.TRANSFER,
                amount = amount,
                accountId = fromAccountId,
                toAccountId = toAccountId,
                categoryId = null,
                cardId = null,
                timestamp = System.currentTimeMillis(),
                note = note
            )
        },
        onLedgerDataChanged = ::notifyLedgerDataChanged
    )

    private val stockHoldingHelper = StockHoldingRepositoryHelper(
        database = database,
        stockPriceService = stockPriceService,
        onLedgerDataChanged = ::notifyLedgerDataChanged,
        stockValuationConfigProvider = stockValuationConfigProvider
    )

    private val stockDividendHelper = StockDividendRepositoryHelper(
        database = database,
        onLedgerDataChanged = ::notifyLedgerDataChanged
    )

    private val recurringExpenseHelper = RecurringExpenseRepositoryHelper(
        database = database,
        onLedgerDataChanged = ::notifyLedgerDataChanged
    )

    suspend fun ensureSeeded() {
        // 啟動效能最佳化：先以輕量唯讀查詢確認是否已完成初始資料建立，避免每次冷啟動搶佔 SQLite 獨占寫入鎖
        val alreadySeeded = accountDao.count() > 0 &&
            categoryDao.count() > 0 &&
            subcategoryDao.count() > 0 &&
            categoryDao.findByTypeAndName(CategoryType.EXPENSE, DefaultSeedData.RECONCILE_CATEGORY_NAME) != null &&
            categoryDao.findByTypeAndName(CategoryType.INCOME, DefaultSeedData.RECONCILE_CATEGORY_NAME) != null
        if (alreadySeeded) return

        database.withTransaction {
            if (accountDao.count() == 0) {
                accountDao.insertAll(DefaultSeedData.defaultAccounts())
            }
            if (categoryDao.count() == 0) {
                categoryDao.insertAll(DefaultSeedData.defaultCategories())
            } else {
                ensureReconcileCategoriesSeeded()
            }
            seedDefaultSubcategoriesIfEmpty()
        }
    }

    private suspend fun ensureReconcileCategoriesSeeded() {
        if (categoryDao.findByTypeAndName(CategoryType.EXPENSE, DefaultSeedData.RECONCILE_CATEGORY_NAME) == null) {
            categoryDao.insertAll(listOf(DefaultSeedData.reconcileExpenseCategory()))
        }
        if (categoryDao.findByTypeAndName(CategoryType.INCOME, DefaultSeedData.RECONCILE_CATEGORY_NAME) == null) {
            categoryDao.insertAll(listOf(DefaultSeedData.reconcileIncomeCategory()))
        }
    }

    private suspend fun seedDefaultSubcategoriesIfEmpty() {
        if (subcategoryDao.count() > 0) return
        val defaultsByCategoryName = DefaultSeedData.defaultSubcategoryNamesByExpenseCategory()
        val expenseCategories = categoryDao.getAllOnce().filter { it.type == CategoryType.EXPENSE }
        val toInsert = buildList {
            expenseCategories.forEach { category ->
                val subNames = defaultsByCategoryName[category.name].orEmpty()
                subNames.forEachIndexed { idx, subName ->
                    add(
                        SubcategoryEntity(
                            categoryId = category.id,
                            name = subName,
                            sortOrder = idx
                        )
                    )
                }
            }
        }
        if (toInsert.isNotEmpty()) {
            subcategoryDao.insertAll(toInsert)
        }
    }

    // ===== Accounts =====

    fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>> =
        accountDao.observeAccountsWithBalance()
            .catch { emit(emptyList()) }

    /**
     * 自動檢查並修正舊版本可能殘留的交易欄位不一致（例如簽帳卡／信用卡綁定帳戶變更、
     * 舊版轉帳殘留點數折抵、非轉帳紀錄殘留轉入帳戶或 timestamp 與 yearMonth 不一致），
     * 餘額本身由 Room 即時 SQL 計算，無需手動重算。
     *
     * N1：全量掃描每個行程最多自動執行一次（或使用者按「立即更新」時 [forceFullScan]），
     * 且只有實際修正資料時才通知小工具刷新。
     */
    suspend fun syncAccountBalancesAndRepairLegacyData(
        forceFullScan: Boolean = false
    ): Result<AccountSyncReport> = runCatchingCancellable {
        accountSyncMutex.withLock {
            val now = System.currentTimeMillis()
            var repairedCount = 0
            var regularAccountCount = 0
            var totalTxCount = 0
            val shouldScan = forceFullScan || !legacyRepairScanCompleted

            database.withTransaction {
                if (shouldScan) {
                    val allAccounts = accountDao.getAllOnce()
                    val validAccountIds = allAccounts.map { it.id }.toSet()
                    val cardsById = paymentCardDao.getAllOnce().associateBy { it.id }
                    val allTransactions = transactionDao.getAllOnce()

                    allTransactions.forEach { tx ->
                        val normalized = normalizeLegacyTransaction(
                            tx = tx,
                            validAccountIds = validAccountIds,
                            cardsById = cardsById,
                            now = now
                        )
                        if (normalized != null) {
                            transactionDao.update(normalized)
                            repairedCount += 1
                        }
                    }
                    totalTxCount = allTransactions.size
                }

                val freshAccounts = accountDao.getAccountsWithBalanceOnce()
                regularAccountCount = freshAccounts.count { it.account.type != AccountType.CREDIT_CARD }
            }

            if (shouldScan) {
                legacyRepairScanCompleted = true
            }
            if (repairedCount > 0) {
                notifyLedgerDataChanged()
            }

            AccountSyncReport(
                regularAccountCount = regularAccountCount,
                totalTransactionCount = totalTxCount,
                repairedLegacyTransactions = repairedCount,
                syncedAt = now
            )
        }
    }

    suspend fun addAccount(
        name: String,
        type: AccountType,
        bankCode: String? = null,
        initialBalance: Long,
        iconKey: String,
        colorHex: Long,
        isLocked: Boolean = false
    ): Result<Long> = runCatchingCancellable {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "帳戶名稱不可為空" }
        val existingCount = accountDao.count()
        val insertedId = accountDao.insert(
            AccountEntity(
                name = trimmed,
                type = type,
                bankCode = bankCode?.trim()?.takeIf { it.isNotEmpty() },
                initialBalance = initialBalance,
                iconKey = iconKey,
                colorHex = colorHex,
                isLocked = isLocked,
                sortOrder = existingCount
            )
        )
        notifyLedgerDataChanged()
        insertedId
    }

    suspend fun updateAccount(account: AccountEntity): Result<Unit> = runCatchingCancellable {
        val trimmed = account.name.trim()
        require(trimmed.isNotEmpty()) { "帳戶名稱不可為空" }
        accountDao.update(
            account.copy(
                name = trimmed,
                bankCode = account.bankCode?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
        notifyLedgerDataChanged()
    }

    suspend fun toggleAccountLocked(account: AccountEntity): Result<Boolean> = runCatchingCancellable {
        val nextLocked = !account.isLocked
        accountDao.update(account.copy(isLocked = nextLocked))
        notifyLedgerDataChanged()
        nextLocked
    }

    suspend fun deleteAccount(account: AccountEntity, deleteRelatedTransactions: Boolean): Result<Unit> =
        runCatchingCancellable {
            database.withTransaction {
                if (account.type != AccountType.CREDIT_CARD) {
                    val regularAccounts = accountDao.countNonCreditCardAccounts()
                    require(regularAccounts > 1) { "至少需保留一個一般帳戶" }
                }

                val linkedCards = paymentCardDao.countByLinkedAccountId(account.id)
                require(linkedCards == 0) { "此帳戶尚有 $linkedCards 張簽帳金融卡綁定，請先修改卡片綁定或刪除卡片" }

                val linkedRecurring = recurringExpenseDao.countByAccountId(account.id)
                require(linkedRecurring == 0) { "此帳戶尚有 $linkedRecurring 筆固定開支綁定，請先修改扣款帳戶或刪除該項目" }

                val txCount = accountDao.countTransactionsForAccount(account.id)
                if (txCount > 0 && !deleteRelatedTransactions) {
                    throw IllegalStateException("此帳戶尚有 $txCount 筆交易紀錄，請先確認是否一併刪除")
                }
                if (txCount > 0) {
                    deleteAccountTransactionsSafely(account)
                }
                accountDao.delete(account)
            }
            notifyLedgerDataChanged()
        }

    /**
     * 安全清除被刪除帳戶的交易紀錄：
     * 涉及其他留存帳戶的轉帳不會被直接刪除（避免破壞對方帳戶餘額），
     * 而是改為留存帳戶的單邊收入或支出並註記原轉帳來源／去向；僅刪除專屬於被刪帳戶的紀錄。
     */
    private suspend fun deleteAccountTransactionsSafely(deletedAccount: AccountEntity) {
        val transfers = transactionDao.getTransfersInvolvingAccountOnce(deletedAccount.id)
        if (transfers.isNotEmpty()) {
            val fallbackExpenseCatId = categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)?.id
            val fallbackIncomeCatId = categoryDao.getFallbackOtherCategory(CategoryType.INCOME)?.id
            val now = System.currentTimeMillis()
            transfers.forEach { tx ->
                when {
                    tx.accountId != deletedAccount.id && tx.toAccountId == deletedAccount.id -> {
                        val suffix = "原轉至已刪除帳戶：${deletedAccount.name}"
                        val updatedNote = if (tx.note.isBlank()) suffix else "${tx.note}（$suffix）"
                        transactionDao.update(
                            tx.copy(
                                type = TransactionType.EXPENSE,
                                toAccountId = null,
                                categoryId = fallbackExpenseCatId,
                                subcategoryId = null,
                                cardId = null,
                                isRewardEligible = true,
                                note = updatedNote,
                                updatedAt = now
                            )
                        )
                    }

                    tx.accountId == deletedAccount.id && tx.toAccountId != null && tx.toAccountId != deletedAccount.id -> {
                        val suffix = "原由已刪除帳戶轉入：${deletedAccount.name}"
                        val updatedNote = if (tx.note.isBlank()) suffix else "${tx.note}（$suffix）"
                        transactionDao.update(
                            tx.copy(
                                type = TransactionType.INCOME,
                                accountId = tx.toAccountId,
                                toAccountId = null,
                                categoryId = fallbackIncomeCatId,
                                subcategoryId = null,
                                cardId = null,
                                isRewardEligible = true,
                                note = updatedNote,
                                updatedAt = now
                            )
                        )
                    }
                }
            }
        }
        transactionDao.deleteByAccountId(deletedAccount.id)
    }

    suspend fun reconcileAccountBalance(
        accountId: Long,
        targetBalance: Long,
        mode: ReconcileMode,
        note: String = ""
    ): Result<ReconcilePlan> = runCatchingCancellable {
        val resultPlan = database.withTransaction {
            val fresh = accountDao.getAccountsWithBalanceOnce()
                .firstOrNull { it.account.id == accountId }
                ?: throw IllegalArgumentException("找不到指定的帳戶")

            val account = fresh.account
            require(!account.isLocked) { "「${account.name}」已鎖定，請先解鎖再進行餘額打平" }
            require(account.type != AccountType.CREDIT_CARD) { "信用卡帳戶請使用繳卡費功能調整" }

            val plan = calculateReconcilePlan(
                currentBalance = fresh.currentBalance,
                targetBalance = targetBalance
            )
            require(!plan.isBalanced) { "帳面餘額與實際金額已一致，無需打平" }

            when (mode) {
                ReconcileMode.RECORD_TRANSACTION -> {
                    val txType = plan.adjustmentType
                        ?: throw IllegalStateException("無法判斷打平收支類型")
                    val catType = if (txType == TransactionType.INCOME) {
                        CategoryType.INCOME
                    } else {
                        CategoryType.EXPENSE
                    }
                    ensureReconcileCategoriesSeeded()
                    val reconcileCat = categoryDao.findByTypeAndName(
                        catType,
                        DefaultSeedData.RECONCILE_CATEGORY_NAME
                    ) ?: categoryDao.getFallbackOtherCategory(catType)
                        ?: categoryDao.getAllOnce().firstOrNull { it.type == catType }

                    val diffPrefix = if (plan.difference > 0L) {
                        "餘額打平（多出 ${DateAndCurrencyUtils.formatAmount(plan.absoluteDiff, false)}）"
                    } else {
                        "餘額打平（短少 ${DateAndCurrencyUtils.formatAmount(plan.absoluteDiff, false)}）"
                    }
                    val trimmedNote = note.trim()
                    val finalNote = if (trimmedNote.isEmpty()) diffPrefix else "$diffPrefix · $trimmedNote"

                    val now = System.currentTimeMillis()
                    val ymInt = DateAndCurrencyUtils.currentYearMonth().toYearMonthInt()

                    transactionDao.insert(
                        TransactionEntity(
                            type = txType,
                            amount = plan.absoluteDiff,
                            accountId = account.id,
                            toAccountId = null,
                            categoryId = reconcileCat?.id,
                            subcategoryId = null,
                            cardId = null,
                            timestamp = now,
                            yearMonth = ymInt,
                            note = finalNote,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }

                ReconcileMode.ADJUST_INITIAL_BALANCE -> {
                    accountDao.update(
                        account.copy(initialBalance = account.initialBalance + plan.difference)
                    )
                }
            }
            plan
        }
        notifyLedgerDataChanged()
        resultPlan
    }

    // ===== Payment Cards（委派至 PaymentCardRepositoryHelper） =====

    fun observeCardsWithStats(currentYearMonth: Int): Flow<List<PaymentCardWithStats>> =
        paymentCardHelper.observeCardsWithStats(currentYearMonth)

    fun observeDiscountSavings(currentYearMonth: Int): Flow<DiscountSavingsSummary> =
        paymentCardHelper.observeDiscountSavings(currentYearMonth)

    fun observeManualRewards(): Flow<List<ManualRewardEntity>> =
        paymentCardHelper.observeManualRewards()

    suspend fun saveManualReward(
        id: Long = 0L,
        rewardType: CardRewardType,
        rewardName: String,
        amount: Long,
        timestamp: Long = System.currentTimeMillis(),
        note: String = "",
        createdAt: Long = System.currentTimeMillis()
    ): Result<Long> = paymentCardHelper.saveManualReward(
        id = id,
        rewardType = rewardType,
        rewardName = rewardName,
        amount = amount,
        timestamp = timestamp,
        note = note,
        createdAt = createdAt
    )

    suspend fun deleteManualReward(entry: ManualRewardEntity): Result<Unit> =
        paymentCardHelper.deleteManualReward(entry)

    fun observeTransactionsByCard(card: PaymentCardEntity): Flow<List<TransactionWithDetails>> =
        paymentCardHelper.observeTransactionsByCard(card)

    suspend fun addPaymentCard(
        name: String,
        cardType: CardType,
        bankCode: String? = null,
        lastFourDigits: String = "",
        linkedAccountId: Long? = null,
        creditLimit: Long = 0L,
        colorHex: Long = 0xFF7B92A4,
        rewardType: CardRewardType = CardRewardType.NONE,
        rewardRatePercent: Double = 0.0,
        rewardName: String = "",
        rewardCalcMode: CardRewardCalcMode = CardRewardCalcMode.PERCENTAGE,
        rewardSpendUnit: Long = 0L,
        rewardUnitsPerSpend: Double = 1.0,
        rewardMinTxAmount: Long = 0L,
        rewardMinMonthlySpend: Long = 0L,
        rewardThresholdMode: CardRewardThresholdMode = CardRewardThresholdMode.FULL_WHEN_MET,
        rewardBasis: CardRewardBasis = CardRewardBasis.MONTHLY_TOTAL,
        rewardRounding: CardRewardRounding = CardRewardRounding.ROUND
    ): Result<Long> = paymentCardHelper.addPaymentCard(
        name = name,
        cardType = cardType,
        bankCode = bankCode,
        lastFourDigits = lastFourDigits,
        linkedAccountId = linkedAccountId,
        creditLimit = creditLimit,
        colorHex = colorHex,
        rewardType = rewardType,
        rewardRatePercent = rewardRatePercent,
        rewardName = rewardName,
        rewardCalcMode = rewardCalcMode,
        rewardSpendUnit = rewardSpendUnit,
        rewardUnitsPerSpend = rewardUnitsPerSpend,
        rewardMinTxAmount = rewardMinTxAmount,
        rewardMinMonthlySpend = rewardMinMonthlySpend,
        rewardThresholdMode = rewardThresholdMode,
        rewardBasis = rewardBasis,
        rewardRounding = rewardRounding
    )

    suspend fun updatePaymentCard(
        card: PaymentCardEntity,
        name: String,
        bankCode: String?,
        lastFourDigits: String,
        linkedAccountId: Long,
        creditLimit: Long,
        colorHex: Long,
        rewardType: CardRewardType = card.rewardType,
        rewardRatePercent: Double = card.rewardRatePercent,
        rewardName: String = card.rewardName,
        rewardCalcMode: CardRewardCalcMode = card.rewardCalcMode,
        rewardSpendUnit: Long = card.rewardSpendUnit,
        rewardUnitsPerSpend: Double = card.rewardUnitsPerSpend,
        rewardMinTxAmount: Long = card.rewardMinTxAmount,
        rewardMinMonthlySpend: Long = card.rewardMinMonthlySpend,
        rewardThresholdMode: CardRewardThresholdMode = card.rewardThresholdMode,
        rewardBasis: CardRewardBasis = card.rewardBasis,
        rewardRounding: CardRewardRounding = card.rewardRounding
    ): Result<Unit> = paymentCardHelper.updatePaymentCard(
        card = card,
        name = name,
        bankCode = bankCode,
        lastFourDigits = lastFourDigits,
        linkedAccountId = linkedAccountId,
        creditLimit = creditLimit,
        colorHex = colorHex,
        rewardType = rewardType,
        rewardRatePercent = rewardRatePercent,
        rewardName = rewardName,
        rewardCalcMode = rewardCalcMode,
        rewardSpendUnit = rewardSpendUnit,
        rewardUnitsPerSpend = rewardUnitsPerSpend,
        rewardMinTxAmount = rewardMinTxAmount,
        rewardMinMonthlySpend = rewardMinMonthlySpend,
        rewardThresholdMode = rewardThresholdMode,
        rewardBasis = rewardBasis,
        rewardRounding = rewardRounding
    )

    suspend fun deletePaymentCard(
        card: PaymentCardEntity,
        deleteRelatedTransactions: Boolean
    ): Result<Unit> = paymentCardHelper.deletePaymentCard(card, deleteRelatedTransactions)

    suspend fun payCreditCardBill(
        card: PaymentCardEntity,
        fromAccountId: Long,
        amount: Long,
        note: String = ""
    ): Result<Long> = paymentCardHelper.payCreditCardBill(card, fromAccountId, amount, note)

    // ===== Stock Holdings（委派至 StockHoldingRepositoryHelper） =====

    fun observeStockHoldings(): Flow<List<StockHoldingEntity>> =
        stockHoldingHelper.observeStockHoldings()

    suspend fun getStockPortfolioSummaryOnce(): StockPortfolioSummary =
        stockHoldingHelper.getStockPortfolioSummaryOnce()

    suspend fun lookupStockQuote(symbolInput: String): Result<StockQuote> =
        stockHoldingHelper.lookupStockQuote(symbolInput)

    data class StockOcrImportRequest(
        val symbol: String,
        val name: String,
        val shares: Double,
        val price: Double? = null,
        val averageCost: Double? = null,
        val totalCostTwd: Long? = null,
        val marketValueTwd: Long? = null,
        val unrealizedPnlTwd: Long? = null
    )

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
    ): Result<StockHoldingEntity> = stockHoldingHelper.saveStockHolding(
        id = id,
        symbolInput = symbolInput,
        customName = customName,
        shares = shares,
        averageCost = averageCost,
        marketValueAdjustmentTwd = marketValueAdjustmentTwd,
        pnlAdjustmentTwd = pnlAdjustmentTwd,
        lotSharesSpec = lotSharesSpec,
        custodianBank = custodianBank,
        dividendFrequency = dividendFrequency,
        assetClassOverride = assetClassOverride,
        preserveExistingMetadataWhenNull = preserveExistingMetadataWhenNull,
        prefetchedQuote = prefetchedQuote
    )

    suspend fun importRecognizedStocks(
        items: List<StockOcrImportRequest>,
        applyBrokerageCalibration: Boolean
    ): Result<Pair<Int, Int>> = stockHoldingHelper.importRecognizedStocks(items, applyBrokerageCalibration)

    suspend fun deleteStockHolding(holding: StockHoldingEntity): Result<Unit> =
        stockHoldingHelper.deleteStockHolding(holding)

    suspend fun refreshSingleStockPrice(holding: StockHoldingEntity): Result<StockHoldingEntity> =
        stockHoldingHelper.refreshSingleStockPrice(holding)

    suspend fun refreshAllStockPrices(): Result<Pair<Int, Int>> =
        stockHoldingHelper.refreshAllStockPrices()

    suspend fun refreshAllStockPricesIfStale(
        staleThresholdMs: Long = 5 * 60 * 1000L
    ): Result<Pair<Int, Int>> = stockHoldingHelper.refreshAllStockPricesIfStale(staleThresholdMs)

    // ===== Stock Dividends（委派至 StockDividendRepositoryHelper） =====

    fun observeAllStockDividends(): Flow<List<StockDividendEntity>> =
        stockDividendHelper.observeAllDividends()

    fun observeStockDividendsByHolding(holdingId: Long): Flow<List<StockDividendEntity>> =
        stockDividendHelper.observeDividendsByHolding(holdingId)

    suspend fun getAllStockDividendsOnce(): List<StockDividendEntity> =
        stockDividendHelper.getAllDividendsOnce()

    suspend fun saveStockDividend(
        id: Long = 0L,
        holdingId: Long,
        exDividendDate: Long,
        paymentDate: Long? = null,
        sharesHeldAtExDate: Long,
        dividendPerShare: Double,
        grossAmountOverride: Long? = null,
        remittanceFee: Long = 0L,
        healthInsuranceFee: Long = 0L,
        depositAccountId: Long? = null,
        note: String = ""
    ): Result<StockDividendEntity> = stockDividendHelper.saveStockDividend(
        id = id,
        holdingId = holdingId,
        exDividendDate = exDividendDate,
        paymentDate = paymentDate,
        sharesHeldAtExDate = sharesHeldAtExDate,
        dividendPerShare = dividendPerShare,
        grossAmountOverride = grossAmountOverride,
        remittanceFee = remittanceFee,
        healthInsuranceFee = healthInsuranceFee,
        depositAccountId = depositAccountId,
        note = note
    )

    suspend fun deleteStockDividend(dividend: StockDividendEntity): Result<Unit> =
        stockDividendHelper.deleteStockDividend(dividend)

    suspend fun markDividendReceived(
        dividendId: Long,
        depositAccountId: Long? = null,
        remittanceFee: Long = 0L,
        healthInsuranceFee: Long = 0L,
        grossAmountOverride: Long? = null,
        paymentDate: Long? = null,
        createIncomeTransaction: Boolean = true,
        note: String = ""
    ): Result<DividendReceiveResult> = stockDividendHelper.markDividendReceived(
        dividendId = dividendId,
        depositAccountId = depositAccountId,
        remittanceFee = remittanceFee,
        healthInsuranceFee = healthInsuranceFee,
        grossAmountOverride = grossAmountOverride,
        paymentDate = paymentDate,
        createIncomeTransaction = createIncomeTransaction,
        note = note
    )

    suspend fun unmarkDividendReceived(
        dividendId: Long,
        deleteIncomeTransaction: Boolean = true
    ): Result<Unit> = stockDividendHelper.unmarkDividendReceived(
        dividendId = dividendId,
        deleteIncomeTransaction = deleteIncomeTransaction
    )

    suspend fun reinvestDividend(
        dividendId: Long,
        reinvestedShares: Long,
        reinvestTotalCostOriginal: Double? = null
    ): Result<DividendReinvestResult> = stockDividendHelper.reinvestDividend(
        dividendId = dividendId,
        reinvestedShares = reinvestedShares,
        reinvestTotalCostOriginal = reinvestTotalCostOriginal
    )

    // ===== Categories =====

    fun observeCategories(type: CategoryType): Flow<List<CategoryEntity>> =
        categoryHelper.observeCategories(type)

    fun observeAllCategories(): Flow<List<CategoryEntity>> =
        categoryHelper.observeAllCategories()

    suspend fun addCategory(
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: Long
    ): Result<Long> = categoryHelper.addCategory(name, type, iconKey, colorHex)

    suspend fun updateCategory(category: CategoryEntity): Result<Unit> =
        categoryHelper.updateCategory(category)

    suspend fun deleteCategory(category: CategoryEntity): Result<Unit> =
        categoryHelper.deleteCategory(category)

    // ===== Subcategories (小分類) =====

    fun observeAllSubcategories(): Flow<List<SubcategoryEntity>> =
        categoryHelper.observeAllSubcategories()

    fun observeSubcategories(categoryId: Long): Flow<List<SubcategoryEntity>> =
        categoryHelper.observeSubcategories(categoryId)

    suspend fun addSubcategory(categoryId: Long, name: String): Result<Long> =
        categoryHelper.addSubcategory(categoryId, name)

    suspend fun deleteSubcategory(subcategory: SubcategoryEntity): Result<Unit> =
        categoryHelper.deleteSubcategory(subcategory)

    suspend fun autoClassifyUncategorizedFromNotes(): Result<Int> =
        categoryHelper.autoClassifyUncategorizedFromNotes()

    // ===== Transactions =====

    suspend fun getTransactionWithDetailsByIdOnce(id: Long): TransactionWithDetails? =
        transactionDao.getWithDetailsByIdOnce(id)

    fun observeMonthlyTransactions(
        yearMonth: Int,
        query: String = ""
    ): Flow<List<TransactionWithDetails>> {
        val trimmed = query.trim()
        val source = if (trimmed.isEmpty()) {
            transactionDao.observeMonthlyTransactionsAll(yearMonth)
        } else {
            transactionDao.observeMonthlyTransactions(yearMonth, escapeSqlLikeQuery(trimmed))
        }
        return source.catch { emit(emptyList()) }
    }

    fun observeTransactionsByAccount(accountId: Long): Flow<List<TransactionWithDetails>> =
        transactionDao.observeTransactionsByAccount(accountId)
            .catch { emit(emptyList()) }

    fun observeMonthlyAggregate(yearMonth: Int): Flow<MonthlyAggregate> =
        transactionDao.observeMonthlyAggregate(yearMonth)
            .catch { emit(MonthlyAggregate()) }

    fun observeCarryOverBalanceBefore(targetYearMonth: Int): Flow<Long> =
        transactionDao.observeCarryOverBalanceBefore(targetYearMonth)
            .catch { emit(0L) }

    fun observeLockedNetFlowUpTo(targetYearMonth: Int): Flow<Long> =
        transactionDao.observeLockedNetFlowUpTo(targetYearMonth)
            .catch { emit(0L) }

    fun observeMonthlyExpenseByCategory(yearMonth: Int): Flow<List<CategoryExpenseSummary>> =
        transactionDao.observeMonthlyExpenseByCategory(yearMonth)
            .catch { emit(emptyList()) }

    fun observeMonthlyIncomeByCategory(yearMonth: Int): Flow<List<CategoryExpenseSummary>> =
        transactionDao.observeMonthlyIncomeByCategory(yearMonth)
            .catch { emit(emptyList()) }

    fun observeMonthlyExpenseBySubcategory(
        yearMonth: Int,
        categoryId: Long
    ): Flow<List<SubcategoryExpenseSummary>> =
        transactionDao.observeMonthlyExpenseBySubcategory(yearMonth, categoryId)
            .catch { emit(emptyList()) }

    fun observeMonthlyIncomeBySubcategory(
        yearMonth: Int,
        categoryId: Long
    ): Flow<List<SubcategoryExpenseSummary>> =
        transactionDao.observeMonthlyIncomeBySubcategory(yearMonth, categoryId)
            .catch { emit(emptyList()) }

    fun observeMonthlyTransactionsBySubcategory(
        yearMonth: Int,
        type: TransactionType,
        categoryId: Long,
        subcategoryId: Long
    ): Flow<List<TransactionWithDetails>> =
        transactionDao.observeMonthlyTransactionsBySubcategory(
            yearMonth = yearMonth,
            type = type,
            categoryId = categoryId,
            subcategoryId = subcategoryId
        ).catch { emit(emptyList()) }

    fun observeMonthlyAllSubcategoryExpenses(yearMonth: Int): Flow<List<SubcategoryExpenseSummary>> =
        transactionDao.observeMonthlyAllSubcategoryExpenses(yearMonth)
            .catch { emit(emptyList()) }

    fun observePendingReimbursableSplits(): Flow<List<ReimbursableSplitWithParent>> =
        transactionDao.observePendingReimbursableSplits()
            .catch { emit(emptyList()) }

    fun observeAllReimbursableSplits(): Flow<List<ReimbursableSplitWithParent>> =
        transactionDao.observeAllReimbursableSplits()
            .catch { emit(emptyList()) }

    suspend fun saveTransaction(
        id: Long = 0L,
        type: TransactionType,
        amount: Long,
        accountId: Long,
        toAccountId: Long?,
        categoryId: Long?,
        subcategoryId: Long? = null,
        cardId: Long? = null,
        timestamp: Long,
        note: String,
        isRewardEligible: Boolean = true,
        discountAmount: Long = 0L,
        discountLabel: String = "",
        splits: List<TransactionSplitDraft> = emptyList()
    ): Result<Long> = runCatchingCancellable {
        val safeDiscount = if (type == TransactionType.EXPENSE) {
            discountAmount.coerceAtLeast(0L)
        } else {
            0L
        }
        val safeDiscountLabel = if (safeDiscount > 0L) {
            discountLabel.trim().take(24)
        } else {
            ""
        }
        val hasSplits = splits.isNotEmpty()
        if (hasSplits) {
            require(type == TransactionType.EXPENSE) { "僅支出交易支援拆分記帳" }
            require(amount > 0L) { "拆分交易實付金額必須大於 0" }
            splits.forEach { split ->
                require(split.amount > 0L) { "每筆拆分金額必須大於 0" }
                require(split.categoryId != null) { "請為每筆拆分明細選擇分類" }
            }
            val splitSum = splits.sumOf { it.amount }
            require(splitSum == amount) {
                "拆分明細總和（${DateAndCurrencyUtils.formatAmount(splitSum, false)}）必須等於實付金額（${DateAndCurrencyUtils.formatAmount(amount, false)}）"
            }
        }
        if (type == TransactionType.EXPENSE && safeDiscount > 0L) {
            require(amount >= 0L) { "折抵金額不可大於消費金額" }
        } else {
            require(amount > 0L) { "金額必須大於 0" }
        }
        if (type == TransactionType.TRANSFER) {
            require(toAccountId != null) { "請選擇轉入帳戶" }
            require(toAccountId != accountId) { "轉出與轉入帳戶不可相同" }
        } else if (!hasSplits) {
            require(categoryId != null) { "請選擇收支分類" }
        }

        val savedId = database.withTransaction {
            val effectiveCategoryId = when {
                type == TransactionType.TRANSFER -> null
                hasSplits -> categoryId
                    ?: splits.firstOrNull { !it.isReimbursable }?.categoryId
                    ?: splits.first().categoryId
                else -> categoryId
            }
            val resolvedSubcategoryId = if (type != TransactionType.TRANSFER && !hasSplits && subcategoryId != null) {
                subcategoryDao.getById(subcategoryId)
                    ?.takeIf { it.categoryId == effectiveCategoryId }
                    ?.id
            } else {
                null
            }

            val resolvedCard = if (type == TransactionType.EXPENSE && cardId != null) {
                paymentCardDao.getById(cardId) ?: throw IllegalArgumentException("找不到指定的卡片")
            } else {
                null
            }
            val resolvedAccountId = resolvedCard?.linkedAccountId ?: accountId

            val existing = if (id != 0L) transactionDao.getById(id) else null
            val existingSplitsById = if (existing != null) {
                transactionDao.getSplitsByParentIdOnce(existing.id).associateBy { it.id }
            } else {
                emptyMap()
            }

            // 已結清拆分項防呆保護：避免對應的沖銷紀錄變成孤兒帳
            val existingSettledSplits = existingSplitsById.values.filter { it.isSettled }
            if (existingSettledSplits.isNotEmpty()) {
                require(type == TransactionType.EXPENSE && hasSplits) {
                    "此交易包含已結清的代墊項目，請先取消結清後再關閉拆分或變更類型"
                }
                val incomingById = splits.filter { it.id > 0L }.associateBy { it.id }
                existingSettledSplits.forEach { settled ->
                    val updated = incomingById[settled.id]
                        ?: throw IllegalStateException("此代墊項目已結清，請先取消結清後再刪除")
                    require(updated.isReimbursable && updated.amount == settled.amount) {
                        "已結清的代墊項目不可修改金額或取消代墊標記，請先取消結清後再調整"
                    }
                }
            }

            if (existing != null) {
                val origSource = accountDao.getById(existing.accountId)
                if (origSource != null) {
                    require(!origSource.isLocked) { "原帳戶「${origSource.name}」已鎖定不可動用，請先至帳戶頁解鎖" }
                }
                val origToId = existing.toAccountId
                if (origToId != null && origToId != existing.accountId) {
                    val origTarget = accountDao.getById(origToId)
                    if (origTarget != null) {
                        require(!origTarget.isLocked) { "原轉入帳戶「${origTarget.name}」已鎖定不可動用，請先至帳戶頁解鎖" }
                    }
                }
            }

            val sourceAccount = accountDao.getById(resolvedAccountId)
                ?: throw IllegalArgumentException("找不到指定的帳戶")
            require(!sourceAccount.isLocked) { "帳戶「${sourceAccount.name}」已鎖定不可動用，請先至帳戶頁解鎖" }

            if (type == TransactionType.TRANSFER && toAccountId != null) {
                val targetAccount = accountDao.getById(toAccountId)
                    ?: throw IllegalArgumentException("找不到指定的轉入帳戶")
                require(!targetAccount.isLocked) { "帳戶「${targetAccount.name}」已鎖定不可動用，請先至帳戶頁解鎖" }
            }

            val now = System.currentTimeMillis()
            val yearMonth = DateAndCurrencyUtils.timestampToYearMonthInt(timestamp)
            val preserveReimbursementSettlement = existing != null &&
                existing.isReimbursementSettlement &&
                type == TransactionType.INCOME

            val entity = TransactionEntity(
                id = id,
                type = type,
                amount = amount,
                accountId = resolvedAccountId,
                toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                categoryId = effectiveCategoryId,
                subcategoryId = resolvedSubcategoryId,
                cardId = resolvedCard?.id,
                timestamp = timestamp,
                yearMonth = yearMonth,
                note = note.trim(),
                isRewardEligible = if (resolvedCard != null) isRewardEligible else true,
                discountAmount = safeDiscount,
                discountLabel = safeDiscountLabel,
                isReimbursementSettlement = preserveReimbursementSettlement,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )

            val resolvedSplits = if (hasSplits) {
                splits.mapIndexed { index, draft ->
                    val existingSplit = draft.id.takeIf { it > 0L }?.let { existingSplitsById[it] }
                    val validSubId = draft.subcategoryId?.let { subId ->
                        subcategoryDao.getById(subId)
                            ?.takeIf { it.categoryId == draft.categoryId }
                            ?.id
                    }
                    val keepSettled = existingSplit?.isSettled == true && draft.isReimbursable
                    TransactionSplitEntity(
                        id = existingSplit?.id ?: 0L,
                        parentTransactionId = id,
                        categoryId = draft.categoryId,
                        subcategoryId = validSubId,
                        amount = draft.amount,
                        note = draft.note.trim().take(200),
                        isReimbursable = draft.isReimbursable,
                        counterpartyName = if (draft.isReimbursable) {
                            draft.counterpartyName?.trim()?.take(40)?.ifEmpty { null }
                        } else {
                            null
                        },
                        isSettled = keepSettled,
                        settledAt = if (keepSettled) existingSplit.settledAt else null,
                        settlementTransactionId = if (keepSettled) existingSplit.settlementTransactionId else null,
                        sortOrder = index
                    )
                }
            } else {
                emptyList()
            }

            transactionDao.upsertTransactionWithSplits(entity, resolvedSplits)
        }
        notifyLedgerDataChanged()
        savedId
    }

    /**
     * 標記代墊項目為已結清；可選一鍵建立沖銷入帳交易（`isReimbursementSettlement = true`），
     * 回補指定帳戶餘額且不扭曲月度個人收入統計。
     */
    suspend fun settleReimbursableSplit(
        splitId: Long,
        createRecoveryTransaction: Boolean = true,
        depositAccountId: Long? = null,
        note: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Result<ReimbursableSettlementResult> = runCatchingCancellable {
        val result = database.withTransaction {
            val split = transactionDao.getSplitByIdOnce(splitId)
                ?: throw IllegalArgumentException("找不到指定的代墊項目")
            require(split.isReimbursable) { "此拆分明細並非應收代墊款" }
            require(!split.isSettled) { "此代墊項目已完成結清" }

            val parentTx = transactionDao.getById(split.parentTransactionId)
                ?: throw IllegalArgumentException("找不到對應的原支出紀錄")

            val now = System.currentTimeMillis()
            var settlementTxId: Long? = null

            if (createRecoveryTransaction) {
                val targetAccount = when {
                    depositAccountId != null -> accountDao.getById(depositAccountId)
                        ?: throw IllegalArgumentException("找不到指定的入帳帳戶")
                    else -> {
                        val parentAccount = accountDao.getById(parentTx.accountId)
                        if (parentAccount != null &&
                            parentAccount.type != AccountType.CREDIT_CARD &&
                            !parentAccount.isLocked
                        ) {
                            parentAccount
                        } else {
                            accountDao.getAllOnce().firstOrNull {
                                it.type != AccountType.CREDIT_CARD && !it.isLocked
                            } ?: throw IllegalStateException("目前沒有可用的未鎖定帳戶可入帳，請先解鎖帳戶")
                        }
                    }
                }
                require(!targetAccount.isLocked) {
                    "入帳帳戶「${targetAccount.name}」已鎖定不可動用，請先解鎖或改選其他帳戶"
                }

                val fallbackIncomeCategory = categoryDao.getFallbackOtherCategory(CategoryType.INCOME)
                    ?: categoryDao.getAllOnce().firstOrNull { it.type == CategoryType.INCOME }

                val counterpartyPrefix = split.counterpartyName?.trim()?.takeIf { it.isNotEmpty() }
                    ?.let { "代墊收回（$it）" } ?: "代墊收回"
                val detailNote = note.trim().ifBlank {
                    split.note.trim().ifBlank { parentTx.note.trim() }
                }
                val finalNote = if (detailNote.isBlank()) {
                    counterpartyPrefix
                } else {
                    "$counterpartyPrefix · $detailNote"
                }.take(120)

                settlementTxId = transactionDao.insert(
                    TransactionEntity(
                        type = TransactionType.INCOME,
                        amount = split.amount,
                        accountId = targetAccount.id,
                        toAccountId = null,
                        categoryId = fallbackIncomeCategory?.id,
                        subcategoryId = null,
                        cardId = null,
                        timestamp = timestamp,
                        yearMonth = DateAndCurrencyUtils.timestampToYearMonthInt(timestamp),
                        note = finalNote,
                        isRewardEligible = false,
                        isReimbursementSettlement = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }

            val updatedRows = transactionDao.markSplitSettled(
                splitId = split.id,
                settledAt = now,
                settlementTransactionId = settlementTxId
            )
            require(updatedRows > 0) { "更新代墊結清狀態失敗" }

            ReimbursableSettlementResult(
                splitId = split.id,
                amount = split.amount,
                settlementTransactionId = settlementTxId
            )
        }
        notifyLedgerDataChanged()
        result
    }

    /**
     * 取消代墊項目的結清狀態，方便誤按結清時回滾；
     * 若 [deleteRecoveryTransaction] 為 true 且存在關聯的沖銷入帳紀錄，則於同一交易內一併刪除。
     */
    suspend fun unsettleReimbursableSplit(
        splitId: Long,
        deleteRecoveryTransaction: Boolean = true
    ): Result<Unit> = runCatchingCancellable {
        database.withTransaction {
            val split = transactionDao.getSplitByIdOnce(splitId)
                ?: throw IllegalArgumentException("找不到指定的代墊項目")
            require(split.isSettled) { "此代墊項目尚未結清" }

            val recoveryTxId = split.settlementTransactionId
            transactionDao.markSplitUnsettled(split.id)

            if (deleteRecoveryTransaction && recoveryTxId != null) {
                val recoveryTx = transactionDao.getById(recoveryTxId)
                if (recoveryTx != null) {
                    val account = accountDao.getById(recoveryTx.accountId)
                    if (account != null) {
                        require(!account.isLocked) {
                            "沖銷入帳帳戶「${account.name}」已鎖定不可動用，請先至帳戶頁解鎖後再取消結清"
                        }
                    }
                    transactionDao.deleteById(recoveryTx.id)
                }
            }
        }
        notifyLedgerDataChanged()
    }

    /**
     * 依台灣銀行／中信 LINE Pay 常見不回饋規則，批次掃描既有刷卡支出並自動標記不回饋明細（例如超商、全聯、電信費、水電、稅款等）。
     */
    suspend fun autoExcludeNonRewardCardTransactions(): Result<Int> = runCatchingCancellable {
        val now = System.currentTimeMillis()
        var updatedCount = 0

        database.withTransaction {
            val allTransactions = transactionDao.getAllOnce()
            val categoriesById = categoryDao.getAllOnce().associateBy { it.id }
            val subcategoriesById = subcategoryDao.getAllOnce().associateBy { it.id }

            allTransactions.forEach { tx ->
                if (tx.type == TransactionType.EXPENSE && tx.cardId != null && tx.isRewardEligible) {
                    val catName = tx.categoryId?.let { categoriesById[it]?.name }
                    val subName = tx.subcategoryId?.let { subcategoriesById[it]?.name }
                    val match = CardRewardExclusionRules.detectExclusion(
                        categoryName = catName,
                        subcategoryName = subName,
                        note = tx.note
                    )
                    if (match != null) {
                        transactionDao.updateRewardEligible(tx.id, false, now)
                        updatedCount += 1
                    }
                }
            }
        }
        if (updatedCount > 0) {
            notifyLedgerDataChanged()
        }
        updatedCount
    }

    suspend fun deleteTransaction(transaction: TransactionEntity): Result<Unit> = runCatchingCancellable {
        database.withTransaction {
            val existing = transactionDao.getById(transaction.id)
                ?: throw IllegalArgumentException("找不到該筆交易，可能已被刪除")
            val sourceAccount = accountDao.getById(existing.accountId)
            if (sourceAccount != null) {
                require(!sourceAccount.isLocked) { "帳戶「${sourceAccount.name}」已鎖定不可動用，請先至帳戶頁解鎖" }
            }
            val toAccountId = existing.toAccountId
            if (toAccountId != null && toAccountId != existing.accountId) {
                val targetAccount = accountDao.getById(toAccountId)
                if (targetAccount != null) {
                    require(!targetAccount.isLocked) { "轉入帳戶「${targetAccount.name}」已鎖定不可動用，請先至帳戶頁解鎖" }
                }
            }
            val childSplits = transactionDao.getSplitsByParentIdOnce(existing.id)
            if (childSplits.any { it.isSettled }) {
                throw IllegalStateException("此交易包含已結清的代墊項目，請先取消結清後再刪除交易")
            }
            // 若使用者直接刪除代墊沖銷入帳交易，自動將原代墊項目恢復為未結清，避免狀態不一致
            val linkedSettledSplits = transactionDao.getSplitsBySettlementTransactionIdOnce(existing.id)
            linkedSettledSplits.forEach { split ->
                transactionDao.markSplitUnsettled(split.id)
            }
            // 若使用者直接刪除股利入帳收入交易，自動將原配息紀錄恢復為預估狀態，避免狀態不一致
            val linkedDividends = stockDividendDao.getByRecoveryTransactionIdOnce(existing.id)
            linkedDividends.forEach { div ->
                stockDividendDao.markEstimated(div.id)
            }
            val deletedCount = transactionDao.deleteById(existing.id)
            require(deletedCount > 0) { "找不到該筆交易，可能已被刪除" }
        }
        notifyLedgerDataChanged()
    }

    // ===== Recurring Expenses（委派至 RecurringExpenseRepositoryHelper） =====

    fun observeRecurringExpenses(): Flow<List<RecurringExpenseWithDetails>> =
        recurringExpenseHelper.observeRecurringExpenses()

    suspend fun saveRecurringExpense(
        id: Long = 0L,
        name: String,
        amount: Long,
        billingDay: Int,
        accountId: Long,
        cardId: Long? = null,
        categoryId: Long?,
        note: String = "",
        isActive: Boolean = true,
        autoRecord: Boolean = true,
        postImmediatelyForCurrentMonth: Boolean = false,
        today: LocalDate = DateAndCurrencyUtils.currentDate()
    ): Result<Long> = recurringExpenseHelper.saveRecurringExpense(
        id = id,
        name = name,
        amount = amount,
        billingDay = billingDay,
        accountId = accountId,
        cardId = cardId,
        categoryId = categoryId,
        note = note,
        isActive = isActive,
        autoRecord = autoRecord,
        postImmediatelyForCurrentMonth = postImmediatelyForCurrentMonth,
        today = today
    )

    suspend fun toggleRecurringExpenseActive(
        item: RecurringExpenseEntity,
        today: LocalDate = DateAndCurrencyUtils.currentDate()
    ): Result<Unit> =
        recurringExpenseHelper.toggleRecurringExpenseActive(item, today)

    suspend fun deleteRecurringExpense(item: RecurringExpenseEntity): Result<Unit> =
        recurringExpenseHelper.deleteRecurringExpense(item)

    suspend fun postRecurringExpenseForCurrentMonth(item: RecurringExpenseEntity): Result<Long> =
        recurringExpenseHelper.postRecurringExpenseForCurrentMonth(item)

    suspend fun processDueRecurringExpenses(today: LocalDate = DateAndCurrencyUtils.currentDate()): Result<Int> =
        recurringExpenseHelper.processDueRecurringExpenses(today)

    // ===== Backup, Export & Reset（委派至 AccountingBackupAndExportHelper） =====

    suspend fun buildFullBackupJson(): String =
        backupAndExportHelper.buildFullBackupJson()

    fun parseFullBackupJson(rawJson: String): Result<FullBackupSnapshot> =
        backupAndExportHelper.parseFullBackupJson(rawJson)

    suspend fun restoreFromFullBackup(snapshot: FullBackupSnapshot): Result<RestoreBackupReport> =
        backupAndExportHelper.restoreFromFullBackup(snapshot)

    suspend fun buildExportCsv(): String =
        backupAndExportHelper.buildExportCsv()

    suspend fun resetAllData() =
        backupAndExportHelper.resetAllData()

    companion object {
        internal fun escapeSqlLikeQuery(query: String): String {
            if (query.isEmpty()) return query
            return query
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
        }

        internal fun escapeCsvCell(value: String, neutralizeFormula: Boolean = true): String =
            AccountingBackupAndExportHelper.escapeCsvCell(value, neutralizeFormula)
    }
}
