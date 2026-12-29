package com.example.accounting.security

import android.content.Context
import com.example.accounting.domain.calculator.AssetAllocationTarget

/**
 * 資產配置目標權重與再平衡門檻本機偏好儲存。
 *
 * 刻意採用獨立檔案 `accounting_allocation_prefs.xml`（未列於 `backup_rules.xml` 白名單），
 * 避免透過 Android 系統雲端備份明文外流，並於本機加密完整備份（FullBackup v3）中同步保存與還原。
 */
object AssetAllocationPreferences {

    private const val PREFS_NAME = "accounting_allocation_prefs"
    private const val KEY_CASH_PERCENT = "cash_percent"
    private const val KEY_STOCK_PERCENT = "stock_percent"
    private const val KEY_ETF_PERCENT = "etf_percent"
    private const val KEY_DEBT_PERCENT = "debt_percent"
    private const val KEY_REBALANCE_THRESHOLD_PERCENT = "rebalance_threshold_percent"

    fun getTarget(context: Context): AssetAllocationTarget {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_CASH_PERCENT)) {
            return AssetAllocationTarget.DEFAULT
        }
        val candidate = AssetAllocationTarget(
            cashPercent = prefs.getInt(KEY_CASH_PERCENT, AssetAllocationTarget.DEFAULT.cashPercent),
            stockPercent = prefs.getInt(KEY_STOCK_PERCENT, AssetAllocationTarget.DEFAULT.stockPercent),
            etfPercent = prefs.getInt(KEY_ETF_PERCENT, AssetAllocationTarget.DEFAULT.etfPercent),
            debtPercent = prefs.getInt(KEY_DEBT_PERCENT, AssetAllocationTarget.DEFAULT.debtPercent),
            rebalanceThresholdPercent = prefs.getInt(
                KEY_REBALANCE_THRESHOLD_PERCENT,
                AssetAllocationTarget.DEFAULT.rebalanceThresholdPercent
            )
        )
        return candidate.sanitizedOrDefault()
    }

    fun setTarget(context: Context, target: AssetAllocationTarget) {
        val sanitized = target.sanitizedOrDefault()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CASH_PERCENT, sanitized.cashPercent)
            .putInt(KEY_STOCK_PERCENT, sanitized.stockPercent)
            .putInt(KEY_ETF_PERCENT, sanitized.etfPercent)
            .putInt(KEY_DEBT_PERCENT, sanitized.debtPercent)
            .putInt(KEY_REBALANCE_THRESHOLD_PERCENT, sanitized.rebalanceThresholdPercent)
            .apply()
    }

    fun resetToDefault(context: Context) {
        setTarget(context, AssetAllocationTarget.DEFAULT)
    }
}
