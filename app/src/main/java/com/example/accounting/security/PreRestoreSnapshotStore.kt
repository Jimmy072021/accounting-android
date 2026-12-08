package com.example.accounting.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * P1 + P2：安全保存還原前本機安全快照。
 * - 存放於 `context.noBackupFilesDir/pre_restore_backups/`（Android 系統自動排除於雲端備份與換機外）。
 * - 寫入前先以 GZIP 壓縮並透過 Android Keystore AES-256-GCM 加密，絕不以明文 JSON 落地。
 * - 每次寫入或清除時自動清除舊版遺留於 `filesDir/pre_restore_backups/` 的明文快照。
 * - 保留最近 3 份且自動清理超過 7 天的過期快照；於「重置所有資料」時一併永久刪除。
 */
internal object PreRestoreSnapshotStore {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val SNAPSHOT_KEY_ALIAS = "morandi_pre_restore_snapshot_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val FORMAT_VERSION: Byte = 1

    internal const val SNAPSHOT_DIR_NAME = "pre_restore_backups"
    private const val MAX_SNAPSHOTS = 3
    private const val MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L

    fun saveEncryptedSnapshot(
        context: Context,
        json: String,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        // 先主動清理舊版可能殘留於 filesDir（可被 Auto Backup 讀取）的明文快照
        purgeLegacyPlaintextDir(context)

        val encryptedBytes = runCatching { encryptGzippedJson(json) }.getOrNull() ?: return null
        val dir = File(context.noBackupFilesDir, SNAPSHOT_DIR_NAME).apply { mkdirs() }
        val target = File(dir, "pre_restore_$nowMs.enc")
        target.writeBytes(encryptedBytes)
        pruneSnapshots(dir, nowMs)
        return target.absolutePath
    }

    /**
     * P2：永久清除所有還原前快照（含新版 noBackupFilesDir 加密檔與舊版 filesDir 殘留檔）。
     */
    fun clearAllSnapshots(context: Context) {
        purgeDirectory(File(context.noBackupFilesDir, SNAPSHOT_DIR_NAME))
        purgeLegacyPlaintextDir(context)
    }

    internal fun purgeLegacyPlaintextDir(context: Context) {
        purgeDirectory(File(context.filesDir, SNAPSHOT_DIR_NAME))
    }

    private fun purgeDirectory(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.delete() }
        }
        runCatching { dir.delete() }
    }

    private fun pruneSnapshots(dir: File, nowMs: Long) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".enc") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        files.forEachIndexed { index, file ->
            val expired = (nowMs - file.lastModified()) > MAX_AGE_MS
            if (index >= MAX_SNAPSHOTS || expired) {
                runCatching { file.delete() }
            }
        }
    }

    private fun encryptGzippedJson(json: String): ByteArray {
        val compressed = ByteArrayOutputStream().use { rawOut ->
            GZIPOutputStream(rawOut).use { gz ->
                gz.write(json.toByteArray(Charsets.UTF_8))
            }
            rawOut.toByteArray()
        }
        val key = getOrCreateSnapshotKey()
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(compressed)
        return ByteArray(2 + iv.size + ciphertext.size).apply {
            this[0] = FORMAT_VERSION
            this[1] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 2, iv.size)
            System.arraycopy(ciphertext, 0, this, 2 + iv.size, ciphertext.size)
        }
    }

    private fun getOrCreateSnapshotKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(SNAPSHOT_KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            SNAPSHOT_KEY_ALIAS,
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
