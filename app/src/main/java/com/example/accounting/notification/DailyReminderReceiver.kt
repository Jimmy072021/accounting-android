package com.example.accounting.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.accounting.data.local.AccountingDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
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
                    val zone = ZoneId.systemDefault()
                    val today = LocalDate.now(zone)
                    val startMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
                    val endMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    val txDao = AccountingDatabase.getInstance(appContext).transactionDao()
                    val count = runCatching { txDao.getExpenseCountInRangeOnce(startMillis, endMillis) }
                        .getOrDefault(0)
                    val amount = runCatching { txDao.getExpenseInRangeOnce(startMillis, endMillis) }
                        .getOrDefault(0L)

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
                com.example.accounting.widget.ExpenseWidgetProvider.scheduleMidnightRefreshIfNeeded(appContext)
            }
        }
    }
}
