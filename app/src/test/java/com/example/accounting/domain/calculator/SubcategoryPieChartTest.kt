package com.example.accounting.domain.calculator

import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.SubcategoryExpenseSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubcategoryPieChartTest {

    @Test
    fun expenseCategoryChart_attachesDrillDownCategoryIdAndSortsDescending() {
        val categories = listOf(
            CategoryExpenseSummary(2L, "交通", "commute", 0xFF7B92A4, 800L),
            CategoryExpenseSummary(1L, "餐飲", "restaurant", 0xFF8A9A86, 3_200L)
        )

        val chart = PieChartCalculator.buildExpenseCategoryChart(categories)
        assertFalse(chart.isEmpty)
        assertEquals(2, chart.slices.size)
        assertEquals("餐飲", chart.slices[0].label)
        assertEquals(1L, chart.slices[0].drillDownCategoryId)
        assertEquals("交通", chart.slices[1].label)
        assertEquals(2L, chart.slices[1].drillDownCategoryId)
        assertEquals(100.0, chart.slices.sumOf { it.percentage }, 0.001)
    }

    @Test
    fun subcategoryDrillDownChart_ranksMealsAndAssignsDistinctColors() {
        val mealSubs = listOf(
            SubcategoryExpenseSummary(1L, "餐飲", 10L, "早餐", "restaurant", 0xFF8A9A86, 650L),
            SubcategoryExpenseSummary(1L, "餐飲", 11L, "午餐", "restaurant", 0xFF8A9A86, 1_800L),
            SubcategoryExpenseSummary(1L, "餐飲", 12L, "晚餐", "restaurant", 0xFF8A9A86, 2_150L),
            SubcategoryExpenseSummary(1L, "餐飲", -1L, "一般餐飲", "restaurant", 0xFF8A9A86, 400L)
        )

        val chart = PieChartCalculator.buildSubcategoryDrillDownChart("餐飲", mealSubs)
        assertFalse(chart.isEmpty)
        assertEquals("餐飲總計", chart.centerTitle)
        assertEquals(5_000L, chart.centerAmount)
        assertEquals(listOf("晚餐", "午餐", "早餐", "一般餐飲"), chart.slices.map { it.label })
        assertEquals(listOf(12L, 11L, 10L, -1L), chart.slices.map { it.drillDownSubcategoryId })
        assertEquals(listOf(1L, 1L, 1L, 1L), chart.slices.map { it.drillDownCategoryId })
        assertEquals("未指定小分類", chart.slices.last().subtitle)
        assertEquals(100.0, chart.slices.sumOf { it.percentage }, 0.001)
        assertEquals(360f, chart.slices.sumOf { it.sweepAngle.toDouble() }.toFloat(), 0.01f)
        assertNotEquals(chart.slices[0].colorHex, chart.slices[1].colorHex)
    }

    @Test
    fun allSubcategoryRankingChart_highlightsHighestSpendingSubcategoryAcrossCategories() {
        val allSubs = listOf(
            SubcategoryExpenseSummary(1L, "餐飲", 10L, "早餐", "restaurant", 0xFF8A9A86, 700L),
            SubcategoryExpenseSummary(2L, "交通", 20L, "捷運/公車", "commute", 0xFF7B92A4, 1_200L),
            SubcategoryExpenseSummary(1L, "餐飲", 12L, "晚餐", "restaurant", 0xFF8A9A86, 2_400L),
            SubcategoryExpenseSummary(3L, "日用品", -3L, "日用品", "shopping_bag", 0xFFC49A76, 500L)
        )

        val chart = PieChartCalculator.buildAllSubcategoryRankingChart(allSubs)
        assertFalse(chart.isEmpty)
        assertEquals(4_800L, chart.centerAmount)
        assertEquals("晚餐", chart.slices[0].label)
        assertEquals("餐飲", chart.slices[0].subtitle)
        assertEquals("捷運/公車", chart.slices[1].label)
        assertEquals("交通", chart.slices[1].subtitle)
        assertEquals("日用品 · 未細分", chart.slices.last().subtitle)
        assertEquals(100.0, chart.slices.sumOf { it.percentage }, 0.001)
    }

    @Test
    fun incomeCategoryChart_sortsDescendingAttachesDrillDownIdAndComputesTotalIncome() {
        val incomes = listOf(
            CategoryExpenseSummary(8L, "打工", "work", 0xFFB59E7A, 4_500L),
            CategoryExpenseSummary(7L, "生活費", "volunteer_activism", 0xFF6E8B74, 10_000L)
        )
        val chart = PieChartCalculator.buildIncomeCategoryChart(incomes)
        assertFalse(chart.isEmpty)
        assertEquals("本月總收入", chart.centerTitle)
        assertEquals(14_500L, chart.centerAmount)
        assertEquals(listOf("生活費", "打工"), chart.slices.map { it.label })
        assertEquals(listOf(7L, 8L), chart.slices.map { it.drillDownCategoryId })
        assertEquals(100.0, chart.slices.sumOf { it.percentage }, 0.001)
    }

    @Test
    fun incomeSubcategoryDrillDownChart_ranksSubcategoriesAndUsesIncomeEmptyLabel() {
        val incomeSubs = listOf(
            SubcategoryExpenseSummary(8L, "打工", 30L, "家教", "work", 0xFFB59E7A, 3_000L),
            SubcategoryExpenseSummary(8L, "打工", 31L, "工讀", "work", 0xFFB59E7A, 6_000L),
            SubcategoryExpenseSummary(8L, "打工", -1L, "一般打工", "work", 0xFFB59E7A, 1_000L)
        )
        val chart = PieChartCalculator.buildSubcategoryDrillDownChart(
            categoryName = "打工",
            subcategories = incomeSubs,
            emptyLabel = "尚無收入"
        )
        assertFalse(chart.isEmpty)
        assertEquals("打工總計", chart.centerTitle)
        assertEquals(10_000L, chart.centerAmount)
        assertEquals(listOf("工讀", "家教", "一般打工"), chart.slices.map { it.label })
        assertEquals("未指定小分類", chart.slices.last().subtitle)
        assertEquals(100.0, chart.slices.sumOf { it.percentage }, 0.001)

        val emptyIncomeDrill = PieChartCalculator.buildSubcategoryDrillDownChart(
            categoryName = "打工",
            subcategories = emptyList(),
            emptyLabel = "尚無收入"
        )
        assertTrue(emptyIncomeDrill.isEmpty)
        assertEquals("打工尚無收入", emptyIncomeDrill.centerTitle)
    }

    @Test
    fun subcategoryCharts_whenEmpty_returnEmptyModel() {
        assertTrue(PieChartCalculator.buildSubcategoryDrillDownChart("餐飲", emptyList()).isEmpty)
        assertTrue(PieChartCalculator.buildAllSubcategoryRankingChart(emptyList()).isEmpty)
        assertTrue(PieChartCalculator.buildIncomeCategoryChart(emptyList()).isEmpty)
    }
}
