package com.example.accounting.ui.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.model.RecurringExpenseWithDetails
import com.example.accounting.domain.calculator.RecurringExpenseSchedule
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import java.time.LocalDate
import com.example.accounting.ui.theme.IconRegistry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringExpenseSheet(
    viewModel: RecurringExpenseViewModel,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = AccountingTheme.extendedColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showAddDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<RecurringExpenseWithDetails?>(null) }
    var deletingItem by remember { mutableStateOf<RecurringExpenseEntity?>(null) }

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let { msg ->
            onShowMessage(msg)
            viewModel.clearFeedback()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            // 標題列
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(ext.sageLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventRepeat,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "固定開支與訂閱費",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "到達每月扣款日自動入帳，也可隨時手動記帳",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ext.headerBackground)
                        .clickable { showAddDialog = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "新增固定開支",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "新增",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 總覽卡片
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ext.headerBackground)
                    .padding(16.dp)
            ) {
                Text(
                    text = "每月固定開支合計",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(uiState.summary.monthlyTotal),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "/ 月",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.translucentCard)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "年預估開銷",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(uiState.summary.annualTotal),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "本月已入帳",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = "${uiState.summary.postedThisMonthCount} / ${uiState.summary.activeCount} 筆",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (uiState.items.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.contentCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(ext.sageLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventRepeat,
                                contentDescription = null,
                                tint = ext.sageDark,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "尚未設定固定開支或訂閱費",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "可新增 Netflix、Spotify、iCloud+、房租或手機月租，系統會在每月扣款日自動幫你入帳",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { showAddDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("新增第一筆固定開支", color = Color.White)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.items, key = { it.recurring.id }) { item ->
                        RecurringExpenseCard(
                            item = item,
                            currentYearMonthInt = uiState.currentYearMonthInt,
                            onToggleActive = { viewModel.toggleActive(item.recurring) },
                            onPostNow = { viewModel.postNowForCurrentMonth(item.recurring) },
                            onEdit = { editingItem = item },
                            onDelete = { deletingItem = item.recurring }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        RecurringExpenseEditorDialog(
            initial = null,
            accounts = uiState.regularAccounts,
            cards = uiState.cards,
            categories = uiState.expenseCategories,
            onDismiss = { showAddDialog = false },
            onSave = { name, amount, billingDay, accountId, cardId, categoryId, note, isActive, autoRecord, postNow ->
                viewModel.saveRecurringExpense(
                    name = name,
                    amount = amount,
                    billingDay = billingDay,
                    accountId = accountId,
                    cardId = cardId,
                    categoryId = categoryId,
                    note = note,
                    isActive = isActive,
                    autoRecord = autoRecord,
                    postImmediatelyForCurrentMonth = postNow,
                    onComplete = { showAddDialog = false }
                )
            }
        )
    }

    editingItem?.let { current ->
        RecurringExpenseEditorDialog(
            initial = current,
            accounts = uiState.regularAccounts,
            cards = uiState.cards,
            categories = uiState.expenseCategories,
            onDismiss = { editingItem = null },
            onSave = { name, amount, billingDay, accountId, cardId, categoryId, note, isActive, autoRecord, postNow ->
                viewModel.saveRecurringExpense(
                    id = current.recurring.id,
                    name = name,
                    amount = amount,
                    billingDay = billingDay,
                    accountId = accountId,
                    cardId = cardId,
                    categoryId = categoryId,
                    note = note,
                    isActive = isActive,
                    autoRecord = autoRecord,
                    postImmediatelyForCurrentMonth = postNow,
                    onComplete = { editingItem = null }
                )
            }
        )
    }

    deletingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("確認刪除固定開支？") },
            text = {
                Text("確定要刪除「${target.name}」嗎？先前已經入帳的歷史消費紀錄仍會保留在明細中。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteRecurring(target)
                        deletingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.expense)
                ) {
                    Text("確認刪除", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun RecurringExpenseCard(
    item: RecurringExpenseWithDetails,
    currentYearMonthInt: Int,
    onToggleActive: () -> Unit,
    onPostNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val rec = item.recurring
    val today = remember { LocalDate.now() }
    val isPostedThisMonth = rec.lastPostedYearMonth >= currentYearMonthInt
    val daysUntilNext = remember(rec, today) {
        RecurringExpenseSchedule.daysUntilNextBilling(rec, today)
    }
    val categoryColor = Color(item.category?.colorHex ?: 0xFF8A9A86)

    val statusText = when {
        !rec.isActive -> "已暫停"
        isPostedThisMonth -> "本月已入帳"
        daysUntilNext == 0L -> "今日扣款"
        else -> "還有 ${daysUntilNext} 天扣款"
    }
    val statusBg = when {
        !rec.isActive -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        isPostedThisMonth -> ext.income.copy(alpha = 0.16f)
        daysUntilNext <= 3L -> ext.expense.copy(alpha = 0.16f)
        else -> ext.sageLight
    }
    val statusColor = when {
        !rec.isActive -> MaterialTheme.colorScheme.onSurfaceVariant
        isPostedThisMonth -> ext.income
        daysUntilNext <= 3L -> ext.expense
        else -> ext.sageDark
    }

    val paymentMethodLabel = when {
        item.card != null -> {
            val suffix = if (item.card.lastFourDigits.isNotBlank()) " ·${item.card.lastFourDigits}" else ""
            "${item.card.cardType.displayName}：${item.card.name}$suffix"
        }
        item.account != null -> "帳戶：${item.account.name}"
        else -> "未指定帳戶"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(categoryColor.copy(alpha = if (rec.isActive) 0.18f else 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = IconRegistry.resolve(item.category?.iconKey ?: "more_horiz"),
                        contentDescription = null,
                        tint = if (rec.isActive) categoryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = rec.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (rec.isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(statusBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = statusColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "每月 ${rec.billingDay} 日 · ${item.category?.name ?: "其他"} · ${if (rec.autoRecord) "自動入帳" else "手動入帳"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = paymentMethodLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(rec.amount),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (rec.isActive) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "/ 月",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = ext.subtleDivider)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = rec.isActive,
                        onCheckedChange = { onToggleActive() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ext.headerBackground
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (rec.isActive) "啟用中" else "已暫停",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (rec.isActive && !isPostedThisMonth) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ext.sageLight)
                                .clickable(onClick = onPostNow)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ReceiptLong,
                                contentDescription = "本月立即入帳",
                                tint = ext.sageDark,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "本月入帳",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                    } else if (rec.isActive && isPostedThisMonth) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = ext.income,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "已入帳",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.income
                            )
                        }
                    }

                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "編輯",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "刪除",
                            tint = ext.expense,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
