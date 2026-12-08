package com.example.accounting.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * B2 + D13：驗證 AccountDao 餘額彙總 SQL（收入／支出／跨帳戶轉帳／信用卡欠款）
 * 以及 CategoryDao 刪除自訂分類時的回退「其他」分類查詢。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AccountDaoBalanceSqlTest {

    private lateinit var database: AccountingDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun accountBalanceSql_correctlyComputesIncomeExpenseTransfersAndCreditCardDebt() = runTest {
        val accountDao = database.accountDao()
        val txDao = database.transactionDao()

        val cashId = accountDao.insert(
            AccountEntity(name = "現金", type = AccountType.CASH, initialBalance = 5_000L, iconKey = "payments", colorHex = 0xFF7D9382)
        )
        val bankId = accountDao.insert(
            AccountEntity(name = "銀行", type = AccountType.BANK, initialBalance = 20_000L, iconKey = "account_balance", colorHex = 0xFF7B92A4)
        )
        val cardAccId = accountDao.insert(
            AccountEntity(name = "信用卡帳務", type = AccountType.CREDIT_CARD, initialBalance = 0L, iconKey = "credit_card", colorHex = 0xFFA28C7E)
        )

        val ts = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 12, 5))
        val ym = 202612

        // 現金支出 300 -> 現金 = 4,700
        txDao.insert(
            TransactionEntity(type = TransactionType.EXPENSE, amount = 300L, accountId = cashId, timestamp = ts, yearMonth = ym)
        )
        // 銀行入帳薪資 30,000 -> 銀行 = 50,000
        txDao.insert(
            TransactionEntity(type = TransactionType.INCOME, amount = 30_000L, accountId = bankId, timestamp = ts, yearMonth = ym)
        )
        // 銀行提領轉現金 2,000 -> 銀行 = 48,000、現金 = 6,700
        txDao.insert(
            TransactionEntity(type = TransactionType.TRANSFER, amount = 2_000L, accountId = bankId, toAccountId = cashId, timestamp = ts, yearMonth = ym)
        )
        // 信用卡刷卡 4,500 -> 信用卡餘額 = -4,500
        txDao.insert(
            TransactionEntity(type = TransactionType.EXPENSE, amount = 4_500L, accountId = cardAccId, timestamp = ts, yearMonth = ym)
        )
        // 銀行繳部分卡費 1,500 -> 銀行 = 46,500、信用卡餘額 = -3,000
        txDao.insert(
            TransactionEntity(type = TransactionType.TRANSFER, amount = 1_500L, accountId = bankId, toAccountId = cardAccId, timestamp = ts, yearMonth = ym)
        )

        val balances = accountDao.getAccountsWithBalanceOnce().associateBy { it.account.id }
        assertEquals(6_700L, balances.getValue(cashId).currentBalance)
        assertEquals(46_500L, balances.getValue(bankId).currentBalance)
        assertEquals(-3_000L, balances.getValue(cardAccId).currentBalance)
        assertEquals(2, balances.getValue(cashId).transactionCount)
        assertEquals(3, balances.getValue(bankId).transactionCount)
        assertEquals(2, balances.getValue(cardAccId).transactionCount)
    }

    @Test
    fun d13_categoryFallbackQuery_prefersDefaultOtherSlotEvenAfterRename() = runTest {
        val categoryDao = database.categoryDao()

        val foodId = categoryDao.insert(
            CategoryEntity(name = "飲食", type = CategoryType.EXPENSE, iconKey = "restaurant", colorHex = 0xFF7D9382, isDefault = true, sortOrder = 0)
        )
        val otherId = categoryDao.insert(
            CategoryEntity(name = "其他", type = CategoryType.EXPENSE, iconKey = "more_horiz", colorHex = 0xFFA28C7E, isDefault = true, sortOrder = 99)
        )
        // 優先回傳預設 sortOrder = 99 的「其他」槽位
        val fallback1 = categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)
        assertNotNull(fallback1)
        assertEquals(otherId, fallback1!!.id)

        // 若使用者將「其他」改名，仍應優先鎖定原本 sortOrder = 99 的預設其他槽位而非回傳 null
        categoryDao.update(fallback1.copy(name = "雜支"))
        val fallback2 = categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)
        assertNotNull(fallback2)
        assertEquals(otherId, fallback2!!.id)

        // 即使該槽位不存在，也應退回任一系統預設分類而非回傳 null
        categoryDao.delete(fallback2)
        val fallback3 = categoryDao.getFallbackOtherCategory(CategoryType.EXPENSE)
        assertNotNull(fallback3)
        assertEquals(foodId, fallback3!!.id)
    }
}
