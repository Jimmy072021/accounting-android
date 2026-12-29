package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.domain.calculator.StockHoldingValuation
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import java.util.Locale

@Composable
internal fun AccountSyncSummaryCard(
    accountCount: Int,
    totalTransactionCount: Int,
    isSyncing: Boolean,
    lastSyncedAt: Long,
    repairedLegacyCount: Int,
    onSyncNow: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.sageLight),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ext.sageDark
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "帳戶自動同步",
                            tint = ext.sageDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "帳戶自動同步",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ext.sageLight)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isSyncing) "更新中" else "已啟用",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            isSyncing -> "正在核對記帳明細與舊版資料並重算餘額..."
                            lastSyncedAt > 0L -> "上次同步 ${DateAndCurrencyUtils.formatTimeShort(lastSyncedAt)} · $accountCount 個帳戶 / $totalTransactionCount 筆明細"
                            else -> "開啟畫面時會自動校正舊版資料並重算餘額"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (repairedLegacyCount > 0 && !isSyncing) {
                        Text(
                            text = "已自動修正 $repairedLegacyCount 筆舊版異動資料",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = ext.sageDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ext.headerBackground)
                    .clickable(enabled = !isSyncing, onClick = onSyncNow)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "立即更新帳戶餘額",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isSyncing) "同步中" else "立即更新",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
internal fun AccountCard(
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
internal fun StockPortfolioSummaryCard(
    portfolio: StockPortfolioSummary,
    valuationConfig: StockValuationConfig = StockValuationConfig.DEFAULT,
    isRefreshing: Boolean,
    showScreenshotOcr: Boolean,
    isScanningOcr: Boolean,
    onOpenValuationConfig: () -> Unit = {},
    onScanScreenshot: () -> Unit,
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showScreenshotOcr) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ext.sageLight)
                                .clickable(enabled = !isScanningOcr && !isRefreshing, onClick = onScanScreenshot)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isScanningOcr) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = ext.sageDark
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.DocumentScanner,
                                    contentDescription = "截圖辨識匯入持股（測試版）",
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isScanningOcr) "辨識中" else "截圖辨識",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ext.headerBackground)
                            .clickable(enabled = !isRefreshing && !isScanningOcr) {
                                if (portfolio.items.isEmpty()) onAddStock() else onRefreshAll()
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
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
                                isRefreshing -> "更新中"
                                portfolio.items.isEmpty() -> if (showScreenshotOcr) "新增" else "新增持股"
                                else -> if (showScreenshotOcr) "更新現價" else "一鍵更新現價"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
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
                if (portfolio.totalReceivedDividendNetTwd > 0L) {
                    val totalPnlColor = when {
                        portfolio.totalPnlWithDividendsTwd > 0L -> ext.expense
                        portfolio.totalPnlWithDividendsTwd < 0L -> ext.income
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val totalSign = if (portfolio.totalPnlWithDividendsTwd > 0L) "+" else ""
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "含息總報酬 ${DateAndCurrencyUtils.formatSignedAmount(portfolio.totalPnlWithDividendsTwd, true)} ($totalSign${
                            String.format(Locale.US, "%.2f%%", portfolio.totalReturnWithDividendsPercent)
                        }) · 已領淨股利 ${DateAndCurrencyUtils.formatAmount(portfolio.totalReceivedDividendNetTwd)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = totalPnlColor
                    )
                }
                if (portfolio.totalEstimatedSellCostTwd > 0L) {
                    val discountSuffix = if (valuationConfig.hasFeeDiscount) {
                        "（${valuationConfig.formattedDiscountLabel}）"
                    } else {
                        ""
                    }
                    Text(
                        text = "對齊券商算法$discountSuffix · 已扣預估賣出稅費 ${DateAndCurrencyUtils.formatAmount(portfolio.totalEstimatedSellCostTwd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ext.sageLight)
                    .clickable(onClick = onOpenValuationConfig)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "設定台股券商算法",
                    tint = ext.sageDark,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "台股算法：${valuationConfig.formattedSummaryTag}（點擊調整）",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = ext.sageDark
                )
            }

            if (portfolio.latestUpdatedAt > 0L) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "最後更新：${DateAndCurrencyUtils.formatCsvDateTime(portfolio.latestUpdatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "估算參考值 · 非券商對帳單或報稅憑證（依公開報價、匯率與預設／自訂費率試算）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
internal fun StockHoldingCard(
    valuation: StockHoldingValuation,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val holding = valuation.holding
    val sharesDisplay = if (holding.sharesDouble % 1.0 == 0.0) {
        "${holding.shares.toLong()} 股"
    } else {
        "${holding.shares.stripTrailingZeros().toPlainString()} 股"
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
                        append(" · 均價 ${String.format(Locale.US, "%.2f", holding.averageCostDouble)}")
                        if (valuation.estimatedSellCostTwd > 0L) {
                            append(" · 稅費 ${DateAndCurrencyUtils.formatAmount(valuation.estimatedSellCostTwd)}")
                        }
                        if (valuation.lotCount >= 2) {
                            append(" · 分批 ${valuation.lotCount} 筆")
                        }
                        if (valuation.marketValueAdjustmentTwd != 0L || valuation.pnlAdjustmentTwd != 0L) {
                            append(" · 已校準")
                        }
                        if (!holding.custodianBank.isNullOrBlank()) {
                            append(" · 保管 ${holding.custodianBank}")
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
                        if (valuation.receivedDividendNetTwd > 0L) {
                            val totalColor = when {
                                valuation.totalPnlWithDividendsTwd > 0L -> ext.expense
                                valuation.totalPnlWithDividendsTwd < 0L -> ext.income
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val totalSign = if (valuation.totalPnlWithDividendsTwd > 0L) "+" else ""
                            Text(
                                text = "含息報酬 ${DateAndCurrencyUtils.formatSignedAmount(valuation.totalPnlWithDividendsTwd)} ($totalSign${
                                    String.format(Locale.US, "%.2f%%", valuation.totalReturnWithDividendsPercent)
                                }) · 領息 ${DateAndCurrencyUtils.formatAmount(valuation.receivedDividendNetTwd, false)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = totalColor
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (holding.currency != "TWD") {
                                "匯率 1 ${holding.currency} ≈ ${String.format(Locale.US, "%.2f", holding.exchangeRateToTwd)} TWD"
                            } else {
                                "點擊可輸入總成本計算損益"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (valuation.receivedDividendNetTwd > 0L) {
                            Text(
                                text = "已領淨股利 ${DateAndCurrencyUtils.formatAmount(valuation.receivedDividendNetTwd)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.income
                            )
                        }
                    }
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
internal fun EmptyStockCard(
    showScreenshotOcr: Boolean,
    isScanningOcr: Boolean,
    onScanScreenshot: () -> Unit,
    onAddStock: () -> Unit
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
                text = if (showScreenshotOcr) {
                    "輸入台股（如 2330、0050、00878）或美股代碼，或試用本機離線截圖辨識（測試版，不一定成功）"
                } else {
                    "輸入台股（如 2330、0050、00878）或美股代碼（如 AAPL），自動抓取即時現價並計入總資產"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showScreenshotOcr) {
                    OutlinedButton(
                        onClick = onScanScreenshot,
                        enabled = !isScanningOcr,
                        shape = RoundedCornerShape(50)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isScanningOcr) "辨識中..." else "截圖辨識（測試版）", color = ext.sageDark)
                    }
                }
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
                    Text(if (showScreenshotOcr) "手動新增" else "新增第一筆持股", color = Color.White)
                }
            }
        }
    }
}
