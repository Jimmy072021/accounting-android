package com.example.accounting.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.accounting.data.backup.FullBackupSerializer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class PreRestoreSnapshotInfo(
    val fileName: String,
    val createdAtMs: Long,
    val sizeBytes: Long
)

/**
 * P1 + P2 + D-01：安全保存與復原「還原前本機安全快照」。
 * - 存放於 `context.noBackupFilesDir/pre_restore_backups/`（Android 系統自動排除於雲端備份與換機外）。
 * - 寫入前先以 GZIP 壓縮並透過 Android Keystore AES-256-GCM 加密，絕不以明文 JSON 落地。
 * - 提供 [listSnapshots]、[readDecryptedSnapshot]（具解壓縮大小上限防 Zip Bomb）與 [deleteSnapshot]，
 *   讓使用者在誤匯入舊備份覆蓋帳本時，可於設定頁一鍵回復至覆蓋前狀態。
 * - 保留最近 3 份且自動清理超過 7 天的過期快照；於「重置所有資料」時一併永久刪除。
 */
internal object PreRestoreSnapshotStore {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val SNAPSHOT_KEY_ALIAS = "morandi_pre_restore_snapshot_key_v1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val FORMAT_VERSION: Byte = 1
    private const val MIN_IV_BYTES = 12
    private const val MAX_IV_BYTES = 16

    internal const val SNAPSHOT_DIR_NAME = "pre_restore_backups"
    private const val FILE_PREFIX = "pre_restore_"
    private const val FILE_SUFFIX = ".enc"
    private const val MAX_SNAPSHOTS = 3
    private const val MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L

    internal interface KeyBackend {
        fun getExistingKey(): SecretKey?
        fun getOrCreateKey(): SecretKey
    }

    private object AndroidKeyStoreBackend : KeyBackend {
        override fun getExistingKey(): SecretKey? {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            return ks.getKey(SNAPSHOT_KEY_ALIAS, null) as? SecretKey
        }

        override fun getOrCreateKey(): SecretKey {
            getExistingKey()?.let { return it }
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

    fun saveEncryptedSnapshot(
        context: Context,
        json: String,
        nowMs: Long = System.currentTimeMillis()
    ): String? = saveEncryptedSnapshot(context, json, nowMs, AndroidKeyStoreBackend)

    internal fun saveEncryptedSnapshot(
        context: Context,
        json: String,
        nowMs: Long = System.currentTimeMillis(),
        keyBackend: KeyBackend
    ): String? {
        // 先主動清理舊版可能殘留於 filesDir（可被 Auto Backup 讀取）的明文快照
        purgeLegacyPlaintextDir(context)

        val encryptedBytes = runCatching { encryptGzippedJson(json, keyBackend) }.getOrNull() ?: return null
        val dir = File(context.noBackupFilesDir, SNAPSHOT_DIR_NAME).apply { mkdirs() }
        val target = File(dir, "$FILE_PREFIX$nowMs$FILE_SUFFIX")
        target.writeBytes(encryptedBytes)
        target.setLastModified(nowMs)
        pruneSnapshots(dir, nowMs)
        return target.absolutePath
    }

    /**
     * D-01：列出目前仍留存且未過期的還原前安全快照（由新到舊排序）。
     */
    fun listSnapshots(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): List<PreRestoreSnapshotInfo> {
        val dir = File(context.noBackupFilesDir, SNAPSHOT_DIR_NAME)
        if (!dir.exists()) return emptyList()
        pruneSnapshots(dir, nowMs)
        return dir.listFiles { f -> isValidSnapshotFileName(f.name) && f.isFile }
            ?.map { file ->
                val parsedTs = file.name
                    .removePrefix(FILE_PREFIX)
                    .removeSuffix(FILE_SUFFIX)
                    .toLongOrNull()
                    ?: file.lastModified()
                PreRestoreSnapshotInfo(
                    fileName = file.name,
                    createdAtMs = parsedTs,
                    sizeBytes = file.length()
                )
            }
            ?.sortedByDescending { it.createdAtMs }
            .orEmpty()
    }

    /**
     * D-01：解密並解壓縮指定檔名的覆蓋前安全快照（具路徑遍歷防護與解壓上限防 Zip Bomb）。
     */
    fun readDecryptedSnapshot(
        context: Context,
        fileName: String
    ): Result<String> = readDecryptedSnapshot(context, fileName, AndroidKeyStoreBackend)

    internal fun readDecryptedSnapshot(
        context: Context,
        fileName: String,
        keyBackend: KeyBackend
    ): Result<String> = runCatching {
        require(isValidSnapshotFileName(fileName)) { "無效的安全快照檔案名稱" }
        val dir = File(context.noBackupFilesDir, SNAPSHOT_DIR_NAME)
        val file = File(dir, fileName)
        require(file.exists() && file.isFile) { "找不到指定的安全快照檔案" }
        require(file.length() <= FullBackupSerializer.MAX_ENCRYPTED_FILE_BYTES) {
            "安全快照檔案超過大小上限，已拒絕讀取"
        }
        val raw = file.readBytes()
        decryptGzippedJson(raw, keyBackend)
    }

    /**
     * D-01：刪除單一指定的覆蓋前安全快照。
     */
    fun deleteSnapshot(context: Context, fileName: String): Boolean {
        if (!isValidSnapshotFileName(fileName)) return false
        val file = File(File(context.noBackupFilesDir, SNAPSHOT_DIR_NAME), fileName)
        return if (file.exists() && file.isFile) {
            runCatching { file.delete() }.getOrDefault(false)
        } else {
            false
        }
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

    private fun isValidSnapshotFileName(fileName: String): Boolean {
        if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) return false
        if (!fileName.startsWith(FILE_PREFIX) || !fileName.endsWith(FILE_SUFFIX)) return false
        val stamp = fileName.removePrefix(FILE_PREFIX).removeSuffix(FILE_SUFFIX)
        return stamp.isNotEmpty() && stamp.all { it.isDigit() }
    }

    private fun purgeDirectory(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.delete() }
        }
        runCatching { dir.delete() }
    }

