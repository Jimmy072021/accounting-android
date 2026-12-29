package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 交易拆分與代墊明細（v17）：
 * 一筆母交易（`EXPENSE`）可拆分為多筆子分類或代墊項目。
 * - `parentTransactionId` 綁定母筆交易，刪除母筆時 `ON DELETE CASCADE` 自動清除。
 * - `isReimbursable = true` 代表應收代墊款，預設排除於個人消費圓餅圖與月度支出統計，
 *   但母筆仍計入帳戶餘額與刷卡回饋。
 * - `isSettled = true` 代表已結清，若一鍵產生入帳沖銷交易，則於 `settlementTransactionId` 留存關聯。
 */
@Entity(
    tableName = "transaction_splits",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentTransactionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = SubcategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["subcategoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["settlementTransactionId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["parentTransactionId"]),
        Index(value = ["categoryId"]),
        Index(value = ["subcategoryId"]),
        Index(value = ["settlementTransactionId"]),
        Index(value = ["isReimbursable", "isSettled"])
    ]
)
data class TransactionSplitEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val parentTransactionId: Long,
    val categoryId: Long? = null,
    val subcategoryId: Long? = null,
    val amount: Long,
    val note: String = "",
    val isReimbursable: Boolean = false,
    val counterpartyName: String? = null,
    val isSettled: Boolean = false,
    val settledAt: Long? = null,
    val settlementTransactionId: Long? = null,
    val sortOrder: Int = 0
)
