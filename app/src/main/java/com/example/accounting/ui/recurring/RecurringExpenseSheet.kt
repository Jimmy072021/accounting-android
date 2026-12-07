package com.example.accounting.ui.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.RecurringExpenseWithDetails
import com.example.accounting.domain.calculator.RecurringExpenseSchedule
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import java.time.LocalDate

private data class SubscriptionPreset(
    val name: String,
    val suggestedAmount: String,
    val preferredCategoryKeyword: String
)

private val COMMON_SUBSCRIPTION_PRESETS = listOf(
    SubscriptionPreset("Netflix", "390", "娛樂"),
    SubscriptionPreset("Spotify", "149", "娛樂"),
    SubscriptionPreset("YouTube Premium", "199", "娛樂"),
    SubscriptionPreset("iCloud+", "90", "日用品"),
    SubscriptionPreset("ChatGPT", "650", "學習"),
    SubscriptionPreset("手機月租費", "499", "日用品"),
    SubscriptionPreset("房租", "10000", "日用品"),
    SubscriptionPreset("健身房", "988", "娛樂")
)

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

@Composable
private fun RecurringExpenseEditorDialog(
    initial: RecurringExpenseWithDetails?,
    accounts: List<AccountWithBalance>,
    cards: List<PaymentCardWithStats>,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        amount: Long,
        billingDay: Int,
        accountId: Long,
        cardId: Long?,
        categoryId: Long?,
        note: String,
        isActive: Boolean,
        autoRecord: Boolean,
        postImmediatelyForCurrentMonth: Boolean
    ) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val isEditing = initial != null
    val todayDay = remember { LocalDate.now().dayOfMonth }

    var name by remember { mutableStateOf(initial?.recurring?.name.orEmpty()) }
    var amountText by remember { mutableStateOf(initial?.recurring?.amount?.toString().orEmpty()) }
    var billingDay by remember { mutableIntStateOf(initial?.recurring?.billingDay ?: todayDay) }
    var billingDayText by remember { mutableStateOf(billingDay.toString()) }

    val lockedAccountIds = remember(accounts) {
        accounts.filter { it.account.isLocked }.map { it.account.id }.toSet()
    }
    val firstUnlockedAccountId = remember(accounts) {
        accounts.firstOrNull { !it.account.isLocked }?.account?.id ?: 0L
    }
    val firstUsableCardId = remember(cards, lockedAccountIds) {
        cards.firstOrNull { cardItem ->
            val card = cardItem.card
            !(card.cardType == CardType.DEBIT && card.linkedAccountId in lockedAccountIds)
        }?.card?.id
    }

    var useCard by remember { mutableStateOf(initial?.recurring?.cardId != null && cards.isNotEmpty()) }
    var selectedAccountId by remember {
        val initialAccId = initial?.recurring?.accountId?.takeIf { it !in lockedAccountIds }
        mutableLongStateOf(initialAccId ?: firstUnlockedAccountId)
    }
    var selectedCardId by remember {
        val initialCardId = initial?.recurring?.cardId?.takeIf { id ->
            val card = cards.firstOrNull { it.card.id == id }?.card
            card != null && !(card.cardType == CardType.DEBIT && card.linkedAccountId in lockedAccountIds)
        }
        mutableStateOf(initialCardId ?: firstUsableCardId)
    }
    var selectedCategoryId by remember {
        mutableStateOf(
            initial?.recurring?.categoryId ?: categories.firstOrNull()?.id
        )
    }
    var note by remember { mutableStateOf(initial?.recurring?.note.orEmpty()) }
    var autoRecord by remember { mutableStateOf(initial?.recurring?.autoRecord ?: true) }
    var postNow by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (isEditing) "編輯固定開支" else "新增固定開支 / 訂閱費",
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
                if (!isEditing) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "常用訂閱快速填入",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            COMMON_SUBSCRIPTION_PRESETS.forEach { preset ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(ext.sageLight)
                                        .clickable {
                                            name = preset.name
                                            if (amountText.isBlank()) {
                                                amountText = preset.suggestedAmount
                                            }
                                            categories.firstOrNull {
                                                it.name.contains(preset.preferredCategoryKeyword)
                                            }?.let { matched ->
                                                selectedCategoryId = matched.id
                                            }
                                            errorMsg = null
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.sageDark
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text("項目名稱（如 Netflix、房租）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground,
                        unfocusedBorderColor = ext.subtleDivider
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() }.take(9)
                            amountText = filtered
                            errorMsg = null
                        },
                        label = { Text("每月金額 (NT$)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground,
                            unfocusedBorderColor = ext.subtleDivider
                        ),
                        modifier = Modifier.weight(1.3f)
                    )

                    OutlinedTextField(
                        value = billingDayText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(2)
                            billingDayText = digits
                            digits.toIntOrNull()?.let { d ->
                                if (d in 1..31) billingDay = d
                            }
                            errorMsg = null
                        },
                        label = { Text("每月幾日") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground,
                            unfocusedBorderColor = ext.subtleDivider
                        ),
                        modifier = Modifier.weight(0.9f)
                    )
                }

                // 常用扣款日快選
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1, 5, 10, 15, 20, 25, 31).forEach { day ->
                        val isSelected = billingDayText.toIntOrNull() == day
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) ext.headerBackground else ext.contentCard)
                                .clickable {
                                    billingDay = day
                                    billingDayText = day.toString()
                                    errorMsg = null
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (day == 31) "月底" else "${day}日",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 支出分類
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("支出分類", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val selected = cat.id == selectedCategoryId
                            val catColor = Color(cat.colorHex)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) catColor.copy(alpha = 0.2f) else ext.contentCard)
                                    .then(
                                        if (selected) {
                                            Modifier.border(1.2.dp, catColor, RoundedCornerShape(12.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { selectedCategoryId = cat.id }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = IconRegistry.resolve(cat.iconKey),
                                    contentDescription = null,
                                    tint = catColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // 扣款方式（支援帳戶或卡片）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("扣款方式", style = MaterialTheme.typography.labelMedium)
                    if (cards.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.contentCard)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(false to "帳戶扣款", true to "卡片扣款").forEach { (isCardMode, label) ->
                                val active = useCard == isCardMode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (active) ext.headerBackground else Color.Transparent)
                                        .clickable {
                                            useCard = isCardMode
                                            if (isCardMode && selectedCardId == null) {
                                                selectedCardId = firstUsableCardId
                                            }
                                        }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (useCard && cards.isNotEmpty()) {
                        val sortedCards = remember(cards, lockedAccountIds) {
                            cards.sortedBy {
                                it.card.cardType == CardType.DEBIT && it.card.linkedAccountId in lockedAccountIds
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sortedCards.forEach { cardItem ->
                                val card = cardItem.card
                                val isCardLocked = card.cardType == CardType.DEBIT && card.linkedAccountId in lockedAccountIds
                                val selected = !isCardLocked && card.id == selectedCardId
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            when {
                                                isCardLocked -> ext.contentCard.copy(alpha = 0.55f)
                                                selected -> ext.sageLight
                                                else -> ext.contentCard
                                            }
                                        )
                                        .then(
                                            when {
                                                isCardLocked -> Modifier.border(
                                                    1.dp,
                                                    ext.subtleDivider.copy(alpha = 0.7f),
                                                    RoundedCornerShape(12.dp)
                                                )
                                                selected -> Modifier.border(1.2.dp, ext.sageDark, RoundedCornerShape(12.dp))
                                                else -> Modifier
                                            }
                                        )
                                        .clickable(enabled = !isCardLocked) { selectedCardId = card.id }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isCardLocked) Icons.Rounded.Lock else Icons.Rounded.CreditCard,
                                        contentDescription = if (isCardLocked) "已鎖定" else null,
                                        tint = when {
                                            isCardLocked -> ext.expense.copy(alpha = 0.8f)
                                            card.cardType == CardType.CREDIT -> ext.transfer
                                            else -> ext.sageDark
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (isCardLocked) "${card.name} (已鎖定)" else card.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isCardLocked) {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        val sortedAccounts = remember(accounts) {
                            accounts.sortedBy { it.account.isLocked }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sortedAccounts.forEach { accItem ->
                                val acc = accItem.account
                                val isLocked = acc.isLocked
                                val selected = !isLocked && acc.id == selectedAccountId
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            when {
                                                isLocked -> ext.contentCard.copy(alpha = 0.55f)
                                                selected -> ext.sageLight
                                                else -> ext.contentCard
                                            }
                                        )
                                        .then(
                                            when {
                                                isLocked -> Modifier.border(
                                                    1.dp,
                                                    ext.subtleDivider.copy(alpha = 0.7f),
                                                    RoundedCornerShape(12.dp)
                                                )
                                                selected -> Modifier.border(1.2.dp, ext.sageDark, RoundedCornerShape(12.dp))
                                                else -> Modifier
                                            }
                                        )
                                        .clickable(enabled = !isLocked) { selectedAccountId = acc.id }
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isLocked) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "已鎖定",
                                            tint = ext.expense.copy(alpha = 0.8f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = if (isLocked) "${acc.name} (已鎖定)" else acc.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isLocked) {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 自動入帳與本月立即入帳選項
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("到達扣款日自動入帳", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "開啟 App 時若已到扣款日會自動記一筆支出",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoRecord,
                        onCheckedChange = { autoRecord = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ext.headerBackground
                        )
                    )
                }

                if (!isEditing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("本月立即入帳一筆", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "勾選後會馬上在當月明細新增此筆消費",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = postNow,
                            onCheckedChange = { postNow = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ext.headerBackground
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("備註（選填，如家庭方案）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground,
                        unfocusedBorderColor = ext.subtleDivider
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.expense
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    val parsedAmount = amountText.toLongOrNull() ?: 0L
                    val parsedDay = billingDayText.toIntOrNull() ?: 0
                    val chosenCard = if (useCard) cards.firstOrNull { it.card.id == selectedCardId }?.card else null
                    val finalAccountId = chosenCard?.linkedAccountId ?: selectedAccountId

                    when {
                        trimmed.isEmpty() -> errorMsg = "請輸入項目名稱"
                        parsedAmount <= 0L -> errorMsg = "請輸入大於 0 的金額"
                        parsedDay !in 1..31 -> errorMsg = "請輸入 1 到 31 的扣款日"
                        finalAccountId == 0L -> errorMsg = "請選擇扣款帳戶或卡片"
                        finalAccountId in lockedAccountIds -> errorMsg = "該扣款帳戶已鎖定，請改選其他帳戶或先解鎖"
                        else -> {
                            onSave(
                                trimmed,
                                parsedAmount,
                                parsedDay,
                                finalAccountId,
                                chosenCard?.id,
                                selectedCategoryId,
                                note,
                                initial?.recurring?.isActive ?: true,
                                autoRecord,
                                postNow
                            )
                        }
                    }
                },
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
}
