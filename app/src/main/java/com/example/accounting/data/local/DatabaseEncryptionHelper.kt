package com.example.accounting.data.local

import android.content.Context
import android.util.Log
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.example.accounting.security.DatabasePassphraseManager
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

/**
 * S13：負責載入 SQLCipher 原生函式庫、自動將既有明文 SQLite 資料庫透過 `sqlcipher_export`
 * 無縫升級為加密資料庫，並建立供 Room 使用的 [SupportOpenHelperFactory]。
 */
internal object DatabaseEncryptionHelper {

    private const val TAG = "DbEncryptionHelper"
    private val SQLITE_PLAIN_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    @Volatile
    private var nativeLoaded: Boolean? = null

    fun createOpenHelperFactoryOrNull(
        context: Context,
        dbName: String
    ): SupportSQLiteOpenHelper.Factory? {
        if (!ensureNativeLoaded()) return null

        val passphraseHex = runCatching {
            DatabasePassphraseManager.getOrCreatePassphraseHex(context)
        }.getOrElse { err ->
            Log.e(TAG, "Failed to obtain keystore DB passphrase", err)
            return null
        }

        val dbFile = context.getDatabasePath(dbName)
        migratePlaintextDatabaseIfNeeded(dbFile, passphraseHex)

        val passphraseBytes = passphraseHex.toByteArray(Charsets.UTF_8)
        return SupportOpenHelperFactory(passphraseBytes)
    }

    private fun ensureNativeLoaded(): Boolean {
        nativeLoaded?.let { return it }
        return synchronized(this) {
            nativeLoaded ?: try {
                System.loadLibrary("sqlcipher")
                true
            } catch (_: UnsatisfiedLinkError) {
                // 例如 JVM Robolectric 單元測試環境無 Android 原生 .so，退回標準 SQLite Factory
                false
            }.also { nativeLoaded = it }
        }
    }

    /**
     * 偵測既有未加密資料庫（檔頭為 `SQLite format 3\0`），以 `sqlcipher_export` 原地安全轉換為加密資料庫。
     */
    private fun migratePlaintextDatabaseIfNeeded(dbFile: File, passphraseHex: String) {
        if (!dbFile.exists() || dbFile.length() < SQLITE_PLAIN_HEADER.size) return
        if (!isPlaintextSqliteFile(dbFile)) return

        val parentDir = dbFile.parentFile ?: return
        val tempEncrypted = File(parentDir, "${dbFile.name}.sqlcipher_tmp")
        val plainBackup = File(parentDir, "${dbFile.name}.plain_bak")
        if (tempEncrypted.exists()) tempEncrypted.delete()

        var plainDb: SQLiteDatabase? = null
        try {
            plainDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                ByteArray(0),
                null,
                SQLiteDatabase.OPEN_READWRITE,
                null
            )
            // 先將 WAL 內容寫回主檔再匯出
            plainDb.rawExecSQL("PRAGMA wal_checkpoint(TRUNCATE);")
            val safePath = tempEncrypted.absolutePath.replace("'", "''")
            plainDb.rawExecSQL("ATTACH DATABASE '$safePath' AS encrypted KEY '$passphraseHex';")
            plainDb.rawExecSQL("SELECT sqlcipher_export('encrypted');")
            plainDb.rawExecSQL("DETACH DATABASE encrypted;")
        } catch (e: Throwable) {
            Log.e(TAG, "Plaintext to SQLCipher migration failed; keeping original DB intact", e)
            tempEncrypted.delete()
            throw IllegalStateException("資料庫加密升級失敗，已保留原資料避免遺失", e)
        } finally {
            runCatching { plainDb?.close() }
        }

        if (!tempEncrypted.exists() || tempEncrypted.length() == 0L || isPlaintextSqliteFile(tempEncrypted)) {
            tempEncrypted.delete()
            throw IllegalStateException("加密後的資料庫檔案驗證失敗")
        }

        // 清除舊 WAL/SHM 並原子替換檔案
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        File("${dbFile.absolutePath}-journal").delete()
        if (plainBackup.exists()) plainBackup.delete()

        check(dbFile.renameTo(plainBackup)) { "無法備份原資料庫以進行替換" }
        if (!tempEncrypted.renameTo(dbFile)) {
            // 回滾
            plainBackup.renameTo(dbFile)
            tempEncrypted.delete()
            throw IllegalStateException("無法替換加密資料庫，已自動還原原資料庫")
        }
        plainBackup.delete()
    }

    internal fun isPlaintextSqliteFile(file: File): Boolean {
        if (!file.exists() || file.length() < SQLITE_PLAIN_HEADER.size) return false
        val header = ByteArray(SQLITE_PLAIN_HEADER.size)
        val read = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(-1)
        return read == SQLITE_PLAIN_HEADER.size && header.contentEquals(SQLITE_PLAIN_HEADER)
    }
}
