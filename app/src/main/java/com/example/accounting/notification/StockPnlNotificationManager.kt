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
import com.example.accounting.domain.calculator.DividendReminderKind
import com.example.accounting.domain.calculator.StockDividendReminderItem
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.util.DateAndCurrencyUtils
import java.time.ZonedDateTime
import java.util.Locale

data class StockPnlReminderConfig(
    val enabled: Boolean = false,
    val hour: Int = 13,
    val minute: Int = 30
) {
    fun formattedTime(): String = String.format(Locale.US, "%02d:%02d", hour, minute)
}

data class StockPnlNotificationText(
    val title: String,
    val shortBody: String,
    val expandedBody: String
)

object StockPnlNotificationFormatter {

    fun format(
        summary: StockPortfolioSummary,
        isTest: Boolean = false,
        dividendReminders: List<StockDividendReminderItem> = emptyList()
    ): StockPnlNotificationText {
        val prefix = if (isTest) "【測試】" else ""

        if (summary.items.isEmpty()) {
            val title = "${prefix}股票總損益通知"
            val body = "目前尚未新增任何持股，點擊前往「帳戶 → 股票」建立持股組合。"
            return StockPnlNotificationText(title = title, shortBody = body, expandedBody = body)
        }

        val reminderLines = dividendReminders.take(3).map { item ->
            val div = item.dividend
            val tag = when (item.kind) {
                DividendReminderKind.EX_DIVIDEND_TOMORROW -> "明日除息"
                DividendReminderKind.EX_DIVIDEND_TODAY -> "今日除息"
                DividendReminderKind.PAYMENT_TODAY -> "今日發息"
            }
            val netText = DateAndCurrencyUtils.formatAmount(div.netAmount)
            val custodianHint = item.custodianBank?.takeIf { it.isNotBlank() }
                ?.let { "（保管行：$it）" }
                .orEmpty()
            "• [$tag] ${div.symbol} 預估實領 $netText$custodianHint"
        }

        if (!summary.hasAnyCostBasis) {
            val title = "${prefix}股票總市值 ${DateAndCurrencyUtils.formatAmount(summary.totalMarketValueTwd)}"
            val baseBody = "共 ${summary.items.size} 檔持股，填寫平均買入成本後即可每日推送總賺賠金額與報酬率 %。"
            val expanded = if (reminderLines.isNotEmpty()) {
                "$baseBody\n配息提醒：\n${reminderLines.joinToString("\n")}"
            } else {
                baseBody
            }
            return StockPnlNotificationText(title = title, shortBody = baseBody, expandedBody = expanded)
        }

        val pnl = summary.totalUnrealizedPnlTwd
        val pct = summary.totalUnrealizedPnlPercent
        val sign = if (pnl > 0L) "+" else ""
        val pctStr = "$sign${String.format(Locale.US, "%.2f%%", pct)}"
        val pnlAmountStr = DateAndCurrencyUtils.formatSignedAmount(pnl, showCurrency = true)

        val statusPrefix = when {
            pnl > 0L -> "賺 "
            pnl < 0L -> "賠 "
            else -> "持平 "
        }
        val title = "${prefix}股票總損益：$statusPrefix$pnlAmountStr ($pctStr)"

        val dailyPart = if (summary.hasAnyDailyChange) {
            val dailySign = if (summary.totalDailyPnlTwd > 0L) "+" else ""
            "今日 ${DateAndCurrencyUtils.formatSignedAmount(summary.totalDailyPnlTwd, showCurrency = true)} ($dailySign${
                String.format(Locale.US, "%.2f%%", summary.totalDailyChangePercent)
            })｜"
        } else {
            ""
        }

        val dividendSummaryPart = if (summary.totalReceivedDividendNetTwd > 0L) {
            val totalSign = if (summary.totalPnlWithDividendsTwd > 0L) "+" else ""
            "｜含息 ${DateAndCurrencyUtils.formatSignedAmount(summary.totalPnlWithDividendsTwd, showCurrency = true)} ($totalSign${
                String.format(Locale.US, "%.2f%%", summary.totalReturnWithDividendsPercent)
            })"
        } else {
            ""
        }

        val shortBody = "${dailyPart}市值 ${DateAndCurrencyUtils.formatAmount(summary.totalMarketValueTwd)}｜成本 ${
            DateAndCurrencyUtils.formatAmount(summary.totalCostBasisTwd)
        }$dividendSummaryPart"

        val topDetails = summary.items
            .filter { it.hasCostBasis }
            .sortedByDescending { kotlin.math.abs(it.unrealizedPnlTwd) }
            .take(3)
            .joinToString("\n") { item ->
                val itemSign = if (item.unrealizedPnlTwd > 0L) "+" else ""
                val itemPct = "$itemSign${String.format(Locale.US, "%.2f%%", item.unrealizedPnlPercent)}"
                val itemPnl = DateAndCurrencyUtils.formatSignedAmount(item.unrealizedPnlTwd, showCurrency = true)
                "• ${item.holding.name} (${item.holding.symbol})：$itemPnl ($itemPct)"
            }

        val expandedParts = buildList {
            add(shortBody)
            if (topDetails.isNotEmpty()) add(topDetails)
            if (reminderLines.isNotEmpty()) {
                add("配息／除息提醒：\n${reminderLines.joinToString("\n")}")
            }
            add("點擊查看完整股票損益與配息日曆")
        }

        return StockPnlNotificationText(
            title = title,
            shortBody = shortBody,
            expandedBody = expandedParts.joinToString("\n")
        )
    }
}

