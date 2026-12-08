package com.example.accounting.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.accounting.MainActivity
import com.example.accounting.R
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.model.MonthlyAggregate
import com.example.accounting.domain.calculator.RolloverBalanceCalculator
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.DateAndCurrencyUtils.toYearMonthInt
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.security.AppSecurityPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/**
 * 極簡莫蘭迪風格桌面小工具：
 * - 與 App 介面共享 8 款柔和配色主題
 * - 2x2 預設卡片保留充足留白，清楚呈現「本月支出」、「本日支出」、「可用結餘」與一鍵「+ 記帳」
 * - 縮扁為單列時自動切換為俐落橫條樣式
 */
class ExpenseWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleMidnightRefreshIfNeeded(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMidnightRefresh(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        scheduleMidnightRefreshIfNeeded(context)
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                withTimeoutOrNull(8.seconds) {
                    updateAppWidgets(appContext, appWidgetManager, appWidgetIds)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                withTimeoutOrNull(8.seconds) {
                    updateAppWidgets(appContext, appWidgetManager, intArrayOf(appWidgetId))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if ((action == Intent.ACTION_DATE_CHANGED) ||
            (action == Intent.ACTION_TIME_CHANGED) ||
            (action == Intent.ACTION_TIMEZONE_CHANGED)
        ) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, ExpenseWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val pendingResult = goAsync()
            widgetScope.launch {
                try {
                    withTimeoutOrNull(8.seconds) {
                        updateAppWidgets(appContext, manager, ids)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    private data class WidgetSnapshot(
        val monthValue: Int,
        val monthlyExpense: Long,
        val todayExpense: Long,
        val cumulativeBalance: Long,
        val isOverdraft: Boolean,
        val isDatabaseLocked: Boolean = false,
    )

    companion object {
        const val ACTION_OPEN_HOME = "com.example.accounting.action.WIDGET_OPEN_HOME"
        const val ACTION_QUICK_ADD = "com.example.accounting.action.WIDGET_QUICK_ADD"
        private const val REQUEST_CODE_OPEN_HOME = 1001
        private const val REQUEST_CODE_QUICK_ADD = 1002
        private const val COMPACT_BAR_HEIGHT_DP = 96
        private const val COMPACT_BAR_WIDE_MIN_WIDTH_DP = 190
        private const val MIDNIGHT_REFRESH_WORK_NAME = "accounting_widget_midnight_refresh"

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /**
         * 資料或主題配色異動後即時更新所有已放置在桌面的小工具。
         */
        fun requestUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, ExpenseWidgetProvider::class.java))
            if (ids.isEmpty()) return

            scheduleMidnightRefreshIfNeeded(appContext)
            widgetScope.launch {
                runCatchingCancellable {
                    updateAppWidgets(appContext, manager, ids)
                }
            }
        }

        internal suspend fun updateAllWidgetsNow(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, ExpenseWidgetProvider::class.java))
            if (ids.isEmpty()) return
            updateAppWidgets(appContext, manager, ids)
        }

        /**
         * A14：Android 8+ 靜態 Receiver 不會收到 ACTION_DATE_CHANGED，
         * 改用 WorkManager 預約下一次 00:00:05 準時刷新「本日支出」與跨月統計。
         */
        fun scheduleMidnightRefreshIfNeeded(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, ExpenseWidgetProvider::class.java))
            if (ids.isEmpty()) {
                cancelMidnightRefresh(appContext)
                return
            }

            val zone = DateAndCurrencyUtils.ACCOUNTING_ZONE_ID
            val now = ZonedDateTime.now(zone)
            val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(zone).plusSeconds(5)
            val delayMs = Duration.between(now, nextMidnight).toMillis().coerceAtLeast(5_000L)

            val request = OneTimeWorkRequestBuilder<WidgetMidnightRefreshWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()

            runCatchingCancellable {
                WorkManager.getInstance(appContext).enqueueUniqueWork(
                    MIDNIGHT_REFRESH_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }

        fun cancelMidnightRefresh(context: Context) {
            runCatchingCancellable {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(MIDNIGHT_REFRESH_WORK_NAME)
            }
        }

        private suspend fun updateAppWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val snapshot = loadSnapshot(context)
            val theme = WidgetThemePreferences.getSelectedTheme(context)
            val hideAmounts = AppSecurityPreferences.isWidgetHideAmountsEnabled(context)
            val openHomePendingIntent = buildOpenHomePendingIntent(context)
            val quickAddPendingIntent = buildQuickAddPendingIntent(context)

            appWidgetIds.forEach { appWidgetId ->
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
                val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
                val isCompactBar = minHeightDp in 1 until COMPACT_BAR_HEIGHT_DP
                val views = if (isCompactBar) {
                    buildCompactBarViews(
                        context = context,
                        data = snapshot,
                        theme = theme,
                        hideAmounts = hideAmounts,
                        showBalanceInline = minWidthDp >= COMPACT_BAR_WIDE_MIN_WIDTH_DP,
                        openHomePendingIntent = openHomePendingIntent,
                        quickAddPendingIntent = quickAddPendingIntent,
                    )
                } else {
                    buildCardViews(
                        context = context,
                        data = snapshot,
                        theme = theme,
                        hideAmounts = hideAmounts,
                        openHomePendingIntent = openHomePendingIntent,
                        quickAddPendingIntent = quickAddPendingIntent,
                    )
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private suspend fun loadSnapshot(context: Context): WidgetSnapshot {
            val zone = DateAndCurrencyUtils.ACCOUNTING_ZONE_ID
            val currentYm = DateAndCurrencyUtils.currentYearMonth(zone)
            val ymInt = currentYm.toYearMonthInt()
            val today = DateAndCurrencyUtils.currentDate(zone)
            val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val tomorrowStart = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

            // R-01：等待非同步啟動完成；若資料庫金鑰無法解鎖，回傳安全鎖定狀態供小工具提示點擊解鎖
            val app = context.applicationContext as? com.example.accounting.AccountingApplication
            val txDao = if (app != null && app.awaitContainerOrNull(5_000L) == null) {
                null
            } else {
                runCatchingCancellable {
                    AccountingDatabase.getInstance(context).transactionDao()
                }.getOrNull()
            }
            if (txDao == null) {
                return WidgetSnapshot(
                    monthValue = currentYm.monthValue,
                    monthlyExpense = 0L,
                    todayExpense = 0L,
                    cumulativeBalance = 0L,
                    isOverdraft = false,
                    isDatabaseLocked = true,
                )
            }

            val aggregate = runCatchingCancellable { txDao.getMonthlyAggregateOnce(ymInt) }
                .getOrDefault(MonthlyAggregate())
            val carryOver = runCatchingCancellable { txDao.getCarryOverBalanceBeforeOnce(ymInt) }
                .getOrDefault(0L)
            val todayExpense = runCatchingCancellable { txDao.getExpenseInRangeOnce(todayStart, tomorrowStart) }
                .getOrDefault(0L)

            val rollover = RolloverBalanceCalculator.calculate(
                carryOverBalance = carryOver,
                monthlyAggregate = aggregate,
            )

            return WidgetSnapshot(
                monthValue = currentYm.monthValue,
                monthlyExpense = aggregate.totalExpense,
                todayExpense = todayExpense,
                cumulativeBalance = rollover.cumulativeBalance,
                isOverdraft = rollover.isOverdraft,
                isDatabaseLocked = false,
            )
        }

        private fun buildCardViews(
            context: Context,
            data: WidgetSnapshot,
            theme: WidgetTheme,
            hideAmounts: Boolean,
            openHomePendingIntent: PendingIntent,
            quickAddPendingIntent: PendingIntent,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_expense_summary)

            // 套用柔和主題配色
            views.setInt(R.id.widget_root, "setBackgroundResource", theme.bgDrawableRes)
            views.setTextColor(R.id.widget_month_label, theme.secondaryTextColor)

            views.setInt(R.id.widget_add_button, "setBackgroundResource", theme.buttonBgDrawableRes)
            views.setTextColor(R.id.widget_add_button, theme.buttonTextColor)

            views.setTextColor(R.id.widget_expense_amount, theme.primaryTextColor)

            views.setInt(R.id.widget_bottom_bar, "setBackgroundResource", theme.tileBgDrawableRes)
            views.setTextColor(R.id.widget_today_label, theme.mutedTextColor)
            views.setTextColor(R.id.widget_today_amount, theme.primaryTextColor)
            views.setTextColor(R.id.widget_balance_label, theme.mutedTextColor)
            views.setTextColor(R.id.widget_balance_amount, theme.primaryTextColor)

            // 精簡三項核心資訊（S8：若開啟隱藏金額或資料庫鎖定，僅顯示遮罩符號）
            val maskAmounts = hideAmounts || data.isDatabaseLocked
            views.setTextViewText(
                R.id.widget_month_label,
                if (data.isDatabaseLocked) "帳本已鎖定 · 點擊解鎖" else "${data.monthValue}月支出",
            )
            views.setTextViewText(
                R.id.widget_expense_amount,
                formatWidgetAmount(data.monthlyExpense, maskAmounts, compact = false),
            )
            views.setTextViewText(
                R.id.widget_today_amount,
                formatWidgetAmount(data.todayExpense, maskAmounts, compact = true),
            )
            views.setTextViewText(
                R.id.widget_balance_label,
                if (!maskAmounts && data.isOverdraft) "本月透支" else "可用結餘",
            )
            views.setTextViewText(
                R.id.widget_balance_amount,
                formatWidgetAmount(data.cumulativeBalance, maskAmounts, compact = true),
            )

            views.setOnClickPendingIntent(R.id.widget_root, openHomePendingIntent)
            views.setOnClickPendingIntent(R.id.widget_add_button, quickAddPendingIntent)
            return views
        }

        private fun buildCompactBarViews(
            context: Context,
            data: WidgetSnapshot,
            theme: WidgetTheme,
            hideAmounts: Boolean,
            showBalanceInline: Boolean,
            openHomePendingIntent: PendingIntent,
            quickAddPendingIntent: PendingIntent,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_expense_compact_bar)

            views.setInt(R.id.widget_root, "setBackgroundResource", theme.bgDrawableRes)
            views.setTextColor(R.id.widget_month_label, theme.mutedTextColor)
            views.setTextColor(R.id.widget_expense_amount, theme.primaryTextColor)
            views.setTextColor(R.id.widget_sub_summary, theme.secondaryTextColor)

            views.setInt(R.id.widget_add_button, "setBackgroundResource", theme.buttonBgDrawableRes)
            views.setTextColor(R.id.widget_add_button, theme.buttonTextColor)

            val maskAmounts = hideAmounts || data.isDatabaseLocked
            views.setTextViewText(
                R.id.widget_month_label,
                if (data.isDatabaseLocked) "帳本已鎖定" else "${data.monthValue}月支出",
            )
            views.setTextViewText(
                R.id.widget_expense_amount,
                formatWidgetAmount(data.monthlyExpense, maskAmounts, compact = false),
            )

            val subText = when {
                data.isDatabaseLocked -> "資料庫暫時無法解鎖 · 點擊開啟 App"
                hideAmounts -> "金額已隱藏 · 點擊解鎖檢視"
                else -> {
                    val todayPart = "本日 ${formatCompactDollar(data.todayExpense)}"
                    if (showBalanceInline) {
                        val balanceLabel = if (data.isOverdraft) "透支" else "結餘"
                        "$todayPart · $balanceLabel ${formatCompactDollar(data.cumulativeBalance)}"
                    } else {
                        todayPart
                    }
                }
            }
            views.setTextViewText(R.id.widget_sub_summary, subText)

            views.setOnClickPendingIntent(R.id.widget_root, openHomePendingIntent)
            views.setOnClickPendingIntent(R.id.widget_add_button, quickAddPendingIntent)
            return views
        }

        internal fun formatWidgetAmount(amount: Long, hideAmounts: Boolean, compact: Boolean): String {
            if (hideAmounts) {
                return if (compact) "••••" else "NT$ ••••"
            }
            return if (compact) formatCompactDollar(amount) else DateAndCurrencyUtils.formatAmount(amount)
        }

        private fun formatCompactDollar(amount: Long): String {
            val formatted = DateAndCurrencyUtils.formatAmount(amount, showCurrency = false)
            return if (formatted.startsWith("-")) {
                "-$${formatted.removePrefix("-")}"
            } else {
                "$$formatted"
            }
        }

        private fun buildOpenHomePendingIntent(context: Context): PendingIntent {
            val openHomeIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_HOME
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_HOME,
                openHomeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun buildQuickAddPendingIntent(context: Context): PendingIntent {
            val quickAddIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_QUICK_ADD
                putExtra(MainActivity.EXTRA_OPEN_ADD_TRANSACTION, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_QUICK_ADD,
                quickAddIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

/**
 * 跨午夜自動刷新桌面小工具（A14），確保「本日支出」與月份標籤於 00:00 後即時歸零與切換。
 */
class WidgetMidnightRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        withTimeoutOrNull(8.seconds) {
            ExpenseWidgetProvider.updateAllWidgetsNow(applicationContext)
        }
        ExpenseWidgetProvider.scheduleMidnightRefreshIfNeeded(applicationContext)
        return Result.success()
    }
}
