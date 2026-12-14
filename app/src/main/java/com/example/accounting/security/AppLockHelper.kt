package com.example.accounting.security

import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * 封裝 AndroidX BiometricPrompt（S13 + F-01 強化版）：
 * - 預設嚴格模式（`allowWeakBiometric = false`）：拒絕 BIOMETRIC_WEAK（例如 2D 臉部辨識），
 *   僅接受強生物辨識（BIOMETRIC_STRONG）或系統裝置密碼（DEVICE_CREDENTIAL），且強生物辨識時強制綁定
 *   Android Keystore `CryptoObject` 驗證隨機挑戰密文，防止 Hook 直接偽造 `onAuthenticationSucceeded`。
 * - 選用相容模式（`allowWeakBiometric = true`，需由使用者於設定頁明確確認風險後手動開啟）：
 *   放寬接受 BIOMETRIC_WEAK | DEVICE_CREDENTIAL 以支援 Class 2 2D 臉部辨識（此模式無 CryptoObject）。
 * （註：備份密碼指紋金鑰箱 `BiometricBackupVault` 始終獨立強制 BIOMETRIC_STRONG + CryptoObject，不受此設定影響。）
 */
object AppLockHelper {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val LOCK_KEY_ALIAS = "morandi_app_lock_strong_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

    internal const val STRONG_ONLY = BiometricManager.Authenticators.BIOMETRIC_STRONG
    internal const val WEAK_BIOMETRIC = BiometricManager.Authenticators.BIOMETRIC_WEAK
    internal const val CREDENTIAL_ONLY = BiometricManager.Authenticators.DEVICE_CREDENTIAL

    internal enum class AuthStrategy {
        STRONG_CRYPTO,
        WEAK_OR_CREDENTIAL,
        DEVICE_CREDENTIAL_ONLY,
        UNAVAILABLE
    }

    internal fun resolveAuthStrategy(
        allowWeakBiometric: Boolean,
        hasStrongBiometric: Boolean,
        hasWeakBiometric: Boolean,
        hasDeviceCredential: Boolean
    ): AuthStrategy = when {
        allowWeakBiometric && hasWeakBiometric -> AuthStrategy.WEAK_OR_CREDENTIAL
        !allowWeakBiometric && hasStrongBiometric -> AuthStrategy.STRONG_CRYPTO
        hasDeviceCredential -> AuthStrategy.DEVICE_CREDENTIAL_ONLY
        else -> AuthStrategy.UNAVAILABLE
    }

    internal fun resolveStrictModeBiometricAuthenticators(): Int = STRONG_ONLY

    internal fun resolveWeakModeAuthenticators(
        hasWeakBiometric: Boolean,
        hasDeviceCredential: Boolean
    ): Int = when {
        hasWeakBiometric && hasDeviceCredential -> WEAK_BIOMETRIC or CREDENTIAL_ONLY
        hasWeakBiometric -> WEAK_BIOMETRIC
        else -> CREDENTIAL_ONLY
    }

