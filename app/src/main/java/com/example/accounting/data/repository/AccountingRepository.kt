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
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.DiscountSavingsSummary
import com.example.accounting.data.local.model.MonthlyAggregate
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.RecurringExpenseWithDetails
import com.example.accounting.data.local.model.SubcategoryExpenseSummary
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.data.remote.StockPriceService
import com.example.accounting.data.remote.StockQuote
import com.example.accounting.domain.calculator.CardRewardCalculator
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.RecurringExpenseSchedule
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.calculator.SubcategoryAutoClassifier
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ReconcileMode(val label: String) {
    RECORD_TRANSACTION("補記打平明細"),
    ADJUST_INITIAL_BALANCE("僅調期初餘額")
}

data class ReconcilePlan(
    val currentBalance: Long,
    val targetBalance: Long,
    val difference: Long
) {
    val isBalanced: Boolean
        get() = difference == 0L

    val absoluteDiff: Long
        get() = abs(difference)

    val adjustmentType: TransactionType?
        get() = when {
            difference > 0L -> TransactionType.INCOME
            difference < 0L -> TransactionType.EXPENSE
            else -> null
        }
}

fun calculateReconcilePlan(currentBalance: Long, targetBalance: Long): ReconcilePlan =
    ReconcilePlan(
        currentBalance = currentBalance,
        targetBalance = targetBalance,
        difference = targetBalance - currentBalance
    )

data class AccountSyncReport(
    val regularAccountCount: Int,
    val totalTransactionCount: Int,
    val repairedLegacyTransactions: Int,
    val syncedAt: Long = System.currentTimeMillis()
)

internal fun normalizeLegacyTransaction(
    tx: TransactionEntity,
    validAccountIds: Set<Long>,
    cardsById: Map<Long, PaymentCardEntity>,
    now: Long
): TransactionEntity? {
    val expectedYearMonth = DateAndCurrencyUtils.timestampToYearMonthInt(tx.timestamp)

    var resolvedCardId = tx.cardId
    var resolvedAccountId = tx.accountId
    var resolvedToAccountId = tx.toAccountId
    var resolvedCategoryId = tx.categoryId
    var resolvedSubcategoryId = tx.subcategoryId
    var resolvedDiscountAmount = tx.discountAmount
    var resolvedDiscountLabel = tx.discountLabel
    var resolvedRewardEligible = tx.isRewardEligible

    when (tx.type) {
        TransactionType.EXPENSE -> {
            resolvedToAccountId = null
            if (resolvedCardId != null) {
                val card = cardsById[resolvedCardId]
                if (card == null) {
                    resolvedCardId = null
                    resolvedRewardEligible = true
                } else if (card.linkedAccountId in validAccountIds && resolvedAccountId != card.linkedAccountId) {
                    resolvedAccountId = card.linkedAccountId
                }
            }
            if (resolvedDiscountAmount < 0L) {
                resolvedDiscountAmount = 0L
            }
            if (resolvedDiscountAmount == 0L && resolvedDiscountLabel.isNotEmpty()) {
                resolvedDiscountLabel = ""
            }
        }

        TransactionType.INCOME -> {
            resolvedToAccountId = null
            resolvedCardId = null
            resolvedRewardEligible = true
            resolvedDiscountAmount = 0L
            resolvedDiscountLabel = ""
        }

        TransactionType.TRANSFER -> {
            resolvedCardId = null
            resolvedCategoryId = null
            resolvedSubcategoryId = null
            resolvedRewardEligible = true
            resolvedDiscountAmount = 0L
            resolvedDiscountLabel = ""
        }
    }

    val changed = expectedYearMonth != tx.yearMonth ||
        resolvedCardId != tx.cardId ||
        resolvedAccountId != tx.accountId ||
        resolvedToAccountId != tx.toAccountId ||
        resolvedCategoryId != tx.categoryId ||
        resolvedSubcategoryId != tx.subcategoryId ||
        resolvedDiscountAmount != tx.discountAmount ||
        resolvedDiscountLabel != tx.discountLabel ||
        resolvedRewardEligible != tx.isRewardEligible

    return if (changed) {
        tx.copy(
            yearMonth = expectedYearMonth,
            cardId = resolvedCardId,
            accountId = resolvedAccountId,
            toAccountId = resolvedToAccountId,
            categoryId = resolvedCategoryId,
            subcategoryId = resolvedSubcategoryId,
            discountAmount = resolvedDiscountAmount,
            discountLabel = resolvedDiscountLabel,
            isRewardEligible = resolvedRewardEligible,
            updatedAt = now
        )
    } else {
        null
    }
}

