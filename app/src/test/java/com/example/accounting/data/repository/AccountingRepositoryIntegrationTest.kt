package com.example.accounting.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.domain.calculator.AssetAllocationTarget
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.DateAndCurrencyUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AccountingRepositoryIntegrationTest {

    private lateinit var database: AccountingDatabase
    private lateinit var repository: AccountingRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AccountingRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun d1_deleteCreditCardAndBank_preservesSurvivingAccountBalances() = runTest {
        repository.ensureSeeded()
        val accounts = database.accountDao().getAllOnce()
        val bankA = accounts.first { it.type == AccountType.BANK }
        database.accountDao().update(bankA.copy(initialBalance = 10_000L))
        val expenseCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }

        // 新增信用卡並刷卡 1,200、從 bankA 繳卡費（轉帳 1,200 至信用卡帳戶）
        val cardId = repository.addPaymentCard(
            name = "測試信用卡",
            cardType = CardType.CREDIT,
            bankCode = "808",
            lastFourDigits = "1234",
            linkedAccountId = null,
            creditLimit = 50_000L,
            colorHex = 0xFF7B92A4
        ).getOrThrow()
        val creditCard = database.paymentCardDao().getById(cardId)!!
        val ts = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 10))

        repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 1_200L,
            accountId = creditCard.linkedAccountId,
            toAccountId = null,
            categoryId = expenseCat.id,
            cardId = creditCard.id,
            timestamp = ts,
            note = "刷卡購物"
        ).getOrThrow()

        repository.saveTransaction(
            type = TransactionType.TRANSFER,
            amount = 1_200L,
            accountId = bankA.id,
            toAccountId = creditCard.linkedAccountId,
            categoryId = null,
            timestamp = ts + 1000L,
            note = "繳卡費"
        ).getOrThrow()

        val balanceBeforeDelete = repository.observeAccountsWithBalance().first()
            .first { it.account.id == bankA.id }.currentBalance
        assertEquals(8_800L, balanceBeforeDelete)

        // 刪除信用卡並刪除相關交易：bankA 的 1,200 轉出必須轉為支出保留，餘額仍為 8,800
        repository.deletePaymentCard(creditCard, deleteRelatedTransactions = true).getOrThrow()

        val balanceAfterCreditDelete = repository.observeAccountsWithBalance().first()
            .first { it.account.id == bankA.id }.currentBalance
        assertEquals(8_800L, balanceAfterCreditDelete)

        val survivingTxs = database.transactionDao().getAllOnce()
        assertEquals(1, survivingTxs.size)
        assertEquals(TransactionType.EXPENSE, survivingTxs.first().type)
        assertEquals(bankA.id, survivingTxs.first().accountId)
        assertTrue(survivingTxs.first().note.contains("已刪除"))

        // 再測試一般銀行帳戶刪除（同時有轉入與轉出）
        val bankBId = repository.addAccount(
            name = "備用銀行",
            type = AccountType.BANK,
            initialBalance = 3_000L,
            iconKey = "bank",
            colorHex = 0xFF67896B
        ).getOrThrow()
        val bankB = database.accountDao().getById(bankBId)!!

        // bankA -> bankB 500；bankB -> bankA 200（bankA 淨減少 300 -> 8,500）
        repository.saveTransaction(
            type = TransactionType.TRANSFER,
            amount = 500L,
            accountId = bankA.id,
            toAccountId = bankB.id,
            categoryId = null,
            timestamp = ts + 2000L,
            note = "轉出測試"
        ).getOrThrow()
        repository.saveTransaction(
            type = TransactionType.TRANSFER,
            amount = 200L,
            accountId = bankB.id,
            toAccountId = bankA.id,
            categoryId = null,
            timestamp = ts + 3000L,
            note = "轉回測試"
        ).getOrThrow()

        val balanceBeforeBankBDelete = repository.observeAccountsWithBalance().first()
            .first { it.account.id == bankA.id }.currentBalance
        assertEquals(8_500L, balanceBeforeBankBDelete)

        repository.deleteAccount(bankB, deleteRelatedTransactions = true).getOrThrow()

        val balanceAfterBankBDelete = repository.observeAccountsWithBalance().first()
            .first { it.account.id == bankA.id }.currentBalance
        assertEquals(8_500L, balanceAfterBankBDelete)
    }

    @Test
    fun d3_lockedAccount_blocksMovingTransactionOutOrDeleting() = runTest {
        repository.ensureSeeded()
        val accounts = database.accountDao().getAllOnce()
        val cash = accounts.first { it.type == AccountType.CASH }
        val bank = accounts.first { it.type == AccountType.BANK }
        val expenseCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }
        val ts = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 10))

        // 先在未鎖定的銀行帳戶記一筆支出
        val txId = repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 500L,
            accountId = bank.id,
            toAccountId = null,
            categoryId = expenseCat.id,
            timestamp = ts,
            note = "原銀行消費"
        ).getOrThrow()

        // 鎖定銀行帳戶
        repository.toggleAccountLocked(bank).getOrThrow()

        // 嘗試新增到已鎖定帳戶 -> 失敗
        val insertLocked = repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 100L,
            accountId = bank.id,
            toAccountId = null,
            categoryId = expenseCat.id,
            timestamp = ts,
            note = "鎖定後新增"
        )
        assertTrue(insertLocked.isFailure)

        // 嘗試把原本屬於已鎖定帳戶的交易改帳到現金帳戶（繞過鎖定）-> 必須失敗
        val editOutOfLocked = repository.saveTransaction(
            id = txId,
            type = TransactionType.EXPENSE,
            amount = 500L,
            accountId = cash.id,
            toAccountId = null,
            categoryId = expenseCat.id,
            timestamp = ts,
            note = "試圖移出鎖定帳戶"
        )
        assertTrue(editOutOfLocked.isFailure)

        // 嘗試刪除已鎖定帳戶的交易 -> 必須失敗
        val existingTx = database.transactionDao().getById(txId)!!
        val deleteFromLocked = repository.deleteTransaction(existingTx)
        assertTrue(deleteFromLocked.isFailure)

        // 確認該筆交易完好無缺且帳戶仍為 bank
        val persisted = database.transactionDao().getById(txId)
        assertEquals(bank.id, persisted?.accountId)
        assertEquals(500L, persisted?.amount)
    }

    @Test
    fun d4_processDueRecurringExpenses_catchesUpMissedMonthsInOrder() = runTest {
        repository.ensureSeeded()
        val bank = database.accountDao().getAllOnce().first { it.type == AccountType.BANK }
        val expenseCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }

        // 模擬最後一次自動入帳是 2026 年 8 月，之後 3 個月未開啟 App
        val recurringId = database.recurringExpenseDao().insert(
            RecurringExpenseEntity(
                name = "雲端備份訂閱",
                amount = 150L,
                billingDay = 10,
                accountId = bank.id,
                categoryId = expenseCat.id,
                note = "每月 10 號",
                isActive = true,
                autoRecord = true,
                lastPostedYearMonth = 202608
            )
        )

        val postedCount = repository.processDueRecurringExpenses(
            today = LocalDate.of(2026, 11, 15)
        ).getOrThrow()

        // 應一次補齊 202609、202610、202611 共 3 筆
        assertEquals(3, postedCount)
        val postedYearMonths = database.transactionDao().getAllOnce()
            .map { it.yearMonth }
            .sorted()
        assertEquals(listOf(202609, 202610, 202611), postedYearMonths)
        assertEquals(202611, database.recurringExpenseDao().getById(recurringId)?.lastPostedYearMonth)

        // 同日再次觸發不得重複入帳
        val secondRunCount = repository.processDueRecurringExpenses(
            today = LocalDate.of(2026, 11, 15)
        ).getOrThrow()
        assertEquals(0, secondRunCount)
    }

    @Test
    fun d9_updateMarketQuote_preservesConcurrentUserEditsToSharesAndLots() = runTest {
        val holdingId = database.stockHoldingDao().insert(
            StockHoldingEntity(
                symbol = "0050",
                resolvedSymbol = "0050.TW",
                name = "元大台灣50",
                shares = 51.0,
                lotSharesSpec = "10, 20, 21",
                averageCost = 91.98,
                lastPrice = 91.3,
                previousClose = 91.65,
                currency = "TWD",
                exchangeRateToTwd = 1.0
            )
        )

        // 模擬背景報價抓價期間，使用者編輯了股數、分批股數與均價
        val edited = database.stockHoldingDao().getById(holdingId)!!.copy(
            shares = BigDecimal("61"),
            lotSharesSpec = "10, 20, 21, 10",
            averageCost = BigDecimal("92.5")
        )
        database.stockHoldingDao().update(edited)

        // 背景抓價完成後僅執行部分欄位更新 updateMarketQuote
        database.stockHoldingDao().updateMarketQuote(
            id = holdingId,
            symbol = "0050",
            resolvedSymbol = "0050.TW",
            quoteName = "元大台灣50",
            lastPrice = 95.8,
            previousClose = 91.3,
            currency = "TWD",
            exchangeRateToTwd = 1.0,
            lastUpdatedAt = 1_750_000_000_000L
        )

        val latest = database.stockHoldingDao().getById(holdingId)!!
        // 行情已更新
        assertEquals(95.8, latest.lastPrice, 0.0001)
        assertEquals(91.3, latest.previousClose, 0.0001)
        // 使用者編輯的持股欄位完全保留，未被覆寫
        assertEquals(61.0, latest.sharesDouble, 0.0001)
        assertEquals("10, 20, 21, 10", latest.lotSharesSpec)
        assertEquals(92.5, latest.averageCostDouble, 0.0001)
    }

    @Test
    fun d10_rebindingDebitCard_reassignsRecurringExpenseAccount() = runTest {
        repository.ensureSeeded()
        val accounts = database.accountDao().getAllOnce()
        val bankA = accounts.first { it.type == AccountType.BANK }
        val bankB = accounts.first { it.type == AccountType.POST_OFFICE }
        val expenseCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }

        val cardId = repository.addPaymentCard(
            name = "玉山簽帳卡",
            cardType = CardType.DEBIT,
            bankCode = "808",
            lastFourDigits = "5678",
            linkedAccountId = bankA.id,
            creditLimit = 0L,
            colorHex = 0xFF67896B
        ).getOrThrow()
        val debitCard = database.paymentCardDao().getById(cardId)!!

        val recurringId = repository.saveRecurringExpense(
            name = "串流音樂",
            amount = 149L,
            billingDay = 15,
            accountId = bankA.id,
            cardId = debitCard.id,
            categoryId = expenseCat.id,
            note = "",
            isActive = true,
            autoRecord = true,
            postImmediatelyForCurrentMonth = false
        ).getOrThrow()

        assertEquals(bankA.id, database.recurringExpenseDao().getById(recurringId)?.accountId)

        // 將簽帳金融卡改綁到 bankB
        repository.updatePaymentCard(
            card = debitCard,
            name = debitCard.name,
            bankCode = "700",
            lastFourDigits = debitCard.lastFourDigits,
            linkedAccountId = bankB.id,
            creditLimit = 0L,
            colorHex = debitCard.colorHex
        ).getOrThrow()

        // 綁定此卡的固定開支必須同步改為從 bankB 扣款
        assertEquals(bankB.id, database.recurringExpenseDao().getById(recurringId)?.accountId)
    }

    @Test
    fun s2_maliciousOverflowBackup_clampedSafelyWithoutSqlOverflow() = runTest {
        repository.ensureSeeded()
        val maliciousJson = """
            {
              "backupVersion": 1,
              "accounts": [
                {
                  "id": 1,
                  "name": "溢位測試帳戶",
                  "type": "BANK",
                  "initialBalance": 5000000000000000000,
                  "iconKey": "bank",
                  "colorHex": 4284975467,
                  "sortOrder": 0,
                  "createdAt": 1700000000000
                }
              ],
              "categories": [
                {
                  "id": 1,
                  "name": "薪資",
                  "type": "INCOME",
                  "iconKey": "work",
                  "colorHex": 4284975467,
                  "isDefault": true,
                  "isLivingAllowance": false,
                  "sortOrder": 0
                }
              ],
              "transactions": [
                {
                  "id": 1,
                  "type": "INCOME",
                  "amount": 5000000000000000000,
                  "accountId": 1,
                  "categoryId": 1,
                  "timestamp": 1700000000000,
                  "yearMonth": 202311,
                  "note": "巨額1",
                  "createdAt": 1700000000000,
                  "updatedAt": 1700000000000
                },
                {
                  "id": 2,
                  "type": "INCOME",
                  "amount": 5000000000000000000,
                  "accountId": 1,
                  "categoryId": 1,
                  "timestamp": 1700000100000,
                  "yearMonth": 202311,
                  "note": "巨額2",
                  "createdAt": 1700000100000,
                  "updatedAt": 1700000100000
                }
              ]
            }
        """.trimIndent()

        val snapshot = repository.parseFullBackupJson(maliciousJson).getOrThrow()
        repository.restoreFromFullBackup(snapshot).getOrThrow()

        val balances = repository.observeAccountsWithBalance().first()
        assertEquals(1, balances.size)
        // 每筆金額與期初皆被鉗制在 99,999,999,999 以內，SUM 不會觸發 Long/SQLite 整數溢位
        assertEquals(99_999_999_999L * 3L, balances.first().currentBalance)
    }

    @Test
    fun d14_s10_n7_restoreReportsDroppedRowsAndSavesPreRestoreSnapshot() = runTest {
        var savedPreRestoreContent: String? = null
        val repoWithSnapshot = AccountingRepository(
            database = database,
            savePreRestoreSnapshot = { rawJson ->
                savedPreRestoreContent = rawJson
                "/tmp/pre_restore_test.json"
            }
        )
        repoWithSnapshot.ensureSeeded()

        val jsonWithOrphansAndDuplicates = """
            {
              "backupVersion": 1,
              "accounts": [
                {"id": 1, "name": "現金舊", "type": "CASH", "initialBalance": 100},
                {"id": 1, "name": "現金新", "type": "CASH", "initialBalance": 500}
              ],
              "categories": [
                {"id": 1, "name": "餐飲", "type": "EXPENSE"}
              ],
              "transactions": [
                {"id": 10, "type": "EXPENSE", "amount": 100, "accountId": 1, "categoryId": 1, "timestamp": 1700000000000, "yearMonth": 202311, "note": "有效"},
                {"id": 11, "type": "EXPENSE", "amount": 200, "accountId": 999, "categoryId": 1, "timestamp": 1700000000000, "yearMonth": 202311, "note": "孤兒帳戶"}
              ]
            }
        """.trimIndent()

        val snapshot = repoWithSnapshot.parseFullBackupJson(jsonWithOrphansAndDuplicates).getOrThrow()
        val report = repoWithSnapshot.restoreFromFullBackup(snapshot).getOrThrow()

        assertTrue(!savedPreRestoreContent.isNullOrBlank())
        assertEquals("/tmp/pre_restore_test.json", report.preRestoreSnapshotPath)
        assertEquals(1, report.duplicateIdsCollapsed)
        assertEquals(1, report.droppedTransactions)
        assertEquals(1, report.transactionCount)
        assertEquals("現金新", database.accountDao().getById(1L)?.name)
    }

    @Test
    fun n3_s5_csvExportUsesTaiwanStockValuationAndNeutralizesFormulaCells() = runTest {
        repository.ensureSeeded()
        val bank = database.accountDao().getAllOnce().first { it.type == AccountType.BANK }
        database.accountDao().update(bank.copy(name = "=HYPERLINK(\"evil\")", bankCode = "+808"))
        database.stockHoldingDao().insert(
            StockHoldingEntity(
                symbol = "0056",
                resolvedSymbol = "0056.TW",
                name = "@惡意股票",
                shares = BigDecimal("26"),
                averageCost = BigDecimal("55.04"),
                lastPrice = 46.50,
                currency = "TWD",
                exchangeRateToTwd = 1.0,
                lotSharesSpec = "4, 4, 4, 4, 5, 5"
            )
        )

        val csv = repository.buildExportCsv()
        // N3：0056 分批市值應為 1208（而非總股數四捨五入的 1209）
        assertTrue(csv.contains(",1208"))
        // S5：非純數字的開頭公式符號（=、+、@）皆應加上單引號中和
        assertTrue(csv.contains("'=HYPERLINK"))
        assertTrue(csv.contains("'+808"))
        assertTrue(csv.contains("'@惡意股票"))
    }

    @Test
    fun d1_recurringExpense_pauseAndResume_doesNotBackfillPausedMonths() = runTest {
        repository.ensureSeeded()
        val cashAccount = database.accountDao().getAllOnce().first { it.type == AccountType.CASH }
        val expenseCategory = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }

        // 建立 5 號扣款、已入帳至 2026-03 且目前已暫停的固定開支
        val recurringId = database.recurringExpenseDao().insert(
            RecurringExpenseEntity(
                name = "串流影音",
                amount = 390L,
                billingDay = 5,
                accountId = cashAccount.id,
                categoryId = expenseCategory.id,
                isActive = false,
                autoRecord = true,
                lastPostedYearMonth = 202603
            )
        )
        val paused = database.recurringExpenseDao().getAllOnce().single { it.id == recurringId }

        // 於 2026-09-15（已過本月扣款日 5 號）重新啟用：水位應推進至 202609，絕不可補扣 4~9 月共 6 筆
        repository.toggleRecurringExpenseActive(paused, today = LocalDate.of(2026, 9, 15)).getOrThrow()
        val resumedAfterDue = database.recurringExpenseDao().getAllOnce().single { it.id == recurringId }
        assertTrue(resumedAfterDue.isActive)
        assertEquals(202609, resumedAfterDue.lastPostedYearMonth)

        val postedAfterDue = repository.processDueRecurringExpenses(today = LocalDate.of(2026, 9, 15)).getOrThrow()
        assertEquals(0, postedAfterDue)
        assertEquals(0, database.transactionDao().getAllOnce().size)

        // 再測試：於扣款日前（2026-10-03）從暫停恢復啟用 → 水位推進至 202609，10/05 僅入帳 10 月這 1 筆
        val pausedAgain = resumedAfterDue.copy(isActive = false, lastPostedYearMonth = 202603)
        database.recurringExpenseDao().update(pausedAgain)
        repository.toggleRecurringExpenseActive(pausedAgain, today = LocalDate.of(2026, 10, 3)).getOrThrow()
        val resumedBeforeDue = database.recurringExpenseDao().getAllOnce().single { it.id == recurringId }
        assertEquals(202609, resumedBeforeDue.lastPostedYearMonth)

        val postedOnDue = repository.processDueRecurringExpenses(today = LocalDate.of(2026, 10, 5)).getOrThrow()
        assertEquals(1, postedOnDue)
        val txs = database.transactionDao().getAllOnce()
        assertEquals(1, txs.size)
        assertEquals(202610, txs.single().yearMonth)

        // 同理：透過編輯器開啟 autoRecord（false -> true）亦不可回補過去未自動入帳月份
        val manualId = database.recurringExpenseDao().insert(
            RecurringExpenseEntity(
                name = "健身房",
                amount = 1_288L,
                billingDay = 10,
                accountId = cashAccount.id,
                categoryId = expenseCategory.id,
                isActive = true,
                autoRecord = false,
                lastPostedYearMonth = 202602
            )
        )
        repository.saveRecurringExpense(
            id = manualId,
            name = "健身房",
            amount = 1_288L,
            billingDay = 10,
            accountId = cashAccount.id,
            cardId = null,
            categoryId = expenseCategory.id,
            note = "",
            isActive = true,
            autoRecord = true,
            postImmediatelyForCurrentMonth = false,
            today = LocalDate.of(2026, 9, 15)
        ).getOrThrow()
        val updatedManual = database.recurringExpenseDao().getAllOnce().single { it.id == manualId }
        assertEquals(202609, updatedManual.lastPostedYearMonth)
        assertEquals(0, repository.processDueRecurringExpenses(today = LocalDate.of(2026, 9, 15)).getOrThrow())
    }

    @Test
    fun t2_fullDatabaseBackupEncryptResetRestore_preservesAllTablesAndBalances() = runTest {
        var clearedSnapshotsCount = 0
        val repo = AccountingRepository(
            database = database,
            clearPreRestoreSnapshots = { clearedSnapshotsCount++ }
        )
        repo.ensureSeeded()

        val accounts = database.accountDao().getAllOnce()
        val cash = accounts.first { it.type == AccountType.CASH }
        val bank = accounts.first { it.type == AccountType.BANK }
        database.accountDao().update(cash.copy(initialBalance = 5_000L))
        database.accountDao().update(bank.copy(initialBalance = 80_000L))

        val lockedBankId = repo.addAccount(
            name = "緊急預備金",
            type = AccountType.BANK,
            initialBalance = 120_000L,
            iconKey = "savings",
            colorHex = 0xFF7B92A4,
            bankCode = "808"
        ).getOrThrow()
        repo.toggleAccountLocked(database.accountDao().getById(lockedBankId)!!).getOrThrow()

        val expenseCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }
        val subId = repo.addSubcategory(expenseCat.id, "手搖飲").getOrThrow()

        val cardId = repo.addPaymentCard(
            name = "玉山 Unicard",
            cardType = CardType.CREDIT,
            bankCode = "808",
            lastFourDigits = "8888",
            linkedAccountId = null,
            creditLimit = 100_000L,
            colorHex = 0xFF5D7A63,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 3.5,
            rewardName = "e point"
        ).getOrThrow()
        val card = database.paymentCardDao().getById(cardId)!!

        val ts = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 18))
        repo.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 65L,
            accountId = cash.id,
            toAccountId = null,
            categoryId = expenseCat.id,
            subcategoryId = subId,
            timestamp = ts,
            note = "珍珠奶茶",
            discountAmount = 15L,
            discountLabel = "LINE POINTS"
        ).getOrThrow()

        repo.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 2_400L,
            accountId = card.linkedAccountId,
            toAccountId = null,
            categoryId = expenseCat.id,
            cardId = card.id,
            timestamp = ts + 1_000L,
            note = "高鐵票"
        ).getOrThrow()

        repo.saveTransaction(
            type = TransactionType.TRANSFER,
            amount = 1_500L,
            accountId = bank.id,
            toAccountId = cash.id,
            categoryId = null,
            timestamp = ts + 2_000L,
            note = "提款"
        ).getOrThrow()

        repo.saveRecurringExpense(
            name = "房租",
            amount = 15_000L,
            billingDay = 1,
            accountId = bank.id,
            cardId = null,
            categoryId = expenseCat.id,
            note = "每月 1 號",
            isActive = true,
            autoRecord = true,
            postImmediatelyForCurrentMonth = false
        ).getOrThrow()

        database.stockHoldingDao().insert(
            StockHoldingEntity(
                symbol = "0056",
                resolvedSymbol = "0056.TW",
                name = "元大高股息",
                shares = BigDecimal("26.5"),
                averageCost = BigDecimal("35.125"),
                lastPrice = 37.5,
                previousClose = 37.0,
                currency = "TWD",
                exchangeRateToTwd = 1.0,
                marketValueAdjustmentTwd = 12L,
                pnlAdjustmentTwd = -5L,
                lotSharesSpec = "10,16.5"
            )
        )

        repo.saveManualReward(
            rewardType = CardRewardType.POINTS,
            rewardName = "e point",
            amount = 250L,
            timestamp = ts,
            note = "首刷禮"
        ).getOrThrow()

        val balancesBefore = repo.observeAccountsWithBalance().first().associate { it.account.name to it.currentBalance }
        val plainBackupJson = repo.buildFullBackupJson()

        // 完整走過 GZIP + AES-256-GCM 加密 → 解密 → 反序列化 → 清空 → 還原
        val password = "RoundTrip#2026!".toCharArray()
        val encrypted = BackupCrypto.encrypt(plainBackupJson, password).getOrThrow()
        val decrypted = BackupCrypto.decrypt(encrypted, password).getOrThrow()
        val parsedSnapshot = repo.parseFullBackupJson(decrypted).getOrThrow()

        repo.resetAllData()
        assertEquals("P2：重置所有資料時必須清除還原前快照", 1, clearedSnapshotsCount)
        assertEquals(0, database.transactionDao().getAllOnce().size)

        val restoreReport = repo.restoreFromFullBackup(parsedSnapshot).getOrThrow()
        assertEquals(0, restoreReport.droppedTransactions)

        val balancesAfter = repo.observeAccountsWithBalance().first().associate { it.account.name to it.currentBalance }
        assertEquals(balancesBefore, balancesAfter)
        assertEquals(1, database.paymentCardDao().getAllOnce().size)
        assertEquals(1, database.recurringExpenseDao().getAllOnce().size)
        assertEquals(1, database.manualRewardDao().getAllOnce().size)
        val restoredStock = database.stockHoldingDao().getAllOnce().single()
        assertEquals(BigDecimal("26.5"), restoredStock.shares)
        assertEquals(BigDecimal("35.125"), restoredStock.averageCost)
        assertEquals(12L, restoredStock.marketValueAdjustmentTwd)
        assertEquals(-5L, restoredStock.pnlAdjustmentTwd)
        assertEquals("10,16.5", restoredStock.lotSharesSpec)
        assertTrue(database.accountDao().getAllOnce().first { it.name == "緊急預備金" }.isLocked)
    }

    @Test
    fun t2_restoreFromFullBackup_rollsBackAtomicallyWhenInsertFailsMidway() = runTest {
        repository.ensureSeeded()
        val cash = database.accountDao().getAllOnce().first { it.type == AccountType.CASH }
        val expenseCat = database.categoryDao().getAllOnce().first { it.type == CategoryType.EXPENSE }
        database.accountDao().update(cash.copy(initialBalance = 9_999L))
        repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 111L,
            accountId = cash.id,
            toAccountId = null,
            categoryId = expenseCat.id,
            timestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 11, 1)),
            note = "原帳本保留紀錄"
        ).getOrThrow()

        val accountsBefore = database.accountDao().getAllOnce()
        val txsBefore = database.transactionDao().getAllOnce()

        val incomingJson = """
            {
              "backupVersion": 1,
              "accounts": [{"id": 1, "name": "新還原帳戶", "type": "CASH", "initialBalance": 500}],
              "categories": [{"id": 1, "name": "餐飲", "type": "EXPENSE"}],
              "transactions": [
                {"id": 100, "type": "EXPENSE", "amount": 50, "accountId": 1, "categoryId": 1, "timestamp": 1700000000000, "yearMonth": 202311, "note": "觸發失敗"}
              ]
            }
        """.trimIndent()
        val snapshot = repository.parseFullBackupJson(incomingJson).getOrThrow()

        // 注入中途 SQLite 寫入異常觸發器（在舊表已清空、準備寫入 transactions 時中斷）
        val sqliteDb = database.openHelper.writableDatabase
        sqliteDb.execSQL(
            """
            CREATE TRIGGER fail_tx_insert_during_restore
            BEFORE INSERT ON transactions
            BEGIN
                SELECT RAISE(ABORT, 'simulated mid-restore disk failure');
            END;
            """.trimIndent()
        )

        val result = try {
            repository.restoreFromFullBackup(snapshot)
        } finally {
            sqliteDb.execSQL("DROP TRIGGER IF EXISTS fail_tx_insert_during_restore;")
        }

        assertFalse("中途失敗時還原必須回傳 failure", result.isSuccess)
        assertEquals("原帳戶資料必須完整回滾不遺失", accountsBefore, database.accountDao().getAllOnce())
        assertEquals("原交易資料必須完整回滾不遺失", txsBefore, database.transactionDao().getAllOnce())
    }

    @Test
    fun splitTransaction_saveSettleUnsettleRewardsAndSettledGuards_workEndToEnd() = runTest {
        repository.ensureSeeded()
        val accounts = database.accountDao().getAllOnce()
        val bank = accounts.first { it.type == AccountType.BANK }
        database.accountDao().update(bank.copy(initialBalance = 10_000L))
        val expenseCategories = database.categoryDao().getAllOnce().filter { it.type == CategoryType.EXPENSE }
        val catDining = expenseCategories[0]
        val catDaily = expenseCategories.getOrElse(1) { catDining }

        // 建立 2% 現金回饋信用卡，驗證刷卡回饋仍以母筆總金額 2,000 計算
        val cardId = repository.addPaymentCard(
            name = "回饋測試卡",
            cardType = CardType.CREDIT,
            bankCode = "808",
            lastFourDigits = "4321",
            linkedAccountId = null,
            creditLimit = 50_000L,
            colorHex = 0xFF7B92A4,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 2.0
        ).getOrThrow()
        val creditCard = database.paymentCardDao().getById(cardId)!!

        val ts = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 12, 10))
        val yearMonth = 202612

        // 1. 拆分總額不等於母筆總額 -> 必須被拒絕
        val invalidSplitSave = repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 2_000L,
            accountId = creditCard.linkedAccountId,
            toAccountId = null,
            categoryId = catDining.id,
            cardId = creditCard.id,
            timestamp = ts,
            note = "聚餐代墊",
            splits = listOf(
                TransactionSplitDraft(categoryId = catDining.id, amount = 800L),
                TransactionSplitDraft(categoryId = catDaily.id, amount = 700L, isReimbursable = true, counterpartyName = "室友")
            )
        )
        assertTrue("拆分總額不符應拒絕儲存", invalidSplitSave.isFailure)

        // 2. 合法拆分：2,000 = 800（個人餐飲）+ 1,200（代墊給室友）
        val parentTxId = repository.saveTransaction(
            type = TransactionType.EXPENSE,
            amount = 2_000L,
            accountId = creditCard.linkedAccountId,
            toAccountId = null,
            categoryId = catDining.id,
            cardId = creditCard.id,
            timestamp = ts,
            note = "聚餐代墊",
            splits = listOf(
                TransactionSplitDraft(categoryId = catDining.id, amount = 800L, note = "自己吃"),
                TransactionSplitDraft(
                    categoryId = catDaily.id,
                    amount = 1_200L,
                    note = "幫室友墊",
                    isReimbursable = true,
                    counterpartyName = "室友"
                )
            )
        ).getOrThrow()

        // 驗證月度統計：個人支出僅 800（排除 1,200 代墊），收入 0
        val aggBeforeSettle = repository.observeMonthlyAggregate(yearMonth).first()
        assertEquals(800L, aggBeforeSettle.totalExpense)
        assertEquals(0L, aggBeforeSettle.totalIncome)

        // 驗證信用卡統計與回饋：依母筆總刷卡額 2,000 計算（2% = 40）
        val cardStats = repository.observeCardsWithStats(yearMonth).first().single { it.card.id == creditCard.id }
        assertEquals(2_000L, cardStats.monthlySpent)
        assertEquals(40L, cardStats.monthlyRewardAmount)

        val splits = database.transactionDao().getSplitsByParentIdOnce(parentTxId)
        assertEquals(2, splits.size)
        val personalSplit = splits.first { !it.isReimbursable }
        val reimbursableSplit = splits.first { it.isReimbursable }

        // 3. 結清代墊款並產生回補入帳到 bank
        val settlement = repository.settleReimbursableSplit(
            splitId = reimbursableSplit.id,
            createRecoveryTransaction = true,
            depositAccountId = bank.id,
            timestamp = ts + 3_600_000L
        ).getOrThrow()
        assertEquals(1_200L, settlement.amount)
        assertTrue(settlement.settlementTransactionId != null)

        // 銀行餘額應回補 +1,200 -> 11,200，且月度收入仍維持 0（沖銷交易不灌水收入）
        val bankBalanceAfterSettle = repository.observeAccountsWithBalance().first()
            .first { it.account.id == bank.id }.currentBalance
        assertEquals(11_200L, bankBalanceAfterSettle)
        val aggAfterSettle = repository.observeMonthlyAggregate(yearMonth).first()
        assertEquals(0L, aggAfterSettle.totalIncome)
        assertEquals(800L, aggAfterSettle.totalExpense)

        // 4. 已結清拆分項編輯保護：不可刪除、不可改金額、不可取消代墊、不可關閉拆分、不可刪除母筆交易
        val tryDeleteSettledSplit = repository.saveTransaction(
            id = parentTxId,
            type = TransactionType.EXPENSE,
            amount = 800L,
            accountId = creditCard.linkedAccountId,
            toAccountId = null,
            categoryId = catDining.id,
            cardId = creditCard.id,
            timestamp = ts,
            note = "試圖刪除已結清子項",
            splits = listOf(TransactionSplitDraft(id = personalSplit.id, categoryId = catDining.id, amount = 800L))
        )
        assertTrue("不得直接刪除已結清的拆分項", tryDeleteSettledSplit.isFailure)

        val tryModifySettledAmount = repository.saveTransaction(
            id = parentTxId,
            type = TransactionType.EXPENSE,
            amount = 2_000L,
            accountId = creditCard.linkedAccountId,
            toAccountId = null,
            categoryId = catDining.id,
            cardId = creditCard.id,
            timestamp = ts,
            note = "試圖改金額",
            splits = listOf(
                TransactionSplitDraft(id = personalSplit.id, categoryId = catDining.id, amount = 1_000L),
                TransactionSplitDraft(
                    id = reimbursableSplit.id,
                    categoryId = catDaily.id,
                    amount = 1_000L,
                    isReimbursable = true,
                    counterpartyName = "室友"
                )
            )
        )
        assertTrue("不得修改已結清拆分項的金額", tryModifySettledAmount.isFailure)

        val tryDisableSplit = repository.saveTransaction(
            id = parentTxId,
            type = TransactionType.EXPENSE,
            amount = 2_000L,
            accountId = creditCard.linkedAccountId,
            toAccountId = null,
            categoryId = catDining.id,
            cardId = creditCard.id,
            timestamp = ts,
            note = "試圖關閉拆分",
            splits = emptyList()
        )
        assertTrue("含已結清項目時不得關閉拆分模式", tryDisableSplit.isFailure)

        val parentEntity = database.transactionDao().getById(parentTxId)!!
        assertTrue("含已結清項目時不得刪除母筆交易", repository.deleteTransaction(parentEntity).isFailure)

        // 僅修改已結清拆分項的備註／對象應允許，且保留 isSettled 與 settlementTransactionId
        repository.saveTransaction(
            id = parentTxId,
            type = TransactionType.EXPENSE,
            amount = 2_000L,
            accountId = creditCard.linkedAccountId,
            toAccountId = null,
            categoryId = catDining.id,
            cardId = creditCard.id,
            timestamp = ts,
            note = "聚餐代墊（更新備註）",
            splits = listOf(
                TransactionSplitDraft(id = personalSplit.id, categoryId = catDining.id, amount = 800L, note = "自己吃"),
                TransactionSplitDraft(
                    id = reimbursableSplit.id,
                    categoryId = catDaily.id,
                    amount = 1_200L,
                    note = "已轉帳收回",
                    isReimbursable = true,
                    counterpartyName = "魏于翔"
                )
            )
        ).getOrThrow()
        val updatedSettledSplit = database.transactionDao().getSplitsByParentIdOnce(parentTxId)
            .first { it.isReimbursable }
        assertTrue(updatedSettledSplit.isSettled)
        assertEquals(settlement.settlementTransactionId, updatedSettledSplit.settlementTransactionId)
        assertEquals("魏于翔", updatedSettledSplit.counterpartyName)

        // 5. 完整備份還原應保留拆分明細與已結清關聯
        val backupJson = repository.buildFullBackupJson()
        val parsed = repository.parseFullBackupJson(backupJson).getOrThrow()
        repository.resetAllData()
        val report = repository.restoreFromFullBackup(parsed).getOrThrow()
        assertEquals(0, report.droppedTransactionSplits)
        val restoredReimbursable = database.transactionDao().getSplitsByParentIdOnce(parentTxId)
            .first { it.isReimbursable }
        assertTrue(restoredReimbursable.isSettled)
        assertEquals(settlement.settlementTransactionId, restoredReimbursable.settlementTransactionId)

        // 6. 取消結清並刪除對應的沖銷入帳紀錄 -> 銀行餘額回到 10,000，母筆交易可順利刪除並連帶刪除拆分明細
        repository.unsettleReimbursableSplit(
            splitId = restoredReimbursable.id,
            deleteRecoveryTransaction = true
        ).getOrThrow()

        val unsettledSplit = database.transactionDao().getSplitByIdOnce(restoredReimbursable.id)!!
        assertFalse(unsettledSplit.isSettled)
        assertEquals(null, unsettledSplit.settlementTransactionId)
        assertEquals(null, database.transactionDao().getById(settlement.settlementTransactionId!!))
        val bankBalanceAfterUnsettle = repository.observeAccountsWithBalance().first()
            .first { it.account.id == bank.id }.currentBalance
        assertEquals(10_000L, bankBalanceAfterUnsettle)

        val refreshedParent = database.transactionDao().getById(parentTxId)!!
        repository.deleteTransaction(refreshedParent).getOrThrow()
        assertTrue(database.transactionDao().getSplitsByParentIdOnce(parentTxId).isEmpty())
    }

    @Test
    fun stockDividendAndAssetAllocationBackup_endToEndWorkflow() = runTest {
        var currentTarget = AssetAllocationTarget(15, 35, 50, 0, 6)
        var restoredTarget: AssetAllocationTarget? = null
        val repo = AccountingRepository(
            database = database,
            stockValuationConfigProvider = { StockValuationConfig.DEFAULT },
            assetAllocationTargetProvider = { currentTarget },
            onRestoreAssetAllocationTarget = { restoredTarget = it }
        )
        repo.ensureSeeded()

        val bank = database.accountDao().getAllOnce().first { it.type == AccountType.BANK }
        database.accountDao().update(bank.copy(initialBalance = 50_000L))

        val holdingId = database.stockHoldingDao().insert(
            StockHoldingEntity(
                symbol = "0056",
                resolvedSymbol = "0056.TW",
                name = "元大高股息",
                shares = BigDecimal("1000"),
                averageCost = BigDecimal("35"),
                lastPrice = 36.0,
                previousClose = 35.9,
                currency = "TWD",
                exchangeRateToTwd = 1.0,
                custodianBank = "華南銀行",
                dividendFrequency = "QUARTERLY",
                assetClassOverride = "ETF"
            )
        )

        val exTs = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 4, 15))
        val payTs = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 5, 10))
        val savedDiv = repo.saveStockDividend(
            holdingId = holdingId,
            exDividendDate = exTs,
            paymentDate = payTs,
            sharesHeldAtExDate = 1_000L,
            dividendPerShare = 1.07,
            remittanceFee = 10L,
            healthInsuranceFee = 0L,
            note = "Q2 配息"
        ).getOrThrow()
        assertEquals(1_070L, savedDiv.grossAmount)
        assertEquals(1_060L, savedDiv.netAmount)
        assertEquals(StockDividendEntity.STATUS_ESTIMATED, savedDiv.status)

        // 標記已入帳並自動建立股利收入交易
        val receiveResult = repo.markDividendReceived(
            dividendId = savedDiv.id,
            depositAccountId = bank.id,
            remittanceFee = 10L,
            healthInsuranceFee = 0L,
            createIncomeTransaction = true
        ).getOrThrow()
        assertEquals(1_060L, receiveResult.netAmountTwd)
        assertTrue(receiveResult.recoveryTransactionId != null)

        // 銀行餘額增加 +1,060，持股含息總報酬包含這筆實領淨股利
        val bankAfterReceive = repo.observeAccountsWithBalance().first()
            .first { it.account.id == bank.id }.currentBalance
        assertEquals(51_060L, bankAfterReceive)
        val summaryAfterReceive = repo.getStockPortfolioSummaryOnce()
        assertEquals(1_060L, summaryAfterReceive.totalReceivedDividendNetTwd)
        assertEquals(
            summaryAfterReceive.totalUnrealizedPnlTwd + 1_060L,
            summaryAfterReceive.totalPnlWithDividendsTwd
        )

        // 股利再投入 +30 股（成本 1,060 元）-> 持股應變為 1,030 股
        val reinvestResult = repo.reinvestDividend(
            dividendId = savedDiv.id,
            reinvestedShares = 30L,
            reinvestTotalCostOriginal = 1_060.0
        ).getOrThrow()
        assertEquals(0, reinvestResult.holding.shares.compareTo(BigDecimal("1030")))
        assertTrue(database.stockDividendDao().getById(savedDiv.id)!!.isReinvested)

        // FullBackup v3 備份 → 重置 → 還原：完整保留配息紀錄、持股新欄位與資產配置目標
        val json = repo.buildFullBackupJson()
        val parsed = repo.parseFullBackupJson(json).getOrThrow()
        assertEquals(3, parsed.backupVersion)
        assertEquals(1, parsed.stockDividends.size)
        assertEquals(currentTarget, parsed.assetAllocationTarget)

        currentTarget = AssetAllocationTarget.DEFAULT
        repo.resetAllData()
        assertTrue(database.stockDividendDao().getAllOnce().isEmpty())

        val restoreReport = repo.restoreFromFullBackup(parsed).getOrThrow()
        assertEquals(0, restoreReport.droppedStockDividends)
        assertEquals(AssetAllocationTarget(15, 35, 50, 0, 6), restoredTarget)
        val restoredDiv = database.stockDividendDao().getAllOnce().single()
        assertTrue(restoredDiv.isReceived)
        assertTrue(restoredDiv.isReinvested)
        assertEquals(30L, restoredDiv.reinvestedShares)

        // 取消入帳並刪除股利收入交易 -> 銀行餘額回到 50,000，配息恢復預估狀態
        repo.unmarkDividendReceived(restoredDiv.id, deleteIncomeTransaction = true).getOrThrow()
        val bankAfterUnmark = repo.observeAccountsWithBalance().first()
            .first { it.account.id == bank.id }.currentBalance
        assertEquals(50_000L, bankAfterUnmark)
        assertFalse(database.stockDividendDao().getById(restoredDiv.id)!!.isReceived)
    }
}
