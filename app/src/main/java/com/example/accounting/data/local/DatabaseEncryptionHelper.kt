package com.example.accounting.data.local

import android.content.Context
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.example.accounting.security.DatabaseKeyUnwrapException
import com.example.accounting.security.DatabasePassphraseManager
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.io.FileOutputStream

/**
 * S13 + S1 + S2 + B3：
 * 負責載入 SQLCipher 原生函式庫、自動修復中斷的遷移備份檔、將既有明文 SQLite 透過
 * `sqlcipher_export` 安全升級為加密資料庫，並建立供 Room 使用的 [SupportOpenHelperFactory]。
 *
 * 失敗即關閉原則（Fail-Closed）：
 * - 在真實 Android 裝置（已載入 SQLCipher 原生函式庫）上，若 Keystore 解包失敗一律拋出
 *   [DatabaseKeyUnwrapException]，絕不靜默退回明文 SQLite。
 * - 若磁碟上已存在非明文 SQLite 檔案（已加密資料庫），即使在無原生函式庫的環境中也絕不交由明文 SQLite 開啟。
 * - 包裝 [SupportSQLiteOpenHelper.Callback.onCorruption] 為非破壞性處理，防止金鑰異常時系統自動刪除帳本檔。
 */
internal object DatabaseEncryptionHelper {

    private const val TAG = "DbEncryptionHelper"
    private val SQLITE_PLAIN_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    @Volatile
    private var nativeLoaded: Boolean? = null

    /** 僅供測試注入；正式環境恆為預設實作 */
    @Volatile
    internal var nativeLibraryLoaderOverride: (() -> Boolean)? = null

    /** 僅供測試注入；正式環境恆委派至 [DatabasePassphraseManager.getOrCreatePassphraseHex] */
    @Volatile
    internal var passphraseProviderOverride: ((Context, Boolean) -> String)? = null

    fun createOpenHelperFactoryOrNull(
        context: Context,
        dbName: String
    ): SupportSQLiteOpenHelper.Factory? {
        val dbFile = context.getDatabasePath(dbName)
        recoverInterruptedMigrationIfNeeded(dbFile)

        val existingEncryptedDbPresent = isExistingEncryptedDatabaseFile(dbFile)

        if (!ensureNativeLoaded()) {
            // S2：若磁碟已存在加密資料庫，絕不允許靜默退回明文 SQLite（否則會觸發 onCorruption 刪除資料庫）
            if (existingEncryptedDbPresent) {
                throw DatabaseKeyUnwrapException(
                    "找不到 SQLCipher 原生加密元件，無法開啟已加密的帳本資料庫，已中止開啟以保護資料。"
                )
            }
            return null
        }

        // S1 + S2：正式環境嚴格失敗即關閉，不可吞掉 Keystore 異常改用明文 SQLite
        val provider = passphraseProviderOverride ?: DatabasePassphraseManager::getOrCreatePassphraseHex
        val passphraseHex = provider(context, existingEncryptedDbPresent)

        migratePlaintextDatabaseIfNeeded(dbFile, passphraseHex)

        val passphraseBytes = passphraseHex.toByteArray(Charsets.UTF_8)
        return NonDestructiveFactoryWrapper(SupportOpenHelperFactory(passphraseBytes))
    }

