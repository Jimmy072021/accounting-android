package com.example.accounting.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.data.repository.TransactionSplitDraft
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TransactionEditorOptions(
    val accounts: List<AccountWithBalance> = emptyList(),
    val cards: List<PaymentCardWithStats> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val incomeCategories: List<CategoryEntity> = emptyList(),
    val subcategories: List<SubcategoryEntity> = emptyList()
)

class TransactionEditorViewModel(
    appContainer: AppContainer
) : ViewModel() {

    private val repository = appContainer.repository

    private val _editingTransaction = MutableStateFlow<TransactionWithDetails?>(null)
    val editingTransaction: StateFlow<TransactionWithDetails?> = _editingTransaction.asStateFlow()

    fun setEditingTransaction(tx: TransactionWithDetails?) {
        _editingTransaction.value = tx
    }

    fun restoreEditingTransactionByIdIfNeeded(transactionId: Long?) {
        if (transactionId == null) {
            _editingTransaction.value = null
            return
        }
        if (_editingTransaction.value?.transaction?.id == transactionId) return
        viewModelScope.launch {
            _editingTransaction.value = repository.getTransactionWithDetailsByIdOnce(transactionId)
        }
    }

    val options: StateFlow<TransactionEditorOptions> = combine(
        repository.observeAccountsWithBalance(),
        repository.observeCardsWithStats(DateAndCurrencyUtils.currentYearMonth().toYearMonthInt()),
        repository.observeCategories(CategoryType.EXPENSE),
        repository.observeCategories(CategoryType.INCOME),
        repository.observeAllSubcategories()
    ) { accounts, cards, expenseCats, incomeCats, subcategories ->
        TransactionEditorOptions(
            accounts = accounts,
            cards = cards,
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            subcategories = subcategories
        )
    }.stateIn(
        scope = viewModelScope,
        // A5：無畫面訂閱超過 5 秒即停止上游 Room 查詢，避免背景持續計算
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TransactionEditorOptions()
    )

    fun addSubcategory(
        categoryId: Long,
        name: String,
        onResult: (Result<Long>) -> Unit
    ) {
        viewModelScope.launch {
            onResult(repository.addSubcategory(categoryId, name))
        }
    }

    fun saveTransaction(
        id: Long = 0L,
        type: TransactionType,
        amount: Long,
        accountId: Long,
        toAccountId: Long?,
        categoryId: Long?,
        subcategoryId: Long? = null,
        cardId: Long? = null,
        isRewardEligible: Boolean = true,
        discountAmount: Long = 0L,
        discountLabel: String = "",
        timestamp: Long,
        note: String,
        splits: List<TransactionSplitDraft> = emptyList(),
        onResult: (Result<Long>) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.saveTransaction(
                id = id,
                type = type,
                amount = amount,
                accountId = accountId,
                toAccountId = toAccountId,
                categoryId = categoryId,
                subcategoryId = subcategoryId,
                cardId = cardId,
                isRewardEligible = isRewardEligible,
                discountAmount = discountAmount,
                discountLabel = discountLabel,
                timestamp = timestamp,
                note = note,
                splits = splits
            )
            onResult(result)
        }
    }

    fun unsettleReimbursableSplit(
        splitId: Long,
        deleteRecoveryTransaction: Boolean,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.unsettleReimbursableSplit(
                splitId = splitId,
                deleteRecoveryTransaction = deleteRecoveryTransaction
            )
            onResult(result)
        }
    }

    fun deleteTransaction(
        transaction: TransactionEntity,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.deleteTransaction(transaction)
            onResult(result)
        }
    }
}
