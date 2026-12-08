package com.example.accounting.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.AccountingDatabase
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.RecurringExpenseEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
}
