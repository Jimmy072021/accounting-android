package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.accounting.data.local.CardRewardBasis
import com.example.accounting.data.local.CardRewardCalcMode
import com.example.accounting.data.local.CardRewardRounding
import com.example.accounting.data.local.CardRewardThresholdMode
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.CardType

@Entity(
    tableName = "payment_cards",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["linkedAccountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["linkedAccountId"])
    ]
)
data class PaymentCardEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val cardType: CardType = CardType.DEBIT,
    val bankCode: String? = null,
    val lastFourDigits: String = "",
    val linkedAccountId: Long,
    val creditLimit: Long = 0L,
    val colorHex: Long = 0xFF7B92A4,
    val rewardType: CardRewardType = CardRewardType.NONE,
    val rewardRatePercent: Double = 0.0,
    val rewardName: String = "",
    val rewardCalcMode: CardRewardCalcMode = CardRewardCalcMode.PERCENTAGE,
    val rewardSpendUnit: Long = 0L,
    val rewardUnitsPerSpend: Double = 1.0,
    val rewardMinTxAmount: Long = 0L,
    val rewardMinMonthlySpend: Long = 0L,
    val rewardThresholdMode: CardRewardThresholdMode = CardRewardThresholdMode.FULL_WHEN_MET,
    val rewardBasis: CardRewardBasis = CardRewardBasis.MONTHLY_TOTAL,
    val rewardRounding: CardRewardRounding = CardRewardRounding.ROUND,
    val createdAt: Long = System.currentTimeMillis()
)
