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
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/**
 * 具備網路連線條件的定期背景同步任務（A4）：
 * 將股價過期刷新、回饋排除規則同步與卡片預設目錄同步從 Application.onCreate 移至 WorkManager，
 * 避免小工具／鬧鐘／開機廣播喚醒進程時發起不必要的網路連線。
 * N6：版本更新檢查僅由 [AppUpdateCheckWorker] 負責，此處不再重複向 GitHub 發送請求。
 */
class BackgroundSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AccountingApplication ?: return Result.success()
        // R-01：等待非同步啟動完成；若資料庫金鑰尚未解鎖，回傳 retry 避免背景未捕捉例外
        val container = app.awaitContainerOrNull() ?: return Result.retry()
        withTimeoutOrNull(30.seconds) {
            container.repository.refreshAllStockPricesIfStale()
            container.rewardExclusionRuleManager.syncIfStale()
            container.cardPresetSyncManager.syncIfStale()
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

        runCatchingCancellable {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
