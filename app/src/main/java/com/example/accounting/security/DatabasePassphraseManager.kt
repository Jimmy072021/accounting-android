package com.example.accounting.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

/**
 * S1：當既有 SQLCipher 資料庫金鑰無法透過 Android Keystore 解包時拋出的明確例外。
 * 呼叫端絕不可覆寫既有包裝金鑰或靜默退回明文 SQLite，應向使用者顯示錯誤並提供重試或備份還原引導。
 */
class DatabaseKeyUnwrapException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

/**
 * F-04：Android Keystore 資料庫主金鑰的實際硬體保護等級（供設定頁如實揭露，尤其在舊版 API 24–29 裝置上）。
 */
enum class KeystoreHardwareLevel(val displayLabel: String) {
    STRONGBOX("獨立安全晶片（StrongBox）"),
    TEE("硬體安全環境（TEE）"),
    SOFTWARE("軟體實作（本裝置無硬體 Keystore）"),
    UNAVAILABLE("無法偵測（尚未初始化或測試環境）")
}

/**
 * S13 + S1 + F-06：管理 SQLCipher 資料庫加密金鑰。
 * - 產生 32 位元組（256-bit）隨機金鑰並直接以 64 位元組小寫 ASCII 十六進位 `ByteArray` 傳遞，
 *   正常建立與開啟加密資料庫全程不建立不可清除的 `String` 副本，並在 `finally` 中將暫存緩衝區歸零。
 * - 使用 Android Keystore AES-256-GCM 主金鑰將其加密後，以同步 `commit = true`
 *   保存於已排除雲端備份的 `accounting_security_prefs`。
 * - 嚴格區分「首次建立」與「既有金鑰解包失敗」：只要偏好檔已有包裝值或磁碟已有加密資料庫，
 *   任何解包異常一律拋出 [DatabaseKeyUnwrapException]，絕不靜默重產覆寫，防止帳本永久無法解密。
 */
internal object DatabasePassphraseManager {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "morandi_db_master_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private val HEX_ASCII_BYTES = "0123456789abcdef".toByteArray(Charsets.US_ASCII)

    internal const val PREFS_NAME = "accounting_security_prefs"
    internal const val KEY_WRAPPED_PASSPHRASE = "db_wrapped_passphrase_v1"
    internal const val KEY_WRAPPED_IV = "db_wrapped_iv_v1"
    internal const val KEY_WRAPPED_PASSPHRASE_PREV = "db_wrapped_passphrase_v1_prev"
    internal const val KEY_WRAPPED_IV_PREV = "db_wrapped_iv_v1_prev"

    internal interface KeyMaterialBackend {
        fun getExistingMasterKey(): SecretKey?
        fun getOrCreateMasterKey(): SecretKey
    }

    private object AndroidKeyStoreBackend : KeyMaterialBackend {
        override fun getExistingMasterKey(): SecretKey? {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            return ks.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        }

        override fun getOrCreateMasterKey(): SecretKey {
            getExistingMasterKey()?.let { return it }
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

    /**
     * F-04：透過 [KeyInfo] 查詢本裝置 Android Keystore 資料庫主金鑰的實際安全等級。
     */
    fun inspectMasterKeyHardwareLevel(): KeystoreHardwareLevel {
        return runCatching {
            val key = AndroidKeyStoreBackend.getExistingMasterKey() ?: return KeystoreHardwareLevel.UNAVAILABLE
            val factory = SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE)
            val keyInfo = factory.getKeySpec(key, KeyInfo::class.java) as KeyInfo
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                when (keyInfo.securityLevel) {
                    KeyProperties.SECURITY_LEVEL_STRONGBOX -> KeystoreHardwareLevel.STRONGBOX
                    KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> KeystoreHardwareLevel.TEE
                    KeyProperties.SECURITY_LEVEL_SOFTWARE -> KeystoreHardwareLevel.SOFTWARE
                    else -> {
                        @Suppress("DEPRECATION")
                        if (keyInfo.isInsideSecureHardware) {
                            KeystoreHardwareLevel.TEE
                        } else {
                            KeystoreHardwareLevel.SOFTWARE
                        }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                if (keyInfo.isInsideSecureHardware) {
                    KeystoreHardwareLevel.TEE
                } else {
                    KeystoreHardwareLevel.SOFTWARE
                }
            }
        }.getOrDefault(KeystoreHardwareLevel.UNAVAILABLE)
    }

    @Synchronized
    fun getOrCreatePassphraseUtf8Bytes(
        context: Context,
        existingEncryptedDbPresent: Boolean = false
    ): ByteArray = getOrCreatePassphraseUtf8Bytes(
        context = context,
        existingEncryptedDbPresent = existingEncryptedDbPresent,
        backend = AndroidKeyStoreBackend
    )

    @Synchronized
    internal fun getOrCreatePassphraseUtf8Bytes(
        context: Context,
        existingEncryptedDbPresent: Boolean,
        backend: KeyMaterialBackend
    ): ByteArray {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wrappedB64 = prefs.getString(KEY_WRAPPED_PASSPHRASE, null)
        val ivB64 = prefs.getString(KEY_WRAPPED_IV, null)
        val prevWrappedB64 = prefs.getString(KEY_WRAPPED_PASSPHRASE_PREV, null)
        val prevIvB64 = prefs.getString(KEY_WRAPPED_IV_PREV, null)

        val hasPrimarySlot = !wrappedB64.isNullOrBlank() || !ivB64.isNullOrBlank()
        val hasBackupSlot = !prevWrappedB64.isNullOrBlank() && !prevIvB64.isNullOrBlank()

        if (hasPrimarySlot || hasBackupSlot) {
            var lastError: Throwable? = null
            if (!wrappedB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
                val primaryResult = unwrapSlotBytes(wrappedB64, ivB64, backend)
                if (primaryResult.isSuccess) {
                    return primaryResult.getOrThrow()
                }
                lastError = primaryResult.exceptionOrNull()
            }
            if (!prevWrappedB64.isNullOrBlank() && !prevIvB64.isNullOrBlank()) {
                val backupResult = unwrapSlotBytes(prevWrappedB64, prevIvB64, backend)
                if (backupResult.isSuccess) {
                    return backupResult.getOrThrow()
                }
                lastError = backupResult.exceptionOrNull() ?: lastError
            }
            // S1：絕不可在此覆寫既有包裝金鑰或產生新金鑰，避免永久毀損既有加密帳本
            throw DatabaseKeyUnwrapException(
                "系統金鑰庫無法解鎖既有的資料庫金鑰，已完整保留原金鑰與加密帳本。請嘗試重開 App 或透過先前匯出的 JSON 備份還原。",
                lastError
            )
        }

        // 若偏好檔完全沒有包裝金鑰，但磁碟已存在非明文 SQLite 的加密資料庫，仍不可盲目生成錯誤金鑰
        if (existingEncryptedDbPresent) {
            throw DatabaseKeyUnwrapException(
                "偵測到已加密的帳本資料庫，但找不到對應的本機金鑰紀錄，已中止開啟以避免清空資料。請從 JSON 備份還原。"
            )
        }

        val rawBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val hexBytes = try {
            encodeLowercaseHexUtf8(rawBytes)
        } finally {
            rawBytes.fill(0)
        }

        try {
            val masterKey = backend.getOrCreateMasterKey()
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, masterKey)
            val wrapped = cipher.doFinal(hexBytes)
            val encodedWrapped = Base64.encodeToString(wrapped, Base64.NO_WRAP)
            val encodedIv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            // S1：採同步寫入（commit()）並同時寫入備援欄位，防止首次建庫途中行程被殺導致金鑰遺失
            @Suppress("ApplySharedPref")
            val committed = prefs.edit()
                .putString(KEY_WRAPPED_PASSPHRASE, encodedWrapped)
                .putString(KEY_WRAPPED_IV, encodedIv)
                .putString(KEY_WRAPPED_PASSPHRASE_PREV, encodedWrapped)
                .putString(KEY_WRAPPED_IV_PREV, encodedIv)
                .commit()
            if (!committed) {
                throw DatabaseKeyUnwrapException("無法同步保存新建立的資料庫加密金鑰")
            }
            return hexBytes
        } catch (e: DatabaseKeyUnwrapException) {
            hexBytes.fill(0)
            throw e
        } catch (e: Throwable) {
            hexBytes.fill(0)
            throw DatabaseKeyUnwrapException("建立資料庫加密金鑰失敗：${e.message}", e)
        }
    }

