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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.RewardHubSummary
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

private fun formatRewardTotalCashback(amount: Long): String = when {
    amount > 0L -> "+${DateAndCurrencyUtils.formatAmount(amount)}"
    amount < 0L -> DateAndCurrencyUtils.formatAmount(amount)
    else -> DateAndCurrencyUtils.formatAmount(0L)
}

private fun formatRewardTotalPoints(amount: Long): String = when {
    amount > 0L -> "+${DateAndCurrencyUtils.formatAmount(amount, false)}"
    amount < 0L -> DateAndCurrencyUtils.formatAmount(amount, false)
    else -> "0"
}

@Composable
fun RewardPortfolioOverviewCard(
    monthNumber: Int,
    hub: RewardHubSummary,
    onAddManualReward: () -> Unit,
    onAddCard: () -> Unit,
    onShowExclusionGuide: () -> Unit,
    onAutoExcludeNonReward: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val portfolio = hub.cardPortfolio
    val rewardCardsCount = portfolio.rewardCards.size
    val manualCount = hub.manualRewards.size

    val subtitleText = buildList {
        if (rewardCardsCount > 0) add("回饋卡片 $rewardCardsCount 張")
        if (manualCount > 0) add("手動紀錄 $manualCount 筆")
    }.joinToString(" · ").ifBlank { "尚未設定卡片或手動回饋" }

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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(ext.sageLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CardGiftcard,
                            contentDescription = "回饋專區",
                            tint = ext.sageDark,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "${monthNumber}月回饋專區",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ext.headerBackground)
                        .clickable(onClick = onAddManualReward)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "手動加回饋",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "手動加回饋",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }
            }

            if (hub.hasAnyRewards) {
                Spacer(modifier = Modifier.height(14.dp))

                // 現金回饋總計（卡片自動 + 手動調整）
                if (hub.hasAnyCashback) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ext.sageLight)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${monthNumber}月現金回饋",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.sageDark
                            )
                            Text(
                                text = formatRewardTotalCashback(hub.monthlyCashbackTotal),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (hub.monthlyCashbackTotal < 0L) ext.expense else ext.income,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HorizontalDivider(color = ext.sageDark.copy(alpha = 0.14f))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "歷史累計現金",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 12.dp)
                            )
                            Text(
                                text = formatRewardTotalCashback(hub.totalCashbackTotal),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hub.totalCashbackTotal < 0L) ext.expense else ext.sageDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (hub.manualTotalCashback != 0L) {
                            Text(
                                text = "含手動調整：累計 ${
                                    DateAndCurrencyUtils.formatSignedAmount(hub.manualTotalCashback, showCurrency = true)
                                }" + if (hub.manualMonthlyCashback != 0L) {
                                    "（本月 ${
                                        DateAndCurrencyUtils.formatSignedAmount(hub.manualMonthlyCashback, showCurrency = true)
                                    }）"
                                } else {
                                    ""
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.sageDark
                            )
                        }
                    }
                }

                // 各點數名稱分組明細（自動整合卡片點數與手動增減點數）
                if (hub.mergedPointsGroups.isNotEmpty()) {
                    if (hub.hasAnyCashback) {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, ext.subtleDivider, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "點數回饋分類統計",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = "${monthNumber}月 ${formatRewardTotalPoints(hub.monthlyPointsTotal)} 點 · 累計 ${
                                    formatRewardTotalPoints(hub.totalPointsTotal)
                                } 點",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        hub.mergedPointsGroups.forEachIndexed { idx, group ->
                            if (idx > 0) {
                                HorizontalDivider(color = ext.subtleDivider)
                            }
                            val sourceDesc = buildList {
                                if (group.cardCount > 0) add("${group.cardCount} 張卡")
                                if (group.manualEntryCount > 0) add("手動 ${group.manualEntryCount} 筆")
                            }.joinToString(" · ")

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.rewardName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = sourceDesc,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${monthNumber}月 ${formatRewardTotalPoints(group.monthlyPoints)}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (group.monthlyPoints < 0L) ext.expense else ext.income,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "累計 ${formatRewardTotalPoints(group.totalPoints)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (group.totalPoints < 0L) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 點數／折扣折抵已省下金額
            if (hub.discountSavings.totalDiscountSaved > 0L) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.sageLight.copy(alpha = 0.6f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalOffer,
                            contentDescription = "已折抵省下",
                            tint = ext.sageDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${monthNumber}月點數／折扣折抵已省",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(hub.discountSavings.monthlyDiscountSaved),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = ext.sageDark,
                            maxLines = 1
                        )
                        Text(
                            text = "累計省 ${DateAndCurrencyUtils.formatAmount(hub.discountSavings.totalDiscountSaved)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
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
                        text = "$displayYear 回饋／不回饋指南",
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

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, ext.subtleDivider, RoundedCornerShape(50))
                        .clickable(onClick = onAddCard)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = "新增回饋卡片",
                        tint = ext.sageDark,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "新增回饋卡片",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark
                    )
                }
            }
        }
    }
}

