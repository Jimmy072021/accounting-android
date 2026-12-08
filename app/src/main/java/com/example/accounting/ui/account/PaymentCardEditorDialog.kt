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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.accounting.data.local.model.formatRewardRate
import com.example.accounting.domain.calculator.CardRewardPreset
import com.example.accounting.domain.calculator.CardRewardPresetsCatalog
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import com.example.accounting.ui.theme.MorandiColorHexOptions

private val PopularCardBankCodes = listOf("808", "822", "013", "812", "012", "700", "824", "004")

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
                PaymentCardRewardConfigSection(
                    cardName = name,
                    isEditing = isEditing,
                    rewardType = rewardType,
                    rewardCalcMode = rewardCalcMode,
                    rewardRateText = rewardRateText,
                    rewardSpendUnitText = rewardSpendUnitText,
                    rewardUnitsPerSpendText = rewardUnitsPerSpendText,
                    useRewardThreshold = useRewardThreshold,
                    rewardMinTxText = rewardMinTxText,
                    rewardMinMonthlyText = rewardMinMonthlyText,
                    rewardThresholdMode = rewardThresholdMode,
                    rewardBasis = rewardBasis,
                    rewardRounding = rewardRounding,
                    rewardName = rewardName,
                    appliedPreset = appliedPreset,
                    onRewardTypeChange = { rewardType = it },
                    onRewardCalcModeChange = { rewardCalcMode = it },
                    onRewardRateChange = { rewardRateText = it },
                    onRewardSpendUnitChange = { rewardSpendUnitText = it },
                    onRewardUnitsPerSpendChange = { rewardUnitsPerSpendText = it },
                    onUseRewardThresholdChange = { useRewardThreshold = it },
                    onRewardMinTxChange = { rewardMinTxText = it },
                    onRewardMinMonthlyChange = { rewardMinMonthlyText = it },
                    onRewardThresholdModeChange = { rewardThresholdMode = it },
                    onRewardBasisChange = { rewardBasis = it },
                    onRewardRoundingChange = { rewardRounding = it },
                    onRewardNameChange = { rewardName = it },
                    onShowExclusionGuide = { showExclusionGuide = true }
                )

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
