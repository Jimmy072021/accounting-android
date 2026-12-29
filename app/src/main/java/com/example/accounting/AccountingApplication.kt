package com.example.accounting

import android.app.Application
import android.net.Uri
import androidx.core.content.edit
import com.example.accounting.data.backup.AutoBackupConfig
import com.example.accounting.data.backup.AutoBackupFrequency
import com.example.accounting.data.backup.AutoBackupPreferences
import com.example.accounting.data.backup.AutoBackupRetention
import com.example.accounting.data.backup.SafAutoBackupStorage
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.remote.CardPresetSyncManager
import com.example.accounting.data.remote.RewardExclusionRuleManager
import com.example.accounting.data.remote.StockTaxRuleSyncManager
import com.example.accounting.data.repository.AccountingRepository
import com.example.accounting.domain.calculator.AssetAllocationTarget
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.notification.AppUpdateNotifier
import com.example.accounting.notification.AppUpdateScheduler
import com.example.accounting.notification.AutoBackupExecutor
import com.example.accounting.notification.AutoBackupNotifier
import com.example.accounting.notification.AutoBackupOutcome
import com.example.accounting.notification.AutoBackupScheduler
import com.example.accounting.notification.BackgroundSyncScheduler
import com.example.accounting.notification.DailyReminderNotifier
import com.example.accounting.notification.DailyReminderScheduler
import com.example.accounting.notification.RecurringExpenseScheduler
import com.example.accounting.notification.StockPnlNotifier
import com.example.accounting.notification.StockPnlScheduler
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.security.AssetAllocationPreferences
import com.example.accounting.security.AutoBackupPasswordVault
import com.example.accounting.security.DatabaseKeyUnwrapException
import com.example.accounting.security.NavBarAutoHideOption
import com.example.accounting.security.PreRestoreSnapshotStore
import com.example.accounting.widget.ExpenseWidgetProvider
import com.example.accounting.widget.WidgetTheme
import com.example.accounting.widget.WidgetThemePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.YearMonth
import kotlin.time.Duration.Companion.milliseconds

