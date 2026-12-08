package com.example.accounting

import android.app.Application
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.remote.CardPresetSyncManager
import com.example.accounting.data.remote.RewardExclusionRuleManager
import com.example.accounting.data.repository.AccountingRepository
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.notification.AppUpdateNotifier
import com.example.accounting.notification.AppUpdateScheduler
import com.example.accounting.notification.BackgroundSyncScheduler
import com.example.accounting.notification.DailyReminderNotifier
import com.example.accounting.notification.DailyReminderScheduler
import com.example.accounting.notification.RecurringExpenseScheduler
import com.example.accounting.notification.StockPnlNotifier
import com.example.accounting.notification.StockPnlScheduler
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.security.NavBarAutoHideOption
import com.example.accounting.widget.ExpenseWidgetProvider
import com.example.accounting.widget.WidgetTheme
import com.example.accounting.widget.WidgetThemePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth

class AppContainer(
    private val application: Application,
    databaseOverride: AccountingDatabase? = null
) {
    private val database: AccountingDatabase = databaseOverride ?: AccountingDatabase.getInstance(application)
    val repository: AccountingRepository = AccountingRepository(
        database = database,
        onTransactionsChanged = { ExpenseWidgetProvider.requestUpdate(application) },
        savePreRestoreSnapshot = { json -> savePreRestoreSnapshotToInternalStorage(json) }
    )
    val rewardExclusionRuleManager: RewardExclusionRuleManager = RewardExclusionRuleManager(application)
    val cardPresetSyncManager: CardPresetSyncManager = CardPresetSyncManager(application)

    private val _selectedYearMonth = MutableStateFlow(DateAndCurrencyUtils.currentYearMonth())
    val selectedYearMonth: StateFlow<YearMonth> = _selectedYearMonth.asStateFlow()

    private val _selectedTheme = MutableStateFlow(WidgetThemePreferences.getSelectedTheme(application))
    val selectedTheme: StateFlow<WidgetTheme> = _selectedTheme.asStateFlow()

    private val _screenPrivacyEnabled = MutableStateFlow(AppSecurityPreferences.isScreenPrivacyEnabled(application))
    val screenPrivacyEnabled: StateFlow<Boolean> = _screenPrivacyEnabled.asStateFlow()

    private val _appLockEnabled = MutableStateFlow(AppSecurityPreferences.isAppLockEnabled(application))
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    private val _widgetHideAmountsEnabled = MutableStateFlow(AppSecurityPreferences.isWidgetHideAmountsEnabled(application))
    val widgetHideAmountsEnabled: StateFlow<Boolean> = _widgetHideAmountsEnabled.asStateFlow()

    private val _darkThemeMode = MutableStateFlow(AppSecurityPreferences.getDarkThemeMode(application))
    val darkThemeMode: StateFlow<String> = _darkThemeMode.asStateFlow()

    private val _navBarAutoHideOption = MutableStateFlow(AppSecurityPreferences.getNavBarAutoHideOption(application))
    val navBarAutoHideOption: StateFlow<NavBarAutoHideOption> = _navBarAutoHideOption.asStateFlow()

    private val _stockOcrBetaEnabled = MutableStateFlow(AppSecurityPreferences.isStockOcrBetaEnabled(application))
    val stockOcrBetaEnabled: StateFlow<Boolean> = _stockOcrBetaEnabled.asStateFlow()

    private val _globalNotice = MutableStateFlow<String?>(null)
    val globalNotice: StateFlow<String?> = _globalNotice.asStateFlow()

    @Volatile
    private var externalPickerLaunchedAtMs: Long = 0L

    /**
     * N2：App 鎖解鎖狀態只保存在「行程記憶體」中。
     * 旋轉螢幕等設定變更時 Activity 重建可沿用，但行程被系統回收後一律重新上鎖，
     * 不再寫入 savedInstanceState（API < 28 時 Bundle 可能被持久化於磁碟）。
     */
    @Volatile
    var sessionLockSnapshot: SessionLockSnapshot? = null

    fun selectYearMonth(yearMonth: YearMonth) {
        _selectedYearMonth.value = yearMonth
    }

    fun selectTheme(theme: WidgetTheme) {
        _selectedTheme.value = theme
        WidgetThemePreferences.setSelectedTheme(application, theme)
    }

    fun setScreenPrivacyEnabled(enabled: Boolean) {
        _screenPrivacyEnabled.value = enabled
        AppSecurityPreferences.setScreenPrivacyEnabled(application, enabled)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        _appLockEnabled.value = enabled
        AppSecurityPreferences.setAppLockEnabled(application, enabled)
        // S8：同步更新小工具隱私顯示（若使用者未手動鎖定小工具選項，開鎖即自動隱藏金額）
        _widgetHideAmountsEnabled.value = AppSecurityPreferences.isWidgetHideAmountsEnabled(application)
        ExpenseWidgetProvider.requestUpdate(application)
    }

    fun setWidgetHideAmountsEnabled(enabled: Boolean) {
        _widgetHideAmountsEnabled.value = enabled
        AppSecurityPreferences.setWidgetHideAmountsEnabled(application, enabled)
        ExpenseWidgetProvider.requestUpdate(application)
    }

    fun setDarkThemeMode(mode: String) {
        val safeMode = when (mode.uppercase()) {
            "LIGHT", "DARK", "SYSTEM" -> mode.uppercase()
            else -> "SYSTEM"
        }
        _darkThemeMode.value = safeMode
        AppSecurityPreferences.setDarkThemeMode(application, safeMode)
    }

    fun selectNavBarAutoHideOption(option: NavBarAutoHideOption) {
        _navBarAutoHideOption.value = option
        AppSecurityPreferences.setNavBarAutoHideOption(application, option)
    }

    fun setStockOcrBetaEnabled(enabled: Boolean) {
        _stockOcrBetaEnabled.value = enabled
        AppSecurityPreferences.setStockOcrBetaEnabled(application, enabled)
    }

    fun postGlobalNotice(message: String) {
        _globalNotice.value = message
    }

    fun clearGlobalNotice() {
        _globalNotice.value = null
    }

    /**
     * 開啟系統檔案／相簿選擇器前呼叫，避免停留超過 5 秒返回時立即觸發 App 鎖中斷體驗（最長寬限 3 分鐘）。
     */
    fun markExternalPickerLaunched() {
        externalPickerLaunchedAtMs = android.os.SystemClock.elapsedRealtime()
    }

    fun consumeExternalPickerGrace(): Boolean {
        val launchedAt = externalPickerLaunchedAtMs
        externalPickerLaunchedAtMs = 0L
        if (launchedAt <= 0L) return false
        return (android.os.SystemClock.elapsedRealtime() - launchedAt) <= EXTERNAL_PICKER_GRACE_MS
    }

    /**
     * N7：還原覆寫前自動將現有帳本快照存入私有內部目錄（保留最近 3 份），避免誤還原舊備份造成資料遺失。
     */
    private suspend fun savePreRestoreSnapshotToInternalStorage(json: String): String? =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                val dir = File(application.filesDir, PRE_RESTORE_DIR_NAME).apply { mkdirs() }
                val target = File(dir, "pre_restore_${System.currentTimeMillis()}.json")
                target.writeText(json, Charsets.UTF_8)
                val existing = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
                    ?.sortedByDescending { it.lastModified() }
                    .orEmpty()
                existing.drop(MAX_PRE_RESTORE_SNAPSHOTS).forEach { it.delete() }
                target.absolutePath
            }.getOrNull()
        }

    companion object {
        private const val EXTERNAL_PICKER_GRACE_MS = 3 * 60 * 1000L
        private const val PRE_RESTORE_DIR_NAME = "pre_restore_backups"
        private const val MAX_PRE_RESTORE_SNAPSHOTS = 3
    }
}

