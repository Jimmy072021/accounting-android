package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.accounting.data.local.CardRewardType

/**
 * 使用者在「回饋」專區手動新增或調整的回饋紀錄（例如原有餘額、活動加碼、首刷禮或點數核銷）。
 * amount > 0 表示增加回饋；amount < 0 表示扣減調整。
 */
@Entity(
    tableName = "manual_rewards",
    indices = [
        Index(value = ["yearMonth"]),
        Index(value = ["timestamp"])
    ]
)
data class ManualRewardEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val rewardType: CardRewardType = CardRewardType.POINTS,
    val rewardName: String = "",
    val amount: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val yearMonth: Int,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val effectiveRewardLabel: String
        get() = rewardName.trim().ifBlank {
            when (rewardType) {
                CardRewardType.CASHBACK -> "現金回饋"
                CardRewardType.POINTS -> "點數"
                CardRewardType.NONE -> ""
            }
        }
}
