package com.example.accounting.ui.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.R
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.model.ReimbursableSplitWithParent
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.data.ocr.StockScreenshotOcrEngine
import com.example.accounting.domain.ocr.StockPortfolioOcrResult
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.components.TransactionListItem
import com.example.accounting.ui.components.UnsettleReimbursableDialog
import com.example.accounting.ui.theme.AccountingTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    viewModel: AccountViewModel,
    onTransactionClick: (TransactionWithDetails) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val rewardRulesUrl by viewModel.rewardRulesUrl.collectAsStateWithLifecycle()
    val isSyncingRewardRules by viewModel.isSyncingRewardRules.collectAsStateWithLifecycle()
    val rewardRulesLastSyncedAt by viewModel.rewardRulesLastSyncedAt.collectAsStateWithLifecycle()
    val cardPresetsUrl by viewModel.cardPresetsUrl.collectAsStateWithLifecycle()
    val isSyncingCardPresets by viewModel.isSyncingCardPresets.collectAsStateWithLifecycle()
    val cardPresetsLastSyncedAt by viewModel.cardPresetsLastSyncedAt.collectAsStateWithLifecycle()
    val stockOcrBetaEnabled by viewModel.stockOcrBetaEnabled.collectAsStateWithLifecycle()
    val stockValuationConfig by viewModel.stockValuationConfig.collectAsStateWithLifecycle()
    val ext = AccountingTheme.extendedColors

    var showAddAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var deletingAccountId by remember { mutableStateOf<Long?>(null) }
    var reconcilingAccountId by remember { mutableStateOf<Long?>(null) }
    var settlingSplit by remember { mutableStateOf<ReimbursableSplitWithParent?>(null) }
    var unsettlingSplit by remember { mutableStateOf<ReimbursableSplitWithParent?>(null) }

    var showAddCardDialog by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<PaymentCardEntity?>(null) }
    var deletingCardId by remember { mutableStateOf<Long?>(null) }
    var payingBillCardId by remember { mutableStateOf<Long?>(null) }
    var showRewardExclusionGuide by remember { mutableStateOf(false) }

    val deletingAccount = remember(uiState.accounts, deletingAccountId) {
        deletingAccountId?.let { id -> uiState.accounts.firstOrNull { it.account.id == id } }
    }
    val reconcilingAccount = remember(uiState.accounts, reconcilingAccountId) {
        reconcilingAccountId?.let { id -> uiState.accounts.firstOrNull { it.account.id == id } }
    }
    val deletingCard = remember(uiState.cardPortfolio.cards, deletingCardId) {
        deletingCardId?.let { id -> uiState.cardPortfolio.cards.firstOrNull { it.card.id == id } }
    }
    val payingBillCard = remember(uiState.cardPortfolio.cards, payingBillCardId) {
        payingBillCardId?.let { id -> uiState.cardPortfolio.cards.firstOrNull { it.card.id == id } }
    }

    var showAddManualRewardDialog by remember { mutableStateOf(false) }
    var editingManualReward by remember { mutableStateOf<ManualRewardEntity?>(null) }
    var deletingManualReward by remember { mutableStateOf<ManualRewardEntity?>(null) }

    var showAddStockDialog by remember { mutableStateOf(false) }
    var editingStock by remember { mutableStateOf<StockHoldingEntity?>(null) }
    var deletingStock by remember { mutableStateOf<StockHoldingEntity?>(null) }
    var showStockValuationConfigDialog by remember { mutableStateOf(false) }
    var isScanningPortfolioOcr by remember { mutableStateOf(false) }
    var portfolioOcrResult by remember { mutableStateOf<StockPortfolioOcrResult?>(null) }

    var showAddDividendDialog by remember { mutableStateOf(false) }
    var editingDividend by remember { mutableStateOf<StockDividendEntity?>(null) }
    var deletingDividend by remember { mutableStateOf<StockDividendEntity?>(null) }
    var receivingDividend by remember { mutableStateOf<StockDividendEntity?>(null) }
    var unmarkingDividend by remember { mutableStateOf<StockDividendEntity?>(null) }
    var reinvestingDividend by remember { mutableStateOf<StockDividendEntity?>(null) }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val portfolioOcrPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isScanningPortfolioOcr = true
        coroutineScope.launch {
            StockScreenshotOcrEngine.recognizePortfolioOverview(context, uri)
                .onSuccess { result ->
                    isScanningPortfolioOcr = false
                    portfolioOcrResult = result
                }
                .onFailure { err ->
                    isScanningPortfolioOcr = false
                    viewModel.showFeedbackMessage("截圖辨識失敗：${err.message ?: "請稍後重試"}")
                }
        }
    }
    val launchPortfolioScreenshotPicker: () -> Unit = {
        portfolioOcrPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let {
            onShowMessage(it)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(uiState.activeTab) {
        if (uiState.activeTab == AssetSectionTab.ACCOUNTS) {
            viewModel.autoSyncAccounts()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.syncCurrentYearMonth()
        viewModel.autoSyncAccounts()
        viewModel.autoRefreshStocksIfStale()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 頂部總資產區塊（現金銀行 + 股票現值）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(ext.headerBackground)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.header_assets_overview),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(ext.translucentCard)
                        .clickable(role = Role.Button) {
                            when (uiState.activeTab) {
                                AssetSectionTab.ACCOUNTS -> showAddAccountDialog = true
                                AssetSectionTab.CARDS -> showAddCardDialog = true
                                AssetSectionTab.REWARDS -> showAddManualRewardDialog = true
                                AssetSectionTab.STOCKS -> showAddStockDialog = true
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.action_add),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            when (uiState.activeTab) {
                                AssetSectionTab.ACCOUNTS -> R.string.account_add_account
                                AssetSectionTab.CARDS -> R.string.account_add_card
                                AssetSectionTab.REWARDS -> R.string.account_add_manual_reward
                                AssetSectionTab.STOCKS -> R.string.account_add_stock
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ext.translucentCard)
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(
                    text = if (uiState.creditCardDebt > 0L) {
                        "總資產淨值（帳戶 + 股票 - 信用卡未繳）"
                    } else {
                        "總資產淨值（帳戶餘額 + 股票現值）"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.88f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = DateAndCurrencyUtils.formatAmount(uiState.totalAssets),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "現金與銀行 (${uiState.accounts.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(uiState.accountTotalBalance),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "股票現值 (${uiState.stockPortfolio.items.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(uiState.stockPortfolio.totalMarketValueTwd),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                    if (uiState.creditCardDebt > 0L) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "信用卡未繳",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Text(
                                text = "-${DateAndCurrencyUtils.formatAmount(uiState.creditCardDebt, false)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }
                if (uiState.accountLockSummary.hasLockedAccounts) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "總可動用 ${DateAndCurrencyUtils.formatAmount(uiState.accountLockSummary.unlockedBalance)} · 已鎖定 ${DateAndCurrencyUtils.formatAmount(uiState.accountLockSummary.lockedBalance)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 分頁切換：銀行與帳戶 / 卡片 / 回饋 / 股票投資
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ext.translucentCard)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssetSectionTab.entries.forEach { tab ->
                    val isSelected = uiState.activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) ext.headerTabSelectedBackground else Color.Transparent)
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Tab) { viewModel.selectTab(tab) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isSelected) ext.headerTabSelectedContent else Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        when (uiState.activeTab) {
            AssetSectionTab.ACCOUNTS -> {
                val totalAccountTxCount = remember(uiState.accounts) {
                    uiState.accounts.sumOf { it.transactionCount }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = 148.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "account_sync_banner") {
                        AccountSyncSummaryCard(
                            accountCount = uiState.accounts.size,
                            totalTransactionCount = totalAccountTxCount,
                            isSyncing = uiState.isSyncingAccounts,
                            lastSyncedAt = uiState.accountsLastSyncedAt,
                            repairedLegacyCount = uiState.lastAutoRepairedLegacyCount,
                            onSyncNow = viewModel::syncAccountsNow
                        )
                    }
                    if (
                        uiState.pendingReimbursableSplits.isNotEmpty() ||
                        uiState.settledReimbursableSplits.isNotEmpty()
                    ) {
                        item(key = "reimbursable_splits_summary") {
                            ReimbursableSplitsSummaryCard(
                                pendingSplits = uiState.pendingReimbursableSplits,
                                settledSplits = uiState.settledReimbursableSplits,
                                pendingTotal = uiState.pendingReimbursableTotal,
                                onRequestSettle = { settlingSplit = it },
                                onRequestUnsettle = { unsettlingSplit = it }
                            )
                        }
                    }
                    items(uiState.accounts, key = { it.account.id }) { accountItem ->
                        AccountCard(
                            item = accountItem,
                            onClick = { viewModel.selectAccount(accountItem.account.id) },
                            onReconcile = { reconcilingAccountId = accountItem.account.id },
                            onToggleLock = { viewModel.toggleAccountLocked(accountItem.account) },
                            onEdit = { editingAccount = accountItem.account },
                            onDelete = { deletingAccountId = accountItem.account.id }
                        )
                    }
                }
            }

            AssetSectionTab.CARDS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = 148.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "card_portfolio_header") {
                        CardPortfolioSummaryCard(
                            monthNumber = uiState.currentMonthNumber,
                            portfolio = uiState.cardPortfolio,
                            onAddCard = { showAddCardDialog = true },
                            onShowExclusionGuide = { showRewardExclusionGuide = true },
                            onAutoExcludeNonReward = viewModel::autoExcludeNonRewardCardTransactions
                        )
                    }

                    if (uiState.cardPortfolio.cards.isEmpty()) {
                        item(key = "card_empty") {
                            EmptyPaymentCardsCard(onAddCard = { showAddCardDialog = true })
                        }
                    } else {
                        items(uiState.cardPortfolio.cards, key = { it.card.id }) { cardItem ->
                            PaymentCardRow(
                                monthNumber = uiState.currentMonthNumber,
                                item = cardItem,
                                canPayBill = uiState.accounts.isNotEmpty(),
                                onClick = { viewModel.selectCard(cardItem.card) },
                                onPayBill = { payingBillCardId = cardItem.card.id },
                                onEdit = { editingCard = cardItem.card },
                                onDelete = { deletingCardId = cardItem.card.id }
                            )
                        }
                    }
                }
            }

            AssetSectionTab.REWARDS -> {
                val rewardHub = uiState.rewardHub
                val manualRewards = rewardHub.manualRewards
                val rewardCards = rewardHub.cardPortfolio.rewardCards

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = 148.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "rewards_overview_header") {
                        RewardPortfolioOverviewCard(
                            monthNumber = uiState.currentMonthNumber,
                            hub = rewardHub,
                            onAddManualReward = { showAddManualRewardDialog = true },
                            onAddCard = { showAddCardDialog = true },
                            onShowExclusionGuide = { showRewardExclusionGuide = true },
                            onAutoExcludeNonReward = viewModel::autoExcludeNonRewardCardTransactions
                        )
                    }

                    if (!rewardHub.hasAnyRewards) {
                        item(key = "rewards_empty") {
                            EmptyRewardsCard(
                                hasCardsWithoutReward = uiState.cardPortfolio.cards.isNotEmpty(),
                                onAddManualReward = { showAddManualRewardDialog = true },
                                onAddCard = { showAddCardDialog = true },
                                onGoToCards = { viewModel.selectTab(AssetSectionTab.CARDS) }
                            )
                        }
                    } else {
                        if (manualRewards.isNotEmpty()) {
                            item(key = "manual_rewards_section_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "手動回饋紀錄 (${manualRewards.size})",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = ext.sageDark
                                    )
                                    Text(
                                        text = "+ 新增一筆",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = ext.sageDark,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable { showAddManualRewardDialog = true }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            items(manualRewards, key = { "manual_reward_${it.id}" }) { entry ->
                                ManualRewardRowCard(
                                    entry = entry,
                                    onEdit = { editingManualReward = entry },
                                    onDelete = { deletingManualReward = entry }
                                )
                            }
                        }

                        if (rewardCards.isNotEmpty()) {
                            item(key = "card_rewards_section_header") {
                                Text(
                                    text = "各卡片自動回饋 (${rewardCards.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            items(rewardCards, key = { "reward_card_${it.card.id}" }) { cardItem ->
                                CardRewardDetailCard(
                                    monthNumber = uiState.currentMonthNumber,
                                    item = cardItem,
                                    onClick = { viewModel.selectCard(cardItem.card) },
                                    onEditRules = { editingCard = cardItem.card }
                                )
                            }
                        }
                    }
                }
            }

            AssetSectionTab.STOCKS -> {
                val holdingsList = remember(uiState.stockPortfolio.items) {
                    uiState.stockPortfolio.items.map { it.holding }
                }
                val holdingsById = remember(holdingsList) {
                    holdingsList.associateBy { it.id }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = 148.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "stock_portfolio_header") {
                        StockPortfolioSummaryCard(
                            portfolio = uiState.stockPortfolio,
                            valuationConfig = stockValuationConfig,
                            isRefreshing = uiState.isRefreshingStocks,
                            showScreenshotOcr = stockOcrBetaEnabled,
                            isScanningOcr = isScanningPortfolioOcr,
                            onOpenValuationConfig = { showStockValuationConfigDialog = true },
                            onScanScreenshot = launchPortfolioScreenshotPicker,
                            onRefreshAll = viewModel::refreshAllStockPrices,
                            onAddStock = { showAddStockDialog = true }
                        )
                    }

                    if (uiState.stockPortfolio.items.isEmpty()) {
                        item(key = "stock_empty") {
                            EmptyStockCard(
                                showScreenshotOcr = stockOcrBetaEnabled,
                                isScanningOcr = isScanningPortfolioOcr,
                                onScanScreenshot = launchPortfolioScreenshotPicker,
                                onAddStock = { showAddStockDialog = true }
                            )
                        }
                    } else {
                        item(key = "stock_dividend_calendar") {
                            StockDividendCalendarCard(
                                dividends = uiState.stockDividends,
                                holdingsById = holdingsById,
                                annualSummary = uiState.annualDividendSummary,
                                hasHoldings = holdingsList.isNotEmpty(),
                                onAddDividend = { showAddDividendDialog = true },
                                onEditDividend = { editingDividend = it },
                                onDeleteDividend = { deletingDividend = it },
                                onMarkReceived = { receivingDividend = it },
                                onUnmarkReceived = { unmarkingDividend = it },
                                onReinvestDividend = { reinvestingDividend = it }
                            )
                        }
                        item(key = "stock_allocation_chart") {
                            StockAllocationCard(portfolio = uiState.stockPortfolio)
                        }
                        item(key = "stock_pnl_chart") {
                            StockPnlChartCard(portfolio = uiState.stockPortfolio)
                        }
                        items(uiState.stockPortfolio.items, key = { it.holding.id }) { valuation ->
                            StockHoldingCard(
                                valuation = valuation,
                                isRefreshing = uiState.isRefreshingStocks,
                                onRefresh = { viewModel.refreshSingleStock(valuation.holding) },
                                onEdit = { editingStock = valuation.holding },
                                onDelete = { deletingStock = valuation.holding }
                            )
                        }
                    }
                }
            }
        }
    }

    // 單一帳戶獨立交易明細 BottomSheet
    val selectedAcc = uiState.selectedAccount
    if (selectedAcc != null) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.selectAccount(null) },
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
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!selectedAcc.account.bankCode.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(ext.sageLight)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = selectedAcc.account.bankCode,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ext.sageDark
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = selectedAcc.account.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selectedAcc.account.isLocked) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(ext.expense.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "已鎖定",
                                        tint = ext.expense,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "已鎖定",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ext.expense
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${selectedAcc.account.type.displayName} · 初始餘額 ${
                                DateAndCurrencyUtils.formatAmount(selectedAcc.account.initialBalance)
                            }",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(selectedAcc.currentBalance),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (selectedAcc.currentBalance < 0) ext.expense else ext.sageDark
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 單一帳戶快速打平按鈕
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selectedAcc.account.isLocked) {
                                ext.contentCard.copy(alpha = 0.6f)
                            } else {
                                ext.sageLight
                            }
                        )
                        .clickable(enabled = !selectedAcc.account.isLocked) {
                            reconcilingAccountId = selectedAcc.account.id
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (selectedAcc.account.isLocked) Icons.Rounded.Lock else Icons.Rounded.Balance,
                            contentDescription = "餘額打平",
                            tint = if (selectedAcc.account.isLocked) ext.expense else ext.sageDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedAcc.account.isLocked) {
                                "帳戶已鎖定，解鎖後才能餘額打平"
                            } else {
                                "帳面與實際金額不符？點此快速打平"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = if (selectedAcc.account.isLocked) ext.expense else ext.sageDark
                        )
                    }
                    if (!selectedAcc.account.isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = ext.subtleDivider)
                Spacer(modifier = Modifier.height(10.dp))

                if (uiState.selectedAccountTransactions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "此帳戶尚無交易或轉帳紀錄",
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
                            items = uiState.selectedAccountTransactions,
                            key = { it.transaction.id }
                        ) { tx ->
                            TransactionListItem(
                                item = tx,
                                perspectiveAccountId = selectedAcc.account.id,
                                onClick = {
                                    viewModel.selectAccount(null)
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

    AccountScreenDialogsHost(
        viewModel = viewModel,
        uiState = uiState,
        rewardRulesUrl = rewardRulesUrl,
        isSyncingRewardRules = isSyncingRewardRules,
        rewardRulesLastSyncedAt = rewardRulesLastSyncedAt,
        cardPresetsUrl = cardPresetsUrl,
        isSyncingCardPresets = isSyncingCardPresets,
        cardPresetsLastSyncedAt = cardPresetsLastSyncedAt,
        stockOcrBetaEnabled = stockOcrBetaEnabled,
        stockValuationConfig = stockValuationConfig,
        showStockValuationConfigDialog = showStockValuationConfigDialog,
        onDismissStockValuationConfig = { showStockValuationConfigDialog = false },
        showAddAccountDialog = showAddAccountDialog,
        onDismissAddAccount = { showAddAccountDialog = false },
        editingAccount = editingAccount,
        onDismissEditAccount = { editingAccount = null },
        deletingAccount = deletingAccount,
        onDismissDeleteAccount = { deletingAccountId = null },
        reconcilingAccount = reconcilingAccount,
        onDismissReconcileAccount = { reconcilingAccountId = null },
        showAddCardDialog = showAddCardDialog,
        onDismissAddCard = { showAddCardDialog = false },
        editingCard = editingCard,
        onDismissEditCard = { editingCard = null },
        deletingCard = deletingCard,
        onDismissDeleteCard = { deletingCardId = null },
        payingBillCard = payingBillCard,
        onDismissPayBill = { payingBillCardId = null },
        showRewardExclusionGuide = showRewardExclusionGuide,
        onDismissRewardExclusionGuide = { showRewardExclusionGuide = false },
        showAddManualRewardDialog = showAddManualRewardDialog,
        onDismissAddManualReward = { showAddManualRewardDialog = false },
        editingManualReward = editingManualReward,
        onDismissEditManualReward = { editingManualReward = null },
        deletingManualReward = deletingManualReward,
        onDismissDeleteManualReward = { deletingManualReward = null },
        portfolioOcrResult = portfolioOcrResult,
        onDismissPortfolioOcr = { portfolioOcrResult = null },
        onLaunchPortfolioScreenshotPicker = launchPortfolioScreenshotPicker,
        showAddStockDialog = showAddStockDialog,
        onDismissAddStock = { showAddStockDialog = false },
        editingStock = editingStock,
        onDismissEditStock = { editingStock = null },
        deletingStock = deletingStock,
        onDismissDeleteStock = { deletingStock = null },
        onTransactionClick = onTransactionClick
    )

    settlingSplit?.let { splitItem ->
        SettleReimbursableSplitDialog(
            item = splitItem,
            accounts = uiState.accounts,
            onDismiss = { settlingSplit = null },
            onConfirm = { createRecoveryTx, depositAccountId ->
                settlingSplit = null
                viewModel.settleReimbursableSplit(
                    splitId = splitItem.split.id,
                    createRecoveryTransaction = createRecoveryTx,
                    depositAccountId = depositAccountId
                )
            }
        )
    }

    unsettlingSplit?.let { splitItem ->
        UnsettleReimbursableDialog(
            amount = splitItem.split.amount,
            counterpartyName = splitItem.split.counterpartyName,
            hasRecoveryTransaction = splitItem.split.settlementTransactionId != null,
            isProcessing = false,
            onDismiss = { unsettlingSplit = null },
            onConfirm = { deleteRecoveryTx ->
                unsettlingSplit = null
                viewModel.unsettleReimbursableSplit(
                    splitId = splitItem.split.id,
                    deleteRecoveryTransaction = deleteRecoveryTx
                )
            }
        )
    }

    val allHoldings = remember(uiState.stockPortfolio.items) {
        uiState.stockPortfolio.items.map { it.holding }
    }
    val allHoldingsById = remember(allHoldings) { allHoldings.associateBy { it.id } }

    if (showAddDividendDialog && allHoldings.isNotEmpty()) {
        StockDividendEditorDialog(
            holdings = allHoldings,
            initialDividend = null,
            onDismiss = { showAddDividendDialog = false },
            onConfirm = { id, holdingId, exDate, payDate, shares, divPerShare, remittanceFee, nhiFee, note ->
                showAddDividendDialog = false
                viewModel.saveStockDividend(
                    id = id,
                    holdingId = holdingId,
                    exDividendDate = exDate,
                    paymentDate = payDate,
                    sharesHeldAtExDate = shares,
                    dividendPerShare = divPerShare,
                    remittanceFee = remittanceFee,
                    healthInsuranceFee = nhiFee,
                    note = note
                )
            }
        )
    }

    editingDividend?.let { div ->
        StockDividendEditorDialog(
            holdings = allHoldings,
            initialDividend = div,
            onDismiss = { editingDividend = null },
            onConfirm = { id, holdingId, exDate, payDate, shares, divPerShare, remittanceFee, nhiFee, note ->
                editingDividend = null
                viewModel.saveStockDividend(
                    id = id,
                    holdingId = holdingId,
                    exDividendDate = exDate,
                    paymentDate = payDate,
                    sharesHeldAtExDate = shares,
                    dividendPerShare = divPerShare,
                    remittanceFee = remittanceFee,
                    healthInsuranceFee = nhiFee,
                    note = note
                )
            }
        )
    }

    receivingDividend?.let { div ->
        MarkDividendReceivedDialog(
            dividend = div,
            holding = allHoldingsById[div.holdingId],
            accounts = uiState.accounts,
            onDismiss = { receivingDividend = null },
            onConfirm = { depositAccountId, remittanceFee, nhiFee, grossOverride, createIncomeTx ->
                receivingDividend = null
                viewModel.markDividendReceived(
                    dividendId = div.id,
                    depositAccountId = depositAccountId,
                    remittanceFee = remittanceFee,
                    healthInsuranceFee = nhiFee,
                    grossAmountOverride = grossOverride,
                    createIncomeTransaction = createIncomeTx
                )
            }
        )
    }

    reinvestingDividend?.let { div ->
        ReinvestDividendDialog(
            dividend = div,
            holding = allHoldingsById[div.holdingId],
            onDismiss = { reinvestingDividend = null },
            onConfirm = { shares, totalCost ->
                reinvestingDividend = null
                viewModel.reinvestDividend(
                    dividendId = div.id,
                    reinvestedShares = shares,
                    reinvestTotalCostOriginal = totalCost
                )
            }
        )
    }

    unmarkingDividend?.let { div ->
        val hasIncomeTx = div.recoveryTransactionId != null
        AlertDialog(
            onDismissRequest = { unmarkingDividend = null },
            title = { Text("取消 ${div.symbol} 配息入帳？") },
            text = {
                Text(
                    if (hasIncomeTx) {
                        "此筆配息已連動股利收入交易（${DateAndCurrencyUtils.formatAmount(div.netAmount)}），取消入帳時是否一併刪除該筆股利收入交易並扣回帳戶餘額？"
                    } else {
                        "確定要將此筆配息恢復為「預估」狀態嗎？"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        unmarkingDividend = null
                        viewModel.unmarkDividendReceived(
                            dividendId = div.id,
                            deleteIncomeTransaction = hasIncomeTx
                        )
                    }
                ) {
                    Text(if (hasIncomeTx) "取消並刪除入帳交易" else "確認取消", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { unmarkingDividend = null }) { Text("返回") }
            }
        )
    }

    deletingDividend?.let { div ->
        AlertDialog(
            onDismissRequest = { deletingDividend = null },
            title = { Text("刪除 ${div.symbol} 配息紀錄？") },
            text = {
                Text("確定要刪除除息日 ${DateAndCurrencyUtils.formatFullDate(div.exDividendDate)} 的配息紀錄嗎？")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingDividend = null
                        viewModel.deleteStockDividend(div)
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDividend = null }) { Text("取消") }
            }
        )
    }
}
