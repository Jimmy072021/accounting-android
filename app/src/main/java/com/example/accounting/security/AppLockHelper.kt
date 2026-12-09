package com.example.accounting.security

import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * 封裝 AndroidX BiometricPrompt（支援指紋、臉部辨識與系統裝置密碼）：
 * - 使用 BIOMETRIC_WEAK（涵蓋 Class 3 指紋／3D 臉部與 Class 2 臉部辨識）搭配 DEVICE_CREDENTIAL，
 *   讓使用者在啟動與回到前景時可自由使用指紋、臉部辨識或螢幕鎖定密碼解鎖，不再受限於單一指紋感測器。
 * - Android 11+ (API 30+) 原生組合 BIOMETRIC_WEAK | DEVICE_CREDENTIAL 並關閉額外確認按鈕，臉部辨識通過即順暢解鎖。
 * - Android 7–10 (API 24–29) 透過 setDeviceCredentialAllowed(true) 維持指紋／臉部辨識與裝置密碼備援相容性。
 * （註：備份密碼指紋金鑰箱 BiometricBackupVault 因綁定 Android Keystore 硬體金鑰，仍獨立維持 BIOMETRIC_STRONG。）
 */
object AppLockHelper {

    private const val BIOMETRIC_ANY = BiometricManager.Authenticators.BIOMETRIC_WEAK
    private const val CREDENTIAL_ONLY = BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun canUseBiometric(context: Context): Boolean {
        return BiometricManager.from(context).canAuthenticate(BIOMETRIC_ANY) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun canUseDeviceCredential(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return BiometricManager.from(context).canAuthenticate(CREDENTIAL_ONLY) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguard?.isDeviceSecure == true
    }

    fun canAuthenticate(context: Context): Boolean =
        canUseBiometric(context) || canUseDeviceCredential(context)

    fun findFragmentActivity(context: Context): FragmentActivity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is FragmentActivity) return current
            current = current.baseContext
        }
        return current as? FragmentActivity
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String = "解鎖記帳app",
        subtitle: String = "請使用指紋、臉部辨識或裝置密碼驗證身分",
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {}
    ) {
        val hasBiometric = canUseBiometric(activity)
        val hasCredential = canUseDeviceCredential(activity)
        if (!hasBiometric && !hasCredential) {
            onError("此裝置尚未設定指紋、臉部辨識或螢幕鎖定密碼")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                val isUserCancel = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                if (!isUserCancel) {
                    onError(errString.toString())
                }
            }
        }

        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setConfirmationRequired(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when {
                hasBiometric && hasCredential -> {
                    builder.setAllowedAuthenticators(BIOMETRIC_ANY or CREDENTIAL_ONLY)
                }
                hasBiometric -> {
                    builder.setAllowedAuthenticators(BIOMETRIC_ANY)
                    builder.setNegativeButtonText("取消")
                }
                else -> {
                    builder.setAllowedAuthenticators(CREDENTIAL_ONLY)
                }
            }
        } else {
            if (hasCredential) {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            } else {
                builder.setAllowedAuthenticators(BIOMETRIC_ANY)
                builder.setNegativeButtonText("取消")
            }
        }

        BiometricPrompt(activity, executor, callback).authenticate(builder.build())
    }
}
