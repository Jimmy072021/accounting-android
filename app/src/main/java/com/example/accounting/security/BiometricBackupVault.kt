package com.example.accounting.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 方案 A（密碼 + 指紋快捷加解密）之本機硬體安全金鑰箱。
 *
 * - 使用 Android Keystore 產生 256-bit AES/GCM 硬體保護金鑰（綁定 BIOMETRIC_STRONG，每次加解密皆須即時指紋驗證）。
 * - S14：採雙別名（A/B）輪替寫入——重新綁定密碼時先在備用別名建立暫存金鑰，
 *   待指紋驗證與加密寫入成功後才切換 active alias 並刪除舊金鑰；若中途取消或失敗則刪除暫存金鑰，原綁定完好無損。
 * - 僅將「經 Keystore 加密後的備份密碼密文與 IV」存放於已排除雲端備份的 `accounting_security_prefs`。
 */
object BiometricBackupVault {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS_A = "morandi_backup_biometric_key_v1"
    private const val KEY_ALIAS_B = "morandi_backup_biometric_key_v2"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private const val PREFS_NAME = "accounting_security_prefs"
    private const val KEY_VAULT_CIPHERTEXT = "backup_vault_ciphertext_v1"
    private const val KEY_VAULT_IV = "backup_vault_iv_v1"
    private const val KEY_VAULT_ACTIVE_ALIAS = "backup_vault_active_alias_v1"

    private const val AUTHENTICATOR = BiometricManager.Authenticators.BIOMETRIC_STRONG

    /**
     * 檢查裝置是否已登錄強生物辨識（如指紋），可供 Keystore CryptoObject 綁定使用。
     */
    fun canUseBiometricVault(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(AUTHENTICATOR) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /**
     * 檢查本機是否已綁定指紋記憶備份密碼（同時驗證 Keystore 金鑰存在於本裝置）。
     */
    fun hasSavedPassword(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ciphertext = prefs.getString(KEY_VAULT_CIPHERTEXT, null)
        val iv = prefs.getString(KEY_VAULT_IV, null)
        if (ciphertext.isNullOrBlank() || iv.isNullOrBlank()) return false

        val activeAlias = getActiveAlias(context)
        val hasKey = runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            ks.containsAlias(activeAlias)
        }.getOrDefault(false)

        if (!hasKey) {
            clearStoredCiphertextOnly(context)
            return false
        }
        return true
    }

    /**
     * 透過即時指紋驗證將備份密碼加密存入本機安全金鑰箱（S14：不提前摧毀既有金鑰）。
     */
    fun savePasswordWithBiometric(
        activity: FragmentActivity,
        password: String,
        onSuccess: () -> Unit,
        onCancel: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        if (!canUseBiometricVault(activity)) {
            onError("此裝置尚未設定指紋或強生物辨識，請先於系統設定登錄指紋")
            return
        }

        val previousAlias = getActiveAlias(activity)
        val stagingAlias = if (previousAlias == KEY_ALIAS_A) KEY_ALIAS_B else KEY_ALIAS_A

        val cipher = runCatching {
            val secretKey = generateFreshBiometricKey(stagingAlias)
            Cipher.getInstance(CIPHER_TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, secretKey)
            }
        }.getOrElse { err ->
            deleteKeyAliasQuietly(stagingAlias)
            onError("無法初始化硬體安全金鑰：${err.message ?: "未知錯誤"}")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                val authedCipher = result.cryptoObject?.cipher
                if (authedCipher == null) {
                    deleteKeyAliasQuietly(stagingAlias)
                    onError("指紋驗證未回傳加密通道，請重試")
                    return
                }
                val plainBytes = password.toByteArray(Charsets.UTF_8)
                try {
                    val encryptedBytes = authedCipher.doFinal(plainBytes)
                    val ivBytes = authedCipher.iv
                    activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                        putString(KEY_VAULT_CIPHERTEXT, Base64.encodeToString(encryptedBytes, Base64.NO_WRAP))
                        putString(KEY_VAULT_IV, Base64.encodeToString(ivBytes, Base64.NO_WRAP))
                        putString(KEY_VAULT_ACTIVE_ALIAS, stagingAlias)
                    }
                    // 新金鑰與密文皆已安全落地，才刪除舊別名金鑰
                    if (previousAlias != stagingAlias) {
                        deleteKeyAliasQuietly(previousAlias)
                    }
                    onSuccess()
                } catch (e: Exception) {
                    deleteKeyAliasQuietly(stagingAlias)
                    onError("儲存指紋備份密碼失敗：${e.message ?: "請重試"}")
                } finally {
                    plainBytes.fill(0)
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                // 使用者取消或驗證失敗：只清除暫存金鑰，完整保留既有綁定
                deleteKeyAliasQuietly(stagingAlias)
                if (isCancelError(errorCode)) {
                    onCancel()
                } else {
                    onError(errString.toString())
                }
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("綁定指紋加密備份")
            .setSubtitle("請驗證指紋，以便日後一鍵加解密備份（換新手機仍請用密碼還原）")
            .setNegativeButtonText("取消")
            .setAllowedAuthenticators(AUTHENTICATOR)
            .build()

        BiometricPrompt(activity, executor, callback)
            .authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
    }

