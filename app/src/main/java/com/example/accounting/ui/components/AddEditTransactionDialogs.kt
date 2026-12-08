package com.example.accounting.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.account.RewardExclusionReferenceDialog
import com.example.accounting.ui.theme.AccountingTheme

@Composable
internal fun AddEditTransactionDialogsHost(
    existing: TransactionEntity?,
    isSaving: Boolean,
    showDeleteConfirm: Boolean,
    onDismissDeleteConfirm: () -> Unit,
    onConfirmDelete: () -> Unit,
    showDatePicker: Boolean,
    selectedTimestamp: Long,
    onDismissDatePicker: () -> Unit,
    onDatePicked: (Long) -> Unit,
    showAddSubcategoryDialog: Boolean,
    selectedCategoryEntity: CategoryEntity?,
    newSubcategoryName: String,
    onNewSubcategoryNameChange: (String) -> Unit,
    onDismissAddSubcategory: () -> Unit,
    onConfirmAddSubcategory: (Long, String) -> Unit,
    showExclusionGuideDialog: Boolean,
    selectedCardBankCode: String?,
    onDismissExclusionGuide: () -> Unit
) {
    val ext = AccountingTheme.extendedColors

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = onDismissDeleteConfirm,
            title = { Text("確定要刪除這筆交易嗎？") },
            text = {
                Text(
                    "刪除「${existing.type.displayName} ${DateAndCurrencyUtils.formatAmount(existing.amount)}」後將無法復原，並會立即重新計算帳戶餘額與月度結餘。"
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = onConfirmDelete
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteConfirm) {
                    Text("取消")
                }
            }
        )
    }

    if (showDatePicker) {
        val currentLocalDate = DateAndCurrencyUtils.timestampToLocalDate(selectedTimestamp)
        MorandiDatePickerDialog(
            initialDate = currentLocalDate,
            onDismiss = onDismissDatePicker,
            onDateSelected = { pickedDate ->
                onDatePicked(DateAndCurrencyUtils.localDateToTimestamp(pickedDate))
            }
        )
    }

    if (showAddSubcategoryDialog && selectedCategoryEntity != null) {
        AlertDialog(
            onDismissRequest = onDismissAddSubcategory,
            title = { Text("新增「${selectedCategoryEntity.name}」小分類") },
            text = {
                OutlinedTextField(
                    value = newSubcategoryName,
                    onValueChange = { onNewSubcategoryNameChange(it.take(16)) },
                    label = { Text("小分類名稱（如：早午餐、手搖飲）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )
            },
            confirmButton = {
                Button(
                    enabled = newSubcategoryName.isNotBlank(),
                    onClick = { onConfirmAddSubcategory(selectedCategoryEntity.id, newSubcategoryName.trim()) },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
                ) {
                    Text("新增", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAddSubcategory) {
                    Text("取消")
                }
            }
        )
    }

    if (showExclusionGuideDialog) {
        RewardExclusionReferenceDialog(
            onDismiss = onDismissExclusionGuide,
            initialBankFilter = selectedCardBankCode
        )
    }
}

@Composable
internal fun ExternalTransferCounterpartySection(
    isOutgoing: Boolean,
    selectedAccountName: String,
    transferCounterparty: String,
    onCounterpartyChange: (String) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val quickTargets = if (isOutgoing) {
        listOf("家人", "朋友", "父母", "同事", "房東")
    } else {
        listOf("家人", "父母", "朋友", "同事", "公司")
    }

    Text(
        text = if (isOutgoing) "轉帳給誰（快捷選擇或自行輸入）" else "誰轉帳給我（快捷選擇或自行輸入）",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        quickTargets.forEach { target ->
            val isTargetSelected = transferCounterparty.trim() == target
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isTargetSelected) ext.headerBackground else ext.contentCard)
                    .clickable { onCounterpartyChange(target) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = target,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isTargetSelected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (isTargetSelected) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
    OutlinedTextField(
        value = transferCounterparty,
        onValueChange = { onCounterpartyChange(it.take(20)) },
        label = {
            Text(
                if (isOutgoing) "轉出對象名稱（如：家人、媽媽、小明）" else "轉入對象名稱（如：家人、父母、朋友）"
            )
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ext.headerBackground,
            unfocusedBorderColor = ext.subtleDivider
        )
    )
    Spacer(modifier = Modifier.height(8.dp))
    val targetLabel = transferCounterparty.trim().ifBlank { "他人" }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ext.sageLight)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = if (isOutgoing) {
                "將從「$selectedAccountName」扣款並計入當月支出，備註自動標記「轉給$targetLabel」"
            } else {
                "將入帳至「$selectedAccountName」並計入當月收入，備註自動標記「${targetLabel}轉入」"
            },
            style = MaterialTheme.typography.labelMedium,
            color = ext.sageDark
        )
    }
}
