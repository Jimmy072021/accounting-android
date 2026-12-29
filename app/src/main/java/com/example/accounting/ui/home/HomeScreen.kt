package com.example.accounting.ui.home

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.R
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.calculator.AccountLockBalanceSummary
import com.example.accounting.domain.calculator.MonthlyBalanceSummary
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.ui.components.MonthPickerDialog
import com.example.accounting.ui.components.TransactionListItem
import com.example.accounting.ui.theme.AccountingTheme

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onTransactionClick: (TransactionWithDetails) -> Unit,
    onOpenRecurring: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showMonthPicker by remember { mutableStateOf(false) }
    var migrationHintDismissed by remember {
        mutableStateOf(AppSecurityPreferences.isMigrationHintDismissed(context))
    }
    val shouldShowMigrationHint = !uiState.isLoading &&
        !migrationHintDismissed &&
        uiState.dailyGroups.isEmpty() &&
        uiState.searchQuery.isBlank() &&
        uiState.balanceSummary.totalIncome == 0L &&
        uiState.balanceSummary.totalExpense == 0L

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HomeMorandiHeader(
            uiState = uiState,
            onMonthClick = { showMonthPicker = true },
            onOpenRecurring = onOpenRecurring,
            onToggleSearch = viewModel::toggleSearch,
            onSearchChange = viewModel::updateSearchQuery
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 148.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (shouldShowMigrationHint) {
                item(key = "v110_migration_hint") {
                    MigrationImportHintCard(
                        onOpenSettings = onOpenSettings,
                        onDismiss = {
                            AppSecurityPreferences.markMigrationHintDismissed(context)
                            migrationHintDismissed = true
                        }
                    )
                }
            }

            item(key = "rollover_progress_card") {
                RolloverProgressCard(
                    summary = uiState.balanceSummary,
                    accountLockSummary = uiState.accountLockSummary,
                    isLoading = uiState.isLoading
                )
            }

            if (uiState.isLoading) {
                item(key = "loading_placeholder") {
                    HomeLoadingPlaceholderCard()
                }
            } else if (uiState.dailyGroups.isEmpty()) {
                item(key = "empty_transactions") {
                    EmptyTransactionsCard(
                        hasSearchQuery = uiState.searchQuery.isNotBlank(),
                        monthLabel = DateAndCurrencyUtils.formatYearMonthFull(uiState.selectedYearMonth)
                    )
                }
            } else {
                uiState.dailyGroups.forEach { group ->
                    item(key = "day_${group.date}") {
                        DailyTransactionGroupCard(
                            group = group,
                            onTransactionClick = onTransactionClick
                        )
                    }
                }
            }
        }
    }

    if (showMonthPicker) {
        MonthPickerDialog(
            currentSelection = uiState.selectedYearMonth,
            onDismiss = { showMonthPicker = false },
            onMonthSelected = viewModel::selectMonth
        )
    }
}

