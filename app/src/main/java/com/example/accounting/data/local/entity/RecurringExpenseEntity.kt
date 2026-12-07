package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 固定開支 / 訂閱費設定（每月固定扣款項目）。
 *
 * - [billingDay] 為每月扣款日（1..31；若當月天數較少，會自動取當月最後一天）。
 * - [lastPostedYearMonth] 記錄最後一次已入帳的年月（例如 202612），確保同月不會重複扣款。
 * - 若綁定 [cardId]（簽帳金融卡或信用卡），入帳時會一併累計卡片消費或扣除信用額度。
 */
@Entity(
    tableName = "recurring_expenses",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = PaymentCardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["categoryId"]),
        Index(value = ["cardId"]),
        Index(value = ["isActive", "billingDay"])
    ]
)
data class RecurringExpenseEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val amount: Long,
    val billingDay: Int,
    val accountId: Long,
    val cardId: Long? = null,
    val categoryId: Long? = null,
    val note: String = "",
    val isActive: Boolean = true,
    val autoRecord: Boolean = true,
    val lastPostedYearMonth: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)
