package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.SubcategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubcategoryAutoClassifierTest {

    private val diningSubcategories = listOf(
        SubcategoryEntity(id = 1L, categoryId = 1L, name = "早餐", sortOrder = 0),
        SubcategoryEntity(id = 2L, categoryId = 1L, name = "午餐", sortOrder = 1),
        SubcategoryEntity(id = 3L, categoryId = 1L, name = "晚餐", sortOrder = 2),
        SubcategoryEntity(id = 4L, categoryId = 1L, name = "飲料/點心", sortOrder = 3),
        SubcategoryEntity(id = 5L, categoryId = 1L, name = "宵夜", sortOrder = 4),
        SubcategoryEntity(id = 6L, categoryId = 1L, name = "聚餐", sortOrder = 5)
    )

    @Test
    fun matchesDirectMealWordsInNotes() {
        assertEquals(
            "早餐",
            SubcategoryAutoClassifier.matchFromNote("早餐 漢堡", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "午餐",
            SubcategoryAutoClassifier.matchFromNote("公司附近午餐麵店", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "晚餐",
            SubcategoryAutoClassifier.matchFromNote("和朋友吃晚餐", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "宵夜",
            SubcategoryAutoClassifier.matchFromNote("半夜買宵夜", diningSubcategories)?.subcategory?.name
        )
    }

    @Test
    fun matchesEverydayTaiwanFoodKeywordsWhenMealWordAbsent() {
        assertEquals(
            "早餐",
            SubcategoryAutoClassifier.matchFromNote("起司蛋餅配冰豆漿", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "午餐",
            SubcategoryAutoClassifier.matchFromNote("雞腿便當", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "飲料/點心",
            SubcategoryAutoClassifier.matchFromNote("50嵐四季春珍奶", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "飲料/點心",
            SubcategoryAutoClassifier.matchFromNote("星巴克冰美式", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "宵夜",
            SubcategoryAutoClassifier.matchFromNote("巷口鹹酥雞跟滷味", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "聚餐",
            SubcategoryAutoClassifier.matchFromNote("部門火鍋聚會", diningSubcategories)?.subcategory?.name
        )
    }

    @Test
    fun prefersLongestDirectCustomSubcategoryMatch() {
        val withCustom = diningSubcategories + SubcategoryEntity(
            id = 7L,
            categoryId = 1L,
            name = "早午餐",
            sortOrder = 6
        )
        assertEquals(
            "早午餐",
            SubcategoryAutoClassifier.matchFromNote("週末早午餐", withCustom)?.subcategory?.name
        )
    }

    @Test
    fun matchesSlashSeparatedTokens() {
        assertEquals(
            "飲料/點心",
            SubcategoryAutoClassifier.matchFromNote("買飲料", diningSubcategories)?.subcategory?.name
        )
        assertEquals(
            "飲料/點心",
            SubcategoryAutoClassifier.matchFromNote("下午買點心", diningSubcategories)?.subcategory?.name
        )
    }

    @Test
    fun returnsNullForBlankOrUnmatchedNote() {
        assertNull(SubcategoryAutoClassifier.matchFromNote("", diningSubcategories))
        assertNull(SubcategoryAutoClassifier.matchFromNote("   ", diningSubcategories))
        assertNull(SubcategoryAutoClassifier.matchFromNote("雜項測試", diningSubcategories))
    }
}
