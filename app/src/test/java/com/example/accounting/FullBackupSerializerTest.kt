package com.example.accounting

import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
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
import com.example.accounting.domain.calculator.AssetAllocationTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class FullBackupSerializerTest {

    @Test
    fun fullBackup_roundTripPreservesAllTablesAndSpecialCharacters() {
        val original = FullBackupSnapshot(
            backupVersion = 1,
            exportedAt = 1_765_000_000_000L,
            accounts = listOf(
                AccountEntity(
                    id = 1L,
                    name = "現金",
                    type = AccountType.CASH,
                    bankCode = null,
                    initialBalance = 3_500L,
                    iconKey = "cash",
                    colorHex = 0xFF8A9A86,
                    isLocked = false,
                    sortOrder = 0,
                    createdAt = 1_700_000_000_000L
                ),
                AccountEntity(
                    id = 2L,
                    name = "緊急預備金帳戶",
                    type = AccountType.BANK,
                    bankCode = "808",
                    initialBalance = 120_000L,
                    iconKey = "bank",
                    colorHex = 0xFF7B92A4,
                    isLocked = true,
                    sortOrder = 1,
                    createdAt = 1_700_000_001_000L
                ),
                AccountEntity(
                    id = 3L,
                    name = "國泰 CUBE 信用卡",
                    type = AccountType.CREDIT_CARD,
                    bankCode = "013",
                    initialBalance = 0L,
                    iconKey = "credit_card",
                    colorHex = 0xFF7D90A8,
                    isLocked = false,
                    sortOrder = 999,
                    createdAt = 1_700_000_002_000L
                )
            ),
            categories = listOf(
                CategoryEntity(
                    id = 10L,
                    name = "餐飲",
                    type = CategoryType.EXPENSE,
                    iconKey = "restaurant",
                    colorHex = 0xFFC7857E,
                    isDefault = true,
                    isLivingAllowance = false,
                    sortOrder = 0
                ),
                CategoryEntity(
                    id = 11L,
                    name = "生活費",
                    type = CategoryType.INCOME,
                    iconKey = "wallet",
                    colorHex = 0xFF7C9A82,
                    isDefault = true,
                    isLivingAllowance = true,
                    sortOrder = 0
                )
            ),
            subcategories = listOf(
                SubcategoryEntity(id = 20L, categoryId = 10L, name = "早餐", sortOrder = 0),
                SubcategoryEntity(id = 21L, categoryId = 10L, name = "飲料/點心", sortOrder = 1)
            ),
            paymentCards = listOf(
                PaymentCardEntity(
                    id = 30L,
                    name = "國泰 CUBE 信用卡",
                    cardType = CardType.CREDIT,
                    bankCode = "013",
                    lastFourDigits = "8899",
                    linkedAccountId = 3L,
                    creditLimit = 80_000L,
                    colorHex = 0xFF7D90A8,
                    rewardType = CardRewardType.POINTS,
                    rewardRatePercent = 3.0,
                    rewardName = "小樹點",
                    createdAt = 1_700_000_005_000L
                ),
                PaymentCardEntity(
                    id = 31L,
                    name = "玉山簽帳卡",
                    cardType = CardType.DEBIT,
                    bankCode = "808",
                    lastFourDigits = "1234",
                    linkedAccountId = 2L,
                    creditLimit = 0L,
                    colorHex = 0xFF8A9A86,
                    rewardType = CardRewardType.POINTS,
                    rewardRatePercent = 0.0,
                    rewardName = "紅利點數",
                    rewardCalcMode = CardRewardCalcMode.SPEND_PER_UNIT,
                    rewardSpendUnit = 25L,
                    rewardUnitsPerSpend = 1.0,
                    rewardMinTxAmount = 100L,
                    rewardMinMonthlySpend = 3_000L,
                    rewardThresholdMode = CardRewardThresholdMode.EXCESS_ONLY,
                    rewardBasis = CardRewardBasis.PER_TRANSACTION,
                    rewardRounding = CardRewardRounding.FLOOR,
                    createdAt = 1_700_000_006_000L
                )
            ),
            stockHoldings = listOf(
                StockHoldingEntity(
                    id = 40L,
                    symbol = "2330",
                    resolvedSymbol = "2330.TW",
                    name = "台積電",
                    shares = 150.5,
                    averageCost = 920.25,
                    lastPrice = 1050.0,
                    previousClose = 1040.0,
                    currency = "TWD",
                    exchangeRateToTwd = 1.0,
                    marketValueAdjustmentTwd = -4L,
                    pnlAdjustmentTwd = -2L,
                    lastUpdatedAt = 1_764_999_000_000L,
                    createdAt = 1_700_000_010_000L
                ),
                StockHoldingEntity(
                    id = 41L,
                    symbol = "AAPL",
                    resolvedSymbol = "AAPL",
                    name = "Apple Inc.",
                    shares = 3.25,
                    averageCost = 185.5,
                    lastPrice = 228.75,
                    previousClose = 226.0,
                    currency = "USD",
                    exchangeRateToTwd = 32.15,
                    lastUpdatedAt = 1_764_999_100_000L,
                    createdAt = 1_700_000_011_000L
                )
            ),
            recurringExpenses = listOf(
                RecurringExpenseEntity(
                    id = 50L,
                    name = "Spotify 家庭方案",
                    amount = 268L,
                    billingDay = 15,
                    accountId = 3L,
                    cardId = 30L,
                    categoryId = 10L,
                    note = "每月自動扣款",
                    isActive = true,
                    autoRecord = true,
                    lastPostedYearMonth = 202612,
                    createdAt = 1_700_000_020_000L
                )
            ),
            transactions = listOf(
                TransactionEntity(
                    id = 100L,
                    type = TransactionType.EXPENSE,
                    amount = 85L,
                    discountAmount = 15L,
                    discountLabel = "LINE POINTS",
                    accountId = 1L,
                    toAccountId = null,
                    categoryId = 10L,
                    subcategoryId = 20L,
                    cardId = 30L,
                    isRewardEligible = false,
                    timestamp = 1_764_950_000_000L,
                    yearMonth = 202612,
                    note = "蛋餅 + \"大冰奶\"\\備註\n換行測試",
                    createdAt = 1_764_950_000_000L,
                    updatedAt = 1_764_950_000_000L
                ),
                TransactionEntity(
                    id = 101L,
                    type = TransactionType.TRANSFER,
                    amount = 5_000L,
                    accountId = 2L,
                    toAccountId = 1L,
                    categoryId = null,
                    subcategoryId = null,
                    cardId = null,
                    timestamp = 1_764_960_000_000L,
                    yearMonth = 202612,
                    note = "提領現金",
                    createdAt = 1_764_960_000_000L,
                    updatedAt = 1_764_960_000_000L
                ),
                TransactionEntity(
                    id = 102L,
                    type = TransactionType.EXPENSE,
                    amount = 0L,
                    discountAmount = 80L,
                    discountLabel = "LINE POINTS",
                    accountId = 1L,
                    toAccountId = null,
                    categoryId = 10L,
                    subcategoryId = 21L,
                    cardId = null,
                    timestamp = 1_764_965_000_000L,
                    yearMonth = 202612,
                    note = "全額點數折抵飲料",
                    createdAt = 1_764_965_000_000L,
                    updatedAt = 1_764_965_000_000L
                )
            ),
            manualRewards = listOf(
                ManualRewardEntity(
                    id = 200L,
                    rewardType = CardRewardType.POINTS,
                    rewardName = "LINE POINTS",
                    amount = 200L,
                    timestamp = 1_764_970_000_000L,
                    yearMonth = 202612,
                    note = "原有餘額",
                    createdAt = 1_764_970_000_000L
                ),
                ManualRewardEntity(
                    id = 201L,
                    rewardType = CardRewardType.CASHBACK,
                    rewardName = "首刷禮",
                    amount = 150L,
                    timestamp = 1_764_971_000_000L,
                    yearMonth = 202612,
                    note = "活動加碼現金",
                    createdAt = 1_764_971_000_000L
                ),
                ManualRewardEntity(
                    id = 202L,
                    rewardType = CardRewardType.POINTS,
                    rewardName = "LINE POINTS",
                    amount = -50L,
                    timestamp = 1_764_972_000_000L,
                    yearMonth = 202612,
                    note = "點數兌換",
                    createdAt = 1_764_972_000_000L
                )
            )
        )

        val encoded = FullBackupSerializer.encode(original)
        val decoded = FullBackupSerializer.decode(encoded).getOrThrow()

        assertEquals(original, decoded)
        assertEquals(2, decoded.regularAccountCount)
        assertEquals(100L, decoded.transactions[0].originalAmount)
        assertEquals(80L, decoded.transactions[2].originalAmount)
        assertEquals(3, decoded.manualRewards.size)
        assertEquals(-50L, decoded.manualRewards[2].amount)
    }

    @Test
    fun fullBackup_rejectsInvalidOrUnrelatedJson() {
        assertTrue(FullBackupSerializer.decode("").isFailure)
        assertTrue(FullBackupSerializer.decode("{not valid json").isFailure)
        assertTrue(FullBackupSerializer.decode("""{"hello": "world"}""").isFailure)
    }

    @Test
    fun fullBackup_rejectsDeeplyNestedJsonAndSanitizesOutOfRangeFields() {
        // 超過 32 層巢狀 JSON 必須被安全拒絕，不可造成 StackOverflowError
        val deepJson = "[".repeat(40) + "0" + "]".repeat(40)
        assertTrue(FullBackupSerializer.decode(deepJson).isFailure)

        // 異常數值與格式應自動淨化至安全範圍
        val maliciousJson = """
            {
              "accounts": [{"id": 1, "name": "${"A".repeat(120)}", "type": "BANK"}],
              "paymentCards": [{
                "id": 2,
                "name": "測試卡",
                "cardType": "CREDIT",
                "lastFourDigits": "12ab3456",
                "linkedAccountId": 1,
                "creditLimit": -9999,
                "rewardType": "POINTS",
                "rewardRatePercent": 999.5,
                "rewardName": "${"點".repeat(50)}"
              }],
              "stockHoldings": [{
                "id": 3,
                "symbol": "0050",
                "shares": -5.0,
                "averageCost": -100.0,
                "lastPrice": -20.0,
                "exchangeRateToTwd": 0.0
              }]
            }
        """.trimIndent()

        val decoded = FullBackupSerializer.decode(maliciousJson).getOrThrow()
        assertEquals(60, decoded.accounts.first().name.length)
        val card = decoded.paymentCards.first()
        assertEquals("1234", card.lastFourDigits)
        assertEquals(0L, card.creditLimit)
        assertEquals(100.0, card.rewardRatePercent, 0.001)
        assertEquals(24, card.rewardName.length)

        val stock = decoded.stockHoldings.first()
        assertEquals(0.0, stock.sharesDouble, 0.001)
        assertEquals(0.0, stock.averageCostDouble, 0.001)
        assertEquals(0.0, stock.lastPrice, 0.001)
        assertEquals(1.0, stock.exchangeRateToTwd, 0.001)
    }

    @Test
    fun d14_fullBackup_rejectsOutOfRangeBackupVersion() {
        val futureJson = """{"backupVersion": 999, "accounts": [], "categories": []}"""
        val zeroJson = """{"backupVersion": 0, "accounts": [], "categories": []}"""
        assertTrue(FullBackupSerializer.decode(futureJson).isFailure)
        assertTrue(FullBackupSerializer.decode(zeroJson).isFailure)
    }

    @Test
    fun d16_fullBackup_preservesHighPrecisionBigDecimalSharesAndAverageCost() {
        val json = """
            {
              "backupVersion": 1,
              "accounts": [{"id": 1, "name": "現金", "type": "CASH"}],
              "stockHoldings": [{
                "id": 10,
                "symbol": "AAPL",
                "resolvedSymbol": "AAPL",
                "name": "Apple",
                "shares": "0.12345678",
                "averageCost": "185.123456",
                "lastPrice": 200.0,
                "currency": "USD",
                "exchangeRateToTwd": 32.0
              }]
            }
        """.trimIndent()
        val decoded = FullBackupSerializer.decode(json).getOrThrow()
        val stock = decoded.stockHoldings.single()
        assertEquals("0.12345678", stock.shares.toPlainString())
        assertEquals("185.123456", stock.averageCost.toPlainString())

        val reEncoded = FullBackupSerializer.encode(decoded)
        val reDecoded = FullBackupSerializer.decode(reEncoded).getOrThrow()
        assertEquals("0.12345678", reDecoded.stockHoldings.single().shares.toPlainString())
        assertEquals("185.123456", reDecoded.stockHoldings.single().averageCost.toPlainString())
    }

    @Test
    fun t2_allDatabaseEntityFields_areCoveredByFullBackupSerialization() {
        val sample = FullBackupSnapshot(
            accounts = listOf(AccountEntity(id = 1L, name = "現金", type = AccountType.CASH)),
            categories = listOf(CategoryEntity(id = 1L, name = "餐飲", type = CategoryType.EXPENSE, iconKey = "food", colorHex = 0xFF112233)),
            subcategories = listOf(SubcategoryEntity(id = 1L, categoryId = 1L, name = "早午餐")),
            paymentCards = listOf(PaymentCardEntity(id = 1L, name = "測試卡", cardType = CardType.CREDIT, linkedAccountId = 1L)),
            stockHoldings = listOf(
                StockHoldingEntity(
                    id = 1L,
                    symbol = "0050",
                    resolvedSymbol = "0050.TW",
                    name = "元大台灣50",
                    shares = BigDecimal.ONE,
                    averageCost = BigDecimal.TEN,
                    custodianBank = "中國信託",
                    dividendFrequency = "SEMIANNUAL",
                    assetClassOverride = "ETF"
                )
            ),
            stockDividends = listOf(
                StockDividendEntity(
                    id = 1L,
                    holdingId = 1L,
                    symbol = "0050",
                    exDividendDate = 1_750_000_000_000L,
                    paymentDate = 1_752_000_000_000L,
                    sharesHeldAtExDate = 100L,
                    dividendPerShare = 2.0,
                    grossAmount = 200L,
                    remittanceFee = 10L,
                    healthInsuranceFee = 0L,
                    netAmount = 190L,
                    status = StockDividendEntity.STATUS_RECEIVED,
                    isReinvested = true,
                    reinvestedShares = 2L,
                    depositAccountId = 1L,
                    recoveryTransactionId = 1L,
                    note = "配息備份測試"
                )
            ),
            recurringExpenses = listOf(RecurringExpenseEntity(id = 1L, name = "房租", amount = 10_000L, billingDay = 1, accountId = 1L, categoryId = 1L)),
            transactions = listOf(TransactionEntity(id = 1L, type = TransactionType.EXPENSE, amount = 100L, accountId = 1L, categoryId = 1L, timestamp = 1L, yearMonth = 202601)),
            transactionSplits = listOf(
                TransactionSplitEntity(
                    id = 1L,
                    parentTransactionId = 1L,
                    categoryId = 1L,
                    subcategoryId = 1L,
                    amount = 100L,
                    note = "拆分測試",
                    isReimbursable = true,
                    counterpartyName = "室友",
                    isSettled = false,
                    settledAt = null,
                    settlementTransactionId = null,
                    sortOrder = 0
                )
            ),
            manualRewards = listOf(ManualRewardEntity(id = 1L, rewardType = CardRewardType.CASHBACK, rewardName = "現金", amount = 50L, timestamp = 1L, yearMonth = 202601)),
            assetAllocationTarget = AssetAllocationTarget(25, 25, 50, 0, 6)
        )

        val encoded = FullBackupSerializer.encode(sample)
        val root = FullBackupSerializer.parseJsonObject(encoded)

        val tableEntityPairs: List<Pair<String, Class<*>>> = listOf(
            "accounts" to AccountEntity::class.java,
            "categories" to CategoryEntity::class.java,
            "subcategories" to SubcategoryEntity::class.java,
            "paymentCards" to PaymentCardEntity::class.java,
            "stockHoldings" to StockHoldingEntity::class.java,
            "stockDividends" to StockDividendEntity::class.java,
            "recurringExpenses" to RecurringExpenseEntity::class.java,
            "transactions" to TransactionEntity::class.java,
            "transactionSplits" to TransactionSplitEntity::class.java,
            "manualRewards" to ManualRewardEntity::class.java
        )

        tableEntityPairs.forEach { (tableKey, entityClass) ->
            val rows = root[tableKey] as? List<*>
            assertTrue("備份缺少表格 $tableKey", !rows.isNullOrEmpty())
            val serializedKeys = (rows!!.first() as Map<*, *>).keys.map { it.toString() }.toSet()
            val entityFields = entityClass.declaredFields
                .filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) || it.isSynthetic }
                .map { it.name }
                .toSet()

            val missingFields = entityFields - serializedKeys
            assertTrue(
                "Entity ${entityClass.simpleName} 有欄位漏未加入 FullBackupSerializer：$missingFields",
                missingFields.isEmpty()
            )
        }
    }

    @Test
    fun b2_largeBackup_30000Transactions_roundTripsCompactAndGzipEncrypted() {
        val txs = (1L..30_000L).map { id ->
            TransactionEntity(
                id = id,
                type = if (id % 10L == 0L) TransactionType.INCOME else TransactionType.EXPENSE,
                amount = 50L + (id % 2_000L),
                accountId = 1L,
                categoryId = 1L,
                timestamp = 1_700_000_000_000L + id * 60_000L,
                yearMonth = 202601 + ((id % 12L).toInt()),
                note = "日常記帳項目 #$id",
                createdAt = 1_700_000_000_000L,
                updatedAt = 1_700_000_000_000L
            )
        }
        val snapshot = FullBackupSnapshot(
            accounts = listOf(AccountEntity(id = 1L, name = "現金", type = AccountType.CASH)),
            categories = listOf(CategoryEntity(id = 1L, name = "餐飲", type = CategoryType.EXPENSE, iconKey = "food", colorHex = 0xFF112233)),
            transactions = txs
        )

        val compactJson = FullBackupSerializer.encode(snapshot)
        assertFalse("預設應輸出精簡 JSON 不含換行縮排", compactJson.contains("\n  "))
        val plainBytes = compactJson.toByteArray(Charsets.UTF_8).size
        assertTrue("3 萬筆交易明文應遠低於 50 MB 上限（實際 ${plainBytes / 1024} KB）", plainBytes < FullBackupSerializer.MAX_BACKUP_BYTES)

        val password = "LargeBackup#2026".toCharArray()
        val encrypted = BackupCrypto.encrypt(compactJson, password).getOrThrow()
        val encryptedBytes = encrypted.toByteArray(Charsets.UTF_8).size
        assertTrue(
            "GZIP 壓縮加密後體積（$encryptedBytes）應遠小於明文（$plainBytes）",
            encryptedBytes < plainBytes / 3
        )
        assertTrue(encryptedBytes < FullBackupSerializer.MAX_ENCRYPTED_FILE_BYTES)

        val decrypted = BackupCrypto.decrypt(encrypted, password).getOrThrow()
        val decoded = FullBackupSerializer.decode(decrypted).getOrThrow()
        assertEquals(30_000, decoded.transactions.size)
        assertEquals(txs.first(), decoded.transactions.first())
        assertEquals(txs.last(), decoded.transactions.last())
    }

    @Test
    fun splitTransactions_roundTripAndLegacyV1BackwardCompatibility() {
        val snapshot = FullBackupSnapshot(
            backupVersion = FullBackupSnapshot.CURRENT_BACKUP_VERSION,
            exportedAt = 1_765_000_000_000L,
            accounts = listOf(AccountEntity(id = 1L, name = "現金", type = AccountType.CASH)),
            categories = listOf(CategoryEntity(id = 1L, name = "餐飲", type = CategoryType.EXPENSE, iconKey = "restaurant", colorHex = 0xFF8A9A86)),
            transactions = listOf(
                TransactionEntity(
                    id = 10L,
                    type = TransactionType.EXPENSE,
                    amount = 1_200L,
                    accountId = 1L,
                    categoryId = 1L,
                    timestamp = 1_765_000_000_000L,
                    yearMonth = 202612,
                    note = "聚餐代墊"
                ),
                TransactionEntity(
                    id = 11L,
                    type = TransactionType.INCOME,
                    amount = 700L,
                    accountId = 1L,
                    categoryId = null,
                    timestamp = 1_765_000_500_000L,
                    yearMonth = 202612,
                    note = "代墊收回（室友）",
                    isReimbursementSettlement = true
                )
            ),
            transactionSplits = listOf(
                TransactionSplitEntity(
                    id = 100L,
                    parentTransactionId = 10L,
                    categoryId = 1L,
                    subcategoryId = null,
                    amount = 500L,
                    note = "自己吃",
                    isReimbursable = false,
                    counterpartyName = null,
                    isSettled = false,
                    settledAt = null,
                    settlementTransactionId = null,
                    sortOrder = 0
                ),
                TransactionSplitEntity(
                    id = 101L,
                    parentTransactionId = 10L,
                    categoryId = 1L,
                    subcategoryId = null,
                    amount = 700L,
                    note = "幫室友墊",
                    isReimbursable = true,
                    counterpartyName = "室友",
                    isSettled = true,
                    settledAt = 1_765_000_500_000L,
                    settlementTransactionId = 11L,
                    sortOrder = 1
                )
            )
        )

        val encoded = FullBackupSerializer.encode(snapshot)
        val decoded = FullBackupSerializer.decode(encoded).getOrThrow()
        assertEquals(snapshot, decoded)
        assertTrue(decoded.transactions[1].isReimbursementSettlement)
        assertEquals(2, decoded.transactionSplits.size)
        assertEquals(11L, decoded.transactionSplits[1].settlementTransactionId)

        // 向下相容：舊版 v1 備份完全沒有 transactionSplits 與 isReimbursementSettlement 欄位
        val legacyV1Json = """
            {
              "backupVersion": 1,
              "accounts": [{"id": 1, "name": "現金", "type": "CASH"}],
              "categories": [{"id": 1, "name": "餐飲", "type": "EXPENSE"}],
              "transactions": [
                {
                  "id": 20,
                  "type": "EXPENSE",
                  "amount": 350,
                  "accountId": 1,
                  "categoryId": 1,
                  "timestamp": 1700000000000,
                  "yearMonth": 202311,
                  "note": "舊版交易"
                }
              ]
            }
        """.trimIndent()
        val legacyDecoded = FullBackupSerializer.decode(legacyV1Json).getOrThrow()
        assertEquals(1, legacyDecoded.backupVersion)
        assertTrue(legacyDecoded.transactionSplits.isEmpty())
        assertTrue(legacyDecoded.stockDividends.isEmpty())
        assertEquals(null, legacyDecoded.assetAllocationTarget)
        assertFalse(legacyDecoded.transactions.single().isReimbursementSettlement)
    }

    @Test
    fun stockDividendsAndAssetAllocationTarget_roundTripInV3AndAcceptLegacyV2() {
        val snapshot = FullBackupSnapshot(
            backupVersion = 3,
            exportedAt = 1_766_000_000_000L,
            accounts = listOf(AccountEntity(id = 1L, name = "中信活存", type = AccountType.BANK, bankCode = "822")),
            categories = listOf(CategoryEntity(id = 1L, name = "投資收入", type = CategoryType.INCOME, iconKey = "trending_up", colorHex = 0xFF67896B)),
            stockHoldings = listOf(
                StockHoldingEntity(
                    id = 5L,
                    symbol = "0056",
                    resolvedSymbol = "0056.TW",
                    name = "元大高股息",
                    shares = BigDecimal("1000").stripTrailingZeros(),
                    averageCost = BigDecimal("35.25"),
                    lastPrice = 36.0,
                    custodianBank = "華南銀行",
                    dividendFrequency = "QUARTERLY",
                    assetClassOverride = "ETF"
                )
            ),
            stockDividends = listOf(
                StockDividendEntity(
                    id = 9L,
                    holdingId = 5L,
                    symbol = "0056",
                    exDividendDate = 1_765_000_000_000L,
                    paymentDate = 1_765_800_000_000L,
                    sharesHeldAtExDate = 1_000L,
                    dividendPerShare = 1.07,
                    grossAmount = 1_070L,
                    remittanceFee = 10L,
                    healthInsuranceFee = 0L,
                    netAmount = 1_060L,
                    status = StockDividendEntity.STATUS_RECEIVED,
                    isReinvested = true,
                    reinvestedShares = 29L,
                    depositAccountId = 1L,
                    recoveryTransactionId = null,
                    note = "Q4 配息"
                )
            ),
            assetAllocationTarget = AssetAllocationTarget(15, 35, 50, 0, 7)
        )

        val encoded = FullBackupSerializer.encode(snapshot)
        val decoded = FullBackupSerializer.decode(encoded).getOrThrow()
        assertEquals(snapshot, decoded)
        assertEquals("華南銀行", decoded.stockHoldings.single().custodianBank)
        assertEquals(1_060L, decoded.stockDividends.single().netAmount)
        assertEquals(AssetAllocationTarget(15, 35, 50, 0, 7), decoded.assetAllocationTarget)

        // 向下相容 v2 備份（不含 stockDividends 與 assetAllocationTarget）
        val legacyV2Json = """
            {
              "backupVersion": 2,
              "accounts": [{"id": 1, "name": "現金", "type": "CASH"}],
              "categories": [{"id": 1, "name": "餐飲", "type": "EXPENSE"}],
              "stockHoldings": [{"id": 1, "symbol": "0050", "shares": "10", "averageCost": "150"}]
            }
        """.trimIndent()
        val decodedV2 = FullBackupSerializer.decode(legacyV2Json).getOrThrow()
        assertEquals(2, decodedV2.backupVersion)
        assertTrue(decodedV2.stockDividends.isEmpty())
        assertEquals(null, decodedV2.assetAllocationTarget)
        assertEquals(null, decodedV2.stockHoldings.single().custodianBank)
    }
}
