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
 * S1：當既有 SQLCipher 資料庫金鑰無法透過 Android Keystore 解包時拋出的明確例外。
 * 呼叫端絕不可覆寫既有包裝金鑰或靜默退回明文 SQLite，應向使用者顯示錯誤並提供重試或備份還原引導。
 */
class DatabaseKeyUnwrapException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

/**
 * S13 + S1：管理 SQLCipher 資料庫加密金鑰。
 * - 產生 32 位元組（256-bit）隨機金鑰並以 64 碼小寫十六進位字串表示。
 * - 使用 Android Keystore 硬體保護 AES-256-GCM 主金鑰將其加密後，以同步 `commit = true`
 *   保存於已排除雲端備份的 `accounting_security_prefs`。
 * - 嚴格區分「首次建立」與「既有金鑰解包失敗」：只要偏好檔已有包裝值或磁碟已有加密資料庫，
 *   任何解包異常一律拋出 [DatabaseKeyUnwrapException]，絕不靜默重產覆寫，防止帳本永久無法解密。
 */
internal object DatabasePassphraseManager {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "morandi_db_master_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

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

    @Synchronized
    fun getOrCreatePassphraseHex(
        context: Context,
        existingEncryptedDbPresent: Boolean = false
    ): String = getOrCreatePassphraseHex(
        context = context,
        existingEncryptedDbPresent = existingEncryptedDbPresent,
        backend = AndroidKeyStoreBackend
    )

    @Synchronized
    internal fun getOrCreatePassphraseHex(
        context: Context,
        existingEncryptedDbPresent: Boolean,
        backend: KeyMaterialBackend
    ): String {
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
                val primaryResult = unwrapSlot(wrappedB64, ivB64, backend)
                if (primaryResult.isSuccess) {
                    return primaryResult.getOrThrow()
                }
                lastError = primaryResult.exceptionOrNull()
            }
            if (!prevWrappedB64.isNullOrBlank() && !prevIvB64.isNullOrBlank()) {
                val backupResult = unwrapSlot(prevWrappedB64, prevIvB64, backend)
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
        val hex = rawBytes.joinToString("") { "%02x".format(it) }
        rawBytes.fill(0)

        val hexBytes = hex.toByteArray(Charsets.UTF_8)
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
        } catch (e: DatabaseKeyUnwrapException) {
            throw e
        } catch (e: Throwable) {
            throw DatabaseKeyUnwrapException("建立資料庫加密金鑰失敗：${e.message}", e)
        } finally {
            hexBytes.fill(0)
        }
        return hex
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
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(MASTER_KEY_ALIAS)) {
                ks.deleteEntry(MASTER_KEY_ALIAS)
            }
        }
    }

    private fun unwrapSlot(
        wrappedB64: String,
        ivB64: String,
        backend: KeyMaterialBackend
    ): Result<String> = runCatching {
        val masterKey = backend.getExistingMasterKey()
            ?: throw IllegalStateException("Android Keystore 找不到對應主金鑰 ($MASTER_KEY_ALIAS)")
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(wrapped)
        try {
            val hex = String(plainBytes, Charsets.UTF_8)
            require(hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) {
                "解包後的資料庫金鑰格式異常"
            }
            hex
        } finally {
            plainBytes.fill(0)
        }
    }
}
