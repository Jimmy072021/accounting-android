package com.example.accounting.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.accounting.AccountingApplication
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.domain.calculator.StockValuationCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * 接收每日定時股票損益推播鬧鐘（預設 13:30，限 App 內部排程觸發，exported = false）。
 */
class StockPnlReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != StockPnlScheduler.ACTION_STOCK_PNL_REMINDER) return
        val appContext = context.applicationContext
        val config = StockPnlReminderPreferences.getConfig(appContext)
        if (!config.enabled) return

        // 立刻排程明天的推播，確保每日持續觸發
        StockPnlScheduler.scheduleNext(appContext, config.hour, config.minute)

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                withTimeoutOrNull(14.seconds) {
                    val repo = (appContext as? AccountingApplication)?.container?.repository
                    val stockDao = AccountingDatabase.getInstance(appContext).stockHoldingDao()
                    val existing = runCatching { stockDao.getAllOnce() }.getOrDefault(emptyList())

                    // 若有持股，嘗試即時抓取最新收盤價（最多等待 9 秒，離線則自動沿用最新本地報價）
                    if (existing.isNotEmpty() && repo != null) {
                        withTimeoutOrNull(9.seconds) {
                            runCatching { repo.refreshAllStockPrices() }
                        }
                    }

                    val latestHoldings = runCatching { stockDao.getAllOnce() }.getOrDefault(existing)
                    val summary = StockValuationCalculator.summarize(latestHoldings)
                    StockPnlNotifier.showStockPnlNotification(
                        context = appContext,
                        summary = summary,
                        isTest = false
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
