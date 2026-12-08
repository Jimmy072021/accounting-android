package com.example.accounting

import android.app.Application
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.remote.AppUpdateChecker
import com.example.accounting.data.remote.CardPresetSyncManager
import com.example.accounting.data.remote.RewardExclusionRuleManager
import com.example.accounting.data.repository.AccountingRepository
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.notification.AppUpdateNotifier
import com.example.accounting.notification.AppUpdateScheduler
import com.example.accounting.notification.DailyReminderNotifier
import com.example.accounting.notification.DailyReminderScheduler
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
import java.time.YearMonth

class AppContainer(private val application: Application) {
    private val database: AccountingDatabase = AccountingDatabase.getInstance(application)
    val repository: AccountingRepository = AccountingRepository(
        database = database,
        onTransactionsChanged = { ExpenseWidgetProvider.requestUpdate(application) }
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

    private val _navBarAutoHideOption = MutableStateFlow(AppSecurityPreferences.getNavBarAutoHideOption(application))
    val navBarAutoHideOption: StateFlow<NavBarAutoHideOption> = _navBarAutoHideOption.asStateFlow()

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
    }

    fun selectNavBarAutoHideOption(option: NavBarAutoHideOption) {
        _navBarAutoHideOption.value = option
        AppSecurityPreferences.setNavBarAutoHideOption(application, option)
    }
}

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
        applicationScope.launch {
            container.rewardExclusionRuleManager.loadCachedRules()
            container.cardPresetSyncManager.loadCachedCatalog()
            container.repository.ensureSeeded()
            runInitialSubcategoryNoteBackfillIfNeeded()
            container.repository.processDueRecurringExpenses()
            container.repository.syncAccountBalancesAndRepairLegacyData()
            ExpenseWidgetProvider.requestUpdate(this@AccountingApplication)
            container.repository.refreshAllStockPricesIfStale()
            container.rewardExclusionRuleManager.syncIfStale()
            container.cardPresetSyncManager.syncIfStale()
            AppUpdateChecker.checkAndNotifyIfNeeded(
                context = this@AccountingApplication,
                respectStartupCooldown = true
            )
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

    companion object {
        private const val PREFS_MIGRATIONS = "accounting_internal_migrations"
        private const val KEY_SUBCATEGORY_NOTE_BACKFILL_V1 = "subcategory_note_backfill_v1"
    }
}