    private fun ensureNativeLoaded(): Boolean {
        nativeLibraryLoaderOverride?.let { return it() }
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
     * B3：若前次明文轉加密在 `renameTo` 階段中斷導致主檔遺失但 `.plain_bak` 尚存，
     * 啟動時自動將 `.plain_bak` 還原為主檔並清除未完成暫存檔，避免 Room 重建空帳本。
     */
    internal fun recoverInterruptedMigrationIfNeeded(dbFile: File) {
        val parentDir = dbFile.parentFile ?: return
        val tempEncrypted = File(parentDir, "${dbFile.name}.sqlcipher_tmp")
        val plainBackup = File(parentDir, "${dbFile.name}.plain_bak")

        if (!dbFile.exists() && plainBackup.exists()) {
            Log.w(TAG, "Recovering interrupted DB migration from ${plainBackup.name}")
            if (tempEncrypted.exists()) {
                tempEncrypted.delete()
            }
            val restored = plainBackup.renameTo(dbFile)
            if (!restored) {
                throw IllegalStateException("偵測到前次資料庫遷移中斷，但無法還原原備份檔 ${plainBackup.name}")
            }
            return
        }

        // 若主檔已是完整加密資料庫且殘留前次遷移備份檔，清理殘檔避免磁碟殘留明文
        if (dbFile.exists() && isExistingEncryptedDatabaseFile(dbFile)) {
            if (plainBackup.exists()) plainBackup.delete()
            if (tempEncrypted.exists()) tempEncrypted.delete()
        }
    }

    /**
     * 偵測既有未加密資料庫（檔頭為 `SQLite format 3\0`），以 `sqlcipher_export` 原地安全轉換為加密資料庫。
     */
    internal fun migratePlaintextDatabaseIfNeeded(dbFile: File, passphraseHex: String) {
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
            // 先將 WAL 內容寫回主檔並讀取原始 Room schema user_version（sqlcipher_export 不會自動複製 user_version）
            plainDb.rawExecSQL("PRAGMA wal_checkpoint(TRUNCATE);")
            val originalVersion = plainDb.version
            val safePath = tempEncrypted.absolutePath.replace("'", "''")
            plainDb.rawExecSQL("ATTACH DATABASE '$safePath' AS encrypted KEY '$passphraseHex';")
            plainDb.rawQuery("SELECT sqlcipher_export('encrypted');", null).use { cursor ->
                cursor.moveToFirst()
            }
            if (originalVersion > 0) {
                plainDb.rawExecSQL("PRAGMA encrypted.user_version = $originalVersion;")
            }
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

        // B3：替換前先 fsync 確保加密檔完整落盤
        runCatching {
            FileOutputStream(tempEncrypted, true).use { it.fd.sync() }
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

    internal fun isExistingEncryptedDatabaseFile(file: File): Boolean =
        file.exists() && file.length() >= SQLITE_PLAIN_HEADER.size && !isPlaintextSqliteFile(file)

    /**
     * S2：包裝 [SupportSQLiteOpenHelper.Factory]，覆寫 `onCorruption` 避免 AndroidX 預設實作刪除使用者的加密帳本檔。
     */
    private class NonDestructiveFactoryWrapper(
        private val delegate: SupportSQLiteOpenHelper.Factory
    ) : SupportSQLiteOpenHelper.Factory {
        override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
            val wrappedCallback = NonDestructiveCallback(configuration.callback)
            val wrappedConfig = SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                .name(configuration.name)
                .callback(wrappedCallback)
                .noBackupDirectory(configuration.useNoBackupDirectory)
                .allowDataLossOnRecovery(false)
                .build()
            return delegate.create(wrappedConfig)
        }
    }

    private class NonDestructiveCallback(
        private val delegate: SupportSQLiteOpenHelper.Callback
    ) : SupportSQLiteOpenHelper.Callback(delegate.version) {
        override fun onConfigure(db: SupportSQLiteDatabase) = delegate.onConfigure(db)
        override fun onCreate(db: SupportSQLiteDatabase) = delegate.onCreate(db)
        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
            delegate.onUpgrade(db, oldVersion, newVersion)
        override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
            delegate.onDowngrade(db, oldVersion, newVersion)
        override fun onOpen(db: SupportSQLiteDatabase) = delegate.onOpen(db)
        override fun onCorruption(db: SupportSQLiteDatabase) {
            Log.e(TAG, "Non-destructive corruption handler invoked for ${db.path}; preserving DB file intact")
        }
    }
}
