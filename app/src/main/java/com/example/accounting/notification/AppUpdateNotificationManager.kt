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
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.accounting.R
import com.example.accounting.data.remote.AppReleaseInfo
import com.example.accounting.data.remote.AppUpdateChecker
import java.util.concurrent.TimeUnit

data class AppUpdateReminderConfig(
    val enabled: Boolean = true,
    val lastCheckedAt: Long = 0L,
    val latestKnownVersion: String = "",
    val latestKnownDownloadUrl: String = "",
    val latestKnownReleaseUrl: String = "",
    val latestKnownAssetName: String = "",
    val latestKnownNotes: String = "",
    val latestKnownApkSha256: String = "",
    val latestKnownChecksumUrl: String = ""
)

object AppUpdatePreferences {
    private const val PREFS_NAME = "accounting_app_update_prefs"
    private const val KEY_ENABLED = "app_update_notify_enabled"
    private const val KEY_LAST_CHECKED_AT = "app_update_last_checked_at"
    private const val KEY_LAST_NOTIFIED_VERSION = "app_update_last_notified_version"
    private const val KEY_LATEST_KNOWN_VERSION = "app_update_latest_known_version"
    private const val KEY_LATEST_KNOWN_DOWNLOAD_URL = "app_update_latest_known_download_url"
    private const val KEY_LATEST_KNOWN_RELEASE_URL = "app_update_latest_known_release_url"
    private const val KEY_LATEST_KNOWN_ASSET_NAME = "app_update_latest_known_asset_name"
    private const val KEY_LATEST_KNOWN_NOTES = "app_update_latest_known_notes"
    private const val KEY_LATEST_KNOWN_APK_SHA256 = "app_update_latest_known_apk_sha256"
    private const val KEY_LATEST_KNOWN_CHECKSUM_URL = "app_update_latest_known_checksum_url"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun getConfig(context: Context): AppUpdateReminderConfig {
        val p = prefs(context)
        return AppUpdateReminderConfig(
            enabled = p.getBoolean(KEY_ENABLED, true),
            lastCheckedAt = p.getLong(KEY_LAST_CHECKED_AT, 0L),
            latestKnownVersion = p.getString(KEY_LATEST_KNOWN_VERSION, "").orEmpty(),
            latestKnownDownloadUrl = p.getString(KEY_LATEST_KNOWN_DOWNLOAD_URL, "").orEmpty(),
            latestKnownReleaseUrl = p.getString(KEY_LATEST_KNOWN_RELEASE_URL, "").orEmpty(),
            latestKnownAssetName = p.getString(KEY_LATEST_KNOWN_ASSET_NAME, "").orEmpty(),
            latestKnownNotes = p.getString(KEY_LATEST_KNOWN_NOTES, "").orEmpty(),
            latestKnownApkSha256 = p.getString(KEY_LATEST_KNOWN_APK_SHA256, "").orEmpty(),
            latestKnownChecksumUrl = p.getString(KEY_LATEST_KNOWN_CHECKSUM_URL, "").orEmpty()
        )
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        prefs(appContext).edit {
            putBoolean(KEY_ENABLED, enabled)
        }
        if (enabled) {
            AppUpdateScheduler.schedulePeriodic(appContext)
        } else {
            AppUpdateScheduler.cancel(appContext)
        }
    }

    fun getLastCheckedAt(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CHECKED_AT, 0L)

    fun recordCheckTimestamp(context: Context, timestamp: Long) {
        prefs(context).edit {
            putLong(KEY_LAST_CHECKED_AT, timestamp)
        }
    }

    fun getLastNotifiedVersion(context: Context): String =
        prefs(context).getString(KEY_LAST_NOTIFIED_VERSION, "").orEmpty()

    fun markVersionNotified(context: Context, versionName: String) {
        prefs(context).edit {
            putString(KEY_LAST_NOTIFIED_VERSION, versionName)
        }
    }

