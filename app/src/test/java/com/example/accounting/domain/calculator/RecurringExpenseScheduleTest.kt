package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.RecurringExpenseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class RecurringExpenseScheduleTest {

    @Test
    fun effectiveBillingDate_clampsDay31OnShortMonths() {
        assertEquals(
            LocalDate.of(2026, 2, 28),
            RecurringExpenseSchedule.effectiveBillingDate(YearMonth.of(2026, 2), 31)
        )
        assertEquals(
            LocalDate.of(2024, 2, 29),
            RecurringExpenseSchedule.effectiveBillingDate(YearMonth.of(2024, 2), 31)
        )
        assertEquals(
            LocalDate.of(2026, 4, 30),
            RecurringExpenseSchedule.effectiveBillingDate(YearMonth.of(2026, 4), 31)
        )
    }

    @Test
    fun isDueForAutoPost_respectsActiveAutoRecordAndLastPostedMonth() {
        val base = RecurringExpenseEntity(
            id = 1L,
            name = "Netflix",
            amount = 390L,
            billingDay = 10,
            accountId = 1L,
            isActive = true,
            autoRecord = true,
            lastPostedYearMonth = 0
        )

        assertFalse(RecurringExpenseSchedule.isDueForAutoPost(base, LocalDate.of(2026, 12, 9)))
        assertTrue(RecurringExpenseSchedule.isDueForAutoPost(base, LocalDate.of(2026, 12, 10)))
        assertTrue(RecurringExpenseSchedule.isDueForAutoPost(base, LocalDate.of(2026, 12, 15)))

        // 同月已入帳不可重複入帳
        val posted = base.copy(lastPostedYearMonth = 202612)
        assertFalse(RecurringExpenseSchedule.isDueForAutoPost(posted, LocalDate.of(2026, 12, 15)))
        // 下個月再次到達扣款日時可自動入帳
        assertTrue(RecurringExpenseSchedule.isDueForAutoPost(posted, LocalDate.of(2027, 1, 10)))

        // 暫停或手動模式不自動入帳
        assertFalse(RecurringExpenseSchedule.isDueForAutoPost(base.copy(isActive = false), LocalDate.of(2026, 12, 15)))
        assertFalse(RecurringExpenseSchedule.isDueForAutoPost(base.copy(autoRecord = false), LocalDate.of(2026, 12, 15)))
    }

    @Test
    fun summarize_calculatesMonthlyAndAnnualTotalsForActiveItemsOnly() {
        val items = listOf(
            RecurringExpenseEntity(
                id = 1L,
                name = "Netflix",
                amount = 390L,
                billingDay = 5,
                accountId = 1L,
                isActive = true,
                lastPostedYearMonth = 202612
            ),
            RecurringExpenseEntity(
                id = 2L,
                name = "Spotify",
                amount = 149L,
                billingDay = 20,
                accountId = 1L,
                isActive = true,
                lastPostedYearMonth = 202611
            ),
            RecurringExpenseEntity(
                id = 3L,
                name = "已暫停訂閱",
                amount = 999L,
                billingDay = 15,
                accountId = 1L,
                isActive = false,
                lastPostedYearMonth = 0
            )
        )

        val summary = RecurringExpenseSchedule.summarize(items, LocalDate.of(2026, 12, 7))
        assertEquals(2, summary.activeCount)
        assertEquals(3, summary.totalCount)
        assertEquals(539L, summary.monthlyTotal)
        assertEquals(539L * 12L, summary.annualTotal)
        assertEquals(1, summary.postedThisMonthCount)
    }
}