    /**
     * 僅供既有單元測試驗證往返一致性使用；正式路徑統一呼叫 [getOrCreatePassphraseUtf8Bytes]。
     */
    @Synchronized
    internal fun getOrCreatePassphraseHex(
        context: Context,
        existingEncryptedDbPresent: Boolean,
        backend: KeyMaterialBackend
    ): String {
        val bytes = getOrCreatePassphraseUtf8Bytes(context, existingEncryptedDbPresent, backend)
        return try {
            String(bytes, Charsets.US_ASCII)
        } finally {
            bytes.fill(0)
        }
    }

    /**
     * R-02：僅供使用者於資料庫恢復畫面明確二次確認「隔離舊檔並重建／還原帳本」後呼叫。
     * 嚴禁於正常開啟或解包失敗路徑自動呼叫，避免意外遺失既有加密帳本的金鑰。
     */
    @Synchronized
    internal fun clearWrappedKeySlotsForExplicitReset(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit(commit = true) {
            remove(KEY_WRAPPED_PASSPHRASE)
            remove(KEY_WRAPPED_IV)
            remove(KEY_WRAPPED_PASSPHRASE_PREV)
            remove(KEY_WRAPPED_IV_PREV)
        }
        try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(MASTER_KEY_ALIAS)) {
                ks.deleteEntry(MASTER_KEY_ALIAS)
            }
        } catch (_: Throwable) {
            // Keystore 刪除異常不應阻斷顯式重置
        }
    }

    private fun unwrapSlotBytes(
        wrappedB64: String,
        ivB64: String,
        backend: KeyMaterialBackend
    ): Result<ByteArray> = runCatching {
        val masterKey = backend.getExistingMasterKey()
            ?: throw IllegalStateException("Android Keystore 找不到對應主金鑰 ($MASTER_KEY_ALIAS)")
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(wrapped)
        if (!isValidHexPassphraseBytes(plainBytes)) {
            plainBytes.fill(0)
            throw IllegalArgumentException("解包後的資料庫金鑰格式異常")
        }
        plainBytes
    }

    internal fun encodeLowercaseHexUtf8(rawBytes: ByteArray): ByteArray {
        val out = ByteArray(rawBytes.size * 2)
        for (i in rawBytes.indices) {
            val unsigned = rawBytes[i].toInt() and 0xFF
            out[i * 2] = HEX_ASCII_BYTES[unsigned ushr 4]
            out[i * 2 + 1] = HEX_ASCII_BYTES[unsigned and 0x0F]
        }
        return out
    }

    internal fun isValidHexPassphraseBytes(bytes: ByteArray): Boolean {
        if (bytes.size != 64) return false
        for (b in bytes) {
            val isDigit = b in '0'.code.toByte()..'9'.code.toByte()
            val isLowerHex = b in 'a'.code.toByte()..'f'.code.toByte()
            if (!isDigit && !isLowerHex) return false
        }
        return true
    }
}
