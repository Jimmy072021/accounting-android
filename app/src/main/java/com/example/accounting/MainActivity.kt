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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.security.AppLockHelper
import com.example.accounting.ui.navigation.AccountingApp
import com.example.accounting.ui.theme.AccountingTheme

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeQuickIntents(intent)

        val appContainer = (application as AccountingApplication).container
        val lockEnabled = appContainer.appLockEnabled.value
        applyScreenPrivacyFlag(appContainer.screenPrivacyEnabled.value || lockEnabled)

        if (savedInstanceState != null) {
            isAppUnlocked = savedInstanceState.getBoolean(STATE_APP_UNLOCKED, !lockEnabled)
            hasUnlockedOnce = savedInstanceState.getBoolean(STATE_UNLOCKED_ONCE, !lockEnabled)
            backgroundedAtElapsedMs = savedInstanceState.getLong(STATE_BACKGROUNDED_AT, 0L)
        } else {
            isAppUnlocked = !lockEnabled
            hasUnlockedOnce = !lockEnabled
        }

        // A8 防鎖死：若使用者後來移除了手機螢幕鎖／生物辨識，主動解除 App 鎖避免本機帳本永久無法存取
        if (lockEnabled && !isAppUnlocked && !AppLockHelper.canAuthenticate(this)) {
            recoverFromMissingDeviceCredential(appContainer)
        }

        setContent {
            val selectedTheme by appContainer.selectedTheme.collectAsStateWithLifecycle()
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

            AccountingTheme(theme = selectedTheme) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // A2：首次解鎖後保持 AccountingApp 存活於底層，重新上鎖時僅以覆蓋層遮蔽，不銷毀編輯中的表單與導覽狀態
                    if (!appLockEnabled || hasUnlockedOnce) {
                        AccountingApp(
                            appContainer = appContainer,
                            openAddTransactionTrigger = openAddTransactionTrigger,
                            openStocksTrigger = openStocksTrigger
                        )
                    }

                    val showLockOverlay = appLockEnabled && (!isAppUnlocked || isPrivacyCurtainVisible)
                    if (showLockOverlay) {
                        LaunchedEffect(isAppUnlocked, lockPromptNonce) {
                            if (!isAppUnlocked) {
                                triggerBiometricUnlock()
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_APP_UNLOCKED, isAppUnlocked)
        outState.putBoolean(STATE_UNLOCKED_ONCE, hasUnlockedOnce)
        outState.putLong(STATE_BACKGROUNDED_AT, backgroundedAtElapsedMs)
    }

    override fun onStart() {
        super.onStart()
        val appContainer = (application as AccountingApplication).container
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
        val appContainer = (application as AccountingApplication).container
        // S1：離開前景時立刻以遮罩蓋住畫面，避免多工預覽縮圖外洩餘額
        if (appContainer.appLockEnabled.value && !isChangingConfigurations) {
            isPrivacyCurtainVisible = true
        }
    }

    override fun onStop() {
        super.onStop()
        val appContainer = (application as AccountingApplication).container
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
        val appContainer = (application as AccountingApplication).container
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
        private const val STATE_APP_UNLOCKED = "state_app_unlocked"
        private const val STATE_UNLOCKED_ONCE = "state_unlocked_once"
        private const val STATE_BACKGROUNDED_AT = "state_backgrounded_at"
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
                    contentDescription = "已鎖定",
                    tint = ext.sageDark,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "帳本已受安全鎖定",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "請使用指紋、臉部辨識或裝置密碼解鎖以檢視財務資訊",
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
                    Text(text = "驗證身分並解鎖")
                }
            }
            if (showMissingCredentialFallback) {
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onDisableLockFallback) {
                    Text(
                        text = "裝置未設螢幕鎖？點此關閉 App 鎖並進入",
                        color = ext.sageDark
                    )
                }
            }
        }
    }
}
