package com.example.accounting.data.repository

import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.TransactionEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LegacyTransactionSyncTest {

    private val sampleTimestamp = DateAndCurrencyUtils.localDateToTimestamp(LocalDate.of(2026, 12, 8))
    private val expectedYearMonth = 202612
    private val now = 1_800_000_000_000L

    private val debitCard = PaymentCardEntity(
        id = 10L,
        name = "玉山簽帳金融卡",
        cardType = CardType.DEBIT,
        linkedAccountId = 2L
    )

    private val creditCard = PaymentCardEntity(
        id = 20L,
        name = "國泰 CUBE 卡",
        cardType = CardType.CREDIT,
        linkedAccountId = 99L,
        creditLimit = 100_000L
    )

    @Test
    fun `clean expense transaction needs no repair`() {
        val tx = TransactionEntity(
            id = 1L,
            type = TransactionType.EXPENSE,
            amount = 150L,
            accountId = 2L,
            categoryId = 1L,
            cardId = debitCard.id,
            timestamp = sampleTimestamp,
            yearMonth = expectedYearMonth,
            note = "午餐"
        )

        val repaired = normalizeLegacyTransaction(
            tx = tx,
            validAccountIds = setOf(1L, 2L, 99L),
            cardsById = mapOf(debitCard.id to debitCard, creditCard.id to creditCard),
            now = now
        )

        assertNull(repaired)
    }

    @Test
    fun `legacy expense with mismatched debit card linkedAccountId is reassigned`() {
        val tx = TransactionEntity(
            id = 2L,
            type = TransactionType.EXPENSE,
            amount = 500L,
            accountId = 1L, // 舊帳戶，卡片後來改綁定帳戶 2L
            toAccountId = 3L, // 舊版殘留欄位
            categoryId = 1L,
            cardId = debitCard.id,
            timestamp = sampleTimestamp,
            yearMonth = 202611 // 舊版異常月份
        )

        val repaired = normalizeLegacyTransaction(
            tx = tx,
            validAccountIds = setOf(1L, 2L, 3L, 99L),
            cardsById = mapOf(debitCard.id to debitCard),
            now = now
        )

        assertNotNull(repaired)
        assertEquals(2L, repaired!!.accountId)
        assertNull(repaired.toAccountId)
        assertEquals(expectedYearMonth, repaired.yearMonth)
        assertEquals(now, repaired.updatedAt)
    }

    @Test
    fun `legacy transfer with leftover discount cardId and categoryId is cleaned`() {
        val tx = TransactionEntity(
            id = 3L,
            type = TransactionType.TRANSFER,
            amount = 3000L,
            accountId = 1L,
            toAccountId = 2L,
            categoryId = 5L,
            subcategoryId = 7L,
            cardId = creditCard.id,
            timestamp = sampleTimestamp,
            yearMonth = expectedYearMonth,
            isRewardEligible = false,
            discountAmount = 100L,
            discountLabel = "LINE POINTS"
        )

        val repaired = normalizeLegacyTransaction(
            tx = tx,
            validAccountIds = setOf(1L, 2L, 99L),
            cardsById = mapOf(creditCard.id to creditCard),
            now = now
        )

        assertNotNull(repaired)
        assertNull(repaired!!.cardId)
        assertNull(repaired.categoryId)
        assertNull(repaired.subcategoryId)
        assertEquals(0L, repaired.discountAmount)
        assertEquals("", repaired.discountLabel)
        assertTrue(repaired.isRewardEligible)
    }

    @Test
    fun `legacy expense pointing to deleted card clears stale cardId`() {
        val tx = TransactionEntity(
            id = 4L,
            type = TransactionType.EXPENSE,
            amount = 200L,
            accountId = 1L,
            categoryId = 1L,
            cardId = 999L,
            timestamp = sampleTimestamp,
            yearMonth = expectedYearMonth,
            isRewardEligible = false
        )

        val repaired = normalizeLegacyTransaction(
            tx = tx,
            validAccountIds = setOf(1L, 2L),
            cardsById = emptyMap(),
            now = now
        )

        assertNotNull(repaired)
        assertNull(repaired!!.cardId)
        assertTrue(repaired.isRewardEligible)
    }
}