object StockPnlReminderPreferences {
    private const val PREFS_NAME = "accounting_reminder_prefs"
    private const val KEY_ENABLED = "stock_pnl_reminder_enabled"
    private const val KEY_HOUR = "stock_pnl_reminder_hour"
    private const val KEY_MINUTE = "stock_pnl_reminder_minute"

    fun getConfig(context: Context): StockPnlReminderConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val hour = prefs.getInt(KEY_HOUR, 13).coerceIn(0, 23)
        val minute = prefs.getInt(KEY_MINUTE, 30).coerceIn(0, 59)
        return StockPnlReminderConfig(enabled = enabled, hour = hour, minute = minute)
    }

    fun saveConfig(context: Context, config: StockPnlReminderConfig) {
        val appContext = context.applicationContext
        val safeHour = config.hour.coerceIn(0, 23)
        val safeMinute = config.minute.coerceIn(0, 59)
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, config.enabled)
            putInt(KEY_HOUR, safeHour)
            putInt(KEY_MINUTE, safeMinute)
        }
        if (config.enabled) {
            StockPnlScheduler.scheduleNext(appContext, safeHour, safeMinute)
        } else {
            StockPnlScheduler.cancel(appContext)
        }
    }
}

object StockPnlScheduler {
    const val ACTION_STOCK_PNL_REMINDER = "com.example.accounting.action.STOCK_PNL_REMINDER"
    private const val ALARM_REQUEST_CODE = 2002

    fun computeNextTriggerMillis(
        hour: Int,
        minute: Int,
        now: ZonedDateTime = ZonedDateTime.now()
    ): Long = DailyReminderScheduler.computeNextTriggerMillis(hour, minute, now)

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
        val config = StockPnlReminderPreferences.getConfig(context)
        if (config.enabled) {
            scheduleNext(context, config.hour, config.minute)
        }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, StockPnlReceiver::class.java).apply {
            action = ACTION_STOCK_PNL_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object StockPnlNotifier {
    const val CHANNEL_ID = "daily_stock_pnl_report"
    private const val NOTIFICATION_ID = 3011
    private const val OPEN_STOCKS_REQUEST_CODE = 3012

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "每日股票損益通知",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "每天定時（預設 13:30 台股收盤）推送股票總損益與報酬率"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showStockPnlNotification(
        context: Context,
        summary: StockPortfolioSummary,
        isTest: Boolean = false,
        dividendReminders: List<StockDividendReminderItem> = emptyList()
    ): Boolean {
        if (!DailyReminderNotifier.hasNotificationPermission(context)) return false
        ensureChannel(context)

        val formatted = StockPnlNotificationFormatter.format(
            summary = summary,
            isTest = isTest,
            dividendReminders = dividendReminders
        )

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = StockPnlScheduler.ACTION_STOCK_PNL_REMINDER
            putExtra(MainActivity.EXTRA_OPEN_STOCKS, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            OPEN_STOCKS_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(if (isTest) "【測試】每日股票損益通知" else "每日股票損益已更新")
            .setContentText("解鎖手機即可查看今日持股損益與報酬率")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(formatted.title)
            .setContentText(formatted.shortBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(formatted.expandedBody))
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
