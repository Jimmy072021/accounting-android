package com.example.accounting.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.calculator.AccountLockBalanceSummary
import com.example.accounting.domain.calculator.MonthlyBalanceSummary
import com.example.accounting.domain.calculator.RolloverBalanceCalculator
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

data class CashBalanceSummary(
    val availableCashBalance: Long = 0L,
    val cashAccountCount: Int = 0,
    val lockedCashAccountCount: Int = 0
)

internal fun calculateAvailableCashSummary(accounts: List<AccountWithBalance>): CashBalanceSummary {
    val cashAccounts = accounts.filter { it.account.type == AccountType.CASH }.ifEmpty {
        accounts.filter {
            it.account.type != AccountType.CREDIT_CARD && it.account.name.contains("現金")
        }
    }
    val unlockedCash = cashAccounts.filterNot { it.account.isLocked }
    return CashBalanceSummary(
        availableCashBalance = unlockedCash.sumOf { it.currentBalance },
        cashAccountCount = unlockedCash.size,
        lockedCashAccountCount = cashAccounts.size - unlockedCash.size
    )
}

data class DailyTransactionGroup(
    val date: LocalDate,
    val dateLabel: String,
    val dailyIncome: Long,
    val dailyExpense: Long,
    val transactions: List<TransactionWithDetails>
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val selectedYearMonth: YearMonth = DateAndCurrencyUtils.currentYearMonth(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val balanceSummary: MonthlyBalanceSummary = MonthlyBalanceSummary(),
    val cashSummary: CashBalanceSummary = CashBalanceSummary(),
    val accountLockSummary: AccountLockBalanceSummary = AccountLockBalanceSummary(),
    val dailyGroups: List<DailyTransactionGroup> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class HomeViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    private val repository = appContainer.repository
    private val searchQuery = MutableStateFlow("")
    private val isSearchActive = MutableStateFlow(false)

    private val monthFlow = appContainer.selectedYearMonth

    private val balanceSummaryFlow = monthFlow.flatMapLatest { ym ->
        val ymInt = ym.toYearMonthInt()
        combine(
            repository.observeCarryOverBalanceBefore(ymInt),
            repository.observeMonthlyAggregate(ymInt)
        ) { carryOver, aggregate ->
            RolloverBalanceCalculator.calculate(carryOver, aggregate)
        }
    }

    private val accountSummariesFlow = repository.observeAccountsWithBalance()
        .map { accounts ->
            calculateAvailableCashSummary(accounts) to
                RolloverBalanceCalculator.calculateAccountLockSummary(accounts)
        }

    private val headerSummaryFlow = combine(
        balanceSummaryFlow,
        accountSummariesFlow
    ) { balanceSummary, (cashSummary, accountLockSummary) ->
        Triple(balanceSummary, cashSummary, accountLockSummary)
    }

    /**
     * A13：搜尋輸入框即時顯示文字，但資料庫查詢延遲 300ms 去彈跳，避免每打一個字就重新查詢整月明細；
     * 清空搜尋時立即生效。
     */
    private val debouncedSearchQuery = searchQuery
        .debounce { query -> if (query.isEmpty()) 0L else SEARCH_DEBOUNCE_MS }
        .distinctUntilChanged()

    private val transactionsFlow = combine(monthFlow, debouncedSearchQuery) { ym, query ->
        ym.toYearMonthInt() to query
    }.flatMapLatest { (ymInt, query) ->
        repository.observeMonthlyTransactions(ymInt, query)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        monthFlow,
        searchQuery,
        isSearchActive,
        headerSummaryFlow,
        transactionsFlow
    ) { ym, query, searchOpen, (summary, cashSummary, accountLockSummary), txList ->
        val groups = txList
            .groupBy { DateAndCurrencyUtils.timestampToLocalDate(it.transaction.timestamp) }
            .entries
            .sortedByDescending { it.key }
            .map { (date, items) ->
                val dayIncome = items
                    .filter {
                        it.transaction.type == TransactionType.INCOME &&
                            !it.transaction.isReimbursementSettlement
                    }
                    .sumOf { it.transaction.amount }
                val dayExpense = items
                    .filter { it.transaction.type == TransactionType.EXPENSE }
                    .sumOf { it.personalExpenseAmount }
                DailyTransactionGroup(
                    date = date,
                    dateLabel = DateAndCurrencyUtils.formatDateGroupHeader(date),
                    dailyIncome = dayIncome,
                    dailyExpense = dayExpense,
                    transactions = items
                )
            }

        HomeUiState(
            isLoading = false,
            selectedYearMonth = ym,
            searchQuery = query,
            isSearchActive = searchOpen,
            balanceSummary = summary,
            cashSummary = cashSummary,
            accountLockSummary = accountLockSummary,
            dailyGroups = groups
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(isLoading = true)
    )

    fun selectMonth(yearMonth: YearMonth) {
        appContainer.selectYearMonth(yearMonth)
    }

    fun toggleSearch() {
        val next = !isSearchActive.value
        isSearchActive.value = next
        if (!next) {
            searchQuery.value = ""
        }
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}