    fun canUseStrongBiometric(context: Context): Boolean {
        return BiometricManager.from(context).canAuthenticate(STRONG_ONLY) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun canUseWeakBiometric(context: Context): Boolean {
        return BiometricManager.from(context).canAuthenticate(WEAK_BIOMETRIC) ==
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

    fun canAuthenticate(
        context: Context,
        allowWeakBiometric: Boolean = AppSecurityPreferences.isAppLockAllowWeakBiometricEnabled(context)
    ): Boolean {
        val strategy = resolveAuthStrategy(
            allowWeakBiometric = allowWeakBiometric,
            hasStrongBiometric = canUseStrongBiometric(context),
            hasWeakBiometric = if (allowWeakBiometric) canUseWeakBiometric(context) else false,
            hasDeviceCredential = canUseDeviceCredential(context)
        )
        return strategy != AuthStrategy.UNAVAILABLE
    }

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
        subtitle: String? = null,
        allowWeakBiometric: Boolean = AppSecurityPreferences.isAppLockAllowWeakBiometricEnabled(activity),
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {}
    ) {
        val hasStrong = canUseStrongBiometric(activity)
        val hasWeak = if (allowWeakBiometric) canUseWeakBiometric(activity) else false
        val hasCredential = canUseDeviceCredential(activity)
        val strategy = resolveAuthStrategy(
            allowWeakBiometric = allowWeakBiometric,
            hasStrongBiometric = hasStrong,
            hasWeakBiometric = hasWeak,
            hasDeviceCredential = hasCredential
        )
        val resolvedSubtitle = subtitle ?: if (strategy == AuthStrategy.WEAK_OR_CREDENTIAL) {
            "請使用指紋、臉部辨識或裝置密碼驗證身分"
        } else {
            "請使用指紋、強生物辨識或裝置密碼驗證身分"
        }

        when (strategy) {
            AuthStrategy.STRONG_CRYPTO -> {
                val cryptoCipher = createStrongLockCipher()
                if (cryptoCipher != null) {
                    authenticateWithStrongCrypto(
                        activity = activity,
                        cipher = cryptoCipher,
                        title = title,
                        subtitle = resolvedSubtitle,
                        allowCredentialFallback = hasCredential,
                        onSuccess = onSuccess,
                        onError = onError
                    )
                } else if (hasCredential) {
                    authenticateWithDeviceCredential(
                        activity = activity,
                        title = title,
                        subtitle = resolvedSubtitle,
                        onSuccess = onSuccess,
                        onError = onError
                    )
                } else {
                    onError("無法初始化強生物辨識金鑰，且裝置未設定螢幕鎖定密碼")
                }
            }

            AuthStrategy.WEAK_OR_CREDENTIAL -> {
                authenticateWithWeakBiometric(
                    activity = activity,
                    title = title,
                    subtitle = resolvedSubtitle,
                    hasWeak = hasWeak,
                    hasCredential = hasCredential,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }

            AuthStrategy.DEVICE_CREDENTIAL_ONLY -> {
                authenticateWithDeviceCredential(
                    activity = activity,
                    title = title,
                    subtitle = resolvedSubtitle,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }

            AuthStrategy.UNAVAILABLE -> {
                onError(
                    if (allowWeakBiometric) {
                        "此裝置尚未設定指紋、臉部辨識或螢幕鎖定密碼"
                    } else {
                        "此裝置尚未設定強生物辨識（如指紋）或螢幕鎖定密碼"
                    }
                )
            }
        }
    }

    private fun authenticateWithStrongCrypto(
        activity: FragmentActivity,
        cipher: Cipher,
        title: String,
        subtitle: String,
        allowCredentialFallback: Boolean,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val challenge = ByteArray(16).also { SecureRandom().nextBytes(it) }

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                val authedCipher = result.cryptoObject?.cipher
                if (authedCipher == null) {
                    challenge.fill(0)
                    onError("生物辨識未通過硬體加密驗證，請重試")
                    return
                }
                val verified = try {
                    runCatching {
                        val out = authedCipher.doFinal(challenge)
                        val ok = out.isNotEmpty()
                        out.fill(0)
                        ok
                    }.getOrDefault(false)
                } finally {
                    challenge.fill(0)
                }
                if (verified) {
                    onSuccess()
                } else {
                    onError("硬體金鑰驗證失敗，請重試")
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                challenge.fill(0)
                if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON && allowCredentialFallback) {
                    // 延後至下一幀再開啟裝置密碼提示，避免前一個 BiometricFragment 尚未關閉完畢導致競態失敗
                    activity.window.decorView.post {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            authenticateWithDeviceCredential(
                                activity = activity,
                                title = title,
                                subtitle = "請輸入裝置螢幕鎖定密碼／PIN 解鎖",
                                onSuccess = onSuccess,
                                onError = onError
                            )
                        }
                    }
                    return
                }
                val isUserCancel = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                if (!isUserCancel) {
                    onError(errString.toString())
                }
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(resolveStrictModeBiometricAuthenticators())
            .setNegativeButtonText(if (allowCredentialFallback) "改用裝置密碼" else "取消")
            .build()

        try {
            BiometricPrompt(activity, executor, callback)
                .authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
        } catch (t: Throwable) {
            challenge.fill(0)
            if (allowCredentialFallback) {
                authenticateWithDeviceCredential(
                    activity = activity,
                    title = title,
                    subtitle = "強生物辨識啟動異常，請輸入裝置螢幕鎖定密碼解鎖",
                    onSuccess = onSuccess,
                    onError = onError
                )
            } else {
                onError("無法啟動強生物辨識驗證：${t.message ?: "請稍後重試"}")
            }
        }
    }

    private fun authenticateWithWeakBiometric(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        hasWeak: Boolean,
        hasCredential: Boolean,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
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
            val authenticators = resolveWeakModeAuthenticators(
                hasWeakBiometric = hasWeak,
                hasDeviceCredential = hasCredential
            )
            builder.setAllowedAuthenticators(authenticators)
            if (!hasCredential) {
                builder.setNegativeButtonText("取消")
            }
        } else {
            if (hasCredential) {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            } else {
                builder.setAllowedAuthenticators(WEAK_BIOMETRIC)
                builder.setNegativeButtonText("取消")
            }
        }

        BiometricPrompt(activity, executor, callback).authenticate(builder.build())
    }

    private fun authenticateWithDeviceCredential(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(CREDENTIAL_ONLY)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }

        BiometricPrompt(activity, executor, callback).authenticate(builder.build())
    }

    private fun createStrongLockCipher(): Cipher? {
        return try {
            val key = getOrCreateStrongLockKey()
            Cipher.getInstance(CIPHER_TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, key)
            }
        } catch (_: KeyPermanentlyInvalidatedException) {
            // 若使用者新登錄指紋導致舊挑戰金鑰失效，重新產生一把新的 App 鎖挑戰金鑰即可（App 鎖金鑰不儲存資料）
            deleteLockKeyQuietly()
            runCatching {
                val freshKey = generateStrongLockKey()
                Cipher.getInstance(CIPHER_TRANSFORMATION).apply {
                    init(Cipher.ENCRYPT_MODE, freshKey)
                }
            }.getOrNull()
        } catch (_: Throwable) {
            null
        }
    }

    private fun getOrCreateStrongLockKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(LOCK_KEY_ALIAS, null) as? SecretKey
        return existing ?: generateStrongLockKey()
    }

    private fun generateStrongLockKey(): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val specBuilder = KeyGenParameterSpec.Builder(
            LOCK_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            specBuilder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            specBuilder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        keyGenerator.init(specBuilder.build())
        return keyGenerator.generateKey()
    }

    private fun deleteLockKeyQuietly() {
        try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(LOCK_KEY_ALIAS)) {
                ks.deleteEntry(LOCK_KEY_ALIAS)
            }
        } catch (_: Throwable) {
            // 忽略刪除失效鎖定金鑰的例外
        }
    }
}
