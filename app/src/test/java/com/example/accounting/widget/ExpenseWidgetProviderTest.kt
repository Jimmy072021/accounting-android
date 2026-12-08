package com.example.accounting.widget

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * B2 + S8：驗證桌面小工具一般顯示與隱私遮罩（隱藏金額）格式化。
 */
class ExpenseWidgetProviderTest {

    @Test
    fun formatWidgetAmount_masksBothFullAndCompactWhenHidden() {
        assertEquals(
            "NT$ ••••",
            ExpenseWidgetProvider.formatWidgetAmount(amount = 12_500L, hideAmounts = true, compact = false)
        )
        assertEquals(
            "••••",
            ExpenseWidgetProvider.formatWidgetAmount(amount = 12_500L, hideAmounts = true, compact = true)
        )
        assertEquals(
            "••••",
            ExpenseWidgetProvider.formatWidgetAmount(amount = -3_200L, hideAmounts = true, compact = true)
        )
    }

    @Test
    fun formatWidgetAmount_showsCurrencyAndSignWhenVisible() {
        assertEquals(
            "NT$ 12,500",
            ExpenseWidgetProvider.formatWidgetAmount(amount = 12_500L, hideAmounts = false, compact = false)
        )
        assertEquals(
            "$12,500",
            ExpenseWidgetProvider.formatWidgetAmount(amount = 12_500L, hideAmounts = false, compact = true)
        )
        assertEquals(
            "-$3,200",
            ExpenseWidgetProvider.formatWidgetAmount(amount = -3_200L, hideAmounts = false, compact = true)
        )
    }
}
