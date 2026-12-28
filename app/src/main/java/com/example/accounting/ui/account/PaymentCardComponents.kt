package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.CardPortfolioSummary
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

data class CardRewardConfig(
    val rewardType: CardRewardType = CardRewardType.NONE,
    val rewardRatePercent: Double = 0.0,
    val rewardName: String = "",
    val rewardCalcMode: CardRewardCalcMode = CardRewardCalcMode.PERCENTAGE,
    val rewardSpendUnit: Long = 0L,
    val rewardUnitsPerSpend: Double = 1.0,
    val rewardMinTxAmount: Long = 0L,
    val rewardMinMonthlySpend: Long = 0L,
    val rewardThresholdMode: CardRewardThresholdMode = CardRewardThresholdMode.FULL_WHEN_MET,
    val rewardBasis: CardRewardBasis = CardRewardBasis.MONTHLY_TOTAL,
    val rewardRounding: CardRewardRounding = CardRewardRounding.ROUND
)

@Composable
fun CardPortfolioSummaryCard(
    monthNumber: Int,
    portfolio: CardPortfolioSummary,
    onAddCard: () -> Unit,
    onShowExclusionGuide: () -> Unit = {},
    onAutoExcludeNonReward: () -> Unit = {}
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
                Column {
                    Text(
                        text = "${monthNumber}月卡片刷卡總計",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "簽帳卡 ${portfolio.debitCardCount} 張 · 信用卡 ${portfolio.creditCardCount} 張",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ext.sageLight)
                        .clickable(onClick = onAddCard)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "新增卡片",
                        tint = ext.sageDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "新增卡片",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = DateAndCurrencyUtils.formatAmount(portfolio.totalMonthlySpent),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "歷史累計刷卡",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(portfolio.totalAccumulatedSpent),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark
                    )
                }
                if (portfolio.creditCardCount > 0) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "信用卡未繳 / 總額度",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${DateAndCurrencyUtils.formatAmount(portfolio.totalCreditUsed, false)} / ${
                                DateAndCurrencyUtils.formatAmount(portfolio.totalCreditLimit, false)
                            }",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (portfolio.totalCreditUsed > 0L) ext.expense else ext.sageDark
                        )
                    }
                }
            }

            if (portfolio.hasAnyRewardCards) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.sageLight)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CardGiftcard,
                            contentDescription = "刷卡回饋",
                            tint = ext.sageDark,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${monthNumber}月預估回饋（含歷史累計）",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                    }
                    if (portfolio.hasCashbackCards) {
                        Text(
                            text = "現金回饋：本月 +${DateAndCurrencyUtils.formatAmount(portfolio.totalMonthlyCashback)} · 累計 +${
                                DateAndCurrencyUtils.formatAmount(portfolio.totalAccumulatedCashback)
                            }",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (portfolio.hasPointsCards) {
                        Text(
                            text = "點數回饋：本月 +${DateAndCurrencyUtils.formatAmount(portfolio.totalMonthlyPoints, false)} 點 · 累計 +${
                                DateAndCurrencyUtils.formatAmount(portfolio.totalAccumulatedPoints, false)
                            } 點",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, ext.subtleDivider, RoundedCornerShape(50))
                        .clickable(onClick = onShowExclusionGuide)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "不回饋項目清單",
                        tint = ext.sageDark,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    val exclusionRuleSet by CardRewardExclusionRules.activeRuleSet.collectAsStateWithLifecycle()
                    val displayYear = CardRewardExclusionRules.resolveDisplayYear(exclusionRuleSet)
                    Text(
                        text = "$displayYear 不回饋清單",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark
                    )
                }

                if (portfolio.hasAnyRewardCards) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ext.sageLight)
                            .clickable(onClick = onAutoExcludeNonReward)
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "自動排除既有不回饋",
                            tint = ext.sageDark,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "自動排除不回饋明細",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyPaymentCardsCard(onAddCard: () -> Unit) {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(ext.sageLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CreditCard,
                    contentDescription = null,
                    tint = ext.sageDark,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "尚未新增任何卡片",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "• 簽帳金融卡：刷卡時自動累計金額並扣除對應銀行帳戶\n• 信用卡：獨立扣除該卡信用額度，不扣銀行存款",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onAddCard,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("新增第一張卡片", color = Color.White)
            }
        }
    }
}

