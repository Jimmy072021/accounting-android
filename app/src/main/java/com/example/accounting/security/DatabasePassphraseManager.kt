package com.example.accounting.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * S13：管理 SQLCipher 資料庫加密金鑰。
 * - 產生 32 位元組（256-bit）隨機金鑰並以 64 碼小寫十六進位字串表示。
 * - 使用 Android Keystore 硬體保護 AES-256-GCM 主金鑰將其加密後保存於
 *   已排除雲端備份的 `accounting_security_prefs`。
 * - 不綁定生物辨識，確保桌面小工具、每日提醒與背景定時同步於鎖定畫面下仍可正常存取資料庫。
 */
internal object DatabasePassphraseManager {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "morandi_db_master_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private const val PREFS_NAME = "accounting_security_prefs"
    private const val KEY_WRAPPED_PASSPHRASE = "db_wrapped_passphrase_v1"
    private const val KEY_WRAPPED_IV = "db_wrapped_iv_v1"

    @Synchronized
    fun getOrCreatePassphraseHex(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wrappedB64 = prefs.getString(KEY_WRAPPED_PASSPHRASE, null)
        val ivB64 = prefs.getString(KEY_WRAPPED_IV, null)

        if (!wrappedB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            val existing = runCatching {
                val masterKey = getOrCreateMasterKey()
                val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
                cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plainBytes = cipher.doFinal(wrapped)
                try {
                    String(plainBytes, Charsets.UTF_8)
                } finally {
                    plainBytes.fill(0)
                }
            }.getOrNull()
            if (!existing.isNullOrBlank() && existing.length == 64) {
                return existing
            }
        }

        val rawBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val hex = rawBytes.joinToString("") { "%02x".format(it) }
        rawBytes.fill(0)

        val masterKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey)
        val hexBytes = hex.toByteArray(Charsets.UTF_8)
        try {
            val wrapped = cipher.doFinal(hexBytes)
            prefs.edit {
                putString(KEY_WRAPPED_PASSPHRASE, Base64.encodeToString(wrapped, Base64.NO_WRAP))
                putString(KEY_WRAPPED_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            }
        } finally {
            hexBytes.fill(0)
        }
        return hex
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
