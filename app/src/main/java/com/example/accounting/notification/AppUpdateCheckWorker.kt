package com.example.accounting.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.accounting.data.remote.AppUpdateChecker
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * 定期於背景透過 GitHub Releases 公開 HTTPS API 檢查最新正式版本；
 * 若發現尚未通知過的新版本，發送系統通知且點擊可直接透過瀏覽器下載新版 APK。
 */
class AppUpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val appContext = applicationContext
        if (!AppUpdatePreferences.isEnabled(appContext)) return Result.success()

        withTimeoutOrNull(12.seconds) {
            AppUpdateChecker.checkAndNotifyIfNeeded(
                context = appContext,
                respectStartupCooldown = false
            )
        }
        return Result.success()
    }
}
