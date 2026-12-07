package com.example.accounting.ui.account

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.accounting.domain.calculator.StockHoldingValuation
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private enum class StockChartMetricMode(val label: String) {
    PERCENT("報酬率 %"),
    AMOUNT("損益金額")
}

private val StockAllocationPalette = listOf(
    Color(0xFF6B8E78), // 鼠尾草綠
    Color(0xFF7B92A4), // 莫蘭迪藍
    Color(0xFFC49A76), // 暖陶棕
    Color(0xFFB5838D), // 煙燻玫瑰
    Color(0xFF9C89B8), // 霧灰紫
    Color(0xFF8AA899), // 淺灰綠
    Color(0xFFD4A373)  // 燕麥金
)

/**
 * 股票持股比例分佈卡片：
 * 1. 頂部直接標出「最大持股」與其佔比 %
 * 2. 多段式總持股比例條，一眼看出倉位集中度
 * 3. 依市值由高到低排行，列出每檔持股的市值與佔總持股 %
 */
@Composable
fun StockAllocationCard(
    portfolio: StockPortfolioSummary,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    val neutralColor = MaterialTheme.colorScheme.onSurfaceVariant

    val rankedItems = remember(portfolio.items) {
        portfolio.items
            .filter { it.marketValueTwd > 0L }
            .sortedByDescending { it.marketValueTwd }
    }
    if (rankedItems.isEmpty() || portfolio.totalMarketValueTwd <= 0L) return

    val largest = portfolio.largestHolding

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "持股比例分佈",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "依目前市值統計各檔佔總投資比重",
                        style = MaterialTheme.typography.labelSmall,
                        color = neutralColor
                    )
                }

                if (largest != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ext.sageLight)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "最大 ${largest.holding.symbol} · ${
                                String.format(Locale.US, "%.1f%%", largest.allocationPercent)
                            }",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = ext.sageDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 多段式總比例條
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.surface),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                rankedItems.forEachIndexed { index, item ->
                    val weight = (item.allocationPercent / 100.0).toFloat().coerceAtLeast(0.015f)
                    val color = StockAllocationPalette[index % StockAllocationPalette.size]
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .height(14.dp)
                            .background(color)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rankedItems.forEachIndexed { index, item ->
                    val barColor = StockAllocationPalette[index % StockAllocationPalette.size]
                    val ratio = (item.allocationPercent / 100.0).toFloat().coerceIn(0.02f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(barColor)
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = item.holding.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = item.holding.symbol,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = neutralColor
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = DateAndCurrencyUtils.formatAmount(item.marketValueTwd),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = neutralColor
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = String.format(Locale.US, "%.1f%%", item.allocationPercent),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(barColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 股票損益視覺化圖表卡片：
 * 1. 頂部顯示總賺賠金額與總報酬率 % 徽章（台股慣例：紅漲 / 綠跌）
 * 2. 「投入總成本 vs 目前總市值」對比長條圖，直覺證明賺多少或賠多少
 * 3. 各檔持股「雙向損益長條圖（以 0% 為中軸，向右紅條為獲利、向左綠條為虧損）」，支援切換 % / 金額尺度
 */
@Composable
fun StockPnlChartCard(
    portfolio: StockPortfolioSummary,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    val profitColor = ext.expense // 台股慣例：紅漲（獲利）
    val lossColor = ext.income    // 台股慣例：綠跌（虧損）
    val neutralColor = MaterialTheme.colorScheme.onSurfaceVariant

    var chartMode by remember { mutableStateOf(StockChartMetricMode.PERCENT) }

    val itemsWithCost = remember(portfolio.items) {
        portfolio.items
            .filter { it.hasCostBasis }
            .sortedByDescending { it.unrealizedPnlPercent }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "股票損益統計圖表",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (portfolio.totalEstimatedSellCostTwd > 0L) {
                            "對齊台股券商算法（已扣預估賣出手續費與證交稅）"
                        } else {
                            "以投入成本為基準，一眼看出賺賠與報酬率 %"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = neutralColor
                    )
                }

                if (portfolio.hasAnyCostBasis) {
                    val totalColor = when {
                        portfolio.totalUnrealizedPnlTwd > 0L -> profitColor
                        portfolio.totalUnrealizedPnlTwd < 0L -> lossColor
                        else -> neutralColor
                    }
                    val sign = if (portfolio.totalUnrealizedPnlTwd > 0L) "+" else ""
                    val pctText = "$sign${String.format(Locale.US, "%.2f%%", portfolio.totalUnrealizedPnlPercent)}"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(totalColor.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = when {
                                portfolio.totalUnrealizedPnlTwd > 0L -> "賺 $pctText"
                                portfolio.totalUnrealizedPnlTwd < 0L -> "賠 $pctText"
                                else -> "持平 0.00%"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = totalColor
                        )
                    }
                }
            }

            if (!portfolio.hasAnyCostBasis || itemsWithCost.isEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "編輯持股補上「平均買入成本」並更新現價後，即會自動繪製賺賠金額與報酬率 % 圖表。",
                        style = MaterialTheme.typography.bodySmall,
                        color = neutralColor
                    )
                }
                return@Column
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 1. 總成本 vs 總市值 對比長條圖
            val totalCost = portfolio.totalCostBasisTwd.coerceAtLeast(0L)
            val totalVal = itemsWithCost.sumOf { it.marketValueTwd }.coerceAtLeast(0L)
            val maxTotal = max(totalCost, totalVal).coerceAtLeast(1L)
            val totalPnl = portfolio.totalUnrealizedPnlTwd
            val totalPnlColor = when {
                totalPnl > 0L -> profitColor
                totalPnl < 0L -> lossColor
                else -> neutralColor
            }
            val totalSign = if (totalPnl > 0L) "+" else ""
            val totalPctStr = "$totalSign${String.format(Locale.US, "%.2f%%", portfolio.totalUnrealizedPnlPercent)}"

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                totalPnl > 0L -> "總獲利 ${DateAndCurrencyUtils.formatSignedAmount(totalPnl, true)}"
                                totalPnl < 0L -> "總虧損 ${DateAndCurrencyUtils.formatSignedAmount(totalPnl, true)}"
                                else -> "總損益 NT$0"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = totalPnlColor
                        )
                        Text(
                            text = "總報酬率 $totalPctStr",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = totalPnlColor
                        )
                    }

                    ComparisonBarRow(
                        label = "投入總成本",
                        amountText = DateAndCurrencyUtils.formatAmount(totalCost),
                        ratio = (totalCost.toFloat() / maxTotal.toFloat()).coerceIn(0.02f, 1f),
                        barColor = ext.transfer.copy(alpha = 0.72f),
                        trackColor = ext.contentCard
                    )

                    ComparisonBarRow(
                        label = "目前總市值",
                        amountText = DateAndCurrencyUtils.formatAmount(totalVal),
                        ratio = (totalVal.toFloat() / maxTotal.toFloat()).coerceIn(0.02f, 1f),
                        barColor = totalPnlColor,
                        trackColor = ext.contentCard
                    )

                    if (portfolio.totalEstimatedSellCostTwd > 0L) {
                        Text(
                            text = "※ 累積損益已預扣台股賣出手續費與證交稅（ETF 0.1%／個股 0.3%），合計約 ${
                                DateAndCurrencyUtils.formatAmount(portfolio.totalEstimatedSellCostTwd)
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = neutralColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = ext.subtleDivider)
            Spacer(modifier = Modifier.height(12.dp))

            // 2. 各檔持股雙向損益長條圖（含 % / 金額切換）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "各檔持股賺賠排行",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    StockChartMetricMode.entries.forEach { mode ->
                        val active = chartMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) ext.headerBackground else Color.Transparent)
                                .clickable { chartMode = mode }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (active) Color.White else neutralColor
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val sortedItems = remember(itemsWithCost, chartMode) {
                when (chartMode) {
                    StockChartMetricMode.PERCENT -> itemsWithCost.sortedByDescending { it.unrealizedPnlPercent }
                    StockChartMetricMode.AMOUNT -> itemsWithCost.sortedByDescending { it.unrealizedPnlTwd }
                }
            }

            val maxAbsScale = remember(sortedItems, chartMode) {
                when (chartMode) {
                    StockChartMetricMode.PERCENT -> sortedItems.maxOfOrNull { abs(it.unrealizedPnlPercent) }
                        ?.coerceAtLeast(1.0) ?: 1.0
                    StockChartMetricMode.AMOUNT -> sortedItems.maxOfOrNull { abs(it.unrealizedPnlTwd).toDouble() }
                        ?.coerceAtLeast(1.0) ?: 1.0
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sortedItems.forEach { item ->
                    val rawVal = when (chartMode) {
                        StockChartMetricMode.PERCENT -> item.unrealizedPnlPercent
                        StockChartMetricMode.AMOUNT -> item.unrealizedPnlTwd.toDouble()
                    }
                    val normalized = (rawVal / maxAbsScale).toFloat().coerceIn(-1f, 1f)
                    DivergingStockPnlRow(
                        item = item,
                        normalizedSignedRatio = normalized,
                        profitColor = profitColor,
                        lossColor = lossColor,
                        neutralColor = neutralColor,
                        trackColor = MaterialTheme.colorScheme.surface,
                        dividerColor = ext.subtleDivider
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 底部圖例
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(lossColor)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "往左：虧損 (-)",
                    style = MaterialTheme.typography.labelSmall,
                    color = neutralColor
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "0%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = neutralColor
                )
                Spacer(modifier = Modifier.width(14.dp))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(profitColor)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "往右：獲利 (+)",
                    style = MaterialTheme.typography.labelSmall,
                    color = neutralColor
                )
            }
        }
    }
}