@Composable
private fun HomeMorandiHeader(
    uiState: HomeUiState,
    onMonthClick: () -> Unit,
    onOpenRecurring: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchChange: (String) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val summary = uiState.balanceSummary
    val cashSummary = uiState.cashSummary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(ext.headerBackground)
            .statusBarsPadding()
            .padding(top = 12.dp, bottom = 20.dp)
    ) {
        // 頂部列：月份選擇器 + 固定開支快捷 + 搜尋按鈕
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(ext.translucentCard)
                    .clickable(role = Role.Button, onClick = onMonthClick)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = DateAndCurrencyUtils.formatMonthChip(uiState.selectedYearMonth),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.cd_switch_month),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(ext.translucentCard)
                        .clickable(role = Role.Button, onClick = onOpenRecurring)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EventRepeat,
                        contentDescription = stringResource(R.string.cd_recurring_expenses),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.home_recurring_chip),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }

                IconButton(
                    onClick = onToggleSearch,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ext.translucentCard)
                ) {
                    Icon(
                        imageVector = if (uiState.isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = stringResource(
                            if (uiState.isSearchActive) R.string.cd_close_search else R.string.cd_search_transactions
                        ),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = uiState.isSearchActive) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.home_search_hint),
                        color = Color.White.copy(alpha = 0.78f)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                    focusedBorderColor = Color.White.copy(alpha = 0.7f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                    focusedContainerColor = ext.translucentCard,
                    unfocusedContainerColor = ext.translucentCard
                )
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 頂部精簡雙摘要卡片：本月支出 / 目前手上現金
        val cashSubtext = when {
            uiState.isLoading -> "載入中…"
            cashSummary.cashAccountCount > 1 -> "共 ${cashSummary.cashAccountCount} 個現金帳戶合計"
            cashSummary.cashAccountCount == 1 && cashSummary.lockedCashAccountCount > 0 -> "未鎖定現金帳戶餘額"
            cashSummary.cashAccountCount == 1 -> "現金帳戶即時餘額"
            cashSummary.lockedCashAccountCount > 0 -> "現金帳戶目前皆已鎖定"
            else -> "尚未建立現金帳戶"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TranslucentSummaryCard(
                title = "本月支出",
                amount = if (uiState.isLoading) "—" else DateAndCurrencyUtils.formatAmount(summary.totalExpense),
                subtext = if (uiState.isLoading) "載入中…" else "僅計入本月實際花費",
                modifier = Modifier.weight(1f)
            )
            TranslucentSummaryCard(
                title = "目前手上現金",
                amount = if (uiState.isLoading) "—" else DateAndCurrencyUtils.formatAmount(cashSummary.availableCashBalance),
                subtext = cashSubtext,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TranslucentSummaryCard(
    title: String,
    amount: String,
    subtext: String,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(ext.translucentCard)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = amount,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtext,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RolloverProgressCard(
    summary: MonthlyBalanceSummary,
    accountLockSummary: AccountLockBalanceSummary = AccountLockBalanceSummary(),
    isLoading: Boolean = false
) {
    val ext = AccountingTheme.extendedColors

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "當月結餘進度（含跨月滾存）",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isLoading) {
                    Text(
                        text = "載入中…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (summary.isOverdraft) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ext.expense.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "透支 ${DateAndCurrencyUtils.formatAmount(summary.overdraftAmount, false)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.expense
                        )
                    }
                } else {
                    val remainingPercent = ((1f - summary.spentProgress) * 100f).toInt()
                    Text(
                        text = "剩餘 $remainingPercent%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 進度條
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ext.sageLight)
            ) {
                if (!isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(summary.spentProgress)
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (summary.isOverdraft) ext.expense else ext.headerBackground)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 滾存明細公式呈現
            RolloverBreakdownRow(
                label = "上月滾存結餘",
                value = if (isLoading) "—" else DateAndCurrencyUtils.formatAmount(summary.carryOverBalance),
                valueColor = if (!isLoading && summary.carryOverBalance < 0) ext.expense else MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            RolloverBreakdownRow(
                label = "+ 本月生活費收入",
                value = if (isLoading) "—" else DateAndCurrencyUtils.formatAmount(summary.livingAllowanceIncome),
                valueColor = ext.income
            )
            if (!isLoading && summary.otherIncome > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                RolloverBreakdownRow(
                    label = "+ 本月其他收入",
                    value = DateAndCurrencyUtils.formatAmount(summary.otherIncome),
                    valueColor = ext.income
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            RolloverBreakdownRow(
                label = "- 本月總支出",
                value = if (isLoading) "—" else DateAndCurrencyUtils.formatAmount(summary.totalExpense),
                valueColor = ext.expense
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = ext.subtleDivider, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "本月累積可用結餘",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isLoading) "—" else DateAndCurrencyUtils.formatAmount(summary.cumulativeBalance),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (!isLoading && summary.isOverdraft) ext.expense else ext.sageDark
                )
            }

            if (!isLoading && accountLockSummary.hasLockedAccounts) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = ext.sageDark, fontWeight = FontWeight.Medium)) {
                                append("總可動用 ")
                                append(DateAndCurrencyUtils.formatAmount(accountLockSummary.unlockedBalance))
                            }
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                append(" · ")
                            }
                            withStyle(SpanStyle(color = ext.expense, fontWeight = FontWeight.Medium)) {
                                append("已鎖定 ")
                                append(DateAndCurrencyUtils.formatAmount(accountLockSummary.lockedBalance))
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RolloverBreakdownRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor
        )
    }
}

@Composable
private fun DailyTransactionGroupCard(
    group: DailyTransactionGroup,
    onTransactionClick: (TransactionWithDetails) -> Unit
) {
    val ext = AccountingTheme.extendedColors

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = group.dateLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (group.dailyIncome > 0L) {
                    Text(
                        text = "收 +${DateAndCurrencyUtils.formatAmount(group.dailyIncome, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.income
                    )
                }
                if (group.dailyExpense > 0L) {
                    Text(
                        text = "支 -${DateAndCurrencyUtils.formatAmount(group.dailyExpense, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.expense
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ext.contentCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                group.transactions.forEachIndexed { index, tx ->
                    TransactionListItem(
                        item = tx,
                        onClick = { onTransactionClick(tx) }
                    )
                    if (index < group.transactions.lastIndex) {
                        HorizontalDivider(
                            color = ext.subtleDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeLoadingPlaceholderCard() {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            repeat(3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ext.sageLight.copy(alpha = 0.7f))
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ext.sageLight.copy(alpha = 0.8f))
                            )
                            Box(
                                modifier = Modifier
                                    .width(64.dp)
                                    .height(11.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ext.sageLight.copy(alpha = 0.5f))
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(58.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ext.sageLight.copy(alpha = 0.7f))
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyTransactionsCard(
    hasSearchQuery: Boolean,
    monthLabel: String
) {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (hasSearchQuery) "找不到符合條件的紀錄" else "$monthLabel 尚無交易明細",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasSearchQuery) {
                    "請嘗試其他分類、帳戶或備註關鍵字"
                } else {
                    "點擊下方「+ 記一筆」記錄生活費或日常開銷"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MigrationImportHintCard(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.sageLight.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    tint = ext.sageDark,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "從舊版（v1.0.9 以下）升級嗎？",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "新版採用全新獨立套件名稱，不會自動承接舊版資料庫。若舊版尚有帳目，請先從舊版「設定 → 完整備份」匯出，再至新版設定頁還原。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "不再顯示",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.headerBackground,
                        contentColor = Color.White
                    )
                ) {
                    Text("前往設定還原")
                }
            }
        }
    }
}
