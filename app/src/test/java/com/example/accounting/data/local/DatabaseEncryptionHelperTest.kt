package com.example.accounting.data.local

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.security.DatabaseKeyUnwrapException
import com.example.accounting.security.DatabasePassphraseManager
import com.example.accounting.security.PreRestoreSnapshotStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DatabaseEncryptionHelperTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "db_enc_test_${System.nanoTime()}").apply { mkdirs() }
        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = null
        DatabaseEncryptionHelper.passphraseProviderOverride = null
        DatabaseEncryptionHelper.allowPlaintextFallbackForTesting = false
        context.getSharedPreferences(DatabasePassphraseManager.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun tearDown() {
        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = null
        DatabaseEncryptionHelper.passphraseProviderOverride = null
        DatabaseEncryptionHelper.allowPlaintextFallbackForTesting = false
        tempDir.deleteRecursively()
    }

    @Test
    fun t1_isPlaintextSqliteFile_detectsHeaderAndRejectsEncryptedOrShortFiles() {
        val missing = File(tempDir, "missing.db")
        assertFalse(DatabaseEncryptionHelper.isPlaintextSqliteFile(missing))

        val shortFile = File(tempDir, "short.db").apply { writeBytes("SQLite".toByteArray()) }
        assertFalse(DatabaseEncryptionHelper.isPlaintextSqliteFile(shortFile))

        val plainDb = File(tempDir, "plain.db").apply {
            writeBytes("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(64))
        }
        assertTrue(DatabaseEncryptionHelper.isPlaintextSqliteFile(plainDb))

        val encryptedDb = File(tempDir, "enc.db").apply {
            writeBytes(ByteArray(128) { (it * 31 + 7).toByte() })
        }
        assertFalse(DatabaseEncryptionHelper.isPlaintextSqliteFile(encryptedDb))
    }

    @Test
    fun b3_recoverInterruptedMigrationIfNeeded_restoresOrphanedPlainBakWhenDbMissing() {
        val dbFile = File(tempDir, "accounting.db")
        val plainBak = File(tempDir, "accounting.db.plain_bak").apply {
            writeBytes("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(32) { 1 })
        }
        val tmpFile = File(tempDir, "accounting.db.sqlcipher_tmp").apply {
            writeBytes(ByteArray(16) { 9 })
        }

        DatabaseEncryptionHelper.recoverInterruptedMigrationIfNeeded(dbFile)

        assertTrue(dbFile.exists())
        assertTrue(DatabaseEncryptionHelper.isPlaintextSqliteFile(dbFile))
        assertFalse(plainBak.exists())
        assertFalse(tmpFile.exists())
    }

    @Test
    fun b3_recoverInterruptedMigrationIfNeeded_cleansStaleFilesWhenEncryptedDbExists() {
        val dbFile = File(tempDir, "accounting.db").apply {
            writeBytes(ByteArray(128) { (it + 13).toByte() })
        }
        val plainBak = File(tempDir, "accounting.db.plain_bak").apply {
            writeBytes("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(32))
        }
        val tmpFile = File(tempDir, "accounting.db.sqlcipher_tmp").apply {
            writeBytes(ByteArray(32))
        }

        DatabaseEncryptionHelper.recoverInterruptedMigrationIfNeeded(dbFile)

        assertTrue(dbFile.exists())
        assertFalse(plainBak.exists())
        assertFalse(tmpFile.exists())
    }

    @Test
    fun s2_f2_createOpenHelperFactoryOrNull_failsClosedWhenNativeLibMissingInProductionEvenOnFreshInstall() {
        val dbName = "encrypted_without_native.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        dbFile.writeBytes(ByteArray(128) { (it * 17 + 3).toByte() })

        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = { false }
        DatabaseEncryptionHelper.allowPlaintextFallbackForTesting = false
        var thrownExisting: Throwable? = null
        try {
            DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, dbName)
        } catch (t: Throwable) {
            thrownExisting = t
        } finally {
            dbFile.delete()
        }
        assertTrue("應拋出 DatabaseKeyUnwrapException，實際為 $thrownExisting", thrownExisting is DatabaseKeyUnwrapException)

        // F2：正式建置預設（allowPlaintextFallbackForTesting = false）即使為全新安裝亦嚴格 Fail-Closed，絕不靜默退回明文
        val freshDbName = "fresh_prod_fail_closed.db"
        context.getDatabasePath(freshDbName).delete()
        var thrownFresh: Throwable? = null
        try {
            DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, freshDbName)
        } catch (t: Throwable) {
            thrownFresh = t
        }
        assertTrue("正式建置載入原生函式庫失敗不得退回明文 SQLite，應拋出 DatabaseKeyUnwrapException", thrownFresh is DatabaseKeyUnwrapException)

        // 僅於明確開啟測試旗標 allowPlaintextFallbackForTesting = true 且尚無加密資料庫時才允許退回標準 SQLite
        DatabaseEncryptionHelper.allowPlaintextFallbackForTesting = true
        assertNull(DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, freshDbName))
    }

    @Test
    fun s1_s2_createOpenHelperFactoryOrNull_propagatesKeyUnwrapErrorInsteadOfFallback() {
        val dbName = "fail_closed_key_error.db"
        context.getDatabasePath(dbName).delete()

        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = { true }
        DatabaseEncryptionHelper.passphraseProviderOverride = { _, _ ->
            throw DatabaseKeyUnwrapException("模擬 Keystore 暫時失效")
        }

        var thrown: Throwable? = null
        try {
            DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, dbName)
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue("不可靜默退回明文 SQLite，應拋出 DatabaseKeyUnwrapException", thrown is DatabaseKeyUnwrapException)
    }

    @Test
    fun s1_passphraseManager_persistsSynchronouslyAndNeverOverwritesOnUnwrapFailure() {
        val primaryKey = generateAes256Key()
        var currentKey: SecretKey? = primaryKey
        val backend = object : DatabasePassphraseManager.KeyMaterialBackend {
            override fun getExistingMasterKey(): SecretKey? = currentKey
            override fun getOrCreateMasterKey(): SecretKey = currentKey ?: error("Keystore unavailable")
        }

        val createdHex = DatabasePassphraseManager.getOrCreatePassphraseHex(
            context = context,
            existingEncryptedDbPresent = false,
            backend = backend
        )
        assertEquals(64, createdHex.length)

        val prefs = context.getSharedPreferences(DatabasePassphraseManager.PREFS_NAME, Context.MODE_PRIVATE)
        val savedPrimary = prefs.getString(DatabasePassphraseManager.KEY_WRAPPED_PASSPHRASE, null)
        val savedBackup = prefs.getString(DatabasePassphraseManager.KEY_WRAPPED_PASSPHRASE_PREV, null)
        assertFalse(savedPrimary.isNullOrBlank())
        assertEquals(savedPrimary, savedBackup)

        // 正常解包應回傳完全相同金鑰
        val unwrappedHex = DatabasePassphraseManager.getOrCreatePassphraseHex(
            context = context,
            existingEncryptedDbPresent = true,
            backend = backend
        )
        assertEquals(createdHex, unwrappedHex)

        // 模擬 Keystore 暫時異常或回傳錯誤主金鑰：必須拋出 DatabaseKeyUnwrapException 且絕不覆寫原包裝值
        currentKey = generateAes256Key()
        var unwrapError: Throwable? = null
        try {
            DatabasePassphraseManager.getOrCreatePassphraseHex(
                context = context,
                existingEncryptedDbPresent = true,
                backend = backend
            )
        } catch (t: Throwable) {
            unwrapError = t
        }
        assertTrue(unwrapError is DatabaseKeyUnwrapException)
        assertEquals(
            "解包失敗後必須保留原包裝金鑰，絕不可覆寫",
            savedPrimary,
            prefs.getString(DatabasePassphraseManager.KEY_WRAPPED_PASSPHRASE, null)
        )

        // 模擬 Keystore 恢復正常：應能重新成功解包並找回原本帳本金鑰
        currentKey = primaryKey
        val recoveredHex = DatabasePassphraseManager.getOrCreatePassphraseHex(
            context = context,
            existingEncryptedDbPresent = true,
            backend = backend
        )
        assertEquals(createdHex, recoveredHex)
    }

    @Test
    fun s1_passphraseManager_refusesToGenerateNewKeyWhenEncryptedDbExistsWithoutPrefs() {
        val backend = object : DatabasePassphraseManager.KeyMaterialBackend {
            val key = generateAes256Key()
            override fun getExistingMasterKey(): SecretKey = key
            override fun getOrCreateMasterKey(): SecretKey = key
        }

        var thrown: Throwable? = null
        try {
            DatabasePassphraseManager.getOrCreatePassphraseHex(
                context = context,
                existingEncryptedDbPresent = true,
                backend = backend
            )
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue(thrown is DatabaseKeyUnwrapException)
        val prefs = context.getSharedPreferences(DatabasePassphraseManager.PREFS_NAME, Context.MODE_PRIVATE)
        assertNull(prefs.getString(DatabasePassphraseManager.KEY_WRAPPED_PASSPHRASE, null))
    }

    @Test
    fun p1_p2_preRestoreSnapshotStore_purgesLegacyPlaintextAndClearsAllSnapshots() {
        val legacyDir = File(context.filesDir, PreRestoreSnapshotStore.SNAPSHOT_DIR_NAME).apply { mkdirs() }
        val legacyPlain = File(legacyDir, "pre_restore_12345.json").apply { writeText("""{"accounts":[]}""") }
        val secureDir = File(context.noBackupFilesDir, PreRestoreSnapshotStore.SNAPSHOT_DIR_NAME).apply { mkdirs() }
        val secureSnap = File(secureDir, "pre_restore_67890.enc").apply { writeBytes(ByteArray(32) { 5 }) }

        assertTrue(legacyPlain.exists())
        assertTrue(secureSnap.exists())

        PreRestoreSnapshotStore.purgeLegacyPlaintextDir(context)
        assertFalse(legacyPlain.exists())
        assertTrue(secureSnap.exists())

        PreRestoreSnapshotStore.clearAllSnapshots(context)
        assertFalse(secureSnap.exists())
        assertFalse(secureDir.exists())
        assertNotEquals(legacyDir.absolutePath, secureDir.absolutePath)
    }

    @Test
    fun f06_passphraseManager_returnsZeroizableUtf8HexBytesAndValidatesFormat() {
        val sampleRaw = byteArrayOf(0x00, 0x0f, 0x10, 0xab.toByte(), 0xff.toByte())
        val encoded = DatabasePassphraseManager.encodeLowercaseHexUtf8(sampleRaw)
        assertEquals("000f10abff", String(encoded, Charsets.US_ASCII))

        val valid64 = ByteArray(64) { 'a'.code.toByte() }
        assertTrue(DatabasePassphraseManager.isValidHexPassphraseBytes(valid64))
        assertFalse(DatabasePassphraseManager.isValidHexPassphraseBytes(ByteArray(63) { 'a'.code.toByte() }))
        val uppercaseInvalid = valid64.copyOf().also { it[0] = 'A'.code.toByte() }
        assertFalse(DatabasePassphraseManager.isValidHexPassphraseBytes(uppercaseInvalid))

        val key = generateAes256Key()
        val backend = object : DatabasePassphraseManager.KeyMaterialBackend {
            override fun getExistingMasterKey(): SecretKey = key
            override fun getOrCreateMasterKey(): SecretKey = key
        }

        val firstBytes = DatabasePassphraseManager.getOrCreatePassphraseUtf8Bytes(
            context = context,
            existingEncryptedDbPresent = false,
            backend = backend
        )
        assertEquals(64, firstBytes.size)
        assertTrue(DatabasePassphraseManager.isValidHexPassphraseBytes(firstBytes))
        val snapshot = firstBytes.copyOf()
        // 呼叫端將回傳陣列歸零後，再次解包應可取得完全相同的新陣列
        firstBytes.fill(0)

        val secondBytes = DatabasePassphraseManager.getOrCreatePassphraseUtf8Bytes(
            context = context,
            existingEncryptedDbPresent = true,
            backend = backend
        )
        assertTrue(snapshot.contentEquals(secondBytes))
        secondBytes.fill(0)
        snapshot.fill(0)
    }

    private fun generateAes256Key(): SecretKey {
        val gen = KeyGenerator.getInstance("AES")
        gen.init(256)
        return gen.generateKey()
    }
}
