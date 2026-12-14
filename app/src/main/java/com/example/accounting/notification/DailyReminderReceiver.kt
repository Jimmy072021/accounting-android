package com.example.accounting.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/**
 * 接收每日定時提醒鬧鐘（限 App 內部排程觸發，exported = false）。
 */
class DailyReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DailyReminderScheduler.ACTION_DAILY_REMINDER) return
        val appContext = context.applicationContext
        val config = DailyReminderPreferences.getConfig(appContext)
        if (!config.enabled) return

        // 立刻排程明天的提醒，確保每日持續觸發
        DailyReminderScheduler.scheduleNext(appContext, config.hour, config.minute)

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                withTimeoutOrNull(6.seconds) {
                    // R-01：等待非同步啟動完成；若資料庫金鑰無法解鎖，略過查詢改發送通用提醒，避免背景未捕捉崩潰
                    val app = appContext as? com.example.accounting.AccountingApplication
                    val txDao = if (app != null && app.awaitContainerOrNull(4_000L) == null) {
                        null
                    } else {
                        runCatchingCancellable {
                            AccountingDatabase.getInstance(appContext).transactionDao()
                        }.getOrNull()
                    }
                    val count: Int
                    val amount: Long
                    if (txDao != null) {
                        // N4：與帳本其他統計一致使用固定會計時區，避免出國時「今日支出」與小工具不一致
                        val zone = DateAndCurrencyUtils.ACCOUNTING_ZONE_ID
                        val today = LocalDate.now(zone)
                        val startMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
                        val endMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                        count = runCatchingCancellable { txDao.getExpenseCountInRangeOnce(startMillis, endMillis) }
                            .getOrDefault(0)
                        amount = runCatchingCancellable { txDao.getExpenseInRangeOnce(startMillis, endMillis) }
                            .getOrDefault(0L)
                    } else {
                        count = 0
                        amount = 0L
                    }

                    DailyReminderNotifier.showReminderNotification(
                        context = appContext,
                        todayExpenseCount = count,
                        todayExpenseAmount = amount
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

/**
 * 手機重開機、系統時間/時區變更或 App 更新後，自動恢復已啟用的每日提醒排程。
 */
class DailyReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val appContext = context.applicationContext
                DailyReminderScheduler.rescheduleIfEnabled(appContext)
                StockPnlScheduler.rescheduleIfEnabled(appContext)
                AppUpdateScheduler.rescheduleIfEnabled(appContext)
                RecurringExpenseScheduler.ensureScheduled(appContext)
                BackgroundSyncScheduler.ensureScheduled(appContext)
                AutoBackupScheduler.rescheduleIfEnabled(appContext)
                com.example.accounting.widget.ExpenseWidgetProvider.scheduleMidnightRefreshIfNeeded(appContext)
            }
        }
    }
}