class AccountingRepository(
    private val database: AccountingDatabase,
    private val stockPriceService: StockPriceService = StockPriceService(),
    private val onTransactionsChanged: () -> Unit = {}
) {
    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val subcategoryDao = database.subcategoryDao()
    private val transactionDao = database.transactionDao()
    private val stockHoldingDao = database.stockHoldingDao()
    private val paymentCardDao = database.paymentCardDao()
    private val recurringExpenseDao = database.recurringExpenseDao()
    private val manualRewardDao = database.manualRewardDao()
    private val stockRefreshMutex = Mutex()
    private val recurringMutex = Mutex()
    private val accountSyncMutex = Mutex()
    private val ledgerRevision = MutableStateFlow(0L)

    private fun notifyLedgerDataChanged() {
        ledgerRevision.update { it + 1L }
        onTransactionsChanged()
    }

    private val backupAndExportHelper = AccountingBackupAndExportHelper(
        database = database,
        seedDefaultSubcategoriesIfEmpty = ::seedDefaultSubcategoriesIfEmpty,
        onTransactionsChanged = ::notifyLedgerDataChanged
    )

    suspend fun ensureSeeded() {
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

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>> =
        ledgerRevision.flatMapLatest { accountDao.observeAccountsWithBalance() }
            .catch { emit(emptyList()) }

    /**
     * 自動檢查並修正舊版本可能殘留的交易欄位不一致（例如簽帳卡／信用卡綁定帳戶變更、
     * 舊版轉帳殘留點數折抵、非轉帳紀錄殘留轉入帳戶或 timestamp 與 yearMonth 不一致），
     * 並強制重新計算所有銀行帳戶餘額、卡片統計與桌面小工具。
     */
    suspend fun syncAccountBalancesAndRepairLegacyData(): Result<AccountSyncReport> = runCatching {
        accountSyncMutex.withLock {
            val now = System.currentTimeMillis()
            var repairedCount = 0
            var regularAccountCount = 0
            var totalTxCount = 0

            database.withTransaction {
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

                val freshAccounts = accountDao.getAccountsWithBalanceOnce()
                regularAccountCount = freshAccounts.count { it.account.type != AccountType.CREDIT_CARD }
                totalTxCount = allTransactions.size
            }

            notifyLedgerDataChanged()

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
    ): Result<Long> = runCatching {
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

    suspend fun updateAccount(account: AccountEntity): Result<Unit> = runCatching {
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

    suspend fun toggleAccountLocked(account: AccountEntity): Result<Boolean> = runCatching {
        val nextLocked = !account.isLocked
        accountDao.update(account.copy(isLocked = nextLocked))
        notifyLedgerDataChanged()
        nextLocked
    }

    suspend fun deleteAccount(account: AccountEntity, deleteRelatedTransactions: Boolean): Result<Unit> =
        runCatching {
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
    ): Result<ReconcilePlan> = runCatching {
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

    // ===== Payment Cards (簽帳金融卡 / 信用卡) =====

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCardsWithStats(currentYearMonth: Int): Flow<List<PaymentCardWithStats>> =
        ledgerRevision.flatMapLatest {
            combine(
                paymentCardDao.observeCardsRawStats(currentYearMonth),
                paymentCardDao.observeCardExpenseRecords()
            ) { rawCards, allCardExpenses ->
                val expensesByCard = allCardExpenses.groupBy { it.cardId }
                rawCards.map { raw ->
                    val cardTxs = expensesByCard[raw.card.id].orEmpty()
                    val breakdown = CardRewardCalculator.calculateForCard(
                        card = raw.card,
                        cardTransactions = cardTxs,
                        currentYearMonth = currentYearMonth
                    )
                    PaymentCardWithStats(
                        card = raw.card,
                        linkedAccountName = raw.linkedAccountName,
                        linkedAccountBalance = raw.linkedAccountBalance,
                        monthlySpent = raw.monthlySpent,
                        totalSpent = raw.totalSpent,
                        transactionCount = raw.transactionCount,
                        monthlyRewardEligibleSpent = raw.monthlyRewardEligibleSpent,
                        totalRewardEligibleSpent = raw.totalRewardEligibleSpent,
                        rewardBreakdown = breakdown
                    )
                }
            }
        }.catch { emit(emptyList()) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDiscountSavings(currentYearMonth: Int): Flow<DiscountSavingsSummary> =
        ledgerRevision.flatMapLatest { transactionDao.observeDiscountSavings(currentYearMonth) }
            .catch { emit(DiscountSavingsSummary()) }

    fun observeManualRewards(): Flow<List<ManualRewardEntity>> =
        manualRewardDao.observeAll()

    suspend fun saveManualReward(
        id: Long = 0L,
        rewardType: CardRewardType,
        rewardName: String,
        amount: Long,
        timestamp: Long = System.currentTimeMillis(),
        note: String = "",
        createdAt: Long = System.currentTimeMillis()
    ): Result<Long> = runCatching {
        require(rewardType != CardRewardType.NONE) { "請選擇現金回饋或點數回饋" }
        require(amount != 0L) { "回饋數值不可為 0" }
        val cleanName = rewardName.trim().take(24)
        val cleanNote = note.trim().take(100)
        val ym = DateAndCurrencyUtils.timestampToYearMonthInt(timestamp)
        val entity = ManualRewardEntity(
            id = id,
            rewardType = rewardType,
            rewardName = cleanName,
            amount = amount,
            timestamp = timestamp,
            yearMonth = ym,
            note = cleanNote,
            createdAt = createdAt
        )
        if (id > 0L) {
            manualRewardDao.update(entity)
            id
        } else {
            manualRewardDao.insert(entity)
        }
    }

    suspend fun deleteManualReward(entry: ManualRewardEntity): Result<Unit> = runCatching {
        manualRewardDao.delete(entry)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTransactionsByCard(card: PaymentCardEntity): Flow<List<TransactionWithDetails>> =
        ledgerRevision.flatMapLatest {
            when (card.cardType) {
                CardType.DEBIT -> transactionDao.observeTransactionsByDebitCard(card.id)
                CardType.CREDIT -> transactionDao.observeTransactionsByCreditCard(card.id, card.linkedAccountId)
            }
        }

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
    ): Result<Long> = runCatching {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "卡片名稱不可為空" }
        val cleanBankCode = bankCode?.trim()?.takeIf { it.isNotEmpty() }
        val cleanDigits = lastFourDigits.filter { it.isDigit() }.take(4)
        val isNoReward = rewardType == CardRewardType.NONE
        val sanitizedCalcMode = if (isNoReward) CardRewardCalcMode.PERCENTAGE else rewardCalcMode
        val sanitizedRate = if (isNoReward || sanitizedCalcMode != CardRewardCalcMode.PERCENTAGE) {
            0.0
        } else {
            rewardRatePercent.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(100.0) ?: 0.0
        }
        val sanitizedSpendUnit = if (isNoReward || sanitizedCalcMode != CardRewardCalcMode.SPEND_PER_UNIT) {
            0L
        } else {
            rewardSpendUnit.coerceIn(0L, 1_000_000L)
        }
        val sanitizedUnitsPerSpend = if (isNoReward || sanitizedCalcMode != CardRewardCalcMode.SPEND_PER_UNIT) {
            1.0
        } else {
            rewardUnitsPerSpend.takeIf { it.isFinite() && it > 0.0 }?.coerceAtMost(100_000.0) ?: 1.0
        }
        val sanitizedMinTx = if (isNoReward) 0L else rewardMinTxAmount.coerceIn(0L, 10_000_000L)
        val sanitizedMinMonthly = if (isNoReward) 0L else rewardMinMonthlySpend.coerceIn(0L, 100_000_000L)
        val sanitizedThresholdMode = if (isNoReward) CardRewardThresholdMode.FULL_WHEN_MET else rewardThresholdMode
        val sanitizedBasis = if (isNoReward) CardRewardBasis.MONTHLY_TOTAL else rewardBasis
        val sanitizedRounding = if (isNoReward) CardRewardRounding.ROUND else rewardRounding
        val cleanRewardName = if (isNoReward) "" else rewardName.trim().take(20)

        database.withTransaction {
            when (cardType) {
                CardType.DEBIT -> {
                    val targetAccountId = requireNotNull(linkedAccountId) { "簽帳金融卡必須選擇對應的銀行帳戶" }
                    val targetAccount = accountDao.getById(targetAccountId)
                        ?: throw IllegalArgumentException("找不到對應的銀行帳戶")
                    require(targetAccount.type != AccountType.CREDIT_CARD) { "簽帳金融卡無法綁定信用卡帳戶" }

                    paymentCardDao.insert(
                        PaymentCardEntity(
                            name = trimmedName,
                            cardType = CardType.DEBIT,
                            bankCode = cleanBankCode ?: targetAccount.bankCode,
                            lastFourDigits = cleanDigits,
                            linkedAccountId = targetAccountId,
                            creditLimit = 0L,
                            colorHex = colorHex,
                            rewardType = rewardType,
                            rewardRatePercent = sanitizedRate,
                            rewardName = cleanRewardName,
                            rewardCalcMode = sanitizedCalcMode,
                            rewardSpendUnit = sanitizedSpendUnit,
                            rewardUnitsPerSpend = sanitizedUnitsPerSpend,
                            rewardMinTxAmount = sanitizedMinTx,
                            rewardMinMonthlySpend = sanitizedMinMonthly,
                            rewardThresholdMode = sanitizedThresholdMode,
                            rewardBasis = sanitizedBasis,
                            rewardRounding = sanitizedRounding
                        )
                    )
                }

                CardType.CREDIT -> {
                    require(creditLimit > 0L) { "請輸入大於 0 的信用額度" }
                    val sortOrder = accountDao.count()
                    val creditAccountId = accountDao.insert(
                        AccountEntity(
                            name = trimmedName,
                            type = AccountType.CREDIT_CARD,
                            bankCode = cleanBankCode,
                            initialBalance = 0L,
                            iconKey = "card",
                            colorHex = colorHex,
                            sortOrder = sortOrder
                        )
                    )
                    paymentCardDao.insert(
                        PaymentCardEntity(
                            name = trimmedName,
                            cardType = CardType.CREDIT,
                            bankCode = cleanBankCode,
                            lastFourDigits = cleanDigits,
                            linkedAccountId = creditAccountId,
                            creditLimit = creditLimit,
                            colorHex = colorHex,
                            rewardType = rewardType,
                            rewardRatePercent = sanitizedRate,
                            rewardName = cleanRewardName,
                            rewardCalcMode = sanitizedCalcMode,
                            rewardSpendUnit = sanitizedSpendUnit,
                            rewardUnitsPerSpend = sanitizedUnitsPerSpend,
                            rewardMinTxAmount = sanitizedMinTx,
                            rewardMinMonthlySpend = sanitizedMinMonthly,
                            rewardThresholdMode = sanitizedThresholdMode,
                            rewardBasis = sanitizedBasis,
                            rewardRounding = sanitizedRounding
                        )
                    )
                }
            }
        }.also {
            notifyLedgerDataChanged()
        }
    }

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
    ): Result<Unit> = runCatching {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "卡片名稱不可為空" }
        val cleanBankCode = bankCode?.trim()?.takeIf { it.isNotEmpty() }
        val cleanDigits = lastFourDigits.filter { it.isDigit() }.take(4)
        val isNoReward = rewardType == CardRewardType.NONE
        val sanitizedCalcMode = if (isNoReward) CardRewardCalcMode.PERCENTAGE else rewardCalcMode
        val sanitizedRate = if (isNoReward || sanitizedCalcMode != CardRewardCalcMode.PERCENTAGE) {
            0.0
        } else {
            rewardRatePercent.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(100.0) ?: 0.0
        }
        val sanitizedSpendUnit = if (isNoReward || sanitizedCalcMode != CardRewardCalcMode.SPEND_PER_UNIT) {
            0L
        } else {
            rewardSpendUnit.coerceIn(0L, 1_000_000L)
        }
        val sanitizedUnitsPerSpend = if (isNoReward || sanitizedCalcMode != CardRewardCalcMode.SPEND_PER_UNIT) {
            1.0
        } else {
            rewardUnitsPerSpend.takeIf { it.isFinite() && it > 0.0 }?.coerceAtMost(100_000.0) ?: 1.0
        }
        val sanitizedMinTx = if (isNoReward) 0L else rewardMinTxAmount.coerceIn(0L, 10_000_000L)
        val sanitizedMinMonthly = if (isNoReward) 0L else rewardMinMonthlySpend.coerceIn(0L, 100_000_000L)
        val sanitizedThresholdMode = if (isNoReward) CardRewardThresholdMode.FULL_WHEN_MET else rewardThresholdMode
        val sanitizedBasis = if (isNoReward) CardRewardBasis.MONTHLY_TOTAL else rewardBasis
        val sanitizedRounding = if (isNoReward) CardRewardRounding.ROUND else rewardRounding
        val cleanRewardName = if (isNoReward) "" else rewardName.trim().take(20)

        database.withTransaction {
            when (card.cardType) {
                CardType.DEBIT -> {
                    val targetAccount = accountDao.getById(linkedAccountId)
                        ?: throw IllegalArgumentException("找不到對應的銀行帳戶")
                    require(targetAccount.type != AccountType.CREDIT_CARD) { "簽帳金融卡無法綁定信用卡帳戶" }
                    paymentCardDao.update(
                        card.copy(
                            name = trimmedName,
                            bankCode = cleanBankCode ?: targetAccount.bankCode,
                            lastFourDigits = cleanDigits,
                            linkedAccountId = linkedAccountId,
                            creditLimit = 0L,
                            colorHex = colorHex,
                            rewardType = rewardType,
                            rewardRatePercent = sanitizedRate,
                            rewardName = cleanRewardName,
                            rewardCalcMode = sanitizedCalcMode,
                            rewardSpendUnit = sanitizedSpendUnit,
                            rewardUnitsPerSpend = sanitizedUnitsPerSpend,
                            rewardMinTxAmount = sanitizedMinTx,
                            rewardMinMonthlySpend = sanitizedMinMonthly,
                            rewardThresholdMode = sanitizedThresholdMode,
                            rewardBasis = sanitizedBasis,
                            rewardRounding = sanitizedRounding
                        )
                    )
                    if (card.linkedAccountId != linkedAccountId) {
                        transactionDao.reassignCardExpenseAccount(
                            cardId = card.id,
                            newAccountId = linkedAccountId,
                            updatedAt = System.currentTimeMillis()
                        )
                        recurringExpenseDao.reassignCardAccount(
                            cardId = card.id,
                            newAccountId = linkedAccountId
                        )
                    }
                }

                CardType.CREDIT -> {
                    require(creditLimit > 0L) { "請輸入大於 0 的信用額度" }
                    paymentCardDao.update(
                        card.copy(
                            name = trimmedName,
                            bankCode = cleanBankCode,
                            lastFourDigits = cleanDigits,
                            creditLimit = creditLimit,
                            colorHex = colorHex,
                            rewardType = rewardType,
                            rewardRatePercent = sanitizedRate,
                            rewardName = cleanRewardName,
                            rewardCalcMode = sanitizedCalcMode,
                            rewardSpendUnit = sanitizedSpendUnit,
                            rewardUnitsPerSpend = sanitizedUnitsPerSpend,
                            rewardMinTxAmount = sanitizedMinTx,
                            rewardMinMonthlySpend = sanitizedMinMonthly,
                            rewardThresholdMode = sanitizedThresholdMode,
                            rewardBasis = sanitizedBasis,
                            rewardRounding = sanitizedRounding
                        )
                    )
                    val creditAccount = accountDao.getById(card.linkedAccountId)
                    if (creditAccount != null) {
                        accountDao.update(
                            creditAccount.copy(
                                name = trimmedName,
                                bankCode = cleanBankCode,
                                colorHex = colorHex
                            )
                        )
                    }
                }
            }
        }
        notifyLedgerDataChanged()
    }

    suspend fun deletePaymentCard(
        card: PaymentCardEntity,
        deleteRelatedTransactions: Boolean
    ): Result<Unit> = runCatching {
        var transactionsModified = false
        database.withTransaction {
            when (card.cardType) {
                CardType.DEBIT -> {
                    // 簽帳金融卡刪除僅解除卡片標記（FK SET_NULL），完整保留對應銀行帳戶的餘額與歷史交易
                    paymentCardDao.delete(card)
                }

                CardType.CREDIT -> {
                    val linkedRecurring = recurringExpenseDao.countByAccountId(card.linkedAccountId)
                    require(linkedRecurring == 0) { "此信用卡尚有 $linkedRecurring 筆固定開支綁定，請先修改扣款方式或刪除該項目" }

                    val txCount = accountDao.countTransactionsForAccount(card.linkedAccountId)
                    if (txCount > 0 && !deleteRelatedTransactions) {
                        throw IllegalStateException("此信用卡尚有 $txCount 筆刷卡或繳費紀錄，請先確認是否一併刪除")
                    }
                    val creditAccount = accountDao.getById(card.linkedAccountId)
                    if (txCount > 0) {
                        if (creditAccount != null) {
                            deleteAccountTransactionsSafely(creditAccount)
                        } else {
                            transactionDao.deleteByAccountId(card.linkedAccountId)
                        }
                        transactionsModified = true
                    }
                    paymentCardDao.delete(card)
                    creditAccount?.let { accountDao.delete(it) }
                }
            }
        }
        if (transactionsModified) {
            notifyLedgerDataChanged()
        } else {
            ledgerRevision.update { it + 1L }
        }
    }

    suspend fun payCreditCardBill(
        card: PaymentCardEntity,
        fromAccountId: Long,
        amount: Long,
        note: String = ""
    ): Result<Long> = runCatching {
        require(card.cardType == CardType.CREDIT) { "僅信用卡可執行繳卡費" }
        require(amount > 0L) { "繳款金額必須大於 0" }
        require(fromAccountId != card.linkedAccountId) { "扣款帳戶不可與信用卡相同" }

        val finalNote = note.trim().ifBlank { "繳納${card.name}卡費" }
        saveTransaction(
            type = TransactionType.TRANSFER,
            amount = amount,
            accountId = fromAccountId,
            toAccountId = card.linkedAccountId,
            categoryId = null,
            cardId = null,
            timestamp = System.currentTimeMillis(),
            note = finalNote
        ).getOrThrow()
    }

    // ===== Stock Holdings =====

    fun observeStockHoldings(): Flow<List<StockHoldingEntity>> =
        stockHoldingDao.observeAll()

    suspend fun getStockPortfolioSummaryOnce(): StockPortfolioSummary =
        StockValuationCalculator.summarize(stockHoldingDao.getAllOnce())

    suspend fun lookupStockQuote(symbolInput: String): Result<StockQuote> =
        stockPriceService.fetchQuote(symbolInput)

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
        prefetchedQuote: StockQuote? = null
    ): Result<StockHoldingEntity> = runCatching {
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
        notifyLedgerDataChanged()
        saved
    }

    /**
     * 批次套用從券商庫存截圖辨識出的持股：既有相同代碼會更新股數／成本／校準值，新代碼則自動建立持股。
     * 回傳 (更新筆數, 新增筆數)。
     */
    suspend fun importRecognizedStocks(
        items: List<StockOcrImportRequest>,
        applyBrokerageCalibration: Boolean
    ): Result<Pair<Int, Int>> = runCatching {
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
                else -> existing?.averageCost ?: 0.0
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
                val rawEval = StockValuationCalculator.evaluate(baseForCalibration)
                if (item.marketValueTwd != null && item.marketValueTwd > 0L && rawEval.marketValueTwd > 0L) {
                    mvAdj = StockValuationCalculator.calculateMarketValueAdjustment(
                        targetBrokerageMarketValueTwd = item.marketValueTwd,
                        rawMarketValueTwd = rawEval.marketValueTwd
                    )
                }
                val mvOnlyEval = StockValuationCalculator.evaluate(
                    baseForCalibration.copy(marketValueAdjustmentTwd = mvAdj)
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
            notifyLedgerDataChanged()
        }
        updatedCount to createdCount
    }

    suspend fun deleteStockHolding(holding: StockHoldingEntity): Result<Unit> = runCatching {
        stockHoldingDao.delete(holding)
        notifyLedgerDataChanged()
    }

    private suspend fun refreshSingleStockPriceInternal(holding: StockHoldingEntity): Result<StockHoldingEntity> =
        runCatching {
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
                notifyLedgerDataChanged()
            }
        }

    suspend fun refreshAllStockPrices(): Result<Pair<Int, Int>> = runCatching {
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
                notifyLedgerDataChanged()
            }
            successCount to failCount
        }
    }

    /**
     * 僅在距離上次更新超過 [staleThresholdMs]（預設 5 分鐘）時自動更新過期持股現價，
     * 避免頻繁請求造成耗電或被報價 API 限流。
     */
    suspend fun refreshAllStockPricesIfStale(
        staleThresholdMs: Long = 5 * 60 * 1000L
    ): Result<Pair<Int, Int>> = runCatching {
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
                notifyLedgerDataChanged()
            }
            successCount to failCount
        }
    }

    // ===== Categories =====

    fun observeCategories(type: CategoryType): Flow<List<CategoryEntity>> =
        categoryDao.observeByType(type)

    fun observeAllCategories(): Flow<List<CategoryEntity>> =
        categoryDao.observeAll()

    suspend fun addCategory(
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: Long
    ): Result<Long> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "分類名稱不可為空" }
        val duplicate = categoryDao.findByTypeAndName(type, trimmed)
        require(duplicate == null) { "「$trimmed」分類已存在" }

        val existing = categoryDao.getAllOnce().count { it.type == type }
        categoryDao.insert(
            CategoryEntity(
                name = trimmed,
                type = type,
                iconKey = iconKey,
                colorHex = colorHex,
                isDefault = false,
                isLivingAllowance = false,
                sortOrder = existing
            )
        )
    }

    suspend fun updateCategory(category: CategoryEntity): Result<Unit> = runCatching {
        val trimmed = category.name.trim()
        require(trimmed.isNotEmpty()) { "分類名稱不可為空" }
        val duplicate = categoryDao.findByTypeAndName(category.type, trimmed)
        require(duplicate == null || duplicate.id == category.id) { "「$trimmed」分類已存在" }
        categoryDao.update(category.copy(name = trimmed))
    }

    suspend fun deleteCategory(category: CategoryEntity): Result<Unit> = runCatching {
        require(!category.isDefault) { "系統預設分類無法刪除" }
        database.withTransaction {
            val fallback = categoryDao.getFallbackOtherCategory(category.type)
            if (fallback != null) {
                transactionDao.reassignCategory(category.id, fallback.id)
            }
            categoryDao.delete(category)
        }
    }

    // ===== Subcategories (小分類) =====

    fun observeAllSubcategories(): Flow<List<SubcategoryEntity>> =
        subcategoryDao.observeAll()

    fun observeSubcategories(categoryId: Long): Flow<List<SubcategoryEntity>> =
        subcategoryDao.observeByCategory(categoryId)

    suspend fun addSubcategory(categoryId: Long, name: String): Result<Long> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "小分類名稱不可為空" }
        require(categoryDao.getById(categoryId) != null) { "找不到對應的大分類" }
        val duplicate = subcategoryDao.findByCategoryAndName(categoryId, trimmed)
        require(duplicate == null) { "「$trimmed」小分類已存在" }
        val sortOrder = subcategoryDao.countByCategory(categoryId)
        subcategoryDao.insert(
            SubcategoryEntity(
                categoryId = categoryId,
                name = trimmed,
                sortOrder = sortOrder
            )
        )
    }

    suspend fun deleteSubcategory(subcategory: SubcategoryEntity): Result<Unit> = runCatching {
        subcategoryDao.delete(subcategory)
    }

    /**
     * 掃描所有尚未指定小分類但含有備註的收支紀錄，依備註自動辨識並歸入對應小分類。
     * 回傳本次成功自動辨識的筆數。
     */
    suspend fun autoClassifyUncategorizedFromNotes(): Result<Int> = runCatching {
        var updatedCount = 0
        database.withTransaction {
            val pending = transactionDao.getUncategorizedWithNoteOnce()
            if (pending.isEmpty()) return@withTransaction
            val subsByCategory = subcategoryDao.getAllOnce().groupBy { it.categoryId }
            val now = System.currentTimeMillis()
            pending.forEach { tx ->
                val catId = tx.categoryId ?: return@forEach
                val candidates = subsByCategory[catId].orEmpty()
                val match = SubcategoryAutoClassifier.matchFromNote(tx.note, candidates)
                if (match != null) {
                    transactionDao.updateSubcategory(tx.id, match.subcategory.id, now)
                    updatedCount += 1
                }
            }
        }
        if (updatedCount > 0) {
            notifyLedgerDataChanged()
        }
        updatedCount
    }

    // ===== Transactions =====

    suspend fun getTransactionWithDetailsByIdOnce(id: Long): TransactionWithDetails? =
        transactionDao.getWithDetailsByIdOnce(id)

    fun observeMonthlyTransactions(
        yearMonth: Int,
        query: String = ""
    ): Flow<List<TransactionWithDetails>> =
        transactionDao.observeMonthlyTransactions(yearMonth, escapeSqlLikeQuery(query.trim()))
            .catch { emit(emptyList()) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTransactionsByAccount(accountId: Long): Flow<List<TransactionWithDetails>> =
        ledgerRevision.flatMapLatest { transactionDao.observeTransactionsByAccount(accountId) }
            .catch { emit(emptyList()) }

    fun observeMonthlyAggregate(yearMonth: Int): Flow<MonthlyAggregate> =
        transactionDao.observeMonthlyAggregate(yearMonth)
            .catch { emit(MonthlyAggregate()) }

    fun observeCarryOverBalanceBefore(targetYearMonth: Int): Flow<Long> =
        transactionDao.observeCarryOverBalanceBefore(targetYearMonth)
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

    fun observeMonthlyAllSubcategoryExpenses(yearMonth: Int): Flow<List<SubcategoryExpenseSummary>> =
        transactionDao.observeMonthlyAllSubcategoryExpenses(yearMonth)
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
        discountLabel: String = ""
    ): Result<Long> = runCatching {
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
        if (type == TransactionType.EXPENSE && safeDiscount > 0L) {
            require(amount >= 0L) { "折抵金額不可大於消費金額" }
        } else {
            require(amount > 0L) { "金額必須大於 0" }
        }
        if (type == TransactionType.TRANSFER) {
            require(toAccountId != null) { "請選擇轉入帳戶" }
            require(toAccountId != accountId) { "轉出與轉入帳戶不可相同" }
        } else {
            require(categoryId != null) { "請選擇收支分類" }
        }

        val savedId = database.withTransaction {
            val resolvedSubcategoryId = if (type != TransactionType.TRANSFER && subcategoryId != null) {
                subcategoryDao.getById(subcategoryId)
                    ?.takeIf { it.categoryId == categoryId }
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
            val entity = TransactionEntity(
                id = id,
                type = type,
                amount = amount,
                accountId = resolvedAccountId,
                toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                subcategoryId = resolvedSubcategoryId,
                cardId = resolvedCard?.id,
                timestamp = timestamp,
                yearMonth = yearMonth,
                note = note.trim(),
                isRewardEligible = if (resolvedCard != null) isRewardEligible else true,
                discountAmount = safeDiscount,
                discountLabel = safeDiscountLabel,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            if (id == 0L) {
                transactionDao.insert(entity)
            } else {
                transactionDao.update(entity)
                id
            }
        }
        notifyLedgerDataChanged()
        savedId
    }

    /**
     * 依台灣銀行／中信 LINE Pay 常見不回饋規則，批次掃描既有刷卡支出並自動標記不回饋明細（例如超商、全聯、電信費、水電、稅款等）。
     */
    suspend fun autoExcludeNonRewardCardTransactions(): Result<Int> = runCatching {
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

    suspend fun deleteTransaction(transaction: TransactionEntity): Result<Unit> = runCatching {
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
            val deletedCount = transactionDao.deleteById(existing.id)
            require(deletedCount > 0) { "找不到該筆交易，可能已被刪除" }
        }
        notifyLedgerDataChanged()
    }

    // ===== Recurring Expenses (固定開支 / 訂閱費) =====

    fun observeRecurringExpenses(): Flow<List<RecurringExpenseWithDetails>> =
        recurringExpenseDao.observeAllWithDetails()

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
        postImmediatelyForCurrentMonth: Boolean = false
    ): Result<Long> = runCatching {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "請輸入固定開支名稱" }
        require(amount > 0L) { "金額必須大於 0" }
        require(billingDay in 1..31) { "扣款日必須介於 1 至 31 日" }

        val resolvedCard = if (cardId != null) {
            paymentCardDao.getById(cardId) ?: throw IllegalArgumentException("找不到指定的卡片")
        } else {
            null
        }
        val resolvedAccountId = resolvedCard?.linkedAccountId ?: accountId
        val targetAccount = accountDao.getById(resolvedAccountId)
            ?: throw IllegalArgumentException("找不到指定的扣款帳戶")
        require(!targetAccount.isLocked) { "帳戶「${targetAccount.name}」已鎖定不可動用，請先至帳戶頁解鎖" }

        val resolvedCategoryId = categoryId
            ?: categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)?.id
            ?: throw IllegalStateException("找不到支出分類")

        val savedId = recurringMutex.withLock {
            val today = DateAndCurrencyUtils.currentDate()
            val currentYm = YearMonth.from(today)
            val currentYmInt = currentYm.toYearMonthInt()

            database.withTransaction {
                val existing = if (id != 0L) recurringExpenseDao.getById(id) else null
                val initialLastPostedYm = when {
                    existing != null -> existing.lastPostedYearMonth
                    postImmediatelyForCurrentMonth -> currentYmInt
                    else -> {
                        // 若新增時扣款日已過且未勾選「本月立即入帳」，從下個月起自動扣款，避免意外回溯補扣
                        val dueThisMonth = RecurringExpenseSchedule.effectiveBillingDate(currentYm, billingDay)
                        if (today.isAfter(dueThisMonth)) currentYmInt else 0
                    }
                }

                val entity = RecurringExpenseEntity(
                    id = id,
                    name = trimmedName,
                    amount = amount,
                    billingDay = billingDay,
                    accountId = resolvedAccountId,
                    cardId = resolvedCard?.id,
                    categoryId = resolvedCategoryId,
                    note = note.trim(),
                    isActive = isActive,
                    autoRecord = autoRecord,
                    lastPostedYearMonth = initialLastPostedYm,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
                val targetId = if (id == 0L) {
                    recurringExpenseDao.insert(entity)
                } else {
                    recurringExpenseDao.update(entity)
                    id
                }

                if (postImmediatelyForCurrentMonth && (existing == null || existing.lastPostedYearMonth < currentYmInt)) {
                    insertRecurringTransactionInternal(
                        entity = entity.copy(id = targetId),
                        targetYearMonth = currentYm,
                        fallbackCategoryId = resolvedCategoryId
                    )
                    recurringExpenseDao.updateLastPostedYearMonth(targetId, currentYmInt)
                }
                targetId
            }
        }
        if (postImmediatelyForCurrentMonth) {
            notifyLedgerDataChanged()
        }
        savedId
    }

    suspend fun toggleRecurringExpenseActive(item: RecurringExpenseEntity): Result<Unit> =
        recurringMutex.withLock {
            runCatching {
                val latest = recurringExpenseDao.getById(item.id) ?: return@runCatching
                recurringExpenseDao.update(latest.copy(isActive = !latest.isActive))
            }
        }

    suspend fun deleteRecurringExpense(item: RecurringExpenseEntity): Result<Unit> = runCatching {
        recurringExpenseDao.delete(item)
    }

    suspend fun postRecurringExpenseForCurrentMonth(item: RecurringExpenseEntity): Result<Long> =
        recurringMutex.withLock {
            runCatching {
                val currentYm = DateAndCurrencyUtils.currentYearMonth()
                val currentYmInt = currentYm.toYearMonthInt()
                val latest = recurringExpenseDao.getById(item.id)
                    ?: throw IllegalArgumentException("找不到此固定開支項目")
                require(latest.lastPostedYearMonth < currentYmInt) { "本月已完成入帳，無須重複記帳" }
                val linkedAccount = accountDao.getById(latest.accountId)
                    ?: throw IllegalArgumentException("找不到扣款帳戶")
                require(!linkedAccount.isLocked) { "帳戶「${linkedAccount.name}」已鎖定不可動用，無法扣款" }

                val fallbackCatId = latest.categoryId
                    ?: categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)?.id
                    ?: throw IllegalStateException("找不到支出分類")

                val txId = database.withTransaction {
                    val insertedTxId = insertRecurringTransactionInternal(
                        entity = latest,
                        targetYearMonth = currentYm,
                        fallbackCategoryId = fallbackCatId
                    )
                    recurringExpenseDao.updateLastPostedYearMonth(latest.id, currentYmInt)
                    insertedTxId
                }
                notifyLedgerDataChanged()
                txId
            }
        }

    /**
     * 檢查所有已啟用自動記帳的固定開支，補齊先前錯過的月份與當月已達扣款日但尚未入帳之項目。
     * 回傳本次自動入帳筆數。
     */
    suspend fun processDueRecurringExpenses(today: LocalDate = DateAndCurrencyUtils.currentDate()): Result<Int> =
        recurringMutex.withLock {
            runCatching {
                val activeItems = recurringExpenseDao.getActiveAutoRecordOnce()
                val dueItems = activeItems.filter { RecurringExpenseSchedule.isDueForAutoPost(it, today) }
                if (dueItems.isEmpty()) return@runCatching 0

                val fallbackOtherCatId = categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)?.id

                var postedCount = 0
                database.withTransaction {
                    dueItems.forEach { item ->
                        val latest = recurringExpenseDao.getById(item.id) ?: return@forEach
                        val dueMonths = RecurringExpenseSchedule.dueYearMonthsForAutoPost(latest, today)
                        if (dueMonths.isEmpty()) return@forEach
                        val linkedAccount = accountDao.getById(latest.accountId)
                        if (linkedAccount == null || linkedAccount.isLocked) return@forEach
                        val resolvedCatId = latest.categoryId ?: fallbackOtherCatId ?: return@forEach
                        dueMonths.forEach { ym ->
                            insertRecurringTransactionInternal(
                                entity = latest,
                                targetYearMonth = ym,
                                fallbackCategoryId = resolvedCatId
                            )
                            recurringExpenseDao.updateLastPostedYearMonth(latest.id, ym.toYearMonthInt())
                            postedCount += 1
                        }
                    }
                }
                if (postedCount > 0) {
                    notifyLedgerDataChanged()
                }
                postedCount
            }
        }

    private suspend fun insertRecurringTransactionInternal(
        entity: RecurringExpenseEntity,
        targetYearMonth: YearMonth,
        fallbackCategoryId: Long
    ): Long {
        val zone = DateAndCurrencyUtils.ACCOUNTING_ZONE_ID
        val billingDate = RecurringExpenseSchedule.effectiveBillingDate(targetYearMonth, entity.billingDay)
        val timestamp = billingDate.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val finalNote = if (entity.note.isBlank()) {
            "[固定開支] ${entity.name}"
        } else {
            "[固定開支] ${entity.name} · ${entity.note}"
        }
        return transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = entity.amount,
                accountId = entity.accountId,
                toAccountId = null,
                categoryId = entity.categoryId ?: fallbackCategoryId,
                cardId = entity.cardId,
                timestamp = timestamp,
                yearMonth = targetYearMonth.toYearMonthInt(),
                note = finalNote,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    // ===== Backup, Export & Reset（委派至 AccountingBackupAndExportHelper） =====

    suspend fun buildFullBackupJson(): String =
        backupAndExportHelper.buildFullBackupJson()

    fun parseFullBackupJson(rawJson: String): Result<FullBackupSnapshot> =
        backupAndExportHelper.parseFullBackupJson(rawJson)

    suspend fun restoreFromFullBackup(snapshot: FullBackupSnapshot): Result<FullBackupSnapshot> =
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
