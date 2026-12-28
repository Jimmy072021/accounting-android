package com.example.accounting.ui.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.SubcategoryExpenseSummary
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.calculator.DailyExpenseSummary
import com.example.accounting.domain.calculator.MonthlyBalanceSummary
import com.example.accounting.domain.calculator.PieChartCalculator
import com.example.accounting.domain.calculator.PieChartUiModel
import com.example.accounting.domain.calculator.RolloverBalanceCalculator
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class ChartMode(val label: String) {
    EXPENSE("支出總表"),
    INCOME("收入總表"),
    BALANCE("結餘佔比")
}

data class DrillDownCategory(
    val categoryId: Long,
    val categoryName: String,
    val colorHex: Long
)

data class DrillDownSubcategory(
    val categoryId: Long,
    val subcategoryId: Long,
    val subcategoryName: String,
    val colorHex: Long
)

data class SubcategoryTransactionDayGroup(
    val date: LocalDate,
    val dateLabel: String,
    val totalAmount: Long,
    val transactions: List<TransactionWithDetails>
)

data class ChartUiState(
    val selectedYearMonth: YearMonth = DateAndCurrencyUtils.currentYearMonth(),
    val mode: ChartMode = ChartMode.EXPENSE,
    val balanceSummary: MonthlyBalanceSummary = MonthlyBalanceSummary(),
    val dailyExpenseSummary: DailyExpenseSummary = DailyExpenseSummary(),
    val pieChart: PieChartUiModel = PieChartUiModel(),
    val selectedSliceId: String? = null,
    val drillDownCategory: DrillDownCategory? = null,
    val drillDownSubcategory: DrillDownSubcategory? = null,
    val subcategoryTransactions: List<TransactionWithDetails> = emptyList(),
    val subcategoryTransactionGroups: List<SubcategoryTransactionDayGroup> = emptyList(),
    val subcategoryTotalAmount: Long = 0L
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChartViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    private val repository = appContainer.repository
    private val monthFlow = appContainer.selectedYearMonth
    private val modeFlow = MutableStateFlow(ChartMode.EXPENSE)
    private val selectedSliceIdFlow = MutableStateFlow<String?>(null)
    private val drillDownCategoryFlow = MutableStateFlow<DrillDownCategory?>(null)
    private val drillDownSubcategoryFlow = MutableStateFlow<DrillDownSubcategory?>(null)

    private val balanceSummaryFlow = monthFlow.flatMapLatest { ym ->
        val ymInt = ym.toYearMonthInt()
        combine(
            repository.observeCarryOverBalanceBefore(ymInt),
            repository.observeMonthlyAggregate(ymInt)
        ) { carryOver, aggregate ->
            RolloverBalanceCalculator.calculate(carryOver, aggregate)
        }
    }

    private val expenseCategoriesFlow = monthFlow.flatMapLatest { ym ->
        repository.observeMonthlyExpenseByCategory(ym.toYearMonthInt())
    }

    private val incomeCategoriesFlow = monthFlow.flatMapLatest { ym ->
        repository.observeMonthlyIncomeByCategory(ym.toYearMonthInt())
    }

    private val drillDownSubcategoriesFlow = combine(
        monthFlow,
        modeFlow,
        drillDownCategoryFlow
    ) { ym, mode, drill -> Triple(ym, mode, drill) }.flatMapLatest { (ym, mode, drill) ->
        if (drill == null) {
            flowOf(emptyList())
        } else {
            when (mode) {
                ChartMode.EXPENSE -> repository.observeMonthlyExpenseBySubcategory(
                    ym.toYearMonthInt(),
                    drill.categoryId
                )
                ChartMode.INCOME -> repository.observeMonthlyIncomeBySubcategory(
                    ym.toYearMonthInt(),
                    drill.categoryId
                )
                ChartMode.BALANCE -> flowOf(emptyList())
            }
        }
    }

    private val drillDownSubcategoryTransactionsFlow = combine(
        monthFlow,
        modeFlow,
        drillDownCategoryFlow,
        drillDownSubcategoryFlow
    ) { ym, mode, cat, sub ->
        SubcategoryTransactionQuery(
            yearMonth = ym,
            mode = mode,
            category = cat,
            subcategory = sub
        )
    }.flatMapLatest { query ->
        val cat = query.category
        val sub = query.subcategory
        val txType = when (query.mode) {
            ChartMode.EXPENSE -> TransactionType.EXPENSE
            ChartMode.INCOME -> TransactionType.INCOME
            ChartMode.BALANCE -> null
        }
        if (cat == null || sub == null || txType == null || sub.categoryId != cat.categoryId) {
            flowOf(emptyList())
        } else {
            repository.observeMonthlyTransactionsBySubcategory(
                yearMonth = query.yearMonth.toYearMonthInt(),
                type = txType,
                categoryId = cat.categoryId,
                subcategoryId = sub.subcategoryId
            )
        }
    }

    private val drillDownDetailFlow = combine(
        drillDownCategoryFlow,
        drillDownSubcategoriesFlow,
        drillDownSubcategoryFlow,
        drillDownSubcategoryTransactionsFlow
    ) { drillDown, drillSubs, drillSub, subTransactions ->
        ChartDrillDownBundle(
            drillDown = drillDown,
            drillSubcategories = drillSubs,
            drillDownSubcategory = drillSub,
            subcategoryTransactions = subTransactions
        )
    }

    private val chartDataFlow = combine(
        expenseCategoriesFlow,
        incomeCategoriesFlow,
        drillDownDetailFlow
    ) { expenseCats, incomeCats, drillDetail ->
        ChartCategoryBundle(
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            drillDown = drillDetail.drillDown,
            drillSubcategories = drillDetail.drillSubcategories,
            drillDownSubcategory = drillDetail.drillDownSubcategory,
            subcategoryTransactions = drillDetail.subcategoryTransactions
        )
    }

    val uiState: StateFlow<ChartUiState> = combine(
        monthFlow,
        modeFlow,
        balanceSummaryFlow,
        chartDataFlow,
        selectedSliceIdFlow
    ) { ym, mode, summary, bundle, selectedSliceId ->
        val supportsDrillDown = mode == ChartMode.EXPENSE || mode == ChartMode.INCOME
        val activeDrillDown = if (supportsDrillDown) bundle.drillDown else null
        val activeSubcategory = if (supportsDrillDown && activeDrillDown != null) {
            bundle.drillDownSubcategory?.takeIf { it.categoryId == activeDrillDown.categoryId }
        } else {
            null
        }
        val pieChart = when (mode) {
            ChartMode.EXPENSE -> {
                if (activeDrillDown != null) {
                    PieChartCalculator.buildSubcategoryDrillDownChart(
                        categoryName = activeDrillDown.categoryName,
                        subcategories = bundle.drillSubcategories,
                        emptyLabel = "尚無支出"
                    )
                } else {
                    PieChartCalculator.buildExpenseCategoryChart(bundle.expenseCategories)
                }
            }
            ChartMode.INCOME -> {
                if (activeDrillDown != null) {
                    PieChartCalculator.buildSubcategoryDrillDownChart(
                        categoryName = activeDrillDown.categoryName,
                        subcategories = bundle.drillSubcategories,
                        emptyLabel = "尚無收入"
                    )
                } else {
                    PieChartCalculator.buildIncomeCategoryChart(bundle.incomeCategories)
                }
            }
            ChartMode.BALANCE -> PieChartCalculator.buildBalanceRatioChart(summary)
        }
        val validSelection = selectedSliceId?.takeIf { id -> pieChart.slices.any { it.id == id } }
        val activeSubTransactions = if (activeSubcategory != null) {
            bundle.subcategoryTransactions
        } else {
            emptyList()
        }
        val subcategoryGroups = if (activeSubTransactions.isEmpty()) {
            emptyList()
        } else {
            groupTransactionsByDate(activeSubTransactions)
        }
        val subcategoryTotalAmount = activeSubTransactions.sumOf { it.transaction.amount }
        val expenseForDailyAverage = when {
            mode == ChartMode.EXPENSE && activeSubcategory != null -> subcategoryTotalAmount
            mode == ChartMode.EXPENSE && activeDrillDown != null -> pieChart.centerAmount
            else -> summary.totalExpense
        }
        val dailyExpenseSummary = RolloverBalanceCalculator.calculateDailyAverage(
            totalExpense = expenseForDailyAverage,
            yearMonth = ym
        )
        ChartUiState(
            selectedYearMonth = ym,
            mode = mode,
            balanceSummary = summary,
            dailyExpenseSummary = dailyExpenseSummary,
            pieChart = pieChart,
            selectedSliceId = validSelection,
            drillDownCategory = activeDrillDown,
            drillDownSubcategory = activeSubcategory,
            subcategoryTransactions = activeSubTransactions,
            subcategoryTransactionGroups = subcategoryGroups,
            subcategoryTotalAmount = subcategoryTotalAmount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChartUiState()
    )

    fun selectMonth(yearMonth: YearMonth) {
        appContainer.selectYearMonth(yearMonth)
        selectedSliceIdFlow.value = null
        drillDownCategoryFlow.value = null
        drillDownSubcategoryFlow.value = null
    }

    fun selectMode(mode: ChartMode) {
        modeFlow.value = mode
        selectedSliceIdFlow.value = null
        drillDownCategoryFlow.value = null
        drillDownSubcategoryFlow.value = null
    }

    fun toggleSliceSelection(sliceId: String) {
        selectedSliceIdFlow.value = if (selectedSliceIdFlow.value == sliceId) null else sliceId
    }

    fun openCategoryDrillDown(categoryId: Long, categoryName: String, colorHex: Long) {
        drillDownCategoryFlow.value = DrillDownCategory(
            categoryId = categoryId,
            categoryName = categoryName,
            colorHex = colorHex
        )
        drillDownSubcategoryFlow.value = null
        selectedSliceIdFlow.value = null
    }

    fun closeCategoryDrillDown() {
        drillDownCategoryFlow.value = null
        drillDownSubcategoryFlow.value = null
        selectedSliceIdFlow.value = null
    }

    fun openSubcategoryDrillDown(subcategoryId: Long, subcategoryName: String, colorHex: Long) {
        val currentCategory = drillDownCategoryFlow.value ?: return
        drillDownSubcategoryFlow.value = DrillDownSubcategory(
            categoryId = currentCategory.categoryId,
            subcategoryId = subcategoryId,
            subcategoryName = subcategoryName,
            colorHex = colorHex
        )
        selectedSliceIdFlow.value = null
    }

    fun closeSubcategoryDrillDown() {
        drillDownSubcategoryFlow.value = null
        selectedSliceIdFlow.value = null
    }

    fun autoClassifyFromNotes(onResult: (String) -> Unit) {
        viewModelScope.launch {
            repository.autoClassifyUncategorizedFromNotes()
                .onSuccess { count ->
                    if (count > 0) {
                        onResult("已依備註自動辨識 $count 筆小分類")
                    } else {
                        onResult("目前所有含備註的紀錄皆已完成辨識")
                    }
                }
                .onFailure { err ->
                    onResult(err.message ?: "自動辨識失敗")
                }
        }
    }

    private data class SubcategoryTransactionQuery(
        val yearMonth: YearMonth,
        val mode: ChartMode,
        val category: DrillDownCategory?,
        val subcategory: DrillDownSubcategory?
    )

    private data class ChartDrillDownBundle(
        val drillDown: DrillDownCategory?,
        val drillSubcategories: List<SubcategoryExpenseSummary>,
        val drillDownSubcategory: DrillDownSubcategory?,
        val subcategoryTransactions: List<TransactionWithDetails>
    )

    private data class ChartCategoryBundle(
        val expenseCategories: List<CategoryExpenseSummary>,
        val incomeCategories: List<CategoryExpenseSummary>,
        val drillDown: DrillDownCategory?,
        val drillSubcategories: List<SubcategoryExpenseSummary>,
        val drillDownSubcategory: DrillDownSubcategory?,
        val subcategoryTransactions: List<TransactionWithDetails>
    )

    companion object {
        internal fun groupTransactionsByDate(
            transactions: List<TransactionWithDetails>,
            today: LocalDate = DateAndCurrencyUtils.currentDate()
        ): List<SubcategoryTransactionDayGroup> {
            return transactions
                .groupBy { DateAndCurrencyUtils.timestampToLocalDate(it.transaction.timestamp) }
                .entries
                .sortedByDescending { it.key }
                .map { (date, dayTxs) ->
                    SubcategoryTransactionDayGroup(
                        date = date,
                        dateLabel = DateAndCurrencyUtils.formatDateGroupHeader(date, today),
                        totalAmount = dayTxs.sumOf { it.transaction.amount },
                        transactions = dayTxs
                    )
                }
        }
    }
}
