package com.example.accounting.ui.components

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.SubcategoryAutoClassifier
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.account.RewardExclusionReferenceDialog
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry

private val QuickDiscountLabels = listOf(
    "LINE POINTS",
    "折價券",
    "街口幣",
    "小樹點",
    "OPENPOINT",
    "P幣",
    "商店折扣"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionSheet(
    viewModel: TransactionEditorViewModel,
    editingTransaction: TransactionWithDetails?,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    val options by viewModel.options.collectAsStateWithLifecycle()
    val ext = AccountingTheme.extendedColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val existing = editingTransaction?.transaction
    val saveKey = existing?.id ?: -1L
    var selectedType by rememberSaveable(saveKey) {
        mutableStateOf(existing?.type ?: TransactionType.EXPENSE)
    }
    var transferMode by rememberSaveable(saveKey) {
        mutableStateOf(TransferMode.INTERNAL)
    }
    var transferCounterparty by rememberSaveable(saveKey) {
        mutableStateOf("家人")
    }
    var hasUserPickedCategory by rememberSaveable(saveKey) {
        mutableStateOf(existing != null)
    }
    var amountText by rememberSaveable(saveKey) {
        mutableStateOf(existing?.originalAmount?.toString().orEmpty())
    }
    var useDiscount by rememberSaveable(saveKey) {
        mutableStateOf((existing?.discountAmount ?: 0L) > 0L)
    }
    var discountAmountText by rememberSaveable(saveKey) {
        mutableStateOf(existing?.discountAmount?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var discountLabel by rememberSaveable(saveKey) {
        mutableStateOf(existing?.discountLabel?.ifBlank { "LINE POINTS" } ?: "LINE POINTS")
    }
    var selectedAccountId by rememberSaveable(saveKey) {
        mutableStateOf(existing?.accountId)
    }
    var hasUserSelectedAccount by rememberSaveable(saveKey) {
        mutableStateOf(existing != null)
    }
    var selectedCardId by rememberSaveable(saveKey) {
        mutableStateOf(existing?.cardId)
    }
    var selectedToAccountId by rememberSaveable(saveKey) {
        mutableStateOf(existing?.toAccountId)
    }
    var selectedCategoryId by rememberSaveable(saveKey) {
        mutableStateOf(existing?.categoryId)
    }
    var selectedSubcategoryId by rememberSaveable(saveKey) {
        mutableStateOf(existing?.subcategoryId)
    }
    var hasUserManuallyPickedSubcategory by rememberSaveable(saveKey) {
        mutableStateOf(existing?.subcategoryId != null)
    }
    var autoMatchedKeyword by rememberSaveable(saveKey) {
        mutableStateOf<String?>(null)
    }
    var selectedTimestamp by rememberSaveable(saveKey) {
        mutableLongStateOf(existing?.timestamp ?: System.currentTimeMillis())
    }
    var noteText by rememberSaveable(saveKey) {
        mutableStateOf(existing?.note.orEmpty())
    }
    var isRewardEligible by rememberSaveable(saveKey) {
        mutableStateOf(existing?.isRewardEligible ?: true)
    }
    var hasUserToggledReward by rememberSaveable(saveKey) {
        mutableStateOf(existing != null)
    }
    var showExclusionGuideDialog by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showAddSubcategoryDialog by rememberSaveable { mutableStateOf(false) }
    var newSubcategoryName by rememberSaveable { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    val effectiveType = when {
        selectedType != TransactionType.TRANSFER -> selectedType
        transferMode == TransferMode.INTERNAL -> TransactionType.TRANSFER
        transferMode == TransferMode.TO_OTHER -> TransactionType.EXPENSE
        else -> TransactionType.INCOME
    }

    val activeCategories = when (effectiveType) {
        TransactionType.EXPENSE -> options.expenseCategories
        TransactionType.INCOME -> options.incomeCategories
        TransactionType.TRANSFER -> emptyList()
    }

    val activeSubcategories = remember(options.subcategories, selectedCategoryId, effectiveType) {
        if (effectiveType == TransactionType.TRANSFER || selectedCategoryId == null) {
            emptyList()
        } else {
            options.subcategories.filter { it.categoryId == selectedCategoryId }
        }
    }

    val selectedCategoryEntity = remember(activeCategories, selectedCategoryId) {
        activeCategories.firstOrNull { it.id == selectedCategoryId }
    }

    val regularAccounts = remember(options.accounts) {
        options.accounts.filter { it.account.type != AccountType.CREDIT_CARD }
    }

    val unlockedRegularAccounts = remember(regularAccounts) {
        regularAccounts.filter { !it.account.isLocked }
    }

    val lockedAccountIds = remember(options.accounts) {
        options.accounts.filter { it.account.isLocked }.map { it.account.id }.toSet()
    }

    val defaultExpenseAccountId = remember(regularAccounts) {
        findPreferredCashAccount(regularAccounts)?.account?.id
    }

    val displayedAccounts = remember(regularAccounts, selectedType) {
        if (selectedType == TransactionType.EXPENSE) {
            regularAccounts.sortedWith(
                compareBy<AccountWithBalance> { it.account.isLocked }
                    .thenByDescending {
                        it.account.type == AccountType.CASH || it.account.name.contains("現金")
                    }
            )
        } else {
            regularAccounts.sortedBy { it.account.isLocked }
        }
    }

    val selectedCard = remember(options.cards, selectedCardId) {
        options.cards.firstOrNull { it.card.id == selectedCardId }
    }

    val selectedSubcategoryName = remember(activeSubcategories, selectedSubcategoryId) {
        activeSubcategories.firstOrNull { it.id == selectedSubcategoryId }?.name
    }

    val detectedRewardExclusion = remember(
        selectedType,
        selectedCard?.hasReward,
        selectedCategoryEntity?.name,
        selectedSubcategoryName,
        noteText
    ) {
        if (selectedType == TransactionType.EXPENSE && selectedCard?.hasReward == true) {
            CardRewardExclusionRules.detectExclusion(
                categoryName = selectedCategoryEntity?.name,
                subcategoryName = selectedSubcategoryName,
                note = noteText
            )
        } else {
            null
        }
    }

    LaunchedEffect(detectedRewardExclusion, selectedCardId, selectedType, hasUserToggledReward) {
        if (!hasUserToggledReward && selectedType == TransactionType.EXPENSE && selectedCardId != null) {
            isRewardEligible = detectedRewardExclusion == null
        }
    }

    LaunchedEffect(
        options.accounts,
        regularAccounts,
        unlockedRegularAccounts,
        lockedAccountIds,
        options.cards,
        selectedType,
        transferMode,
        defaultExpenseAccountId
    ) {
        if (selectedType != TransactionType.EXPENSE) {
            selectedCardId = null
        } else if (selectedCardId != null) {
            val activeCard = options.cards.firstOrNull { it.card.id == selectedCardId }
            val isDebitOnLockedAccount = activeCard?.card?.cardType == CardType.DEBIT &&
                activeCard.card.linkedAccountId in lockedAccountIds
            if (activeCard == null || (existing == null && isDebitOnLockedAccount)) {
                selectedCardId = null
            }
        }

        val currentCard = options.cards.firstOrNull { it.card.id == selectedCardId }
        if (selectedType == TransactionType.EXPENSE && currentCard != null) {
            selectedAccountId = currentCard.card.linkedAccountId
        } else {
            val validSourceList = unlockedRegularAccounts
            val currentInvalid = selectedAccountId == null ||
                validSourceList.none { it.account.id == selectedAccountId }
            if (currentInvalid) {
                selectedAccountId = if (selectedType == TransactionType.EXPENSE) {
                    defaultExpenseAccountId
                } else {
                    validSourceList.firstOrNull()?.account?.id
                }
            } else if (!hasUserSelectedAccount && selectedType == TransactionType.EXPENSE) {
                selectedAccountId = defaultExpenseAccountId
            }
        }

        if (selectedType == TransactionType.TRANSFER && transferMode == TransferMode.INTERNAL) {
            val validTargets = options.accounts.filter { !it.account.isLocked && it.account.id != selectedAccountId }
            if (selectedToAccountId == null ||
                selectedToAccountId == selectedAccountId ||
                validTargets.none { it.account.id == selectedToAccountId }
            ) {
                selectedToAccountId = validTargets.firstOrNull()?.account?.id
            }
        }
    }

    LaunchedEffect(activeCategories, effectiveType, transferMode, transferCounterparty) {
        if (effectiveType != TransactionType.TRANSFER) {
            val currentCategoryMissing = selectedCategoryId == null ||
                activeCategories.none { it.id == selectedCategoryId }
            if (currentCategoryMissing) {
                selectedCategoryId = when {
                    selectedType == TransactionType.TRANSFER && transferMode == TransferMode.TO_OTHER -> {
                        activeCategories.firstOrNull { it.name == "其他" }?.id
                            ?: activeCategories.firstOrNull()?.id
                    }
                    selectedType == TransactionType.TRANSFER && transferMode == TransferMode.FROM_OTHER -> {
                        val isFamily = transferCounterparty.trim() in setOf("家人", "父母", "爸爸", "媽媽")
                        if (isFamily) {
                            activeCategories.firstOrNull { it.isLivingAllowance }?.id
                                ?: activeCategories.firstOrNull()?.id
                        } else {
                            activeCategories.firstOrNull { it.name == "其他" }?.id
                                ?: activeCategories.firstOrNull()?.id
                        }
                    }
                    else -> activeCategories.firstOrNull()?.id
                }
            } else if (!hasUserPickedCategory &&
                selectedType == TransactionType.TRANSFER &&
                transferMode == TransferMode.FROM_OTHER
            ) {
                val isFamily = transferCounterparty.trim() in setOf("家人", "父母", "爸爸", "媽媽")
                selectedCategoryId = if (isFamily) {
                    activeCategories.firstOrNull { it.isLivingAllowance }?.id ?: selectedCategoryId
                } else {
                    activeCategories.firstOrNull { it.name == "其他" }?.id ?: selectedCategoryId
                }
            }
        }
    }

    LaunchedEffect(selectedCategoryId, activeSubcategories, effectiveType) {
        if (effectiveType == TransactionType.TRANSFER ||
            (selectedSubcategoryId != null && activeSubcategories.none { it.id == selectedSubcategoryId })
        ) {
            selectedSubcategoryId = null
            autoMatchedKeyword = null
        }
    }

    // 依備註即時自動辨識小分類（如輸入「蛋餅」「午餐便當」「晚餐」「50嵐」自動選中對應小分類）
    LaunchedEffect(noteText, activeSubcategories, effectiveType, hasUserManuallyPickedSubcategory) {
        if (effectiveType == TransactionType.TRANSFER || hasUserManuallyPickedSubcategory) {
            return@LaunchedEffect
        }
        val match = SubcategoryAutoClassifier.matchFromNote(noteText, activeSubcategories)
        if (match != null) {
            selectedSubcategoryId = match.subcategory.id
            autoMatchedKeyword = match.matchedKeyword
        } else if (autoMatchedKeyword != null) {
            selectedSubcategoryId = null
            autoMatchedKeyword = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // 標題列
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (existing == null) "記一筆" else "編輯交易",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (existing != null) {
                    IconButton(
                        enabled = !isSaving,
                        onClick = { showDeleteConfirm = true }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "刪除交易",
                            tint = ext.expense
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 類型切換：支出 / 收入 / 轉帳
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ext.contentCard)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TransactionType.entries.forEach { type ->
                    val isSelected = type == selectedType
                    val activeColor = when (type) {
                        TransactionType.EXPENSE -> ext.expense
                        TransactionType.INCOME -> ext.income
                        TransactionType.TRANSFER -> ext.transfer
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) activeColor else Color.Transparent)
                            .clickable {
                                selectedType = type
                                if (type == TransactionType.TRANSFER && options.accounts.size < 2) {
                                    transferMode = TransferMode.TO_OTHER
                                }
                                errorMessage = null
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = type.displayName,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 轉帳子模式：帳戶互轉 / 轉給他人 / 他人轉入
            if (selectedType == TransactionType.TRANSFER) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.sageLight)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TransferMode.entries.forEach { mode ->
                        val isModeSelected = mode == transferMode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isModeSelected) ext.headerBackground else Color.Transparent)
                                .clickable {
                                    transferMode = mode
                                    hasUserPickedCategory = false
                                    errorMessage = null
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isModeSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isModeSelected) Color.White else ext.sageDark
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 金額與日期列
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        val digitsOnly = input.filter { it.isDigit() }.take(9)
                        amountText = digitsOnly
                        errorMessage = null
                    },
                    label = {
                        Text(
                            if (selectedType == TransactionType.EXPENSE && useDiscount) {
                                "消費原價 (NT$)"
                            } else {
                                "金額 (NT$)"
                            }
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.35f),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground,
                        unfocusedBorderColor = ext.subtleDivider
                    )
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ext.contentCard)
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = "選擇日期",
                            tint = ext.sageDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "交易日期",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = DateAndCurrencyUtils.formatFullDate(selectedTimestamp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // 點數／折扣折抵區塊（僅一般支出顯示，轉帳含「轉給他人」不顯示）
            if (selectedType == TransactionType.EXPENSE) {
                Spacer(modifier = Modifier.height(12.dp))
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
                            onCheckedChange = { checked ->
                                useDiscount = checked
                                errorMessage = null
                            },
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
                                        .clickable {
                                            discountLabel = preset
                                            errorMessage = null
                                        }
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
                                    discountAmountText = input.filter { it.isDigit() }.take(9)
                                    errorMessage = null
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
                                        discountAmountText = enteredOriginal.toString()
                                        errorMessage = null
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
                            onValueChange = { discountLabel = it.take(24) },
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

            Spacer(modifier = Modifier.height(16.dp))

            // 帳戶選擇區
            AccountSelectorSection(
                title = when {
                    selectedType == TransactionType.EXPENSE -> "付款帳戶（現金 / 銀行）"
                    selectedType == TransactionType.INCOME -> "入帳帳戶"
                    transferMode == TransferMode.FROM_OTHER -> "入帳帳戶（收款帳戶）"
                    else -> "轉出帳戶"
                },
                accounts = displayedAccounts,
                selectedId = if (selectedType == TransactionType.EXPENSE && selectedCard?.card?.cardType == CardType.CREDIT) {
                    null
                } else {
                    selectedAccountId
                },
                onSelect = { id ->
                    selectedAccountId = id
                    selectedCardId = null
                    hasUserSelectedAccount = true
                    if (selectedType == TransactionType.TRANSFER &&
                        transferMode == TransferMode.INTERNAL &&
                        selectedToAccountId == id
                    ) {
                        selectedToAccountId = options.accounts
                            .firstOrNull { !it.account.isLocked && it.account.id != id }
                            ?.account?.id
                    }
                    errorMessage = null
                }
            )

            if (unlockedRegularAccounts.isEmpty() && selectedCard?.card?.cardType != CardType.CREDIT) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "目前所有一般帳戶皆已鎖定，請先至「帳戶」頁解鎖後再選取。",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.expense
                )
            }

            // 刷卡付款區（簽帳金融卡 / 信用卡）
            if (selectedType == TransactionType.EXPENSE && options.cards.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                CardSelectorSection(
                    cards = options.cards,
                    selectedCardId = selectedCardId,
                    lockedAccountIds = lockedAccountIds,
                    onSelectCard = { cardStats ->
                        if (selectedCardId == cardStats.card.id) {
                            selectedCardId = null
                            if (cardStats.card.cardType == CardType.CREDIT) {
                                selectedAccountId = defaultExpenseAccountId
                            }
                        } else {
                            selectedCardId = cardStats.card.id
                            selectedAccountId = cardStats.card.linkedAccountId
                            hasUserSelectedAccount = true
                        }
                        errorMessage = null
                    }
                )
                selectedCard?.let { activeCard ->
                    Spacer(modifier = Modifier.height(8.dp))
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
                                    onCheckedChange = { checked ->
                                        isRewardEligible = checked
                                        hasUserToggledReward = true
                                    },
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
                            Text(
                                text = "查看 2026 常見不回饋項目（超商／全聯／電信費等）›",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showExclusionGuideDialog = true }
                                    .padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (selectedType == TransactionType.TRANSFER) {
                Spacer(modifier = Modifier.height(14.dp))
                when (transferMode) {
                    TransferMode.INTERNAL -> {
                        if (options.accounts.size < 2 || regularAccounts.isEmpty()) {
                            Text(
                                text = "目前尚不足 2 個帳戶，請先至「帳戶」頁新增帳戶，或上方切換為「轉給他人 / 他人轉入」。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.expense
                            )
                        } else {
                            AccountSelectorSection(
                                title = "轉入帳戶（可選信用卡繳卡費）",
                                accounts = options.accounts.sortedBy { it.account.isLocked },
                                selectedId = selectedToAccountId,
                                disabledId = selectedAccountId,
                                onSelect = { id ->
                                    selectedToAccountId = id
                                    errorMessage = null
                                }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ext.sageLight)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "僅調整兩個自有帳戶餘額，不計入當月收支統計。",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.sageDark
                                )
                            }
                        }
                    }

                    TransferMode.TO_OTHER, TransferMode.FROM_OTHER -> {
                        val isOutgoing = transferMode == TransferMode.TO_OTHER
                        val quickTargets = if (isOutgoing) {
                            listOf("家人", "朋友", "父母", "同事", "房東")
                        } else {
                            listOf("家人", "父母", "朋友", "同事", "公司")
                        }
                        val selectedAccName = regularAccounts
                            .firstOrNull { it.account.id == selectedAccountId }
                            ?.account?.name ?: "所選帳戶"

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
                                        .clickable {
                                            transferCounterparty = target
                                            errorMessage = null
                                        }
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
                            onValueChange = {
                                transferCounterparty = it.take(20)
                                errorMessage = null
                            },
                            label = {
                                Text(if (isOutgoing) "轉出對象名稱（如：家人、媽媽、小明）" else "轉入對象名稱（如：家人、父母、朋友）")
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
                                    "將從「$selectedAccName」扣款並計入當月支出，備註自動標記「轉給$targetLabel」"
                                } else {
                                    "將入帳至「$selectedAccName」並計入當月收入，備註自動標記「${targetLabel}轉入」"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.sageDark
                            )
                        }
                    }
                }
            }

            // 分類選擇區（支出 / 收入 / 轉給他人 / 他人轉入 均顯示）
            if (effectiveType != TransactionType.TRANSFER) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = when {
                        selectedType == TransactionType.TRANSFER && transferMode == TransferMode.TO_OTHER ->
                            "支出分類（轉給他人將計入此支出分類）"
                        selectedType == TransactionType.TRANSFER && transferMode == TransferMode.FROM_OTHER ->
                            "收入分類（家人轉生活費已自動帶入「生活費」）"
                        effectiveType == TransactionType.INCOME ->
                            "收入分類（父母生活費請選「生活費」）"
                        else ->
                            "支出分類"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeCategories.forEach { category ->
                        val isSelected = category.id == selectedCategoryId
                        val catColor = Color(category.colorHex)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) catColor else ext.contentCard)
                                .clickable {
                                    if (selectedCategoryId != category.id) {
                                        selectedCategoryId = category.id
                                        selectedSubcategoryId = null
                                        hasUserManuallyPickedSubcategory = false
                                        autoMatchedKeyword = null
                                    }
                                    hasUserPickedCategory = true
                                    errorMessage = null
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = IconRegistry.resolve(category.iconKey),
                                contentDescription = category.name,
                                tint = if (isSelected) Color.White else catColor,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // 小分類選擇區（支援點選、現場新增，並依備註關鍵字自動辨識）
                if (selectedCategoryEntity != null) {
                    val parentColor = Color(selectedCategoryEntity.colorHex)
                    val matchedSubName = activeSubcategories
                        .firstOrNull { it.id == selectedSubcategoryId }
                        ?.name
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "「${selectedCategoryEntity.name}」小分類（可由備註自動辨識）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (autoMatchedKeyword != null && matchedSubName != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(parentColor.copy(alpha = 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = parentColor,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "自動：$matchedSubName",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = parentColor
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeSubcategories.forEach { sub ->
                            val isSubSelected = sub.id == selectedSubcategoryId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSubSelected) parentColor.copy(alpha = 0.22f) else ext.contentCard)
                                    .then(
                                        if (isSubSelected) {
                                            Modifier.border(1.3.dp, parentColor, RoundedCornerShape(12.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        selectedSubcategoryId = if (isSubSelected) null else sub.id
                                        hasUserManuallyPickedSubcategory = true
                                        autoMatchedKeyword = null
                                        errorMessage = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = sub.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSubSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isSubSelected) parentColor else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, ext.subtleDivider, RoundedCornerShape(12.dp))
                                .clickable {
                                    newSubcategoryName = ""
                                    showAddSubcategoryDialog = true
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "新增小分類",
                                tint = ext.sageDark,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "新增小分類",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.sageDark
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 備註欄
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it.take(100) },
                label = {
                    Text(
                        when {
                            selectedType == TransactionType.TRANSFER && transferMode == TransferMode.TO_OTHER ->
                                "補充備註（選填，如：晚餐分攤、孝親費）"
                            selectedType == TransactionType.TRANSFER && transferMode == TransferMode.FROM_OTHER ->
                                "補充備註（選填，如：12月生活費、代墊歸還）"
                            else ->
                                "備註（選填，如：午餐便當、12月生活費）"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ext.headerBackground,
                    unfocusedBorderColor = ext.subtleDivider
                )
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.expense
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            val canSubmitTransfer = effectiveType != TransactionType.TRANSFER || options.accounts.size >= 2
            Button(
                enabled = !isSaving && canSubmitTransfer,
                onClick = {
                    if (isSaving) return@Button
                    val enteredAmount = amountText.toLongOrNull() ?: 0L
                    val appliedDiscount = if (selectedType == TransactionType.EXPENSE && useDiscount) {
                        discountAmountText.toLongOrNull() ?: 0L
                    } else {
                        0L
                    }
                    val accountId = selectedAccountId
                    if (enteredAmount <= 0L) {
                        errorMessage = "請輸入大於 0 的金額"
                        return@Button
                    }
                    if (selectedType == TransactionType.EXPENSE && useDiscount && appliedDiscount <= 0L) {
                        errorMessage = "請輸入大於 0 的折抵金額，或關閉折扣開關"
                        return@Button
                    }
                    if (appliedDiscount > enteredAmount) {
                        errorMessage = "折抵金額不可大於消費金額"
                        return@Button
                    }
                    if (accountId == null) {
                        errorMessage = "請先選擇帳戶"
                        return@Button
                    }
                    if (effectiveType == TransactionType.TRANSFER &&
                        (selectedToAccountId == null || selectedToAccountId == accountId)
                    ) {
                        errorMessage = "請選擇不同的轉入帳戶"
                        return@Button
                    }
                    if (effectiveType != TransactionType.TRANSFER && selectedCategoryId == null) {
                        errorMessage = "請選擇分類"
                        return@Button
                    }

                    val finalPaidAmount = enteredAmount - appliedDiscount
                    val finalDiscountLabel = if (appliedDiscount > 0L) {
                        discountLabel.trim().ifBlank { "折扣折抵" }
                    } else {
                        ""
                    }

                    val finalNote = when {
                        selectedType == TransactionType.TRANSFER && transferMode == TransferMode.TO_OTHER ->
                            buildExternalTransferNote(
                                isOutgoing = true,
                                counterparty = transferCounterparty,
                                userNote = noteText
                            )
                        selectedType == TransactionType.TRANSFER && transferMode == TransferMode.FROM_OTHER ->
                            buildExternalTransferNote(
                                isOutgoing = false,
                                counterparty = transferCounterparty,
                                userNote = noteText
                            )
                        else -> noteText
                    }

                    val successMsg = when {
                        existing != null -> "已更新交易"
                        selectedType == TransactionType.TRANSFER && transferMode == TransferMode.TO_OTHER ->
                            "已記錄轉給${transferCounterparty.trim().ifBlank { "他人" }}"
                        selectedType == TransactionType.TRANSFER && transferMode == TransferMode.FROM_OTHER ->
                            "已記錄${transferCounterparty.trim().ifBlank { "他人" }}轉入"
                        selectedType == TransactionType.TRANSFER -> "已新增帳戶互轉"
                        else -> "已新增交易"
                    }

                    val finalSubcategoryId = if (effectiveType == TransactionType.TRANSFER) {
                        null
                    } else {
                        selectedSubcategoryId ?: if (!hasUserManuallyPickedSubcategory) {
                            SubcategoryAutoClassifier.matchFromNote(finalNote, activeSubcategories)?.subcategory?.id
                        } else {
                            null
                        }
                    }

                    isSaving = true
                    viewModel.saveTransaction(
                        id = existing?.id ?: 0L,
                        type = effectiveType,
                        amount = finalPaidAmount,
                        discountAmount = appliedDiscount,
                        discountLabel = finalDiscountLabel,
                        accountId = accountId,
                        toAccountId = if (effectiveType == TransactionType.TRANSFER) selectedToAccountId else null,
                        categoryId = if (effectiveType == TransactionType.TRANSFER) null else selectedCategoryId,
                        subcategoryId = finalSubcategoryId,
                        cardId = if (selectedType == TransactionType.EXPENSE) selectedCardId else null,
                        isRewardEligible = if (selectedType == TransactionType.EXPENSE && selectedCardId != null) {
                            isRewardEligible
                        } else {
                            true
                        },
                        timestamp = selectedTimestamp,
                        note = finalNote
                    ) { result ->
                        isSaving = false
                        result.onSuccess {
                            onSaved(successMsg)
                        }.onFailure {
                            errorMessage = it.message ?: "儲存失敗"
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.headerBackground,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = when {
                        isSaving -> "儲存中..."
                        existing == null -> "儲存這筆紀錄"
                        else -> "更新這筆紀錄"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("確定要刪除這筆交易嗎？") },
            text = {
                Text(
                    "刪除「${existing.type.displayName} ${DateAndCurrencyUtils.formatAmount(existing.amount)}」後將無法復原，並會立即重新計算帳戶餘額與月度結餘。"
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        if (isSaving) return@TextButton
                        isSaving = true
                        viewModel.deleteTransaction(existing) { result ->
                            isSaving = false
                            showDeleteConfirm = false
                            result.onSuccess {
                                onSaved("已刪除該筆交易，帳戶餘額已即時更新")
                            }.onFailure {
                                errorMessage = it.message ?: "刪除失敗"
                            }
                        }
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showDatePicker) {
        val currentLocalDate = DateAndCurrencyUtils.timestampToLocalDate(selectedTimestamp)
        MorandiDatePickerDialog(
            initialDate = currentLocalDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { pickedDate ->
                selectedTimestamp = DateAndCurrencyUtils.localDateToTimestamp(pickedDate)
                showDatePicker = false
            }
        )
    }

    if (showAddSubcategoryDialog && selectedCategoryEntity != null) {
        AlertDialog(
            onDismissRequest = { showAddSubcategoryDialog = false },
            title = { Text("新增「${selectedCategoryEntity.name}」小分類") },
            text = {
                OutlinedTextField(
                    value = newSubcategoryName,
                    onValueChange = { newSubcategoryName = it.take(16) },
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
                    onClick = {
                        val trimmed = newSubcategoryName.trim()
                        viewModel.addSubcategory(selectedCategoryEntity.id, trimmed) { result ->
                            result.onSuccess { newId ->
                                selectedSubcategoryId = newId
                                hasUserManuallyPickedSubcategory = true
                                autoMatchedKeyword = null
                                showAddSubcategoryDialog = false
                                errorMessage = null
                            }.onFailure { err ->
                                errorMessage = err.message ?: "新增小分類失敗"
                                showAddSubcategoryDialog = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
                ) {
                    Text("新增", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSubcategoryDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showExclusionGuideDialog) {
        RewardExclusionReferenceDialog(
            onDismiss = { showExclusionGuideDialog = false },
            initialBankFilter = selectedCard?.card?.bankCode
        )
    }
}

@Composable
private fun AccountSelectorSection(
    title: String,
    accounts: List<AccountWithBalance>,
    selectedId: Long?,
    disabledId: Long? = null,
    onSelect: (Long) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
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
            accounts.forEach { acc ->
                val isLocked = acc.account.isLocked
                val isSelected = !isLocked && acc.account.id == selectedId
                val isDisabled = isLocked || acc.account.id == disabledId
                val accColor = Color(acc.account.colorHex)

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isSelected -> ext.sageLight
                                isLocked -> ext.contentCard.copy(alpha = 0.65f)
                                else -> ext.contentCard
                            }
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(1.5.dp, ext.headerBackground, RoundedCornerShape(14.dp))
                            } else if (isLocked) {
                                Modifier.border(1.dp, ext.subtleDivider, RoundedCornerShape(14.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable(enabled = !isDisabled) { onSelect(acc.account.id) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isLocked -> ext.expense.copy(alpha = 0.14f)
                                    isDisabled -> accColor.copy(alpha = 0.08f)
                                    else -> accColor.copy(alpha = 0.18f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Rounded.Lock else IconRegistry.resolve(acc.account.iconKey),
                            contentDescription = if (isLocked) "${acc.account.name}（已鎖定）" else acc.account.name,
                            tint = when {
                                isLocked -> ext.expense.copy(alpha = 0.78f)
                                isDisabled -> accColor.copy(alpha = 0.35f)
                                else -> accColor
                            },
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = acc.account.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDisabled) 0.45f else 1f)
                            )
                            if (isLocked) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "已鎖定",
                                    tint = ext.expense.copy(alpha = 0.78f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        Text(
                            text = when {
                                isLocked -> "已鎖定 · 不可動用"
                                acc.account.type == AccountType.CREDIT_CARD -> {
                                    val debt = (-acc.currentBalance).coerceAtLeast(0L)
                                    "待繳 ${DateAndCurrencyUtils.formatAmount(debt, showCurrency = false)}"
                                }
                                else -> DateAndCurrencyUtils.formatAmount(acc.currentBalance, showCurrency = false)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLocked) {
                                ext.expense.copy(alpha = 0.75f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDisabled) 0.38f else 1f)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardSelectorSection(
    cards: List<PaymentCardWithStats>,
    selectedCardId: Long?,
    lockedAccountIds: Set<Long>,
    onSelectCard: (PaymentCardWithStats) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "刷卡記帳（選填，累計刷卡額）",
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
            cards.forEach { cardStats ->
                val card = cardStats.card
                val isLinkedAccountLocked = card.cardType == CardType.DEBIT && card.linkedAccountId in lockedAccountIds
                val isSelected = !isLinkedAccountLocked && card.id == selectedCardId
                val cardColor = Color(card.colorHex)

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isSelected -> ext.sageLight
                                isLinkedAccountLocked -> ext.contentCard.copy(alpha = 0.65f)
                                else -> ext.contentCard
                            }
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(1.5.dp, ext.headerBackground, RoundedCornerShape(14.dp))
                            } else if (isLinkedAccountLocked) {
                                Modifier.border(1.dp, ext.subtleDivider, RoundedCornerShape(14.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable(enabled = !isLinkedAccountLocked) { onSelectCard(cardStats) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (isLinkedAccountLocked) ext.expense.copy(alpha = 0.14f) else cardColor.copy(alpha = 0.18f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isLinkedAccountLocked) Icons.Rounded.Lock else Icons.Rounded.CreditCard,
                            contentDescription = card.name,
                            tint = if (isLinkedAccountLocked) ext.expense.copy(alpha = 0.78f) else cardColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (card.lastFourDigits.isNotBlank()) {
                                "${card.name} (${card.lastFourDigits})"
                            } else {
                                card.name
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isLinkedAccountLocked) 0.45f else 1f)
                        )
                        Text(
                            text = when {
                                isLinkedAccountLocked -> "綁定帳戶已鎖定"
                                card.cardType == CardType.DEBIT -> "簽帳卡 → ${cardStats.linkedAccountName}"
                                else -> "信用卡 · 餘額度 ${DateAndCurrencyUtils.formatAmount(cardStats.remainingCreditLimit, false)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isLinkedAccountLocked -> ext.expense.copy(alpha = 0.75f)
                                cardStats.isOverCreditLimit -> ext.expense
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

private enum class TransferMode(val label: String) {
    INTERNAL("帳戶互轉"),
    TO_OTHER("轉給他人"),
    FROM_OTHER("他人轉入")
}

internal fun buildExternalTransferNote(
    isOutgoing: Boolean,
    counterparty: String,
    userNote: String
): String {
    val target = counterparty.trim().ifBlank { "他人" }
    val prefix = if (isOutgoing) "轉給$target" else "${target}轉入"
    val trimmedNote = userNote.trim()
    return when {
        trimmedNote.isEmpty() -> prefix
        trimmedNote.startsWith(prefix) -> trimmedNote
        else -> "$prefix · $trimmedNote"
    }
}

internal fun findPreferredCashAccount(accounts: List<AccountWithBalance>): AccountWithBalance? {
    val unlocked = accounts.filter { !it.account.isLocked }
    return unlocked.firstOrNull { it.account.type == AccountType.CASH }
        ?: unlocked.firstOrNull { it.account.name.contains("現金") }
        ?: unlocked.firstOrNull()
}
