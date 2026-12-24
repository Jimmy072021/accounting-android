package com.example.accounting.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.accounting.AccountingApplication
import com.example.accounting.MainActivity
import com.example.accounting.R
import com.example.accounting.data.backup.AutoBackupPreferences
import com.example.accounting.data.backup.AutoBackupWriteResult
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.data.backup.SafAutoBackupStorage
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.security.AutoBackupPasswordVault
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface AutoBackupOutcome {
    data class Success(
        val fileName: String,
        val sizeBytes: Long,
        val prunedCount: Int
    ) : AutoBackupOutcome

    data object SkippedDisabled : AutoBackupOutcome
    data object SkippedNoChanges : AutoBackupOutcome

    data class Failed(
        val message: String,
        val isTransient: Boolean
    ) : AutoBackupOutcome
}

/**
 * 方案一（SAF 指定資料夾自動加密備份）核心執行器，同時供背景 [AutoBackupWorker] 與設定頁「立即備份」共用。
 */
object AutoBackupExecutor {

    private const val FAILURE_NOTIFY_THRESHOLD = 2
    private val backupMutex = Mutex()

    suspend fun runBackup(
        context: Context,
        buildFullBackupJson: suspend () -> String,
        force: Boolean = false
    ): AutoBackupOutcome = runBackupInternal(
        context = context,
        buildFullBackupJson = buildFullBackupJson,
        force = force,
        keyBackend = null,
        writer = null,
        nowMs = System.currentTimeMillis()
    )

    internal suspend fun runBackupInternal(
        context: Context,
        buildFullBackupJson: suspend () -> String,
        force: Boolean = false,
        keyBackend: AutoBackupPasswordVault.KeyBackend? = null,
        writer: ((Uri, String, Int, Long) -> Result<AutoBackupWriteResult>)? = null,
        nowMs: Long = System.currentTimeMillis()
    ): AutoBackupOutcome = backupMutex.withLock {
        val appContext = context.applicationContext
        val config = AutoBackupPreferences.getConfig(appContext)
        if (!force && !config.enabled) {
            return AutoBackupOutcome.SkippedDisabled
        }

        val treeUriRaw = config.treeUriString
        if (treeUriRaw.isNullOrBlank()) {
            val msg = "尚未選擇自動備份資料夾"
            recordFailureAndMaybeNotify(appContext, msg, force)
            return AutoBackupOutcome.Failed(msg, isTransient = false)
        }

        val hasPwd = if (keyBackend != null) {
            AutoBackupPasswordVault.hasPassword(appContext, keyBackend)
        } else {
            AutoBackupPasswordVault.hasPassword(appContext)
        }
        if (!hasPwd) {
            val msg = "尚未設定自動備份加密密碼或金鑰已失效"
            recordFailureAndMaybeNotify(appContext, msg, force)
            return AutoBackupOutcome.Failed(msg, isTransient = false)
        }

        if (AutoBackupPreferences.shouldSkipDueToNoChanges(config, force)) {
            AutoBackupPreferences.recordSkippedNoChanges(appContext)
            return AutoBackupOutcome.SkippedNoChanges
        }

        val mutationVersionSnapshot = AutoBackupPreferences.getDataMutationVersion(appContext)

        val plainJson = runCatchingCancellable { buildFullBackupJson() }.getOrElse { err ->
            val msg = "讀取帳本資料失敗：${err.message ?: "請稍後再試"}"
            recordFailureAndMaybeNotify(appContext, msg, force)
            return AutoBackupOutcome.Failed(msg, isTransient = true)
        }

        val passwordChars = (if (keyBackend != null) {
            AutoBackupPasswordVault.loadPasswordChars(appContext, keyBackend)
        } else {
            AutoBackupPasswordVault.loadPasswordChars(appContext)
        }).getOrElse { err ->
            val msg = err.message ?: "無法解鎖自動備份加密密碼，請重新設定"
            recordFailureAndMaybeNotify(appContext, msg, force)
            return AutoBackupOutcome.Failed(msg, isTransient = false)
        }

        val encryptedJson = try {
            BackupCrypto.encrypt(plainJson, passwordChars).getOrElse { err ->
                val msg = err.message ?: "自動備份加密失敗"
                recordFailureAndMaybeNotify(appContext, msg, force)
                return AutoBackupOutcome.Failed(msg, isTransient = false)
            }
        } finally {
            passwordChars.fill('\u0000')
        }

        val treeUri = treeUriRaw.toUri()
        val writeResult = if (writer != null) {
            writer(treeUri, encryptedJson, config.retention.maxFiles, nowMs)
        } else {
            SafAutoBackupStorage.writeEncryptedBackupAndPrune(
                context = appContext,
                treeUri = treeUri,
                encryptedJson = encryptedJson,
                maxKeep = config.retention.maxFiles,
                nowMs = nowMs
            )
        }

        return@withLock writeResult.fold(
            onSuccess = { result ->
                AutoBackupPreferences.recordSuccess(
                    context = appContext,
                    fileName = result.fileName,
                    sizeBytes = result.sizeBytes,
                    mutationVersion = mutationVersionSnapshot,
                    completedAtMs = nowMs
                )
                AutoBackupOutcome.Success(
                    fileName = result.fileName,
                    sizeBytes = result.sizeBytes,
                    prunedCount = result.prunedCount
                )
            },
            onFailure = { err ->
                val isTransient = err is IOException
                val msg = err.message ?: "寫入自動備份檔案失敗"
                recordFailureAndMaybeNotify(appContext, msg, force)
                AutoBackupOutcome.Failed(msg, isTransient = isTransient)
            }
        )
    }

