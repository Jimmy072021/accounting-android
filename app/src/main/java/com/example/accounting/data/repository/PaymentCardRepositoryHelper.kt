package com.example.accounting.data.repository

import androidx.room.withTransaction
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.model.DiscountSavingsSummary
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.calculator.CardRewardCalculator
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine

/**
 * 支付卡片（簽帳金融卡／信用卡）與回饋手動紀錄之資料存取協作模組。
 */
internal class PaymentCardRepositoryHelper(
    private val database: AccountingDatabase,
    private val deleteAccountTransactionsSafely: suspend (AccountEntity) -> Unit,
    private val saveCreditCardBillTransfer: suspend (fromAccountId: Long, toAccountId: Long, amount: Long, note: String) -> Result<Long>,
    private val onLedgerDataChanged: () -> Unit
) {
    private val accountDao = database.accountDao()
    private val transactionDao = database.transactionDao()
    private val paymentCardDao = database.paymentCardDao()
    private val recurringExpenseDao = database.recurringExpenseDao()
    private val manualRewardDao = database.manualRewardDao()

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
        }.catch { emit(emptyList()) }

    fun observeDiscountSavings(currentYearMonth: Int): Flow<DiscountSavingsSummary> =
        transactionDao.observeDiscountSavings(currentYearMonth)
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
    ): Result<Long> = runCatchingCancellable {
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
        val savedId = if (id > 0L) {
            manualRewardDao.update(entity)
            id
        } else {
            manualRewardDao.insert(entity)
        }
        onLedgerDataChanged()
        savedId
    }

    suspend fun deleteManualReward(entry: ManualRewardEntity): Result<Unit> = runCatchingCancellable {
        manualRewardDao.delete(entry)
        onLedgerDataChanged()
    }

    fun observeTransactionsByCard(card: PaymentCardEntity): Flow<List<TransactionWithDetails>> =
        when (card.cardType) {
            CardType.DEBIT -> transactionDao.observeTransactionsByDebitCard(card.id)
            CardType.CREDIT -> transactionDao.observeTransactionsByCreditCard(card.id, card.linkedAccountId)
        }.catch { emit(emptyList()) }

    private data class SanitizedRewardParams(
        val calcMode: CardRewardCalcMode,
        val ratePercent: Double,
        val spendUnit: Long,
        val unitsPerSpend: Double,
        val minTx: Long,
        val minMonthly: Long,
        val thresholdMode: CardRewardThresholdMode,
        val basis: CardRewardBasis,
        val rounding: CardRewardRounding,
        val cleanRewardName: String
    )

    private fun sanitizeRewardParams(
        rewardType: CardRewardType,
        rewardRatePercent: Double,
        rewardName: String,
        rewardCalcMode: CardRewardCalcMode,
        rewardSpendUnit: Long,
        rewardUnitsPerSpend: Double,
        rewardMinTxAmount: Long,
        rewardMinMonthlySpend: Long,
        rewardThresholdMode: CardRewardThresholdMode,
        rewardBasis: CardRewardBasis,
        rewardRounding: CardRewardRounding
    ): SanitizedRewardParams {
        val isNoReward = rewardType == CardRewardType.NONE
        val calcMode = if (isNoReward) CardRewardCalcMode.PERCENTAGE else rewardCalcMode
        return SanitizedRewardParams(
            calcMode = calcMode,
            ratePercent = if (isNoReward || calcMode != CardRewardCalcMode.PERCENTAGE) {
                0.0
            } else {
                rewardRatePercent.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(100.0) ?: 0.0
            },
            spendUnit = if (isNoReward || calcMode != CardRewardCalcMode.SPEND_PER_UNIT) {
                0L
            } else {
                rewardSpendUnit.coerceIn(0L, 1_000_000L)
            },
            unitsPerSpend = if (isNoReward || calcMode != CardRewardCalcMode.SPEND_PER_UNIT) {
                1.0
            } else {
                rewardUnitsPerSpend.takeIf { it.isFinite() && it > 0.0 }?.coerceAtMost(100_000.0) ?: 1.0
            },
            minTx = if (isNoReward) 0L else rewardMinTxAmount.coerceIn(0L, 10_000_000L),
            minMonthly = if (isNoReward) 0L else rewardMinMonthlySpend.coerceIn(0L, 100_000_000L),
            thresholdMode = if (isNoReward) CardRewardThresholdMode.FULL_WHEN_MET else rewardThresholdMode,
            basis = if (isNoReward) CardRewardBasis.MONTHLY_TOTAL else rewardBasis,
            rounding = if (isNoReward) CardRewardRounding.ROUND else rewardRounding,
            cleanRewardName = if (isNoReward) "" else rewardName.trim().take(20)
        )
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
    ): Result<Long> = runCatchingCancellable {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "卡片名稱不可為空" }
        val cleanBankCode = bankCode?.trim()?.takeIf { it.isNotEmpty() }
        val cleanDigits = lastFourDigits.filter { it.isDigit() }.take(4)
        val reward = sanitizeRewardParams(
            rewardType, rewardRatePercent, rewardName, rewardCalcMode,
            rewardSpendUnit, rewardUnitsPerSpend, rewardMinTxAmount,
            rewardMinMonthlySpend, rewardThresholdMode, rewardBasis, rewardRounding
        )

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
                            rewardRatePercent = reward.ratePercent,
                            rewardName = reward.cleanRewardName,
                            rewardCalcMode = reward.calcMode,
                            rewardSpendUnit = reward.spendUnit,
                            rewardUnitsPerSpend = reward.unitsPerSpend,
                            rewardMinTxAmount = reward.minTx,
                            rewardMinMonthlySpend = reward.minMonthly,
                            rewardThresholdMode = reward.thresholdMode,
                            rewardBasis = reward.basis,
                            rewardRounding = reward.rounding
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
                            rewardRatePercent = reward.ratePercent,
                            rewardName = reward.cleanRewardName,
                            rewardCalcMode = reward.calcMode,
                            rewardSpendUnit = reward.spendUnit,
                            rewardUnitsPerSpend = reward.unitsPerSpend,
                            rewardMinTxAmount = reward.minTx,
                            rewardMinMonthlySpend = reward.minMonthly,
                            rewardThresholdMode = reward.thresholdMode,
                            rewardBasis = reward.basis,
                            rewardRounding = reward.rounding
                        )
                    )
                }
            }
        }.also {
            onLedgerDataChanged()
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
    ): Result<Unit> = runCatchingCancellable {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "卡片名稱不可為空" }
        val cleanBankCode = bankCode?.trim()?.takeIf { it.isNotEmpty() }
        val cleanDigits = lastFourDigits.filter { it.isDigit() }.take(4)
        val reward = sanitizeRewardParams(
            rewardType, rewardRatePercent, rewardName, rewardCalcMode,
            rewardSpendUnit, rewardUnitsPerSpend, rewardMinTxAmount,
            rewardMinMonthlySpend, rewardThresholdMode, rewardBasis, rewardRounding
        )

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
                            rewardRatePercent = reward.ratePercent,
                            rewardName = reward.cleanRewardName,
                            rewardCalcMode = reward.calcMode,
                            rewardSpendUnit = reward.spendUnit,
                            rewardUnitsPerSpend = reward.unitsPerSpend,
                            rewardMinTxAmount = reward.minTx,
                            rewardMinMonthlySpend = reward.minMonthly,
                            rewardThresholdMode = reward.thresholdMode,
                            rewardBasis = reward.basis,
                            rewardRounding = reward.rounding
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
                            rewardRatePercent = reward.ratePercent,
                            rewardName = reward.cleanRewardName,
                            rewardCalcMode = reward.calcMode,
                            rewardSpendUnit = reward.spendUnit,
                            rewardUnitsPerSpend = reward.unitsPerSpend,
                            rewardMinTxAmount = reward.minTx,
                            rewardMinMonthlySpend = reward.minMonthly,
                            rewardThresholdMode = reward.thresholdMode,
                            rewardBasis = reward.basis,
                            rewardRounding = reward.rounding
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
        onLedgerDataChanged()
    }

    suspend fun deletePaymentCard(
        card: PaymentCardEntity,
        deleteRelatedTransactions: Boolean
    ): Result<Unit> = runCatchingCancellable {
        var transactionsModified = false
        database.withTransaction {
            when (card.cardType) {
                CardType.DEBIT -> {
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
            onLedgerDataChanged()
        }
    }

    suspend fun payCreditCardBill(
        card: PaymentCardEntity,
        fromAccountId: Long,
        amount: Long,
        note: String = ""
    ): Result<Long> = runCatchingCancellable {
        require(card.cardType == CardType.CREDIT) { "僅信用卡可執行繳卡費" }
        require(amount > 0L) { "繳款金額必須大於 0" }
        require(fromAccountId != card.linkedAccountId) { "扣款帳戶不可與信用卡相同" }

        val finalNote = note.trim().ifBlank { "繳納${card.name}卡費" }
        saveCreditCardBillTransfer(fromAccountId, card.linkedAccountId, amount, finalNote).getOrThrow()
    }
}
