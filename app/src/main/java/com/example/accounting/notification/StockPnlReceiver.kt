package com.example.accounting.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

/**
 * 接收每日定時股票損益推播鬧鐘（預設 13:30，限 App 內部排程觸發，exported = false）。
 * 立即排程隔日鬧鐘並將連網報價與推播任務交由 WorkManager 執行，避免廣播接收器逾時（ANR）。
 */
class StockPnlReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != StockPnlScheduler.ACTION_STOCK_PNL_REMINDER) return
        val appContext = context.applicationContext
        val config = StockPnlReminderPreferences.getConfig(appContext)
        if (!config.enabled) return

        // 立刻排程明天的推播，確保每日持續觸發
        StockPnlScheduler.scheduleNext(appContext, config.hour, config.minute)

        val request = OneTimeWorkRequestBuilder<StockPnlReportWorker>().build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            StockPnlReportWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
