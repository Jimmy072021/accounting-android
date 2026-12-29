package com.example.accounting.ui.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.SubcategoryExpenseSummary
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.calculator.AccountLockBalanceSummary
import com.example.accounting.domain.calculator.AssetAllocationCalculator
import com.example.accounting.domain.calculator.AssetAllocationSummary
import com.example.accounting.domain.calculator.AssetAllocationTarget
import com.example.accounting.domain.calculator.DailyExpenseSummary
import com.example.accounting.domain.calculator.MonthlyBalanceSummary
import com.example.accounting.domain.calculator.PieChartCalculator
import com.example.accounting.domain.calculator.PieChartUiModel
import com.example.accounting.domain.calculator.RolloverBalanceCalculator
import com.example.accounting.domain.calculator.StockDividendCalculator
import com.example.accounting.domain.calculator.StockValuationCalculator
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
    BALANCE("結餘佔比"),
    ALLOCATION("資產配置")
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
    val transactions: List<TransactionWithDetails>,
    val amountByTransactionId: Map<Long, Long> = emptyMap()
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
    val subcategoryTotalAmount: Long = 0L,
    val assetAllocation: AssetAllocationSummary = AssetAllocationSummary(),
    val accountLockSummary: AccountLockBalanceSummary = AccountLockBalanceSummary()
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
    private val rebalanceNewCapitalFlow = MutableStateFlow(30_000L)

    private val balanceSummaryFlow = monthFlow.flatMapLatest { ym ->
        val ymInt = ym.toYearMonthInt()
        combine(
            repository.observeCarryOverBalanceBefore(ymInt),
            repository.observeMonthlyAggregate(ymInt)
        ) { carryOver, aggregate ->
            RolloverBalanceCalculator.calculate(carryOver, aggregate)
        }
    }

    private val monthlyTransactionsFlow = monthFlow.flatMapLatest { ym ->
        repository.observeMonthlyTransactions(ym.toYearMonthInt())
    }

    private val splitReferenceFlow = combine(
        monthlyTransactionsFlow,
        repository.observeAllCategories(),
        repository.observeAllSubcategories()
    ) { transactions, categories, subcategories ->
        SplitReferenceBundle(
            monthlyTransactions = transactions,
            categoriesById = categories.associateBy { it.id },
            subcategoriesById = subcategories.associateBy { it.id }
        )
    }

    private val incomeCategoriesFlow = monthFlow.flatMapLatest { ym ->
        repository.observeMonthlyIncomeByCategory(ym.toYearMonthInt())
    }

    private val incomeDrillDownSubcategoriesFlow = combine(
        monthFlow,
        modeFlow,
        drillDownCategoryFlow
    ) { ym, mode, drill -> Triple(ym, mode, drill) }.flatMapLatest { (ym, mode, drill) ->
        if (drill == null || mode != ChartMode.INCOME) {
            flowOf(emptyList())
        } else {
            repository.observeMonthlyIncomeBySubcategory(
                ym.toYearMonthInt(),
                drill.categoryId
            )
        }
    }

    private val incomeSubcategoryTransactionsFlow = combine(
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
        if (query.mode != ChartMode.INCOME || cat == null || sub == null || sub.categoryId != cat.categoryId) {
            flowOf(emptyList())
        } else {
            repository.observeMonthlyTransactionsBySubcategory(
                yearMonth = query.yearMonth.toYearMonthInt(),
                type = TransactionType.INCOME,
                categoryId = cat.categoryId,
                subcategoryId = sub.subcategoryId
            )
        }
    }

    private val drillDownDetailFlow = combine(
        drillDownCategoryFlow,
        incomeDrillDownSubcategoriesFlow,
        drillDownSubcategoryFlow,
        incomeSubcategoryTransactionsFlow
    ) { drillDown, incomeDrillSubs, drillSub, incomeSubTransactions ->
        ChartDrillDownBundle(
            drillDown = drillDown,
            incomeDrillSubcategories = incomeDrillSubs,
            drillDownSubcategory = drillSub,
            incomeSubcategoryTransactions = incomeSubTransactions
        )
    }

    private val chartDataFlow = combine(
        splitReferenceFlow,
        incomeCategoriesFlow,
        drillDownDetailFlow
    ) { splitRef, incomeCats, drillDetail ->
        ChartCategoryBundle(
            splitRef = splitRef,
            incomeCategories = incomeCats,
            drillDown = drillDetail.drillDown,
            incomeDrillSubcategories = drillDetail.incomeDrillSubcategories,
            drillDownSubcategory = drillDetail.drillDownSubcategory,
            incomeSubcategoryTransactions = drillDetail.incomeSubcategoryTransactions
        )
    }

    private val stockPortfolioForAllocationFlow = combine(
        repository.observeStockHoldings(),
        repository.observeAllStockDividends(),
        appContainer.stockValuationConfig
    ) { holdings, dividends, valuationConfig ->
        val receivedByHolding = StockDividendCalculator.sumReceivedNetDividendsByHolding(dividends)
        StockValuationCalculator.summarize(
            holdings = holdings,
            config = valuationConfig,
            receivedDividendsByHoldingId = receivedByHolding
        )
    }

    private val currentCardsForAllocationFlow = monthFlow.flatMapLatest { ym ->
        repository.observeCardsWithStats(ym.toYearMonthInt())
    }

    private val assetAllocationAndLockFlow = combine(
        repository.observeAccountsWithBalance(),
        currentCardsForAllocationFlow,
        stockPortfolioForAllocationFlow,
        appContainer.assetAllocationTarget,
        rebalanceNewCapitalFlow
    ) { accounts, cards, stockPortfolio, target, newCapitalTwd ->
        val regularAccountBalances = accounts
            .filter { it.account.type != AccountType.CREDIT_CARD }
            .map { it.currentBalance }
        val creditCardDebtTwd = cards
            .filter { it.card.cardType == CardType.CREDIT }
            .sumOf { it.usedCreditLimit }
            .coerceAtLeast(0L)
        val allocation = AssetAllocationCalculator.calculateFromPortfolio(
            regularAccountBalances = regularAccountBalances,
            creditCardDebtTwd = creditCardDebtTwd,
            stockValuations = stockPortfolio.items,
            target = target,
            newCapitalTwd = newCapitalTwd
        )
        val lockSummary = RolloverBalanceCalculator.calculateAccountLockSummary(accounts)
        allocation to lockSummary
    }

    private val chartCoreUiFlow = combine(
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
                    PieChartCalculator.buildSubcategoryDrillDownChartFromTransactions(
                        categoryId = activeDrillDown.categoryId,
                        categoryName = activeDrillDown.categoryName,
                        transactions = bundle.splitRef.monthlyTransactions,
                        categoriesById = bundle.splitRef.categoriesById,
                        subcategoriesById = bundle.splitRef.subcategoriesById
                    )
                } else {
                    PieChartCalculator.buildExpenseCategoryChartFromTransactions(
                        transactions = bundle.splitRef.monthlyTransactions,
                        categoriesById = bundle.splitRef.categoriesById
                    )
                }
            }
            ChartMode.INCOME -> {
                if (activeDrillDown != null) {
                    PieChartCalculator.buildSubcategoryDrillDownChart(
                        categoryName = activeDrillDown.categoryName,
                        subcategories = bundle.incomeDrillSubcategories,
                        emptyLabel = "尚無收入"
                    )
                } else {
                    PieChartCalculator.buildIncomeCategoryChart(bundle.incomeCategories)
                }
            }
            ChartMode.BALANCE -> PieChartCalculator.buildBalanceRatioChart(summary)
            ChartMode.ALLOCATION -> PieChartUiModel()
        }
        val validSelection = selectedSliceId?.takeIf { id ->
            mode == ChartMode.ALLOCATION || pieChart.slices.any { it.id == id }
        }
        val (activeSubTransactions, subAmountByTxId) = when {
            activeSubcategory == null || activeDrillDown == null -> emptyList<TransactionWithDetails>() to emptyMap()
            mode == ChartMode.EXPENSE -> PieChartCalculator.filterExpenseTransactionsForSubcategory(
                transactions = bundle.splitRef.monthlyTransactions,
                categoryId = activeDrillDown.categoryId,
                subcategoryId = activeSubcategory.subcategoryId
            )
            else -> bundle.incomeSubcategoryTransactions to emptyMap()
        }
        val subcategoryGroups = if (activeSubTransactions.isEmpty()) {
            emptyList()
        } else {
            groupTransactionsByDate(
                transactions = activeSubTransactions,
                amountByTransactionId = subAmountByTxId
            )
        }
        val subcategoryTotalAmount = activeSubTransactions.sumOf {
            subAmountByTxId[it.transaction.id] ?: it.transaction.amount
        }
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
    }

    val uiState: StateFlow<ChartUiState> = combine(
        chartCoreUiFlow,
        assetAllocationAndLockFlow
    ) { core, (allocation, lockSummary) ->
        val effectiveSelection = if (core.mode == ChartMode.ALLOCATION) {
            core.selectedSliceId?.takeIf { id -> allocation.pieChart.slices.any { it.id == id } }
        } else {
            core.selectedSliceId
        }
        core.copy(
            selectedSliceId = effectiveSelection,
            assetAllocation = allocation,
            accountLockSummary = lockSummary
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChartUiState()
    )

    fun updateRebalanceNewCapital(amountTwd: Long) {
        rebalanceNewCapitalFlow.value = amountTwd.coerceIn(0L, 99_999_999_999L)
    }

    fun updateAssetAllocationTarget(target: AssetAllocationTarget) {
        appContainer.setAssetAllocationTarget(target)
    }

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

    private data class SplitReferenceBundle(
        val monthlyTransactions: List<TransactionWithDetails>,
        val categoriesById: Map<Long, CategoryEntity>,
        val subcategoriesById: Map<Long, SubcategoryEntity>
    )

    private data class SubcategoryTransactionQuery(
        val yearMonth: YearMonth,
        val mode: ChartMode,
        val category: DrillDownCategory?,
        val subcategory: DrillDownSubcategory?
    )

    private data class ChartDrillDownBundle(
        val drillDown: DrillDownCategory?,
        val incomeDrillSubcategories: List<SubcategoryExpenseSummary>,
        val drillDownSubcategory: DrillDownSubcategory?,
        val incomeSubcategoryTransactions: List<TransactionWithDetails>
    )

    private data class ChartCategoryBundle(
        val splitRef: SplitReferenceBundle,
        val incomeCategories: List<CategoryExpenseSummary>,
        val drillDown: DrillDownCategory?,
        val incomeDrillSubcategories: List<SubcategoryExpenseSummary>,
        val drillDownSubcategory: DrillDownSubcategory?,
        val incomeSubcategoryTransactions: List<TransactionWithDetails>
    )

    companion object {
        internal fun groupTransactionsByDate(
            transactions: List<TransactionWithDetails>,
            today: LocalDate = DateAndCurrencyUtils.currentDate(),
            amountByTransactionId: Map<Long, Long> = emptyMap()
        ): List<SubcategoryTransactionDayGroup> {
            return transactions
                .groupBy { DateAndCurrencyUtils.timestampToLocalDate(it.transaction.timestamp) }
                .entries
                .sortedByDescending { it.key }
                .map { (date, dayTxs) ->
                    SubcategoryTransactionDayGroup(
                        date = date,
                        dateLabel = DateAndCurrencyUtils.formatDateGroupHeader(date, today),
                        totalAmount = dayTxs.sumOf { amountByTransactionId[it.transaction.id] ?: it.transaction.amount },
                        transactions = dayTxs,
                        amountByTransactionId = amountByTransactionId
                    )
                }
        }
    }
}
