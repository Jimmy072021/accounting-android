package com.example.accounting.data.local

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.security.DatabaseKeyUnwrapException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * T1：真機／模擬器 SQLCipher 實測：
 * 驗證 WAL 模式明文 SQLite 透過 `sqlcipher_export` 轉換為加密資料庫後資料完整、無殘留明文備份檔、
 * 重複開啟具冪等性，且金鑰解包異常時不刪除既有資料庫（Fail-Closed）。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseEncryptionMigrationTest {

    private val dbName = "t1_sqlcipher_migration_test.db"

    @Before
    fun setUp() {
        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = null
        DatabaseEncryptionHelper.passphraseProviderOverride = null
        DatabaseEncryptionHelper.allowPlaintextFallbackForTesting = false
        cleanupDatabaseFiles()
    }

    @After
    fun tearDown() {
        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = null
        DatabaseEncryptionHelper.passphraseProviderOverride = null
        DatabaseEncryptionHelper.allowPlaintextFallbackForTesting = false
        cleanupDatabaseFiles()
    }

    @Test
    fun t1_plaintextWalDatabase_migratesToSqlCipherWithZeroDataLossAndFailClosedProtection() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = context.getDatabasePath(dbName)

        // 1. 先建立明文 WAL 模式 Room 資料庫並寫入帳戶、分類與交易
        val plainRoom = Room.databaseBuilder(context, AccountingDatabase::class.java, dbName)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()
        try {
            val accId = plainRoom.accountDao().insert(
                AccountEntity(
                    name = "玉山薪轉",
                    type = AccountType.BANK,
                    initialBalance = 50_000L,
                    iconKey = "bank",
                    colorHex = 0xFF67896B
                )
            )
            val catId = plainRoom.categoryDao().insert(
                CategoryEntity(
                    name = "餐飲",
                    type = CategoryType.EXPENSE,
                    iconKey = "restaurant",
                    colorHex = 0xFFC59B8F
                )
            )
            plainRoom.transactionDao().insert(
                TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = 350L,
                    accountId = accId,
                    categoryId = catId,
                    timestamp = 1_764_950_000_000L,
                    yearMonth = 202612,
                    note = "明文轉加密實測午餐"
                )
            )
        } finally {
            plainRoom.close()
        }

        assertTrue("遷移前應為明文 SQLite 檔頭", DatabaseEncryptionHelper.isPlaintextSqliteFile(dbFile))

        // 2. 透過 DatabaseEncryptionHelper 執行真實 SQLCipher 遷移並以加密 Factory 開啟
        val testHexPassphrase = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        DatabaseEncryptionHelper.passphraseProviderOverride = { _, _ ->
            testHexPassphrase.toByteArray(Charsets.US_ASCII)
        }

        val factory = DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, dbName)
        assertNotNull("真機環境應回傳 SQLCipher Factory", factory)
        assertFalse("遷移後不可再為明文 SQLite 檔頭", DatabaseEncryptionHelper.isPlaintextSqliteFile(dbFile))
        assertFalse(File(dbFile.parentFile, "$dbName.plain_bak").exists())
        assertFalse(File(dbFile.parentFile, "$dbName.sqlcipher_tmp").exists())

        val encryptedRoom = Room.databaseBuilder(context, AccountingDatabase::class.java, dbName)
            .openHelperFactory(factory!!)
            .build()
        try {
            assertEquals(16, encryptedRoom.openHelper.readableDatabase.version)
            val accounts = encryptedRoom.accountDao().getAllOnce()
            val txs = encryptedRoom.transactionDao().getAllOnce()
            assertEquals(1, accounts.size)
            assertEquals("玉山薪轉", accounts.single().name)
            assertEquals(50_000L, accounts.single().initialBalance)
            assertEquals(1, txs.size)
            assertEquals(350L, txs.single().amount)
            assertEquals("明文轉加密實測午餐", txs.single().note)
        } finally {
            encryptedRoom.close()
        }

        // 3. 第二次開啟（已加密狀態）必須具冪等性且資料完整
        val secondFactory = DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, dbName)!!
        val reopenedRoom = Room.databaseBuilder(context, AccountingDatabase::class.java, dbName)
            .openHelperFactory(secondFactory)
            .build()
        try {
            assertEquals(1, reopenedRoom.transactionDao().getAllOnce().size)
        } finally {
            reopenedRoom.close()
        }

        // 4. 模擬金鑰解包異常：必須拋出 DatabaseKeyUnwrapException 且磁碟加密檔保持完好未被刪除
        val sizeBeforeError = dbFile.length()
        DatabaseEncryptionHelper.passphraseProviderOverride = { _, existingEncrypted ->
            assertTrue("應偵測到磁碟已存在加密資料庫", existingEncrypted)
            throw DatabaseKeyUnwrapException("模擬 Keystore 異常")
        }
        var thrown: Throwable? = null
        try {
            DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, dbName)
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue(thrown is DatabaseKeyUnwrapException)
        assertTrue("加密資料庫絕不可在金鑰異常時被刪除", dbFile.exists())
        assertEquals(sizeBeforeError, dbFile.length())
    }

    @Test
    fun t1_f5_interruptedMigrationPlainBakRecoversAndMigratesCleanlyOnDevice() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = context.getDatabasePath(dbName)
        val plainBak = File(dbFile.parentFile, "$dbName.plain_bak")
        val staleTmp = File(dbFile.parentFile, "$dbName.sqlcipher_tmp")

        val plainRoom = Room.databaseBuilder(context, AccountingDatabase::class.java, dbName)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
        try {
            plainRoom.accountDao().insert(
                AccountEntity(
                    name = "中斷復原帳戶",
                    type = AccountType.CASH,
                    initialBalance = 8_888L,
                    iconKey = "cash",
                    colorHex = 0xFF8A9A86
                )
            )
        } finally {
            plainRoom.close()
        }

        // 模擬 renameTo 階段中斷：主檔消失，只剩 .plain_bak 與半成品 .sqlcipher_tmp
        assertTrue(dbFile.renameTo(plainBak))
        staleTmp.writeBytes(ByteArray(64) { 7 })
        assertFalse(dbFile.exists())

        val testHexPassphrase = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"
        DatabaseEncryptionHelper.passphraseProviderOverride = { _, _ ->
            testHexPassphrase.toByteArray(Charsets.US_ASCII)
        }

        val factory = DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, dbName)
        assertNotNull(factory)
        assertTrue(dbFile.exists())
        assertFalse(DatabaseEncryptionHelper.isPlaintextSqliteFile(dbFile))
        assertFalse(plainBak.exists())
        assertFalse(staleTmp.exists())

        val recoveredRoom = Room.databaseBuilder(context, AccountingDatabase::class.java, dbName)
            .openHelperFactory(factory!!)
            .build()
        try {
            val accounts = recoveredRoom.accountDao().getAllOnce()
            assertEquals(1, accounts.size)
            assertEquals("中斷復原帳戶", accounts.single().name)
            assertEquals(8_888L, accounts.single().initialBalance)
        } finally {
            recoveredRoom.close()
        }
    }

    @Test
    fun t1_freshEncryptedDatabaseCreation_writesCiphertextAndVerifiesOnOpen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = context.getDatabasePath(dbName)
        assertFalse(dbFile.exists())

        val testHexPassphrase = "11223344556677889900aabbccddeeff11223344556677889900aabbccddeeff"
        DatabaseEncryptionHelper.passphraseProviderOverride = { _, existingEncrypted ->
            assertFalse("首次建庫不應視為既有加密資料庫", existingEncrypted)
            testHexPassphrase.toByteArray(Charsets.US_ASCII)
        }

        val factory = DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, dbName)
        assertNotNull(factory)

        val freshRoom = Room.databaseBuilder(context, AccountingDatabase::class.java, dbName)
            .openHelperFactory(factory!!)
            .build()
        try {
            freshRoom.accountDao().insert(
                AccountEntity(
                    name = "合成首次建庫帳戶",
                    type = AccountType.CASH,
                    initialBalance = 12_345L,
                    iconKey = "cash",
                    colorHex = 0xFF8A9A86
                )
            )
            assertEquals(1, freshRoom.accountDao().getAllOnce().size)
        } finally {
            freshRoom.close()
        }

        assertTrue("首次建庫後檔案應已寫入磁碟", dbFile.exists() && dbFile.length() > 0L)
        assertFalse("首次建庫磁碟檔案絕不可為明文 SQLite 檔頭", DatabaseEncryptionHelper.isPlaintextSqliteFile(dbFile))
        assertTrue("應被辨識為加密資料庫檔", DatabaseEncryptionHelper.isExistingEncryptedDatabaseFile(dbFile))
    }

    @Test
    fun f2_nativeLibraryUnavailable_failsClosedEvenOnFreshDeviceDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        DatabaseEncryptionHelper.allowPlaintextFallbackForTesting = false
        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = { false }

        var thrown: Throwable? = null
        try {
            DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(context, dbName)
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue("真機載入 SQLCipher 失敗時必須 Fail-Closed", thrown is DatabaseKeyUnwrapException)
    }

    private fun cleanupDatabaseFiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = context.getDatabasePath(dbName)
        val parent = dbFile.parentFile ?: return
        listOf(
            dbName,
            "$dbName-wal",
            "$dbName-shm",
            "$dbName-journal",
            "$dbName.plain_bak",
            "$dbName.sqlcipher_tmp"
        ).forEach { name ->
            File(parent, name).delete()
        }
    }
}
