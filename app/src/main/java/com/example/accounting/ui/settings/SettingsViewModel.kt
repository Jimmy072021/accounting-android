package com.example.accounting.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
import com.example.accounting.data.backup.AutoBackupConfig
import com.example.accounting.data.backup.AutoBackupFrequency
import com.example.accounting.data.backup.AutoBackupRetention
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.notification.AutoBackupOutcome
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.security.NavBarAutoHideOption
import com.example.accounting.security.PreRestoreSnapshotInfo
import com.example.accounting.widget.WidgetTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class BackupTransferState(
    val pendingEncryptedBackupRaw: String? = null,
    val decryptErrorMessage: String? = null,
    val isDecryptingBackup: Boolean = false,
    val pendingRestoreBackup: FullBackupSnapshot? = null
)

data class AutoBackupUiState(
    val config: AutoBackupConfig = AutoBackupConfig(),
    val hasPassword: Boolean = false,
    val hasValidFolderPermission: Boolean = false,
    val isRunningNow: Boolean = false
)

data class SettingsUiState(
    val selectedTheme: WidgetTheme = WidgetTheme.SAGE,
    val darkThemeMode: String = AppSecurityPreferences.DARK_MODE_SYSTEM,
    val screenPrivacyEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val appLockAllowWeakBiometricEnabled: Boolean = false,
    val widgetHideAmountsEnabled: Boolean = true,
    val backgroundSyncEnabled: Boolean = true,
    val navBarAutoHideOption: NavBarAutoHideOption = NavBarAutoHideOption.DEFAULT,
    val stockOcrBetaEnabled: Boolean = false,
    val selectedCategoryType: CategoryType = CategoryType.EXPENSE,
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val incomeCategories: List<CategoryEntity> = emptyList(),
    val subcategoriesByCategory: Map<Long, List<SubcategoryEntity>> = emptyMap(),
    val feedbackMessage: String? = null
)

class SettingsViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    private val repository = appContainer.repository
    private val selectedTypeFlow = MutableStateFlow(CategoryType.EXPENSE)
    private val feedbackMessageFlow = MutableStateFlow<String?>(null)
    private val _backupTransferState = MutableStateFlow(BackupTransferState())
    val backupTransferState: StateFlow<BackupTransferState> = _backupTransferState.asStateFlow()

    /** D-01：本機留存的還原前安全快照清單 */
    private val _preRestoreSnapshots = MutableStateFlow<List<PreRestoreSnapshotInfo>>(emptyList())
    val preRestoreSnapshots: StateFlow<List<PreRestoreSnapshotInfo>> = _preRestoreSnapshots.asStateFlow()

    private val isRunningAutoBackupNowFlow = MutableStateFlow(false)

    val autoBackupUiState: StateFlow<AutoBackupUiState> = combine(
        appContainer.autoBackupConfig,
        appContainer.hasAutoBackupPassword,
        appContainer.hasAutoBackupFolderPermission,
        isRunningAutoBackupNowFlow
    ) { config, hasPassword, hasFolderPerm, runningNow ->
        AutoBackupUiState(
            config = config,
            hasPassword = hasPassword,
            hasValidFolderPermission = hasFolderPerm,
            isRunningNow = runningNow
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AutoBackupUiState(
            config = appContainer.autoBackupConfig.value,
            hasPassword = appContainer.hasAutoBackupPassword.value,
            hasValidFolderPermission = appContainer.hasAutoBackupFolderPermission.value
        )
    )

    @Volatile
    private var pendingExportPasswordChars: CharArray? = null

    init {
        refreshPreRestoreSnapshots()
    }

    override fun onCleared() {
        clearPendingExportPassword()
    }

    private fun clearPendingExportPassword() {
        pendingExportPasswordChars?.fill('\u0000')
        pendingExportPasswordChars = null
    }

    private val categoriesFlow = combine(
        repository.observeCategories(CategoryType.EXPENSE),
        repository.observeCategories(CategoryType.INCOME),
        repository.observeAllSubcategories()
    ) { expenseCats, incomeCats, allSubs ->
        Triple(expenseCats, incomeCats, allSubs.groupBy { it.categoryId })
    }

    private val primaryPrefsFlow = combine(
        appContainer.selectedTheme,
        appContainer.darkThemeMode,
        appContainer.screenPrivacyEnabled,
        appContainer.appLockEnabled,
        appContainer.widgetHideAmountsEnabled
    ) { selectedTheme, darkThemeMode, screenPrivacy, appLock, widgetHideAmounts ->
        PrimaryPrefsSnapshot(
            selectedTheme = selectedTheme,
            darkThemeMode = darkThemeMode,
            screenPrivacyEnabled = screenPrivacy,
            appLockEnabled = appLock,
            widgetHideAmountsEnabled = widgetHideAmounts
        )
    }

    private val prefsFlow = combine(
        primaryPrefsFlow,
        appContainer.appLockAllowWeakBiometricEnabled,
        appContainer.backgroundSyncEnabled,
        appContainer.navBarAutoHideOption,
        appContainer.stockOcrBetaEnabled
    ) { primary, allowWeakBiometric, backgroundSync, navBarAutoHide, stockOcrBeta ->
        SettingsPrefsSnapshot(
            selectedTheme = primary.selectedTheme,
            darkThemeMode = primary.darkThemeMode,
            screenPrivacyEnabled = primary.screenPrivacyEnabled,
            appLockEnabled = primary.appLockEnabled,
            appLockAllowWeakBiometricEnabled = allowWeakBiometric,
            widgetHideAmountsEnabled = primary.widgetHideAmountsEnabled,
            backgroundSyncEnabled = backgroundSync,
            navBarAutoHideOption = navBarAutoHide,
            stockOcrBetaEnabled = stockOcrBeta
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsFlow,
        selectedTypeFlow,
        categoriesFlow,
        feedbackMessageFlow
    ) { prefs, selectedType, catTriple, message ->
        SettingsUiState(
            selectedTheme = prefs.selectedTheme,
            darkThemeMode = prefs.darkThemeMode,
            screenPrivacyEnabled = prefs.screenPrivacyEnabled,
            appLockEnabled = prefs.appLockEnabled,
            appLockAllowWeakBiometricEnabled = prefs.appLockAllowWeakBiometricEnabled,
            widgetHideAmountsEnabled = prefs.widgetHideAmountsEnabled,
            backgroundSyncEnabled = prefs.backgroundSyncEnabled,
            navBarAutoHideOption = prefs.navBarAutoHideOption,
            stockOcrBetaEnabled = prefs.stockOcrBetaEnabled,
            selectedCategoryType = selectedType,
            expenseCategories = catTriple.first,
            incomeCategories = catTriple.second,
            subcategoriesByCategory = catTriple.third,
            feedbackMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            selectedTheme = appContainer.selectedTheme.value,
            darkThemeMode = appContainer.darkThemeMode.value,
            screenPrivacyEnabled = appContainer.screenPrivacyEnabled.value,
            appLockEnabled = appContainer.appLockEnabled.value,
            appLockAllowWeakBiometricEnabled = appContainer.appLockAllowWeakBiometricEnabled.value,
            widgetHideAmountsEnabled = appContainer.widgetHideAmountsEnabled.value,
            backgroundSyncEnabled = appContainer.backgroundSyncEnabled.value,
            navBarAutoHideOption = appContainer.navBarAutoHideOption.value,
            stockOcrBetaEnabled = appContainer.stockOcrBetaEnabled.value
        )
    )

    fun selectTheme(theme: WidgetTheme) {
        appContainer.selectTheme(theme)
        feedbackMessageFlow.value = "已套用「${theme.displayName}」主題（App 與小工具同步更新）"
    }

    fun selectDarkThemeMode(mode: String) {
        appContainer.setDarkThemeMode(mode)
        val label = when (mode) {
            AppSecurityPreferences.DARK_MODE_DARK -> "深色模式"
            AppSecurityPreferences.DARK_MODE_LIGHT -> "淺色模式"
            else -> "跟隨系統"
        }
        feedbackMessageFlow.value = "外觀模式已切換為「$label」"
    }

    fun setScreenPrivacyEnabled(enabled: Boolean) {
        appContainer.setScreenPrivacyEnabled(enabled)
        feedbackMessageFlow.value = if (enabled) {
            "已開啟防截圖與隱私保護（切換 App 時會自動隱藏畫面）"
        } else {
            "已關閉防截圖與隱私保護"
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        appContainer.setAppLockEnabled(enabled)
        feedbackMessageFlow.value = if (enabled) {
            "已開啟 App 生物辨識／裝置密碼鎖"
        } else {
            "已關閉 App 生物辨識鎖"
        }
    }

    fun setAppLockAllowWeakBiometricEnabled(enabled: Boolean) {
        appContainer.setAppLockAllowWeakBiometricEnabled(enabled)
        feedbackMessageFlow.value = if (enabled) {
            "已允許使用 2D 臉部辨識解鎖 App（較低安全性，僅限前景解鎖）"
        } else {
            "已恢復強生物辨識（BIOMETRIC_STRONG + CryptoObject）與裝置密碼嚴格模式"
        }
    }

    fun setWidgetHideAmountsEnabled(enabled: Boolean) {
        appContainer.setWidgetHideAmountsEnabled(enabled)
        feedbackMessageFlow.value = if (enabled) {
            "已開啟桌面小工具金額隱藏，桌面僅顯示遮蔽符號"
        } else {
            "已關閉桌面小工具金額隱藏，桌面將顯示實際金額"
        }
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        appContainer.setBackgroundSyncEnabled(enabled)
        feedbackMessageFlow.value = if (enabled) {
            "已開啟背景自動更新（每 12 小時檢查過期股價與公開規則）"
        } else {
            "已關閉背景自動更新，未開啟畫面時將不再主動連線查價或同步規則"
        }
    }

    fun selectNavBarAutoHideOption(option: NavBarAutoHideOption) {
        appContainer.selectNavBarAutoHideOption(option)
        feedbackMessageFlow.value = if (option == NavBarAutoHideOption.NEVER) {
            "底部導覽列已設為「永遠顯示（不縮起）」"
        } else {
            "底部導覽列將於 ${option.label} 後自動縮起"
        }
    }

    fun setStockOcrBetaEnabled(enabled: Boolean) {
        appContainer.setStockOcrBetaEnabled(enabled)
        feedbackMessageFlow.value = if (enabled) {
            "已開啟「股票截圖自動辨識（測試版）」，可至帳戶 → 股票頁面試用（辨識不一定會成功，套用前請核對數字）"
        } else {
            "已關閉「股票截圖自動辨識（測試版）」"
        }
    }

    fun markExternalPickerLaunched() {
        appContainer.markExternalPickerLaunched()
    }

    fun prepareBackupExport(password: String?) {
        clearPendingExportPassword()
        pendingExportPasswordChars = password?.toCharArray()
        appContainer.markExternalPickerLaunched()
    }

    fun exportFullBackupToUri(contentResolver: ContentResolver, uri: Uri?) {
        val pwdChars = pendingExportPasswordChars
        pendingExportPasswordChars = null
        if (uri == null) {
            pwdChars?.fill('\u0000')
            return
        }
        val isEncryptedExport = pwdChars != null

        viewModelScope.launch {
            runCatchingCancellable {
                val plainJson = repository.buildFullBackupJson()
                val outputContent = if (pwdChars != null) {
                    try {
                        withContext(Dispatchers.Default) {
                            BackupCrypto.encrypt(plainJson, pwdChars).getOrThrow()
                        }
                    } finally {
                        pwdChars.fill('\u0000')
                    }
                } else {
                    plainJson
                }
                val outputBytes = outputContent.toByteArray(Charsets.UTF_8)
                val maxAllowedBytes = if (isEncryptedExport) {
                    FullBackupSerializer.MAX_ENCRYPTED_FILE_BYTES
                } else {
                    FullBackupSerializer.MAX_BACKUP_BYTES
                }
                require(outputBytes.size <= maxAllowedBytes) {
                    val limitMb = maxAllowedBytes / (1024 * 1024)
                    "備份檔大小超過匯入上限（$limitMb MB），請改用密碼加密備份（內建壓縮）或清理舊資料後再試"
                }
                withContext(Dispatchers.IO) {
                    // 優先以 "wt" 截斷既有內容；若 OEM/雲端 SAF Provider 不支援 "wt" 則自動退回 "w" / 預設串流
                    openWritableOutputStream(contentResolver, uri)?.use { stream ->
                        stream.write(outputBytes)
                    } ?: error("無法開啟輸出檔案")
                }
                outputBytes.size
            }.onSuccess { writtenBytes ->
                val warningSuffix = if (writtenBytes >= FullBackupSerializer.BACKUP_SIZE_WARNING_BYTES) {
                    val sizeMb = writtenBytes / (1024 * 1024)
                    if (!isEncryptedExport) {
                        "（檔案約 $sizeMb MB，建議改用密碼加密以啟用壓縮縮小體積）"
                    } else {
                        "（檔案約 $sizeMb MB，已接近單檔上限）"
                    }
                } else {
                    ""
                }
                feedbackMessageFlow.value = if (isEncryptedExport) {
                    "已成功建立加密完整備份（AES-256-GCM 壓縮加密）$warningSuffix"
                } else {
                    "已成功建立完整備份（含帳戶、卡片、股票、分類與明細）$warningSuffix"
                }
            }.onFailure {
                pwdChars?.fill('\u0000')
                feedbackMessageFlow.value = "完整備份失敗：${it.message}"
            }
        }
    }

    fun importFullBackupFromUri(contentResolver: ContentResolver, uri: Uri?) {
        if (uri == null) return

        viewModelScope.launch {
            runCatchingCancellable {
                val raw = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8 * 1024)
                        val out = ByteArrayOutputStream()
                        var totalRead = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalRead += read
                            if (totalRead > FullBackupSerializer.MAX_ENCRYPTED_FILE_BYTES) {
                                error("所選檔案超過 70 MB 上限，請確認是否為本 App 的 JSON 備份檔")
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toString(Charsets.UTF_8.name())
                    } ?: error("無法讀取所選檔案")
                }
                if (BackupCrypto.isEncryptedBackup(raw)) {
                    raw to null
                } else {
                    null to repository.parseFullBackupJson(raw).getOrThrow()
                }
            }.onSuccess { (encryptedRaw, snapshot) ->
                if (encryptedRaw != null) {
                    _backupTransferState.update {
                        it.copy(
                            pendingEncryptedBackupRaw = encryptedRaw,
                            decryptErrorMessage = null,
                            isDecryptingBackup = false
                        )
                    }
                } else if (snapshot != null) {
                    _backupTransferState.update {
                        it.copy(pendingRestoreBackup = snapshot)
                    }
                }
            }.onFailure {
                feedbackMessageFlow.value = "讀取備份失敗：${it.message}"
            }
        }
    }

    fun decryptPendingBackup(password: String) {
        val encryptedRaw = _backupTransferState.value.pendingEncryptedBackupRaw ?: return
        _backupTransferState.update { it.copy(isDecryptingBackup = true, decryptErrorMessage = null) }

        viewModelScope.launch {
            val pwdChars = password.toCharArray()
            val result = try {
                runCatchingCancellable {
                    val plainJson = withContext(Dispatchers.Default) {
                        BackupCrypto.decrypt(encryptedRaw, pwdChars).getOrThrow()
                    }
                    repository.parseFullBackupJson(plainJson).getOrThrow()
                }
            } finally {
                pwdChars.fill('\u0000')
            }
            result.onSuccess { snapshot ->
                _backupTransferState.update {
                    it.copy(
                        pendingEncryptedBackupRaw = null,
                        decryptErrorMessage = null,
                        isDecryptingBackup = false,
                        pendingRestoreBackup = snapshot
                    )
                }
            }.onFailure { err ->
                _backupTransferState.update {
                    it.copy(
                        isDecryptingBackup = false,
                        decryptErrorMessage = err.message ?: "解密失敗，請重新確認密碼"
                    )
                }
            }
        }
    }

    fun setDecryptError(message: String) {
        _backupTransferState.update { it.copy(decryptErrorMessage = message) }
    }

    fun dismissDecryptDialog() {
        _backupTransferState.update {
            it.copy(
                pendingEncryptedBackupRaw = null,
                decryptErrorMessage = null,
                isDecryptingBackup = false
            )
        }
    }

    fun dismissRestoreDialog() {
        _backupTransferState.update { it.copy(pendingRestoreBackup = null) }
    }

    fun exportCsvToUri(contentResolver: ContentResolver, uri: Uri?) {
        if (uri == null) return

        viewModelScope.launch {
            runCatchingCancellable {
                val csv = repository.buildExportCsv()
                withContext(Dispatchers.IO) {
                    openWritableOutputStream(contentResolver, uri)?.use { stream ->
                        stream.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("無法開啟輸出檔案")
                }
            }.onSuccess {
                feedbackMessageFlow.value = "已成功匯出完整 CSV 報表（含明細、帳戶、卡片、股票與分類）"
            }.onFailure {
                feedbackMessageFlow.value = "匯出失敗：${it.message}"
            }
        }
    }

    private fun openWritableOutputStream(
        contentResolver: ContentResolver,
        uri: Uri
    ): java.io.OutputStream? {
        return try {
            contentResolver.openOutputStream(uri, "wt")
        } catch (_: IllegalArgumentException) {
            try {
                contentResolver.openOutputStream(uri, "w")
            } catch (_: IllegalArgumentException) {
                contentResolver.openOutputStream(uri)
            }
        } catch (_: UnsupportedOperationException) {
            contentResolver.openOutputStream(uri)
        }
    }

    private data class PrimaryPrefsSnapshot(
        val selectedTheme: WidgetTheme,
        val darkThemeMode: String,
        val screenPrivacyEnabled: Boolean,
        val appLockEnabled: Boolean,
        val widgetHideAmountsEnabled: Boolean
    )

    private data class SettingsPrefsSnapshot(
        val selectedTheme: WidgetTheme,
        val darkThemeMode: String,
        val screenPrivacyEnabled: Boolean,
        val appLockEnabled: Boolean,
        val appLockAllowWeakBiometricEnabled: Boolean,
        val widgetHideAmountsEnabled: Boolean,
        val backgroundSyncEnabled: Boolean,
        val navBarAutoHideOption: NavBarAutoHideOption,
        val stockOcrBetaEnabled: Boolean
    )

    fun selectCategoryType(type: CategoryType) {
        selectedTypeFlow.value = type
    }

    fun clearFeedback() {
        feedbackMessageFlow.value = null
    }

    fun addCategory(name: String, type: CategoryType, iconKey: String, colorHex: Long) {
        viewModelScope.launch {
            repository.addCategory(name, type, iconKey, colorHex)
                .onSuccess { feedbackMessageFlow.value = "已新增分類「${name.trim()}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "新增分類失敗" }
        }
    }

    fun updateCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.updateCategory(category)
                .onSuccess { feedbackMessageFlow.value = "已更新分類「${category.name.trim()}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "更新分類失敗" }
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
                .onSuccess { feedbackMessageFlow.value = "已刪除分類「${category.name}」，原有紀錄已移至「其他」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除分類失敗" }
        }
    }

    fun addSubcategory(categoryId: Long, name: String) {
        viewModelScope.launch {
            repository.addSubcategory(categoryId, name)
                .onSuccess { feedbackMessageFlow.value = "已新增小分類「${name.trim()}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "新增小分類失敗" }
        }
    }

    fun deleteSubcategory(subcategory: SubcategoryEntity) {
        viewModelScope.launch {
            repository.deleteSubcategory(subcategory)
                .onSuccess { feedbackMessageFlow.value = "已刪除小分類「${subcategory.name}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除小分類失敗" }
        }
    }

    suspend fun getStockPortfolioSummary(): StockPortfolioSummary =
        repository.getStockPortfolioSummaryOnce()

    fun refreshPreRestoreSnapshots() {
        viewModelScope.launch {
            _preRestoreSnapshots.value = appContainer.listPreRestoreSnapshots()
        }
    }

    fun previewPreRestoreSnapshot(fileName: String) {
        viewModelScope.launch {
            runCatchingCancellable {
                val json = appContainer.readPreRestoreSnapshotJson(fileName).getOrThrow()
                repository.parseFullBackupJson(json).getOrThrow()
            }.onSuccess { snapshot ->
                _backupTransferState.update { it.copy(pendingRestoreBackup = snapshot) }
            }.onFailure { err ->
                feedbackMessageFlow.value = "無法讀取本機安全快照：${err.message}"
            }
        }
    }

    fun deletePreRestoreSnapshot(fileName: String) {
        viewModelScope.launch {
            val deleted = appContainer.deletePreRestoreSnapshot(fileName)
            _preRestoreSnapshots.value = appContainer.listPreRestoreSnapshots()
            feedbackMessageFlow.value = if (deleted) {
                "已刪除該份覆蓋前安全快照"
            } else {
                "刪除安全快照失敗"
            }
        }
    }

    fun restoreFullBackup(snapshot: FullBackupSnapshot) {
        _backupTransferState.update { it.copy(pendingRestoreBackup = null) }
        viewModelScope.launch {
            repository.restoreFromFullBackup(snapshot)
                .onSuccess { report ->
                    _preRestoreSnapshots.value = appContainer.listPreRestoreSnapshots()
                    val summary = "已完整還原：${report.regularAccountCount} 個帳戶、${report.paymentCardCount} 張卡片、${report.stockHoldingCount} 檔股票、${report.transactionCount} 筆交易"
                    val warnings = buildList {
                        if (report.totalDroppedCount > 0) {
                            add("已略過 ${report.totalDroppedCount} 筆外鍵失效紀錄")
                        }
                        if (report.duplicateIdsCollapsed > 0) {
                            add("已合併 ${report.duplicateIdsCollapsed} 筆重複 ID")
                        }
                        if (report.preRestoreSnapshotPath != null) {
                            add("已自動留存還原前快照")
                        }
                    }
                    feedbackMessageFlow.value = if (warnings.isEmpty()) {
                        summary
                    } else {
                        "$summary（${warnings.joinToString("；")}）"
                    }
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "還原備份失敗"
                }
        }
    }

    fun refreshAutoBackupState() {
        appContainer.refreshAutoBackupState()
    }

    fun onAutoBackupFolderSelected(treeUri: Uri?, autoEnableIfReady: Boolean = false): Boolean {
        if (treeUri == null) return false
        val result = appContainer.saveAutoBackupFolder(treeUri)
        return result.fold(
            onSuccess = { folderName ->
                if (autoEnableIfReady && appContainer.hasAutoBackupPassword.value) {
                    appContainer.setAutoBackupEnabled(true)
                        .onSuccess {
                            feedbackMessageFlow.value = "已設定自動備份資料夾「$folderName」並開啟自動加密備份"
                        }
                        .onFailure { err ->
                            feedbackMessageFlow.value = err.message ?: "開啟自動加密備份失敗"
                        }
                } else {
                    feedbackMessageFlow.value = "已選取自動備份資料夾：$folderName"
                }
                true
            },
            onFailure = { err ->
                feedbackMessageFlow.value = "無法授權此資料夾：${err.message ?: "請改選本機 Documents 或下載資料夾"}"
                false
            }
        )
    }

    fun saveAutoBackupPassword(password: String, autoEnableIfReady: Boolean = false): Boolean {
        val chars = password.toCharArray()
        return try {
            val result = appContainer.saveAutoBackupPassword(chars)
            result.fold(
                onSuccess = {
                    if (autoEnableIfReady && appContainer.autoBackupConfig.value.hasFolder) {
                        appContainer.setAutoBackupEnabled(true)
                            .onSuccess {
                                feedbackMessageFlow.value = "已儲存自動備份密碼並開啟自動加密備份"
                            }
                            .onFailure { err ->
                                feedbackMessageFlow.value = err.message ?: "開啟自動加密備份失敗"
                            }
                    } else {
                        feedbackMessageFlow.value = "已儲存自動備份加密密碼（AES-256-GCM v2）"
                    }
                    true
                },
                onFailure = { err ->
                    feedbackMessageFlow.value = err.message ?: "儲存自動備份密碼失敗"
                    false
                }
            )
        } finally {
            chars.fill('\u0000')
        }
    }

    fun clearAutoBackupPasswordAndDisable() {
        appContainer.clearAutoBackupPasswordAndDisable()
        feedbackMessageFlow.value = "已清除自動備份密碼並停用自動備份（既有的備份檔案仍可用原密碼還原）"
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        appContainer.setAutoBackupEnabled(enabled)
            .onSuccess {
                val freq = appContainer.autoBackupConfig.value.frequency.label
                feedbackMessageFlow.value = if (enabled) {
                    "已開啟自動加密備份（${freq}自動寫入指定資料夾）"
                } else {
                    "已關閉自動加密備份"
                }
            }
            .onFailure { err ->
                feedbackMessageFlow.value = err.message ?: "更新自動備份狀態失敗"
            }
    }

    fun setAutoBackupFrequency(frequency: AutoBackupFrequency) {
        appContainer.setAutoBackupFrequency(frequency)
        feedbackMessageFlow.value = "自動加密備份頻率已設為「${frequency.label}」"
    }

    fun setAutoBackupRetention(retention: AutoBackupRetention) {
        appContainer.setAutoBackupRetention(retention)
        feedbackMessageFlow.value = "自動備份舊檔輪替已設為「${retention.label}」"
    }

    fun runAutoBackupNow() {
        if (isRunningAutoBackupNowFlow.value) return
        viewModelScope.launch {
            isRunningAutoBackupNowFlow.value = true
            try {
                when (val outcome = appContainer.runAutoBackupNow()) {
                    is AutoBackupOutcome.Success -> {
                        val sizeKb = ((outcome.sizeBytes + 1023L) / 1024L).coerceAtLeast(1L)
                        val prunedNote = if (outcome.prunedCount > 0) "，並清理 ${outcome.prunedCount} 份舊檔" else ""
                        feedbackMessageFlow.value = "自動加密備份完成：${outcome.fileName}（約 $sizeKb KB$prunedNote）"
                    }
                    is AutoBackupOutcome.SkippedNoChanges -> {
                        feedbackMessageFlow.value = "帳本資料與上次備份相同，無須重複備份"
                    }
                    is AutoBackupOutcome.SkippedDisabled -> {
                        feedbackMessageFlow.value = "自動加密備份目前未啟用"
                    }
                    is AutoBackupOutcome.Failed -> {
                        feedbackMessageFlow.value = "自動備份失敗：${outcome.message}"
                    }
                }
            } finally {
                isRunningAutoBackupNowFlow.value = false
            }
        }
    }

    fun notifyMessage(message: String) {
        feedbackMessageFlow.value = message
    }

    fun resetAllData() {
        viewModelScope.launch {
            runCatchingCancellable { repository.resetAllData() }
                .onSuccess {
                    _preRestoreSnapshots.value = appContainer.listPreRestoreSnapshots()
                    feedbackMessageFlow.value = "已重置所有帳務與預設分類"
                }
                .onFailure { feedbackMessageFlow.value = it.message ?: "重置失敗" }
        }
    }
}