@Composable
private fun ComparisonBarRow(
    label: String,
    amountText: String,
    ratio: Float,
    barColor: Color,
    trackColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = amountText,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio)
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun DivergingStockPnlRow(
    item: StockHoldingValuation,
    normalizedSignedRatio: Float,
    profitColor: Color,
    lossColor: Color,
    neutralColor: Color,
    trackColor: Color,
    dividerColor: Color
) {
    val pnl = item.unrealizedPnlTwd
    val pct = item.unrealizedPnlPercent
    val color = when {
        pnl > 0L -> profitColor
        pnl < 0L -> lossColor
        else -> neutralColor
    }
    val sign = if (pnl > 0L) "+" else ""
    val pctText = "$sign${String.format(Locale.US, "%.2f%%", pct)}"
    val pnlText = DateAndCurrencyUtils.formatSignedAmount(pnl, showCurrency = true)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.holding.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = item.holding.symbol,
                    style = MaterialTheme.typography.labelSmall,
                    color = neutralColor
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$pnlText ($pctText)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = color,
                maxLines = 1
            )
        }

        // 中軸雙向條（左半負值綠條，右半正值紅條）
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(trackColor)
        ) {
            val midX = size.width / 2f
            val halfWidth = midX - 4.dp.toPx()
            val barHeight = size.height - 4.dp.toPx()
            val barTop = 2.dp.toPx()
            val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

            // 繪製 0% 中央虛線
            drawLine(
                color = dividerColor,
                start = Offset(midX, 0f),
                end = Offset(midX, size.height),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
            )

            val magnitude = abs(normalizedSignedRatio)
            if (magnitude > 0.001f) {
                val barW = (halfWidth * magnitude).coerceAtLeast(6.dp.toPx())
                if (normalizedSignedRatio > 0f) {
                    drawRoundRect(
                        color = profitColor,
                        topLeft = Offset(midX + 1.dp.toPx(), barTop),
                        size = Size(barW, barHeight),
                        cornerRadius = radius
                    )
                } else {
                    drawRoundRect(
                        color = lossColor,
                        topLeft = Offset(midX - 1.dp.toPx() - barW, barTop),
                        size = Size(barW, barHeight),
                        cornerRadius = radius
                    )
                }
            }
        }
    }
}
