package com.example.accounting.ui.chart

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.R
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.calculator.DailyExpenseSummary
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.components.MonthPickerDialog
import com.example.accounting.ui.components.MorandiDonutChart
import com.example.accounting.ui.components.TransactionListItem
import com.example.accounting.ui.theme.AccountingTheme
import java.util.Locale

@Composable
fun ChartScreen(
    viewModel: ChartViewModel,
    modifier: Modifier = Modifier,
    onTransactionClick: (TransactionWithDetails) -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = AccountingTheme.extendedColors
    var showMonthPicker by remember { mutableStateOf(false) }
    var showAllocationTargetDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.drillDownSubcategory != null || uiState.drillDownCategory != null) {
        if (uiState.drillDownSubcategory != null) {
            viewModel.closeSubcategoryDrillDown()
        } else {
            viewModel.closeCategoryDrillDown()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 頂部莫蘭迪色塊區：月份選擇器 + 四段式切換（支出總表 / 收入總表 / 結餘佔比 / 資產配置）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(ext.headerBackground)
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (uiState.mode == ChartMode.ALLOCATION) {
                        "資產配置"
                    } else {
                        stringResource(R.string.header_chart_stats)
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )

                if (uiState.mode == ChartMode.ALLOCATION) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(ext.translucentCard)
                            .clickable(role = Role.Button) { showAllocationTargetDialog = true }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "設定目標配置",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "目標權重",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(ext.translucentCard)
                            .clickable(role = Role.Button) { showMonthPicker = true }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = DateAndCurrencyUtils.formatMonthChip(uiState.selectedYearMonth),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_select_month),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ext.translucentCard)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChartMode.entries.forEach { mode ->
                    val isSelected = uiState.mode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) ext.headerTabSelectedBackground else Color.Transparent)
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Tab) { viewModel.selectMode(mode) }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isSelected) ext.headerTabSelectedContent else Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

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
            if (uiState.mode == ChartMode.ALLOCATION) {
                item(key = "asset_allocation_section") {
                    AssetAllocationSection(
                        summary = uiState.assetAllocation,
                        selectedSliceId = uiState.selectedSliceId,
                        onSliceClick = viewModel::toggleSliceSelection,
                        onNewCapitalChange = viewModel::updateRebalanceNewCapital,
                        onEditTargetClick = { showAllocationTargetDialog = true }
                    )
                }
            } else {
            item(key = "quick_metrics") {
                val summary = uiState.balanceSummary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChartMetricCard(
                        label = "本月支出",
                        value = DateAndCurrencyUtils.formatAmount(summary.totalExpense, showCurrency = false),
                        valueColor = ext.expense,
                        isSelected = uiState.mode == ChartMode.EXPENSE,
                        onClick = { viewModel.selectMode(ChartMode.EXPENSE) },
                        modifier = Modifier.weight(1f)
                    )
                    ChartMetricCard(
                        label = "本月收入",
                        value = DateAndCurrencyUtils.formatAmount(summary.totalIncome, showCurrency = false),
                        valueColor = ext.income,
                        isSelected = uiState.mode == ChartMode.INCOME,
                        onClick = { viewModel.selectMode(ChartMode.INCOME) },
                        modifier = Modifier.weight(1f)
                    )
                    ChartMetricCard(
                        label = if (summary.isOverdraft) "本月透支" else "累積結餘",
                        value = DateAndCurrencyUtils.formatAmount(
                            if (summary.isOverdraft) summary.overdraftAmount else summary.cumulativeBalance,
                            showCurrency = false
                        ),
                        valueColor = if (summary.isOverdraft) ext.expense else ext.sageDark,
                        isSelected = uiState.mode == ChartMode.BALANCE,
                        onClick = { viewModel.selectMode(ChartMode.BALANCE) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (uiState.mode == ChartMode.EXPENSE) {
                item(key = "expense_daily_avg") {
                    DailyExpenseAverageCard(
                        daily = uiState.dailyExpenseSummary,
                        categoryTitle = uiState.drillDownSubcategory?.subcategoryName
                            ?: uiState.drillDownCategory?.categoryName
                    )
                }
            }

            val drillCategory = uiState.drillDownCategory
            val drillSubcategory = uiState.drillDownSubcategory
            val supportsDrillDown = uiState.mode == ChartMode.EXPENSE || uiState.mode == ChartMode.INCOME

            if (supportsDrillDown && drillCategory != null && drillSubcategory != null) {
                val recordLabel = if (uiState.mode == ChartMode.INCOME) "收入紀錄" else "消費紀錄"
                item(key = "subcategory_tx_header") {
                    SubcategoryTransactionsHeaderCard(
                        mode = uiState.mode,
                        yearMonth = uiState.selectedYearMonth,
                        category = drillCategory,
                        subcategory = drillSubcategory,
                        transactionCount = uiState.subcategoryTransactions.size,
                        totalAmount = uiState.subcategoryTotalAmount,
                        onBackClick = viewModel::closeSubcategoryDrillDown
                    )
                }

                if (uiState.subcategoryTransactionGroups.isEmpty()) {
                    item(key = "subcategory_tx_empty") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ext.contentCard,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "本月「${drillSubcategory.subcategoryName}」尚無$recordLabel",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = uiState.subcategoryTransactionGroups,
                        key = { "sub_tx_day_${it.date}" }
                    ) { group ->
                        SubcategoryDailyTransactionGroupCard(
                            group = group,
                            isIncome = uiState.mode == ChartMode.INCOME,
                            onTransactionClick = onTransactionClick
                        )
                    }

                    item(key = "subcategory_tx_hint") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "點選任一紀錄可檢視或編輯明細",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item(key = "donut_chart") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (ext.isDark) ext.contentCard else MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val drill = drillCategory
                            val backLabel = if (uiState.mode == ChartMode.INCOME) "返回收入總表" else "返回支出總表"
                            if (supportsDrillDown && drill != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(ext.sageLight)
                                            .clickable { viewModel.closeCategoryDrillDown() }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronLeft,
                                            contentDescription = backLabel,
                                            tint = ext.sageDark,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = backLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = ext.sageDark
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(drill.colorHex))
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${drill.categoryName} · 小分類",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            } else if (supportsDrillDown) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "點選大分類可展開小分類",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(ext.sageLight)
                                            .clickable { viewModel.autoClassifyFromNotes(onShowMessage) }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = "依備註自動辨識",
                                            tint = ext.sageDark,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "辨識備註",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = ext.sageDark
                                        )
                                    }
                                }
                            } else if (uiState.mode == ChartMode.BALANCE) {
                                val summary = uiState.balanceSummary
                                val balancePct = uiState.pieChart.slices
                                    .firstOrNull { it.id == "balance_remaining" }?.percentage ?: 0.0
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "本月結餘佔可用資金比例",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (summary.isOverdraft) {
                                                    ext.expense.copy(alpha = 0.14f)
                                                } else {
                                                    ext.sageLight
                                                }
                                            )
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (summary.isOverdraft) {
                                                "已透支 · 結餘 0.0%"
                                            } else {
                                                "結餘 ${String.format(Locale.US, "%.1f", balancePct)}%"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (summary.isOverdraft) ext.expense else ext.sageDark
                                        )
                                    }
                                }
                            }

                            val recordLabel = if (uiState.mode == ChartMode.INCOME) "收入紀錄" else "消費紀錄"
                            MorandiDonutChart(
                                chartModel = uiState.pieChart,
                                selectedSliceId = uiState.selectedSliceId,
                                onSliceClick = viewModel::toggleSliceSelection,
                                onSliceDrillDown = when {
                                    supportsDrillDown && drill == null -> { slice ->
                                        slice.drillDownCategoryId?.let { catId ->
                                            viewModel.openCategoryDrillDown(
                                                categoryId = catId,
                                                categoryName = slice.label,
                                                colorHex = slice.colorHex
                                            )
                                        }
                                    }
                                    supportsDrillDown && drill != null -> { slice ->
                                        slice.drillDownSubcategoryId?.let { subId ->
                                            viewModel.openSubcategoryDrillDown(
                                                subcategoryId = subId,
                                                subcategoryName = slice.label,
                                                colorHex = slice.colorHex
                                            )
                                        }
                                    }
                                    else -> null
                                },
                                drillDownActionLabel = { slice ->
                                    if (drill == null) {
                                        "查看「${slice.label}」小分類圖表"
                                    } else {
                                        "查看「${slice.label}」$recordLabel"
                                    }
                                },
                                drillDownContentDescription = if (drill == null) "查看小分類" else "查看$recordLabel",
                                hintText = if (supportsDrillDown && drill != null) {
                                    "點選小分類可查看全部$recordLabel"
                                } else {
                                    null
                                }
                            )

                            if (uiState.mode == ChartMode.BALANCE) {
                                val summary = uiState.balanceSummary
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(ext.contentCard)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    BalanceRatioStatItem(
                                        label = "可用資金",
                                        value = DateAndCurrencyUtils.formatAmount(summary.availableFunds, false),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    BalanceRatioStatItem(
                                        label = "本月已支出",
                                        value = DateAndCurrencyUtils.formatAmount(summary.totalExpense, false),
                                        color = ext.expense,
                                        modifier = Modifier.weight(1f)
                                    )
                                    BalanceRatioStatItem(
                                        label = if (summary.isOverdraft) "本月透支" else "剩餘結餘",
                                        value = DateAndCurrencyUtils.formatAmount(
                                            if (summary.isOverdraft) summary.overdraftAmount else summary.cumulativeBalance,
                                            false
                                        ),
                                        color = if (summary.isOverdraft) ext.expense else ext.income,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (uiState.accountLockSummary.hasLockedAccounts) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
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
                                                    append(DateAndCurrencyUtils.formatAmount(uiState.accountLockSummary.unlockedBalance))
                                                }
                                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                                    append(" · ")
                                                }
                                                withStyle(SpanStyle(color = ext.expense, fontWeight = FontWeight.Medium)) {
                                                    append("已鎖定 ")
                                                    append(DateAndCurrencyUtils.formatAmount(uiState.accountLockSummary.lockedBalance))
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

    if (showAllocationTargetDialog) {
        EditAssetAllocationTargetDialog(
            currentTarget = uiState.assetAllocation.target,
            onDismiss = { showAllocationTargetDialog = false },
            onConfirm = { newTarget ->
                showAllocationTargetDialog = false
                viewModel.updateAssetAllocationTarget(newTarget)
                onShowMessage(
                    "已更新目標資產配置（現金 ${newTarget.cashPercent}% / 個股 ${newTarget.stockPercent}% / ETF ${newTarget.etfPercent}%）"
                )
            }
        )
    }
}

@Composable
private fun ChartMetricCard(
    label: String,
    value: String,
    valueColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = if (isSelected) valueColor.copy(alpha = 0.12f) else ext.contentCard,
        modifier = modifier
            .clip(shape)
            .then(
                if (isSelected) {
                    Modifier.border(1.5.dp, valueColor.copy(alpha = 0.7f), shape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (isSelected) valueColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DailyExpenseAverageCard(
    daily: DailyExpenseSummary,
    categoryTitle: String?,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    val title = if (categoryTitle.isNullOrBlank()) {
        "平均每日花費"
    } else {
        "$categoryTitle · 平均每日"
    }
    val subtitle = if (daily.isCurrentMonth && daily.effectiveDays < daily.daysInMonth) {
        "本月已過 ${daily.effectiveDays} 天（共 ${daily.daysInMonth} 天）"
    } else {
        "全月 ${daily.daysInMonth} 天平均"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.contentCard,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ext.expense.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = ext.expense,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(daily.dailyAverage),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ext.expense,
                        maxLines = 1
                    )
                    Text(
                        text = " / 天",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
                if (daily.isCurrentMonth && daily.effectiveDays < daily.daysInMonth && daily.totalExpense > 0L) {
                    Text(
                        text = "全月均攤 ${DateAndCurrencyUtils.formatAmount(daily.fullMonthAverage, showCurrency = false)}/天",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceRatioStatItem(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SubcategoryTransactionsHeaderCard(
    mode: ChartMode,
    yearMonth: java.time.YearMonth,
    category: DrillDownCategory,
    subcategory: DrillDownSubcategory,
    transactionCount: Int,
    totalAmount: Long,
    onBackClick: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val isIncome = mode == ChartMode.INCOME
    val recordLabel = if (isIncome) "收入紀錄" else "消費紀錄"
    val totalColor = if (isIncome) ext.income else ext.expense
    val backLabel = "返回${category.categoryName}小分類"

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (ext.isDark) ext.contentCard else MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ext.sageLight)
                        .clickable(role = Role.Button, onClick = onBackClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = backLabel,
                        tint = ext.sageDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = backLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(subcategory.colorHex))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${category.categoryName} · ${subcategory.subcategoryName}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (ext.isDark) ext.surface else ext.contentCard)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = subcategory.subcategoryName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subcategory.subcategoryId <= 0L) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ext.sageLight)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "未指定小分類",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.sageDark
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${DateAndCurrencyUtils.formatYearMonthFull(yearMonth)} · 共 $transactionCount 筆$recordLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = DateAndCurrencyUtils.formatAmount(totalAmount),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = totalColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SubcategoryDailyTransactionGroupCard(
    group: SubcategoryTransactionDayGroup,
    isIncome: Boolean,
    onTransactionClick: (TransactionWithDetails) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val subtotalColor = if (isIncome) ext.income else ext.expense
    val subtotalPrefix = if (isIncome) "+" else "-"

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
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "${group.transactions.size} 筆 · $subtotalPrefix${DateAndCurrencyUtils.formatAmount(group.totalAmount, showCurrency = false)}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = subtotalColor
            )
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
                        onClick = { onTransactionClick(tx) },
                        displayAmountOverride = group.amountByTransactionId[tx.transaction.id]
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
