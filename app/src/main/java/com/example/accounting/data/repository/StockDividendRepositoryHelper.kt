package com.example.accounting.data.repository

import androidx.room.withTransaction
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.domain.calculator.StockDividendCalculator
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import java.math.BigDecimal

data class DividendReceiveResult(
    val dividendId: Long,
    val netAmountTwd: Long,
    val recoveryTransactionId: Long?
)

data class DividendReinvestResult(
    val dividendId: Long,
    val holding: StockHoldingEntity,
    val reinvestedShares: Long
)

/**
 * 除權息／配息紀錄管理、一鍵領息入帳（可選自動寫入股利收入交易）、取消入帳與股利再投入之資料協作模組。
 */
internal class StockDividendRepositoryHelper(
    private val database: AccountingDatabase,
    private val onLedgerDataChanged: () -> Unit
) {
    private val stockDividendDao = database.stockDividendDao()
    private val stockHoldingDao = database.stockHoldingDao()
    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()

    fun observeAllDividends(): Flow<List<StockDividendEntity>> =
        stockDividendDao.observeAll().catch { emit(emptyList()) }

    fun observeDividendsByHolding(holdingId: Long): Flow<List<StockDividendEntity>> =
        stockDividendDao.observeByHolding(holdingId).catch { emit(emptyList()) }

    suspend fun getAllDividendsOnce(): List<StockDividendEntity> =
        stockDividendDao.getAllOnce()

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
    ): Result<StockDividendEntity> = runCatchingCancellable {
        require(sharesHeldAtExDate > 0L) { "除息日持有股數必須大於 0" }
        require(dividendPerShare.isFinite() && dividendPerShare > 0.0) { "每股配息金額必須大於 0" }
        require(remittanceFee >= 0L) { "跨行匯費不可為負數" }
        require(healthInsuranceFee >= 0L) { "二代健保補充保費不可為負數" }

        val saved = database.withTransaction {
            val holding = stockHoldingDao.getById(holdingId)
                ?: throw IllegalArgumentException("找不到對應的股票持股")
            val existing = if (id != 0L) stockDividendDao.getById(id) else null
            if (existing?.isReceived == true) {
                throw IllegalStateException("此配息已入帳，請先取消入帳後再修改金額與股數")
            }

            val resolvedGross = (grossAmountOverride ?: StockDividendCalculator.estimateGrossDividendTwd(
                sharesHeldAtExDate = sharesHeldAtExDate,
                dividendPerShare = dividendPerShare
            )).coerceAtLeast(0L)
            val resolvedNet = StockDividendCalculator.calculateNetDividendTwd(
                grossAmountTwd = resolvedGross,
                remittanceFeeTwd = remittanceFee,
                healthInsuranceFeeTwd = healthInsuranceFee
            )
            val validDepositAccountId = depositAccountId?.takeIf { accountDao.getById(it) != null }

            val entity = StockDividendEntity(
                id = existing?.id ?: 0L,
                holdingId = holding.id,
                symbol = holding.symbol,
                exDividendDate = exDividendDate,
                paymentDate = paymentDate?.takeIf { it > 0L },
                sharesHeldAtExDate = sharesHeldAtExDate,
                dividendPerShare = dividendPerShare,
                grossAmount = resolvedGross,
                remittanceFee = remittanceFee,
                healthInsuranceFee = healthInsuranceFee,
                netAmount = resolvedNet,
                status = existing?.status ?: StockDividendEntity.STATUS_ESTIMATED,
                isReinvested = existing?.isReinvested ?: false,
                reinvestedShares = existing?.reinvestedShares,
                depositAccountId = validDepositAccountId,
                recoveryTransactionId = existing?.recoveryTransactionId,
                note = note.trim().take(200)
            )
            if (existing == null) {
                val newId = stockDividendDao.insert(entity)
                entity.copy(id = newId)
            } else {
                stockDividendDao.update(entity)
                entity
            }
        }
        onLedgerDataChanged()
        saved
    }

    suspend fun deleteStockDividend(dividend: StockDividendEntity): Result<Unit> = runCatchingCancellable {
        database.withTransaction {
            val existing = stockDividendDao.getById(dividend.id)
                ?: throw IllegalArgumentException("找不到該筆配息紀錄")
            if (existing.isReceived && existing.recoveryTransactionId != null) {
                throw IllegalStateException("此配息已連動股利收入交易，請先取消入帳後再刪除")
            }
            stockDividendDao.delete(existing)
        }
        onLedgerDataChanged()
    }

    /**
     * 將預估配息標記為「已入帳（RECEIVED）」，可選自動於指定帳戶建立股利收入交易並回補餘額。
     */
    suspend fun markDividendReceived(
        dividendId: Long,
        depositAccountId: Long? = null,
        remittanceFee: Long,
        healthInsuranceFee: Long = 0L,
        grossAmountOverride: Long? = null,
        paymentDate: Long? = null,
        createIncomeTransaction: Boolean = true,
        note: String = ""
    ): Result<DividendReceiveResult> = runCatchingCancellable {
        require(remittanceFee >= 0L) { "跨行匯費不可為負數" }
        require(healthInsuranceFee >= 0L) { "二代健保補充保費不可為負數" }

        val result = database.withTransaction {
            val existing = stockDividendDao.getById(dividendId)
                ?: throw IllegalArgumentException("找不到指定的配息紀錄")
            require(!existing.isReceived) { "此筆配息已標記為入帳" }

            val holding = stockHoldingDao.getById(existing.holdingId)
            val resolvedGross = (grossAmountOverride ?: existing.grossAmount).coerceAtLeast(0L)
            val resolvedNet = StockDividendCalculator.calculateNetDividendTwd(
                grossAmountTwd = resolvedGross,
                remittanceFeeTwd = remittanceFee,
                healthInsuranceFeeTwd = healthInsuranceFee
            )
            val resolvedPaymentDate = paymentDate?.takeIf { it > 0L }
                ?: existing.paymentDate
                ?: System.currentTimeMillis()

            var resolvedAccountId = depositAccountId ?: existing.depositAccountId
            var recoveryTxId: Long? = null

            if (createIncomeTransaction && resolvedNet > 0L) {
                val targetAccount = when {
                    resolvedAccountId != null -> accountDao.getById(resolvedAccountId)
                        ?: throw IllegalArgumentException("找不到指定的入帳帳戶")
                    else -> accountDao.getAllOnce().firstOrNull {
                        it.type != AccountType.CREDIT_CARD && !it.isLocked
                    } ?: throw IllegalStateException("目前沒有可用的未鎖定帳戶可入帳，請先解鎖帳戶")
                }
                require(!targetAccount.isLocked) {
                    "入帳帳戶「${targetAccount.name}」已鎖定不可動用，請先解鎖或改選其他帳戶"
                }
                require(targetAccount.type != AccountType.CREDIT_CARD) {
                    "股利入帳帳戶不可為信用卡帳戶，請改選銀行或現金帳戶"
                }
                resolvedAccountId = targetAccount.id

                val incomeCategories = categoryDao.getAllOnce().filter { it.type == CategoryType.INCOME }
                val dividendCategory = incomeCategories.firstOrNull { cat ->
                    cat.name.contains("投資") || cat.name.contains("股利") || cat.name.contains("配息")
                } ?: categoryDao.getFallbackOtherCategory(CategoryType.INCOME)
                    ?: incomeCategories.firstOrNull()

                val holdingLabel = holding?.name?.takeIf { it.isNotBlank() && it != existing.symbol }
                    ?.let { "${existing.symbol} $it" }
                    ?: existing.symbol
                val feeDetail = buildList {
                    if (remittanceFee > 0L) add("匯費 ${DateAndCurrencyUtils.formatAmount(remittanceFee, false)}")
                    if (healthInsuranceFee > 0L) add("二代健保 ${DateAndCurrencyUtils.formatAmount(healthInsuranceFee, false)}")
                }.joinToString("、")
                val userNote = note.trim().ifBlank { existing.note.trim() }
                val txNote = buildString {
                    append("股利入帳：$holdingLabel")
                    if (feeDetail.isNotEmpty()) append("（扣 $feeDetail）")
                    if (userNote.isNotEmpty()) append(" · $userNote")
                }.take(160)

                val now = System.currentTimeMillis()
                recoveryTxId = transactionDao.insert(
                    TransactionEntity(
                        type = TransactionType.INCOME,
                        amount = resolvedNet,
                        accountId = targetAccount.id,
                        toAccountId = null,
                        categoryId = dividendCategory?.id,
                        subcategoryId = null,
                        cardId = null,
                        timestamp = resolvedPaymentDate,
                        yearMonth = DateAndCurrencyUtils.timestampToYearMonthInt(resolvedPaymentDate),
                        note = txNote,
                        isRewardEligible = false,
                        isReimbursementSettlement = false,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }

            val updated = existing.copy(
                paymentDate = resolvedPaymentDate,
                grossAmount = resolvedGross,
                remittanceFee = remittanceFee,
                healthInsuranceFee = healthInsuranceFee,
                netAmount = resolvedNet,
                status = StockDividendEntity.STATUS_RECEIVED,
                depositAccountId = resolvedAccountId,
                recoveryTransactionId = recoveryTxId,
                note = note.trim().ifBlank { existing.note }.take(200)
            )
            stockDividendDao.update(updated)

            DividendReceiveResult(
                dividendId = updated.id,
                netAmountTwd = resolvedNet,
                recoveryTransactionId = recoveryTxId
            )
        }
        onLedgerDataChanged()
        result
    }

    /**
     * 取消已入帳狀態（回退為預估），並可選擇一併刪除對應的股利收入交易。
     */
    suspend fun unmarkDividendReceived(
        dividendId: Long,
        deleteIncomeTransaction: Boolean = true
    ): Result<Unit> = runCatchingCancellable {
        database.withTransaction {
            val existing = stockDividendDao.getById(dividendId)
                ?: throw IllegalArgumentException("找不到指定的配息紀錄")
            require(existing.isReceived) { "此筆配息尚未入帳" }

            val recoveryTxId = existing.recoveryTransactionId
            stockDividendDao.markEstimated(existing.id)

            if (deleteIncomeTransaction && recoveryTxId != null) {
                val recoveryTx = transactionDao.getById(recoveryTxId)
                if (recoveryTx != null) {
                    val account = accountDao.getById(recoveryTx.accountId)
                    if (account != null) {
                        require(!account.isLocked) {
                            "入帳帳戶「${account.name}」已鎖定不可動用，請先解鎖後再取消入帳"
                        }
                    }
                    transactionDao.deleteById(recoveryTx.id)
                }
            }
        }
        onLedgerDataChanged()
    }

    /**
     * 股利再投入（DRIP）：更新對應持股的總股數與加權平均成本，並標記該筆配息為已再投入。
     */
    suspend fun reinvestDividend(
        dividendId: Long,
        reinvestedShares: Long,
        reinvestTotalCostOriginal: Double? = null
    ): Result<DividendReinvestResult> = runCatchingCancellable {
        require(reinvestedShares > 0L) { "再投入買進股數必須大於 0" }
        val result = database.withTransaction {
            val existing = stockDividendDao.getById(dividendId)
                ?: throw IllegalArgumentException("找不到指定的配息紀錄")
            require(existing.isReceived) { "請先將此筆配息標記為已入帳，再執行股利再投入" }
            require(!existing.isReinvested) { "此筆配息已完成股利再投入" }

            val holding = stockHoldingDao.getById(existing.holdingId)
                ?: throw IllegalArgumentException("找不到對應的股票持股")

            val effectiveCostOriginal = when {
                reinvestTotalCostOriginal != null && reinvestTotalCostOriginal.isFinite() && reinvestTotalCostOriginal >= 0.0 ->
                    BigDecimal.valueOf(reinvestTotalCostOriginal)
                holding.currency.equals("TWD", ignoreCase = true) ->
                    BigDecimal.valueOf(existing.netAmount.coerceAtLeast(0L))
                holding.exchangeRateToTwd > 0.0 ->
                    BigDecimal.valueOf(existing.netAmount.coerceAtLeast(0L) / holding.exchangeRateToTwd)
                else -> BigDecimal.ZERO
            }

            val (newShares, newAvgCost) = StockDividendCalculator.calculateReinvestedPosition(
                currentShares = holding.shares,
                currentAverageCost = holding.averageCost,
                reinvestedShares = reinvestedShares,
                reinvestTotalCostOriginal = effectiveCostOriginal
            )

            // 若持股原有分批零股明細，同步附加本次再投入股數以保持總股數一致
            val updatedLotSpec = if (holding.lotSharesSpec.isNotBlank()) {
                val existingLots = StockValuationCalculator.parseLotSharesSpec(holding.lotSharesSpec)
                if (existingLots.isNotEmpty()) {
                    StockValuationCalculator.formatLotSharesSpec(existingLots + reinvestedShares.toDouble())
                } else {
                    ""
                }
            } else {
                ""
            }

            val updatedHolding = holding.copy(
                shares = newShares,
                averageCost = newAvgCost,
                lotSharesSpec = updatedLotSpec
            )
            stockHoldingDao.update(updatedHolding)
            stockDividendDao.markReinvested(existing.id, reinvestedShares)

            DividendReinvestResult(
                dividendId = existing.id,
                holding = updatedHolding,
                reinvestedShares = reinvestedShares
            )
        }
        onLedgerDataChanged()
        result
    }
}
