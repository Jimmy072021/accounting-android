package com.example.accounting

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.security.AppLockHelper
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.ui.navigation.AccountingApp
import com.example.accounting.ui.navigation.LocalAppLocked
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
        applyScreenPrivacyFlag(appContainer.screenPrivacyEnabled.value || lockEnabled)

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
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeQuickIntents(intent)

        val app = application as AccountingApplication
        val isRestoredInstance = savedInstanceState != null
        if (app.isContainerReady) {
            initLockStateFromContainer(app.container, isRestoredInstance)
        }

        setContent {
            var containerReady by remember { mutableStateOf(app.isContainerReady) }
            var dbErrorMessage by remember { mutableStateOf(app.databaseInitError?.message) }

            if (!containerReady) {
                val fallbackTheme = remember { WidgetThemePreferences.getSelectedTheme(this@MainActivity) }
                val fallbackDarkMode = remember { AppSecurityPreferences.getDarkThemeMode(this@MainActivity) }
                AccountingTheme(theme = fallbackTheme, darkThemeMode = fallbackDarkMode) {
                    DatabaseRecoveryScreen(
                        errorMessage = dbErrorMessage,
                        onRetryUnlock = {
                            if (app.tryInitializeContainer()) {
                                dbErrorMessage = null
                                initLockStateFromContainer(app.container, isRestoredInstance = false)
                                containerReady = true
                            } else {
                                dbErrorMessage = app.databaseInitError?.message
                            }
                        }
                    )
                }
                return@setContent
            }

            val appContainer = app.container
            val selectedTheme by appContainer.selectedTheme.collectAsStateWithLifecycle()
            val darkThemeMode by appContainer.darkThemeMode.collectAsStateWithLifecycle()
            val screenPrivacyEnabled by appContainer.screenPrivacyEnabled.collectAsStateWithLifecycle()
            val appLockEnabled by appContainer.appLockEnabled.collectAsStateWithLifecycle()

            LaunchedEffect(screenPrivacyEnabled, appLockEnabled) {
                applyScreenPrivacyFlag(screenPrivacyEnabled || appLockEnabled)
            }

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

            AccountingTheme(theme = selectedTheme, darkThemeMode = darkThemeMode) {
                CompositionLocalProvider(LocalAppLocked provides showLockOverlay) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // A2 + S4：首次解鎖後保持 AccountingApp 存活以保留表單與導覽狀態；
                        // 鎖定期間清除底層語意樹防止 TalkBack 讀取餘額，並以獨立全螢幕 Dialog 視窗蓋過所有 ModalBottomSheet／AlertDialog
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
                                onUnlockClick = {
                                    lockErrorMessage = null
                                    triggerBiometricUnlock()
                                },
                                onDisableLockFallback = {
                                    recoverFromMissingDeviceCredential(appContainer)
                                }
                            )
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
                                    showUnlockAction = !isAppUnlocked,
                                    showMissingCredentialFallback = isDeviceCredentialMissing,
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
        val app = application as AccountingApplication
        if (!app.isContainerReady) return
        // 不將解鎖狀態寫入 Bundle，僅暫存於行程記憶體
        app.container.sessionLockSnapshot = SessionLockSnapshot(
            isUnlocked = isAppUnlocked,
            hasUnlockedOnce = hasUnlockedOnce,
            backgroundedAtElapsedMs = backgroundedAtElapsedMs
        )
    }

    override fun onStart() {
        super.onStart()
        val app = application as AccountingApplication
        if (!app.isContainerReady) return
        val appContainer = app.container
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
    }

    override fun onPause() {
        super.onPause()
        val app = application as AccountingApplication
        if (!app.isContainerReady) return
        val appContainer = app.container
        // S1：離開前景時立刻以遮罩蓋住畫面，避免多工預覽縮圖外洩餘額
        if (appContainer.appLockEnabled.value && !isChangingConfigurations && !isFinishing && !isDestroyed) {
            isPrivacyCurtainVisible = true
        }
    }

    override fun onStop() {
        super.onStop()
        val app = application as AccountingApplication
        if (!app.isContainerReady) return
        val appContainer = app.container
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
        val app = application as AccountingApplication
        if (!app.isContainerReady) return
        val appContainer = app.container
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

    private fun applyScreenPrivacyFlag(enabled: Boolean) {
        if (enabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!enabled)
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

@Composable
private fun DatabaseRecoveryScreen(
    errorMessage: String?,
    onRetryUnlock: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(ext.expense.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "資料庫金鑰鎖定",
                    tint = ext.expense,
                    modifier = Modifier.size(38.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "帳本加密金鑰暫時無法解鎖",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = errorMessage ?: "系統安全元件（Android Keystore）暫時無法存取既有加密金鑰。為保護您的資料，本 App 未覆寫既有金鑰或清空資料庫。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "請確認裝置螢幕已解鎖並點選下方「重新嘗試解鎖」，或重新啟動裝置後再試。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRetryUnlock,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.headerBackground,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(text = "重新嘗試解鎖")
            }
        }
    }
}

@Composable
private fun AppLockOverlay(
    errorMessage: String?,
    showUnlockAction: Boolean,
    showMissingCredentialFallback: Boolean,
    onUnlockClick: () -> Unit,
    onDisableLockFallback: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {}
            )
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(ext.sageLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.cd_locked),
                    tint = ext.sageDark,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.lock_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.expense,
                    textAlign = TextAlign.Center
                )
            }
            if (showUnlockAction) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onUnlockClick,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.headerBackground,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(text = stringResource(R.string.lock_unlock_button))
                }
            }
            if (showMissingCredentialFallback) {
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onDisableLockFallback) {
                    Text(
                        text = stringResource(R.string.lock_disable_fallback),
                        color = ext.sageDark
                    )
                }
            }
        }
    }
}
