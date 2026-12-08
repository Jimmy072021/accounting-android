package com.example.accounting.ui.account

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.model.formatCardReward
import com.example.accounting.data.local.model.formatRewardRate
import com.example.accounting.domain.calculator.CardRewardCalculator
import com.example.accounting.domain.calculator.CardRewardPreset
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

private val QuickRewardRates = listOf("0.5", "1", "1.5", "2", "3", "5")
private val QuickSpendUnits = listOf(20L, 25L, 30L, 50L, 100L)
private val QuickMinTxAmounts = listOf(50L, 100L, 300L, 500L, 1_000L)
private val QuickMinMonthlyAmounts = listOf(1_000L, 3_000L, 5_000L, 10_000L)
internal val PopularPointNames = listOf("LINE POINTS", "小樹點", "玉山 e point", "街口幣", "OPENPOINT", "P幣")

@Composable
internal fun PaymentCardRewardConfigSection(
    cardName: String,
    isEditing: Boolean,
    rewardType: CardRewardType,
    rewardCalcMode: CardRewardCalcMode,
    rewardRateText: String,
    rewardSpendUnitText: String,
    rewardUnitsPerSpendText: String,
    useRewardThreshold: Boolean,
    rewardMinTxText: String,
    rewardMinMonthlyText: String,
    rewardThresholdMode: CardRewardThresholdMode,
    rewardBasis: CardRewardBasis,
    rewardRounding: CardRewardRounding,
    rewardName: String,
    appliedPreset: CardRewardPreset?,
    onRewardTypeChange: (CardRewardType) -> Unit,
    onRewardCalcModeChange: (CardRewardCalcMode) -> Unit,
    onRewardRateChange: (String) -> Unit,
    onRewardSpendUnitChange: (String) -> Unit,
    onRewardUnitsPerSpendChange: (String) -> Unit,
    onUseRewardThresholdChange: (Boolean) -> Unit,
    onRewardMinTxChange: (String) -> Unit,
    onRewardMinMonthlyChange: (String) -> Unit,
    onRewardThresholdModeChange: (CardRewardThresholdMode) -> Unit,
    onRewardBasisChange: (CardRewardBasis) -> Unit,
    onRewardRoundingChange: (CardRewardRounding) -> Unit,
    onRewardNameChange: (String) -> Unit,
    onShowExclusionGuide: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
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
                            onRewardTypeChange(option)
                            if (option != CardRewardType.NONE && rewardRateText.isBlank()) {
                                onRewardRateChange("1")
                            }
                            if (option == CardRewardType.CASHBACK && rewardName in PopularPointNames) {
                                onRewardNameChange("")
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
                                onRewardCalcModeChange(modeOption)
                                if (modeOption == CardRewardCalcMode.PERCENTAGE && rewardRateText.isBlank()) {
                                    onRewardRateChange("1")
                                }
                                if (modeOption == CardRewardCalcMode.SPEND_PER_UNIT && rewardSpendUnitText.isBlank()) {
                                    onRewardSpendUnitChange("20")
                                }
                                if (modeOption == CardRewardCalcMode.SPEND_PER_UNIT && rewardUnitsPerSpendText.isBlank()) {
                                    onRewardUnitsPerSpendChange("1")
                                }
                                if (modeOption == CardRewardCalcMode.SPEND_PER_UNIT && !isEditing) {
                                    onRewardBasisChange(CardRewardBasis.PER_TRANSACTION)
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
                            .clickable { onRewardBasisChange(basisOption) }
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
                                .background(if (selected) ext.headerBackground else Color.Transparent)
                                .clickable { onRewardRoundingChange(roundOption) }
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
                                .clickable { onRewardRateChange(rateStr) }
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
                    onValueChange = { input -> onRewardRateChange(filterRewardRateInput(input)) },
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
                                    onRewardSpendUnitChange(spendPreset.toString())
                                    onRewardUnitsPerSpendChange("1")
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
                            onRewardSpendUnitChange(input.filter { it.isDigit() }.take(7))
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
                            onRewardUnitsPerSpendChange(filterRewardRateInput(input))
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
                                .clickable { onRewardNameChange(preset) }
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
                onValueChange = { onRewardNameChange(it.take(20)) },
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
                        onCheckedChange = onUseRewardThresholdChange,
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
                                        onRewardMinTxChange(if (active) "" else amt.toString())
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
                            onRewardMinTxChange(input.filter { it.isDigit() }.take(8))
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
                                        onRewardMinMonthlyChange(if (active) "" else amt.toString())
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
                            onRewardMinMonthlyChange(input.filter { it.isDigit() }.take(9))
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
                                    .clickable { onRewardThresholdModeChange(tMode) }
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
                name = cardName.ifBlank { "試算卡" },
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
                    .clickable(onClick = onShowExclusionGuide)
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
}

internal fun filterRewardRateInput(input: String): String {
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