class AppContainer(
    private val application: Application,
    databaseOverride: AccountingDatabase? = null
) {
    private val database: AccountingDatabase = databaseOverride ?: AccountingDatabase.getInstance(application)

    /**
     * 啟動效能最佳化：於背景 IO 執行緒預熱 SQLCipher 連線（完成 PBKDF2 金鑰衍生與開庫），
     * 讓首頁 Room Flow 訂閱時可直接命中已開啟的連線，大幅縮短冷啟動白屏與等待時間。
     * 注意：不可吞掉開庫或 `onOpen` 驗證例外，確保損毀／明文檔頭異常能正確進入恢復畫面。
     */
    internal fun preWarmDatabase() {
        database.openHelper.readableDatabase
    }
    private val _stockValuationConfig = MutableStateFlow(AppSecurityPreferences.getStockValuationConfig(application))
    val stockValuationConfig: StateFlow<StockValuationConfig> = _stockValuationConfig.asStateFlow()

    private val _assetAllocationTarget = MutableStateFlow(AssetAllocationPreferences.getTarget(application))
    val assetAllocationTarget: StateFlow<AssetAllocationTarget> = _assetAllocationTarget.asStateFlow()

    val repository: AccountingRepository = AccountingRepository(
        database = database,
        onTransactionsChanged = {
            AutoBackupPreferences.markDataMutated(application)
            ExpenseWidgetProvider.requestUpdate(application)
        },
        savePreRestoreSnapshot = { json -> savePreRestoreSnapshotToInternalStorage(json) },
        clearPreRestoreSnapshots = { clearPreRestoreSnapshotsFromInternalStorage() },
        stockValuationConfigProvider = { _stockValuationConfig.value },
        assetAllocationTargetProvider = { _assetAllocationTarget.value },
        onRestoreAssetAllocationTarget = { restored ->
            val sanitized = restored.sanitizedOrDefault()
            _assetAllocationTarget.value = sanitized
            AssetAllocationPreferences.setTarget(application, sanitized)
        }
    )
    val rewardExclusionRuleManager: RewardExclusionRuleManager = RewardExclusionRuleManager(application)
    val cardPresetSyncManager: CardPresetSyncManager = CardPresetSyncManager(application)
    val stockTaxRuleSyncManager: StockTaxRuleSyncManager = StockTaxRuleSyncManager(application)

    private val _selectedYearMonth = MutableStateFlow(DateAndCurrencyUtils.currentYearMonth())
    val selectedYearMonth: StateFlow<YearMonth> = _selectedYearMonth.asStateFlow()

    private val _selectedTheme = MutableStateFlow(WidgetThemePreferences.getSelectedTheme(application))
    val selectedTheme: StateFlow<WidgetTheme> = _selectedTheme.asStateFlow()

    private val _screenPrivacyEnabled = MutableStateFlow(AppSecurityPreferences.isScreenPrivacyEnabled(application))
    val screenPrivacyEnabled: StateFlow<Boolean> = _screenPrivacyEnabled.asStateFlow()

    private val _appLockEnabled = MutableStateFlow(AppSecurityPreferences.isAppLockEnabled(application))
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    private val _appLockAllowWeakBiometricEnabled = MutableStateFlow(
        AppSecurityPreferences.isAppLockAllowWeakBiometricEnabled(application)
    )
    val appLockAllowWeakBiometricEnabled: StateFlow<Boolean> = _appLockAllowWeakBiometricEnabled.asStateFlow()

    private val _widgetHideAmountsEnabled = MutableStateFlow(AppSecurityPreferences.isWidgetHideAmountsEnabled(application))
    val widgetHideAmountsEnabled: StateFlow<Boolean> = _widgetHideAmountsEnabled.asStateFlow()

    private val _backgroundSyncEnabled = MutableStateFlow(AppSecurityPreferences.isBackgroundSyncEnabled(application))
    val backgroundSyncEnabled: StateFlow<Boolean> = _backgroundSyncEnabled.asStateFlow()

    private val _darkThemeMode = MutableStateFlow(AppSecurityPreferences.getDarkThemeMode(application))
    val darkThemeMode: StateFlow<String> = _darkThemeMode.asStateFlow()

    private val _navBarAutoHideOption = MutableStateFlow(AppSecurityPreferences.getNavBarAutoHideOption(application))
    val navBarAutoHideOption: StateFlow<NavBarAutoHideOption> = _navBarAutoHideOption.asStateFlow()

    private val _stockOcrBetaEnabled = MutableStateFlow(
        com.example.accounting.data.ocr.StockScreenshotOcrEngine.isOcrAvailableInBuild &&
            AppSecurityPreferences.isStockOcrBetaEnabled(application)
    )
    val stockOcrBetaEnabled: StateFlow<Boolean> = _stockOcrBetaEnabled.asStateFlow()

    private val _autoBackupConfig = MutableStateFlow(AutoBackupPreferences.getConfig(application))
    val autoBackupConfig: StateFlow<AutoBackupConfig> = _autoBackupConfig.asStateFlow()

    private val _hasAutoBackupPassword = MutableStateFlow(AutoBackupPasswordVault.hasPassword(application))
    val hasAutoBackupPassword: StateFlow<Boolean> = _hasAutoBackupPassword.asStateFlow()

    private val _hasAutoBackupFolderPermission = MutableStateFlow(
        checkAutoBackupFolderPermission(_autoBackupConfig.value)
    )
    val hasAutoBackupFolderPermission: StateFlow<Boolean> = _hasAutoBackupFolderPermission.asStateFlow()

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
        _widgetHideAmountsEnabled.value = AppSecurityPreferences.isWidgetHideAmountsEnabled(application)
        ExpenseWidgetProvider.requestUpdate(application)
    }

    fun setAppLockAllowWeakBiometricEnabled(enabled: Boolean) {
        _appLockAllowWeakBiometricEnabled.value = enabled
        AppSecurityPreferences.setAppLockAllowWeakBiometricEnabled(application, enabled)
    }

    fun setWidgetHideAmountsEnabled(enabled: Boolean) {
        _widgetHideAmountsEnabled.value = enabled
        AppSecurityPreferences.setWidgetHideAmountsEnabled(application, enabled)
        ExpenseWidgetProvider.requestUpdate(application)
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        _backgroundSyncEnabled.value = enabled
        AppSecurityPreferences.setBackgroundSyncEnabled(application, enabled)
        BackgroundSyncScheduler.syncScheduleWithPreference(application, enabled)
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
        val effective = enabled && com.example.accounting.data.ocr.StockScreenshotOcrEngine.isOcrAvailableInBuild
        _stockOcrBetaEnabled.value = effective
        AppSecurityPreferences.setStockOcrBetaEnabled(application, effective)
    }

    fun setStockValuationConfig(config: StockValuationConfig) {
        val sanitized = config.sanitized()
        _stockValuationConfig.value = sanitized
        AppSecurityPreferences.setStockValuationConfig(application, sanitized)
    }

    fun setAssetAllocationTarget(target: AssetAllocationTarget) {
        val sanitized = target.sanitizedOrDefault()
        _assetAllocationTarget.value = sanitized
        AssetAllocationPreferences.setTarget(application, sanitized)
        AutoBackupPreferences.markDataMutated(application)
    }

    fun postGlobalNotice(message: String) {
        _globalNotice.value = message
    }

    fun clearGlobalNotice() {
        _globalNotice.value = null
    }

    /**
     * 開啟系統檔案／相簿選擇器前呼叫，避免操作系統檔案選擇器超過 5 秒返回時立即觸發 App 鎖中斷體驗
     * （單次消費，最長寬限 60 秒；逾時或重啟後一律重新上鎖）。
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
     * D-01：列出本機留存的還原前安全快照。
     */
    suspend fun listPreRestoreSnapshots(): List<com.example.accounting.security.PreRestoreSnapshotInfo> =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                PreRestoreSnapshotStore.listSnapshots(application)
            }.getOrDefault(emptyList())
        }

    /**
     * D-01：解密並讀取指定檔名的還原前安全快照 JSON。
     */
    suspend fun readPreRestoreSnapshotJson(fileName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                PreRestoreSnapshotStore.readDecryptedSnapshot(application, fileName).getOrThrow()
            }
        }

    /**
     * D-01：刪除指定的單一還原前安全快照。
     */
    suspend fun deletePreRestoreSnapshot(fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                PreRestoreSnapshotStore.deleteSnapshot(application, fileName)
            }.getOrDefault(false)
        }

    private fun checkAutoBackupFolderPermission(config: AutoBackupConfig): Boolean {
        val rawUri = config.treeUriString ?: return false
        return runCatching {
            SafAutoBackupStorage.hasPersistedReadWritePermission(application, Uri.parse(rawUri))
        }.getOrDefault(false)
    }

    fun refreshAutoBackupState() {
        val cfg = AutoBackupPreferences.getConfig(application)
        _autoBackupConfig.value = cfg
        _hasAutoBackupPassword.value = AutoBackupPasswordVault.hasPassword(application)
        _hasAutoBackupFolderPermission.value = checkAutoBackupFolderPermission(cfg)
    }

    fun saveAutoBackupFolder(treeUri: Uri): Result<String> {
        val current = AutoBackupPreferences.getConfig(application)
        val permResult = SafAutoBackupStorage.takePersistableReadWritePermission(
            context = application,
            treeUri = treeUri,
            previousTreeUriString = current.treeUriString
        )
        if (permResult.isFailure) {
            return Result.failure(permResult.exceptionOrNull() ?: SecurityException("無法取得資料夾存取權限"))
        }
        val displayName = SafAutoBackupStorage.resolveFolderDisplayName(application, treeUri)
        AutoBackupPreferences.saveFolder(application, treeUri.toString(), displayName)
        refreshAutoBackupState()
        if (AutoBackupPreferences.getConfig(application).enabled) {
            AutoBackupScheduler.rescheduleIfEnabled(application, replaceExisting = true)
        }
        return Result.success(displayName)
    }

    fun saveAutoBackupPassword(password: CharArray): Result<Unit> {
        val res = AutoBackupPasswordVault.savePassword(application, password)
        refreshAutoBackupState()
        return res
    }

    fun clearAutoBackupPasswordAndDisable() {
        AutoBackupPasswordVault.clearPassword(application)
        AutoBackupPreferences.setEnabled(application, false)
        AutoBackupScheduler.cancel(application)
        refreshAutoBackupState()
    }

    fun setAutoBackupEnabled(enabled: Boolean): Result<Unit> {
        if (enabled) {
            val cfg = AutoBackupPreferences.getConfig(application)
            if (!cfg.hasFolder) {
                return Result.failure(IllegalStateException("請先選擇自動備份資料夾"))
            }
            if (!AutoBackupPasswordVault.hasPassword(application)) {
                return Result.failure(IllegalStateException("請先設定自動備份加密密碼"))
            }
        }
        AutoBackupPreferences.setEnabled(application, enabled)
        if (enabled) {
            AutoBackupScheduler.rescheduleIfEnabled(application, replaceExisting = true)
        } else {
            AutoBackupScheduler.cancel(application)
        }
        refreshAutoBackupState()
        return Result.success(Unit)
    }

    fun setAutoBackupFrequency(frequency: AutoBackupFrequency) {
        AutoBackupPreferences.setFrequency(application, frequency)
        refreshAutoBackupState()
        if (AutoBackupPreferences.getConfig(application).enabled) {
            AutoBackupScheduler.rescheduleIfEnabled(application, replaceExisting = true)
        }
    }

    fun setAutoBackupRetention(retention: AutoBackupRetention) {
        AutoBackupPreferences.setRetention(application, retention)
        refreshAutoBackupState()
    }

    suspend fun runAutoBackupNow(): AutoBackupOutcome = withContext(Dispatchers.IO) {
        val outcome = AutoBackupExecutor.runBackup(
            context = application,
            buildFullBackupJson = { repository.buildFullBackupJson() },
            force = true
        )
        refreshAutoBackupState()
        outcome
    }

    /**
     * P1：還原覆寫前先以 Keystore AES-256-GCM + GZIP 加密存至 `noBackupFilesDir`（不進入雲端備份），
     * 同時主動清理舊版遺留於 `filesDir` 的明文快照。
     */
    private suspend fun savePreRestoreSnapshotToInternalStorage(json: String): String? =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                PreRestoreSnapshotStore.saveEncryptedSnapshot(application, json)
            }.getOrNull()
        }

    /**
     * P2：重置所有資料時同步清除所有還原前安全快照。
     */
    private suspend fun clearPreRestoreSnapshotsFromInternalStorage() =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                PreRestoreSnapshotStore.clearAllSnapshots(application)
            }
        }

    companion object {
        internal const val EXTERNAL_PICKER_GRACE_MS = 60_000L
    }
}

