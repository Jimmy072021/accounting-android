package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.accounting.domain.calculator.StockHoldingValuation
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import java.util.Locale
import kotlin.math.roundToLong

@Composable
internal fun StockHoldingCostAndCalibrationSection(
    costInputMode: StockCostInputMode,
    totalCostText: String,
    avgCostText: String,
    activeCurrency: String,
    activeRate: Double,
    parsedShares: Double,
    effectiveAvgCost: Double,
    effectiveTotalCost: Double,
    previewValuation: StockHoldingValuation?,
    rawPreviewValuation: StockHoldingValuation?,
    valuationConfig: StockValuationConfig = StockValuationConfig.DEFAULT,
    effectiveMarketValueAdjustmentTwd: Long,
    effectivePnlAdjustmentTwd: Long,
    savedMarketValueAdjustmentTwd: Long,
    savedPnlAdjustmentTwd: Long,
    brokerageTargetMarketValueText: String,
    brokerageTargetPnlText: String,
    onSwitchCostInputMode: (StockCostInputMode) -> Unit,
    onTotalCostChange: (String) -> Unit,
    onAvgCostChange: (String) -> Unit,
    onBrokerageTargetMarketValueChange: (String) -> Unit,
    onBrokerageTargetPnlChange: (String) -> Unit,
    onClearSavedCalibration: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ext.contentCard)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StockCostInputMode.entries.forEach { mode ->
                val active = costInputMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) ext.headerBackground else Color.Transparent)
                        .clickable { onSwitchCostInputMode(mode) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (costInputMode == StockCostInputMode.TOTAL_COST) {
            OutlinedTextField(
                value = totalCostText,
                onValueChange = { input -> onTotalCostChange(filterDecimalInput(input)) },
                label = { Text("總成本（直接對照券商 App 的總成本，含買進手續費）") },
                placeholder = { Text("例如 4700") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
            )
        } else {
            OutlinedTextField(
                value = avgCostText,
                onValueChange = { input -> onAvgCostChange(filterDecimalInput(input)) },
                label = { Text("每股平均成本（原幣別 $activeCurrency）") },
                placeholder = { Text("例如 91.98") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
            )
        }

        if (parsedShares > 0.0 && effectiveAvgCost > 0.0) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ext.contentCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (costInputMode == StockCostInputMode.TOTAL_COST) {
                        Text(
                            text = "自動帶入每股成本：$activeCurrency ${
                                String.format(Locale.US, "%.2f", effectiveAvgCost)
                            } / 股",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                    } else {
                        val displayTotal = (effectiveTotalCost * activeRate).roundToLong()
                        Text(
                            text = "換算總成本：${DateAndCurrencyUtils.formatAmount(displayTotal)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                    }

                    if (previewValuation != null && previewValuation.hasCostBasis) {
                        val pnlTwd = previewValuation.unrealizedPnlTwd
                        val pnlPct = previewValuation.unrealizedPnlPercent
                        val pnlColor = when {
                            pnlTwd > 0L -> ext.expense
                            pnlTwd < 0L -> ext.income
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val sign = if (pnlTwd > 0L) "+" else ""
                        val status = when {
                            pnlTwd > 0L -> "目前預估賺 "
                            pnlTwd < 0L -> "目前預估虧 "
                            else -> "目前損益 "
                        }
                        Text(
                            text = "目前預估現值：${DateAndCurrencyUtils.formatAmount(previewValuation.marketValueTwd)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$status${
                                DateAndCurrencyUtils.formatSignedAmount(pnlTwd, true)
                            } ($sign${String.format(Locale.US, "%.2f%%", pnlPct)})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = pnlColor
                        )
                        val feeNote = if (previewValuation.estimatedSellCostTwd > 0L) {
                            "已對齊台股券商算法（${valuationConfig.formattedSummaryTag}）：預扣賣出手續費 ${
                                DateAndCurrencyUtils.formatAmount(previewValuation.estimatedSellFeeTwd)
                            } + 證交稅 ${
                                DateAndCurrencyUtils.formatAmount(previewValuation.estimatedSellTaxTwd)
                            }"
                        } else {
                            "外幣持股依最新匯率試算，未計入海外券商手續費"
                        }
                        Text(
                            text = feeNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (effectiveMarketValueAdjustmentTwd != 0L || effectivePnlAdjustmentTwd != 0L) {
                            val calibSummary = buildString {
                                append("券商校準：")
                                if (effectiveMarketValueAdjustmentTwd != 0L) {
                                    append("市值 ${DateAndCurrencyUtils.formatSignedAmount(effectiveMarketValueAdjustmentTwd, true)}")
                                    if (effectivePnlAdjustmentTwd != 0L) append("、")
                                }
                                if (effectivePnlAdjustmentTwd != 0L) {
                                    append("稅費微調 ${DateAndCurrencyUtils.formatSignedAmount(effectivePnlAdjustmentTwd, true)}")
                                }
                                append("（後續皆隨股價即時連動）")
                            }
                            Text(
                                text = calibSummary,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = ext.sageDark
                            )
                        }
                    }
                }
            }

            if (rawPreviewValuation != null && rawPreviewValuation.hasCostBasis) {
                OutlinedTextField(
                    value = brokerageTargetMarketValueText,
                    onValueChange = { input -> onBrokerageTargetMarketValueChange(filterUnsignedIntegerInput(input)) },
                    label = { Text("券商目前市值（選填校準，NT$）") },
                    placeholder = { Text("例如 4670（留空不變更校準）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )

                OutlinedTextField(
                    value = brokerageTargetPnlText,
                    onValueChange = { input -> onBrokerageTargetPnlChange(filterSignedIntegerInput(input)) },
                    label = { Text("券商目前累積損益（選填校準，NT$）") },
                    placeholder = { Text("例如 -42（留空不變更校準）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ext.sageLight)
                                .clickable {
                                    onBrokerageTargetPnlChange(
                                        if (brokerageTargetPnlText.startsWith("-")) {
                                            brokerageTargetPnlText.removePrefix("-")
                                        } else {
                                            "-$brokerageTargetPnlText"
                                        }
                                    )
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "±",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = ext.sageDark
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )

                if ((savedMarketValueAdjustmentTwd != 0L || savedPnlAdjustmentTwd != 0L) &&
                    brokerageTargetMarketValueText.isBlank() &&
                    brokerageTargetPnlText.isBlank()
                ) {
                    val savedDesc = buildString {
                        append("已保存校準：")
                        if (savedMarketValueAdjustmentTwd != 0L) {
                            append("市值 ${DateAndCurrencyUtils.formatSignedAmount(savedMarketValueAdjustmentTwd, true)}")
                            if (savedPnlAdjustmentTwd != 0L) append(" · ")
                        }
                        if (savedPnlAdjustmentTwd != 0L) {
                            append("損益 ${DateAndCurrencyUtils.formatSignedAmount(savedPnlAdjustmentTwd, true)}")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = savedDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.sageDark
                        )
                        Text(
                            text = "清除校準",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.expense,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onClearSavedCalibration)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (brokerageTargetMarketValueText.isNotBlank() &&
                    brokerageTargetPnlText.isBlank() &&
                    savedPnlAdjustmentTwd == 0L
                ) {
                    Text(
                        text = "提醒：只填市值會同步帶動預估損益；若只想修正現值並維持原本損益不變，請將券商累積損益也一併填入。",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.sageDark
                    )
                } else {
                    Text(
                        text = "定期定額／零股分批買進若與券商差幾元，照填券商顯示的「市值」與「累積損益」即可完全貼齊。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private const val MAX_DECIMAL_INPUT_LENGTH = 16
private const val MAX_SIGNED_INT_INPUT_LENGTH = 11

internal fun filterUnsignedIntegerInput(input: String): String {
    return buildString {
        input.forEach { ch ->
            if (length >= MAX_SIGNED_INT_INPUT_LENGTH) return@forEach
            if (ch.isDigit()) append(ch)
        }
    }
}

internal fun filterSignedIntegerInput(input: String): String {
    return buildString {
        input.forEachIndexed { idx, ch ->
            if (length >= MAX_SIGNED_INT_INPUT_LENGTH) return@forEachIndexed
            when {
                ch.isDigit() -> append(ch)
                ch == '-' && idx == 0 && isEmpty() -> append(ch)
            }
        }
    }
}

internal fun filterDecimalInput(input: String): String {
    var dotSeen = false
    return buildString {
        input.forEach { ch ->
            if (length >= MAX_DECIMAL_INPUT_LENGTH) return@forEach
            when {
                ch.isDigit() -> append(ch)
                ch == '.' && !dotSeen -> {
                    dotSeen = true
                    append(ch)
                }
            }
        }
    }
}

internal fun formatNumberInput(value: Double): String {
    if (!value.isFinite() || value == 0.0) return ""
    return if (value % 1.0 == 0.0) {
        value.roundToLong().toString()
    } else {
        String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }
}

internal fun formatTotalCostInput(value: Double, isTwd: Boolean): String {
    if (!value.isFinite() || value <= 0.0) return ""
    return if (isTwd) {
        value.roundToLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}
