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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.R
import com.example.accounting.domain.calculator.DailyExpenseSummary
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.components.MonthPickerDialog
import com.example.accounting.ui.components.MorandiDonutChart
import com.example.accounting.ui.theme.AccountingTheme
import java.util.Locale

@Composable
fun ChartScreen(
    viewModel: ChartViewModel,
    modifier: Modifier = Modifier,
    onShowMessage: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = AccountingTheme.extendedColors
    var showMonthPicker by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.drillDownCategory != null) {
        viewModel.closeCategoryDrillDown()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 頂部莫蘭迪色塊區：月份選擇器 + 三段式切換（支出總表 / 收入總表 / 結餘佔比）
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
                    text = stringResource(R.string.header_chart_stats),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )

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
                        categoryTitle = uiState.drillDownCategory?.categoryName
                    )
                }
            }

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
                        val drill = uiState.drillDownCategory
                        val supportsDrillDown = uiState.mode == ChartMode.EXPENSE || uiState.mode == ChartMode.INCOME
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

                        MorandiDonutChart(
                            chartModel = uiState.pieChart,
                            selectedSliceId = uiState.selectedSliceId,
                            onSliceClick = viewModel::toggleSliceSelection,
                            onSliceDrillDown = if (supportsDrillDown && drill == null) {
                                { slice ->
                                    slice.drillDownCategoryId?.let { catId ->
                                        viewModel.openCategoryDrillDown(
                                            categoryId = catId,
                                            categoryName = slice.label,
                                            colorHex = slice.colorHex
                                        )
                                    }
                                }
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