data class SessionLockSnapshot(
    val isUnlocked: Boolean,
    val hasUnlockedOnce: Boolean,
    val backgroundedAtElapsedMs: Long
)

sealed interface AppInitState {
    data object Loading : AppInitState
    data class Ready(val container: AppContainer) : AppInitState
    data class Failed(val error: Throwable) : AppInitState
}

class AccountingApplication : Application() {

    lateinit var container: AppContainer
        private set

    /** S1：若啟動時 Android Keystore 無法解鎖既有 SQLCipher 金鑰或加密遷移異常，保留明確錯誤供 MainActivity 顯示恢復畫面 */
    @Volatile
    var databaseInitError: Throwable? = null
        private set

    private val _initState = MutableStateFlow<AppInitState>(AppInitState.Loading)
    val initState: StateFlow<AppInitState> = _initState.asStateFlow()

    val isContainerReady: Boolean
        get() = ::container.isInitialized && databaseInitError == null

    /**
     * R-01：供背景 Workers、BroadcastReceiver 與小工具安全取得容器；
     * 當資料庫金鑰尚未解鎖時回傳 null 而不是拋出 UninitializedPropertyAccessException。
     */
    fun getContainerOrNull(): AppContainer? =
        if (isContainerReady) container else null

    /**
     * 供協程背景任務（Workers／BroadcastReceiver／小工具）等待非同步冷啟動初始化完成；
     * 若初始化失敗或已標記錯誤則立即回傳 null（遵守 R-01 安全退避原則）。
     */
    suspend fun awaitContainerOrNull(timeoutMs: Long = 8_000L): AppContainer? {
        if (databaseInitError != null) return null
        getContainerOrNull()?.let { return it }
        val settled = withTimeoutOrNull(timeoutMs.milliseconds) {
            initState.first { it !is AppInitState.Loading }
        }
        if (databaseInitError != null) return null
        return (settled as? AppInitState.Ready)?.container
    }

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // 啟動效能最佳化：將 SQLCipher 原生函式庫載入、Keystore 解包與 PBKDF2 開庫全部移至背景 IO 執行緒，
        // 與 MainActivity／Compose 首幀繪製並行，消除打開 App 時的主執行緒卡頓。
        applicationScope.launch {
            tryInitializeContainer()
        }
    }

    suspend fun retryInitializeContainerAsync(): Boolean = withContext(Dispatchers.IO) {
        tryInitializeContainer()
    }

    @Synchronized
    fun tryInitializeContainer(): Boolean {
        if (::container.isInitialized && databaseInitError == null) {
            if (_initState.value !is AppInitState.Ready) {
                _initState.value = AppInitState.Ready(container)
            }
            return true
        }
        return try {
            val built = AppContainer(this)
            // 先在背景完成 SQLCipher 首次開庫（PBKDF2 金鑰衍生），再切入首頁即可秒載入明細
            built.preWarmDatabase()
            container = built
            databaseInitError = null
            _initState.value = AppInitState.Ready(built)
            scheduleBackgroundJobsAndSeedDeferred()
            true
        } catch (err: DatabaseKeyUnwrapException) {
            AccountingDatabase.closeAndResetInstance()
            databaseInitError = err
            _initState.value = AppInitState.Failed(err)
            false
        } catch (err: IllegalStateException) {
            // R-01：捕捉加密升級中斷／檔案驗證失敗等 IllegalStateException，優雅進入恢復畫面
            AccountingDatabase.closeAndResetInstance()
            databaseInitError = err
            _initState.value = AppInitState.Failed(err)
            false
        } catch (err: android.database.SQLException) {
            // 捕捉 SQLCipher 開庫失敗（例如磁碟檔毀損或金鑰與密文不符），重置單例並優雅進入恢復畫面
            AccountingDatabase.closeAndResetInstance()
            val wrapped = DatabaseKeyUnwrapException(
                "無法以目前金鑰開啟加密帳本（可能資料庫檔案已損毀或系統金鑰已異動）：${err.message}",
                err
            )
            databaseInitError = wrapped
            _initState.value = AppInitState.Failed(wrapped)
            false
        }
    }

    /**
     * R-02：於使用者明確確認後，將無法解鎖的舊資料庫與相關 WAL/SHM 檔移至 `noBackupFilesDir/corrupted_db_quarantine/` 隔離保留，
     * 清除失效的金鑰包裝槽與單例後重新初始化全新加密資料庫。
     */
    @Synchronized
    fun archiveCorruptedDatabaseAndReinitialize(): Result<Unit> = runCatching {
        AccountingDatabase.closeAndResetInstance()
        val dbFile = getDatabasePath(AccountingDatabase.DATABASE_NAME)
        val quarantineDir = java.io.File(
            noBackupFilesDir,
            "corrupted_db_quarantine/${System.currentTimeMillis()}"
        )
        val candidateFiles = listOf(
            dbFile,
            java.io.File("${dbFile.absolutePath}-wal"),
            java.io.File("${dbFile.absolutePath}-shm"),
            java.io.File("${dbFile.absolutePath}-journal"),
            java.io.File("${dbFile.absolutePath}.sqlcipher_tmp"),
            java.io.File("${dbFile.absolutePath}.plain_bak")
        )
        val existing = candidateFiles.filter { it.exists() }
        if (existing.isNotEmpty()) {
            quarantineDir.mkdirs()
            existing.forEach { src ->
                val dst = java.io.File(quarantineDir, src.name)
                if (!src.renameTo(dst)) {
                    src.copyTo(dst, overwrite = true)
                    check(src.delete()) { "無法移出損壞資料庫檔：${src.name}" }
                }
            }
        }
        com.example.accounting.security.DatabasePassphraseManager.clearWrappedKeySlotsForExplicitReset(this)
        databaseInitError = null
        check(tryInitializeContainer()) {
            databaseInitError?.message ?: "重建加密資料庫失敗"
        }
    }

    /**
     * R-02：先驗證備份快照合法，再隔離無法解鎖的舊資料庫、建立新加密資料庫並立即還原備份。
     */
    suspend fun reinitializeAndRestoreFromBackup(
        snapshot: com.example.accounting.data.backup.FullBackupSnapshot
    ): Result<com.example.accounting.data.repository.RestoreBackupReport> =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                require(snapshot.accounts.isNotEmpty() || snapshot.categories.isNotEmpty()) {
                    "備份檔中沒有有效的帳戶或分類資料，已中止重建以保留原檔案"
                }
                archiveCorruptedDatabaseAndReinitialize().getOrThrow()
                val readyContainer = getContainerOrNull()
                    ?: throw IllegalStateException("重新初始化資料庫容器失敗")
                readyContainer.repository.restoreFromFullBackup(snapshot).getOrThrow()
            }
        }

    /**
     * 啟動效能最佳化：通知頻道、WorkManager／AlarmManager 排程、快取規則解析與一次性遷移
     * 皆延後至背景執行緒且短暫禮讓首頁首次 SQL 查詢，避免冷啟動搶佔主執行緒與 SQLite 資源。
     */
    private fun scheduleBackgroundJobsAndSeedDeferred() {
        applicationScope.launch {
            // 優先確認初始資料存在（老用戶走唯讀快路徑 <1ms，新安裝立即建好預設帳戶與分類）
            runCatchingCancellable { container.repository.ensureSeeded() }

            // 禮讓首頁明細與餘額查詢完成後，再執行次要背景排程與快取載入
            delay(350L)

            runCatchingCancellable { PreRestoreSnapshotStore.purgeLegacyPlaintextDir(this@AccountingApplication) }
            runCatchingCancellable {
                DailyReminderNotifier.ensureChannel(this@AccountingApplication)
                DailyReminderScheduler.rescheduleIfEnabled(this@AccountingApplication)
                StockPnlNotifier.ensureChannel(this@AccountingApplication)
                StockPnlScheduler.rescheduleIfEnabled(this@AccountingApplication)
                AppUpdateNotifier.ensureChannel(this@AccountingApplication)
                AppUpdateScheduler.rescheduleIfEnabled(this@AccountingApplication)
                RecurringExpenseScheduler.ensureScheduled(this@AccountingApplication)
                BackgroundSyncScheduler.ensureScheduled(this@AccountingApplication)
                AutoBackupNotifier.ensureChannel(this@AccountingApplication)
                AutoBackupScheduler.rescheduleIfEnabled(this@AccountingApplication)
                ExpenseWidgetProvider.scheduleMidnightRefreshIfNeeded(this@AccountingApplication)
            }

            runCatchingCancellable { container.rewardExclusionRuleManager.loadCachedRules() }
            runCatchingCancellable { container.cardPresetSyncManager.loadCachedCatalog() }
            runCatchingCancellable { container.stockTaxRuleSyncManager.loadCachedRules() }
            runCatchingCancellable { runInitialSubcategoryNoteBackfillIfNeeded() }
            runCatchingCancellable { runOneTimeLegacyDataRepairIfNeeded() }
            val posted = runCatchingCancellable {
                container.repository.processDueRecurringExpenses().getOrDefault(0)
            }.getOrDefault(0)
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
                prefs.edit { putBoolean(KEY_SUBCATEGORY_NOTE_BACKFILL_V1, true) }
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
                prefs.edit { putBoolean(KEY_LEGACY_TX_REPAIR_V1, true) }
            }
    }

    companion object {
        private const val PREFS_MIGRATIONS = "accounting_internal_migrations"
        private const val KEY_SUBCATEGORY_NOTE_BACKFILL_V1 = "subcategory_note_backfill_v1"
        private const val KEY_LEGACY_TX_REPAIR_V1 = "legacy_tx_repair_v1"
    }
}
