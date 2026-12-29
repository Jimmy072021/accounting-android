package com.example.accounting.domain.calculator

import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.data.local.entity.TransactionSplitEntity
import com.example.accounting.data.local.model.TransactionWithDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitTransactionPieChartTest {

    private val account = AccountEntity(id = 1L, name = "現金", type = AccountType.CASH)
    private val catDining = CategoryEntity(id = 10L, name = "餐飲", type = CategoryType.EXPENSE, iconKey = "restaurant", colorHex = 0xFF8A9A86)
    private val catShopping = CategoryEntity(id = 20L, name = "日用品", type = CategoryType.EXPENSE, iconKey = "shopping_bag", colorHex = 0xFFC49A76)
    private val catTransport = CategoryEntity(id = 30L, name = "交通", type = CategoryType.EXPENSE, iconKey = "directions_bus", colorHex = 0xFF7B92A4)

    private val subDinner = SubcategoryEntity(id = 101L, categoryId = 10L, name = "聚餐")
    private val subDrinks = SubcategoryEntity(id = 102L, categoryId = 10L, name = "飲料")
    private val subTissue = SubcategoryEntity(id = 201L, categoryId = 20L, name = "衛生紙")

    private val categoriesById = mapOf(
        catDining.id to catDining,
        catShopping.id to catShopping,
        catTransport.id to catTransport
    )
    private val subcategoriesById = mapOf(
        subDinner.id to subDinner,
        subDrinks.id to subDrinks,
        subTissue.id to subTissue
    )

    @Test
    fun splitExpense_distributesAcrossCategoriesAndExcludesReimbursableByDefault() {
        // 一筆 2,000 大賣場＋聚餐採買：
        // - 500 餐飲（聚餐，個人）
        // - 300 日用品（衛生紙，個人）
        // - 1,200 餐飲（幫室友代墊，應收代墊款）
        val splitParent = TransactionEntity(
            id = 1L,
            type = TransactionType.EXPENSE,
            amount = 2_000L,
            accountId = account.id,
            categoryId = catDining.id,
            timestamp = 1_700_000_000_000L,
            yearMonth = 202612,
            note = "聚餐與採買"
        )
        val splits = listOf(
            TransactionSplitEntity(
                id = 11L,
                parentTransactionId = 1L,
                categoryId = catDining.id,
                subcategoryId = subDinner.id,
                amount = 500L,
                isReimbursable = false,
                sortOrder = 0
            ),
            TransactionSplitEntity(
                id = 12L,
                parentTransactionId = 1L,
                categoryId = catShopping.id,
                subcategoryId = subTissue.id,
                amount = 300L,
                isReimbursable = false,
                sortOrder = 1
            ),
            TransactionSplitEntity(
                id = 13L,
                parentTransactionId = 1L,
                categoryId = catDining.id,
                subcategoryId = subDinner.id,
                amount = 1_200L,
                isReimbursable = true,
                counterpartyName = "室友",
                sortOrder = 2
            )
        )
        val regularTx = TransactionEntity(
            id = 2L,
            type = TransactionType.EXPENSE,
            amount = 200L,
            accountId = account.id,
            categoryId = catTransport.id,
            timestamp = 1_700_000_100_000L,
            yearMonth = 202612,
            note = "捷運"
        )

        val items = listOf(
            TransactionWithDetails(
                transaction = splitParent,
                account = account,
                toAccount = null,
                category = catDining,
                splits = splits
            ),
            TransactionWithDetails(
                transaction = regularTx,
                account = account,
                toAccount = null,
                category = catTransport
            )
        )

        // 預設排除代墊：總支出應為 500 + 300 + 200 = 1,000
        val chart = PieChartCalculator.buildExpenseCategoryChartFromTransactions(
            transactions = items,
            categoriesById = categoriesById,
            excludeReimbursable = true
        )
        assertFalse(chart.isEmpty)
        assertEquals(1_000L, chart.centerAmount)
        assertEquals(3, chart.slices.size)
        assertEquals(500L, chart.slices.first { it.drillDownCategoryId == catDining.id }.amount)
        assertEquals(300L, chart.slices.first { it.drillDownCategoryId == catShopping.id }.amount)
        assertEquals(200L, chart.slices.first { it.drillDownCategoryId == catTransport.id }.amount)
        assertEquals(100.0, chart.slices.sumOf { it.percentage }, 0.001)

        // 若不排除代墊：總額應等於全部母筆總和 2,200
        val chartIncludingReimbursable = PieChartCalculator.buildExpenseCategoryChartFromTransactions(
            transactions = items,
            categoriesById = categoriesById,
            excludeReimbursable = false
        )
        assertEquals(2_200L, chartIncludingReimbursable.centerAmount)
        assertEquals(1_700L, chartIncludingReimbursable.slices.first { it.drillDownCategoryId == catDining.id }.amount)
    }

    @Test
    fun splitExpense_subcategoryDrillDownAndFilterReturnCorrectSplitContribution() {
        val parent = TransactionEntity(
            id = 5L,
            type = TransactionType.EXPENSE,
            amount = 900L,
            accountId = account.id,
            categoryId = catDining.id,
            timestamp = 1_700_000_000_000L,
            yearMonth = 202612,
            note = "週末吃喝"
        )
        val splits = listOf(
            TransactionSplitEntity(
                id = 51L,
                parentTransactionId = 5L,
                categoryId = catDining.id,
                subcategoryId = subDinner.id,
                amount = 450L,
                isReimbursable = false,
                sortOrder = 0
            ),
            TransactionSplitEntity(
                id = 52L,
                parentTransactionId = 5L,
                categoryId = catDining.id,
                subcategoryId = subDrinks.id,
                amount = 150L,
                isReimbursable = false,
                sortOrder = 1
            ),
            TransactionSplitEntity(
                id = 53L,
                parentTransactionId = 5L,
                categoryId = catDining.id,
                subcategoryId = subDrinks.id,
                amount = 300L,
                isReimbursable = true,
                counterpartyName = "同事",
                sortOrder = 2
            )
        )
        val list = listOf(
            TransactionWithDetails(
                transaction = parent,
                account = account,
                toAccount = null,
                category = catDining,
                splits = splits
            )
        )

        val drillDown = PieChartCalculator.buildSubcategoryDrillDownChartFromTransactions(
            categoryName = catDining.name,
            categoryId = catDining.id,
            transactions = list,
            categoriesById = categoriesById,
            subcategoriesById = subcategoriesById,
            excludeReimbursable = true
        )
        assertEquals(600L, drillDown.centerAmount)
        assertEquals(2, drillDown.slices.size)
        assertEquals(450L, drillDown.slices.first { it.drillDownSubcategoryId == subDinner.id }.amount)
        assertEquals(150L, drillDown.slices.first { it.drillDownSubcategoryId == subDrinks.id }.amount)

        // 篩選飲料小分類時，回傳的仍是完整母筆 TransactionWithDetails（amount = 900），但覆寫顯示金額為 150（排除代墊 300）
        val filtered = PieChartCalculator.filterExpenseTransactionsForSubcategory(
            transactions = list,
            categoryId = catDining.id,
            subcategoryId = subDrinks.id,
            excludeReimbursable = true
        )
        val matchedTxs = filtered.first
        val amountOverrides = filtered.second
        assertEquals(1, matchedTxs.size)
        assertEquals(900L, matchedTxs.single().transaction.amount)
        assertEquals(150L, amountOverrides[5L])
    }

    @Test
    fun allReimbursableSplit_producesEmptyPersonalExpenseChart() {
        val parent = TransactionEntity(
            id = 9L,
            type = TransactionType.EXPENSE,
            amount = 1_500L,
            accountId = account.id,
            categoryId = catDining.id,
            timestamp = 1_700_000_000_000L,
            yearMonth = 202612,
            note = "全額代墊機票"
        )
        val items = listOf(
            TransactionWithDetails(
                transaction = parent,
                account = account,
                toAccount = null,
                category = catDining,
                splits = listOf(
                    TransactionSplitEntity(
                        id = 91L,
                        parentTransactionId = 9L,
                        categoryId = catDining.id,
                        amount = 1_500L,
                        isReimbursable = true,
                        counterpartyName = "朋友"
                    )
                )
            )
        )

        val chart = PieChartCalculator.buildExpenseCategoryChartFromTransactions(
            transactions = items,
            categoriesById = categoriesById,
            excludeReimbursable = true
        )
        assertTrue(chart.isEmpty)
        assertEquals(0L, chart.centerAmount)
    }
}