data class SessionLockSnapshot(
    val isUnlocked: Boolean,
    val hasUnlockedOnce: Boolean,
    val backgroundedAtElapsedMs: Long
)

class AccountingApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        DailyReminderNotifier.ensureChannel(this)
        DailyReminderScheduler.rescheduleIfEnabled(this)
        StockPnlNotifier.ensureChannel(this)
        StockPnlScheduler.rescheduleIfEnabled(this)
        AppUpdateNotifier.ensureChannel(this)
        AppUpdateScheduler.rescheduleIfEnabled(this)
        RecurringExpenseScheduler.ensureScheduled(this)
        BackgroundSyncScheduler.ensureScheduled(this)
        ExpenseWidgetProvider.scheduleMidnightRefreshIfNeeded(this)

        applicationScope.launch {
            container.rewardExclusionRuleManager.loadCachedRules()
            container.cardPresetSyncManager.loadCachedCatalog()
            container.repository.ensureSeeded()
            runInitialSubcategoryNoteBackfillIfNeeded()
            runOneTimeLegacyDataRepairIfNeeded()
            val posted = container.repository.processDueRecurringExpenses().getOrDefault(0)
            if (posted > 0) {
                ExpenseWidgetProvider.requestUpdate(this@AccountingApplication)
            }
        }
    }

    private suspend fun runInitialSubcategoryNoteBackfillIfNeeded() {
        val prefs = getSharedPreferences(PREFS_MIGRATIONS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SUBCATEGORY_NOTE_BACKFILL_V1, false)) return
        container.repository.autoClassifyUncategorizedFromNotes()
            .onSuccess {
                prefs.edit().putBoolean(KEY_SUBCATEGORY_NOTE_BACKFILL_V1, true).apply()
            }
    }

    private suspend fun runOneTimeLegacyDataRepairIfNeeded() {
        val prefs = getSharedPreferences(PREFS_MIGRATIONS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_LEGACY_TX_REPAIR_V1, false)) {
            // N1：已完成過一次全量修復，帳戶頁自動同步不再重複掃描所有交易
            container.repository.markLegacyRepairScanCompleted()
            return
        }
        container.repository.syncAccountBalancesAndRepairLegacyData(forceFullScan = true)
            .onSuccess {
                prefs.edit().putBoolean(KEY_LEGACY_TX_REPAIR_V1, true).apply()
            }
    }

    companion object {
        private const val PREFS_MIGRATIONS = "accounting_internal_migrations"
        private const val KEY_SUBCATEGORY_NOTE_BACKFILL_V1 = "subcategory_note_backfill_v1"
        private const val KEY_LEGACY_TX_REPAIR_V1 = "legacy_tx_repair_v1"
    }
}
