package com.example.accounting.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.accounting.AccountingApplication
import com.example.accounting.widget.ExpenseWidgetProvider
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/**
 * 每日於背景檢查到期與錯過的固定開支／訂閱費並自動入帳，不依賴使用者手動冷啟動 App。
 */
class RecurringExpenseWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AccountingApplication ?: return Result.success()
        // R-01：等待非同步啟動完成；若資料庫金鑰尚未解鎖，回傳 retry 避免崩潰
        val container = app.awaitContainerOrNull() ?: return Result.retry()
        withTimeoutOrNull(15.seconds) {
            container.repository.ensureSeeded()
            val posted = container.repository.processDueRecurringExpenses().getOrDefault(0)
            if (posted > 0) {
                ExpenseWidgetProvider.requestUpdate(applicationContext)
            }
        }
        return Result.success()
    }
}

object RecurringExpenseScheduler {

    private const val UNIQUE_WORK_NAME = "accounting_daily_recurring_expenses"

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<RecurringExpenseWorker>(
            repeatInterval = 12,
            repeatIntervalTimeUnit = TimeUnit.HOURS
        ).build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