@Composable
fun CardRewardDetailCard(
    monthNumber: Int,
    item: PaymentCardWithStats,
    onClick: () -> Unit,
    onEditRules: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val card = item.card
    val cardColor = Color(card.colorHex)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.contentCard,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(cardColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = card.name,
                        tint = cardColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!card.bankCode.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cardColor.copy(alpha = 0.18f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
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
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ext.income.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.formatRewardBadge(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.income
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ext.sageLight)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.formatBasisBadge(),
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
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, ext.subtleDivider, RoundedCornerShape(50))
                        .clickable(onClick = onEditRules)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "調整回饋規則",
                        tint = ext.sageDark,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "規則",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${monthNumber}月預估回饋",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "+${item.formatMonthlyReward()}",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (item.monthlyRewardExact > 0.0) ext.income else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HorizontalDivider(color = ext.subtleDivider.copy(alpha = 0.7f))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "歷史累計回饋",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                    Text(
                        text = "+${item.formatTotalReward()}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${monthNumber}月合格刷卡：${DateAndCurrencyUtils.formatAmount(item.monthlyQualifiedSpend)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (card.rewardType == CardRewardType.CASHBACK) "現金回饋" else "點數回饋",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            if (item.hasThresholdRule) {
                Spacer(modifier = Modifier.height(6.dp))
                if (!item.isMonthlyThresholdMet && item.card.rewardMinMonthlySpend > 0L) {
                    val progress = (item.monthlyQualifiedSpend.toFloat() / item.card.rewardMinMonthlySpend.toFloat())
                        .coerceIn(0f, 1f)
                    Text(
                        text = "月門檻進度：${DateAndCurrencyUtils.formatAmount(item.monthlyQualifiedSpend)} / ${
                            DateAndCurrencyUtils.formatAmount(item.card.rewardMinMonthlySpend)
                        }（還差 ${DateAndCurrencyUtils.formatAmount(item.monthlyThresholdShortfall)}）",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = ext.expense
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(ext.sageLight)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(ext.headerBackground)
                        )
                    }
                } else {
                    Text(
                        text = "門檻條件：${item.formatThresholdSummary()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.sageDark
                    )
                }
            }

            if (item.monthlyBelowMinTxSpent > 0L) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "本月未達單筆門檻：${DateAndCurrencyUtils.formatAmount(item.monthlyBelowMinTxSpent)}（低於 ${
                        DateAndCurrencyUtils.formatAmount(item.card.rewardMinTxAmount)
                    }）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (item.monthlyExcludedFromRewardSpent > 0L) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "本月不回饋排除：${DateAndCurrencyUtils.formatAmount(item.monthlyExcludedFromRewardSpent)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun EmptyRewardsCard(
    hasCardsWithoutReward: Boolean,
    onAddManualReward: () -> Unit,
    onAddCard: () -> Unit,
    onGoToCards: () -> Unit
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
                    imageVector = Icons.Rounded.CardGiftcard,
                    contentDescription = null,
                    tint = ext.sageDark,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "尚未累積任何回饋紀錄",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "你可以直接「手動新增回饋」（如原有 LINE POINTS、活動加碼、首刷禮），或設定卡片回饋規則讓系統自動計算。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAddManualReward,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
                ) {
                    Text(text = "手動新增回饋", color = Color.White)
                }
                OutlinedButton(
                    onClick = if (hasCardsWithoutReward) onGoToCards else onAddCard,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = if (hasCardsWithoutReward) "設定卡片回饋" else "新增回饋卡片",
                        color = ext.sageDark
                    )
                }
            }
        }
    }
}

@Preview(name = "Small 320dp", widthDp = 320, showBackground = true)
@Preview(name = "Standard 411dp", widthDp = 411, showBackground = true)
@Preview(name = "Large Font 360dp", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun CardRewardDetailCardPreview() {
    val sampleItem = PaymentCardWithStats(
        card = PaymentCardEntity(
            id = 1L,
            name = "中信 LINE Pay 簽帳金融卡",
            cardType = CardType.DEBIT,
            bankCode = "822",
            linkedAccountId = 1L,
            colorHex = 0xFF6B846B,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "LINE POINTS",
            rewardBasis = CardRewardBasis.PER_TRANSACTION,
            rewardRounding = CardRewardRounding.ROUND
        ),
        linkedAccountName = "中國信託",
        linkedAccountBalance = 12_000L,
        monthlySpent = 735L,
        totalSpent = 640L,
        transactionCount = 3,
        monthlyRewardEligibleSpent = 640L,
        totalRewardEligibleSpent = 640L
    )
    AccountingTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            CardRewardDetailCard(
                monthNumber = 12,
                item = sampleItem,
                onClick = {},
                onEditRules = {}
            )
        }
    }
}
