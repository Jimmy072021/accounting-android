package com.example.accounting

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.security.AppLockHelper
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.ui.navigation.AccountingApp
import com.example.accounting.ui.navigation.LocalAppLocked
import com.example.accounting.ui.security.AppLockOverlay
import com.example.accounting.ui.security.DatabaseRecoveryScreen
import com.example.accounting.ui.security.StartupLoadingScreen
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.widget.WidgetThemePreferences

class MainActivity : FragmentActivity() {

    private var openAddTransactionTrigger by mutableIntStateOf(0)
    private var openStocksTrigger by mutableIntStateOf(0)
    private var isAppUnlocked by mutableStateOf(true)
    private var hasUnlockedOnce by mutableStateOf(false)
    private var isPrivacyCurtainVisible by mutableStateOf(false)
    private var lockPromptNonce by mutableIntStateOf(0)
    private var lockErrorMessage by mutableStateOf<String?>(null)
    private var isDeviceCredentialMissing by mutableStateOf(false)
    private var backgroundedAtElapsedMs: Long = 0L

    private fun initLockStateFromContainer(appContainer: AppContainer, isRestoredInstance: Boolean) {
        val lockEnabled = appContainer.appLockEnabled.value

        // N2：只在同一行程內的 Activity 重建（如旋轉）沿用解鎖狀態；行程死亡後 snapshot 為 null → 一律上鎖
        val snapshot = if (isRestoredInstance) appContainer.sessionLockSnapshot else null
        appContainer.sessionLockSnapshot = null
        if (snapshot != null) {
            isAppUnlocked = snapshot.isUnlocked || !lockEnabled
            hasUnlockedOnce = snapshot.hasUnlockedOnce || !lockEnabled
            backgroundedAtElapsedMs = snapshot.backgroundedAtElapsedMs
        } else {
            isAppUnlocked = !lockEnabled
            hasUnlockedOnce = !lockEnabled
        }

        // A8 防鎖死：若使用者後來移除了手機螢幕鎖／生物辨識，主動解除 App 鎖避免本機帳本永久無法存取
        if (lockEnabled && !isAppUnlocked && !AppLockHelper.canAuthenticate(this)) {
            recoverFromMissingDeviceCredential(appContainer)
        }

        val effectiveLockEnabled = appContainer.appLockEnabled.value
        val showLockAtInit = effectiveLockEnabled && !isAppUnlocked
        applyScreenPrivacyFlag(
            blockScreenshots = appContainer.screenPrivacyEnabled.value || showLockAtInit,
            hideRecentsThumbnail = appContainer.screenPrivacyEnabled.value || effectiveLockEnabled
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeQuickIntents(intent)

        val app = application as AccountingApplication
        val isRestoredInstance = savedInstanceState != null
        val readyAtCreate = app.getContainerOrNull()
        if (readyAtCreate != null) {
            initLockStateFromContainer(readyAtCreate, isRestoredInstance)
        } else {
            // 啟動效能最佳化：背景初始化完成前即先套用隱私防截圖與初始上鎖狀態，零隱私空窗
            val initialLockEnabled = AppSecurityPreferences.isAppLockEnabled(this)
            val initialPrivacyEnabled = AppSecurityPreferences.isScreenPrivacyEnabled(this)
            isAppUnlocked = !initialLockEnabled
            hasUnlockedOnce = !initialLockEnabled
            applyScreenPrivacyFlag(
                blockScreenshots = initialPrivacyEnabled || initialLockEnabled,
                hideRecentsThumbnail = initialPrivacyEnabled || initialLockEnabled
            )
        }

        setContent {
            val initState by app.initState.collectAsStateWithLifecycle()

            when (val state = initState) {
                is AppInitState.Loading -> {
                    val fallbackTheme = remember { WidgetThemePreferences.getSelectedTheme(this@MainActivity) }
                    val fallbackDarkMode = remember { AppSecurityPreferences.getDarkThemeMode(this@MainActivity) }
                    AccountingTheme(
                        theme = fallbackTheme,
                        darkThemeMode = fallbackDarkMode,
                        lightStatusBarsWhenLightTheme = false
                    ) {
                        StartupLoadingScreen()
                    }
                    return@setContent
                }

                is AppInitState.Failed -> {
                    val fallbackTheme = remember { WidgetThemePreferences.getSelectedTheme(this@MainActivity) }
                    val fallbackDarkMode = remember { AppSecurityPreferences.getDarkThemeMode(this@MainActivity) }
                    // U-01：恢復畫面在淺色模式為白底，啟用深色狀態列文字避免白底白字
                    AccountingTheme(
                        theme = fallbackTheme,
                        darkThemeMode = fallbackDarkMode,
                        lightStatusBarsWhenLightTheme = true
                    ) {
                        DatabaseRecoveryScreen(
                            errorMessage = state.error.message,
                            onRetryUnlock = {
                                if (app.retryInitializeContainerAsync()) {
                                    initLockStateFromContainer(app.container, isRestoredInstance = false)
                                }
                            },
                            onRestoreFromBackup = { snapshot ->
                                app.reinitializeAndRestoreFromBackup(snapshot).map { report ->
                                    initLockStateFromContainer(app.container, isRestoredInstance = false)
                                    app.container.postGlobalNotice(
                                        "已重建加密帳本並還原 ${report.regularAccountCount} 個帳戶、${report.transactionCount} 筆交易"
                                    )
                                    "已還原完成"
                                }
                            },
                            onResetCorruptedDatabase = {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    app.archiveCorruptedDatabaseAndReinitialize()
                                }.onSuccess {
                                    initLockStateFromContainer(app.container, isRestoredInstance = false)
                                    app.container.postGlobalNotice("已隔離舊檔並建立全新空白加密帳本")
                                }
                            }
                        )
                    }
                    return@setContent
                }

                is AppInitState.Ready -> Unit
            }

            val appContainer = (initState as AppInitState.Ready).container
            LaunchedEffect(appContainer) {
                if (appContainer.appLockEnabled.value &&
                    !isAppUnlocked &&
                    !AppLockHelper.canAuthenticate(this@MainActivity)
                ) {
                    recoverFromMissingDeviceCredential(appContainer)
                }
            }
            val selectedTheme by appContainer.selectedTheme.collectAsStateWithLifecycle()
            val darkThemeMode by appContainer.darkThemeMode.collectAsStateWithLifecycle()
            val screenPrivacyEnabled by appContainer.screenPrivacyEnabled.collectAsStateWithLifecycle()
            val appLockEnabled by appContainer.appLockEnabled.collectAsStateWithLifecycle()
            val appLockAllowWeakBiometricEnabled by appContainer.appLockAllowWeakBiometricEnabled.collectAsStateWithLifecycle()

            LaunchedEffect(appLockEnabled) {
                if (!appLockEnabled) {
                    isAppUnlocked = true
                    hasUnlockedOnce = true
                    isPrivacyCurtainVisible = false
                    lockErrorMessage = null
                    isDeviceCredentialMissing = false
                }
            }

            val showLockOverlay = appLockEnabled && (!isAppUnlocked || isPrivacyCurtainVisible)
            // 僅在使用者開啟「防截圖與切換畫面隱藏」或目前處於鎖定／遮簾狀態時啟用 FLAG_SECURE；
            // 已解鎖且使用者關閉防截圖時即解除 FLAG_SECURE，避免開啟 App 鎖後無法正常截圖。
            // 多工切換預覽縮圖於 Android 13+ 仍可獨立以 setRecentsScreenshotEnabled 保護。
            LaunchedEffect(screenPrivacyEnabled, appLockEnabled, showLockOverlay) {
                applyScreenPrivacyFlag(
                    blockScreenshots = screenPrivacyEnabled || showLockOverlay,
                    hideRecentsThumbnail = screenPrivacyEnabled || appLockEnabled
                )
            }
            // U-01：僅在真正處於上鎖狀態（!isAppUnlocked）才掛載最上層獨立 Dialog Window 蓋過 ModalBottomSheet；
            // 暫時性 onPause 隱私遮簾（如下拉通知欄）改由 Activity 層覆蓋 + FLAG_SECURE 保護，避免無謂的 Window 震盪
            val showTopModalLockDialog = appLockEnabled && !isAppUnlocked

            AccountingTheme(
                theme = selectedTheme,
                darkThemeMode = darkThemeMode,
                lightStatusBarsWhenLightTheme = showLockOverlay
            ) {
                CompositionLocalProvider(LocalAppLocked provides showLockOverlay) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // A2 + S4：首次解鎖後保持 AccountingApp 存活以保留表單與導覽狀態；
                        // 鎖定期間清除底層語意樹防止 TalkBack 讀取餘額
                        if (!appLockEnabled || hasUnlockedOnce) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(if (showLockOverlay) Modifier.clearAndSetSemantics {} else Modifier)
                            ) {
                                AccountingApp(
                                    appContainer = appContainer,
                                    openAddTransactionTrigger = openAddTransactionTrigger,
                                    openStocksTrigger = openStocksTrigger
                                )
                            }
                        }

                        if (showLockOverlay) {
                            LaunchedEffect(isAppUnlocked, lockPromptNonce) {
                                if (!isAppUnlocked) {
                                    triggerBiometricUnlock()
                                }
                            }
                            // 即時覆蓋 Activity 視窗（防止 onPause 瞬間多工縮圖外洩）
                            AppLockOverlay(
                                errorMessage = lockErrorMessage,
                                showUnlockAction = !isAppUnlocked,
                                showMissingCredentialFallback = isDeviceCredentialMissing,
                                allowWeakBiometric = appLockAllowWeakBiometricEnabled,
                                onUnlockClick = {
                                    lockErrorMessage = null
                                    triggerBiometricUnlock()
                                },
                                onDisableLockFallback = {
                                    recoverFromMissingDeviceCredential(appContainer)
                                }
                            )
                        }

                        if (showTopModalLockDialog) {
                            // A2：建立最上層獨立 Dialog Window，確保覆蓋任何開啟中的 ModalBottomSheet / AlertDialog
                            Dialog(
                                onDismissRequest = {},
                                properties = DialogProperties(
                                    usePlatformDefaultWidth = false,
                                    dismissOnBackPress = false,
                                    dismissOnClickOutside = false,
                                    decorFitsSystemWindows = false
                                )
                            ) {
                                val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
                                SideEffect {
                                    dialogWindow?.apply {
                                        setFlags(
                                            WindowManager.LayoutParams.FLAG_SECURE,
                                            WindowManager.LayoutParams.FLAG_SECURE
                                        )
                                        setLayout(
                                            WindowManager.LayoutParams.MATCH_PARENT,
                                            WindowManager.LayoutParams.MATCH_PARENT
                                        )
                                        setDimAmount(0f)
                                    }
                                }
                                AppLockOverlay(
                                    errorMessage = lockErrorMessage,
                                    showUnlockAction = true,
                                    showMissingCredentialFallback = isDeviceCredentialMissing,
                                    allowWeakBiometric = appLockAllowWeakBiometricEnabled,
                                    onUnlockClick = {
                                        lockErrorMessage = null
                                        triggerBiometricUnlock()
                                    },
                                    onDisableLockFallback = {
                                        recoverFromMissingDeviceCredential(appContainer)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val appContainer = (application as AccountingApplication).getContainerOrNull() ?: return
        // 不將解鎖狀態寫入 Bundle，僅暫存於行程記憶體
        appContainer.sessionLockSnapshot = SessionLockSnapshot(
            isUnlocked = isAppUnlocked,
            hasUnlockedOnce = hasUnlockedOnce,
            backgroundedAtElapsedMs = backgroundedAtElapsedMs
        )
    }

    override fun onStart() {
        super.onStart()
        val appContainer = (application as AccountingApplication).getContainerOrNull() ?: return
        val returningFromExternalPicker = appContainer.consumeExternalPickerGrace()
        if (appContainer.appLockEnabled.value &&
            !returningFromExternalPicker &&
            backgroundedAtElapsedMs > 0L &&
            (SystemClock.elapsedRealtime() - backgroundedAtElapsedMs) >= RELOCK_GRACE_MS
        ) {
            if (!AppLockHelper.canAuthenticate(this)) {
                recoverFromMissingDeviceCredential(appContainer)
            } else {
                isAppUnlocked = false
                lockErrorMessage = null
                isDeviceCredentialMissing = false
                lockPromptNonce += 1
            }
        }
        backgroundedAtElapsedMs = 0L
    }

    override fun onResume() {
        super.onResume()
        isPrivacyCurtainVisible = false
        val appContainer = (application as AccountingApplication).getContainerOrNull() ?: return
        val lockActive = appContainer.appLockEnabled.value && !isAppUnlocked
        applyScreenPrivacyFlag(
            blockScreenshots = appContainer.screenPrivacyEnabled.value || lockActive,
            hideRecentsThumbnail = appContainer.screenPrivacyEnabled.value || appContainer.appLockEnabled.value
        )
    }

    override fun onPause() {
        super.onPause()
        val appContainer = (application as AccountingApplication).getContainerOrNull() ?: return
        // S1：離開前景時立刻以遮罩蓋住畫面並套用 FLAG_SECURE，避免多工預覽縮圖外洩餘額
        if (appContainer.appLockEnabled.value && !isChangingConfigurations && !isFinishing && !isDestroyed) {
            isPrivacyCurtainVisible = true
            applyScreenPrivacyFlag(
                blockScreenshots = true,
                hideRecentsThumbnail = true
            )
        }
    }

    override fun onStop() {
        super.onStop()
        val appContainer = (application as AccountingApplication).getContainerOrNull() ?: return
        if (appContainer.appLockEnabled.value && isAppUnlocked && !isChangingConfigurations) {
            backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeQuickIntents(intent)
    }

    private fun triggerBiometricUnlock() {
        val appContainer = (application as AccountingApplication).getContainerOrNull() ?: return
        if (!AppLockHelper.canAuthenticate(this)) {
            isDeviceCredentialMissing = true
            recoverFromMissingDeviceCredential(appContainer)
            return
        }
        isDeviceCredentialMissing = false
        AppLockHelper.authenticate(
            activity = this,
            onSuccess = {
                isAppUnlocked = true
                hasUnlockedOnce = true
                isPrivacyCurtainVisible = false
                lockErrorMessage = null
            },
            onError = { message ->
                lockErrorMessage = message
            }
        )
    }

    private fun recoverFromMissingDeviceCredential(appContainer: AppContainer) {
        appContainer.setAppLockEnabled(false)
        appContainer.postGlobalNotice("偵測到裝置已移除螢幕鎖定密碼，為避免帳本永久鎖死已自動關閉 App 鎖")
        isAppUnlocked = true
        hasUnlockedOnce = true
        isPrivacyCurtainVisible = false
        isDeviceCredentialMissing = false
        lockErrorMessage = null
    }

    private fun applyScreenPrivacyFlag(
        blockScreenshots: Boolean,
        hideRecentsThumbnail: Boolean = blockScreenshots
    ) {
        if (blockScreenshots) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!hideRecentsThumbnail)
        }
    }

    private fun consumeQuickIntents(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_ADD_TRANSACTION, false) == true) {
            intent.removeExtra(EXTRA_OPEN_ADD_TRANSACTION)
            openAddTransactionTrigger += 1
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_STOCKS, false) == true) {
            intent.removeExtra(EXTRA_OPEN_STOCKS)
            openStocksTrigger += 1
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD_TRANSACTION = "com.example.accounting.extra.OPEN_ADD_TRANSACTION"
        const val EXTRA_OPEN_STOCKS = "com.example.accounting.extra.OPEN_STOCKS"
        private const val RELOCK_GRACE_MS = 5_000L
    }
}