    fun saveLatestKnownRelease(context: Context, release: AppReleaseInfo) {
        prefs(context).edit {
            putString(KEY_LATEST_KNOWN_VERSION, release.versionName)
            putString(KEY_LATEST_KNOWN_DOWNLOAD_URL, release.preferredDownloadUrl)
            putString(KEY_LATEST_KNOWN_RELEASE_URL, release.htmlUrl)
            putString(KEY_LATEST_KNOWN_ASSET_NAME, release.apkAssetName.orEmpty())
            putString(KEY_LATEST_KNOWN_NOTES, release.releaseNotesSummary)
            putString(KEY_LATEST_KNOWN_APK_SHA256, release.apkSha256.orEmpty())
            putString(KEY_LATEST_KNOWN_CHECKSUM_URL, release.checksumAssetUrl.orEmpty())
        }
    }

    fun clearLatestKnownRelease(context: Context) {
        prefs(context).edit {
            remove(KEY_LATEST_KNOWN_VERSION)
            remove(KEY_LATEST_KNOWN_DOWNLOAD_URL)
            remove(KEY_LATEST_KNOWN_RELEASE_URL)
            remove(KEY_LATEST_KNOWN_ASSET_NAME)
            remove(KEY_LATEST_KNOWN_NOTES)
            remove(KEY_LATEST_KNOWN_APK_SHA256)
            remove(KEY_LATEST_KNOWN_CHECKSUM_URL)
        }
    }
}

object AppUpdateScheduler {
    const val UNIQUE_PERIODIC_WORK_NAME = "app_update_periodic_check_work"
    private const val CHECK_INTERVAL_HOURS = 12L

    fun schedulePeriodic(context: Context) {
        val appContext = context.applicationContext
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(
            CHECK_INTERVAL_HOURS,
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
    }

    fun rescheduleIfEnabled(context: Context) {
        if (AppUpdatePreferences.isEnabled(context)) {
            schedulePeriodic(context)
        }
    }
}

object AppUpdateNotifier {
    const val CHANNEL_ID = "app_update_available"
    private const val NOTIFICATION_ID = 3021
    private const val DOWNLOAD_REQUEST_CODE = 3022
    private const val RELEASE_NOTES_REQUEST_CODE = 3023

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "新版本更新通知",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "發現 GitHub 新正式版本時推播提醒，點擊直接下載新版 APK"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showUpdateNotification(
        context: Context,
        release: AppReleaseInfo
    ): Boolean {
        if (!DailyReminderNotifier.hasNotificationPermission(context)) return false
        ensureChannel(context)

        val downloadUrl = release.preferredDownloadUrl.takeIf { AppUpdateChecker.isTrustedDownloadUrl(it) }
            ?: AppUpdateChecker.DEFAULT_RELEASES_PAGE_URL
        val downloadIntent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val downloadPendingIntent = PendingIntent.getActivity(
            context,
            DOWNLOAD_REQUEST_CODE,
            downloadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "發現新版本 v${release.versionName}"
        val shortText = if (!release.apkAssetName.isNullOrBlank()) {
            "點擊立即下載 ${release.apkAssetName}"
        } else {
            "點擊前往下載最新正式版安裝檔"
        }
        val bigText = buildString {
            append(shortText)
            if (release.releaseNotesSummary.isNotBlank()) {
                append("\n")
                append(release.releaseNotesSummary)
            }
            val sha = release.apkSha256?.trim().orEmpty()
            if (sha.length == 64) {
                append("\n官方 SHA-256：${sha.take(16)}…${sha.takeLast(8)}（可於設定頁複製完整雜湊核對）")
            } else {
                // N6：提醒使用者安裝前以 Release 附件 SHA256SUMS 核對安裝檔完整性
                append("\n安裝前建議以 Release 頁面的 SHA256SUMS 核對 APK 指紋，確認未遭篡改。")
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(downloadPendingIntent)

        // 若主動作為直接下載 APK，附帶一個「查看更新內容」次按鈕讓使用者也能先閱讀 Release Notes
        if (!release.apkDownloadUrl.isNullOrBlank() &&
            AppUpdateChecker.isTrustedDownloadUrl(release.htmlUrl) &&
            release.htmlUrl != downloadUrl
        ) {
            val notesIntent = Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val notesPendingIntent = PendingIntent.getActivity(
                context,
                RELEASE_NOTES_REQUEST_CODE,
                notesIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "查看更新內容", notesPendingIntent)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
            true
        }.getOrDefault(false)
    }
}
