package com.example.accounting.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

data class SplitRowUiState(
    val localKey: Int,
    val existingId: Long = 0L,
    val amountText: String = "",
    val categoryId: Long? = null,
    val subcategoryId: Long? = null,
    val note: String = "",
    val isReimbursable: Boolean = false,
    val counterpartyName: String = "",
    val isSettled: Boolean = false,
    val hasSettlementTransaction: Boolean = false
) {
    val parsedAmount: Long
        get() = amountText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
}

@Composable
internal fun SplitTransactionToggleBar(
    enabled: Boolean,
    hasSettledSplits: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) ext.sageLight else ext.contentCard)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.CallSplit,
                    contentDescription = null,
                    tint = if (enabled) ext.headerBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
                Column {
                    Text(
                        text = "拆分此筆交易",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "拆成多分類，或標記他人代墊款（排除於個人圓餅圖）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = enabled,
                enabled = !(enabled && hasSettledSplits),
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ext.headerBackground
                )
            )
        }
        if (enabled && hasSettledSplits) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "含已結清代墊款，請先取消結清後再關閉拆分模式。",
                style = MaterialTheme.typography.labelSmall,
                color = ext.expense
            )
        }
    }
}

@Composable
internal fun TransactionSplitEditorSection(
    totalTargetAmount: Long,
    rows: List<SplitRowUiState>,
    expenseCategories: List<CategoryEntity>,
    allSubcategories: List<SubcategoryEntity>,
    onUpdateRow: (localKey: Int, (SplitRowUiState) -> SplitRowUiState) -> Unit,
    onDeleteRow: (localKey: Int) -> Unit,
    onAddRow: () -> Unit,
    onRequestUnsettle: (SplitRowUiState) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val allocatedSum = rows.sumOf { it.parsedAmount }
    val remaining = totalTargetAmount - allocatedSum
    val reimbursableSum = rows.filter { it.isReimbursable }.sumOf { it.parsedAmount }
    val hasSettledRows = rows.any { it.isSettled }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 拆分總額進度摘要卡
        val statusColor = when {
            totalTargetAmount <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant
            remaining == 0L -> ext.income
            else -> ext.expense
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ext.contentCard)
                .border(1.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已拆分 ${DateAndCurrencyUtils.formatAmount(allocatedSum, false)} / 總金額 ${DateAndCurrencyUtils.formatAmount(totalTargetAmount.coerceAtLeast(0L), false)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        totalTargetAmount <= 0L -> "請先輸入總金額"
                        remaining == 0L -> "已全部分配"
                        remaining > 0L -> "剩餘 ${DateAndCurrencyUtils.formatAmount(remaining, false)}"
                        else -> "超額 ${DateAndCurrencyUtils.formatAmount(-remaining, false)}"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = statusColor
                )
            }
            if (reimbursableSum > 0L && totalTargetAmount > 0L) {
                val personalPart = (totalTargetAmount - reimbursableSum).coerceAtLeast(0L)
                Text(
                    text = "個人實際消費：${DateAndCurrencyUtils.formatAmount(personalPart)} · 應收代墊：${DateAndCurrencyUtils.formatAmount(reimbursableSum)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.sageDark
                )
            }
            if (hasSettledRows) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = ext.expense,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "已結清的代墊列已鎖定金額與刪除，需先取消結清後再修改。",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.expense
                    )
                }
            }
        }

        // 各筆拆分明細列
        rows.forEachIndexed { index, row ->
            SplitRowCard(
                index = index,
                row = row,
                canDelete = rows.size > 1 && !row.isSettled,
                remainingAmount = remaining,
                expenseCategories = expenseCategories,
                subcategories = remember(allSubcategories, row.categoryId) {
                    if (row.categoryId == null) emptyList()
                    else allSubcategories.filter { it.categoryId == row.categoryId }
                },
                onUpdate = { transform -> onUpdateRow(row.localKey, transform) },
                onDelete = { onDeleteRow(row.localKey) },
                onRequestUnsettle = { onRequestUnsettle(row) }
            )
        }

        OutlinedButton(
            onClick = onAddRow,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ext.subtleDivider)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = ext.headerBackground,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "新增一筆拆分明細",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = ext.headerBackground
            )
        }
    }
}

