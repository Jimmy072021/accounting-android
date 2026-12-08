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

    @Test
    fun dueYearMonthsForAutoPost_catchesUpMissedMonthsAndRespectsBillingDay() {
        val item = RecurringExpenseEntity(
            id = 1L,
            name = "房租",
            amount = 12_000L,
            billingDay = 10,
            accountId = 1L,
            isActive = true,
            autoRecord = true,
            lastPostedYearMonth = 202608
        )

        // 11/05 尚未到本月 10 號，應先補齊 9 月與 10 月
        assertEquals(
            listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10)),
            RecurringExpenseSchedule.dueYearMonthsForAutoPost(item, LocalDate.of(2026, 11, 5))
        )

        // 11/10 已達本月扣款日，應補齊 9、10、11 月
        assertEquals(
            listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11)),
            RecurringExpenseSchedule.dueYearMonthsForAutoPost(item, LocalDate.of(2026, 11, 10))
        )

        // 從未入帳過的新項目（lastPostedYearMonth == 0）僅入帳當月，避免回溯歷史月份
        val brandNew = item.copy(lastPostedYearMonth = 0)
        assertEquals(
            listOf(YearMonth.of(2026, 11)),
            RecurringExpenseSchedule.dueYearMonthsForAutoPost(brandNew, LocalDate.of(2026, 11, 10))
        )
        assertEquals(
            emptyList<YearMonth>(),
            RecurringExpenseSchedule.dueYearMonthsForAutoPost(brandNew, LocalDate.of(2026, 11, 5))
        )
    }
}
