package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class RecurringExpenseSummary(
    val activeCount: Int = 0,
    val totalCount: Int = 0,
    val monthlyTotal: Long = 0L,
    val annualTotal: Long = 0L,
    val postedThisMonthCount: Int = 0
)

/**
 * 固定開支 / 訂閱費排程與統計計算器（純 Kotlin，便於單元測試）。
 */
object RecurringExpenseSchedule {

    private const val MAX_CATCH_UP_MONTHS = 24

    /**
     * 取得指定月份的實際扣款日期（若設定 31 日而當月僅 28/30 天，則自動取該月最後一天）。
     */
    fun effectiveBillingDate(yearMonth: YearMonth, billingDay: Int): LocalDate {
        val clampedDay = billingDay.coerceIn(1, yearMonth.lengthOfMonth())
        return yearMonth.atDay(clampedDay)
    }

    /**
     * 列出截至 [today] 止所有到期且尚未入帳的月份（含先前錯過的月份，由舊至新排序）。
     * 若從未入帳（lastPostedYearMonth <= 0），僅檢查當月避免歷史回溯。
     */
    fun dueYearMonthsForAutoPost(item: RecurringExpenseEntity, today: LocalDate): List<YearMonth> {
        if (!item.isActive || !item.autoRecord) return emptyList()
        val currentYm = YearMonth.from(today)
        val currentYmInt = currentYm.toYearMonthInt()
        if (item.lastPostedYearMonth >= currentYmInt) return emptyList()

        if (item.lastPostedYearMonth <= 0) {
            val dueDate = effectiveBillingDate(currentYm, item.billingDay)
            return if (!today.isBefore(dueDate)) listOf(currentYm) else emptyList()
        }

        val lastYear = item.lastPostedYearMonth / 100
        val lastMonth = item.lastPostedYearMonth % 100
        if (lastYear !in 1970..2100 || lastMonth !in 1..12) {
            val dueDate = effectiveBillingDate(currentYm, item.billingDay)
            return if (!today.isBefore(dueDate)) listOf(currentYm) else emptyList()
        }

        val earliestAllowed = currentYm.minusMonths((MAX_CATCH_UP_MONTHS - 1).toLong())
        var cursor = YearMonth.of(lastYear, lastMonth).plusMonths(1)
        if (cursor.isBefore(earliestAllowed)) {
            cursor = earliestAllowed
        }

        val dueMonths = mutableListOf<YearMonth>()
        while (!cursor.isAfter(currentYm)) {
            val dueDate = effectiveBillingDate(cursor, item.billingDay)
            if (!today.isBefore(dueDate)) {
                dueMonths.add(cursor)
            }
            cursor = cursor.plusMonths(1)
        }
        return dueMonths
    }

    /**
     * 判斷此固定開支截至 [today] 是否有任何到期且尚未自動入帳的月份。
     */
    fun isDueForAutoPost(item: RecurringExpenseEntity, today: LocalDate): Boolean =
        dueYearMonthsForAutoPost(item, today).isNotEmpty()

    /**
     * 計算距離下次扣款還有幾天（若本月已入帳或今日已過扣款日，則計算下個月扣款日）。
     */
    fun daysUntilNextBilling(item: RecurringExpenseEntity, today: LocalDate): Long {
        val currentYm = YearMonth.from(today)
        val currentYmInt = currentYm.toYearMonthInt()
        val thisMonthDate = effectiveBillingDate(currentYm, item.billingDay)
        val nextDate = if (item.lastPostedYearMonth >= currentYmInt || today.isAfter(thisMonthDate)) {
            effectiveBillingDate(currentYm.plusMonths(1), item.billingDay)
        } else {
            thisMonthDate
        }
        return ChronoUnit.DAYS.between(today, nextDate).coerceAtLeast(0L)
    }

    fun summarize(items: List<RecurringExpenseEntity>, today: LocalDate): RecurringExpenseSummary {
        val currentYmInt = YearMonth.from(today).toYearMonthInt()
        val activeItems = items.filter { it.isActive }
        val monthly = activeItems.sumOf { it.amount }
        val postedCount = activeItems.count { it.lastPostedYearMonth >= currentYmInt }
        return RecurringExpenseSummary(
            activeCount = activeItems.size,
            totalCount = items.size,
            monthlyTotal = monthly,
            annualTotal = monthly * 12L,
            postedThisMonthCount = postedCount
        )
    }
}