    private fun recordFailureAndMaybeNotify(context: Context, message: String, force: Boolean) {
        val failures = AutoBackupPreferences.recordFailure(context, message)
        if (!force && failures >= FAILURE_NOTIFY_THRESHOLD) {
            AutoBackupNotifier.showFailureNotification(context)
        }
    }
}

class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!AutoBackupPreferences.getConfig(applicationContext).enabled) {
            return Result.success()
        }
        val app = applicationContext as? AccountingApplication ?: return Result.success()
        // R-01：資料庫金鑰尚未解鎖或初始化失敗時優雅退避，不拋出未捕捉例外
        val container = app.awaitContainerOrNull() ?: return Result.retry()

        val outcome = AutoBackupExecutor.runBackup(
            context = applicationContext,
            buildFullBackupJson = { container.repository.buildFullBackupJson() },
            force = false
        )
        return when (outcome) {
            is AutoBackupOutcome.Failed -> {
                if (outcome.isTransient && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                    Result.retry()
                } else {
                    Result.success()
                }
            }
            else -> Result.success()
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}

object AutoBackupScheduler {

    internal const val UNIQUE_WORK_NAME = "accounting_periodic_saf_auto_backup"
    private const val INITIAL_DELAY_MINUTES = 15L

    fun rescheduleIfEnabled(context: Context, replaceExisting: Boolean = false) {
        val appContext = context.applicationContext
        val config = AutoBackupPreferences.getConfig(appContext)
        if (!config.enabled || !config.hasFolder) {
            cancel(appContext)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(
            repeatInterval = config.frequency.intervalHours,
            repeatIntervalTimeUnit = TimeUnit.HOURS
        )
            .setInitialDelay(INITIAL_DELAY_MINUTES, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        val policy = if (replaceExisting) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }
        runCatchingCancellable {
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                policy,
                request
            )
        }
    }

    fun cancel(context: Context) {
        runCatchingCancellable {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}

object AutoBackupNotifier {

    private const val CHANNEL_ID = "accounting_auto_backup_status"
    private const val NOTIFICATION_ID = 3031
    private const val OPEN_APP_REQUEST_CODE = 3032

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "自動加密備份狀態",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "僅在自動加密備份連續失敗時提醒檢查資料夾授權"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showFailureNotification(context: Context): Boolean {
        if (!DailyReminderNotifier.hasNotificationPermission(context)) return false
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            OPEN_APP_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("自動加密備份需要檢查")
            .setContentText("請開啟記帳app 設定頁確認自動備份狀態")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("自動加密備份連續失敗")
            .setContentText("無法寫入指定的備份資料夾，請至設定頁檢查資料夾授權或重新設定")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }
}
