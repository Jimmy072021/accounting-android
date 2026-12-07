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
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.accounting.data.local.model.formatCardReward
import com.example.accounting.data.local.model.formatRewardRate
import com.example.accounting.domain.calculator.CardRewardCalculator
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
