package com.example.accounting.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.accounting.AccountingApplication
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.domain.calculator.StockDividendCalculator
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.security.AppSecurityPreferences
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/**
 * 每日股票損益通知發送規則：
 * 若使用者目前持股全部皆為台股，於台北時間週六與週日（台股休市期間）不進行查價與推播；
 * 若持有美股／其他海外市場股票（或尚無持股），週末仍維持原排程通知（例如週六上午可接收週五美股收盤損益）。
 */
internal object StockPnlNotificationPolicy {

    fun isTaiwanStockHolding(holding: StockHoldingEntity): Boolean {
        if (holding.currency.equals("TWD", ignoreCase = true)) return true
        val resolved = holding.resolvedSymbol.trim().uppercase()
        val raw = holding.symbol.trim().uppercase()
        return resolved.endsWith(".TW") || resolved.endsWith(".TWO") ||
            raw.endsWith(".TW") || raw.endsWith(".TWO")
    }

    fun shouldSkipNotificationForWeekend(
        holdings: List<StockHoldingEntity>,
        today: LocalDate = DateAndCurrencyUtils.currentDate()
    ): Boolean {
        val isWeekend = today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY
        if (!isWeekend) return false
        return holdings.isNotEmpty() && holdings.all { isTaiwanStockHolding(it) }
    }
}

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

        // R-01：等待非同步啟動完成；若主容器無法就緒（資料庫金鑰解鎖失敗），安全回傳 retry
        val app = appContext as? AccountingApplication
        val container = if (app != null) {
            app.awaitContainerOrNull() ?: return Result.retry()
        } else {
            null
        }
        val repo = container?.repository
        val db = runCatchingCancellable {
            AccountingDatabase.getInstance(appContext)
        }.getOrElse { return Result.retry() }
        val stockDao = db.stockHoldingDao()
        val dividendDao = db.stockDividendDao()

        val existing = runCatchingCancellable { stockDao.getAllOnce() }.getOrElse { return Result.retry() }

        // 若僅持有台股，週六、週日休市不查價亦不發送通知
        if (StockPnlNotificationPolicy.shouldSkipNotificationForWeekend(existing)) {
            return Result.success()
        }

        // 若有持股，嘗試更新最新收盤價（離線或逾時則沿用本機最新報價）
        if (existing.isNotEmpty() && repo != null) {
            withTimeoutOrNull(15.seconds) {
                runCatchingCancellable { repo.refreshAllStockPrices() }
            }
        }

        val latestHoldings = runCatchingCancellable { stockDao.getAllOnce() }.getOrDefault(existing)
        val allDividends = runCatchingCancellable { dividendDao.getAllOnce() }.getOrDefault(emptyList())
        val receivedByHolding = StockDividendCalculator.sumReceivedNetDividendsByHolding(allDividends)
        val custodianByHolding = latestHoldings.associate { it.id to it.custodianBank }
        val dividendReminders = StockDividendCalculator.findUpcomingReminders(
            dividends = allDividends,
            custodianByHoldingId = custodianByHolding
        )
        val valuationConfig = AppSecurityPreferences.getStockValuationConfig(appContext)
        val summary = StockValuationCalculator.summarize(
            holdings = latestHoldings,
            config = valuationConfig,
            receivedDividendsByHoldingId = receivedByHolding
        )
        StockPnlNotifier.showStockPnlNotification(
            context = appContext,
            summary = summary,
            isTest = false,
            dividendReminders = dividendReminders
        )
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "daily_stock_pnl_report_work"
    }
}
