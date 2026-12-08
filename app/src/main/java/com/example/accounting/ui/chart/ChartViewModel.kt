package com.example.accounting.ui.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.SubcategoryExpenseSummary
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

data class ChartUiState(
    val selectedYearMonth: YearMonth = DateAndCurrencyUtils.currentYearMonth(),
    val mode: ChartMode = ChartMode.EXPENSE,
    val balanceSummary: MonthlyBalanceSummary = MonthlyBalanceSummary(),
    val dailyExpenseSummary: DailyExpenseSummary = DailyExpenseSummary(),
    val pieChart: PieChartUiModel = PieChartUiModel(),
    val selectedSliceId: String? = null,
    val drillDownCategory: DrillDownCategory? = null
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

    private val chartDataFlow = combine(
        expenseCategoriesFlow,
        incomeCategoriesFlow,
        drillDownCategoryFlow,
        drillDownSubcategoriesFlow
    ) { expenseCats, incomeCats, drillDown, drillSubs ->
        ChartCategoryBundle(
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            drillDown = drillDown,
            drillSubcategories = drillSubs
        )
    }

    val uiState: StateFlow<ChartUiState> = combine(
        monthFlow,
        modeFlow,
        balanceSummaryFlow,
        chartDataFlow,
        selectedSliceIdFlow
    ) { ym, mode, summary, bundle, selectedSliceId ->
        val activeDrillDown = if (mode == ChartMode.EXPENSE || mode == ChartMode.INCOME) {
            bundle.drillDown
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
        val expenseForDailyAverage = if (mode == ChartMode.EXPENSE && activeDrillDown != null) {
            pieChart.centerAmount
        } else {
            summary.totalExpense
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
            drillDownCategory = activeDrillDown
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
    }

    fun selectMode(mode: ChartMode) {
        modeFlow.value = mode
        selectedSliceIdFlow.value = null
        drillDownCategoryFlow.value = null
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
        selectedSliceIdFlow.value = null
    }

    fun closeCategoryDrillDown() {
        drillDownCategoryFlow.value = null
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

    private data class ChartCategoryBundle(
        val expenseCategories: List<CategoryExpenseSummary>,
        val incomeCategories: List<CategoryExpenseSummary>,
        val drillDown: DrillDownCategory?,
        val drillSubcategories: List<SubcategoryExpenseSummary>
    )
}
