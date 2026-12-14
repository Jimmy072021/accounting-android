package com.example.accounting.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.domain.util.runCatchingCancellable
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 方案一（SAF 自動加密備份）專屬之背景加密密碼保管箱。
 *
 * - 與 [BiometricBackupVault]（需即時強生物辨識）及 [DatabasePassphraseManager]（資料庫主金鑰）完全隔離，
 *   使用獨立 Android Keystore AES-256-GCM 金鑰（無生物辨識門檻），讓背景 `WorkManager` 可在無人值守下
 *   以使用者設定的自動備份密碼產出標準 `v2`（AES-256-GCM + GZIP + AAD）加密備份檔。
 * - 密碼密文僅存於已排除雲端備份的 `accounting_security_prefs`；解出後一律以可清零之 [CharArray] 回傳，
 *   呼叫端應於加密完成後立即在 `finally` 區塊清零。
 */
object AutoBackupPasswordVault {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "morandi_auto_backup_pwd_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private const val PREFS_NAME = "accounting_security_prefs"
    private const val KEY_CIPHERTEXT = "auto_backup_pwd_ciphertext_v1"
    private const val KEY_IV = "auto_backup_pwd_iv_v1"

    internal interface KeyBackend {
        fun getExistingKey(): SecretKey?
        fun getOrCreateKey(): SecretKey
        fun deleteKey()
    }

    private object AndroidKeyStoreBackend : KeyBackend {
        override fun getExistingKey(): SecretKey? {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            return ks.getKey(KEY_ALIAS, null) as? SecretKey
        }

        override fun getOrCreateKey(): SecretKey {
            getExistingKey()?.let { return it }
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            return keyGenerator.generateKey()
        }

        override fun deleteKey() {
            try {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                if (ks.containsAlias(KEY_ALIAS)) {
                    ks.deleteEntry(KEY_ALIAS)
                }
            } catch (_: Throwable) {
                // 忽略 Keystore 刪除異常，確保 prefs 仍能清除
            }
        }
    }

    fun hasPassword(context: Context): Boolean = hasPassword(context, AndroidKeyStoreBackend)

    internal fun hasPassword(context: Context, keyBackend: KeyBackend): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ciphertext = prefs.getString(KEY_CIPHERTEXT, null)
        val iv = prefs.getString(KEY_IV, null)
        if (ciphertext.isNullOrBlank() || iv.isNullOrBlank()) return false
        return try {
            keyBackend.getExistingKey() != null
        } catch (_: Throwable) {
            false
        }
    }

    fun savePassword(context: Context, password: CharArray): Result<Unit> =
        savePassword(context, password, AndroidKeyStoreBackend)

    internal fun savePassword(
        context: Context,
        password: CharArray,
        keyBackend: KeyBackend
    ): Result<Unit> = runCatchingCancellable {
        require(password.size >= BackupCrypto.MIN_PASSWORD_LENGTH) {
            "自動備份加密密碼至少需 ${BackupCrypto.MIN_PASSWORD_LENGTH} 個字元"
        }
        val plainBytes = charsToUtf8Bytes(password)
        try {
            val key = keyBackend.getOrCreateKey()
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val encrypted = cipher.doFinal(plainBytes)
            val iv = cipher.iv
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit(commit = true) {
                putString(KEY_CIPHERTEXT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            }
        } finally {
            plainBytes.fill(0)
        }
    }

    fun loadPasswordChars(context: Context): Result<CharArray> =
        loadPasswordChars(context, AndroidKeyStoreBackend)

    internal fun loadPasswordChars(
        context: Context,
        keyBackend: KeyBackend
    ): Result<CharArray> = runCatchingCancellable {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ciphertextB64 = prefs.getString(KEY_CIPHERTEXT, null)
        val ivB64 = prefs.getString(KEY_IV, null)
        require(!ciphertextB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            "尚未設定自動備份加密密碼"
        }
        val key = keyBackend.getExistingKey()
            ?: throw IllegalStateException("本機自動備份金鑰已失效，請於設定頁重新設定自動備份密碼")
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        val ciphertext = Base64.decode(ciphertextB64, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(ciphertext)
        try {
            val chars = utf8BytesToChars(plainBytes)
            require(chars.size >= BackupCrypto.MIN_PASSWORD_LENGTH) {
                "已儲存的自動備份密碼長度不符，請重新設定"
            }
            chars
        } finally {
            plainBytes.fill(0)
        }
    }

    fun clearPassword(context: Context) = clearPassword(context, AndroidKeyStoreBackend)

    internal fun clearPassword(context: Context, keyBackend: KeyBackend) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit(commit = true) {
            remove(KEY_CIPHERTEXT)
            remove(KEY_IV)
        }
        keyBackend.deleteKey()
    }

    private fun charsToUtf8Bytes(chars: CharArray): ByteArray {
        val byteBuffer = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        val result = ByteArray(byteBuffer.remaining())
        byteBuffer.get(result)
        if (byteBuffer.hasArray()) {
            byteBuffer.array().fill(0)
        }
        return result
    }

    private fun utf8BytesToChars(bytes: ByteArray): CharArray {
        val charBuffer = Charsets.UTF_8.decode(ByteBuffer.wrap(bytes))
        val result = CharArray(charBuffer.remaining())
        charBuffer.get(result)
        if (charBuffer.hasArray()) {
            charBuffer.array().fill('\u0000')
        }
        return result
    }
}