@Composable
fun PaymentCardRow(
    monthNumber: Int,
    item: PaymentCardWithStats,
    canPayBill: Boolean,
    onClick: () -> Unit,
    onPayBill: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val card = item.card
    val cardColor = Color(card.colorHex)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(cardColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = card.name,
                        tint = cardColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!card.bankCode.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cardColor.copy(alpha = 0.18f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = card.bankCode,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = cardColor
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = card.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (card.cardType == CardType.CREDIT) {
                                        ext.transfer.copy(alpha = 0.16f)
                                    } else {
                                        ext.sageLight
                                    }
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = card.cardType.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (card.cardType == CardType.CREDIT) ext.transfer else ext.sageDark
                            )
                        }
                        if (card.lastFourDigits.isNotBlank()) {
                            Text(
                                text = "•••• ${card.lastFourDigits}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.hasReward) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ext.income.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = item.formatRewardBadge(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.income,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "編輯卡片",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "刪除卡片",
                        tint = ext.expense,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 簽帳金融卡 vs 信用卡 專屬狀態區塊
            if (card.cardType == CardType.DEBIT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalance,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "扣款帳戶：${item.linkedAccountName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "餘額 ${DateAndCurrencyUtils.formatAmount(item.linkedAccountBalance, false)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (item.linkedAccountBalance < 0L) ext.expense else ext.sageDark
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (item.isOverCreditLimit) "已超出信用額度" else "剩餘可用額度",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (item.isOverCreditLimit) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(item.remainingCreditLimit),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (item.remainingCreditLimit < 0L) ext.expense else ext.sageDark
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(ext.sageLight)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(item.creditUsageProgress)
                                .height(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (item.isOverCreditLimit) ext.expense else cardColor)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已用 ${DateAndCurrencyUtils.formatAmount(item.usedCreditLimit, false)} / 額度 ${
                                DateAndCurrencyUtils.formatAmount(card.creditLimit, false)
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (item.usedCreditLimit > 0L && canPayBill) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ext.headerBackground)
                                    .clickable(onClick = onPayBill)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Payments,
                                    contentDescription = "繳卡費",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "繳卡費",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = ext.subtleDivider)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "${monthNumber}月累計刷卡",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(item.monthlySpent),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "歷史總刷卡 (${item.transactionCount} 筆)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(item.totalSpent),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark
                    )
                }
            }

            if (item.hasReward) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.sageLight)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CardGiftcard,
                                contentDescription = "預估回饋",
                                tint = ext.sageDark,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${monthNumber}月回饋 +${item.formatMonthlyReward()}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "累計 +${item.formatTotalReward()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.hasThresholdRule) {
                        if (!item.isMonthlyThresholdMet && item.card.rewardMinMonthlySpend > 0L) {
                            val progress = (item.monthlyQualifiedSpend.toFloat() / item.card.rewardMinMonthlySpend.toFloat())
                                .coerceIn(0f, 1f)
                            Text(
                                text = "未達本月門檻：${DateAndCurrencyUtils.formatAmount(item.monthlyQualifiedSpend)} / ${
                                    DateAndCurrencyUtils.formatAmount(item.card.rewardMinMonthlySpend)
                                }（還差 ${DateAndCurrencyUtils.formatAmount(item.monthlyThresholdShortfall)}）",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = ext.expense
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surface)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(ext.headerBackground)
                                )
                            }
                        } else {
                            Text(
                                text = "回饋門檻：${item.formatThresholdSummary()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.sageDark
                            )
                        }
                    }
                    if (item.monthlyBelowMinTxSpent > 0L) {
                        Text(
                            text = "本月另有 ${DateAndCurrencyUtils.formatAmount(item.monthlyBelowMinTxSpent)} 未達單筆門檻（${
                                DateAndCurrencyUtils.formatAmount(item.card.rewardMinTxAmount)
                            }）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.monthlyExcludedFromRewardSpent > 0L) {
                        Text(
                            text = "本月已排除不回饋 ${DateAndCurrencyUtils.formatAmount(item.monthlyExcludedFromRewardSpent)}（符合回饋 ${
                                DateAndCurrencyUtils.formatAmount(item.monthlyRewardEligibleSpent)
                            }）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (item.totalExcludedFromRewardSpent > 0L) {
                        Text(
                            text = "歷史已排除不回饋 ${DateAndCurrencyUtils.formatAmount(item.totalExcludedFromRewardSpent)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PayCreditCardDialog(
    cardStats: PaymentCardWithStats,
    regularAccounts: List<AccountWithBalance>,
    onDismiss: () -> Unit,
    onConfirm: (fromAccountId: Long, amount: Long) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val unlockedAccounts = remember(regularAccounts) { regularAccounts.filter { !it.account.isLocked } }
    var selectedFromId by remember(cardStats.card.id, unlockedAccounts) {
        mutableStateOf(
            unlockedAccounts.firstOrNull { it.account.bankCode != null && it.account.bankCode == cardStats.card.bankCode }?.account?.id
                ?: unlockedAccounts.firstOrNull()?.account?.id
        )
    }
    var amountText by remember(cardStats.card.id) {
        mutableStateOf(cardStats.usedCreditLimit.takeIf { it > 0L }?.toString().orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("繳納「${cardStats.card.name}」卡費") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "目前未繳金額：${DateAndCurrencyUtils.formatAmount(cardStats.usedCreditLimit)}。繳款將以「帳戶轉帳」處理，不會重複計入本月支出，並會立即恢復信用卡可用額度。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("選擇扣款帳戶", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    regularAccounts.sortedBy { it.account.isLocked }.forEach { acc ->
                        val isLocked = acc.account.isLocked
                        val selected = !isLocked && acc.account.id == selectedFromId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        selected -> ext.sageLight
                                        isLocked -> ext.contentCard.copy(alpha = 0.65f)
                                        else -> ext.contentCard
                                    }
                                )
                                .then(
                                    if (selected) {
                                        Modifier.border(1.5.dp, ext.headerBackground, RoundedCornerShape(12.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable(enabled = !isLocked) { selectedFromId = acc.account.id }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "已鎖定",
                                    tint = ext.expense.copy(alpha = 0.78f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Column {
                                Text(
                                    text = acc.account.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isLocked) 0.45f else 1f)
                                )
                                Text(
                                    text = if (isLocked) "已鎖定" else DateAndCurrencyUtils.formatAmount(acc.currentBalance, false),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLocked) ext.expense.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input -> amountText = input.filter { it.isDigit() }.take(12) },
                    label = { Text("繳款金額 (NT$)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )
            }
        },
        confirmButton = {
            val amount = amountText.toLongOrNull() ?: 0L
            Button(
                onClick = {
                    val fromId = selectedFromId ?: return@Button
                    onConfirm(fromId, amount)
                },
                enabled = selectedFromId != null && amount > 0L,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("確認繳款", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