    private fun pruneSnapshots(dir: File, nowMs: Long) {
        val files = dir.listFiles { f -> f.isFile && isValidSnapshotFileName(f.name) }
            ?.sortedByDescending { file ->
                file.name.removePrefix(FILE_PREFIX).removeSuffix(FILE_SUFFIX).toLongOrNull()
                    ?: file.lastModified()
            }
            .orEmpty()
        files.forEachIndexed { index, file ->
            val ts = file.name.removePrefix(FILE_PREFIX).removeSuffix(FILE_SUFFIX).toLongOrNull()
                ?: file.lastModified()
            val expired = (nowMs - ts) > MAX_AGE_MS
            if (index >= MAX_SNAPSHOTS || expired) {
                runCatching { file.delete() }
            }
        }
    }

    private fun encryptGzippedJson(json: String, keyBackend: KeyBackend): ByteArray {
        val compressed = ByteArrayOutputStream().use { rawOut ->
            GZIPOutputStream(rawOut).use { gz ->
                gz.write(json.toByteArray(Charsets.UTF_8))
            }
            rawOut.toByteArray()
        }
        val key = keyBackend.getOrCreateKey()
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

    private fun decryptGzippedJson(payload: ByteArray, keyBackend: KeyBackend): String {
        require(payload.size > 2 + MIN_IV_BYTES) { "安全快照格式損壞或資料不完整" }
        val version = payload[0]
        require(version == FORMAT_VERSION) { "不支援的安全快照格式版本（v$version）" }
        val ivLen = payload[1].toInt() and 0xFF
        require(ivLen in MIN_IV_BYTES..MAX_IV_BYTES && payload.size > 2 + ivLen + 16) {
            "安全快照 IV 長度異常或密文不完整"
        }

        val iv = payload.copyOfRange(2, 2 + ivLen)
        val ciphertext = payload.copyOfRange(2 + ivLen, payload.size)
        val key = keyBackend.getExistingKey()
            ?: throw IllegalStateException("找不到本機安全快照解密金鑰，可能因系統重置而失效")
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val compressed = cipher.doFinal(ciphertext)

        // 受限上限的 GZIP 解壓縮，防範 Zip Bomb 記憶體耗盡
        val maxPlainBytes = FullBackupSerializer.MAX_BACKUP_BYTES
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gz ->
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = gz.read(buffer)
                if (read <= 0) break
                total += read
                require(total <= maxPlainBytes) { "安全快照解壓縮後超過大小上限，已中止讀取" }
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
