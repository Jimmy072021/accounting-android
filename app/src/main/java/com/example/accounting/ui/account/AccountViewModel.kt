package com.example.accounting.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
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
import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.CardPortfolioSummary
import com.example.accounting.data.local.model.DiscountSavingsSummary
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.ReimbursableSplitWithParent
import com.example.accounting.data.local.model.RewardHubSummary
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.data.remote.StockQuote
import com.example.accounting.data.repository.AccountingRepository
import com.example.accounting.data.repository.ReconcileMode
import com.example.accounting.domain.calculator.AccountLockBalanceSummary
import com.example.accounting.domain.calculator.AnnualDividendSummary
import com.example.accounting.domain.calculator.RolloverBalanceCalculator
import com.example.accounting.domain.calculator.StockDividendCalculator
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class AssetSectionTab(val label: String) {
    ACCOUNTS("帳戶"),
    CARDS("卡片"),
    REWARDS("回饋"),
    STOCKS("股票")
}

data class AccountUiState(
    val activeTab: AssetSectionTab = AssetSectionTab.ACCOUNTS,
    val currentMonthNumber: Int = DateAndCurrencyUtils.currentYearMonth().monthValue,
    val accounts: List<AccountWithBalance> = emptyList(),
    val accountTotalBalance: Long = 0L,
    val accountLockSummary: AccountLockBalanceSummary = AccountLockBalanceSummary(),
    val cardPortfolio: CardPortfolioSummary = CardPortfolioSummary(),
    val discountSavings: DiscountSavingsSummary = DiscountSavingsSummary(),
    val rewardHub: RewardHubSummary = RewardHubSummary(),
    val creditCardDebt: Long = 0L,
    val stockPortfolio: StockPortfolioSummary = StockPortfolioSummary(),
    val stockDividends: List<StockDividendEntity> = emptyList(),
    val annualDividendSummary: AnnualDividendSummary = AnnualDividendSummary(
        year = DateAndCurrencyUtils.currentDate().year
    ),
    val totalAssets: Long = 0L,
    val isRefreshingStocks: Boolean = false,
    val isSyncingAccounts: Boolean = false,
    val accountsLastSyncedAt: Long = 0L,
    val lastAutoRepairedLegacyCount: Int = 0,
    val selectedAccountId: Long? = null,
    val selectedAccount: AccountWithBalance? = null,
    val selectedAccountTransactions: List<TransactionWithDetails> = emptyList(),
    val selectedCardId: Long? = null,
    val selectedCard: PaymentCardWithStats? = null,
    val selectedCardTransactions: List<TransactionWithDetails> = emptyList(),
    val pendingReimbursableSplits: List<ReimbursableSplitWithParent> = emptyList(),
    val settledReimbursableSplits: List<ReimbursableSplitWithParent> = emptyList(),
    val pendingReimbursableTotal: Long = 0L,
    val feedbackMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModel(
    appContainer: AppContainer
) : ViewModel() {

    private val appContainerRef = appContainer
    private val repository = appContainer.repository
    private val rewardRuleManager = appContainer.rewardExclusionRuleManager
    private val cardPresetManager = appContainer.cardPresetSyncManager
    private val activeTabFlow = MutableStateFlow(AssetSectionTab.ACCOUNTS)
    private val selectedAccountIdFlow = MutableStateFlow<Long?>(null)
    private val selectedCardFlow = MutableStateFlow<PaymentCardEntity?>(null)
    private val activeRefreshCountFlow = MutableStateFlow(0)
    private val accountSyncStateFlow = MutableStateFlow(AccountSyncState())
    private val feedbackMessageFlow = MutableStateFlow<String?>(null)
    private var lookupJob: Job? = null

    val rewardRulesUrl: StateFlow<String> = rewardRuleManager.configuredUrl
    val isSyncingRewardRules: StateFlow<Boolean> = rewardRuleManager.isSyncing
    val rewardRulesLastSyncedAt: StateFlow<Long> = rewardRuleManager.lastSyncedAt

    val cardPresetsUrl: StateFlow<String> = cardPresetManager.configuredUrl
    val isSyncingCardPresets: StateFlow<Boolean> = cardPresetManager.isSyncing
    val cardPresetsLastSyncedAt: StateFlow<Long> = cardPresetManager.lastSyncedAt
    val stockOcrBetaEnabled: StateFlow<Boolean> = appContainer.stockOcrBetaEnabled
    val stockValuationConfig: StateFlow<StockValuationConfig> = appContainer.stockValuationConfig

    private val currentYearMonthFlow = MutableStateFlow(DateAndCurrencyUtils.currentYearMonth())

    private val cardsWithStatsFlow = currentYearMonthFlow.flatMapLatest { ym ->
        repository.observeCardsWithStats(ym.toYearMonthInt())
    }

    private val discountSavingsFlow = currentYearMonthFlow.flatMapLatest { ym ->
        repository.observeDiscountSavings(ym.toYearMonthInt())
    }

    private val selectedAccountTxFlow = selectedAccountIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeTransactionsByAccount(id)
    }

    private val selectedCardTxFlow = selectedCardFlow.flatMapLatest { card ->
        if (card == null) flowOf(emptyList()) else repository.observeTransactionsByCard(card)
    }

    private val refreshBundleFlow = combine(
        activeRefreshCountFlow.map { it > 0 },
        accountSyncStateFlow
    ) { refreshingStocks, accountSync ->
        RefreshBundle(
            refreshingStocks = refreshingStocks,
            accountSync = accountSync
        )
    }

    private val stockBundleFlow = combine(
        repository.observeStockHoldings(),
        repository.observeAllStockDividends(),
        stockValuationConfig
    ) { stockEntities, dividends, valuationConfig ->
        val receivedByHolding = StockDividendCalculator.sumReceivedNetDividendsByHolding(dividends)
        val portfolio = StockValuationCalculator.summarize(
            holdings = stockEntities,
            config = valuationConfig,
            receivedDividendsByHoldingId = receivedByHolding
        )
        val annualSummary = StockDividendCalculator.summarizeAnnualDividends(
            dividends = dividends,
            year = DateAndCurrencyUtils.currentDate().year
        )
        StockBundle(
            portfolio = portfolio,
            dividends = dividends,
            annualDividendSummary = annualSummary
        )
    }

    private val baseAssetsFlow = combine(
        activeTabFlow,
        repository.observeAccountsWithBalance(),
        cardsWithStatsFlow,
        stockBundleFlow,
        refreshBundleFlow
    ) { tab, allAccounts, cards, stockBundle, refresh ->
        val regularAccounts = allAccounts.filter { it.account.type != AccountType.CREDIT_CARD }
        val cardSummary = CardPortfolioSummary(
            cards = cards,
            totalMonthlySpent = cards.sumOf { it.monthlySpent },
            totalAccumulatedSpent = cards.sumOf { it.totalSpent },
            totalCreditLimit = cards.filter { it.card.cardType == CardType.CREDIT }.sumOf { it.card.creditLimit },
            totalCreditUsed = cards.filter { it.card.cardType == CardType.CREDIT }.sumOf { it.usedCreditLimit }
        )
        AssetsBundle(
            tab = tab,
            regularAccounts = regularAccounts,
            cardSummary = cardSummary,
            stockPortfolio = stockBundle.portfolio,
            stockDividends = stockBundle.dividends,
            annualDividendSummary = stockBundle.annualDividendSummary,
            refreshingStocks = refresh.refreshingStocks,
            accountSync = refresh.accountSync
        )
    }

    private val selectionBundleFlow = combine(
        selectedAccountIdFlow,
        selectedAccountTxFlow,
        selectedCardFlow,
        selectedCardTxFlow,
        feedbackMessageFlow
    ) { accountId, accountTx, card, cardTx, message ->
        SelectionBundle(accountId, accountTx, card?.id, cardTx, message)
    }

    private val rewardsAndReimbursableBundleFlow = combine(
        discountSavingsFlow,
        repository.observeManualRewards(),
        repository.observeAllReimbursableSplits()
    ) { discountSavings, manualRewards, allReimbursableSplits ->
        RewardsAndReimbursableBundle(
            discountSavings = discountSavings,
            manualRewards = manualRewards,
            allReimbursableSplits = allReimbursableSplits
        )
    }

    val uiState: StateFlow<AccountUiState> = combine(
        baseAssetsFlow,
        selectionBundleFlow,
        rewardsAndReimbursableBundleFlow,
        currentYearMonthFlow
    ) { assets, sel, rewardsAndSplits, currentYm ->
        val selectedAccount = assets.regularAccounts.firstOrNull { it.account.id == sel.selectedAccountId }
        val selectedCard = assets.cardSummary.cards.firstOrNull { it.card.id == sel.selectedCardId }
        val accountTotal = assets.regularAccounts.sumOf { it.currentBalance }
        val stockTotal = assets.stockPortfolio.totalMarketValueTwd
        val creditDebt = assets.cardSummary.totalCreditUsed
        val rewardHub = RewardHubSummary(
            cardPortfolio = assets.cardSummary,
            manualRewards = rewardsAndSplits.manualRewards,
            discountSavings = rewardsAndSplits.discountSavings,
            currentYearMonth = currentYm.toYearMonthInt()
        )
        val pendingSplits = rewardsAndSplits.allReimbursableSplits.filter { !it.split.isSettled }
        val settledSplits = rewardsAndSplits.allReimbursableSplits.filter { it.split.isSettled }
        val accountLockSummary = RolloverBalanceCalculator.calculateAccountLockSummary(assets.regularAccounts)
        AccountUiState(
            activeTab = assets.tab,
            currentMonthNumber = currentYm.monthValue,
            accounts = assets.regularAccounts,
            accountTotalBalance = accountTotal,
            accountLockSummary = accountLockSummary,
            cardPortfolio = assets.cardSummary,
            discountSavings = rewardsAndSplits.discountSavings,
            rewardHub = rewardHub,
            creditCardDebt = creditDebt,
            stockPortfolio = assets.stockPortfolio,
            stockDividends = assets.stockDividends,
            annualDividendSummary = assets.annualDividendSummary,
            totalAssets = accountTotal + stockTotal - creditDebt,
            isRefreshingStocks = assets.refreshingStocks,
            isSyncingAccounts = assets.accountSync.isSyncing,
            accountsLastSyncedAt = assets.accountSync.lastSyncedAt,
            lastAutoRepairedLegacyCount = assets.accountSync.lastRepairedLegacyCount,
            selectedAccountId = selectedAccount?.account?.id,
            selectedAccount = selectedAccount,
            selectedAccountTransactions = if (selectedAccount != null) sel.selectedAccountTx else emptyList(),
            selectedCardId = selectedCard?.card?.id,
            selectedCard = selectedCard,
            selectedCardTransactions = if (selectedCard != null) sel.selectedCardTx else emptyList(),
            pendingReimbursableSplits = pendingSplits,
            settledReimbursableSplits = settledSplits,
            pendingReimbursableTotal = pendingSplits.sumOf { it.split.amount },
            feedbackMessage = sel.feedbackMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AccountUiState()
    )

    private data class RewardsAndReimbursableBundle(
        val discountSavings: DiscountSavingsSummary,
        val manualRewards: List<ManualRewardEntity>,
        val allReimbursableSplits: List<ReimbursableSplitWithParent>
    )

    private data class AccountSyncState(
        val isSyncing: Boolean = false,
        val lastSyncedAt: Long = 0L,
        val lastRepairedLegacyCount: Int = 0
    )

    private data class RefreshBundle(
        val refreshingStocks: Boolean,
        val accountSync: AccountSyncState
    )

    private data class StockBundle(
        val portfolio: StockPortfolioSummary,
        val dividends: List<StockDividendEntity>,
        val annualDividendSummary: AnnualDividendSummary
    )

    private data class AssetsBundle(
        val tab: AssetSectionTab,
        val regularAccounts: List<AccountWithBalance>,
        val cardSummary: CardPortfolioSummary,
        val stockPortfolio: StockPortfolioSummary,
        val stockDividends: List<StockDividendEntity>,
        val annualDividendSummary: AnnualDividendSummary,
        val refreshingStocks: Boolean,
        val accountSync: AccountSyncState
    )

    private data class SelectionBundle(
        val selectedAccountId: Long?,
        val selectedAccountTx: List<TransactionWithDetails>,
        val selectedCardId: Long?,
        val selectedCardTx: List<TransactionWithDetails>,
        val feedbackMessage: String?
    )

    fun syncCurrentYearMonth() {
        val nowYm = DateAndCurrencyUtils.currentYearMonth()
        if (currentYearMonthFlow.value != nowYm) {
            currentYearMonthFlow.value = nowYm
        }
    }

    fun selectTab(tab: AssetSectionTab) {
        activeTabFlow.value = tab
    }

    fun selectAccount(accountId: Long?) {
        selectedAccountIdFlow.value = accountId
    }

    fun selectCard(card: PaymentCardEntity?) {
        selectedCardFlow.value = card
    }

    fun clearFeedback() {
        feedbackMessageFlow.value = null
    }

    /**
     * 進入或切回帳戶頁時自動執行一次輕量餘額重算與舊版資料校正，確保所有銀行帳戶餘額即時對齊最新明細。
     */
    fun autoSyncAccounts() {
        val current = accountSyncStateFlow.value
        val now = System.currentTimeMillis()
        if (current.isSyncing) return
        if (current.lastSyncedAt > 0L && (now - current.lastSyncedAt) < AUTO_SYNC_COOLDOWN_MS) return
        syncAccountsInternal(showFeedback = false)
    }

    /**
     * 使用者點擊「立即更新」時強制檢查舊版交易欄位、重新計算所有帳戶餘額並更新桌面小工具。
     */
    fun syncAccountsNow() {
        if (accountSyncStateFlow.value.isSyncing) return
        syncAccountsInternal(showFeedback = true)
    }

    private fun syncAccountsInternal(showFeedback: Boolean) {
        viewModelScope.launch {
            accountSyncStateFlow.update { it.copy(isSyncing = true) }
            try {
                repository.syncAccountBalancesAndRepairLegacyData(forceFullScan = showFeedback)
                    .onSuccess { report ->
                        accountSyncStateFlow.update { prev ->
                            prev.copy(
                                isSyncing = false,
                                lastSyncedAt = report.syncedAt,
                                lastRepairedLegacyCount = if (report.repairedLegacyTransactions > 0) {
                                    report.repairedLegacyTransactions
                                } else {
                                    prev.lastRepairedLegacyCount
                                }
                            )
                        }
                        if (showFeedback) {
                            feedbackMessageFlow.value = if (report.repairedLegacyTransactions > 0) {
                                "已自動修正 ${report.repairedLegacyTransactions} 筆舊版紀錄，並同步全部 ${report.regularAccountCount} 個帳戶餘額"
                            } else {
                                "已重新同步全部 ${report.regularAccountCount} 個帳戶（共 ${report.totalTransactionCount} 筆明細），餘額皆為最新"
                            }
                        } else if (report.repairedLegacyTransactions > 0) {
                            feedbackMessageFlow.value =
                                "已自動校正 ${report.repairedLegacyTransactions} 筆舊版資料並更新帳戶餘額"
                        }
                    }
                    .onFailure { err ->
                        accountSyncStateFlow.update { it.copy(isSyncing = false) }
                        if (showFeedback) {
                            feedbackMessageFlow.value = err.message ?: "帳戶餘額同步失敗"
                        }
                    }
            } finally {
                accountSyncStateFlow.update { it.copy(isSyncing = false) }
            }
        }
    }

    companion object {
        private const val AUTO_SYNC_COOLDOWN_MS = 2_000L
    }

    // ===== Account Actions =====

    fun addAccount(
        name: String,
        type: AccountType,
        bankCode: String?,
        initialBalance: Long,
        iconKey: String,
        colorHex: Long,
        isLocked: Boolean = false
    ) {
        viewModelScope.launch {
            repository.addAccount(name, type, bankCode, initialBalance, iconKey, colorHex, isLocked)
                .onSuccess { feedbackMessageFlow.value = "已新增帳戶「${name.trim()}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "新增帳戶失敗" }
        }
    }

    fun updateAccount(account: AccountEntity) {
        viewModelScope.launch {
            repository.updateAccount(account)
                .onSuccess { feedbackMessageFlow.value = "已更新帳戶「${account.name.trim()}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "更新帳戶失敗" }
        }
    }

    fun toggleAccountLocked(account: AccountEntity) {
        viewModelScope.launch {
            repository.toggleAccountLocked(account)
                .onSuccess { locked ->
                    feedbackMessageFlow.value = if (locked) {
                        "已鎖定「${account.name}」，記帳與扣款時將無法選取"
                    } else {
                        "已解鎖「${account.name}」，可正常使用"
                    }
                }
                .onFailure { feedbackMessageFlow.value = it.message ?: "切換鎖定狀態失敗" }
        }
    }

    fun deleteAccount(account: AccountEntity, deleteRelatedTransactions: Boolean) {
        viewModelScope.launch {
            repository.deleteAccount(account, deleteRelatedTransactions)
                .onSuccess {
                    if (selectedAccountIdFlow.value == account.id) {
                        selectedAccountIdFlow.value = null
                    }
                    feedbackMessageFlow.value = "已刪除帳戶「${account.name}」"
                }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除帳戶失敗" }
        }
    }

    fun reconcileAccountBalance(
        account: AccountEntity,
        targetBalance: Long,
        mode: ReconcileMode,
        note: String
    ) {
        viewModelScope.launch {
            repository.reconcileAccountBalance(
                accountId = account.id,
                targetBalance = targetBalance,
                mode = mode,
                note = note
            ).onSuccess { plan ->
                val targetStr = DateAndCurrencyUtils.formatAmount(plan.targetBalance)
                val diffStr = DateAndCurrencyUtils.formatAmount(plan.absoluteDiff)
                feedbackMessageFlow.value = when (mode) {
                    ReconcileMode.RECORD_TRANSACTION -> {
                        val kind = if (plan.difference > 0L) "收入" else "支出"
                        "已打平「${account.name}」：補記$kind $diffStr，目前餘額 $targetStr"
                    }
                    ReconcileMode.ADJUST_INITIAL_BALANCE -> {
                        "已打平「${account.name}」：餘額調整為 $targetStr（不計入本月收支）"
                    }
                }
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "餘額打平失敗"
            }
        }
    }

    // ===== Reimbursable Split Actions =====

    fun settleReimbursableSplit(
        splitId: Long,
        createRecoveryTransaction: Boolean,
        depositAccountId: Long?
    ) {
        viewModelScope.launch {
            repository.settleReimbursableSplit(
                splitId = splitId,
                createRecoveryTransaction = createRecoveryTransaction,
                depositAccountId = depositAccountId
            ).onSuccess { result ->
                val amountText = DateAndCurrencyUtils.formatAmount(result.amount)
                feedbackMessageFlow.value = if (result.settlementTransactionId != null) {
                    "已結清代墊款 $amountText，並自動回補帳戶餘額"
                } else {
                    "已標記代墊款 $amountText 為結清"
                }
            }.onFailure { err ->
                feedbackMessageFlow.value = err.message ?: "結清代墊款失敗"
            }
        }
    }

    fun unsettleReimbursableSplit(
        splitId: Long,
        deleteRecoveryTransaction: Boolean
    ) {
        viewModelScope.launch {
            repository.unsettleReimbursableSplit(
                splitId = splitId,
                deleteRecoveryTransaction = deleteRecoveryTransaction
            ).onSuccess {
                feedbackMessageFlow.value = if (deleteRecoveryTransaction) {
                    "已取消代墊結清，並刪除對應的沖銷入帳紀錄"
                } else {
                    "已取消代墊結清，該筆恢復為待收回"
                }
            }.onFailure { err ->
                feedbackMessageFlow.value = err.message ?: "取消結清失敗"
            }
        }
    }

    // ===== Payment Card Actions =====

    fun addPaymentCard(
        name: String,
        cardType: CardType,
        bankCode: String?,
        lastFourDigits: String,
        linkedAccountId: Long?,
        creditLimit: Long,
        colorHex: Long,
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
    ) {
        viewModelScope.launch {
            repository.addPaymentCard(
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
            ).onSuccess {
                feedbackMessageFlow.value = "已新增${cardType.displayName}「${name.trim()}」"
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "新增卡片失敗"
            }
        }
    }

    fun updatePaymentCard(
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
    ) {
        viewModelScope.launch {
            repository.updatePaymentCard(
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
            ).onSuccess {
                feedbackMessageFlow.value = "已更新卡片「${name.trim()}」"
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "更新卡片失敗"
            }
        }
    }

    fun deletePaymentCard(card: PaymentCardEntity, deleteRelatedTransactions: Boolean) {
        viewModelScope.launch {
            repository.deletePaymentCard(card, deleteRelatedTransactions)
                .onSuccess {
                    if (selectedCardFlow.value?.id == card.id) {
                        selectedCardFlow.value = null
                    }
                    feedbackMessageFlow.value = "已刪除卡片「${card.name}」"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "刪除卡片失敗"
                }
        }
    }

    fun payCreditCardBill(
        card: PaymentCardEntity,
        fromAccountId: Long,
        amount: Long,
        note: String = ""
    ) {
        viewModelScope.launch {
            repository.payCreditCardBill(card, fromAccountId, amount, note)
                .onSuccess {
                    feedbackMessageFlow.value =
                        "已繳納「${card.name}」卡費 ${DateAndCurrencyUtils.formatAmount(amount)}，可用額度已恢復"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "繳卡費失敗"
                }
        }
    }

    fun autoExcludeNonRewardCardTransactions() {
        viewModelScope.launch {
            repository.autoExcludeNonRewardCardTransactions()
                .onSuccess { count ->
                    feedbackMessageFlow.value = if (count > 0) {
                        "已依最新不回饋清單自動排除 $count 筆既有刷卡明細"
                    } else {
                        "所有既有刷卡明細皆已檢查完畢，無需額外排除"
                    }
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "自動排除不回饋明細失敗"
                }
        }
    }

    // ===== Manual Reward Actions =====

    fun saveManualReward(
        id: Long = 0L,
        rewardType: CardRewardType,
        rewardName: String,
        amount: Long,
        timestamp: Long = System.currentTimeMillis(),
        note: String = "",
        createdAt: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            repository.saveManualReward(
                id = id,
                rewardType = rewardType,
                rewardName = rewardName,
                amount = amount,
                timestamp = timestamp,
                note = note,
                createdAt = createdAt
            ).onSuccess {
                val deltaText = when (rewardType) {
                    CardRewardType.CASHBACK -> DateAndCurrencyUtils.formatSignedAmount(amount, showCurrency = true)
                    else -> {
                        val label = rewardName.trim().ifBlank { "點數" }
                        "${DateAndCurrencyUtils.formatSignedAmount(amount, showCurrency = false)} $label"
                    }
                }
                feedbackMessageFlow.value = when {
                    id > 0L -> "已更新手動回饋（$deltaText）"
                    amount > 0L -> "已手動增加回饋 $deltaText"
                    else -> "已手動調整回饋 $deltaText"
                }
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "儲存手動回饋失敗"
            }
        }
    }

    fun deleteManualReward(entry: ManualRewardEntity) {
        viewModelScope.launch {
            repository.deleteManualReward(entry)
                .onSuccess { feedbackMessageFlow.value = "已刪除手動回饋紀錄" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除手動回饋失敗" }
        }
    }

    fun syncRewardExclusionRules() {
        viewModelScope.launch {
            rewardRuleManager.syncNow()
                .onSuccess { ruleSet ->
                    feedbackMessageFlow.value =
                        "已同步雲端不回饋規則（${ruleSet.updatedAt}，共 ${ruleSet.groups.size} 類）"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "同步雲端規則失敗，將繼續使用本機清單"
                }
        }
    }

    fun updateRewardExclusionRulesUrl(rawUrl: String) {
        viewModelScope.launch {
            rewardRuleManager.updateUrlAndSync(rawUrl)
                .onSuccess { ruleSet ->
                    feedbackMessageFlow.value =
                        "已更新規則網址並同步成功（${ruleSet.updatedAt}，共 ${ruleSet.groups.size} 類）"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "更新規則網址失敗"
                }
        }
    }

    fun resetRewardExclusionRulesUrl() {
        viewModelScope.launch {
            rewardRuleManager.resetToDefaultUrlAndSync()
                .onSuccess { ruleSet ->
                    feedbackMessageFlow.value =
                        "已重設為預設 GitHub 規則並同步（${ruleSet.updatedAt}，共 ${ruleSet.groups.size} 類）"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "重設預設規則網址失敗"
                }
        }
    }

    fun syncCardPresets() {
        viewModelScope.launch {
            cardPresetManager.syncNow()
                .onSuccess { catalog ->
                    feedbackMessageFlow.value =
                        "已同步雲端卡片回饋庫（${catalog.updatedAt}，共 ${catalog.presets.size} 張卡）"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "同步雲端卡片庫失敗，將繼續使用內建卡片庫"
                }
        }
    }

    fun updateCardPresetsUrl(rawUrl: String) {
        viewModelScope.launch {
            cardPresetManager.updateUrlAndSync(rawUrl)
                .onSuccess { catalog ->
                    feedbackMessageFlow.value =
                        "已更新卡片庫網址並同步成功（${catalog.updatedAt}，共 ${catalog.presets.size} 張卡）"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "更新卡片庫網址失敗"
                }
        }
    }

    fun resetCardPresetsUrl() {
        viewModelScope.launch {
            cardPresetManager.resetToDefaultUrlAndSync()
                .onSuccess { catalog ->
                    feedbackMessageFlow.value =
                        "已重設為預設卡片庫網址並同步（${catalog.updatedAt}，共 ${catalog.presets.size} 張卡）"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "重設卡片庫網址失敗"
                }
        }
    }

    // ===== Stock Actions =====

    private inline fun <T> withRefreshTracking(block: () -> T): T {
        activeRefreshCountFlow.update { it + 1 }
        return try {
            block()
        } finally {
            activeRefreshCountFlow.update { (it - 1).coerceAtLeast(0) }
        }
    }

    fun lookupStockQuote(
        symbolInput: String,
        onResult: (Result<StockQuote>) -> Unit
    ) {
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            val result = repository.lookupStockQuote(symbolInput)
            onResult(result)
        }
    }

    fun saveStockHolding(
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
        prefetchedQuote: StockQuote?,
        onDone: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            withRefreshTracking {
                repository.saveStockHolding(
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
                    prefetchedQuote = prefetchedQuote
                ).onSuccess { saved ->
                    val priceInfo = if (saved.lastPrice > 0.0) {
                        "（最新現價 ${saved.currency} ${String.format(Locale.US, "%.2f", saved.lastPrice)}）"
                    } else {
                        "（暫時無法抓到現價，稍後可按更新）"
                    }
                    feedbackMessageFlow.value = "已儲存「${saved.symbol} ${saved.name}」$priceInfo"
                    onDone(true)
                }.onFailure {
                    feedbackMessageFlow.value = it.message ?: "儲存持股失敗"
                    onDone(false)
                }
            }
        }
    }

    // ===== Stock Dividend Actions =====

    fun saveStockDividend(
        id: Long = 0L,
        holdingId: Long,
        exDividendDate: Long,
        paymentDate: Long?,
        sharesHeldAtExDate: Long,
        dividendPerShare: Double,
        remittanceFee: Long,
        healthInsuranceFee: Long,
        note: String
    ) {
        viewModelScope.launch {
            repository.saveStockDividend(
                id = id,
                holdingId = holdingId,
                exDividendDate = exDividendDate,
                paymentDate = paymentDate,
                sharesHeldAtExDate = sharesHeldAtExDate,
                dividendPerShare = dividendPerShare,
                remittanceFee = remittanceFee,
                healthInsuranceFee = healthInsuranceFee,
                note = note
            ).onSuccess { saved ->
                feedbackMessageFlow.value = "已儲存 ${saved.symbol} 配息紀錄（預估實領 ${DateAndCurrencyUtils.formatAmount(saved.netAmount)}）"
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "儲存配息紀錄失敗"
            }
        }
    }

    fun deleteStockDividend(dividend: StockDividendEntity) {
        viewModelScope.launch {
            repository.deleteStockDividend(dividend)
                .onSuccess { feedbackMessageFlow.value = "已刪除 ${dividend.symbol} 配息紀錄" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除配息紀錄失敗" }
        }
    }

    fun markDividendReceived(
        dividendId: Long,
        depositAccountId: Long?,
        remittanceFee: Long,
        healthInsuranceFee: Long,
        grossAmountOverride: Long?,
        createIncomeTransaction: Boolean
    ) {
        viewModelScope.launch {
            repository.markDividendReceived(
                dividendId = dividendId,
                depositAccountId = depositAccountId,
                remittanceFee = remittanceFee,
                healthInsuranceFee = healthInsuranceFee,
                grossAmountOverride = grossAmountOverride,
                createIncomeTransaction = createIncomeTransaction
            ).onSuccess { result ->
                val netStr = DateAndCurrencyUtils.formatAmount(result.netAmountTwd)
                feedbackMessageFlow.value = if (result.recoveryTransactionId != null) {
                    "已標記配息入帳 $netStr，並自動寫入股利收入交易"
                } else {
                    "已標記配息入帳 $netStr（計入含息報酬）"
                }
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "標記配息入帳失敗"
            }
        }
    }

    fun unmarkDividendReceived(
        dividendId: Long,
        deleteIncomeTransaction: Boolean
    ) {
        viewModelScope.launch {
            repository.unmarkDividendReceived(
                dividendId = dividendId,
                deleteIncomeTransaction = deleteIncomeTransaction
            ).onSuccess {
                feedbackMessageFlow.value = if (deleteIncomeTransaction) {
                    "已取消配息入帳，並刪除對應股利收入交易"
                } else {
                    "已取消配息入帳，恢復為預估狀態"
                }
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "取消配息入帳失敗"
            }
        }
    }

    fun reinvestDividend(
        dividendId: Long,
        reinvestedShares: Long,
        reinvestTotalCostOriginal: Double?
    ) {
        viewModelScope.launch {
            repository.reinvestDividend(
                dividendId = dividendId,
                reinvestedShares = reinvestedShares,
                reinvestTotalCostOriginal = reinvestTotalCostOriginal
            ).onSuccess { result ->
                feedbackMessageFlow.value =
                    "已完成 ${result.holding.symbol} 股利再投入 +${result.reinvestedShares} 股（最新共 ${result.holding.shares.stripTrailingZeros().toPlainString()} 股）"
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "股利再投入失敗"
            }
        }
    }

    fun importRecognizedStocks(
        items: List<AccountingRepository.StockOcrImportRequest>,
        applyBrokerageCalibration: Boolean,
        onDone: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            withRefreshTracking {
                repository.importRecognizedStocks(
                    items = items,
                    applyBrokerageCalibration = applyBrokerageCalibration
                ).onSuccess { (updated, created) ->
                    feedbackMessageFlow.value = buildString {
                        append("截圖辨識套用完成：")
                        if (updated > 0) append("更新 $updated 檔")
                        if (updated > 0 && created > 0) append("、")
                        if (created > 0) append("新增 $created 檔")
                    }
                    onDone(true)
                }.onFailure {
                    feedbackMessageFlow.value = it.message ?: "套用截圖辨識結果失敗"
                    onDone(false)
                }
            }
        }
    }

    fun updateStockValuationConfig(config: StockValuationConfig) {
        val sanitized = config.sanitized()
        appContainerRef.setStockValuationConfig(sanitized)
        feedbackMessageFlow.value = "已套用台股算法：${sanitized.formattedSummaryTag}"
    }

    fun showFeedbackMessage(message: String) {
        feedbackMessageFlow.value = message
    }

    fun deleteStockHolding(holding: StockHoldingEntity) {
        viewModelScope.launch {
            repository.deleteStockHolding(holding)
                .onSuccess { feedbackMessageFlow.value = "已刪除持股「${holding.symbol} ${holding.name}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除持股失敗" }
        }
    }

    fun refreshAllStockPrices() {
        if (activeRefreshCountFlow.value > 0) return
        viewModelScope.launch {
            withRefreshTracking {
                repository.refreshAllStockPrices()
                    .onSuccess { (ok, fail) ->
                        feedbackMessageFlow.value = when {
                            ok == 0 && fail == 0 -> "目前尚未新增任何持股"
                            fail == 0 -> "已更新全部 $ok 檔股票即時現價"
                            ok == 0 -> "更新失敗，請檢查網路連線或股票代碼"
                            else -> "已更新 $ok 檔股票，另有 $fail 檔抓取失敗"
                        }
                    }
                    .onFailure {
                        feedbackMessageFlow.value = it.message ?: "更新股價失敗"
                    }
            }
        }
    }

    fun autoRefreshStocksIfStale() {
        if (activeRefreshCountFlow.value > 0) return
        viewModelScope.launch {
            withRefreshTracking {
                repository.refreshAllStockPricesIfStale()
            }
        }
    }

    fun refreshSingleStock(holding: StockHoldingEntity) {
        viewModelScope.launch {
            withRefreshTracking {
                repository.refreshSingleStockPrice(holding)
                    .onSuccess { updated ->
                        feedbackMessageFlow.value =
                            "${updated.symbol} ${updated.name} 現價已更新：${updated.currency} ${String.format(Locale.US, "%.2f", updated.lastPrice)}"
                    }
                    .onFailure {
                        feedbackMessageFlow.value = "${holding.symbol} 更新失敗：${it.message}"
                    }
            }
        }
    }
}
