package com.example.accounting.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.entity.TransactionSplitEntity
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AccountingDatabaseMigrationTest {

    @get:Rule
    val migrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AccountingDatabase::class.java
    )

    private val createdDbNames = mutableListOf<String>()

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        createdDbNames.forEach { dbName ->
            context.deleteDatabase(dbName)
        }
        createdDbNames.clear()
    }

    @Test
    fun migrate1To17_preservesLegacyDataAndPassesRoomSchemaValidation() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v1_to_v17_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        // 1. 建立與 v1 完全一致的 SQLite 資料庫並塞入舊版資料
        createSqliteDbAtVersion(context, dbName, version = 1) { db ->
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `accounts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `initialBalance` INTEGER NOT NULL,
                    `iconKey` TEXT NOT NULL,
                    `colorHex` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `categories` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `iconKey` TEXT NOT NULL,
                    `colorHex` INTEGER NOT NULL,
                    `isDefault` INTEGER NOT NULL,
                    `isLivingAllowance` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_type_name` ON `categories` (`type`, `name`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_type_sortOrder` ON `categories` (`type`, `sortOrder`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `transactions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `type` TEXT NOT NULL,
                    `amount` INTEGER NOT NULL,
                    `accountId` INTEGER NOT NULL,
                    `toAccountId` INTEGER,
                    `categoryId` INTEGER,
                    `timestamp` INTEGER NOT NULL,
                    `yearMonth` INTEGER NOT NULL,
                    `note` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`toAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_yearMonth` ON `transactions` (`yearMonth`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type_yearMonth` ON `transactions` (`type`, `yearMonth`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_toAccountId` ON `transactions` (`toAccountId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")

            db.execSQL(
                """
                INSERT INTO `accounts` (`id`, `name`, `type`, `initialBalance`, `iconKey`, `colorHex`, `sortOrder`, `createdAt`)
                VALUES (1, '現金錢包', 'CASH', 5000, 'cash', 4287273606, 0, 1700000000000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `categories` (`id`, `name`, `type`, `iconKey`, `colorHex`, `isDefault`, `isLivingAllowance`, `sortOrder`)
                VALUES (1, '餐飲', 'EXPENSE', 'restaurant', 4287273606, 1, 0, 0)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `transactions` (`id`, `type`, `amount`, `accountId`, `toAccountId`, `categoryId`, `timestamp`, `yearMonth`, `note`, `createdAt`, `updatedAt`)
                VALUES (10, 'EXPENSE', 250, 1, NULL, 1, 1700000100000, 202311, 'v1 午餐', 1700000100000, 1700000100000)
                """.trimIndent()
            )
        }

        // 2. 以 Room v15 開啟，完整執行 MIGRATION_1_2 .. MIGRATION_14_15 並通過 Room 嚴格 schema 驗證
        val migratedDb = Room.databaseBuilder(context, AccountingDatabase::class.java, dbName)
            .addMigrations(*AccountingDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val accounts = migratedDb.accountDao().getAllOnce()
            assertEquals(1, accounts.size)
            assertEquals("現金錢包", accounts.first().name)
            assertEquals(5000L, accounts.first().initialBalance)
            assertNull(accounts.first().bankCode)
            assertFalse(accounts.first().isLocked)

            val transactions = migratedDb.transactionDao().getAllOnce()
            assertEquals(1, transactions.size)
            val tx = transactions.first()
            assertEquals(10L, tx.id)
            assertEquals(250L, tx.amount)
            assertEquals("v1 午餐", tx.note)
            assertTrue(tx.isRewardEligible)
            assertEquals(0L, tx.discountAmount)
            assertEquals("", tx.discountLabel)
            assertNull(tx.cardId)
            assertNull(tx.subcategoryId)
            assertFalse(tx.isReimbursementSettlement)

            // 確認 v17 新增的 transaction_splits 資料表可正常讀寫
            migratedDb.transactionDao().insertSplits(
                listOf(
                    TransactionSplitEntity(
                        parentTransactionId = tx.id,
                        categoryId = 1L,
                        amount = 150L,
                        note = "自己吃",
                        isReimbursable = false,
                        sortOrder = 0
                    ),
                    TransactionSplitEntity(
                        parentTransactionId = tx.id,
                        categoryId = 1L,
                        amount = 100L,
                        note = "幫朋友代墊",
                        isReimbursable = true,
                        counterpartyName = "室友",
                        sortOrder = 1
                    )
                )
            )
            assertEquals(2, migratedDb.transactionDao().getSplitsByParentIdOnce(tx.id).size)

            // 確認後續版本新增的資料表皆可正常讀寫（含 v18 stock_dividends 與新持股欄位）
            val stockId = migratedDb.stockHoldingDao().insert(
                StockHoldingEntity(
                    symbol = "0050",
                    resolvedSymbol = "0050.TW",
                    name = "元大台灣50",
                    shares = 51.0,
                    averageCost = 91.98,
                    lastPrice = 91.3,
                    lotSharesSpec = "10, 20, 21",
                    custodianBank = "中國信託",
                    dividendFrequency = "SEMIANNUAL",
                    assetClassOverride = "ETF"
                )
            )
            assertTrue(stockId > 0L)
            val savedStock = migratedDb.stockHoldingDao().getById(stockId)
            assertEquals("10, 20, 21", savedStock?.lotSharesSpec)
            assertEquals("中國信託", savedStock?.custodianBank)

            val divId = migratedDb.stockDividendDao().insert(
                StockDividendEntity(
                    holdingId = stockId,
                    symbol = "0050",
                    exDividendDate = 1700000500000L,
                    sharesHeldAtExDate = 51L,
                    dividendPerShare = 2.0,
                    grossAmount = 102L,
                    remittanceFee = 10L,
                    healthInsuranceFee = 0L,
                    netAmount = 92L
                )
            )
            assertTrue(divId > 0L)
            assertEquals(1, migratedDb.stockDividendDao().getAllOnce().size)

            val rewardId = migratedDb.manualRewardDao().insert(
                ManualRewardEntity(
                    rewardType = CardRewardType.POINTS,
                    rewardName = "LINE POINTS",
                    amount = 88L,
                    timestamp = 1700000200000L,
                    yearMonth = 202311,
                    note = "測試手動回饋"
                )
            )
            assertTrue(rewardId > 0L)
            assertEquals(1, migratedDb.manualRewardDao().getAllOnce().size)
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun migrate14To16_fromExportedSchema14_addsLotSharesSpecAndConvertsToBigDecimalText() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v14_to_v16_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        // 從實際匯出的 Room 14.json 重建 v14 資料庫結構
        val schema14Json = loadExportedSchemaJson(14)
        createSqliteDbAtVersion(context, dbName, version = 14) { db ->
            val databaseObj = JSONObject(schema14Json).getJSONObject("database")
            val entities = databaseObj.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val tableName = entity.getString("tableName")
                val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
                db.execSQL(createSql)
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (j in 0 until indices.length()) {
                        val idxSql = indices.getJSONObject(j)
                            .getString("createSql")
                            .replace("\${TABLE_NAME}", tableName)
                        db.execSQL(idxSql)
                    }
                }
            }
            // 插入一筆 v14 持股（尚未有 lotSharesSpec 欄位，且 shares/averageCost 為 REAL）
            db.execSQL(
                """
                INSERT INTO `stock_holdings` (
                    `id`, `symbol`, `resolvedSymbol`, `name`, `shares`, `averageCost`,
                    `lastPrice`, `previousClose`, `currency`, `exchangeRateToTwd`,
                    `marketValueAdjustmentTwd`, `pnlAdjustmentTwd`, `lastUpdatedAt`, `createdAt`
                ) VALUES (
                    7, '0056', '0056.TW', '元大高股息', 26.0, 55.04,
                    46.5, 46.57, 'TWD', 1.0,
                    0, 0, 1700000000000, 1700000000000
                )
                """.trimIndent()
            )
        }

        val migratedDb = Room.databaseBuilder(context, AccountingDatabase::class.java, dbName)
            .addMigrations(*AccountingDatabase.ALL_MIGRATIONS)
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()

        try {
            val holding = migratedDb.stockHoldingDao().getById(7L)
            assertEquals("0056", holding?.symbol)
            assertEquals(26.0, holding?.sharesDouble ?: 0.0, 0.0001)
            assertEquals(0, holding?.averageCost?.compareTo(BigDecimal("55.04")))
            assertEquals("", holding?.lotSharesSpec)
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun b1_migrationTestHelper_validates14To15To16WithExportedSchemas() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_helper_14_to_16.db"
        createdDbNames.add(dbName)
        // 傳入絕對路徑避免 Room SupportSQLiteDriver 在 Windows 路徑分隔符 '\' 下誤判檔名不符
        val dbPath = context.getDatabasePath(dbName).apply { parentFile?.mkdirs() }.absolutePath

        migrationTestHelper.createDatabase(dbPath, 14).apply {
            execSQL(
                """
                INSERT INTO `stock_holdings` (
                    `id`, `symbol`, `resolvedSymbol`, `name`, `shares`, `averageCost`,
                    `lastPrice`, `previousClose`, `currency`, `exchangeRateToTwd`,
                    `marketValueAdjustmentTwd`, `pnlAdjustmentTwd`, `lastUpdatedAt`, `createdAt`
                ) VALUES (
                    9, '2330', '2330.TW', '台積電', 150.5, 920.25,
                    1050.0, 1040.0, 'TWD', 1.0,
                    0, 0, 1700000000000, 1700000000000
                )
                """.trimIndent()
            )
            close()
        }

        val db16 = migrationTestHelper.runMigrationsAndValidate(
            dbPath,
            16,
            true,
            *AccountingDatabase.ALL_MIGRATIONS
        )
        db16.query("SELECT symbol, shares, averageCost, lotSharesSpec FROM stock_holdings WHERE id = 9").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("2330", cursor.getString(0))
            assertEquals(0, BigDecimal(cursor.getString(1)).compareTo(BigDecimal("150.5")))
            assertEquals(0, BigDecimal(cursor.getString(2)).compareTo(BigDecimal("920.25")))
            assertEquals("", cursor.getString(3))
        }
        db16.close()
    }

    @Test
    fun migrate16To17_preservesTransactionsAndEnforcesSplitCascade() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_helper_16_to_17.db"
        createdDbNames.add(dbName)
        val dbPath = context.getDatabasePath(dbName).apply { parentFile?.mkdirs() }.absolutePath

        migrationTestHelper.createDatabase(dbPath, 16).apply {
            execSQL(
                """
                INSERT INTO `accounts` (`id`, `name`, `type`, `bankCode`, `initialBalance`, `iconKey`, `colorHex`, `sortOrder`, `isLocked`, `createdAt`)
                VALUES (1, '現金錢包', 'CASH', NULL, 5000, 'cash', 4287273606, 0, 0, 1700000000000)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO `categories` (`id`, `name`, `type`, `iconKey`, `colorHex`, `isDefault`, `isLivingAllowance`, `sortOrder`)
                VALUES (1, '餐飲', 'EXPENSE', 'restaurant', 4287273606, 1, 0, 0)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO `transactions` (
                    `id`, `type`, `amount`, `accountId`, `toAccountId`, `cardId`, `categoryId`, `subcategoryId`,
                    `timestamp`, `yearMonth`, `note`, `isRewardEligible`, `discountAmount`, `discountLabel`,
                    `createdAt`, `updatedAt`
                ) VALUES (
                    42, 'EXPENSE', 600, 1, NULL, NULL, 1, NULL,
                    1700000100000, 202311, 'v16 舊消費', 1, 0, '',
                    1700000100000, 1700000100000
                )
                """.trimIndent()
            )
            close()
        }

        val db17 = migrationTestHelper.runMigrationsAndValidate(
            dbPath,
            17,
            true,
            *AccountingDatabase.ALL_MIGRATIONS
        )
        db17.execSQL("PRAGMA foreign_keys=ON")

        // 既有的 v16 交易應完整保留且 isReimbursementSettlement 預設為 0
        db17.query("SELECT amount, note, isReimbursementSettlement FROM transactions WHERE id = 42").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(600L, cursor.getLong(0))
            assertEquals("v16 舊消費", cursor.getString(1))
            assertEquals(0, cursor.getInt(2))
        }

        // 新增拆分明細並驗證 ON DELETE CASCADE
        db17.execSQL(
            """
            INSERT INTO `transaction_splits` (
                `parentTransactionId`, `categoryId`, `subcategoryId`, `amount`, `note`,
                `isReimbursable`, `counterpartyName`, `isSettled`, `settledAt`, `settlementTransactionId`, `sortOrder`
            ) VALUES (42, 1, NULL, 400, '自己吃', 0, NULL, 0, NULL, NULL, 0)
            """.trimIndent()
        )
        db17.query("SELECT COUNT(*) FROM transaction_splits WHERE parentTransactionId = 42").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        db17.execSQL("DELETE FROM transactions WHERE id = 42")
        db17.query("SELECT COUNT(*) FROM transaction_splits WHERE parentTransactionId = 42").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
        db17.close()
    }

    @Test
    fun migrate17To18_preservesHoldingsAndEnforcesDividendCascade() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_helper_17_to_18.db"
        createdDbNames.add(dbName)
        val dbPath = context.getDatabasePath(dbName).apply { parentFile?.mkdirs() }.absolutePath

        migrationTestHelper.createDatabase(dbPath, 17).apply {
            execSQL(
                """
                INSERT INTO `stock_holdings` (
                    `id`, `symbol`, `resolvedSymbol`, `name`, `shares`, `averageCost`,
                    `lastPrice`, `previousClose`, `currency`, `exchangeRateToTwd`,
                    `marketValueAdjustmentTwd`, `pnlAdjustmentTwd`, `lotSharesSpec`, `lastUpdatedAt`, `createdAt`
                ) VALUES (
                    88, '0056', '0056.TW', '元大高股息', '1000', '35.5',
                    36.2, 36.0, 'TWD', 1.0,
                    0, 0, '', 1700000000000, 1700000000000
                )
                """.trimIndent()
            )
            close()
        }

        val db18 = migrationTestHelper.runMigrationsAndValidate(
            dbPath,
            18,
            true,
            *AccountingDatabase.ALL_MIGRATIONS
        )
        db18.execSQL("PRAGMA foreign_keys=ON")

        // 既有持股資料完整保留且 3 個新可選欄位預設為 NULL
        db18.query("SELECT symbol, custodianBank, dividendFrequency, assetClassOverride FROM stock_holdings WHERE id = 88").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("0056", c.getString(0))
            assertTrue(c.isNull(1))
            assertTrue(c.isNull(2))
            assertTrue(c.isNull(3))
        }

        // 新增配息紀錄並驗證刪除持股時 ON DELETE CASCADE 自動清理
        db18.execSQL(
            """
            INSERT INTO `stock_dividends` (
                `holdingId`, `symbol`, `exDividendDate`, `paymentDate`, `sharesHeldAtExDate`,
                `dividendPerShare`, `grossAmount`, `remittanceFee`, `healthInsuranceFee`,
                `netAmount`, `status`, `isReinvested`, `reinvestedShares`,
                `depositAccountId`, `recoveryTransactionId`, `note`
            ) VALUES (
                88, '0056', 1750000000000, NULL, 1000,
                1.07, 1070, 10, 0,
                1060, 'ESTIMATED', 0, NULL,
                NULL, NULL, 'v18 配息測試'
            )
            """.trimIndent()
        )
        db18.query("SELECT COUNT(*) FROM stock_dividends WHERE holdingId = 88").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        db18.execSQL("DELETE FROM stock_holdings WHERE id = 88")
        db18.query("SELECT COUNT(*) FROM stock_dividends WHERE holdingId = 88").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
        db18.close()
    }

    private fun createSqliteDbAtVersion(
        context: Context,
        dbName: String,
        version: Int,
        onCreateBlock: (SupportSQLiteDatabase) -> Unit
    ) {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        onCreateBlock(db)
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()
    }

    private fun loadExportedSchemaJson(version: Int): String {
        val relativePath = "com.example.accounting.data.local.AccountingDatabase/$version.json"
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fromAssets = runCatching {
            context.assets.open(relativePath).bufferedReader().use { it.readText() }
        }.getOrNull()
        if (fromAssets != null) return fromAssets

        val candidates = listOf(
            File("schemas/$relativePath"),
            File("app/schemas/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("找不到 Room schema 檔案：$relativePath")
    }
}
