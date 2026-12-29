package com.example.accounting.security

import android.app.Application
import android.content.Context
import androidx.biometric.BiometricManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * F-01 / F-03 回歸測試：
 * - App 鎖預設嚴格模式絕不放行 BIOMETRIC_WEAK（Class 2 2D 臉部辨識），強制使用 BIOMETRIC_STRONG + CryptoObject；
 * - 僅在使用者於設定頁明確開啟「允許 2D 臉部辨識」時才使用 BIOMETRIC_WEAK | DEVICE_CREDENTIAL；
 * - 桌面小工具金額隱藏預設為 true（預設遮蔽）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppLockHelperTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(DatabasePassphraseManager.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun f01_strictModeUsesStrongCryptoAndNeverAllowsWeakBiometric() {
        val strictAuth = AppLockHelper.resolveStrictModeBiometricAuthenticators()
        // AndroidX BiometricManager 中 BIOMETRIC_STRONG = 0x0F、BIOMETRIC_WEAK = 0xFF（含弱位元 0xF0）
        assertEquals(BiometricManager.Authenticators.BIOMETRIC_STRONG, strictAuth)
        val weakOnlyBits = BiometricManager.Authenticators.BIOMETRIC_WEAK and
            BiometricManager.Authenticators.BIOMETRIC_STRONG.inv()
        assertEquals(0, strictAuth and weakOnlyBits)

        // 有強生物辨識時走 STRONG_CRYPTO
        assertEquals(
            AppLockHelper.AuthStrategy.STRONG_CRYPTO,
            AppLockHelper.resolveAuthStrategy(
                allowWeakBiometric = false,
                hasStrongBiometric = true,
                hasWeakBiometric = true,
                hasDeviceCredential = true
            )
        )

        // 僅有弱 2D 臉部辨識 + 裝置密碼時，嚴格模式必須退回 DEVICE_CREDENTIAL_ONLY，不可誤用弱生物辨識
        assertEquals(
            AppLockHelper.AuthStrategy.DEVICE_CREDENTIAL_ONLY,
            AppLockHelper.resolveAuthStrategy(
                allowWeakBiometric = false,
                hasStrongBiometric = false,
                hasWeakBiometric = true,
                hasDeviceCredential = true
            )
        )

        // 僅有弱 2D 臉部辨識且無裝置密碼時，嚴格模式視為不可用
        assertEquals(
            AppLockHelper.AuthStrategy.UNAVAILABLE,
            AppLockHelper.resolveAuthStrategy(
                allowWeakBiometric = false,
                hasStrongBiometric = false,
                hasWeakBiometric = true,
                hasDeviceCredential = false
            )
        )
    }

    @Test
    fun f01_optInWeakModeUsesWeakOrCredentialAuthenticators() {
        assertEquals(
            AppLockHelper.AuthStrategy.WEAK_OR_CREDENTIAL,
            AppLockHelper.resolveAuthStrategy(
                allowWeakBiometric = true,
                hasStrongBiometric = false,
                hasWeakBiometric = true,
                hasDeviceCredential = true
            )
        )

        assertEquals(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            AppLockHelper.resolveWeakModeAuthenticators(hasWeakBiometric = true, hasDeviceCredential = true)
        )
        assertEquals(
            BiometricManager.Authenticators.BIOMETRIC_WEAK,
            AppLockHelper.resolveWeakModeAuthenticators(hasWeakBiometric = true, hasDeviceCredential = false)
        )
        assertEquals(
            BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            AppLockHelper.resolveWeakModeAuthenticators(hasWeakBiometric = false, hasDeviceCredential = true)
        )
    }

    @Test
    fun f01_f03_securityPreferenceDefaultsAreSecureByDefault() {
        // F-01：弱生物辨識預設必須關閉
        assertFalse(AppSecurityPreferences.isAppLockAllowWeakBiometricEnabled(context))
        AppSecurityPreferences.setAppLockAllowWeakBiometricEnabled(context, true)
        assertTrue(AppSecurityPreferences.isAppLockAllowWeakBiometricEnabled(context))

        // F-03：桌面小工具金額隱藏預設必須開啟
        assertTrue(AppSecurityPreferences.isWidgetHideAmountsEnabled(context))
        AppSecurityPreferences.setWidgetHideAmountsEnabled(context, false)
        assertFalse(AppSecurityPreferences.isWidgetHideAmountsEnabled(context))

        // 外部選擇器免重鎖寬限期上限不得超過 60 秒
        assertEquals(60_000L, com.example.accounting.AppContainer.EXTERNAL_PICKER_GRACE_MS)
    }
}
