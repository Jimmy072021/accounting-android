package com.example.accounting.data.repository

import androidx.room.withTransaction
import com.example.accounting.data.backup.FullBackupSerializer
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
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

    fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>> =
        accountDao.observeAccountsWithBalance()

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
        onTransactionsChanged()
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
        onTransactionsChanged()
    }

    suspend fun toggleAccountLocked(account: AccountEntity): Result<Boolean> = runCatching {
        val nextLocked = !account.isLocked
        accountDao.update(account.copy(isLocked = nextLocked))
        onTransactionsChanged()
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
                    transactionDao.deleteByAccountId(account.id)
                }
                accountDao.delete(account)
            }
            onTransactionsChanged()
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
                    val ymInt = YearMonth.now().toYearMonthInt()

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
        onTransactionsChanged()
        resultPlan
    }

    // ===== Payment Cards (簽帳金融卡 / 信用卡) =====

    fun observeCardsWithStats(currentYearMonth: Int): Flow<List<PaymentCardWithStats>> =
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

    fun observeDiscountSavings(currentYearMonth: Int): Flow<DiscountSavingsSummary> =
        transactionDao.observeDiscountSavings(currentYearMonth)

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

    fun observeTransactionsByCard(card: PaymentCardEntity): Flow<List<TransactionWithDetails>> =
        when (card.cardType) {
            CardType.DEBIT -> transactionDao.observeTransactionsByDebitCard(card.id)
            CardType.CREDIT -> transactionDao.observeTransactionsByCreditCard(card.id, card.linkedAccountId)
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
                    if (txCount > 0) {
                        transactionDao.deleteByAccountId(card.linkedAccountId)
                        transactionsModified = true
                    }
                    paymentCardDao.delete(card)
                    accountDao.getById(card.linkedAccountId)?.let { creditAccount ->
                        accountDao.delete(creditAccount)
                    }
                }
            }
        }
        if (transactionsModified) {
            onTransactionsChanged()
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

    suspend fun saveStockHolding(
        id: Long = 0L,
        symbolInput: String,
        customName: String,
        shares: Double,
        averageCost: Double,
        marketValueAdjustmentTwd: Long = 0L,
        pnlAdjustmentTwd: Long = 0L,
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
        onTransactionsChanged()
        saved
    }

    suspend fun deleteStockHolding(holding: StockHoldingEntity): Result<Unit> = runCatching {
        stockHoldingDao.delete(holding)
        onTransactionsChanged()
    }

    private suspend fun refreshSingleStockPriceInternal(holding: StockHoldingEntity): Result<StockHoldingEntity> =
        runCatching {
            val querySymbol = holding.resolvedSymbol.ifBlank { holding.symbol }
            val quote = stockPriceService.fetchQuote(querySymbol).getOrThrow()
            val updated = holding.copy(
                symbol = quote.inputSymbol,
                resolvedSymbol = quote.resolvedSymbol,
                name = if (holding.name.isBlank() || holding.name == holding.symbol) quote.name else holding.name,
                lastPrice = quote.price,
                previousClose = quote.previousClose,
                currency = quote.currency,
                exchangeRateToTwd = quote.exchangeRateToTwd,
                lastUpdatedAt = quote.fetchedAt
            )
            stockHoldingDao.update(updated)
            updated
        }

    suspend fun refreshSingleStockPrice(holding: StockHoldingEntity): Result<StockHoldingEntity> =
        refreshSingleStockPriceInternal(holding).also { result ->
            if (result.isSuccess) {
                onTransactionsChanged()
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
                onTransactionsChanged()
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
                onTransactionsChanged()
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
            onTransactionsChanged()
        }
        updatedCount
    }

    // ===== Transactions =====

    fun observeMonthlyTransactions(
        yearMonth: Int,
        query: String = ""
    ): Flow<List<TransactionWithDetails>> =
        transactionDao.observeMonthlyTransactions(yearMonth, escapeSqlLikeQuery(query.trim()))

    fun observeTransactionsByAccount(accountId: Long): Flow<List<TransactionWithDetails>> =
        transactionDao.observeTransactionsByAccount(accountId)

    fun observeMonthlyAggregate(yearMonth: Int): Flow<MonthlyAggregate> =
        transactionDao.observeMonthlyAggregate(yearMonth)

    fun observeCarryOverBalanceBefore(targetYearMonth: Int): Flow<Long> =
        transactionDao.observeCarryOverBalanceBefore(targetYearMonth)

    fun observeMonthlyExpenseByCategory(yearMonth: Int): Flow<List<CategoryExpenseSummary>> =
        transactionDao.observeMonthlyExpenseByCategory(yearMonth)

    fun observeMonthlyIncomeByCategory(yearMonth: Int): Flow<List<CategoryExpenseSummary>> =
        transactionDao.observeMonthlyIncomeByCategory(yearMonth)

    fun observeMonthlyExpenseBySubcategory(
        yearMonth: Int,
        categoryId: Long
    ): Flow<List<SubcategoryExpenseSummary>> =
        transactionDao.observeMonthlyExpenseBySubcategory(yearMonth, categoryId)

    fun observeMonthlyAllSubcategoryExpenses(yearMonth: Int): Flow<List<SubcategoryExpenseSummary>> =
        transactionDao.observeMonthlyAllSubcategoryExpenses(yearMonth)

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

        val sourceAccount = accountDao.getById(resolvedAccountId)
            ?: throw IllegalArgumentException("找不到指定的帳戶")
        require(!sourceAccount.isLocked) { "帳戶「${sourceAccount.name}」已鎖定不可動用，請先至帳戶頁解鎖" }

        if (type == TransactionType.TRANSFER && toAccountId != null) {
            val targetAccount = accountDao.getById(toAccountId)
                ?: throw IllegalArgumentException("找不到指定的轉入帳戶")
            require(!targetAccount.isLocked) { "帳戶「${targetAccount.name}」已鎖定不可動用，請先至帳戶頁解鎖" }
        }

        val now = System.currentTimeMillis()
        val existing = if (id != 0L) transactionDao.getById(id) else null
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
        val savedId = if (id == 0L) {
            transactionDao.insert(entity)
        } else {
            transactionDao.update(entity)
            id
        }
        onTransactionsChanged()
        savedId
    }

    /**
     * 依台灣銀行／中信 LINE Pay 常見不回饋規則，批次掃描既有刷卡支出並自動標記不回饋明細（例如超商、全聯、電信費、水電、稅款等）。
     */
    suspend fun autoExcludeNonRewardCardTransactions(): Result<Int> = runCatching {
        val allTransactions = transactionDao.getAllOnce()
        val categoriesById = categoryDao.getAllOnce().associateBy { it.id }
        val subcategoriesById = subcategoryDao.getAllOnce().associateBy { it.id }
        val now = System.currentTimeMillis()
        var updatedCount = 0

        database.withTransaction {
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
                        transactionDao.update(
                            tx.copy(
                                isRewardEligible = false,
                                updatedAt = now
                            )
                        )
                        updatedCount += 1
                    }
                }
            }
        }
        if (updatedCount > 0) {
            onTransactionsChanged()
        }
        updatedCount
    }

    suspend fun deleteTransaction(transaction: TransactionEntity): Result<Unit> = runCatching {
        transactionDao.delete(transaction)
        onTransactionsChanged()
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

        val today = LocalDate.now()
        val currentYm = YearMonth.from(today)
        val currentYmInt = currentYm.toYearMonthInt()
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

        val savedId = database.withTransaction {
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
        if (postImmediatelyForCurrentMonth) {
            onTransactionsChanged()
        }
        savedId
    }

    suspend fun toggleRecurringExpenseActive(item: RecurringExpenseEntity): Result<Unit> = runCatching {
        recurringExpenseDao.update(item.copy(isActive = !item.isActive))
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
                onTransactionsChanged()
                txId
            }
        }

    /**
     * 檢查所有已啟用自動記帳的固定開支，若當月已達扣款日且尚未入帳，自動建立支出紀錄。
     * 回傳本次自動入帳筆數。
     */
    suspend fun processDueRecurringExpenses(today: LocalDate = LocalDate.now()): Result<Int> =
        recurringMutex.withLock {
            runCatching {
                val activeItems = recurringExpenseDao.getActiveAutoRecordOnce()
                val dueItems = activeItems.filter { RecurringExpenseSchedule.isDueForAutoPost(it, today) }
                if (dueItems.isEmpty()) return@runCatching 0

                val currentYm = YearMonth.from(today)
                val currentYmInt = currentYm.toYearMonthInt()
                val fallbackOtherCatId = categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)?.id

                var postedCount = 0
                database.withTransaction {
                    dueItems.forEach { item ->
                        val latest = recurringExpenseDao.getById(item.id) ?: return@forEach
                        if (!RecurringExpenseSchedule.isDueForAutoPost(latest, today)) return@forEach
                        val linkedAccount = accountDao.getById(latest.accountId)
                        if (linkedAccount == null || linkedAccount.isLocked) return@forEach
                        val resolvedCatId = latest.categoryId ?: fallbackOtherCatId ?: return@forEach
                        insertRecurringTransactionInternal(
                            entity = latest,
                            targetYearMonth = currentYm,
                            fallbackCategoryId = resolvedCatId
                        )
                        recurringExpenseDao.updateLastPostedYearMonth(latest.id, currentYmInt)
                        postedCount += 1
                    }
                }
                if (postedCount > 0) {
                    onTransactionsChanged()
                }
                postedCount
            }
        }

    private suspend fun insertRecurringTransactionInternal(
        entity: RecurringExpenseEntity,
        targetYearMonth: YearMonth,
        fallbackCategoryId: Long
    ): Long {
        val zone = ZoneId.systemDefault()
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

    // ===== Backup, Export & Reset =====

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
        internal fun escapeSqlLikeQuery(query: String): String {
            if (query.isEmpty()) return query
            return query
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
        }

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