    /**
     * 透過即時指紋驗證取出已加密儲存於本機的備份密碼。
     */
    fun unlockPasswordWithBiometric(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: (String) -> Unit,
        onInvalidated: (String) -> Unit,
        onCancel: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        if (!canUseBiometricVault(activity)) {
            onError("此裝置目前無法使用指紋辨識，請改用手動輸入密碼")
            return
        }

        val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cipherB64 = prefs.getString(KEY_VAULT_CIPHERTEXT, null)
        val ivB64 = prefs.getString(KEY_VAULT_IV, null)
        if (cipherB64.isNullOrBlank() || ivB64.isNullOrBlank()) {
            onInvalidated("本機尚未綁定指紋備份密碼，請手動輸入密碼")
            return
        }

        val ciphertext = runCatching { Base64.decode(cipherB64, Base64.NO_WRAP) }.getOrNull()
        val iv = runCatching { Base64.decode(ivB64, Base64.NO_WRAP) }.getOrNull()
        if (ciphertext == null || iv == null) {
            clearSavedPassword(activity)
            onInvalidated("指紋記憶資料異常，已自動清除，請改用手動輸入密碼")
            return
        }

        val activeAlias = getActiveAlias(activity)
        val cipher = try {
            val secretKey = loadExistingKey(activeAlias)
            if (secretKey == null) {
                clearSavedPassword(activity)
                onInvalidated("找不到本機指紋金鑰，請手動輸入原本的備份密碼")
                return
            }
            Cipher.getInstance(CIPHER_TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            }
        } catch (_: KeyPermanentlyInvalidatedException) {
            clearSavedPassword(activity)
            onInvalidated("偵測到系統指紋設定變更，已自動清除舊綁定，請手動輸入密碼（之後可重新綁定指紋）")
            return
        } catch (e: Exception) {
            onError("無法啟動指紋解密：${e.message ?: "請改用手動輸入密碼"}")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                val authedCipher = result.cryptoObject?.cipher
                if (authedCipher == null) {
                    onError("指紋驗證未回傳解密通道，請改用手動輸入密碼")
                    return
                }
                var plainBytes: ByteArray? = null
                try {
                    plainBytes = authedCipher.doFinal(ciphertext)
                    val password = String(plainBytes, Charsets.UTF_8)
                    onSuccess(password)
                } catch (e: Exception) {
                    onError("指紋解密失敗，請改用手動輸入密碼：${e.message ?: ""}".trimEnd('：'))
                } finally {
                    plainBytes?.fill(0)
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (isCancelError(errorCode)) {
                    onCancel()
                } else {
                    onError(errString.toString())
                }
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("改用密碼")
            .setAllowedAuthenticators(AUTHENTICATOR)
            .build()

        BiometricPrompt(activity, executor, callback)
            .authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
    }

    /**
     * 清除本機指紋記憶的備份密碼與 Keystore 金鑰（不影響已匯出備份檔的密碼解密）。
     */
    fun clearSavedPassword(context: Context) {
        clearStoredCiphertextOnly(context)
        deleteKeyAliasQuietly(KEY_ALIAS_A)
        deleteKeyAliasQuietly(KEY_ALIAS_B)
    }

    private fun getActiveAlias(context: Context): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_VAULT_ACTIVE_ALIAS, null)
        return if (saved == KEY_ALIAS_B) KEY_ALIAS_B else KEY_ALIAS_A
    }

    private fun clearStoredCiphertextOnly(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            remove(KEY_VAULT_CIPHERTEXT)
            remove(KEY_VAULT_IV)
            remove(KEY_VAULT_ACTIVE_ALIAS)
        }
    }

    private fun deleteKeyAliasQuietly(alias: String) {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(alias)) {
                ks.deleteEntry(alias)
            }
        }
    }

    private fun loadExistingKey(alias: String): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return ks.getKey(alias, null) as? SecretKey
    }

    private fun generateFreshBiometricKey(alias: String): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }

    private fun isCancelError(errorCode: Int): Boolean {
        return errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
            errorCode == BiometricPrompt.ERROR_CANCELED
    }
}
