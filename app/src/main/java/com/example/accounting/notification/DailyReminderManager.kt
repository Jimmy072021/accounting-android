package com.example.accounting.notification

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.accounting.MainActivity
import com.example.accounting.R
import com.example.accounting.domain.util.DateAndCurrencyUtils
import java.time.ZonedDateTime
import java.util.Locale

data class DailyReminderConfig(
    val enabled: Boolean = false,
    val hour: Int = 21,
    val minute: Int = 0
) {
    fun formattedTime(): String = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
}

object DailyReminderPreferences {
    private const val PREFS_NAME = "accounting_reminder_prefs"
    private const val KEY_ENABLED = "daily_reminder_enabled"
    private const val KEY_HOUR = "daily_reminder_hour"
    private const val KEY_MINUTE = "daily_reminder_minute"

    fun getConfig(context: Context): DailyReminderConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val hour = prefs.getInt(KEY_HOUR, 21).coerceIn(0, 23)
        val minute = prefs.getInt(KEY_MINUTE, 0).coerceIn(0, 59)
        return DailyReminderConfig(enabled = enabled, hour = hour, minute = minute)
    }

    fun saveConfig(context: Context, config: DailyReminderConfig) {
        val appContext = context.applicationContext
        val safeHour = config.hour.coerceIn(0, 23)
        val safeMinute = config.minute.coerceIn(0, 59)
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, config.enabled)
            putInt(KEY_HOUR, safeHour)
            putInt(KEY_MINUTE, safeMinute)
        }
        if (config.enabled) {
            DailyReminderScheduler.scheduleNext(appContext, safeHour, safeMinute)
        } else {
            DailyReminderScheduler.cancel(appContext)
        }
    }
}

object DailyReminderScheduler {
    const val ACTION_DAILY_REMINDER = "com.example.accounting.action.DAILY_REMINDER"
    private const val ALARM_REQUEST_CODE = 2001

    /**
     * 計算下一次每日提醒的觸發時間（epoch millis）。
     * 若今日設定時間已過（或等於現在），則排程在明天同一時間。
     */
    fun computeNextTriggerMillis(
        hour: Int,
        minute: Int,
        now: ZonedDateTime = ZonedDateTime.now()
    ): Long {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        var target = now
            .withHour(safeHour)
            .withMinute(safeMinute)
            .withSecond(0)
            .withNano(0)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        return target.toInstant().toEpochMilli()
    }

    fun scheduleNext(context: Context, hour: Int, minute: Int) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(appContext)
        val triggerAtMillis = computeNextTriggerMillis(hour, minute)

        alarmManager.cancel(pendingIntent)

        val canUseExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (canUseExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(appContext)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun rescheduleIfEnabled(context: Context) {
        val config = DailyReminderPreferences.getConfig(context)
        if (config.enabled) {
            scheduleNext(context, config.hour, config.minute)
        }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyReminderReceiver::class.java).apply {
            action = ACTION_DAILY_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object DailyReminderNotifier {
    const val CHANNEL_ID = "daily_accounting_reminder"
    private const val NOTIFICATION_ID = 3001
    private const val OPEN_APP_REQUEST_CODE = 3002

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "每日記帳提醒",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "每天定時提醒您記錄當日收支"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showReminderNotification(
        context: Context,
        todayExpenseCount: Int,
        todayExpenseAmount: Long,
        isTest: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val title = if (isTest) "記帳提醒測試" else "今日記帳小提醒"
        val body = when {
            isTest -> "提醒設定正常！點擊通知可直接開啟「記一筆」快速記帳。"
            todayExpenseCount == 0 -> "今天還沒記帳喔，花 10 秒記錄一下今天的開銷吧！"
            else -> "今日已記錄 $todayExpenseCount 筆（${DateAndCurrencyUtils.formatAmount(todayExpenseAmount)}），點擊補記其他消費。"
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = DailyReminderScheduler.ACTION_DAILY_REMINDER
            putExtra(MainActivity.EXTRA_OPEN_ADD_TRANSACTION, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            OPEN_APP_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(if (isTest) "記帳提醒測試" else "今日記帳小提醒")
            .setContentText("解鎖手機即可查看今日支出摘要並快速記帳")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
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
