package com.example.accounting.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.data.repository.TransactionSplitDraft
import com.example.accounting.domain.calculator.AmountCalculatorEngine
import com.example.accounting.domain.calculator.CalculatorState
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.SubcategoryAutoClassifier
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

private sealed interface TransactionCalculatorTarget {
    data object MainAmount : TransactionCalculatorTarget
    data object DiscountAmount : TransactionCalculatorTarget
    data class SplitRowAmount(val localKey: Int, val rowIndex: Int) : TransactionCalculatorTarget
}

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

    val initialSplitRows = remember(saveKey) {
        editingTransaction?.orderedSplits.orEmpty().mapIndexed { index, split ->
            SplitRowUiState(
                localKey = index + 1,
                existingId = split.id,
                amountText = split.amount.toString(),
                categoryId = split.categoryId,
                subcategoryId = split.subcategoryId,
                note = split.note,
                isReimbursable = split.isReimbursable,
                counterpartyName = split.counterpartyName.orEmpty(),
                isSettled = split.isSettled,
                hasSettlementTransaction = split.settlementTransactionId != null
            )
        }
    }
    var isSplitMode by rememberSaveable(saveKey) {
        mutableStateOf(editingTransaction?.isSplit == true)
    }
    var splitRows by remember(saveKey) {
        mutableStateOf(initialSplitRows)
    }
    var nextSplitLocalKey by remember(saveKey) {
        mutableIntStateOf(initialSplitRows.size + 1)
    }
    var unsettlingSplitRow by remember { mutableStateOf<SplitRowUiState?>(null) }
    var isUnsettlingSplit by remember { mutableStateOf(false) }

    val hasSettledSplits = remember(splitRows) { splitRows.any { it.isSettled } }
    val splitTargetPaidAmount = remember(amountText, useDiscount, discountAmountText, selectedType) {
        val gross = amountText.toLongOrNull() ?: 0L
        val disc = if (selectedType == TransactionType.EXPENSE && useDiscount) {
            discountAmountText.toLongOrNull() ?: 0L
        } else {
            0L
        }
        (gross - disc).coerceAtLeast(0L)
    }
    val splitAllocatedSum = remember(splitRows) { splitRows.sumOf { it.parsedAmount } }
    val splitRemainingAmount = splitTargetPaidAmount - splitAllocatedSum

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

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.isImeVisible
    var activeCalculatorTarget by remember(saveKey) {
        mutableStateOf<TransactionCalculatorTarget?>(null)
    }
    var calculatorState by remember(saveKey) {
        mutableStateOf(CalculatorState())
    }

    LaunchedEffect(isImeVisible) {
        if (isImeVisible && activeCalculatorTarget != null) {
            activeCalculatorTarget = null
        }
    }

    LaunchedEffect(selectedType, useDiscount, isSplitMode, splitRows) {
        when (val target = activeCalculatorTarget) {
            TransactionCalculatorTarget.DiscountAmount -> {
                if (selectedType != TransactionType.EXPENSE || !useDiscount) {
                    activeCalculatorTarget = null
                }
            }

            is TransactionCalculatorTarget.SplitRowAmount -> {
                val stillEditable = selectedType == TransactionType.EXPENSE &&
                    isSplitMode &&
                    splitRows.any { it.localKey == target.localKey && !it.isSettled }
                if (!stillEditable) {
                    activeCalculatorTarget = null
                }
            }

            else -> Unit
        }
    }

    val openCalculator: (TransactionCalculatorTarget, String) -> Unit = { target, currentValue ->
        focusManager.clearFocus()
        keyboardController?.hide()
        errorMessage = null
        if (activeCalculatorTarget != target) {
            calculatorState = AmountCalculatorEngine.fromInitialAmount(currentValue)
            activeCalculatorTarget = target
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        BackHandler(enabled = activeCalculatorTarget != null) {
            activeCalculatorTarget = null
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .then(
                        if (activeCalculatorTarget == null) Modifier.navigationBarsPadding()
                        else Modifier
                    )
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
                        onClick = {
                            if (hasSettledSplits) {
                                errorMessage = "此交易包含已結清的代墊項目，請先取消結清後再刪除交易"
                            } else {
                                showDeleteConfirm = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "刪除交易",
                            tint = if (hasSettledSplits) MaterialTheme.colorScheme.onSurfaceVariant else ext.expense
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
                                if (hasSettledSplits && type != TransactionType.EXPENSE) {
                                    errorMessage = "此交易包含已結清的代墊項目，請先取消結清後再變更類型"
                                    return@clickable
                                }
                                selectedType = type
                                if (type != TransactionType.EXPENSE) {
                                    isSplitMode = false
                                }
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
                CalculatorAmountInputBox(
                    label = if (selectedType == TransactionType.EXPENSE && useDiscount) {
                        "消費原價 (NT$)"
                    } else {
                        "金額 (NT$)"
                    },
                    amountText = amountText,
                    isActive = activeCalculatorTarget == TransactionCalculatorTarget.MainAmount,
                    onClick = {
                        openCalculator(TransactionCalculatorTarget.MainAmount, amountText)
                    },
                    modifier = Modifier.weight(1.35f),
                    cornerRadius = 16.dp
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ext.contentCard)
                        .clickable {
                            activeCalculatorTarget = null
                            showDatePicker = true
                        }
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
                TransactionDiscountCardSection(
                    amountText = amountText,
                    useDiscount = useDiscount,
                    discountAmountText = discountAmountText,
                    discountLabel = discountLabel,
                    selectedCard = selectedCard,
                    isRewardEligible = isRewardEligible,
                    onUseDiscountChange = { checked ->
                        useDiscount = checked
                        errorMessage = null
                    },
                    onDiscountAmountChange = {
                        discountAmountText = it
                        errorMessage = null
                    },
                    onDiscountLabelChange = {
                        discountLabel = it
                        errorMessage = null
                    },
                    isDiscountCalculatorActive = activeCalculatorTarget == TransactionCalculatorTarget.DiscountAmount,
                    onOpenDiscountCalculator = {
                        openCalculator(TransactionCalculatorTarget.DiscountAmount, discountAmountText)
                    }
                )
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
                    TransactionCardRewardInfoSection(
                        activeCard = activeCard,
                        amountText = amountText,
                        useDiscount = useDiscount,
                        discountAmountText = discountAmountText,
                        isRewardEligible = isRewardEligible,
                        detectedRewardExclusion = detectedRewardExclusion,
                        onRewardEligibleChange = { checked ->
                            isRewardEligible = checked
                            hasUserToggledReward = true
                        },
                        onShowExclusionGuide = { showExclusionGuideDialog = true }
                    )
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
                        val selectedAccName = regularAccounts
                            .firstOrNull { it.account.id == selectedAccountId }
                            ?.account?.name ?: "所選帳戶"
                        ExternalTransferCounterpartySection(
                            isOutgoing = transferMode == TransferMode.TO_OTHER,
                            selectedAccountName = selectedAccName,
                            transferCounterparty = transferCounterparty,
                            onCounterpartyChange = {
                                transferCounterparty = it
                                errorMessage = null
                            }
                        )
                    }
                }
            }

            // 分類選擇區（支出模式下支援切換「拆分此筆交易」）
            if (effectiveType != TransactionType.TRANSFER) {
                if (selectedType == TransactionType.EXPENSE) {
                    Spacer(modifier = Modifier.height(16.dp))
                    SplitTransactionToggleBar(
                        enabled = isSplitMode,
                        hasSettledSplits = hasSettledSplits,
                        onToggle = { nextEnabled ->
                            if (!nextEnabled && hasSettledSplits) {
                                errorMessage = "此交易包含已結清的代墊項目，請先取消結清後再關閉拆分"
                                return@SplitTransactionToggleBar
                            }
                            isSplitMode = nextEnabled
                            if (nextEnabled && splitRows.isEmpty()) {
                                val defaultCatId = selectedCategoryId ?: options.expenseCategories.firstOrNull()?.id
                                val row1Key = nextSplitLocalKey
                                val row2Key = nextSplitLocalKey + 1
                                nextSplitLocalKey += 2
                                splitRows = listOf(
                                    SplitRowUiState(
                                        localKey = row1Key,
                                        amountText = splitTargetPaidAmount.takeIf { it > 0L }?.toString().orEmpty(),
                                        categoryId = defaultCatId,
                                        subcategoryId = selectedSubcategoryId
                                    ),
                                    SplitRowUiState(
                                        localKey = row2Key,
                                        amountText = "",
                                        categoryId = defaultCatId,
                                        isReimbursable = true
                                    )
                                )
                            }
                            errorMessage = null
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                if (selectedType == TransactionType.EXPENSE && isSplitMode) {
                    TransactionSplitEditorSection(
                        totalTargetAmount = splitTargetPaidAmount,
                        rows = splitRows,
                        expenseCategories = options.expenseCategories,
                        allSubcategories = options.subcategories,
                        onUpdateRow = { key, transform ->
                            splitRows = splitRows.map { row ->
                                if (row.localKey == key) transform(row) else row
                            }
                            errorMessage = null
                        },
                        onDeleteRow = { key ->
                            val target = splitRows.firstOrNull { it.localKey == key }
                            if (target?.isSettled == true) {
                                errorMessage = "此代墊項目已結清，請先取消結清後再刪除"
                            } else if (splitRows.size > 1) {
                                splitRows = splitRows.filterNot { it.localKey == key }
                                errorMessage = null
                            }
                        },
                        onAddRow = {
                            val newKey = nextSplitLocalKey
                            nextSplitLocalKey += 1
                            val defaultCatId = selectedCategoryId ?: options.expenseCategories.firstOrNull()?.id
                            splitRows = splitRows + SplitRowUiState(
                                localKey = newKey,
                                categoryId = defaultCatId
                            )
                            errorMessage = null
                        },
                        onRequestUnsettle = { row ->
                            if (row.existingId > 0L && row.isSettled) {
                                unsettlingSplitRow = row
                            }
                        },
                        activeCalculatorSplitKey = (activeCalculatorTarget as? TransactionCalculatorTarget.SplitRowAmount)?.localKey,
                        onOpenAmountCalculator = { localKey, rowIndex, currentAmount ->
                            openCalculator(
                                TransactionCalculatorTarget.SplitRowAmount(localKey, rowIndex),
                                currentAmount
                            )
                        }
                    )
                } else {
                    TransactionCategoryAndSubcategorySection(
                        selectedType = selectedType,
                        effectiveType = effectiveType,
                        transferMode = transferMode,
                        activeCategories = activeCategories,
                        selectedCategoryId = selectedCategoryId,
                        selectedCategoryEntity = selectedCategoryEntity,
                        activeSubcategories = activeSubcategories,
                        selectedSubcategoryId = selectedSubcategoryId,
                        autoMatchedKeyword = autoMatchedKeyword,
                        onSelectCategory = { category ->
                            if (selectedCategoryId != category.id) {
                                selectedCategoryId = category.id
                                selectedSubcategoryId = null
                                hasUserManuallyPickedSubcategory = false
                                autoMatchedKeyword = null
                            }
                            hasUserPickedCategory = true
                            errorMessage = null
                        },
                        onSelectSubcategory = { subId ->
                            selectedSubcategoryId = subId
                            hasUserManuallyPickedSubcategory = true
                            autoMatchedKeyword = null
                            errorMessage = null
                        },
                        onRequestAddSubcategory = {
                            newSubcategoryName = ""
                            showAddSubcategoryDialog = true
                        }
                    )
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
                            selectedType == TransactionType.EXPENSE && isSplitMode ->
                                "整筆交易總備註（選填，如：週五聚餐、大賣場採買）"
                            else ->
                                "備註（選填，如：午餐便當、12月生活費）"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) activeCalculatorTarget = null },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ext.headerBackground,
                    unfocusedBorderColor = ext.subtleDivider
                )
            )

            val splitMismatchHint = if (selectedType == TransactionType.EXPENSE && isSplitMode) {
                when {
                    splitTargetPaidAmount <= 0L -> "請先輸入大於 0 的實付總金額"
                    splitRows.isEmpty() -> "請至少新增一筆拆分明細"
                    splitRows.any { it.parsedAmount <= 0L } -> "每筆拆分明細金額皆須大於 0"
                    splitRows.any { it.categoryId == null } -> "請為每筆拆分明細選擇分類"
                    splitRemainingAmount > 0L -> "尚有未分配金額 ${DateAndCurrencyUtils.formatAmount(splitRemainingAmount)}，請分配完畢後再儲存"
                    splitRemainingAmount < 0L -> "拆分金額超過實付總額 ${DateAndCurrencyUtils.formatAmount(-splitRemainingAmount)}，請調整後再儲存"
                    else -> null
                }
            } else {
                null
            }

            val displayedError = errorMessage ?: splitMismatchHint
            if (displayedError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = displayedError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.expense
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            val canSubmitTransfer = effectiveType != TransactionType.TRANSFER || options.accounts.size >= 2
            val canSubmitSplits = !(selectedType == TransactionType.EXPENSE && isSplitMode) || splitMismatchHint == null
            Button(
                enabled = !isSaving && canSubmitTransfer && canSubmitSplits,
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
                    val activeSplitMode = selectedType == TransactionType.EXPENSE && isSplitMode
                    if (effectiveType != TransactionType.TRANSFER && !activeSplitMode && selectedCategoryId == null) {
                        errorMessage = "請選擇分類"
                        return@Button
                    }

                    val finalPaidAmount = enteredAmount - appliedDiscount
                    val finalDiscountLabel = if (appliedDiscount > 0L) {
                        discountLabel.trim().ifBlank { "折扣折抵" }
                    } else {
                        ""
                    }

                    val splitsToSave = if (activeSplitMode) {
                        if (splitMismatchHint != null) {
                            errorMessage = splitMismatchHint
                            return@Button
                        }
                        splitRows.map { row ->
                            TransactionSplitDraft(
                                id = row.existingId,
                                categoryId = row.categoryId,
                                subcategoryId = row.subcategoryId,
                                amount = row.parsedAmount,
                                note = row.note.trim(),
                                isReimbursable = row.isReimbursable,
                                counterpartyName = row.counterpartyName.trim()
                                    .takeIf { row.isReimbursable && it.isNotEmpty() }
                            )
                        }
                    } else {
                        emptyList()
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
                        activeSplitMode -> "已新增拆分交易（共 ${splitsToSave.size} 筆明細）"
                        selectedType == TransactionType.TRANSFER && transferMode == TransferMode.TO_OTHER ->
                            "已記錄轉給${transferCounterparty.trim().ifBlank { "他人" }}"
                        selectedType == TransactionType.TRANSFER && transferMode == TransferMode.FROM_OTHER ->
                            "已記錄${transferCounterparty.trim().ifBlank { "他人" }}轉入"
                        selectedType == TransactionType.TRANSFER -> "已新增帳戶互轉"
                        else -> "已新增交易"
                    }

                    val finalCategoryId = when {
                        effectiveType == TransactionType.TRANSFER -> null
                        activeSplitMode -> splitsToSave.firstOrNull { !it.isReimbursable }?.categoryId
                            ?: splitsToSave.first().categoryId
                        else -> selectedCategoryId
                    }

                    val finalSubcategoryId = if (effectiveType == TransactionType.TRANSFER || activeSplitMode) {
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
                        categoryId = finalCategoryId,
                        subcategoryId = finalSubcategoryId,
                        cardId = if (selectedType == TransactionType.EXPENSE) selectedCardId else null,
                        isRewardEligible = if (selectedType == TransactionType.EXPENSE && selectedCardId != null) {
                            isRewardEligible
                        } else {
                            true
                        },
                        timestamp = selectedTimestamp,
                        note = finalNote,
                        splits = splitsToSave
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

            AnimatedVisibility(
                visible = activeCalculatorTarget != null,
                enter = slideInVertically { it } + expandVertically(),
                exit = slideOutVertically { it } + shrinkVertically()
            ) {
                val currentTarget = activeCalculatorTarget
                val targetLabel = when (currentTarget) {
                    TransactionCalculatorTarget.MainAmount ->
                        if (selectedType == TransactionType.EXPENSE && useDiscount) "原價" else "金額"
                    TransactionCalculatorTarget.DiscountAmount -> "折抵"
                    is TransactionCalculatorTarget.SplitRowAmount -> "拆分 #${currentTarget.rowIndex + 1}"
                    null -> "金額"
                }
                CalculatorKeyboardPanel(
                    targetLabel = targetLabel,
                    state = calculatorState,
                    onStateChange = { calculatorState = it },
                    onApplyAmount = { appliedAmount ->
                        val nextText = appliedAmount?.takeIf { it > 0L }?.toString().orEmpty()
                        when (currentTarget) {
                            TransactionCalculatorTarget.MainAmount -> {
                                amountText = nextText
                            }

                            TransactionCalculatorTarget.DiscountAmount -> {
                                discountAmountText = nextText
                            }

                            is TransactionCalculatorTarget.SplitRowAmount -> {
                                splitRows = splitRows.map { row ->
                                    if (row.localKey == currentTarget.localKey && !row.isSettled) {
                                        row.copy(amountText = nextText)
                                    } else {
                                        row
                                    }
                                }
                            }

                            null -> Unit
                        }
                        errorMessage = null
                        activeCalculatorTarget = null
                    },
                    onDismiss = { activeCalculatorTarget = null }
                )
            }
        }
    }

    AddEditTransactionDialogsHost(
        existing = existing,
        isSaving = isSaving,
        showDeleteConfirm = showDeleteConfirm,
        onDismissDeleteConfirm = { showDeleteConfirm = false },
        onConfirmDelete = {
            if (isSaving || existing == null) return@AddEditTransactionDialogsHost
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
        },
        showDatePicker = showDatePicker,
        selectedTimestamp = selectedTimestamp,
        onDismissDatePicker = { showDatePicker = false },
        onDatePicked = { pickedTimestamp ->
            selectedTimestamp = pickedTimestamp
            showDatePicker = false
        },
        showAddSubcategoryDialog = showAddSubcategoryDialog,
        selectedCategoryEntity = selectedCategoryEntity,
        newSubcategoryName = newSubcategoryName,
        onNewSubcategoryNameChange = { newSubcategoryName = it },
        onDismissAddSubcategory = { showAddSubcategoryDialog = false },
        onConfirmAddSubcategory = { categoryId, trimmed ->
            viewModel.addSubcategory(categoryId, trimmed) { result ->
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
        showExclusionGuideDialog = showExclusionGuideDialog,
        selectedCardBankCode = selectedCard?.card?.bankCode,
        onDismissExclusionGuide = { showExclusionGuideDialog = false }
    )

    unsettlingSplitRow?.let { targetRow ->
        UnsettleReimbursableDialog(
            amount = targetRow.parsedAmount,
            counterpartyName = targetRow.counterpartyName,
            hasRecoveryTransaction = targetRow.hasSettlementTransaction,
            isProcessing = isUnsettlingSplit,
            onDismiss = { unsettlingSplitRow = null },
            onConfirm = { deleteRecoveryTx ->
                if (isUnsettlingSplit) return@UnsettleReimbursableDialog
                isUnsettlingSplit = true
                viewModel.unsettleReimbursableSplit(
                    splitId = targetRow.existingId,
                    deleteRecoveryTransaction = deleteRecoveryTx
                ) { result ->
                    isUnsettlingSplit = false
                    result.onSuccess {
                        splitRows = splitRows.map { row ->
                            if (row.localKey == targetRow.localKey) {
                                row.copy(isSettled = false, hasSettlementTransaction = false)
                            } else {
                                row
                            }
                        }
                        unsettlingSplitRow = null
                        errorMessage = null
                    }.onFailure { err ->
                        unsettlingSplitRow = null
                        errorMessage = err.message ?: "取消結清失敗"
                    }
                }
            }
        )
    }
}
