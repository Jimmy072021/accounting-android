package com.example.accounting.domain.calculator

import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.MonthlyAggregate
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToLong

data class AccountLockBalanceSummary(
    val unlockedBalance: Long = 0L,
    val lockedBalance: Long = 0L,
    val unlockedAccountCount: Int = 0,
    val lockedAccountCount: Int = 0
) {
    val hasLockedAccounts: Boolean
        get() = lockedAccountCount > 0
}

data class MonthlyBalanceSummary(
    val carryOverBalance: Long = 0L,        // 上月滾存結餘 C_{M-1}
    val totalIncome: Long = 0L,             // 本月總收入 I_M
    val livingAllowanceIncome: Long = 0L,   // 本月生活費收入 I_{M,生活費}
    val otherIncome: Long = 0L,             // 本月其他收入（如打工、其他）
    val totalExpense: Long = 0L,            // 本月總支出 E_M
    val monthlyNet: Long = 0L,              // 當月淨收支 N_M = I_M - E_M
    val availableFunds: Long = 0L,          // 本月可用總資金 A_M = C_{M-1} + I_M
    val cumulativeBalance: Long = 0L,       // 本月累積可用結餘 B_M = C_{M-1} + I_M - E_M
    val spentProgress: Float = 0f,          // 支出進度條比例 [0f, 1f]
    val isOverdraft: Boolean = false,       // 是否透支 (B_M < 0)
    val overdraftAmount: Long = 0L,         // 透支金額 |B_M| (未透支為 0)
    val lockedBalance: Long = 0L,           // 本月累積可用結餘中目前位於已鎖定帳戶的金額 [0, max(0, B_M)]
    val spendableBalance: Long = 0L         // 本月累積可用結餘中可動用金額 = B_M - lockedBalance
) {
    val hasLockedBalance: Boolean
        get() = lockedBalance > 0L
}

data class DailyExpenseSummary(
    val totalExpense: Long = 0L,
    val dailyAverage: Long = 0L,            // 平均每日花費（當月依已過天數，非當月依全月天數）
    val fullMonthAverage: Long = 0L,        // 依全月總天數均攤的每日花費
    val effectiveDays: Int = 1,             // 實際作為分母的天數
    val daysInMonth: Int = 30,              // 該月總天數
    val isCurrentMonth: Boolean = false     // 是否為進行中的當月
)

object RolloverBalanceCalculator {

    /**
     * 統計非信用卡常規帳戶（現金／銀行／電子錢包）的「總可動用」與「已鎖定」餘額。
     */
    fun calculateAccountLockSummary(
        accounts: List<AccountWithBalance>
    ): AccountLockBalanceSummary {
        val regularAccounts = accounts.filter { it.account.type != AccountType.CREDIT_CARD }
        val locked = regularAccounts.filter { it.account.isLocked }
        val unlocked = regularAccounts.filterNot { it.account.isLocked }
        return AccountLockBalanceSummary(
            unlockedBalance = unlocked.sumOf { it.currentBalance },
            lockedBalance = locked.sumOf { it.currentBalance },
            unlockedAccountCount = unlocked.size,
            lockedAccountCount = locked.size
        )
    }

    fun calculate(
        carryOverBalance: Long,
        monthlyAggregate: MonthlyAggregate,
        lockedNetFlow: Long = 0L
    ): MonthlyBalanceSummary {
        val totalIncome = monthlyAggregate.totalIncome
        val totalExpense = monthlyAggregate.totalExpense
        val monthlyNet = totalIncome - totalExpense
        val availableFunds = carryOverBalance + totalIncome
        val cumulativeBalance = availableFunds - totalExpense
        val isOverdraft = cumulativeBalance < 0L
        val overdraftAmount = if (isOverdraft) abs(cumulativeBalance) else 0L

        val lockedBalance = if (cumulativeBalance > 0L) {
            lockedNetFlow.coerceIn(0L, cumulativeBalance)
        } else {
            0L
        }
        val spendableBalance = cumulativeBalance - lockedBalance

        val spentProgress = when {
            totalExpense <= 0L -> 0f
            availableFunds <= 0L -> 1f
            else -> (totalExpense.toFloat() / availableFunds.toFloat()).coerceIn(0f, 1f)
        }

        return MonthlyBalanceSummary(
            carryOverBalance = carryOverBalance,
            totalIncome = totalIncome,
            livingAllowanceIncome = monthlyAggregate.livingAllowanceIncome,
            otherIncome = monthlyAggregate.otherIncome,
            totalExpense = totalExpense,
            monthlyNet = monthlyNet,
            availableFunds = availableFunds,
            cumulativeBalance = cumulativeBalance,
            spentProgress = spentProgress,
            isOverdraft = isOverdraft,
            overdraftAmount = overdraftAmount,
            lockedBalance = lockedBalance,
            spendableBalance = spendableBalance
        )
    }

    /**
     * 計算指定月份的「平均每日花費」：
     * - 當月：以今天為止已過天數（dayOfMonth）作為分母，同時提供全月總天數均攤值。
     * - 歷史月 / 未來月：以該月總天數（28/29/30/31 天）作為分母。
     */
    fun calculateDailyAverage(
        totalExpense: Long,
        yearMonth: YearMonth,
        today: LocalDate = LocalDate.now()
    ): DailyExpenseSummary {
        val safeExpense = totalExpense.coerceAtLeast(0L)
        val daysInMonth = yearMonth.lengthOfMonth().coerceAtLeast(1)
        val isCurrentMonth = yearMonth == YearMonth.from(today)
        val effectiveDays = if (isCurrentMonth) {
            today.dayOfMonth.coerceIn(1, daysInMonth)
        } else {
            daysInMonth
        }
        val dailyAverage = if (safeExpense <= 0L) {
            0L
        } else {
            (safeExpense.toDouble() / effectiveDays.toDouble()).roundToLong()
        }
        val fullMonthAverage = if (safeExpense <= 0L) {
            0L
        } else {
            (safeExpense.toDouble() / daysInMonth.toDouble()).roundToLong()
        }
        return DailyExpenseSummary(
            totalExpense = safeExpense,
            dailyAverage = dailyAverage,
            fullMonthAverage = fullMonthAverage,
            effectiveDays = effectiveDays,
            daysInMonth = daysInMonth,
            isCurrentMonth = isCurrentMonth
        )
    }
}
