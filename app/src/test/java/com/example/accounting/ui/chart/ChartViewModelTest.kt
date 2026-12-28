package com.example.accounting.ui.chart

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.AppContainer
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ChartViewModelTest {

    private lateinit var database: AccountingDatabase
    private lateinit var appContainer: AppContainer
    private lateinit var viewModel: ChartViewModel

    private var cashAccountId: Long = 0L
    private var foodCategoryId: Long = 0L
    private var lunchSubId: Long = 0L
    private var dinnerSubId: Long = 0L
    private var jobCategoryId: Long = 0L
    private var tutorSubId: Long = 0L

    private val targetMonth = YearMonth.of(2026, 11)

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val app = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(app, AccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        cashAccountId = database.accountDao().insert(
            AccountEntity(
                name = "現金",
                type = AccountType.CASH,
                initialBalance = 10_000L,
                iconKey = "payments",
                colorHex = 0xFF8A9A86,
                sortOrder = 0
            )
        )
        foodCategoryId = database.categoryDao().insert(
            CategoryEntity(
                name = "餐飲",
                type = CategoryType.EXPENSE,
                iconKey = "restaurant",
                colorHex = 0xFF8A9A86,
                sortOrder = 0
            )
        )
        lunchSubId = database.subcategoryDao().insert(
            SubcategoryEntity(categoryId = foodCategoryId, name = "午餐", sortOrder = 0)
        )
        dinnerSubId = database.subcategoryDao().insert(
            SubcategoryEntity(categoryId = foodCategoryId, name = "晚餐", sortOrder = 1)
        )
        jobCategoryId = database.categoryDao().insert(
            CategoryEntity(
                name = "打工",
                type = CategoryType.INCOME,
                iconKey = "work",
                colorHex = 0xFF67896B,
                sortOrder = 0
            )
        )
        tutorSubId = database.subcategoryDao().insert(
            SubcategoryEntity(categoryId = jobCategoryId, name = "家教", sortOrder = 0)
        )

        val ymInt = targetMonth.toYearMonthInt()
        val prevYmInt = targetMonth.minusMonths(1).toYearMonthInt()

        database.transactionDao().insertAll(
            listOf(
                // 目標月份 - 午餐（3 筆分布在 2 天）
                TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = 150L,
                    accountId = cashAccountId,
                    categoryId = foodCategoryId,
                    subcategoryId = lunchSubId,
                    timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 5)),
                    yearMonth = ymInt,
                    note = "牛肉麵"
                ),
                TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = 120L,
                    accountId = cashAccountId,
                    categoryId = foodCategoryId,
                    subcategoryId = lunchSubId,
                    timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 18)),
                    yearMonth = ymInt,
                    note = "便當"
                ),
                TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = 65L,
                    accountId = cashAccountId,
                    categoryId = foodCategoryId,
                    subcategoryId = lunchSubId,
                    timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 18)) + 60_000L,
                    yearMonth = ymInt,
                    note = "手搖飲"
                ),
                // 目標月份 - 晚餐（不應出現在午餐清單）
                TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = 320L,
                    accountId = cashAccountId,
                    categoryId = foodCategoryId,
                    subcategoryId = dinnerSubId,
                    timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 18)),
                    yearMonth = ymInt,
                    note = "拉麵"
                ),
                // 目標月份 - 未指定小分類（一般餐飲）
                TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = 90L,
                    accountId = cashAccountId,
                    categoryId = foodCategoryId,
                    subcategoryId = null,
                    timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 9)),
                    yearMonth = ymInt,
                    note = "零食"
                ),
                // 上個月 - 午餐（不應出現在 11 月清單）
                TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = 200L,
                    accountId = cashAccountId,
                    categoryId = foodCategoryId,
                    subcategoryId = lunchSubId,
                    timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 10, 20)),
                    yearMonth = prevYmInt,
                    note = "上月午餐"
                ),
                // 目標月份 - 收入小分類（家教）
                TransactionEntity(
                    type = TransactionType.INCOME,
                    amount = 2_400L,
                    accountId = cashAccountId,
                    categoryId = jobCategoryId,
                    subcategoryId = tutorSubId,
                    timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 14)),
                    yearMonth = ymInt,
                    note = "數學家教"
                )
            )
        )

        appContainer = AppContainer(app, databaseOverride = database)
        appContainer.selectYearMonth(targetMonth)
        viewModel = ChartViewModel(appContainer)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun expenseSubcategoryDrillDown_returnsAllMonthlyTransactionsGroupedByDateDescending() = runBlocking {
        viewModel.openCategoryDrillDown(foodCategoryId, "餐飲", 0xFF8A9A86)
        viewModel.openSubcategoryDrillDown(lunchSubId, "午餐", 0xFF8A9A86)

        val state = withTimeout(5_000L) {
            viewModel.uiState.first {
                it.drillDownSubcategory?.subcategoryId == lunchSubId &&
                    it.subcategoryTransactions.size == 3
            }
        }

        assertEquals(335L, state.subcategoryTotalAmount)
        assertEquals(2, state.subcategoryTransactionGroups.size)

        // 第一組應為較新的 11 月 18 日（2 筆，合計 185）
        val nov18Group = state.subcategoryTransactionGroups[0]
        assertEquals(LocalDate.of(2026, 11, 18), nov18Group.date)
        assertTrue(nov18Group.dateLabel.contains("11月18日"))
        assertEquals(185L, nov18Group.totalAmount)
        assertEquals(listOf("手搖飲", "便當"), nov18Group.transactions.map { it.transaction.note })

        // 第二組應為 11 月 5 日（1 筆，150）
        val nov5Group = state.subcategoryTransactionGroups[1]
        assertEquals(LocalDate.of(2026, 11, 5), nov5Group.date)
        assertTrue(nov5Group.dateLabel.contains("11月5日"))
        assertEquals(150L, nov5Group.totalAmount)
        assertEquals(listOf("牛肉麵"), nov5Group.transactions.map { it.transaction.note })

        // 返回小分類層應保留大分類狀態並清空小分類交易清單
        viewModel.closeSubcategoryDrillDown()
        val backToSubLevel = withTimeout(5_000L) {
            viewModel.uiState.first { it.drillDownSubcategory == null }
        }
        assertNotNull(backToSubLevel.drillDownCategory)
        assertEquals(foodCategoryId, backToSubLevel.drillDownCategory?.categoryId)
        assertTrue(backToSubLevel.subcategoryTransactions.isEmpty())
    }

    @Test
    fun uncategorizedSubcategoryDrillDown_matchesNullSubcategoryTransactionsOnly() = runBlocking {
        viewModel.openCategoryDrillDown(foodCategoryId, "餐飲", 0xFF8A9A86)
        viewModel.openSubcategoryDrillDown(-1L, "一般餐飲", 0xFF8A9A86)

        val state = withTimeout(5_000L) {
            viewModel.uiState.first {
                it.drillDownSubcategory?.subcategoryId == -1L &&
                    it.subcategoryTransactions.size == 1
            }
        }

        assertEquals(90L, state.subcategoryTotalAmount)
        assertEquals("零食", state.subcategoryTransactions.first().transaction.note)
        assertEquals(LocalDate.of(2026, 11, 9), state.subcategoryTransactionGroups.first().date)
    }

    @Test
    fun incomeSubcategoryDrillDown_returnsIncomeTransactionsAndResetsOnModeChange() = runBlocking {
        viewModel.selectMode(ChartMode.INCOME)
        viewModel.openCategoryDrillDown(jobCategoryId, "打工", 0xFF67896B)
        viewModel.openSubcategoryDrillDown(tutorSubId, "家教", 0xFF67896B)

        val state = withTimeout(5_000L) {
            viewModel.uiState.first {
                it.mode == ChartMode.INCOME &&
                    it.drillDownSubcategory?.subcategoryId == tutorSubId &&
                    it.subcategoryTransactions.size == 1
            }
        }

        assertEquals(2_400L, state.subcategoryTotalAmount)
        assertEquals("數學家教", state.subcategoryTransactions.first().transaction.note)
        assertEquals(LocalDate.of(2026, 11, 14), state.subcategoryTransactionGroups.first().date)

        // 切換模式後應清除大分類與小分類下鑽
        viewModel.selectMode(ChartMode.BALANCE)
        val balanceState = withTimeout(5_000L) {
            viewModel.uiState.first { it.mode == ChartMode.BALANCE }
        }
        assertNull(balanceState.drillDownCategory)
        assertNull(balanceState.drillDownSubcategory)
        assertTrue(balanceState.subcategoryTransactions.isEmpty())
    }
}
