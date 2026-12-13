package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.calculator.TaiwanStockMarketValueRounding
import com.example.accounting.domain.calculator.TaiwanStockTaxRules
import com.example.accounting.ui.theme.AccountingTheme
import java.util.Locale
import kotlin.math.abs

private data class BrokerFeeDiscountPreset(
    val zhe: Double,
    val label: String
)

private val TaiwanBrokerDiscountPresets = listOf(
    BrokerFeeDiscountPreset(10.0, "無折扣 (10折)"),
    BrokerFeeDiscountPreset(6.0, "6 折"),
    BrokerFeeDiscountPreset(2.8, "2.8 折 (口袋等)"),
    BrokerFeeDiscountPreset(2.0, "2 折"),
    BrokerFeeDiscountPreset(1.0, "1 折")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StockValuationConfigDialog(
    currentConfig: StockValuationConfig,
    onDismiss: () -> Unit,
    onConfirm: (StockValuationConfig) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var selectedRounding by remember(currentConfig) {
        mutableStateOf(currentConfig.taiwanMarketValueRounding)
    }
    var discountInput by remember(currentConfig) {
        mutableStateOf(formatDiscountZheInput(currentConfig.safeFeeDiscountZhe))
    }

    val parsedDiscount = discountInput.toDoubleOrNull()
    val validDiscount = parsedDiscount?.takeIf {
        it.isFinite() &&
            it in StockValuationConfig.MIN_TAIWAN_FEE_DISCOUNT_ZHE..StockValuationConfig.DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE
    }
    val isDiscountValid = validDiscount != null
    val previewConfig = StockValuationConfig(
        taiwanMarketValueRounding = selectedRounding,
        taiwanBrokerFeeDiscountZhe = validDiscount ?: currentConfig.safeFeeDiscountZhe
    ).sanitized()
    val effectiveFeePercent = StockValuationCalculator.TAIWAN_BROKER_FEE_RATE *
        previewConfig.feeDiscountMultiplier.toDouble() * 100.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "台股券商算法設定",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "對齊各家券商的現值進位方式與電子下單手續費折數",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "台股市值（現值）進位方式",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaiwanStockMarketValueRounding.entries.forEach { option ->
                        val active = selectedRounding == option
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) ext.sageLight else ext.contentCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (active) 1.5.dp else 0.dp,
                                    color = if (active) ext.sageDark else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedRounding = option }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (active) ext.sageDark else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = option.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "台股賣出手續費折扣（折）",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TaiwanBrokerDiscountPresets.forEach { preset ->
                        val active = parsedDiscount != null && abs(parsedDiscount - preset.zhe) <= 0.001
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) ext.headerBackground else ext.contentCard)
                                .clickable { discountInput = formatDiscountZheInput(preset.zhe) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = discountInput,
                    onValueChange = { raw -> discountInput = filterDecimalInput(raw) },
                    label = { Text("自訂折數（0.1 ~ 10 折，10 代表無折扣）") },
                    placeholder = { Text("例如 2.8") },
                    suffix = { Text("折") },
                    singleLine = true,
                    isError = !isDiscountValid,
                    supportingText = {
                        if (!isDiscountValid) {
                            Text("請輸入 0.1 到 10 之間的折數（例如 2.8 或 10）")
                        } else {
                            Text(
                                "實質費率約 ${String.format(Locale.US, "%.4f%%", effectiveFeePercent)}（零股最低 NT\$1，整股最低 NT\$20）"
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )

                val activeTaxRules by TaiwanStockTaxRules.activeRuleSet.collectAsState()
                val passiveUntil = activeTaxRules.passiveBondEtfExemption.effectiveUntil?.toString() ?: "無明文期限"
                val activeBondSummary = activeTaxRules.activeBondEtfExemption?.let { win ->
                    "主動式債券 ETF（D 結尾）自 ${win.effectiveFrom} 起適用免稅。"
                } ?: "主動式債券 ETF（D 結尾）目前預設 0.1%（依立法院修法公告後可雲端更新）。"

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.contentCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "台股證交稅規則（更新日：${activeTaxRules.updatedAt}）",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• 一般股票 0.3%，一般 ETF／ETN／TDR 0.1%。\n" +
                                "• 被動式債券 ETF（B 結尾）免稅期限至 $passiveUntil，屆期未延長自動恢復 0.1%。\n" +
                                "• 槓桿型（L）與反向型（R）債券 ETF 一律 0.1%；$activeBondSummary",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.contentCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "變更後將即時套用至所有台股現值、預估賣出手續費、CSV 報表與每日損益通知。若先前曾手動校準單檔市值或損益，請視需要進入該持股清除舊校準。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (selectedRounding != TaiwanStockMarketValueRounding.DEFAULT ||
                    (parsedDiscount != null && abs(parsedDiscount - StockValuationConfig.DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE) > 0.001)
                ) {
                    TextButton(
                        onClick = {
                            selectedRounding = TaiwanStockMarketValueRounding.DEFAULT
                            discountInput = formatDiscountZheInput(StockValuationConfig.DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE)
                        }
                    ) {
                        Text("還原預設")
                    }
                }
                Button(
                    enabled = isDiscountValid,
                    onClick = { onConfirm(previewConfig) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
                ) {
                    Text("套用設定", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private fun formatDiscountZheInput(zhe: Double): String {
    if (!zhe.isFinite()) return "10"
    return if (zhe % 1.0 == 0.0) {
        zhe.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", zhe).trimEnd('0').trimEnd('.')
    }
}
