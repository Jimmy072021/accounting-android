package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.TaiwanBankCatalog
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.repository.ReconcileMode
import com.example.accounting.data.repository.calculateReconcilePlan
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import com.example.accounting.ui.theme.MorandiColorHexOptions

private val PopularBankCodes = listOf("808", "822", "013", "812", "012", "700", "824", "004")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccountEditorDialog(
    initialAccount: AccountEntity?,
    onDismiss: () -> Unit,
    onConfirm: (String, AccountType, String?, Long, String, Long, Boolean) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var name by remember(initialAccount?.id) { mutableStateOf(initialAccount?.name.orEmpty()) }
    var type by remember(initialAccount?.id) { mutableStateOf(initialAccount?.type ?: AccountType.BANK) }
    var bankCode by remember(initialAccount?.id) { mutableStateOf(initialAccount?.bankCode) }
    var initialBalanceText by remember(initialAccount?.id) {
        mutableStateOf((initialAccount?.initialBalance ?: 0L).toString())
    }
    var iconKey by remember(initialAccount?.id) {
        mutableStateOf(initialAccount?.iconKey ?: "bank")
    }
    var colorHex by remember(initialAccount?.id) {
        mutableLongStateOf(initialAccount?.colorHex ?: MorandiColorHexOptions.first())
    }
    var isLocked by remember(initialAccount?.id) {
        mutableStateOf(initialAccount?.isLocked ?: false)
    }
    var showBankPicker by remember { mutableStateOf(false) }

    val popularBanks = remember {
        PopularBankCodes.mapNotNull { code -> TaiwanBankCatalog.banks.firstOrNull { it.code == code } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialAccount == null) "新增帳戶" else "編輯帳戶") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("帳戶類型", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccountType.regularTypes.forEach { accType ->
                        val selected = accType == type
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) ext.headerBackground else ext.contentCard)
                                .clickable {
                                    type = accType
                                    iconKey = when (accType) {
                                        AccountType.CASH -> "cash"
                                        AccountType.POST_OFFICE -> "post_office"
                                        AccountType.BANK -> "bank"
                                        AccountType.E_WALLET -> "e_wallet"
                                        AccountType.CREDIT_CARD -> "card"
                                        AccountType.OTHER -> "wallet"
                                    }
                                    if (accType != AccountType.BANK && accType != AccountType.POST_OFFICE) {
                                        bankCode = null
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = accType.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // 選擇銀行（38家台灣銀行清單 + 常用快捷）
                if (type == AccountType.BANK || type == AccountType.POST_OFFICE) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    contentDescription = "選擇銀行",
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (!bankCode.isNullOrBlank()) {
                                        "已選銀行：$bankCode $name（點此更換）"
                                    } else {
                                        "從台灣銀行清單選擇（共 ${TaiwanBankCatalog.banks.size} 家）"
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
                                            name = bank.name
                                            bankCode = bank.code
                                            colorHex = bank.colorHex
                                            type = if (bank.code == "700") AccountType.POST_OFFICE else AccountType.BANK
                                            iconKey = if (bank.code == "700") "post_office" else "bank"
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
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("帳戶名稱（可加註別名，如：玉山薪轉）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )

                val isBalanceInputValid = initialBalanceText.isEmpty() ||
                    initialBalanceText == "-" ||
                    initialBalanceText.toLongOrNull() != null

                OutlinedTextField(
                    value = initialBalanceText,
                    onValueChange = { input ->
                        val isNegative = input.startsWith("-")
                        val digits = input.filter { it.isDigit() }.take(12)
                        initialBalanceText = if (isNegative) "-$digits" else digits
                    },
                    label = { Text("初始餘額 (NT$)") },
                    isError = !isBalanceInputValid,
                    supportingText = if (!isBalanceInputValid) {
                        { Text("請輸入有效整數金額") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )

                Text("圖示", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconRegistry.accountIconOptions.forEach { opt ->
                        val selected = opt.key == iconKey
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color(colorHex) else ext.contentCard)
                                .clickable { iconKey = opt.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.label,
                                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Text("代表色", style = MaterialTheme.typography.labelMedium)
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isLocked) ext.expense.copy(alpha = 0.10f) else ext.contentCard)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = if (isLocked) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "鎖定帳戶（不可動用）",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "顯示鎖頭且無法在記一筆或扣款時選取",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isLocked,
                        onCheckedChange = { isLocked = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ext.expense
                        )
                    )
                }
            }
        },
        confirmButton = {
            val parsedBalance = when {
                initialBalanceText.isBlank() || initialBalanceText == "-" -> 0L
                else -> initialBalanceText.toLongOrNull()
            }
            Button(
                onClick = {
                    val balance = parsedBalance ?: return@Button
                    onConfirm(name, type, bankCode, balance, iconKey, colorHex, isLocked)
                },
                enabled = name.isNotBlank() && parsedBalance != null,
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
                name = bank.name
                bankCode = bank.code
                colorHex = bank.colorHex
                type = if (bank.code == "700") AccountType.POST_OFFICE else AccountType.BANK
                iconKey = if (bank.code == "700") "post_office" else "bank"
            }
        )
    }
}

@Composable
internal fun ReconcileBalanceDialog(
    accountItem: AccountWithBalance,
    onDismiss: () -> Unit,
    onConfirm: (targetBalance: Long, mode: ReconcileMode, note: String) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val currentBalance = accountItem.currentBalance

    var targetText by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(ReconcileMode.RECORD_TRANSACTION) }
    var note by remember { mutableStateOf("") }

    val parsedTarget = remember(targetText) {
        if (targetText.isBlank() || targetText == "-") null else targetText.toLongOrNull()
    }
    val plan = remember(currentBalance, parsedTarget) {
        parsedTarget?.let { calculateReconcilePlan(currentBalance, it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Balance,
                contentDescription = null,
                tint = ext.sageDark,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "餘額打平 · ${accountItem.account.name}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.contentCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "目前帳面餘額",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(currentBalance),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (currentBalance < 0) ext.expense else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                OutlinedTextField(
                    value = targetText,
                    onValueChange = { input ->
                        val cleaned = input.filterIndexed { index, c ->
                            c.isDigit() || (index == 0 && c == '-')
                        }.take(11)
                        targetText = cleaned
                    },
                    label = { Text("目前實際金額（手上 / 銀行餘額）") },
                    placeholder = { Text("例如 ${currentBalance.coerceAtLeast(0L)}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground,
                        unfocusedBorderColor = ext.subtleDivider
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // 即時差額預覽卡
                plan?.let { p ->
                    val preview = when {
                        p.isBalanced -> ReconcilePreviewVisual(
                            bgColor = ext.sageLight,
                            accentColor = ext.sageDark,
                            headline = "帳面與實際金額已完全一致",
                            detail = "目前差額為 NT$0，無需進行打平。"
                        )

                        p.difference > 0L -> ReconcilePreviewVisual(
                            bgColor = ext.income.copy(alpha = 0.13f),
                            accentColor = ext.income,
                            headline = "實際多出 ${DateAndCurrencyUtils.formatSignedAmount(p.difference)}",
                            detail = if (selectedMode == ReconcileMode.RECORD_TRANSACTION) {
                                "將自動補記一筆「收入 ${DateAndCurrencyUtils.formatAmount(p.absoluteDiff)}」以打平餘額"
                            } else {
                                "將直接調高帳戶初始餘額 ${DateAndCurrencyUtils.formatSignedAmount(p.difference)}（不影響本月收支）"
                            }
                        )

                        else -> ReconcilePreviewVisual(
                            bgColor = ext.expense.copy(alpha = 0.13f),
                            accentColor = ext.expense,
                            headline = "實際短少 ${DateAndCurrencyUtils.formatSignedAmount(p.difference)}",
                            detail = if (selectedMode == ReconcileMode.RECORD_TRANSACTION) {
                                "將自動補記一筆「支出 ${DateAndCurrencyUtils.formatAmount(p.absoluteDiff)}」以打平餘額"
                            } else {
                                "將直接調低帳戶初始餘額 ${DateAndCurrencyUtils.formatSignedAmount(p.difference)}（不影響本月收支）"
                            }
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = preview.bgColor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = preview.headline,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = preview.accentColor
                            )
                            Text(
                                text = preview.detail,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 打平方式切換
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "打平方式",
                        style = MaterialTheme.typography.labelMedium,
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
                        ReconcileMode.entries.forEach { mode ->
                            val active = selectedMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) ext.headerBackground else Color.Transparent)
                                    .clickable { selectedMode = mode }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Text(
                        text = if (selectedMode == ReconcileMode.RECORD_TRANSACTION) {
                            "少錢補記支出、多錢補記收入（自動歸入「餘額打平」分類），明細有跡可循"
                        } else {
                            "直接修正帳戶初始餘額讓餘額對齊，不會改變本月收支統計與圖表"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (selectedMode == ReconcileMode.RECORD_TRANSACTION) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("備註（選填，如忘記記的零錢或利息）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground,
                            unfocusedBorderColor = ext.subtleDivider
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            val canConfirm = plan != null && !plan.isBalanced
            Button(
                onClick = {
                    val target = parsedTarget ?: return@Button
                    onConfirm(target, selectedMode, note)
                },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("確認打平", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private data class ReconcilePreviewVisual(
    val bgColor: Color,
    val accentColor: Color,
    val headline: String,
    val detail: String
)
