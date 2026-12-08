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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.data.ocr.StockScreenshotOcrEngine
import com.example.accounting.domain.ocr.StockPortfolioOcrResult
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.components.TransactionListItem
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
    val ext = AccountingTheme.extendedColors

    var showAddAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var deletingAccountId by remember { mutableStateOf<Long?>(null) }
    var reconcilingAccountId by remember { mutableStateOf<Long?>(null) }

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
    var isScanningPortfolioOcr by remember { mutableStateOf(false) }
    var portfolioOcrResult by remember { mutableStateOf<StockPortfolioOcrResult?>(null) }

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
                    text = "資產總覽",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ext.translucentCard)
                        .clickable {
                            when (uiState.activeTab) {
                                AssetSectionTab.ACCOUNTS -> showAddAccountDialog = true
                                AssetSectionTab.CARDS -> showAddCardDialog = true
                                AssetSectionTab.REWARDS -> showAddManualRewardDialog = true
                                AssetSectionTab.STOCKS -> showAddStockDialog = true
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "新增",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when (uiState.activeTab) {
                            AssetSectionTab.ACCOUNTS -> "新增帳戶"
                            AssetSectionTab.CARDS -> "新增卡片"
                            AssetSectionTab.REWARDS -> "手動加回饋"
                            AssetSectionTab.STOCKS -> "新增持股"
                        },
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Color.White else Color.Transparent)
                            .clickable { viewModel.selectTab(tab) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isSelected) ext.sageDark else Color.White.copy(alpha = 0.92f)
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
                            isRefreshing = uiState.isRefreshingStocks,
                            showScreenshotOcr = stockOcrBetaEnabled,
                            isScanningOcr = isScanningPortfolioOcr,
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

    // ===== Account Dialogs =====
    if (showAddAccountDialog) {
        AccountEditorDialog(
            initialAccount = null,
            onDismiss = { showAddAccountDialog = false },
            onConfirm = { name, type, bankCode, initialBalance, iconKey, colorHex, isLocked ->
                viewModel.addAccount(name, type, bankCode, initialBalance, iconKey, colorHex, isLocked)
                showAddAccountDialog = false
            }
        )
    }

    editingAccount?.let { acc ->
        AccountEditorDialog(
            initialAccount = acc,
            onDismiss = { editingAccount = null },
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
                editingAccount = null
            }
        )
    }

    deletingAccount?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingAccountId = null },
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
                        deletingAccountId = null
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAccountId = null }) {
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
            onDismiss = { reconcilingAccountId = null },
            onConfirm = { targetBalance, mode, note ->
                viewModel.reconcileAccountBalance(
                    account = target.account,
                    targetBalance = targetBalance,
                    mode = mode,
                    note = note
                )
                reconcilingAccountId = null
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
            onDismiss = { showAddCardDialog = false },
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
                showAddCardDialog = false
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
            onDismiss = { editingCard = null },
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
                editingCard = null
            }
        )
    }

    deletingCard?.let { target ->
        val card = target.card
        AlertDialog(
            onDismissRequest = { deletingCardId = null },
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
                        deletingCardId = null
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCardId = null }) {
                    Text("取消")
                }
            }
        )
    }

    payingBillCard?.let { cardStats ->
        PayCreditCardDialog(
            cardStats = cardStats,
            regularAccounts = uiState.accounts,
            onDismiss = { payingBillCardId = null },
            onConfirm = { fromAccountId, amount ->
                viewModel.payCreditCardBill(
                    card = cardStats.card,
                    fromAccountId = fromAccountId,
                    amount = amount
                )
                payingBillCardId = null
            }
        )
    }

    if (showRewardExclusionGuide) {
        RewardExclusionReferenceDialog(
            onDismiss = { showRewardExclusionGuide = false },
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
            onDismiss = { showAddManualRewardDialog = false },
            onConfirm = { rewardType, rewardName, signedAmount, note ->
                viewModel.saveManualReward(
                    rewardType = rewardType,
                    rewardName = rewardName,
                    amount = signedAmount,
                    note = note
                )
                showAddManualRewardDialog = false
            }
        )
    }

    editingManualReward?.let { entry ->
        ManualRewardEditorDialog(
            initialEntry = entry,
            suggestedPointNames = suggestedPointNames,
            onDismiss = { editingManualReward = null },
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
                editingManualReward = null
            }
        )
    }

    deletingManualReward?.let { entry ->
        AlertDialog(
            onDismissRequest = { deletingManualReward = null },
            title = { Text("刪除這筆手動回饋？") },
            text = {
                val deltaText = when (entry.rewardType) {
                    com.example.accounting.data.local.CardRewardType.CASHBACK ->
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
                        deletingManualReward = null
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingManualReward = null }) {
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
                portfolioOcrResult = null
                launchPortfolioScreenshotPicker()
            },
            onDismiss = { portfolioOcrResult = null },
            onConfirm = { requests, applyCalibration, onFinished ->
                viewModel.importRecognizedStocks(
                    items = requests,
                    applyBrokerageCalibration = applyCalibration,
                    onDone = { success ->
                        onFinished()
                        if (success) portfolioOcrResult = null
                    }
                )
            }
        )
    }

    if (showAddStockDialog) {
        StockHoldingEditorDialog(
            initialHolding = null,
            showScreenshotOcr = stockOcrBetaEnabled,
            onLookupQuote = viewModel::lookupStockQuote,
            onDismiss = { showAddStockDialog = false },
            onConfirm = { symbol, name, shares, avgCost, mvAdjustmentTwd, pnlAdjustmentTwd, lotSharesSpec, quote, onFinished ->
                viewModel.saveStockHolding(
                    symbolInput = symbol,
                    customName = name,
                    shares = shares,
                    averageCost = avgCost,
                    marketValueAdjustmentTwd = mvAdjustmentTwd,
                    pnlAdjustmentTwd = pnlAdjustmentTwd,
                    lotSharesSpec = lotSharesSpec,
                    prefetchedQuote = quote,
                    onDone = { success ->
                        onFinished()
                        if (success) showAddStockDialog = false
                    }
                )
            }
        )
    }

    editingStock?.let { stock ->
        StockHoldingEditorDialog(
            initialHolding = stock,
            showScreenshotOcr = stockOcrBetaEnabled,
            onLookupQuote = viewModel::lookupStockQuote,
            onDismiss = { editingStock = null },
            onConfirm = { symbol, name, shares, avgCost, mvAdjustmentTwd, pnlAdjustmentTwd, lotSharesSpec, quote, onFinished ->
                viewModel.saveStockHolding(
                    id = stock.id,
                    symbolInput = symbol,
                    customName = name,
                    shares = shares,
                    averageCost = avgCost,
                    marketValueAdjustmentTwd = mvAdjustmentTwd,
                    pnlAdjustmentTwd = pnlAdjustmentTwd,
                    lotSharesSpec = lotSharesSpec,
                    prefetchedQuote = quote,
                    onDone = { success ->
                        onFinished()
                        if (success) editingStock = null
                    }
                )
            }
        )
    }

    deletingStock?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingStock = null },
            title = { Text("刪除持股「${target.symbol} ${target.name}」？") },
            text = { Text("確定要移除這筆股票持股紀錄嗎？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteStockHolding(target)
                        deletingStock = null
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingStock = null }) {
                    Text("取消")
                }
            }
        )
    }
}
