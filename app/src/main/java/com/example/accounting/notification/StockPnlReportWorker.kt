package com.example.accounting.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.accounting.AccountingApplication
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.security.AppSecurityPreferences
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * 在背景安全更新最新收盤價並發送每日股票損益通知，避免在 BroadcastReceiver 內長時連網觸發 ANR。
 */
class StockPnlReportWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val appContext = applicationContext
        val config = StockPnlReminderPreferences.getConfig(appContext)
        if (!config.enabled) return Result.success()

        val repo = (appContext as? AccountingApplication)?.container?.repository
        val stockDao = AccountingDatabase.getInstance(appContext).stockHoldingDao()
        val existing = runCatchingCancellable { stockDao.getAllOnce() }.getOrDefault(emptyList())

        // 若有持股，嘗試更新最新收盤價（離線或逾時則沿用本機最新報價）
        if (existing.isNotEmpty() && repo != null) {
            withTimeoutOrNull(15.seconds) {
                runCatchingCancellable { repo.refreshAllStockPrices() }
            }
        }

        val latestHoldings = runCatchingCancellable { stockDao.getAllOnce() }.getOrDefault(existing)
        val valuationConfig = AppSecurityPreferences.getStockValuationConfig(appContext)
        val summary = StockValuationCalculator.summarize(latestHoldings, valuationConfig)
        StockPnlNotifier.showStockPnlNotification(
            context = appContext,
            summary = summary,
            isTest = false
        )
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "daily_stock_pnl_report_work"
    }
}