@Composable
private fun SplitRowCard(
    index: Int,
    row: SplitRowUiState,
    canDelete: Boolean,
    remainingAmount: Long,
    expenseCategories: List<CategoryEntity>,
    subcategories: List<SubcategoryEntity>,
    onUpdate: ((SplitRowUiState) -> SplitRowUiState) -> Unit,
    onDelete: () -> Unit,
    onRequestUnsettle: () -> Unit
) {
    val ext = AccountingTheme.extendedColors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (row.isReimbursable) ext.sageLight.copy(alpha = 0.65f) else ext.contentCard)
            .border(
                width = 1.dp,
                color = if (row.isReimbursable) ext.headerBackground.copy(alpha = 0.25f) else ext.subtleDivider,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 列標頭：編號 + 結清狀態 + 刪除/取消結清按鈕
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "拆分 #${index + 1}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (row.isSettled) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ext.income.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = ext.income,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "已結清",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.income
                        )
                    }
                } else if (row.isReimbursable) {
                    Text(
                        text = "應收代墊",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.expense,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ext.expense.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            if (row.isSettled) {
                TextButton(
                    onClick = onRequestUnsettle,
                    modifier = Modifier.height(30.dp)
                ) {
                    Text(
                        text = "取消結清",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.expense
                    )
                }
            } else if (canDelete) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "刪除此拆分列",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 金額輸入 + 自動填入剩餘快捷鍵
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = row.amountText,
                onValueChange = { input ->
                    if (!row.isSettled) {
                        val digits = input.filter { it.isDigit() }.take(9)
                        onUpdate { it.copy(amountText = digits) }
                    }
                },
                enabled = !row.isSettled,
                label = { Text("金額 (NT$)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ext.headerBackground,
                    unfocusedBorderColor = ext.subtleDivider
                )
            )
            if (!row.isSettled && remainingAmount > 0L) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.headerBackground.copy(alpha = 0.12f))
                        .clickable {
                            val newAmount = row.parsedAmount + remainingAmount
                            onUpdate { it.copy(amountText = newAmount.toString()) }
                        }
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "填入剩餘\n+${DateAndCurrencyUtils.formatAmount(remainingAmount, false)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.headerBackground
                    )
                }
            }
        }

        // 大分類橫向快選
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(expenseCategories, key = { it.id }) { cat ->
                val selected = row.categoryId == cat.id
                val catColor = Color(cat.colorHex)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) catColor else MaterialTheme.colorScheme.surface)
                        .border(
                            width = 1.dp,
                            color = if (selected) catColor else ext.subtleDivider,
                            shape = RoundedCornerShape(50)
                        )
                        .clickable {
                            onUpdate {
                                it.copy(
                                    categoryId = cat.id,
                                    subcategoryId = if (it.categoryId == cat.id) it.subcategoryId else null
                                )
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else catColor)
                    )
                    Text(
                        text = cat.name,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 小分類橫向快選（有小分類時顯示）
        if (subcategories.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "sub_none") {
                    val selected = row.subcategoryId == null
                    Text(
                        text = "不指定小分類",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) ext.sageDark else MaterialTheme.colorScheme.surface)
                            .clickable { onUpdate { it.copy(subcategoryId = null) } }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
                items(subcategories, key = { it.id }) { sub ->
                    val selected = row.subcategoryId == sub.id
                    Text(
                        text = sub.name,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) ext.headerBackground else MaterialTheme.colorScheme.surface)
                            .clickable { onUpdate { it.copy(subcategoryId = sub.id) } }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // 子項備註
        OutlinedTextField(
            value = row.note,
            onValueChange = { input -> onUpdate { it.copy(note = input.take(100)) } },
            label = { Text("子項備註（選填）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ext.headerBackground,
                unfocusedBorderColor = ext.subtleDivider
            )
        )

        // 代墊開關與對象名稱
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "標記為應收代墊款",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (row.isSettled) {
                        "此筆已結清，需先取消結清後才能更改代墊設定"
                    } else {
                        "排除於個人消費圓餅圖，並列入待收回追蹤"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = row.isReimbursable,
                enabled = !row.isSettled,
                onCheckedChange = { checked ->
                    onUpdate {
                        it.copy(
                            isReimbursable = checked,
                            counterpartyName = if (checked) it.counterpartyName else ""
                        )
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ext.expense
                )
            )
        }

        if (row.isReimbursable) {
            OutlinedTextField(
                value = row.counterpartyName,
                onValueChange = { input -> onUpdate { it.copy(counterpartyName = input.take(40)) } },
                label = { Text("代墊對象（選填，如：室友、魏于翔）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ext.expense,
                    unfocusedBorderColor = ext.subtleDivider
                )
            )
        }
    }
}

/**
 * 取消結清確認對話框（於編輯表單與帳戶代墊追蹤共用）。
 */
@Composable
fun UnsettleReimbursableDialog(
    amount: Long,
    counterpartyName: String?,
    hasRecoveryTransaction: Boolean,
    isProcessing: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (deleteRecoveryTransaction: Boolean) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var deleteRecoveryTx by remember(hasRecoveryTransaction) {
        mutableStateOf(hasRecoveryTransaction)
    }
    val who = counterpartyName?.trim()?.takeIf { it.isNotEmpty() } ?: "代墊對象"

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        title = {
            Text(
                text = "取消代墊結清？",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "將把「$who」的 ${DateAndCurrencyUtils.formatAmount(amount)} 恢復為「待收回」狀態。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasRecoveryTransaction) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.contentCard)
                            .clickable(enabled = !isProcessing) {
                                deleteRecoveryTx = !deleteRecoveryTx
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = deleteRecoveryTx,
                            onCheckedChange = { deleteRecoveryTx = it },
                            enabled = !isProcessing,
                            colors = CheckboxDefaults.colors(checkedColor = ext.headerBackground)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "一併刪除當時產生的入帳沖銷紀錄",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                            )
                            Text(
                                text = "刪除後將自動扣回帳戶餘額，避免殘留孤兒入帳",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isProcessing,
                onClick = { onConfirm(deleteRecoveryTx) }
            ) {
                Text(
                    text = if (isProcessing) "處理中..." else "確定取消結清",
                    color = ext.expense,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isProcessing,
                onClick = onDismiss
            ) {
                Text("返回")
            }
        }
    )
}
