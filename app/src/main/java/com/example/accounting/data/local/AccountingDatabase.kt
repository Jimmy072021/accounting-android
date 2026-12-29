package com.example.accounting.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.accounting.data.local.dao.AccountDao
import com.example.accounting.data.local.dao.CategoryDao
import com.example.accounting.data.local.dao.ManualRewardDao
import com.example.accounting.data.local.dao.PaymentCardDao
import com.example.accounting.data.local.dao.RecurringExpenseDao
import com.example.accounting.data.local.dao.StockDividendDao
import com.example.accounting.data.local.dao.StockHoldingDao
import com.example.accounting.data.local.dao.SubcategoryDao
import com.example.accounting.data.local.dao.TransactionDao
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.data.local.entity.TransactionSplitEntity

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        SubcategoryEntity::class,
        TransactionEntity::class,
        TransactionSplitEntity::class,
        StockHoldingEntity::class,
        StockDividendEntity::class,
        PaymentCardEntity::class,
        RecurringExpenseEntity::class,
        ManualRewardEntity::class
    ],
    version = 18,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AccountingDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun subcategoryDao(): SubcategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun stockHoldingDao(): StockHoldingDao
    abstract fun stockDividendDao(): StockDividendDao
    abstract fun paymentCardDao(): PaymentCardDao
    abstract fun recurringExpenseDao(): RecurringExpenseDao
    abstract fun manualRewardDao(): ManualRewardDao

    companion object {
        @Volatile
        private var INSTANCE: AccountingDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN bankCode TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `stock_holdings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `resolvedSymbol` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `shares` REAL NOT NULL,
                        `averageCost` REAL NOT NULL,
                        `lastPrice` REAL NOT NULL,
                        `previousClose` REAL NOT NULL,
                        `currency` TEXT NOT NULL,
                        `exchangeRateToTwd` REAL NOT NULL,
                        `lastUpdatedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_holdings_symbol` ON `stock_holdings` (`symbol`)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `payment_cards` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `cardType` TEXT NOT NULL,
                        `bankCode` TEXT,
                        `lastFourDigits` TEXT NOT NULL,
                        `linkedAccountId` INTEGER NOT NULL,
                        `creditLimit` INTEGER NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`linkedAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_cards_linkedAccountId` ON `payment_cards` (`linkedAccountId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `accountId` INTEGER NOT NULL,
                        `toAccountId` INTEGER,
                        `categoryId` INTEGER,
                        `cardId` INTEGER,
                        `timestamp` INTEGER NOT NULL,
                        `yearMonth` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`toAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`cardId`) REFERENCES `payment_cards`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `transactions_new` (
                        `id`, `type`, `amount`, `accountId`, `toAccountId`, `categoryId`, `cardId`,
                        `timestamp`, `yearMonth`, `note`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        `id`, `type`, `amount`, `accountId`, `toAccountId`, `categoryId`, NULL,
                        `timestamp`, `yearMonth`, `note`, `createdAt`, `updatedAt`
                    FROM `transactions`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `transactions`")
                db.execSQL("ALTER TABLE `transactions_new` RENAME TO `transactions`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_yearMonth` ON `transactions` (`yearMonth`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type_yearMonth` ON `transactions` (`type`, `yearMonth`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_toAccountId` ON `transactions` (`toAccountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_cardId` ON `transactions` (`cardId`)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recurring_expenses` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `billingDay` INTEGER NOT NULL,
                        `accountId` INTEGER NOT NULL,
                        `cardId` INTEGER,
                        `categoryId` INTEGER,
                        `note` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `autoRecord` INTEGER NOT NULL,
                        `lastPostedYearMonth` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`cardId`) REFERENCES `payment_cards`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_expenses_accountId` ON `recurring_expenses` (`accountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_expenses_categoryId` ON `recurring_expenses` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_expenses_cardId` ON `recurring_expenses` (`cardId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_expenses_isActive_billingDay` ON `recurring_expenses` (`isActive`, `billingDay`)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subcategories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `categoryId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_subcategories_categoryId_name` ON `subcategories` (`categoryId`, `name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_subcategories_categoryId_sortOrder` ON `subcategories` (`categoryId`, `sortOrder`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions_v5` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `accountId` INTEGER NOT NULL,
                        `toAccountId` INTEGER,
                        `categoryId` INTEGER,
                        `subcategoryId` INTEGER,
                        `cardId` INTEGER,
                        `timestamp` INTEGER NOT NULL,
                        `yearMonth` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`toAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`subcategoryId`) REFERENCES `subcategories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`cardId`) REFERENCES `payment_cards`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `transactions_v5` (
                        `id`, `type`, `amount`, `accountId`, `toAccountId`, `categoryId`, `subcategoryId`,
                        `cardId`, `timestamp`, `yearMonth`, `note`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        `id`, `type`, `amount`, `accountId`, `toAccountId`, `categoryId`, NULL,
                        `cardId`, `timestamp`, `yearMonth`, `note`, `createdAt`, `updatedAt`
                    FROM `transactions`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `transactions`")
                db.execSQL("ALTER TABLE `transactions_v5` RENAME TO `transactions`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_yearMonth` ON `transactions` (`yearMonth`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type_yearMonth` ON `transactions` (`type`, `yearMonth`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_toAccountId` ON `transactions` (`toAccountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_subcategoryId` ON `transactions` (`subcategoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_cardId` ON `transactions` (`cardId`)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `isLocked` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `stock_holdings` ADD COLUMN `pnlAdjustmentTwd` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `stock_holdings` ADD COLUMN `marketValueAdjustmentTwd` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardType` TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardRatePercent` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardName` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `isRewardEligible` INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `discountAmount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `discountLabel` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardCalcMode` TEXT NOT NULL DEFAULT 'PERCENTAGE'")
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardSpendUnit` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardUnitsPerSpend` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardMinTxAmount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardMinMonthlySpend` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardThresholdMode` TEXT NOT NULL DEFAULT 'FULL_WHEN_MET'")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardBasis` TEXT NOT NULL DEFAULT 'MONTHLY_TOTAL'")
                db.execSQL(
                    "UPDATE `payment_cards` SET `rewardBasis` = 'PER_TRANSACTION' WHERE `rewardCalcMode` = 'SPEND_PER_UNIT'"
                )
                db.execSQL("ALTER TABLE `payment_cards` ADD COLUMN `rewardRounding` TEXT NOT NULL DEFAULT 'ROUND'")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `manual_rewards` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `rewardType` TEXT NOT NULL,
                        `rewardName` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `yearMonth` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_manual_rewards_yearMonth` ON `manual_rewards` (`yearMonth`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_manual_rewards_timestamp` ON `manual_rewards` (`timestamp`)")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `stock_holdings` ADD COLUMN `lotSharesSpec` TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * D16：將 `stock_holdings.shares` 與 `averageCost` 由二進位浮點數 `REAL` 轉為十進位精確字串 `TEXT`。
         */
        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `stock_holdings_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `resolvedSymbol` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `shares` TEXT NOT NULL,
                        `averageCost` TEXT NOT NULL,
                        `lastPrice` REAL NOT NULL,
                        `previousClose` REAL NOT NULL,
                        `currency` TEXT NOT NULL,
                        `exchangeRateToTwd` REAL NOT NULL,
                        `marketValueAdjustmentTwd` INTEGER NOT NULL,
                        `pnlAdjustmentTwd` INTEGER NOT NULL,
                        `lotSharesSpec` TEXT NOT NULL,
                        `lastUpdatedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `stock_holdings_new` (
                        `id`, `symbol`, `resolvedSymbol`, `name`, `shares`, `averageCost`,
                        `lastPrice`, `previousClose`, `currency`, `exchangeRateToTwd`,
                        `marketValueAdjustmentTwd`, `pnlAdjustmentTwd`, `lotSharesSpec`,
                        `lastUpdatedAt`, `createdAt`
                    )
                    SELECT
                        `id`, `symbol`, `resolvedSymbol`, `name`,
                        CAST(`shares` AS TEXT), CAST(`averageCost` AS TEXT),
                        `lastPrice`, `previousClose`, `currency`, `exchangeRateToTwd`,
                        `marketValueAdjustmentTwd`, `pnlAdjustmentTwd`, `lotSharesSpec`,
                        `lastUpdatedAt`, `createdAt`
                    FROM `stock_holdings`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `stock_holdings`")
                db.execSQL("ALTER TABLE `stock_holdings_new` RENAME TO `stock_holdings`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_holdings_symbol` ON `stock_holdings` (`symbol`)")
            }
        }

        /**
         * 拆分記帳與代墊追蹤（v17）：
         * 1. 於 `transactions` 新增 `isReimbursementSettlement` 旗標（代墊收回沖銷交易，回補帳戶餘額但不計入個人收入）。
         * 2. 新增 `transaction_splits` 子表，外鍵綁定 `transactions(id)`（`ON DELETE CASCADE`）與分類／小分類／沖銷交易。
         */
        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `transactions` ADD COLUMN `isReimbursementSettlement` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transaction_splits` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `parentTransactionId` INTEGER NOT NULL,
                        `categoryId` INTEGER,
                        `subcategoryId` INTEGER,
                        `amount` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `isReimbursable` INTEGER NOT NULL,
                        `counterpartyName` TEXT,
                        `isSettled` INTEGER NOT NULL,
                        `settledAt` INTEGER,
                        `settlementTransactionId` INTEGER,
                        `sortOrder` INTEGER NOT NULL,
                        FOREIGN KEY(`parentTransactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`subcategoryId`) REFERENCES `subcategories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`settlementTransactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_splits_parentTransactionId` ON `transaction_splits` (`parentTransactionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_splits_categoryId` ON `transaction_splits` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_splits_subcategoryId` ON `transaction_splits` (`subcategoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_splits_settlementTransactionId` ON `transaction_splits` (`settlementTransactionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_splits_isReimbursable_isSettled` ON `transaction_splits` (`isReimbursable`, `isSettled`)")
            }
        }

        /**
         * 投資與資產負債進階模組（v18）：
         * 1. 於 `stock_holdings` 新增選配欄位：`custodianBank`、`dividendFrequency`、`assetClassOverride`。
         * 2. 新增 `stock_dividends` 子表，外鍵關聯 `stock_holdings(id)`（`ON DELETE CASCADE`）、
         *    `accounts(id)`（`ON DELETE SET NULL`）與 `transactions(id)`（`ON DELETE SET NULL`）。
         */
        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `stock_holdings` ADD COLUMN `custodianBank` TEXT")
                db.execSQL("ALTER TABLE `stock_holdings` ADD COLUMN `dividendFrequency` TEXT")
                db.execSQL("ALTER TABLE `stock_holdings` ADD COLUMN `assetClassOverride` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `stock_dividends` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `holdingId` INTEGER NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `exDividendDate` INTEGER NOT NULL,
                        `paymentDate` INTEGER,
                        `sharesHeldAtExDate` INTEGER NOT NULL,
                        `dividendPerShare` REAL NOT NULL,
                        `grossAmount` INTEGER NOT NULL,
                        `remittanceFee` INTEGER NOT NULL,
                        `healthInsuranceFee` INTEGER NOT NULL,
                        `netAmount` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `isReinvested` INTEGER NOT NULL,
                        `reinvestedShares` INTEGER,
                        `depositAccountId` INTEGER,
                        `recoveryTransactionId` INTEGER,
                        `note` TEXT NOT NULL,
                        FOREIGN KEY(`holdingId`) REFERENCES `stock_holdings`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`depositAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`recoveryTransactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_dividends_holdingId` ON `stock_dividends` (`holdingId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_dividends_exDividendDate` ON `stock_dividends` (`exDividendDate`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_dividends_status` ON `stock_dividends` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_dividends_depositAccountId` ON `stock_dividends` (`depositAccountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_dividends_recoveryTransactionId` ON `stock_dividends` (`recoveryTransactionId`)")
            }
        }

        internal val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16,
            MIGRATION_16_17,
            MIGRATION_17_18
        )

        internal const val DATABASE_NAME = "morandi_accounting.db"

        fun getInstance(context: Context): AccountingDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appContext = context.applicationContext
                    val builder = Room.databaseBuilder(
                        appContext,
                        AccountingDatabase::class.java,
                        DATABASE_NAME
                    ).addMigrations(*ALL_MIGRATIONS)

                    // S13 + MASVS-STORAGE：在 Android 裝置上使用 SQLCipher 靜態加密資料庫；Release 建置嚴格要求非空加密工廠
                    val encryptedFactory = DatabaseEncryptionHelper.createOpenHelperFactoryOrNull(
                        context = appContext,
                        dbName = DATABASE_NAME
                    )
                    if (encryptedFactory != null) {
                        builder.openHelperFactory(encryptedFactory)
                    } else if (!com.example.accounting.BuildConfig.DEBUG) {
                        throw com.example.accounting.security.DatabaseKeyUnwrapException(
                            "正式版本必須啟用 SQLCipher 資料庫加密，已中止開啟資料庫。"
                        )
                    }
                    builder.build()
                }.also { INSTANCE = it }
            }
        }

        /**
         * R-02：關閉並清除單例快取，僅於資料庫恢復畫面明確重建帳本時呼叫。
         */
        @Synchronized
        internal fun closeAndResetInstance() {
            try {
                INSTANCE?.close()
            } catch (_: Throwable) {
                // 關閉異常時仍須清除單例快取，避免殘留失效實例
            }
            INSTANCE = null
        }
    }
}

object DefaultSeedData {

    fun defaultAccounts(): List<AccountEntity> = listOf(
        AccountEntity(
            name = "現金",
            type = AccountType.CASH,
            initialBalance = 0L,
            iconKey = "cash",
            colorHex = 0xFF8A9A86,
            sortOrder = 0
        ),
        AccountEntity(
            name = "中華郵政",
            type = AccountType.POST_OFFICE,
            bankCode = "700",
            initialBalance = 0L,
            iconKey = "post_office",
            colorHex = 0xFF6E8B74,
            sortOrder = 1
        ),
        AccountEntity(
            name = "玉山銀行",
            type = AccountType.BANK,
            bankCode = "808",
            initialBalance = 0L,
            iconKey = "bank",
            colorHex = 0xFF67896B,
            sortOrder = 2
        ),
        AccountEntity(
            name = "電子支付",
            type = AccountType.E_WALLET,
            initialBalance = 0L,
            iconKey = "e_wallet",
            colorHex = 0xFFB59E7A,
            sortOrder = 3
        )
    )

    const val RECONCILE_CATEGORY_NAME = "餘額打平"

    fun reconcileExpenseCategory(): CategoryEntity = CategoryEntity(
        name = RECONCILE_CATEGORY_NAME,
        type = CategoryType.EXPENSE,
        iconKey = "balance",
        colorHex = 0xFF7A9E9F,
        isDefault = true,
        sortOrder = 98
    )

    fun reconcileIncomeCategory(): CategoryEntity = CategoryEntity(
        name = RECONCILE_CATEGORY_NAME,
        type = CategoryType.INCOME,
        iconKey = "balance",
        colorHex = 0xFF7A9E9F,
        isDefault = true,
        sortOrder = 98
    )

    fun defaultCategories(): List<CategoryEntity> = listOf(
        // 支出預設分類
        CategoryEntity(
            name = "餐飲",
            type = CategoryType.EXPENSE,
            iconKey = "restaurant",
            colorHex = 0xFF8A9A86,
            isDefault = true,
            sortOrder = 0
        ),
        CategoryEntity(
            name = "交通",
            type = CategoryType.EXPENSE,
            iconKey = "commute",
            colorHex = 0xFF7B92A4,
            isDefault = true,
            sortOrder = 1
        ),
        CategoryEntity(
            name = "日用品",
            type = CategoryType.EXPENSE,
            iconKey = "shopping_bag",
            colorHex = 0xFFC49A76,
            isDefault = true,
            sortOrder = 2
        ),
        CategoryEntity(
            name = "娛樂",
            type = CategoryType.EXPENSE,
            iconKey = "sports_esports",
            colorHex = 0xFFB88B94,
            isDefault = true,
            sortOrder = 3
        ),
        CategoryEntity(
            name = "學習",
            type = CategoryType.EXPENSE,
            iconKey = "menu_book",
            colorHex = 0xFF958FA8,
            isDefault = true,
            sortOrder = 4
        ),
        reconcileExpenseCategory(),
        CategoryEntity(
            name = "其他",
            type = CategoryType.EXPENSE,
            iconKey = "more_horiz",
            colorHex = 0xFFA6A9A4,
            isDefault = true,
            sortOrder = 99
        ),
        // 收入預設分類
        CategoryEntity(
            name = "生活費",
            type = CategoryType.INCOME,
            iconKey = "volunteer_activism",
            colorHex = 0xFF6E8B74,
            isDefault = true,
            isLivingAllowance = true,
            sortOrder = 0
        ),
        CategoryEntity(
            name = "打工",
            type = CategoryType.INCOME,
            iconKey = "work",
            colorHex = 0xFFB59E7A,
            isDefault = true,
            sortOrder = 1
        ),
        reconcileIncomeCategory(),
        CategoryEntity(
            name = "其他",
            type = CategoryType.INCOME,
            iconKey = "more_horiz",
            colorHex = 0xFF8CA6A3,
            isDefault = true,
            sortOrder = 99
        )
    )

    fun defaultSubcategoryNamesByExpenseCategory(): Map<String, List<String>> = mapOf(
        "餐飲" to listOf("早餐", "午餐", "晚餐", "飲料/點心", "宵夜", "聚餐"),
        "交通" to listOf("捷運/公車", "加油/停車", "計程車", "高鐵/台鐵"),
        "日用品" to listOf("生活雜貨", "服飾鞋包", "美妝保養", "水電網路"),
        "娛樂" to listOf("影音訂閱", "遊戲", "電影/展覽", "旅遊"),
        "學習" to listOf("書籍/課程", "文具工具", "考試證照"),
        "其他" to listOf("醫療保健", "禮物人情", "雜支")
    )
}
