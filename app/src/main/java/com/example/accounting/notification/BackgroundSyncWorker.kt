package com.example.accounting.notification

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.accounting.AccountingApplication
import com.example.accounting.data.remote.AppUpdateChecker
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/**
 * 具備網路連線條件的定期背景同步任務（A4）：
 * 將股價過期刷新、回饋排除規則同步、卡片預設目錄同步與版本檢查從 Application.onCreate 移至 WorkManager，
 * 避免小工具／鬧鐘／開機廣播喚醒進程時發起不必要的網路連線。
 */
class BackgroundSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AccountingApplication ?: return Result.success()
        withTimeoutOrNull(30.seconds) {
            app.container.repository.refreshAllStockPricesIfStale()
            app.container.rewardExclusionRuleManager.syncIfStale()
            app.container.cardPresetSyncManager.syncIfStale()
            AppUpdateChecker.checkAndNotifyIfNeeded(
                context = applicationContext,
                respectStartupCooldown = true
            )
        }
        return Result.success()
    }
}

object BackgroundSyncScheduler {

    private const val UNIQUE_WORK_NAME = "accounting_periodic_network_sync"

    fun ensureScheduled(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<BackgroundSyncWorker>(
            repeatInterval = 12,
            repeatIntervalTimeUnit = TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
