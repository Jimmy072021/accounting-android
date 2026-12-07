package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TaiwanBankCatalog
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.data.repository.ReconcileMode
import com.example.accounting.data.repository.calculateReconcilePlan
import com.example.accounting.domain.calculator.StockHoldingValuation
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.components.TransactionListItem
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import com.example.accounting.ui.theme.MorandiColorHexOptions
import java.util.Locale

private val PopularBankCodes = listOf("808", "822", "013", "812", "012", "700", "824", "004")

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
    val ext = AccountingTheme.extendedColors

    var showAddAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var deletingAccount by remember { mutableStateOf<AccountWithBalance?>(null) }
    var reconcilingAccount by remember { mutableStateOf<AccountWithBalance?>(null) }

    var showAddCardDialog by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<PaymentCardEntity?>(null) }
    var deletingCard by remember { mutableStateOf<PaymentCardWithStats?>(null) }
    var payingBillCard by remember { mutableStateOf<PaymentCardWithStats?>(null) }
    var showRewardExclusionGuide by remember { mutableStateOf(false) }

    var showAddManualRewardDialog by remember { mutableStateOf(false) }
    var editingManualReward by remember { mutableStateOf<ManualRewardEntity?>(null) }
    var deletingManualReward by remember { mutableStateOf<ManualRewardEntity?>(null) }

    var showAddStockDialog by remember { mutableStateOf(false) }
    var editingStock by remember { mutableStateOf<StockHoldingEntity?>(null) }
    var deletingStock by remember { mutableStateOf<StockHoldingEntity?>(null) }

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let {
            onShowMessage(it)
            viewModel.clearFeedback()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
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

            // 分頁切換：銀行與帳戶 / 股票投資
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
                    items(uiState.accounts, key = { it.account.id }) { accountItem ->
                        AccountCard(
                            item = accountItem,
                            onClick = { viewModel.selectAccount(accountItem.account.id) },
                            onReconcile = { reconcilingAccount = accountItem },
                            onToggleLock = { viewModel.toggleAccountLocked(accountItem.account) },
                            onEdit = { editingAccount = accountItem.account },
                            onDelete = { deletingAccount = accountItem }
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
                                onPayBill = { payingBillCard = cardItem },
                                onEdit = { editingCard = cardItem.card },
                                onDelete = { deletingCard = cardItem }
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
                            onRefreshAll = viewModel::refreshAllStockPrices,
                            onAddStock = { showAddStockDialog = true }
                        )
                    }

                    if (uiState.stockPortfolio.items.isEmpty()) {
                        item(key = "stock_empty") {
                            EmptyStockCard(onAddStock = { showAddStockDialog = true })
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
                            reconcilingAccount = selectedAcc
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
            onDismissRequest = { deletingAccount = null },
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
                        deletingAccount = null
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAccount = null }) {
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
            onDismiss = { reconcilingAccount = null },
            onConfirm = { targetBalance, mode, note ->
                viewModel.reconcileAccountBalance(
                    account = target.account,
                    targetBalance = targetBalance,
                    mode = mode,
                    note = note
                )
                reconcilingAccount = null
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
            onDismissRequest = { deletingCard = null },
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
                        deletingCard = null
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCard = null }) {
                    Text("取消")
                }
            }
        )
    }

    payingBillCard?.let { cardStats ->
        PayCreditCardDialog(
            cardStats = cardStats,
            regularAccounts = uiState.accounts,
            onDismiss = { payingBillCard = null },
            onConfirm = { fromAccountId, amount ->
                viewModel.payCreditCardBill(
                    card = cardStats.card,
                    fromAccountId = fromAccountId,
                    amount = amount
                )
                payingBillCard = null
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
    if (showAddStockDialog) {
        StockHoldingEditorDialog(
            initialHolding = null,
            onLookupQuote = viewModel::lookupStockQuote,
            onDismiss = { showAddStockDialog = false },
            onConfirm = { symbol, name, shares, avgCost, mvAdjustmentTwd, pnlAdjustmentTwd, quote, onFinished ->
                viewModel.saveStockHolding(
                    symbolInput = symbol,
                    customName = name,
                    shares = shares,
                    averageCost = avgCost,
                    marketValueAdjustmentTwd = mvAdjustmentTwd,
                    pnlAdjustmentTwd = pnlAdjustmentTwd,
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
            onLookupQuote = viewModel::lookupStockQuote,
            onDismiss = { editingStock = null },
            onConfirm = { symbol, name, shares, avgCost, mvAdjustmentTwd, pnlAdjustmentTwd, quote, onFinished ->
                viewModel.saveStockHolding(
                    id = stock.id,
                    symbolInput = symbol,
                    customName = name,
                    shares = shares,
                    averageCost = avgCost,
                    marketValueAdjustmentTwd = mvAdjustmentTwd,
                    pnlAdjustmentTwd = pnlAdjustmentTwd,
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

@Composable
private fun AccountCard(
    item: AccountWithBalance,
    onClick: () -> Unit,
    onReconcile: () -> Unit,
    onToggleLock: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val accColor = Color(item.account.colorHex)
    val isLocked = item.account.isLocked

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.contentCard,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .then(
                if (isLocked) {
                    Modifier.border(1.dp, ext.expense.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (isLocked) ext.expense.copy(alpha = 0.14f) else accColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isLocked) Icons.Rounded.Lock else IconRegistry.resolve(item.account.iconKey),
                    contentDescription = if (isLocked) "${item.account.name}（已鎖定）" else item.account.name,
                    tint = if (isLocked) ext.expense else accColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!item.account.bankCode.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accColor.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.account.bankCode,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = accColor
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = item.account.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    if (isLocked) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ext.expense.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = ext.expense,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "已鎖定",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.expense
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ext.sageLight)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.account.type.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.sageDark
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isLocked) {
                        "不可動用 · 記帳時無法選取"
                    } else {
                        "初始 ${DateAndCurrencyUtils.formatAmount(item.account.initialBalance, false)} · ${item.transactionCount} 筆明細"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isLocked) ext.expense.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = DateAndCurrencyUtils.formatAmount(item.currentBalance),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (item.currentBalance < 0) ext.expense else MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isLocked) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ext.sageLight)
                                .clickable(onClick = onReconcile)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Balance,
                                contentDescription = "餘額打平",
                                tint = ext.sageDark,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "打平",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                    }
                    IconButton(
                        onClick = onToggleLock,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (isLocked) "解鎖帳戶" else "鎖定帳戶",
                            tint = if (isLocked) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "編輯帳戶",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "刪除帳戶",
                            tint = ext.expense,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StockPortfolioSummaryCard(
    portfolio: StockPortfolioSummary,
    isRefreshing: Boolean,
    onRefreshAll: () -> Unit,
    onAddStock: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                        contentDescription = "股票現值",
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "股票投資現值",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ext.headerBackground)
                        .clickable(enabled = !isRefreshing) {
                            if (portfolio.items.isEmpty()) onAddStock() else onRefreshAll()
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = if (portfolio.items.isEmpty()) Icons.Rounded.Add else Icons.Rounded.Refresh,
                            contentDescription = "更新現價",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            isRefreshing -> "更新中..."
                            portfolio.items.isEmpty() -> "新增持股"
                            else -> "一鍵更新現價"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = DateAndCurrencyUtils.formatAmount(portfolio.totalMarketValueTwd),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            if (portfolio.hasAnyDailyChange) {
                Spacer(modifier = Modifier.height(6.dp))
                val dailyColor = when {
                    portfolio.totalDailyPnlTwd > 0L -> ext.expense
                    portfolio.totalDailyPnlTwd < 0L -> ext.income
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val dailySign = if (portfolio.totalDailyPnlTwd > 0L) "+" else ""
                Text(
                    text = "今日漲跌 ${DateAndCurrencyUtils.formatSignedAmount(portfolio.totalDailyPnlTwd, true)} ($dailySign${
                        String.format(Locale.US, "%.2f%%", portfolio.totalDailyChangePercent)
                    })",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = dailyColor
                )
            }

            if (portfolio.hasAnyCostBasis) {
                Spacer(modifier = Modifier.height(4.dp))
                val pnlColor = when {
                    portfolio.totalUnrealizedPnlTwd > 0 -> ext.expense // 台股慣例紅漲
                    portfolio.totalUnrealizedPnlTwd < 0 -> ext.income  // 台股慣例綠跌
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val sign = if (portfolio.totalUnrealizedPnlTwd > 0) "+" else ""
                Text(
                    text = "累積損益 ${DateAndCurrencyUtils.formatSignedAmount(portfolio.totalUnrealizedPnlTwd, true)} ($sign${
                        String.format(Locale.US, "%.2f%%", portfolio.totalUnrealizedPnlPercent)
                    })",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = pnlColor
                )
                if (portfolio.totalEstimatedSellCostTwd > 0L) {
                    Text(
                        text = "對齊券商算法 · 已扣預估賣出稅費 ${DateAndCurrencyUtils.formatAmount(portfolio.totalEstimatedSellCostTwd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (portfolio.latestUpdatedAt > 0L) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "最後更新：${DateAndCurrencyUtils.formatCsvDateTime(portfolio.latestUpdatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StockHoldingCard(
    valuation: StockHoldingValuation,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val holding = valuation.holding
    val sharesDisplay = if (holding.shares % 1.0 == 0.0) {
        "${holding.shares.toLong()} 股"
    } else {
        "${String.format(Locale.US, "%.2f", holding.shares)} 股"
    }

    val changeColor = when {
        valuation.dailyChange > 0.0 -> ext.expense
        valuation.dailyChange < 0.0 -> ext.income
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.contentCard,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onEdit)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ext.headerBackground.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = holding.symbol,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = ext.sageDark
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = holding.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (valuation.allocationPercent > 0.0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ext.sageLight)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "佔比 ${String.format(Locale.US, "%.1f%%", valuation.allocationPercent)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                            }
                        }
                    }
                    Text(
                        text = "$sharesDisplay · 股價 ${holding.currency} ${
                            if (holding.lastPrice > 0.0) String.format(Locale.US, "%.2f", holding.lastPrice) else "--"
                        }",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(valuation.marketValueTwd),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (valuation.hasDailyChange) {
                        val sign = if (valuation.dailyChange > 0.0) "+" else ""
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(changeColor.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "$sign${String.format(Locale.US, "%.2f", valuation.dailyChange)} ($sign${
                                    String.format(Locale.US, "%.2f%%", valuation.dailyChangePercent)
                                })",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = changeColor
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = ext.subtleDivider)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (valuation.hasCostBasis) {
                    val pnlColor = when {
                        valuation.unrealizedPnlTwd > 0 -> ext.expense
                        valuation.unrealizedPnlTwd < 0 -> ext.income
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val sign = if (valuation.unrealizedPnlTwd > 0) "+" else ""
                    val costSummaryLine = buildString {
                        append("總成本 ${DateAndCurrencyUtils.formatAmount(valuation.costBasisTwd)}")
                        append(" · 均價 ${String.format(Locale.US, "%.2f", holding.averageCost)}")
                        if (valuation.estimatedSellCostTwd > 0L) {
                            append(" · 稅費 ${DateAndCurrencyUtils.formatAmount(valuation.estimatedSellCostTwd)}")
                        }
                        if (valuation.marketValueAdjustmentTwd != 0L || valuation.pnlAdjustmentTwd != 0L) {
                            append(" · 已校準")
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = costSummaryLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "累積損益 ${DateAndCurrencyUtils.formatSignedAmount(valuation.unrealizedPnlTwd)} ($sign${
                                String.format(Locale.US, "%.2f%%", valuation.unrealizedPnlPercent)
                            })",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = pnlColor
                        )
                    }
                } else {
                    Text(
                        text = if (holding.currency != "TWD") {
                            "匯率 1 ${holding.currency} ≈ ${String.format(Locale.US, "%.2f", holding.exchangeRateToTwd)} TWD"
                        } else {
                            "點擊可輸入總成本計算損益"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "刷新現價",
                            tint = ext.sageDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "編輯持股",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "刪除持股",
                            tint = ext.expense,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStockCard(onAddStock: () -> Unit) {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "尚未新增任何股票持股",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "輸入台股（如 2330、0050、00878）或美股代碼（如 AAPL），自動抓取即時現價並計入總資產",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onAddStock,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("新增第一筆持股", color = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountEditorDialog(
    initialAccount: AccountEntity?,
    onDismiss: () -> Unit,
    onConfirm: (String, AccountType, String?, Long, String, Long, Boolean) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var name by remember(initialAccount?.id) { mutableStateOf(initialAccount?.name.orEmpty()) }
    var type by remember(initialAccount?.id) { mutableStateOf(initialAccount?.type ?: AccountType.BANK) }
    var bankCode by remember(initialAccount?.id) { mutableStateOf(initialAccount?.bankCode) }
    var initialBalanceText by remember(initialAccount?.id) {
        mutableStateOf((initialAccount?.initialBalance ?: 0L).toString())
    }
    var iconKey by remember(initialAccount?.id) {
        mutableStateOf(initialAccount?.iconKey ?: "bank")
    }
    var colorHex by remember(initialAccount?.id) {
        mutableLongStateOf(initialAccount?.colorHex ?: MorandiColorHexOptions.first())
    }
    var isLocked by remember(initialAccount?.id) {
        mutableStateOf(initialAccount?.isLocked ?: false)
    }
    var showBankPicker by remember { mutableStateOf(false) }

    val popularBanks = remember {
        PopularBankCodes.mapNotNull { code -> TaiwanBankCatalog.banks.firstOrNull { it.code == code } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialAccount == null) "新增帳戶" else "編輯帳戶") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("帳戶類型", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccountType.regularTypes.forEach { accType ->
                        val selected = accType == type
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) ext.headerBackground else ext.contentCard)
                                .clickable {
                                    type = accType
                                    iconKey = when (accType) {
                                        AccountType.CASH -> "cash"
                                        AccountType.POST_OFFICE -> "post_office"
                                        AccountType.BANK -> "bank"
                                        AccountType.E_WALLET -> "e_wallet"
                                        AccountType.CREDIT_CARD -> "card"
                                        AccountType.OTHER -> "wallet"
                                    }
                                    if (accType != AccountType.BANK && accType != AccountType.POST_OFFICE) {
                                        bankCode = null
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = accType.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // 選擇銀行（38家台灣銀行清單 + 常用快捷）
                if (type == AccountType.BANK || type == AccountType.POST_OFFICE) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ext.sageLight)
                                .clickable { showBankPicker = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountBalance,
                                    contentDescription = "選擇銀行",
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (!bankCode.isNullOrBlank()) {
                                        "已選銀行：$bankCode $name（點此更換）"
                                    } else {
                                        "從台灣銀行清單選擇（共 ${TaiwanBankCatalog.banks.size} 家）"
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = ext.sageDark
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = ext.sageDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            popularBanks.forEach { bank ->
                                val selected = bankCode == bank.code
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) Color(bank.colorHex) else ext.contentCard)
                                        .clickable {
                                            name = bank.name
                                            bankCode = bank.code
                                            colorHex = bank.colorHex
                                            type = if (bank.code == "700") AccountType.POST_OFFICE else AccountType.BANK
                                            iconKey = if (bank.code == "700") "post_office" else "bank"
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "${bank.code} ${bank.name}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("帳戶名稱（可加註別名，如：玉山薪轉）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )

                val isBalanceInputValid = initialBalanceText.isEmpty() ||
                    initialBalanceText == "-" ||
                    initialBalanceText.toLongOrNull() != null

                OutlinedTextField(
                    value = initialBalanceText,
                    onValueChange = { input ->
                        val isNegative = input.startsWith("-")
                        val digits = input.filter { it.isDigit() }.take(12)
                        initialBalanceText = if (isNegative) "-$digits" else digits
                    },
                    label = { Text("初始餘額 (NT$)") },
                    isError = !isBalanceInputValid,
                    supportingText = if (!isBalanceInputValid) {
                        { Text("請輸入有效整數金額") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )

                Text("圖示", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconRegistry.accountIconOptions.forEach { opt ->
                        val selected = opt.key == iconKey
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color(colorHex) else ext.contentCard)
                                .clickable { iconKey = opt.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.label,
                                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Text("代表色", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MorandiColorHexOptions.forEach { hex ->
                        val selected = hex == colorHex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (selected) Modifier.border(2.5.dp, ext.sageDark, CircleShape) else Modifier
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isLocked) ext.expense.copy(alpha = 0.10f) else ext.contentCard)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = if (isLocked) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "鎖定帳戶（不可動用）",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "顯示鎖頭且無法在記一筆或扣款時選取",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isLocked,
                        onCheckedChange = { isLocked = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ext.expense
                        )
                    )
                }
            }
        },
        confirmButton = {
            val parsedBalance = when {
                initialBalanceText.isBlank() || initialBalanceText == "-" -> 0L
                else -> initialBalanceText.toLongOrNull()
            }
            Button(
                onClick = {
                    val balance = parsedBalance ?: return@Button
                    onConfirm(name, type, bankCode, balance, iconKey, colorHex, isLocked)
                },
                enabled = name.isNotBlank() && parsedBalance != null,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("儲存", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )

    if (showBankPicker) {
        BankPickerDialog(
            onDismiss = { showBankPicker = false },
            onBankSelected = { bank ->
                name = bank.name
                bankCode = bank.code
                colorHex = bank.colorHex
                type = if (bank.code == "700") AccountType.POST_OFFICE else AccountType.BANK
                iconKey = if (bank.code == "700") "post_office" else "bank"
            }
        )
    }
}

@Composable
private fun ReconcileBalanceDialog(
    accountItem: AccountWithBalance,
    onDismiss: () -> Unit,
    onConfirm: (targetBalance: Long, mode: ReconcileMode, note: String) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val currentBalance = accountItem.currentBalance

    var targetText by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(ReconcileMode.RECORD_TRANSACTION) }
    var note by remember { mutableStateOf("") }

    val parsedTarget = remember(targetText) {
        if (targetText.isBlank() || targetText == "-") null else targetText.toLongOrNull()
    }
    val plan = remember(currentBalance, parsedTarget) {
        parsedTarget?.let { calculateReconcilePlan(currentBalance, it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Balance,
                contentDescription = null,
                tint = ext.sageDark,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "餘額打平 · ${accountItem.account.name}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.contentCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "目前帳面餘額",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(currentBalance),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (currentBalance < 0) ext.expense else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                OutlinedTextField(
                    value = targetText,
                    onValueChange = { input ->
                        val cleaned = input.filterIndexed { index, c ->
                            c.isDigit() || (index == 0 && c == '-')
                        }.take(11)
                        targetText = cleaned
                    },
                    label = { Text("目前實際金額（手上 / 銀行餘額）") },
                    placeholder = { Text("例如 ${currentBalance.coerceAtLeast(0L)}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground,
                        unfocusedBorderColor = ext.subtleDivider
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // 即時差額預覽卡
                plan?.let { p ->
                    val (bgColor, accentColor, headline, detail) = when {
                        p.isBalanced -> ReconcilePreviewVisual(
                            bgColor = ext.sageLight,
                            accentColor = ext.sageDark,
                            headline = "帳面與實際金額已完全一致",
                            detail = "目前差額為 NT$0，無需進行打平。"
                        )

                        p.difference > 0L -> ReconcilePreviewVisual(
                            bgColor = ext.income.copy(alpha = 0.13f),
                            accentColor = ext.income,
                            headline = "實際多出 ${DateAndCurrencyUtils.formatSignedAmount(p.difference)}",
                            detail = if (selectedMode == ReconcileMode.RECORD_TRANSACTION) {
                                "將自動補記一筆「收入 ${DateAndCurrencyUtils.formatAmount(p.absoluteDiff)}」以打平餘額"
                            } else {
                                "將直接調高帳戶初始餘額 ${DateAndCurrencyUtils.formatSignedAmount(p.difference)}（不影響本月收支）"
                            }
                        )

                        else -> ReconcilePreviewVisual(
                            bgColor = ext.expense.copy(alpha = 0.13f),
                            accentColor = ext.expense,
                            headline = "實際短少 ${DateAndCurrencyUtils.formatSignedAmount(p.difference)}",
                            detail = if (selectedMode == ReconcileMode.RECORD_TRANSACTION) {
                                "將自動補記一筆「支出 ${DateAndCurrencyUtils.formatAmount(p.absoluteDiff)}」以打平餘額"
                            } else {
                                "將直接調低帳戶初始餘額 ${DateAndCurrencyUtils.formatSignedAmount(p.difference)}（不影響本月收支）"
                            }
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 打平方式切換
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "打平方式",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.contentCard)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ReconcileMode.entries.forEach { mode ->
                            val active = selectedMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) ext.headerBackground else Color.Transparent)
                                    .clickable { selectedMode = mode }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Text(
                        text = if (selectedMode == ReconcileMode.RECORD_TRANSACTION) {
                            "少錢補記支出、多錢補記收入（自動歸入「餘額打平」分類），明細有跡可循"
                        } else {
                            "直接修正帳戶初始餘額讓餘額對齊，不會改變本月收支統計與圖表"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (selectedMode == ReconcileMode.RECORD_TRANSACTION) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("備註（選填，如忘記記的零錢或利息）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground,
                            unfocusedBorderColor = ext.subtleDivider
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            val canConfirm = plan != null && !plan.isBalanced
            Button(
                onClick = {
                    val target = parsedTarget ?: return@Button
                    onConfirm(target, selectedMode, note)
                },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("確認打平", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private data class ReconcilePreviewVisual(
    val bgColor: Color,
    val accentColor: Color,
    val headline: String,
    val detail: String
)
