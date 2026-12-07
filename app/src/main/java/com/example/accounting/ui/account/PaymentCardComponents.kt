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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TaiwanBankCatalog
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.CardPortfolioSummary
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.formatCardReward
import com.example.accounting.data.local.model.formatRewardRate
import com.example.accounting.domain.calculator.CardRewardCalculator
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.CardRewardPreset
import com.example.accounting.domain.calculator.CardRewardPresetsCatalog
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import com.example.accounting.ui.theme.MorandiColorHexOptions

private val PopularCardBankCodes = listOf("808", "822", "013", "812", "012", "700", "824", "004")
private val QuickRewardRates = listOf("0.5", "1", "1.5", "2", "3", "5")
private val QuickSpendUnits = listOf(20L, 25L, 30L, 50L, 100L)
private val QuickMinTxAmounts = listOf(50L, 100L, 300L, 500L, 1_000L)
private val QuickMinMonthlyAmounts = listOf(1_000L, 3_000L, 5_000L, 10_000L)
private val PopularPointNames = listOf("LINE POINTS", "小樹點", "玉山 e point", "街口幣", "OPENPOINT", "P幣")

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
                    Text(
                        text = "2026 不回饋清單",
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
fun PaymentCardEditorDialog(
    initialCard: PaymentCardEntity?,
    regularAccounts: List<AccountWithBalance>,
    onDismiss: () -> Unit,
    presetsUrl: String? = null,
    isSyncingPresets: Boolean = false,
    presetsLastSyncedAt: Long = 0L,
    onSyncPresets: (() -> Unit)? = null,
    onUpdatePresetsUrl: ((String) -> Unit)? = null,
    onResetPresetsUrl: (() -> Unit)? = null,
    onConfirm: (
        name: String,
        cardType: CardType,
        bankCode: String?,
        lastFourDigits: String,
        linkedAccountId: Long?,
        creditLimit: Long,
        colorHex: Long,
        rewardConfig: CardRewardConfig
    ) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val isEditing = initialCard != null
    val presetCatalog by CardRewardPresetsCatalog.activeCatalog.collectAsStateWithLifecycle()

    var cardType by remember(initialCard?.id) {
        mutableStateOf(initialCard?.cardType ?: CardType.DEBIT)
    }
    var name by remember(initialCard?.id) {
        mutableStateOf(initialCard?.name.orEmpty())
    }
    var bankCode by remember(initialCard?.id) {
        mutableStateOf(initialCard?.bankCode)
    }
    var lastFourDigits by remember(initialCard?.id) {
        mutableStateOf(initialCard?.lastFourDigits.orEmpty())
    }
    var linkedAccountId by remember(initialCard?.id, regularAccounts) {
        val defaultBank = regularAccounts.firstOrNull { !it.account.bankCode.isNullOrBlank() }
            ?: regularAccounts.firstOrNull()
        mutableStateOf(
            initialCard?.takeIf { it.cardType == CardType.DEBIT }?.linkedAccountId
                ?: defaultBank?.account?.id
        )
    }
    var creditLimitText by remember(initialCard?.id) {
        mutableStateOf(
            initialCard?.takeIf { it.cardType == CardType.CREDIT && it.creditLimit > 0L }
                ?.creditLimit?.toString().orEmpty()
        )
    }
    var colorHex by remember(initialCard?.id) {
        mutableLongStateOf(initialCard?.colorHex ?: MorandiColorHexOptions[1])
    }
    var rewardType by remember(initialCard?.id) {
        mutableStateOf(initialCard?.rewardType ?: CardRewardType.NONE)
    }
    var rewardCalcMode by remember(initialCard?.id) {
        mutableStateOf(initialCard?.rewardCalcMode ?: CardRewardCalcMode.PERCENTAGE)
    }
    var rewardRateText by remember(initialCard?.id) {
        mutableStateOf(
            initialCard?.rewardRatePercent?.takeIf { it > 0.0 }?.let { formatRewardRate(it) }.orEmpty()
        )
    }
    var rewardSpendUnitText by remember(initialCard?.id) {
        mutableStateOf(
            initialCard?.rewardSpendUnit?.takeIf { it > 0L }?.toString() ?: "20"
        )
    }
    var rewardUnitsPerSpendText by remember(initialCard?.id) {
        mutableStateOf(
            initialCard?.rewardUnitsPerSpend?.takeIf { it > 0.0 }?.let { formatRewardRate(it) } ?: "1"
        )
    }
    var useRewardThreshold by remember(initialCard?.id) {
        mutableStateOf(
            (initialCard?.rewardMinTxAmount ?: 0L) > 0L ||
                (initialCard?.rewardMinMonthlySpend ?: 0L) > 0L
        )
    }
    var rewardMinTxText by remember(initialCard?.id) {
        mutableStateOf(
            initialCard?.rewardMinTxAmount?.takeIf { it > 0L }?.toString().orEmpty()
        )
    }
    var rewardMinMonthlyText by remember(initialCard?.id) {
        mutableStateOf(
            initialCard?.rewardMinMonthlySpend?.takeIf { it > 0L }?.toString().orEmpty()
        )
    }
    var rewardThresholdMode by remember(initialCard?.id) {
        mutableStateOf(initialCard?.rewardThresholdMode ?: CardRewardThresholdMode.FULL_WHEN_MET)
    }
    var rewardBasis by remember(initialCard?.id) {
        mutableStateOf(
            initialCard?.rewardBasis ?: CardRewardBasis.MONTHLY_TOTAL
        )
    }
    var rewardRounding by remember(initialCard?.id) {
        mutableStateOf(
            initialCard?.rewardRounding ?: CardRewardRounding.ROUND
        )
    }
    var rewardName by remember(initialCard?.id) {
        mutableStateOf(initialCard?.rewardName.orEmpty())
    }
    var showBankPicker by remember { mutableStateOf(false) }
    var showExclusionGuide by remember { mutableStateOf(false) }
    var showPresetPicker by remember { mutableStateOf(false) }
    var appliedPreset by remember(initialCard?.id) { mutableStateOf<CardRewardPreset?>(null) }

    val popularBanks = remember {
        PopularCardBankCodes.mapNotNull { code -> TaiwanBankCatalog.banks.firstOrNull { it.code == code } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "編輯卡片" else "新增卡片") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 一鍵套用台灣全銀行熱門卡片回饋範本（自動同步 GitHub card_presets.json）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.sageLight)
                        .border(1.dp, ext.headerBackground.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .clickable { showPresetPicker = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "一鍵套用卡片回饋範本",
                            tint = ext.sageDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "一鍵套用台灣銀行卡片回饋（共 ${presetCatalog.presets.size} 張）",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                            Text(
                                text = "自動帶入發卡行、現金／點數回饋率與加碼提醒",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = ext.sageDark,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Text("卡片類型", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.contentCard)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CardType.entries.forEach { typeOption ->
                        val selected = cardType == typeOption
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) ext.headerBackground else Color.Transparent)
                                .clickable(enabled = !isEditing) { cardType = typeOption }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = typeOption.displayName,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (selected) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isEditing) 0.45f else 1f)
                                }
                            )
                        }
                    }
                }

                Text(
                    text = if (cardType == CardType.DEBIT) {
                        "刷卡時會累計這張卡的消費金額，並同步從下方指定的銀行帳戶扣款。"
                    } else {
                        "刷卡時僅扣除這張信用卡的獨立信用額度，不影響銀行存款餘額；繳卡費後額度自動恢復。"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 快速選擇發卡銀行
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                contentDescription = "選擇發卡銀行",
                                tint = ext.sageDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (!bankCode.isNullOrBlank()) {
                                    "發卡銀行代碼：$bankCode（點此更換）"
                                } else {
                                    "選擇發卡銀行（選填，共 ${TaiwanBankCatalog.banks.size} 家）"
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
                                        bankCode = bank.code
                                        colorHex = bank.colorHex
                                        if (name.isBlank()) {
                                            val suffix = if (cardType == CardType.DEBIT) "簽帳卡" else "信用卡"
                                            name = "${bank.name}$suffix"
                                        }
                                        if (cardType == CardType.DEBIT) {
                                            regularAccounts.firstOrNull { it.account.bankCode == bank.code }?.let {
                                                linkedAccountId = it.account.id
                                            }
                                        }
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

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = {
                        Text(
                            if (cardType == CardType.DEBIT) {
                                "卡片名稱（如：玉山簽帳金融卡）"
                            } else {
                                "卡片名稱（如：國泰 CUBE 信用卡）"
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )

                OutlinedTextField(
                    value = lastFourDigits,
                    onValueChange = { input -> lastFourDigits = input.filter { it.isDigit() }.take(4) },
                    label = { Text("卡號後四碼（選填）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )

                if (cardType == CardType.DEBIT) {
                    Text(
                        text = "對應扣款帳戶（必選）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (regularAccounts.isEmpty()) {
                        Text(
                            text = "目前尚無可綁定的銀行或現金帳戶，請先新增帳戶。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.expense
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            regularAccounts.forEach { acc ->
                                val selected = acc.account.id == linkedAccountId
                                val accColor = Color(acc.account.colorHex)
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) ext.sageLight else ext.contentCard)
                                        .then(
                                            if (selected) {
                                                Modifier.border(1.5.dp, ext.headerBackground, RoundedCornerShape(14.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            linkedAccountId = acc.account.id
                                            if (bankCode.isNullOrBlank() && !acc.account.bankCode.isNullOrBlank()) {
                                                bankCode = acc.account.bankCode
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(accColor.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = IconRegistry.resolve(acc.account.iconKey),
                                            contentDescription = acc.account.name,
                                            tint = accColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Text(
                                            text = acc.account.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = DateAndCurrencyUtils.formatAmount(acc.currentBalance, false),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val parsedLimit = creditLimitText.toLongOrNull()
                    OutlinedTextField(
                        value = creditLimitText,
                        onValueChange = { input ->
                            creditLimitText = input.filter { it.isDigit() }.take(12)
                        },
                        label = { Text("信用額度 (NT$)") },
                        isError = creditLimitText.isNotEmpty() && (parsedLimit == null || parsedLimit <= 0L),
                        supportingText = { Text("刷卡時會從這張卡的額度扣除") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                    )
                }

                // 刷卡回饋設定（無回饋 / 現金回饋 / 點數回饋）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("刷卡回饋設定（選填）", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.contentCard)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CardRewardType.entries.forEach { option ->
                            val selected = rewardType == option
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) ext.headerBackground else Color.Transparent)
                                    .clickable {
                                        rewardType = option
                                        if (option != CardRewardType.NONE && rewardRateText.isBlank()) {
                                            rewardRateText = "1"
                                        }
                                        if (option == CardRewardType.CASHBACK && rewardName in PopularPointNames) {
                                            rewardName = ""
                                        }
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = option.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (rewardType != CardRewardType.NONE) {
                        // 回饋計算方式：依百分比 (%) 或 花多少給一點／元
                        Text("計算方式", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.contentCard)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CardRewardCalcMode.entries.forEach { modeOption ->
                                val selected = rewardCalcMode == modeOption
                                val modeLabel = when (modeOption) {
                                    CardRewardCalcMode.PERCENTAGE -> "依百分比 (%)"
                                    CardRewardCalcMode.SPEND_PER_UNIT ->
                                        if (rewardType == CardRewardType.CASHBACK) "花多少給回饋" else "花多少給一點"
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (selected) ext.headerBackground else Color.Transparent)
                                        .clickable {
                                            rewardCalcMode = modeOption
                                            if (modeOption == CardRewardCalcMode.PERCENTAGE && rewardRateText.isBlank()) {
                                                rewardRateText = "1"
                                            }
                                            if (modeOption == CardRewardCalcMode.SPEND_PER_UNIT && rewardSpendUnitText.isBlank()) {
                                                rewardSpendUnitText = "20"
                                            }
                                            if (modeOption == CardRewardCalcMode.SPEND_PER_UNIT && rewardUnitsPerSpendText.isBlank()) {
                                                rewardUnitsPerSpendText = "1"
                                            }
                                            if (modeOption == CardRewardCalcMode.SPEND_PER_UNIT && initialCard == null) {
                                                rewardBasis = CardRewardBasis.PER_TRANSACTION
                                            }
                                        }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = modeLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // 回饋計算週期：單筆計算 vs 整月計算
                        Text(
                            text = "計算週期（單筆 / 整月）",
                            style = MaterialTheme.typography.labelSmall,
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
                            CardRewardBasis.entries.forEach { basisOption ->
                                val selected = rewardBasis == basisOption
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (selected) ext.headerBackground else Color.Transparent)
                                        .clickable { rewardBasis = basisOption }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = basisOption.displayName,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Text(
                            text = when {
                                rewardCalcMode == CardRewardCalcMode.PERCENTAGE && rewardBasis == CardRewardBasis.PER_TRANSACTION ->
                                    "每筆消費單獨乘以回饋率並進位／捨去（如中信 LINE Pay、郵政金融卡）"
                                rewardCalcMode == CardRewardCalcMode.PERCENTAGE ->
                                    "當月所有合格消費加總後，再一次乘以回饋率計算"
                                rewardBasis == CardRewardBasis.PER_TRANSACTION ->
                                    "每筆各自計算滿幾元給點，未滿單位不跨筆累計"
                                else ->
                                    "當月合格消費先全部加總，再除以每單位金額計算總點數"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (rewardCalcMode == CardRewardCalcMode.PERCENTAGE) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ext.contentCard)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CardRewardRounding.entries.forEach { roundOption ->
                                    val selected = rewardRounding == roundOption
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) ext.sageDark else Color.Transparent)
                                            .clickable { rewardRounding = roundOption }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${if (rewardBasis == CardRewardBasis.PER_TRANSACTION) "單筆" else "整月"}${roundOption.displayName}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (rewardCalcMode == CardRewardCalcMode.PERCENTAGE) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QuickRewardRates.forEach { rateStr ->
                                    val active = rewardRateText == rateStr
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) ext.headerBackground else ext.sageLight)
                                            .clickable { rewardRateText = rateStr }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "$rateStr%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (active) Color.White else ext.sageDark
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = rewardRateText,
                                onValueChange = { input ->
                                    rewardRateText = filterRewardRateInput(input)
                                },
                                label = { Text("回饋比率 (%)") },
                                placeholder = { Text("例如 1 或 3") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                            )
                        } else {
                            val unitLabel = if (rewardType == CardRewardType.CASHBACK) "元" else "點"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QuickSpendUnits.forEach { spendPreset ->
                                    val active = rewardSpendUnitText == spendPreset.toString() && rewardUnitsPerSpendText == "1"
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) ext.headerBackground else ext.sageLight)
                                            .clickable {
                                                rewardSpendUnitText = spendPreset.toString()
                                                rewardUnitsPerSpendText = "1"
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "每${spendPreset}元給1$unitLabel",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (active) Color.White else ext.sageDark
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = rewardSpendUnitText,
                                    onValueChange = { input ->
                                        rewardSpendUnitText = input.filter { it.isDigit() }.take(7)
                                    },
                                    label = { Text("每消費 (NT$)") },
                                    placeholder = { Text("例如 20") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1.2f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                                )
                                OutlinedTextField(
                                    value = rewardUnitsPerSpendText,
                                    onValueChange = { input ->
                                        rewardUnitsPerSpendText = filterRewardRateInput(input)
                                    },
                                    label = { Text("給 ($unitLabel)") },
                                    placeholder = { Text("例如 1") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(0.8f),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                                )
                            }

                            val previewSpendUnit = rewardSpendUnitText.toLongOrNull() ?: 0L
                            val previewUnits = rewardUnitsPerSpendText.toDoubleOrNull() ?: 0.0
                            if (previewSpendUnit > 0L && previewUnits > 0.0) {
                                val eqPct = formatRewardRate((previewUnits / previewSpendUnit.toDouble()) * 100.0)
                                Text(
                                    text = "單筆每滿 NT$$previewSpendUnit 給 ${formatRewardRate(previewUnits)} $unitLabel（未滿單位不給，約 $eqPct%）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (rewardType == CardRewardType.POINTS) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PopularPointNames.forEach { preset ->
                                    val active = rewardName == preset
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) ext.headerBackground else ext.contentCard)
                                            .clickable { rewardName = preset }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = preset,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = rewardName,
                            onValueChange = { rewardName = it.take(20) },
                            label = {
                                Text(
                                    if (rewardType == CardRewardType.POINTS) {
                                        "點數名稱（例：LINE POINTS、小樹點、紅利點）"
                                    } else {
                                        "回饋名稱（選填，預設：現金回饋）"
                                    }
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                        )

                        // 回饋門檻開關（單筆滿額 / 當月累計滿額）
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (useRewardThreshold) ext.sageLight.copy(alpha = 0.45f) else ext.contentCard)
                                .border(
                                    width = 1.dp,
                                    color = if (useRewardThreshold) ext.headerBackground.copy(alpha = 0.35f) else ext.subtleDivider,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "設定回饋門檻（滿額才回饋）",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (useRewardThreshold) {
                                            "可設單筆或當月累計滿多少才開始計算回饋"
                                        } else {
                                            "未開啟（所有合格消費皆計算回饋）"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = useRewardThreshold,
                                    onCheckedChange = { useRewardThreshold = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = ext.headerBackground
                                    )
                                )
                            }

                            if (useRewardThreshold) {
                                Text(
                                    text = "單筆最低消費門檻（選填，0 表示不限）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    QuickMinTxAmounts.forEach { amt ->
                                        val active = rewardMinTxText == amt.toString()
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (active) ext.headerBackground else ext.contentCard)
                                                .clickable {
                                                    rewardMinTxText = if (active) "" else amt.toString()
                                                }
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "滿$$amt",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = rewardMinTxText,
                                    onValueChange = { input ->
                                        rewardMinTxText = input.filter { it.isDigit() }.take(8)
                                    },
                                    label = { Text("單筆滿多少才回饋 (NT$)") },
                                    placeholder = { Text("例如 100（未滿此金額不回饋）") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                                )

                                Text(
                                    text = "當月累計消費門檻（選填，0 表示不限）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    QuickMinMonthlyAmounts.forEach { amt ->
                                        val active = rewardMinMonthlyText == amt.toString()
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (active) ext.headerBackground else ext.contentCard)
                                                .clickable {
                                                    rewardMinMonthlyText = if (active) "" else amt.toString()
                                                }
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "月滿$$amt",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = rewardMinMonthlyText,
                                    onValueChange = { input ->
                                        rewardMinMonthlyText = input.filter { it.isDigit() }.take(9)
                                    },
                                    label = { Text("當月累計滿多少才回饋 (NT$)") },
                                    placeholder = { Text("例如 3000（當月刷滿才解鎖回饋）") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                                )

                                Text(
                                    text = "超過門檻的計算方式",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ext.contentCard)
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    CardRewardThresholdMode.entries.forEach { tMode ->
                                        val selected = rewardThresholdMode == tMode
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (selected) ext.headerBackground else Color.Transparent)
                                                .clickable { rewardThresholdMode = tMode }
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = tMode.displayName,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (rewardThresholdMode == CardRewardThresholdMode.EXCESS_ONLY) {
                                        "僅針對「超過門檻」的那部分金額計算回饋（例如門檻 1,000、刷 1,500，僅以 500 計算）"
                                    } else {
                                        "達門檻後，合格消費全額皆計算回饋（例如門檻 3,000、刷 3,500，以 3,500 全額計算）"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // 即時試算預覽
                        val previewRate = rewardRateText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                        val previewSpendUnit = rewardSpendUnitText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val previewUnitsPerSpend = rewardUnitsPerSpendText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                        val previewMinTx = if (useRewardThreshold) (rewardMinTxText.toLongOrNull() ?: 0L) else 0L
                        val previewMinMonthly = if (useRewardThreshold) (rewardMinMonthlyText.toLongOrNull() ?: 0L) else 0L
                        val previewCard = PaymentCardEntity(
                            name = name.ifBlank { "試算卡" },
                            linkedAccountId = 0L,
                            rewardType = rewardType,
                            rewardRatePercent = previewRate,
                            rewardName = rewardName,
                            rewardCalcMode = rewardCalcMode,
                            rewardSpendUnit = previewSpendUnit,
                            rewardUnitsPerSpend = previewUnitsPerSpend,
                            rewardMinTxAmount = previewMinTx,
                            rewardMinMonthlySpend = previewMinMonthly,
                            rewardThresholdMode = rewardThresholdMode,
                            rewardBasis = rewardBasis,
                            rewardRounding = rewardRounding
                        )
                        if (CardRewardCalculator.hasActiveRewardRule(previewCard)) {
                            val sampleAmount = maxOf(
                                1_000L,
                                if (previewMinTx > 0L) previewMinTx + 500L else 0L,
                                if (previewMinMonthly > 0L) previewMinMonthly + 1_000L else 0L,
                                if (rewardCalcMode == CardRewardCalcMode.SPEND_PER_UNIT) previewSpendUnit * 5L else 0L
                            )
                            val sampleExact = CardRewardCalculator.estimateSampleReward(previewCard, sampleAmount)
                            val sampleFormatted = formatCardReward(sampleExact, rewardType, rewardName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ext.sageLight)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CardGiftcard,
                                    contentDescription = null,
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "試算：刷 ${DateAndCurrencyUtils.formatAmount(sampleAmount)} 約回饋 $sampleFormatted",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                            }
                        }

                        appliedPreset?.let { preset ->
                            if (preset.bonusHighlights.isNotEmpty() || preset.exclusions.isNotEmpty() || preset.note.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ext.contentCard)
                                        .border(1.dp, ext.subtleDivider, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "已套用「${preset.name}」回饋資訊",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    preset.bonusHighlights.forEach { bonus ->
                                        Text(
                                            text = "＋ 加碼：$bonus",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.income
                                        )
                                    }
                                    preset.exclusions.forEach { excl ->
                                        Text(
                                            text = "－ 排除：$excl",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.expense
                                        )
                                    }
                                    if (preset.note.isNotBlank()) {
                                        Text(
                                            text = "※ ${preset.note}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showExclusionGuide = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = ext.sageDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "查看各銀行回饋與不回饋指南（超商／全聯／電信費等）›",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                    }
                }

                Text("卡片代表色", style = MaterialTheme.typography.labelMedium)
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
            }
        },
        confirmButton = {
            val parsedLimit = creditLimitText.toLongOrNull() ?: 0L
            val parsedRewardRate = if (rewardType == CardRewardType.NONE || rewardCalcMode != CardRewardCalcMode.PERCENTAGE) {
                0.0
            } else {
                rewardRateText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            }
            val parsedSpendUnit = if (rewardType == CardRewardType.NONE || rewardCalcMode != CardRewardCalcMode.SPEND_PER_UNIT) {
                0L
            } else {
                rewardSpendUnitText.toLongOrNull()?.takeIf { it > 0L } ?: 0L
            }
            val parsedUnitsPerSpend = if (rewardType == CardRewardType.NONE || rewardCalcMode != CardRewardCalcMode.SPEND_PER_UNIT) {
                1.0
            } else {
                rewardUnitsPerSpendText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            }
            val parsedMinTx = if (rewardType != CardRewardType.NONE && useRewardThreshold) {
                rewardMinTxText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            } else {
                0L
            }
            val parsedMinMonthly = if (rewardType != CardRewardType.NONE && useRewardThreshold) {
                rewardMinMonthlyText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            } else {
                0L
            }
            val isRewardValid = when {
                rewardType == CardRewardType.NONE -> true
                rewardCalcMode == CardRewardCalcMode.PERCENTAGE -> parsedRewardRate > 0.0
                else -> parsedSpendUnit > 0L && parsedUnitsPerSpend > 0.0
            }
            val isValid = name.isNotBlank() && when (cardType) {
                CardType.DEBIT -> linkedAccountId != null
                CardType.CREDIT -> parsedLimit > 0L
            } && isRewardValid
            Button(
                onClick = {
                    onConfirm(
                        name,
                        cardType,
                        bankCode,
                        lastFourDigits,
                        linkedAccountId,
                        if (cardType == CardType.CREDIT) parsedLimit else 0L,
                        colorHex,
                        CardRewardConfig(
                            rewardType = rewardType,
                            rewardRatePercent = parsedRewardRate,
                            rewardName = if (rewardType == CardRewardType.NONE) "" else rewardName,
                            rewardCalcMode = if (rewardType == CardRewardType.NONE) CardRewardCalcMode.PERCENTAGE else rewardCalcMode,
                            rewardSpendUnit = parsedSpendUnit,
                            rewardUnitsPerSpend = parsedUnitsPerSpend,
                            rewardMinTxAmount = parsedMinTx,
                            rewardMinMonthlySpend = parsedMinMonthly,
                            rewardThresholdMode = if (rewardType == CardRewardType.NONE) {
                                CardRewardThresholdMode.FULL_WHEN_MET
                            } else {
                                rewardThresholdMode
                            },
                            rewardBasis = if (rewardType == CardRewardType.NONE) {
                                CardRewardBasis.MONTHLY_TOTAL
                            } else {
                                rewardBasis
                            },
                            rewardRounding = if (rewardType == CardRewardType.NONE) {
                                CardRewardRounding.ROUND
                            } else {
                                rewardRounding
                            }
                        )
                    )
                },
                enabled = isValid,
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
                bankCode = bank.code
                colorHex = bank.colorHex
                if (name.isBlank()) {
                    val suffix = if (cardType == CardType.DEBIT) "簽帳卡" else "信用卡"
                    name = "${bank.name}$suffix"
                }
                if (cardType == CardType.DEBIT) {
                    regularAccounts.firstOrNull { it.account.bankCode == bank.code }?.let {
                        linkedAccountId = it.account.id
                    }
                }
            }
        )
    }

    if (showExclusionGuide) {
        RewardExclusionReferenceDialog(
            onDismiss = { showExclusionGuide = false },
            initialBankFilter = bankCode
        )
    }

    if (showPresetPicker) {
        CardPresetPickerDialog(
            initialBankFilter = bankCode,
            lockedCardType = if (isEditing) cardType else null,
            presetsUrl = presetsUrl,
            isSyncing = isSyncingPresets,
            lastSyncedAt = presetsLastSyncedAt,
            onSyncNow = onSyncPresets,
            onUpdateUrl = onUpdatePresetsUrl,
            onResetUrl = onResetPresetsUrl,
            onDismiss = { showPresetPicker = false },
            onPresetSelected = { preset ->
                if (!isEditing) {
                    cardType = preset.cardType
                }
                if (preset.bankCode.isNotBlank()) {
                    bankCode = preset.bankCode
                    TaiwanBankCatalog.banks.firstOrNull { it.code == preset.bankCode }?.let {
                        colorHex = it.colorHex
                    }
                    if ((!isEditing && preset.cardType == CardType.DEBIT) || (isEditing && cardType == CardType.DEBIT)) {
                        regularAccounts.firstOrNull { it.account.bankCode == preset.bankCode }?.let {
                            linkedAccountId = it.account.id
                        }
                    }
                }
                if (!isEditing || name.isBlank()) {
                    name = preset.name
                }
                rewardType = preset.rewardType
                rewardCalcMode = preset.rewardCalcMode
                rewardRateText = if (preset.rewardType == CardRewardType.NONE || preset.rewardRatePercent <= 0.0) {
                    ""
                } else {
                    formatRewardRate(preset.rewardRatePercent)
                }
                if (preset.rewardSpendUnit > 0L) {
                    rewardSpendUnitText = preset.rewardSpendUnit.toString()
                    rewardUnitsPerSpendText = formatRewardRate(preset.rewardUnitsPerSpend)
                }
                val hasPresetThreshold = preset.rewardMinTxAmount > 0L || preset.rewardMinMonthlySpend > 0L
                useRewardThreshold = hasPresetThreshold
                rewardMinTxText = preset.rewardMinTxAmount.takeIf { it > 0L }?.toString().orEmpty()
                rewardMinMonthlyText = preset.rewardMinMonthlySpend.takeIf { it > 0L }?.toString().orEmpty()
                rewardThresholdMode = preset.rewardThresholdMode
                rewardBasis = preset.rewardBasis
                rewardRounding = preset.rewardRounding
                rewardName = preset.rewardName
                appliedPreset = preset
                showPresetPicker = false
            }
        )
    }
}

private fun filterRewardRateInput(input: String): String {
    var dotSeen = false
    return buildString {
        input.forEach { ch ->
            if (length >= 6) return@forEach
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

private enum class RewardGuideTab(val label: String) {
    BY_BANK("各銀行規則"),
    EXCLUDED("共通不回饋"),
    REWARDED("常見有回饋")
}

@Composable
fun RewardExclusionReferenceDialog(
    onDismiss: () -> Unit,
    initialBankFilter: String? = null,
    rulesUrl: String? = null,
    isSyncing: Boolean = false,
    lastSyncedAt: Long = 0L,
    onSyncNow: (() -> Unit)? = null,
    onUpdateUrl: ((String) -> Unit)? = null,
    onResetUrl: (() -> Unit)? = null
) {
    val ext = AccountingTheme.extendedColors
    val ruleSet by CardRewardExclusionRules.activeRuleSet.collectAsStateWithLifecycle()
    var showUrlEditor by remember { mutableStateOf(false) }
    var urlInput by remember(rulesUrl) { mutableStateOf(rulesUrl.orEmpty()) }
    var bankQuery by remember(initialBankFilter) { mutableStateOf(initialBankFilter.orEmpty()) }
    var selectedTab by remember(initialBankFilter, ruleSet.bankSpecificNotes.isNotEmpty()) {
        mutableStateOf(
            if (ruleSet.bankSpecificNotes.isNotEmpty()) RewardGuideTab.BY_BANK else RewardGuideTab.EXCLUDED
        )
    }

    val filteredBankRules = remember(ruleSet.bankSpecificNotes, bankQuery) {
        val q = bankQuery.trim()
        if (q.isEmpty()) {
            ruleSet.bankSpecificNotes
        } else {
            val matchedBankByCode = TaiwanBankCatalog.banks.firstOrNull {
                it.code.equals(q, ignoreCase = true) ||
                    it.name.contains(q, ignoreCase = true) ||
                    it.aliases.any { alias -> alias.contains(q, ignoreCase = true) }
            }
            ruleSet.bankSpecificNotes.filter { rule ->
                rule.bank.contains(q, ignoreCase = true) ||
                    rule.bankCodes.any { it.contains(q, ignoreCase = true) } ||
                    rule.note.contains(q, ignoreCase = true) ||
                    rule.rewarded.any { it.contains(q, ignoreCase = true) } ||
                    rule.excluded.any { it.contains(q, ignoreCase = true) } ||
                    (matchedBankByCode != null && (
                        matchedBankByCode.code in rule.bankCodes ||
                            rule.bank.contains(matchedBankByCode.name, ignoreCase = true)
                        ))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("各銀行回饋與不回饋指南")
                Text(
                    text = ruleSet.updatedLabel,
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 雲端 JSON 自動同步狀態與手動更新區
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.contentCard)
                        .border(1.dp, ext.subtleDivider, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (ruleSet.isFromRemote) ext.income.copy(alpha = 0.16f) else ext.sageLight
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (ruleSet.isFromRemote) "GitHub 雲端規則" else "內建離線規則",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (ruleSet.isFromRemote) ext.income else ext.sageDark
                                    )
                                }
                                Text(
                                    text = "v${ruleSet.schemaVersion} · ${ruleSet.groups.size} 排除類",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = buildString {
                                    append("規則版本：${ruleSet.updatedAt}")
                                    if (lastSyncedAt > 0L) {
                                        append(" · 同步 ${DateAndCurrencyUtils.formatFullDate(lastSyncedAt)}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (onSyncNow != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ext.headerBackground)
                                    .clickable(enabled = !isSyncing, onClick = onSyncNow)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "立即更新規則",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isSyncing) "同步中" else "立即更新",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (onUpdateUrl != null && rulesUrl != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showUrlEditor = !showUrlEditor }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = ext.sageDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showUrlEditor) "收合 GitHub 規則來源網址" else "檢視／更換 GitHub 規則來源網址 ›",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }

                        if (showUrlEditor) {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it.take(300) },
                                label = { Text("GitHub Raw 或 Blob JSON 網址") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ext.headerBackground
                                )
                            )
                            Text(
                                text = "支援 schemaVersion 1 與 2；貼入 GitHub 檔案連結會自動轉為 main 分支 Raw 網址。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (onResetUrl != null) {
                                    TextButton(
                                        enabled = !isSyncing,
                                        onClick = { onResetUrl() }
                                    ) {
                                        Text("恢復預設")
                                    }
                                }
                                TextButton(
                                    enabled = !isSyncing && urlInput.isNotBlank(),
                                    onClick = { onUpdateUrl(urlInput) }
                                ) {
                                    Text("儲存並同步", color = ext.sageDark, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 分頁切換：各銀行規則 / 共通不回饋 / 常見有回饋
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.contentCard)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    RewardGuideTab.entries.forEach { tab ->
                        val active = selectedTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) ext.headerBackground else Color.Transparent)
                                .clickable { selectedTab = tab }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                when (selectedTab) {
                    RewardGuideTab.BY_BANK -> {
                        OutlinedTextField(
                            value = bankQuery,
                            onValueChange = { bankQuery = it.take(24) },
                            placeholder = { Text("搜尋銀行或代碼（例：822、中信、國泰）") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "搜尋銀行",
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (bankQuery.isNotBlank()) {
                                {
                                    TextButton(onClick = { bankQuery = "" }) {
                                        Text("全部", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            } else {
                                null
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ext.headerBackground,
                                unfocusedBorderColor = ext.subtleDivider
                            )
                        )

                        if (filteredBankRules.isEmpty()) {
                            Text(
                                text = if (ruleSet.bankSpecificNotes.isEmpty()) {
                                    "目前規則檔尚未收錄個別銀行規則，請先參考「共通不回饋」分頁。"
                                } else {
                                    "找不到符合「$bankQuery」的銀行規則，請改查其他關鍵字或點選「全部」。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filteredBankRules.forEach { bankRule ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(ext.contentCard)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = bankRule.bank,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (bankRule.bankCodes.isNotEmpty()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(ext.sageLight)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = bankRule.bankCodes.take(3).joinToString("/"),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = ext.sageDark
                                                )
                                            }
                                        }
                                    }

                                    if (bankRule.rewarded.isNotEmpty()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ext.income.copy(alpha = 0.08f))
                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "有回饋重點",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.income
                                            )
                                            bankRule.rewarded.forEach { line ->
                                                Text(
                                                    text = "• $line",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }

                                    if (bankRule.excluded.isNotEmpty()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ext.expense.copy(alpha = 0.08f))
                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "不回饋排除",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.expense
                                            )
                                            bankRule.excluded.forEach { line ->
                                                Text(
                                                    text = "• $line",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }

                                    if (bankRule.note.isNotBlank()) {
                                        Text(
                                            text = bankRule.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    RewardGuideTab.EXCLUDED -> {
                        if (ruleSet.bankNotes.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ext.sageLight)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "全行共通提醒",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                                ruleSet.bankNotes.forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        ruleSet.groups.forEach { group ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ext.contentCard)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = group.title,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ext.expense.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = group.badge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = ext.expense
                                        )
                                    }
                                }
                                if (group.summary.isNotBlank()) {
                                    Text(
                                        text = group.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "自動偵測關鍵字：${group.examples}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.sageDark
                                )
                            }
                        }
                    }

                    RewardGuideTab.REWARDED -> {
                        if (ruleSet.rewardedGroups.isEmpty()) {
                            Text(
                                text = "目前規則檔未提供「常見有回饋」清單，一般餐廳、百貨、網購與非歐洲海外消費多數均計入回饋。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            ruleSet.rewardedGroups.forEach { group ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(ext.contentCard)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = group.title,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(ext.income.copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = group.badge,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.income
                                            )
                                        }
                                    }
                                    if (group.summary.isNotBlank()) {
                                        Text(
                                            text = group.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "常見通路：${group.examples}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.income
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "※ 記帳刷卡命中「共通不回饋」關鍵字時會自動關閉該筆回饋（可隨時手動切換）；App 每 12 小時自動檢查 GitHub 最新規則，實際資格仍以各銀行官網公告為準。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("我知道了", color = Color.White)
            }
        }
    )
}

@Composable
fun CardPresetPickerDialog(
    initialBankFilter: String? = null,
    lockedCardType: CardType? = null,
    presetsUrl: String? = null,
    isSyncing: Boolean = false,
    lastSyncedAt: Long = 0L,
    onSyncNow: (() -> Unit)? = null,
    onUpdateUrl: ((String) -> Unit)? = null,
    onResetUrl: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onPresetSelected: (CardRewardPreset) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val catalog by CardRewardPresetsCatalog.activeCatalog.collectAsStateWithLifecycle()
    var query by remember(initialBankFilter) { mutableStateOf(initialBankFilter.orEmpty()) }
    var filterCardType by remember(lockedCardType) { mutableStateOf(lockedCardType) }
    var showUrlEditor by remember { mutableStateOf(false) }
    var urlInput by remember(presetsUrl) { mutableStateOf(presetsUrl.orEmpty()) }

    val filteredPresets = remember(catalog.presets, query, filterCardType) {
        CardRewardPresetsCatalog.search(
            query = query,
            bankCodeFilter = null,
            cardTypeFilter = filterCardType
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("選擇台灣銀行卡片回饋範本")
                Text(
                    text = catalog.updatedLabel,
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // GitHub card_presets.json 同步狀態列
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.contentCard)
                        .border(1.dp, ext.subtleDivider, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (catalog.isFromRemote) ext.income.copy(alpha = 0.16f) else ext.sageLight
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (catalog.isFromRemote) "GitHub 雲端卡片庫" else "內建全銀行卡片庫",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (catalog.isFromRemote) ext.income else ext.sageDark
                                    )
                                }
                                Text(
                                    text = "${catalog.presets.size} 張",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = buildString {
                                    append("版本：${catalog.updatedAt}")
                                    if (lastSyncedAt > 0L) {
                                        append(" · 同步 ${DateAndCurrencyUtils.formatFullDate(lastSyncedAt)}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (onSyncNow != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ext.headerBackground)
                                    .clickable(enabled = !isSyncing, onClick = onSyncNow)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "同步卡片庫",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isSyncing) "同步中" else "立即更新",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (onUpdateUrl != null && presetsUrl != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showUrlEditor = !showUrlEditor }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = ext.sageDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showUrlEditor) "收合 card_presets.json 網址" else "檢視／更換 card_presets.json 網址 ›",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                        if (showUrlEditor) {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it.take(300) },
                                label = { Text("GitHub card_presets.json 網址") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (onResetUrl != null) {
                                    TextButton(enabled = !isSyncing, onClick = onResetUrl) {
                                        Text("恢復預設")
                                    }
                                }
                                TextButton(
                                    enabled = !isSyncing && urlInput.isNotBlank(),
                                    onClick = { onUpdateUrl(urlInput) }
                                ) {
                                    Text("儲存並同步", color = ext.sageDark, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 搜尋欄
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(24) },
                    placeholder = { Text("搜尋卡名、銀行或代碼（例：822、LINE Pay、CUBE）") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "搜尋卡片",
                            tint = ext.sageDark,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (query.isNotBlank()) {
                        {
                            TextButton(onClick = { query = "" }) {
                                Text("全部", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground,
                        unfocusedBorderColor = ext.subtleDivider
                    )
                )

                // 卡別篩選（編輯既有卡時自動鎖定同卡別，新增卡時可自由切換）
                if (lockedCardType == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.contentCard)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val options = listOf(null to "全部", CardType.DEBIT to "簽帳金融卡", CardType.CREDIT to "信用卡")
                        options.forEach { (typeOpt, label) ->
                            val active = filterCardType == typeOpt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) ext.headerBackground else Color.Transparent)
                                    .clickable { filterCardType = typeOpt }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (filteredPresets.isEmpty()) {
                    Text(
                        text = "找不到符合「$query」的卡片範本，可點選「全部」瀏覽所有銀行卡片。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filteredPresets.forEach { preset ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ext.contentCard)
                                .clickable { onPresetSelected(preset) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (preset.bankCode.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(ext.sageLight)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = preset.bankCode,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.sageDark
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(ext.income.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = preset.formatBadge(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ext.income
                                    )
                                }
                            }

                            Text(
                                text = "${preset.bankName} · ${preset.cardType.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            preset.bonusHighlights.take(2).forEach { bonus ->
                                Text(
                                    text = "＋ $bonus",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.income
                                )
                            }
                            preset.exclusions.take(1).forEach { excl ->
                                Text(
                                    text = "－ 不回饋：$excl",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.expense
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉")
            }
        }
    )
}
