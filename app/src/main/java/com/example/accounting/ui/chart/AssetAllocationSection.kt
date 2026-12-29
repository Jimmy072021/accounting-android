package com.example.accounting.ui.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.accounting.domain.calculator.AssetAllocationSummary
import com.example.accounting.domain.calculator.AssetAllocationTarget
import com.example.accounting.domain.calculator.AssetClassAllocationItem
import com.example.accounting.domain.calculator.RebalanceMode
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.components.MorandiDonutChart
import com.example.accounting.ui.theme.AccountingTheme
import java.util.Locale

private val QuickNewCapitalOptions = listOf(
    10_000L to "+1萬",
    30_000L to "+3萬",
    50_000L to "+5萬",
    100_000L to "+10萬"
)

@Composable
internal fun AssetAllocationSection(
    summary: AssetAllocationSummary,
    selectedSliceId: String?,
    onSliceClick: (String) -> Unit,
    onNewCapitalChange: (Long) -> Unit,
    onEditTargetClick: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var rebalanceMode by remember { mutableStateOf(RebalanceMode.ADD_ONLY) }
    var capitalInputText by remember(summary.newCapitalTwd) {
        mutableStateOf(summary.newCapitalTwd.takeIf { it > 0L }?.toString().orEmpty())
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 總資產 / 負債 / 淨資產摘要卡（分母嚴格為現金+個股+ETF，不含負債）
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
                    Text(
                        text = "資產負債與淨值總覽",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (summary.hasAnyOverThreshold) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ext.expense.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "偏離門檻",
                                tint = ext.expense,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "已觸發 ±${summary.target.rebalanceThresholdPercent}% 門檻",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.expense
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AllocationSummaryPill(
                        label = "總資產（現金+股+ETF）",
                        value = DateAndCurrencyUtils.formatAmount(summary.totalPositiveAssetsTwd, false),
                        valueColor = ext.sageDark,
                        modifier = Modifier.weight(1f)
                    )
                    AllocationSummaryPill(
                        label = "負債（信用卡等）",
                        value = DateAndCurrencyUtils.formatAmount(summary.debtAmountTwd, false),
                        valueColor = if (summary.debtAmountTwd > 0L) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "淨資產（總資產 - 負債）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (summary.debtAmountTwd > 0L) {
                                Text(
                                    text = "負債佔總資產 ${String.format(Locale.US, "%.1f%%", summary.debtToAssetsPercent)}" +
                                        if (summary.isDebtOverThreshold) "（超過目標 ${summary.target.debtPercent}% + 門檻）" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (summary.isDebtOverThreshold) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(summary.netWorthTwd),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (summary.netWorthTwd < 0L) ext.expense else ext.sageDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "佔比與再平衡分母一律採「總資產（現金＋個股＋ETF）」，負債獨立列示不稀釋投資部位。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 2. 莫蘭迪環狀圖（目前資產配置）
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (ext.isDark) ext.contentCard else MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "目前配置比例",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ext.sageLight)
                            .clickable(onClick = onEditTargetClick)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "調整目標配置",
                            tint = ext.sageDark,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "目標 ${summary.target.cashPercent}/${summary.target.stockPercent}/${summary.target.etfPercent}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                    }
                }

                MorandiDonutChart(
                    chartModel = summary.pieChart,
                    selectedSliceId = selectedSliceId,
                    onSliceClick = onSliceClick
                )
            }
        }

        // 3. 各資產類別目前 vs 目標佔比
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ext.contentCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "目標權重偏離監控（門檻 ±${summary.target.rebalanceThresholdPercent}%）",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))

                summary.items.forEachIndexed { idx, item ->
                    AssetClassComparisonRow(item = item)
                    if (idx < summary.items.lastIndex) {
                        HorizontalDivider(
                            color = ext.subtleDivider,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // 4. 再平衡試算卡（只加碼不賣出 vs 總額對齊）
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ext.contentCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Balance,
                        contentDescription = null,
                        tint = ext.sageDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "再平衡試算",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RebalanceMode.entries.forEach { mode ->
                        val selected = rebalanceMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) ext.headerBackground else Color.Transparent)
                                .clickable { rebalanceMode = mode }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (rebalanceMode == RebalanceMode.ADD_ONLY) {
                    OutlinedTextField(
                        value = capitalInputText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(10)
                            capitalInputText = digits
                            onNewCapitalChange(digits.toLongOrNull() ?: 0L)
                        },
                        label = { Text("本次預計新投入資金 (NT$)") },
                        placeholder = { Text("例：30000") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickNewCapitalOptions.forEach { option ->
                            val selected = summary.newCapitalTwd == option.first
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) ext.headerBackground else ext.sageLight)
                                    .clickable {
                                        capitalInputText = option.first.toString()
                                        onNewCapitalChange(option.first)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = option.second,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.White else ext.sageDark
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "建議加碼分配（依缺口比例採最大餘額法，整數元無尾差）：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    summary.items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(item.assetClass.colorHex))
                                )
                                Text(
                                    text = item.assetClass.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = if (item.suggestedAddTwd > 0L) {
                                    "買進 ${DateAndCurrencyUtils.formatAmount(item.suggestedAddTwd)}"
                                } else {
                                    "暫不加碼 (NT$ 0)"
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (item.suggestedAddTwd > 0L) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Text(
                        text = "依目前總資產（${DateAndCurrencyUtils.formatAmount(summary.totalPositiveAssetsTwd)}）直接對齊目標佔比之增減金額：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    summary.items.forEach { item ->
                        val delta = item.alignmentDeltaTwd
                        val deltaColor = when {
                            delta > 0L -> ext.sageDark
                            delta < 0L -> ext.expense
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val actionLabel = when {
                            delta > 0L -> "需買進 ${DateAndCurrencyUtils.formatAmount(delta)}"
                            delta < 0L -> "需減碼 ${DateAndCurrencyUtils.formatAmount(-delta)}"
                            else -> "已達目標"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(item.assetClass.colorHex))
                                    )
                                    Text(
                                        text = item.assetClass.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "目標金額 ${DateAndCurrencyUtils.formatAmount(item.alignmentTargetTwd)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = deltaColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllocationSummaryPill(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "NT$ $value",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AssetClassComparisonRow(item: AssetClassAllocationItem) {
    val ext = AccountingTheme.extendedColors
    val classColor = Color(item.assetClass.colorHex)
    val devSign = if (item.deviationPercent > 0.0) "+" else ""
    val devText = "$devSign${String.format(Locale.US, "%.1f%%", item.deviationPercent)}"

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(classColor)
                )
                Text(
                    text = item.assetClass.label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (item.isOverThreshold) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ext.expense.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "偏離 $devText",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.expense
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = DateAndCurrencyUtils.formatAmount(item.currentAmountTwd),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "目前 ${String.format(Locale.US, "%.1f%%", item.currentPercent)} / 目標 ${item.targetPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isOverThreshold) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LinearProgressIndicator(
            progress = { (item.currentPercent / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50)),
            color = classColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
internal fun EditAssetAllocationTargetDialog(
    currentTarget: AssetAllocationTarget,
    onDismiss: () -> Unit,
    onConfirm: (AssetAllocationTarget) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var cashText by remember(currentTarget) { mutableStateOf(currentTarget.cashPercent.toString()) }
    var stockText by remember(currentTarget) { mutableStateOf(currentTarget.stockPercent.toString()) }
    var etfText by remember(currentTarget) { mutableStateOf(currentTarget.etfPercent.toString()) }
    var debtText by remember(currentTarget) { mutableStateOf(currentTarget.debtPercent.toString()) }
    var thresholdText by remember(currentTarget) {
        mutableStateOf(currentTarget.rebalanceThresholdPercent.toString())
    }

    val cash = cashText.toIntOrNull() ?: 0
    val stock = stockText.toIntOrNull() ?: 0
    val etf = etfText.toIntOrNull() ?: 0
    val debt = debtText.toIntOrNull() ?: 0
    val threshold = thresholdText.toIntOrNull() ?: AssetAllocationTarget.DEFAULT.rebalanceThresholdPercent
    val candidate = AssetAllocationTarget(
        cashPercent = cash,
        stockPercent = stock,
        etfPercent = etf,
        debtPercent = debt,
        rebalanceThresholdPercent = threshold
    )

    val presets = listOf(
        "穩健 20/30/50" to AssetAllocationTarget(20, 30, 50, 0, threshold.coerceIn(1, 50)),
        "平衡 30/30/40" to AssetAllocationTarget(30, 30, 40, 0, threshold.coerceIn(1, 50)),
        "積極 10/40/50" to AssetAllocationTarget(10, 40, 50, 0, threshold.coerceIn(1, 50))
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設定目標資產配置") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "快速套用範本：",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ext.sageLight)
                                .clickable {
                                    cashText = preset.second.cashPercent.toString()
                                    stockText = preset.second.stockPercent.toString()
                                    etfText = preset.second.etfPercent.toString()
                                    debtText = preset.second.debtPercent.toString()
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = preset.first,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cashText,
                        onValueChange = { cashText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("現金與活存 %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("個股 %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = etfText,
                        onValueChange = { etfText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("ETF %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                    OutlinedTextField(
                        value = debtText,
                        onValueChange = { debtText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("負債目標 %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                }

                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("偏離提醒門檻 (±%，1~50)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                )

                val sumOk = candidate.totalWeightPercent == 100
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (sumOk) ext.sageLight else ext.expense.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = if (sumOk) ext.sageDark.copy(alpha = 0.35f) else ext.expense.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(10.dp)
                        )
                ) {
                    Text(
                        text = if (sumOk) {
                            "權重合計：100% ✓（門檻 ±${candidate.rebalanceThresholdPercent}%）"
                        } else {
                            "權重合計：${candidate.totalWeightPercent}%（必須剛好等於 100%）"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (sumOk) ext.sageDark else ext.expense,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(candidate) },
                enabled = candidate.isValid,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("儲存目標", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
