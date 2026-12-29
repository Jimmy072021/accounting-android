package com.example.accounting.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.ocr.StockPortfolioOcrResult
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.components.TransactionListItem
import com.example.accounting.ui.theme.AccountingTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountScreenDialogsHost(
    viewModel: AccountViewModel,
    uiState: AccountUiState,
    rewardRulesUrl: String?,
    isSyncingRewardRules: Boolean,
    rewardRulesLastSyncedAt: Long,
    cardPresetsUrl: String?,
    isSyncingCardPresets: Boolean,
    cardPresetsLastSyncedAt: Long,
    stockOcrBetaEnabled: Boolean,
    stockValuationConfig: StockValuationConfig,
    showStockValuationConfigDialog: Boolean,
    onDismissStockValuationConfig: () -> Unit,
    showAddAccountDialog: Boolean,
    onDismissAddAccount: () -> Unit,
    editingAccount: AccountEntity?,
    onDismissEditAccount: () -> Unit,
    deletingAccount: AccountWithBalance?,
    onDismissDeleteAccount: () -> Unit,
    reconcilingAccount: AccountWithBalance?,
    onDismissReconcileAccount: () -> Unit,
    showAddCardDialog: Boolean,
    onDismissAddCard: () -> Unit,
    editingCard: PaymentCardEntity?,
    onDismissEditCard: () -> Unit,
    deletingCard: PaymentCardWithStats?,
    onDismissDeleteCard: () -> Unit,
    payingBillCard: PaymentCardWithStats?,
    onDismissPayBill: () -> Unit,
    showRewardExclusionGuide: Boolean,
    onDismissRewardExclusionGuide: () -> Unit,
    showAddManualRewardDialog: Boolean,
    onDismissAddManualReward: () -> Unit,
    editingManualReward: ManualRewardEntity?,
    onDismissEditManualReward: () -> Unit,
    deletingManualReward: ManualRewardEntity?,
    onDismissDeleteManualReward: () -> Unit,
    portfolioOcrResult: StockPortfolioOcrResult?,
    onDismissPortfolioOcr: () -> Unit,
    onLaunchPortfolioScreenshotPicker: () -> Unit,
    showAddStockDialog: Boolean,
    onDismissAddStock: () -> Unit,
    editingStock: StockHoldingEntity?,
    onDismissEditStock: () -> Unit,
    deletingStock: StockHoldingEntity?,
    onDismissDeleteStock: () -> Unit,
    onTransactionClick: (TransactionWithDetails) -> Unit
) {
    val ext = AccountingTheme.extendedColors

    if (showAddAccountDialog) {
        AccountEditorDialog(
            initialAccount = null,
            onDismiss = onDismissAddAccount,
            onConfirm = { name, type, bankCode, initialBalance, iconKey, colorHex, isLocked ->
                viewModel.addAccount(name, type, bankCode, initialBalance, iconKey, colorHex, isLocked)
                onDismissAddAccount()
            }
        )
    }

    editingAccount?.let { acc ->
        AccountEditorDialog(
            initialAccount = acc,
            onDismiss = onDismissEditAccount,
            onConfirm = { name, type, bankCode, initialBalance, iconKey, colorHex, isLocked ->
                viewModel.updateAccount(
                    acc.copy(
                        name = name,
                        type = type,
                        bankCode = bankCode,
                        initialBalance = initialBalance,
                        iconKey = iconKey,
                        colorHex = colorHex,
                        isLocked = isLocked
                    )
                )
                onDismissEditAccount()
            }
        )
    }

    deletingAccount?.let { target ->
        AlertDialog(
            onDismissRequest = onDismissDeleteAccount,
            title = { Text("刪除帳戶「${target.account.name}」？") },
            text = {
                Text(
                    if (target.transactionCount > 0) {
                        "此帳戶目前關聯 ${target.transactionCount} 筆交易或轉帳紀錄。刪除帳戶將會一併移除這些紀錄，確定要繼續嗎？"
                    } else {
                        "確定要刪除此帳戶嗎？此動作無法復原。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAccount(
                            account = target.account,
                            deleteRelatedTransactions = target.transactionCount > 0
                        )
                        onDismissDeleteAccount()
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteAccount) {
                    Text("取消")
                }
            }
        )
    }

    // 單一卡片刷卡與繳費明細 BottomSheet
    val selectedCardItem = uiState.selectedCard
    if (selectedCardItem != null) {
        val card = selectedCardItem.card
        ModalBottomSheet(
            onDismissRequest = { viewModel.selectCard(null) },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = card.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (card.cardType == CardType.DEBIT) {
                                "簽帳金融卡 · 扣款帳戶：${selectedCardItem.linkedAccountName}"
                            } else {
                                "信用卡 · 可用額度 ${DateAndCurrencyUtils.formatAmount(selectedCardItem.remainingCreditLimit)}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selectedCardItem.hasReward) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${selectedCardItem.formatRewardBadge()} · 本月預估 +${
                                    selectedCardItem.formatMonthlyReward()
                                }（累計 +${selectedCardItem.formatTotalReward()}）",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                            if (selectedCardItem.hasThresholdRule) {
                                Text(
                                    text = if (!selectedCardItem.isMonthlyThresholdMet && selectedCardItem.card.rewardMinMonthlySpend > 0L) {
                                        "尚未達本月門檻：${DateAndCurrencyUtils.formatAmount(selectedCardItem.monthlyQualifiedSpend)} / ${
                                            DateAndCurrencyUtils.formatAmount(selectedCardItem.card.rewardMinMonthlySpend)
                                        }（還差 ${DateAndCurrencyUtils.formatAmount(selectedCardItem.monthlyThresholdShortfall)}）"
                                    } else {
                                        "回饋門檻：${selectedCardItem.formatThresholdSummary()}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!selectedCardItem.isMonthlyThresholdMet) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selectedCardItem.monthlyBelowMinTxSpent > 0L) {
                                Text(
                                    text = "本月另有 ${DateAndCurrencyUtils.formatAmount(selectedCardItem.monthlyBelowMinTxSpent)} 未達單筆門檻",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selectedCardItem.monthlyExcludedFromRewardSpent > 0L) {
                                Text(
                                    text = "本月已排除不回饋 ${DateAndCurrencyUtils.formatAmount(selectedCardItem.monthlyExcludedFromRewardSpent)}（符合回饋 ${
                                        DateAndCurrencyUtils.formatAmount(selectedCardItem.monthlyRewardEligibleSpent)
                                    }）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${uiState.currentMonthNumber}月刷卡",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(selectedCardItem.monthlySpent),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ext.sageDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = ext.subtleDivider)
                Spacer(modifier = Modifier.height(10.dp))

                if (uiState.selectedCardTransactions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "此卡片尚無刷卡紀錄，記帳時可選擇此卡累計金額",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(
                            items = uiState.selectedCardTransactions,
                            key = { it.transaction.id }
                        ) { tx ->
                            TransactionListItem(
                                item = tx,
                                perspectiveAccountId = if (card.cardType == CardType.CREDIT) card.linkedAccountId else null,
                                onClick = {
                                    viewModel.selectCard(null)
                                    onTransactionClick(tx)
                                }
                            )
                            HorizontalDivider(
                                color = ext.subtleDivider,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    reconcilingAccount?.let { target ->
        ReconcileBalanceDialog(
            accountItem = target,
            onDismiss = onDismissReconcileAccount,
            onConfirm = { targetBalance, mode, note ->
                viewModel.reconcileAccountBalance(
                    account = target.account,
                    targetBalance = targetBalance,
                    mode = mode,
                    note = note
                )
                onDismissReconcileAccount()
            }
        )
    }

    // ===== Card Dialogs =====
    if (showAddCardDialog) {
        PaymentCardEditorDialog(
            initialCard = null,
            regularAccounts = uiState.accounts,
            presetsUrl = cardPresetsUrl,
            isSyncingPresets = isSyncingCardPresets,
            presetsLastSyncedAt = cardPresetsLastSyncedAt,
            onSyncPresets = viewModel::syncCardPresets,
            onUpdatePresetsUrl = viewModel::updateCardPresetsUrl,
            onResetPresetsUrl = viewModel::resetCardPresetsUrl,
            onDismiss = onDismissAddCard,
            onConfirm = { name, cardType, bankCode, lastFour, linkedAccountId, creditLimit, colorHex, rewardConfig ->
                viewModel.addPaymentCard(
                    name = name,
                    cardType = cardType,
                    bankCode = bankCode,
                    lastFourDigits = lastFour,
                    linkedAccountId = linkedAccountId,
                    creditLimit = creditLimit,
                    colorHex = colorHex,
                    rewardType = rewardConfig.rewardType,
                    rewardRatePercent = rewardConfig.rewardRatePercent,
                    rewardName = rewardConfig.rewardName,
                    rewardCalcMode = rewardConfig.rewardCalcMode,
                    rewardSpendUnit = rewardConfig.rewardSpendUnit,
                    rewardUnitsPerSpend = rewardConfig.rewardUnitsPerSpend,
                    rewardMinTxAmount = rewardConfig.rewardMinTxAmount,
                    rewardMinMonthlySpend = rewardConfig.rewardMinMonthlySpend,
                    rewardThresholdMode = rewardConfig.rewardThresholdMode,
                    rewardBasis = rewardConfig.rewardBasis,
                    rewardRounding = rewardConfig.rewardRounding
                )
                onDismissAddCard()
            }
        )
    }

    editingCard?.let { card ->
        PaymentCardEditorDialog(
            initialCard = card,
            regularAccounts = uiState.accounts,
            presetsUrl = cardPresetsUrl,
            isSyncingPresets = isSyncingCardPresets,
            presetsLastSyncedAt = cardPresetsLastSyncedAt,
            onSyncPresets = viewModel::syncCardPresets,
            onUpdatePresetsUrl = viewModel::updateCardPresetsUrl,
            onResetPresetsUrl = viewModel::resetCardPresetsUrl,
            onDismiss = onDismissEditCard,
            onConfirm = { name, _, bankCode, lastFour, linkedAccountId, creditLimit, colorHex, rewardConfig ->
                viewModel.updatePaymentCard(
                    card = card,
                    name = name,
                    bankCode = bankCode,
                    lastFourDigits = lastFour,
                    linkedAccountId = linkedAccountId ?: card.linkedAccountId,
                    creditLimit = creditLimit,
                    colorHex = colorHex,
                    rewardType = rewardConfig.rewardType,
                    rewardRatePercent = rewardConfig.rewardRatePercent,
                    rewardName = rewardConfig.rewardName,
                    rewardCalcMode = rewardConfig.rewardCalcMode,
                    rewardSpendUnit = rewardConfig.rewardSpendUnit,
                    rewardUnitsPerSpend = rewardConfig.rewardUnitsPerSpend,
                    rewardMinTxAmount = rewardConfig.rewardMinTxAmount,
                    rewardMinMonthlySpend = rewardConfig.rewardMinMonthlySpend,
                    rewardThresholdMode = rewardConfig.rewardThresholdMode,
                    rewardBasis = rewardConfig.rewardBasis,
                    rewardRounding = rewardConfig.rewardRounding
                )
                onDismissEditCard()
            }
        )
    }

    deletingCard?.let { target ->
        val card = target.card
        AlertDialog(
            onDismissRequest = onDismissDeleteCard,
            title = { Text("刪除卡片「${card.name}」？") },
            text = {
                Text(
                    if (card.cardType == CardType.DEBIT) {
                        "刪除簽帳金融卡僅會移除卡片統計，原本在「${target.linkedAccountName}」的交易明細與帳戶餘額都會完整保留。"
                    } else if (target.transactionCount > 0 || target.usedCreditLimit > 0L) {
                        "此信用卡尚有關聯的刷卡或繳費紀錄。刪除卡片將會一併移除這些紀錄，確定要繼續嗎？"
                    } else {
                        "確定要刪除這張信用卡嗎？此動作無法復原。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePaymentCard(
                            card = card,
                            deleteRelatedTransactions = card.cardType == CardType.CREDIT
                        )
                        onDismissDeleteCard()
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteCard) {
                    Text("取消")
                }
            }
        )
    }

    payingBillCard?.let { cardStats ->
        PayCreditCardDialog(
            cardStats = cardStats,
            regularAccounts = uiState.accounts,
            onDismiss = onDismissPayBill,
            onConfirm = { fromAccountId, amount ->
                viewModel.payCreditCardBill(
                    card = cardStats.card,
                    fromAccountId = fromAccountId,
                    amount = amount
                )
                onDismissPayBill()
            }
        )
    }

    if (showRewardExclusionGuide) {
        RewardExclusionReferenceDialog(
            onDismiss = onDismissRewardExclusionGuide,
            rulesUrl = rewardRulesUrl,
            isSyncing = isSyncingRewardRules,
            lastSyncedAt = rewardRulesLastSyncedAt,
            onSyncNow = viewModel::syncRewardExclusionRules,
            onUpdateUrl = viewModel::updateRewardExclusionRulesUrl,
            onResetUrl = viewModel::resetRewardExclusionRulesUrl
        )
    }

    // ===== Manual Reward Dialogs =====
    val suggestedPointNames = remember(uiState.rewardHub.mergedPointsGroups) {
        uiState.rewardHub.mergedPointsGroups.map { it.rewardName }
    }

    if (showAddManualRewardDialog) {
        ManualRewardEditorDialog(
            initialEntry = null,
            suggestedPointNames = suggestedPointNames,
            onDismiss = onDismissAddManualReward,
            onConfirm = { rewardType, rewardName, signedAmount, note ->
                viewModel.saveManualReward(
                    rewardType = rewardType,
                    rewardName = rewardName,
                    amount = signedAmount,
                    note = note
                )
                onDismissAddManualReward()
            }
        )
    }

    editingManualReward?.let { entry ->
        ManualRewardEditorDialog(
            initialEntry = entry,
            suggestedPointNames = suggestedPointNames,
            onDismiss = onDismissEditManualReward,
            onConfirm = { rewardType, rewardName, signedAmount, note ->
                viewModel.saveManualReward(
                    id = entry.id,
                    rewardType = rewardType,
                    rewardName = rewardName,
                    amount = signedAmount,
                    timestamp = entry.timestamp,
                    note = note,
                    createdAt = entry.createdAt
                )
                onDismissEditManualReward()
            }
        )
    }

    deletingManualReward?.let { entry ->
        AlertDialog(
            onDismissRequest = onDismissDeleteManualReward,
            title = { Text("刪除這筆手動回饋？") },
            text = {
                val deltaText = when (entry.rewardType) {
                    CardRewardType.CASHBACK ->
                        DateAndCurrencyUtils.formatSignedAmount(entry.amount, showCurrency = true)
                    else ->
                        "${DateAndCurrencyUtils.formatSignedAmount(entry.amount, showCurrency = false)} ${entry.effectiveRewardLabel}"
                }
                Text("確定要刪除「$deltaText」這筆手動回饋紀錄嗎？刪除後將即時從回饋總數扣除。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteManualReward(entry)
                        onDismissDeleteManualReward()
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteManualReward) {
                    Text("取消")
                }
            }
        )
    }

    // ===== Stock Dialogs =====
    portfolioOcrResult?.let { ocrResult ->
        StockOcrImportDialog(
            result = ocrResult,
            existingHoldings = uiState.stockPortfolio.items.map { it.holding },
            onPickAnotherImage = {
                onDismissPortfolioOcr()
                onLaunchPortfolioScreenshotPicker()
            },
            onDismiss = onDismissPortfolioOcr,
            onConfirm = { requests, applyCalibration, onFinished ->
                viewModel.importRecognizedStocks(
                    items = requests,
                    applyBrokerageCalibration = applyCalibration,
                    onDone = { success ->
                        onFinished()
                        if (success) onDismissPortfolioOcr()
                    }
                )
            }
        )
    }

    if (showStockValuationConfigDialog) {
        StockValuationConfigDialog(
            currentConfig = stockValuationConfig,
            onDismiss = onDismissStockValuationConfig,
            onConfirm = { newConfig ->
                viewModel.updateStockValuationConfig(newConfig)
                onDismissStockValuationConfig()
            }
        )
    }

    if (showAddStockDialog) {
        StockHoldingEditorDialog(
            initialHolding = null,
            valuationConfig = stockValuationConfig,
            showScreenshotOcr = stockOcrBetaEnabled,
            onLookupQuote = viewModel::lookupStockQuote,
            onDismiss = onDismissAddStock,
            onConfirm = { symbol, name, shares, avgCost, mvAdjustmentTwd, pnlAdjustmentTwd, lotSharesSpec, custodianBank, dividendFrequency, assetClassOverride, quote, onFinished ->
                viewModel.saveStockHolding(
                    symbolInput = symbol,
                    customName = name,
                    shares = shares,
                    averageCost = avgCost,
                    marketValueAdjustmentTwd = mvAdjustmentTwd,
                    pnlAdjustmentTwd = pnlAdjustmentTwd,
                    lotSharesSpec = lotSharesSpec,
                    custodianBank = custodianBank,
                    dividendFrequency = dividendFrequency,
                    assetClassOverride = assetClassOverride,
                    prefetchedQuote = quote,
                    onDone = { success ->
                        onFinished()
                        if (success) onDismissAddStock()
                    }
                )
            }
        )
    }

    editingStock?.let { stock ->
        StockHoldingEditorDialog(
            initialHolding = stock,
            valuationConfig = stockValuationConfig,
            showScreenshotOcr = stockOcrBetaEnabled,
            onLookupQuote = viewModel::lookupStockQuote,
            onDismiss = onDismissEditStock,
            onConfirm = { symbol, name, shares, avgCost, mvAdjustmentTwd, pnlAdjustmentTwd, lotSharesSpec, custodianBank, dividendFrequency, assetClassOverride, quote, onFinished ->
                viewModel.saveStockHolding(
                    id = stock.id,
                    symbolInput = symbol,
                    customName = name,
                    shares = shares,
                    averageCost = avgCost,
                    marketValueAdjustmentTwd = mvAdjustmentTwd,
                    pnlAdjustmentTwd = pnlAdjustmentTwd,
                    lotSharesSpec = lotSharesSpec,
                    custodianBank = custodianBank,
                    dividendFrequency = dividendFrequency,
                    assetClassOverride = assetClassOverride,
                    prefetchedQuote = quote,
                    onDone = { success ->
                        onFinished()
                        if (success) onDismissEditStock()
                    }
                )
            }
        )
    }

    deletingStock?.let { target ->
        AlertDialog(
            onDismissRequest = onDismissDeleteStock,
            title = { Text("刪除持股「${target.symbol} ${target.name}」？") },
            text = { Text("確定要移除這筆股票持股紀錄嗎？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteStockHolding(target)
                        onDismissDeleteStock()
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteStock) {
                    Text("取消")
                }
            }
        )
    }
}
