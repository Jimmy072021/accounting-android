package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 除權息／配息紀錄子表（Room v18）。
 *
 * - 外鍵 `holdingId` 關聯 [StockHoldingEntity.id]（`ON DELETE CASCADE`），刪除持股時自動清理配息明細。
 * - 外鍵 `depositAccountId` 關聯 [AccountEntity.id]（`ON DELETE SET NULL`）。
 * - 外鍵 `recoveryTransactionId` 關聯 [TransactionEntity.id]（`ON DELETE SET NULL`），
 *   記錄一鍵領息入帳自動建立之股利收入交易 ID。
 * - 所有金額皆採 `Long`（新台幣整數元），`netAmount = (grossAmount - remittanceFee - healthInsuranceFee).coerceAtLeast(0L)`。
 */
@Entity(
    tableName = "stock_dividends",
    foreignKeys = [
        ForeignKey(
            entity = StockHoldingEntity::class,
            parentColumns = ["id"],
            childColumns = ["holdingId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["depositAccountId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["recoveryTransactionId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["holdingId"]),
        Index(value = ["exDividendDate"]),
        Index(value = ["status"]),
        Index(value = ["depositAccountId"]),
        Index(value = ["recoveryTransactionId"])
    ]
)
data class StockDividendEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val holdingId: Long,
    val symbol: String,
    val exDividendDate: Long,
    val paymentDate: Long? = null,
    val sharesHeldAtExDate: Long,
    val dividendPerShare: Double,
    val grossAmount: Long,
    val remittanceFee: Long = 0L,
    val healthInsuranceFee: Long = 0L,
    val netAmount: Long,
    val status: String = STATUS_ESTIMATED,
    val isReinvested: Boolean = false,
    val reinvestedShares: Long? = null,
    val depositAccountId: Long? = null,
    val recoveryTransactionId: Long? = null,
    val note: String = ""
) {
    val isReceived: Boolean
        get() = status.equals(STATUS_RECEIVED, ignoreCase = true)

    companion object {
        const val STATUS_ESTIMATED = "ESTIMATED"
        const val STATUS_RECEIVED = "RECEIVED"
    }
}
