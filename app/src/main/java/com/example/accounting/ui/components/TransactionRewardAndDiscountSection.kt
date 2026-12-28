package com.example.accounting.ui.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.RewardExclusionMatch
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

private val QuickDiscountLabels = listOf(
    "LINE POINTS",
    "折價券",
    "街口幣",
    "小樹點",
    "OPENPOINT",
    "P幣",
    "商店折扣"
)

@Composable
internal fun TransactionDiscountCardSection(
    amountText: String,
    useDiscount: Boolean,
    discountAmountText: String,
    discountLabel: String,
    selectedCard: PaymentCardWithStats?,
    isRewardEligible: Boolean,
    onUseDiscountChange: (Boolean) -> Unit,
    onDiscountAmountChange: (String) -> Unit,
    onDiscountLabelChange: (String) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val enteredOriginal = amountText.toLongOrNull() ?: 0L
    val enteredDiscount = discountAmountText.toLongOrNull() ?: 0L
    val isDiscountOverAmount = useDiscount && enteredOriginal > 0L && enteredDiscount > enteredOriginal
    val calculatedActualPaid = (enteredOriginal - enteredDiscount).coerceAtLeast(0L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (useDiscount) ext.sageLight.copy(alpha = 0.52f) else ext.contentCard)
            .border(
                width = 1.dp,
                color = when {
                    isDiscountOverAmount -> ext.expense.copy(alpha = 0.7f)
                    useDiscount -> ext.headerBackground.copy(alpha = 0.45f)
                    else -> ext.subtleDivider
                },
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalOffer,
                    contentDescription = "點數或折扣折抵",
                    tint = ext.sageDark,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "使用點數／折扣折抵",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            !useDiscount -> "不使用折扣（依原價全額扣款）"
                            isDiscountOverAmount -> "折抵金額不可大於消費原價"
                            enteredOriginal > 0L && enteredDiscount > 0L ->
                                "原價 ${DateAndCurrencyUtils.formatAmount(enteredOriginal)} − 折抵 ${DateAndCurrencyUtils.formatAmount(enteredDiscount)} = 實付 ${DateAndCurrencyUtils.formatAmount(calculatedActualPaid)}"
                            else -> "可輸入 LINE POINTS、折價券等折抵金額"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDiscountOverAmount) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = useDiscount,
                onCheckedChange = onUseDiscountChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ext.headerBackground
                )
            )
        }

        if (useDiscount) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickDiscountLabels.forEach { preset ->
                    val isPresetSelected = discountLabel == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isPresetSelected) ext.headerBackground else ext.contentCard)
                            .border(
                                width = 1.dp,
                                color = if (isPresetSelected) ext.headerBackground else ext.subtleDivider,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onDiscountLabelChange(preset) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isPresetSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (isPresetSelected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = discountAmountText,
                    onValueChange = { input ->
                        onDiscountAmountChange(input.filter { it.isDigit() }.take(9))
                    },
                    label = { Text("折抵金額 (NT$)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground,
                        unfocusedBorderColor = ext.subtleDivider
                    )
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (enteredOriginal > 0L) ext.headerBackground.copy(alpha = 0.16f)
                            else ext.subtleDivider.copy(alpha = 0.4f)
                        )
                        .clickable(enabled = enteredOriginal > 0L) {
                            onDiscountAmountChange(enteredOriginal.toString())
                        }
                        .padding(horizontal = 12.dp, vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "全額折抵",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (enteredOriginal > 0L) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = discountLabel,
                onValueChange = { onDiscountLabelChange(it.take(24)) },
                label = { Text("折扣來源名稱（選填，可自訂）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ext.headerBackground,
                    unfocusedBorderColor = ext.subtleDivider
                )
            )

            if (enteredOriginal > 0L) {
                Spacer(modifier = Modifier.height(8.dp))
                val summaryBg = if (isDiscountOverAmount) {
                    ext.expense.copy(alpha = 0.12f)
                } else {
                    ext.contentCard
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(summaryBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (isDiscountOverAmount) {
                        Text(
                            text = "折抵金額不可大於消費原價 ${DateAndCurrencyUtils.formatAmount(enteredOriginal)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.expense
                        )
                    } else {
                        Text(
                            text = "實際扣款／實刷金額：${DateAndCurrencyUtils.formatAmount(calculatedActualPaid)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                        Text(
                            text = when {
                                calculatedActualPaid == 0L -> "全額點數／折扣折抵，帳戶與卡片不扣款"
                                selectedCard?.hasReward == true && isRewardEligible ->
                                    "帳戶餘額、卡片額度與回饋將依實刷金額計算"
                                else -> "帳戶餘額與本月總支出將依實際扣款金額計算"
                            },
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
internal fun TransactionCardRewardInfoSection(
    activeCard: PaymentCardWithStats,
    amountText: String,
    useDiscount: Boolean,
    discountAmountText: String,
    isRewardEligible: Boolean,
    detectedRewardExclusion: RewardExclusionMatch?,
    onRewardEligibleChange: (Boolean) -> Unit,
    onShowExclusionGuide: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val infoText = if (activeCard.card.cardType == CardType.DEBIT) {
        "刷卡累計至「${activeCard.card.name}」，並同步從「${activeCard.linkedAccountName}」扣款"
    } else {
        "單獨扣除「${activeCard.card.name}」信用額度（目前可用 ${
            DateAndCurrencyUtils.formatAmount(activeCard.remainingCreditLimit)
        }），不扣銀行存款"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ext.sageLight)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = infoText,
            style = MaterialTheme.typography.labelMedium,
            color = ext.sageDark
        )
    }

    if (activeCard.hasReward) {
        Spacer(modifier = Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (isRewardEligible) {
                        ext.contentCard
                    } else {
                        ext.expense.copy(alpha = 0.08f)
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (isRewardEligible) ext.subtleDivider else ext.expense.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                    Icon(
                        imageVector = if (isRewardEligible) Icons.Rounded.CardGiftcard else Icons.Rounded.Info,
                        contentDescription = null,
                        tint = if (isRewardEligible) ext.sageDark else ext.expense,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = if (isRewardEligible) {
                                "計入 ${activeCard.formatRewardBadge()}"
                            } else {
                                "此筆不計入刷卡回饋"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isRewardEligible) ext.sageDark else ext.expense
                        )
                        Text(
                            text = if (detectedRewardExclusion != null) {
                                "自動偵測：${detectedRewardExclusion.group.title}（${detectedRewardExclusion.matchedKeyword}）"
                            } else if (isRewardEligible) {
                                "屬一般消費（不回饋通路可手動關閉）"
                            } else {
                                "已手動排除，不計入本月與累計回饋"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isRewardEligible,
                    onCheckedChange = onRewardEligibleChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ext.headerBackground
                    )
                )
            }
            if (isRewardEligible) {
                val enteredOrig = amountText.toLongOrNull() ?: 0L
                val appliedDisc = if (useDiscount) (discountAmountText.toLongOrNull() ?: 0L) else 0L
                val previewPaid = (enteredOrig - appliedDisc).coerceAtLeast(0L)
                val minTx = activeCard.card.rewardMinTxAmount
                val spendUnit = activeCard.card.rewardSpendUnit
                when {
                    minTx > 0L && previewPaid in 1L until minTx -> {
                        Text(
                            text = "提醒：此卡單筆須滿 ${DateAndCurrencyUtils.formatAmount(minTx)} 才計回饋，目前實刷未達門檻",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.expense
                        )
                    }
                    activeCard.card.rewardCalcMode == CardRewardCalcMode.SPEND_PER_UNIT &&
                        spendUnit > 0L && previewPaid in 1L until spendUnit -> {
                        Text(
                            text = "提醒：此卡每滿 ${DateAndCurrencyUtils.formatAmount(spendUnit)} 才給回饋，本筆未滿單位將計 0",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.expense
                        )
                    }
                    activeCard.hasThresholdRule -> {
                        Text(
                            text = "回饋門檻：${activeCard.formatThresholdSummary()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            val exclusionRuleSet by CardRewardExclusionRules.activeRuleSet.collectAsStateWithLifecycle()
            val displayYear = CardRewardExclusionRules.resolveDisplayYear(exclusionRuleSet)
            Text(
                text = "查看 $displayYear 常見不回饋項目（超商／全聯／電信費等）›",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = ext.sageDark,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onShowExclusionGuide)
                    .padding(vertical = 2.dp)
            )
        }
    }
}
