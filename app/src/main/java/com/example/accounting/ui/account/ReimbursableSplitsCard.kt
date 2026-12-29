package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.ReimbursableSplitWithParent
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

@Composable
internal fun ReimbursableSplitsSummaryCard(
    pendingSplits: List<ReimbursableSplitWithParent>,
    settledSplits: List<ReimbursableSplitWithParent>,
    pendingTotal: Long,
    onRequestSettle: (ReimbursableSplitWithParent) -> Unit,
    onRequestUnsettle: (ReimbursableSplitWithParent) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    var expanded by remember(pendingSplits.isNotEmpty()) {
        mutableStateOf(pendingSplits.isNotEmpty())
    }
    var showSettledHistory by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ext.contentCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 標題摘要列
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (pendingTotal > 0L) ext.expense.copy(alpha = 0.14f)
                                else ext.income.copy(alpha = 0.14f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (pendingTotal > 0L) Icons.Rounded.AccountBalanceWallet else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (pendingTotal > 0L) ext.expense else ext.income,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "待收回代墊款",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (pendingSplits.isNotEmpty()) {
                                    "${pendingSplits.size} 筆"
                                } else {
                                    "已結清"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (pendingSplits.isNotEmpty()) ext.expense else ext.income,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (pendingSplits.isNotEmpty()) ext.expense.copy(alpha = 0.12f)
                                        else ext.income.copy(alpha = 0.14f)
                                    )
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = if (pendingTotal > 0L) {
                                "尚待收回 ${DateAndCurrencyUtils.formatAmount(pendingTotal)}"
                            } else {
                                "目前沒有未結清的代墊款"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (pendingTotal > 0L) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (pendingTotal > 0L) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "收合代墊清單" else "展開代墊清單",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                if (pendingSplits.isNotEmpty()) {
                    HorizontalDivider(color = ext.subtleDivider)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pendingSplits.forEachIndexed { index, item ->
                            ReimbursableSplitRow(
                                item = item,
                                isSettled = false,
                                onActionClick = { onRequestSettle(item) }
                            )
                            if (index < pendingSplits.lastIndex) {
                                HorizontalDivider(color = ext.subtleDivider.copy(alpha = 0.65f))
                            }
                        }
                    }
                }

                if (settledSplits.isNotEmpty()) {
                    HorizontalDivider(color = ext.subtleDivider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showSettledHistory = !showSettledHistory }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (showSettledHistory) {
                                "隱藏已結清紀錄（${settledSplits.size}）"
                            } else {
                                "查看已結清紀錄／取消結清（${settledSplits.size}）"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.sageDark
                        )
                        Icon(
                            imageVector = if (showSettledHistory) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (showSettledHistory) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            settledSplits.take(10).forEachIndexed { index, item ->
                                ReimbursableSplitRow(
                                    item = item,
                                    isSettled = true,
                                    onActionClick = { onRequestUnsettle(item) }
                                )
                                if (index < settledSplits.take(10).lastIndex) {
                                    HorizontalDivider(color = ext.subtleDivider.copy(alpha = 0.65f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReimbursableSplitRow(
    item: ReimbursableSplitWithParent,
    isSettled: Boolean,
    onActionClick: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val split = item.split
    val counterparty = split.counterpartyName?.trim()?.takeIf { it.isNotEmpty() } ?: "未指定對象"
    val categoryLabel = buildString {
        append(item.category?.name ?: "支出")
        item.subcategory?.name?.takeIf { it.isNotBlank() }?.let {
            append(" · ")
            append(it)
        }
    }
    val noteText = split.note.trim().ifBlank { item.parentTransaction.note.trim() }
    val dateText = DateAndCurrencyUtils.formatFullDate(item.parentTransaction.timestamp)
    val subtitle = buildList {
        add(dateText)
        add(categoryLabel)
        if (noteText.isNotBlank()) add(noteText)
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = counterparty,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = DateAndCurrencyUtils.formatAmount(split.amount),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isSettled) ext.income else ext.expense
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (isSettled) {
            Text(
                text = "取消結清",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, ext.subtleDivider, RoundedCornerShape(50))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        } else {
            Text(
                text = "一鍵結清",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ext.headerBackground)
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
internal fun SettleReimbursableSplitDialog(
    item: ReimbursableSplitWithParent,
    accounts: List<AccountWithBalance>,
    onDismiss: () -> Unit,
    onConfirm: (createRecoveryTransaction: Boolean, depositAccountId: Long?) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val unlockedAccounts = remember(accounts) { accounts.filter { !it.account.isLocked } }
    val defaultAccountId = remember(unlockedAccounts, item.parentTransaction.accountId) {
        unlockedAccounts.firstOrNull { it.account.id == item.parentTransaction.accountId }?.account?.id
            ?: unlockedAccounts.firstOrNull()?.account?.id
    }
    var createRecoveryTx by remember(item.split.id, unlockedAccounts.isNotEmpty()) {
        mutableStateOf(unlockedAccounts.isNotEmpty())
    }
    var selectedAccountId by remember(item.split.id, defaultAccountId) {
        mutableStateOf(defaultAccountId)
    }

    val who = item.split.counterpartyName?.trim()?.takeIf { it.isNotEmpty() } ?: "代墊對象"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "結清代墊款",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "對象：$who\n金額：${DateAndCurrencyUtils.formatAmount(item.split.amount)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.contentCard)
                        .clickable(enabled = unlockedAccounts.isNotEmpty()) {
                            createRecoveryTx = !createRecoveryTx
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = createRecoveryTx,
                        enabled = unlockedAccounts.isNotEmpty(),
                        onCheckedChange = { createRecoveryTx = it },
                        colors = CheckboxDefaults.colors(checkedColor = ext.headerBackground)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "一併產生入帳沖銷紀錄",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = "自動回補所選帳戶餘額，且不計入個人月度收入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (createRecoveryTx && unlockedAccounts.isNotEmpty()) {
                    Text(
                        text = "收回入帳帳戶",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(unlockedAccounts, key = { it.account.id }) { acc ->
                            val selected = selectedAccountId == acc.account.id
                            Text(
                                text = acc.account.name,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) ext.headerBackground else ext.contentCard)
                                    .border(
                                        1.dp,
                                        if (selected) ext.headerBackground else ext.subtleDivider,
                                        RoundedCornerShape(50)
                                    )
                                    .clickable { selectedAccountId = acc.account.id }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                } else if (unlockedAccounts.isEmpty()) {
                    Text(
                        text = "目前所有帳戶皆已鎖定，僅能先標記為已結清。",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.expense
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        createRecoveryTx && selectedAccountId != null,
                        if (createRecoveryTx) selectedAccountId else null
                    )
                }
            ) {
                Text(
                    text = "確認結清",
                    color = ext.headerBackground,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
