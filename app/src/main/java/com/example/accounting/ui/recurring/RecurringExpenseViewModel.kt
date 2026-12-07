package com.example.accounting.ui.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.data.local.model.RecurringExpenseWithDetails
import com.example.accounting.domain.calculator.RecurringExpenseSchedule
import com.example.accounting.domain.calculator.RecurringExpenseSummary
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class RecurringExpenseUiState(
    val items: List<RecurringExpenseWithDetails> = emptyList(),
    val summary: RecurringExpenseSummary = RecurringExpenseSummary(),
    val regularAccounts: List<AccountWithBalance> = emptyList(),
    val cards: List<PaymentCardWithStats> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val currentYearMonthInt: Int = DateAndCurrencyUtils.currentYearMonth().toYearMonthInt(),
    val feedbackMessage: String? = null
)

class RecurringExpenseViewModel(
    appContainer: AppContainer
) : ViewModel() {

    private val repository = appContainer.repository
    private val feedbackMessageFlow = MutableStateFlow<String?>(null)
    private val currentYmInt = DateAndCurrencyUtils.currentYearMonth().toYearMonthInt()

    val uiState: StateFlow<RecurringExpenseUiState> = combine(
        repository.observeRecurringExpenses(),
        repository.observeAccountsWithBalance(),
        repository.observeCardsWithStats(currentYmInt),
        repository.observeCategories(CategoryType.EXPENSE),
        feedbackMessageFlow
    ) { items, allAccounts, cards, categories, message ->
        val today = LocalDate.now()
        val regularAccounts = allAccounts.filter { it.account.type != AccountType.CREDIT_CARD }
        val summary = RecurringExpenseSchedule.summarize(items.map { it.recurring }, today)
        RecurringExpenseUiState(
            items = items,
            summary = summary,
            regularAccounts = regularAccounts,
            cards = cards,
            expenseCategories = categories,
            currentYearMonthInt = currentYmInt,
            feedbackMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecurringExpenseUiState()
    )

    fun clearFeedback() {
        feedbackMessageFlow.value = null
    }

    fun saveRecurringExpense(
        id: Long = 0L,
        name: String,
        amount: Long,
        billingDay: Int,
        accountId: Long,
        cardId: Long?,
        categoryId: Long?,
        note: String,
        isActive: Boolean,
        autoRecord: Boolean,
        postImmediatelyForCurrentMonth: Boolean,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.saveRecurringExpense(
                id = id,
                name = name,
                amount = amount,
                billingDay = billingDay,
                accountId = accountId,
                cardId = cardId,
                categoryId = categoryId,
                note = note,
                isActive = isActive,
                autoRecord = autoRecord,
                postImmediatelyForCurrentMonth = postImmediatelyForCurrentMonth
            ).onSuccess {
                val actionText = if (id == 0L) "已新增固定開支" else "已更新固定開支"
                val extra = if (postImmediatelyForCurrentMonth) "並完成本月入帳" else ""
                feedbackMessageFlow.value = "$actionText「${name.trim()}」$extra"
                onComplete()
            }.onFailure {
                feedbackMessageFlow.value = it.message ?: "儲存固定開支失敗"
            }
        }
    }

    fun toggleActive(item: RecurringExpenseEntity) {
        viewModelScope.launch {
            repository.toggleRecurringExpenseActive(item)
                .onSuccess {
                    val status = if (!item.isActive) "已啟用" else "已暫停"
                    feedbackMessageFlow.value = "$status「${item.name}」"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "狀態更新失敗"
                }
        }
    }

    fun postNowForCurrentMonth(item: RecurringExpenseEntity) {
        viewModelScope.launch {
            repository.postRecurringExpenseForCurrentMonth(item)
                .onSuccess {
                    feedbackMessageFlow.value = "已為「${item.name}」記帳 ${DateAndCurrencyUtils.formatAmount(item.amount)}"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "入帳失敗"
                }
        }
    }

    fun deleteRecurring(item: RecurringExpenseEntity) {
        viewModelScope.launch {
            repository.deleteRecurringExpense(item)
                .onSuccess { feedbackMessageFlow.value = "已刪除固定開支「${item.name}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除失敗" }
        }
    }
}
