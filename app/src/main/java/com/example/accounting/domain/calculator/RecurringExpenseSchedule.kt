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

    /**
     * 取得指定月份的實際扣款日期（若設定 31 日而當月僅 28/30 天，則自動取該月最後一天）。
     */
    fun effectiveBillingDate(yearMonth: YearMonth, billingDay: Int): LocalDate {
        val clampedDay = billingDay.coerceIn(1, yearMonth.lengthOfMonth())
        return yearMonth.atDay(clampedDay)
    }

    /**
     * 判斷此固定開支在 [today] 當月是否已達扣款日且尚未自動入帳。
     */
    fun isDueForAutoPost(item: RecurringExpenseEntity, today: LocalDate): Boolean {
        if (!item.isActive || !item.autoRecord) return false
        val currentYm = YearMonth.from(today)
        if (item.lastPostedYearMonth >= currentYm.toYearMonthInt()) return false
        val dueDate = effectiveBillingDate(currentYm, item.billingDay)
        return !today.isBefore(dueDate)
    }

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
