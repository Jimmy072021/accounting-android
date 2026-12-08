package com.example.accounting.data.local

import androidx.room.TypeConverter
import java.math.BigDecimal

// A16：保留 data.local 同名 typealias 供資料層與既有呼叫端使用，本體已移至 domain.model
typealias AccountType = com.example.accounting.domain.model.AccountType
typealias CardType = com.example.accounting.domain.model.CardType
typealias CardRewardType = com.example.accounting.domain.model.CardRewardType
typealias CardRewardCalcMode = com.example.accounting.domain.model.CardRewardCalcMode
typealias CardRewardThresholdMode = com.example.accounting.domain.model.CardRewardThresholdMode
typealias CardRewardBasis = com.example.accounting.domain.model.CardRewardBasis
typealias CardRewardRounding = com.example.accounting.domain.model.CardRewardRounding
typealias CategoryType = com.example.accounting.domain.model.CategoryType
typealias TransactionType = com.example.accounting.domain.model.TransactionType

class Converters {
    @TypeConverter
    fun fromAccountType(value: AccountType): String = value.name

    @TypeConverter
    fun toAccountType(value: String): AccountType =
        AccountType.entries.firstOrNull { it.name == value } ?: AccountType.OTHER

    @TypeConverter
    fun fromCardType(value: CardType): String = value.name

    @TypeConverter
    fun toCardType(value: String): CardType =
        CardType.entries.firstOrNull { it.name == value } ?: CardType.DEBIT

    @TypeConverter
    fun fromCardRewardType(value: CardRewardType): String = value.name

    @TypeConverter
    fun toCardRewardType(value: String): CardRewardType =
        CardRewardType.entries.firstOrNull { it.name == value } ?: CardRewardType.NONE

    @TypeConverter
    fun fromCardRewardCalcMode(value: CardRewardCalcMode): String = value.name

    @TypeConverter
    fun toCardRewardCalcMode(value: String): CardRewardCalcMode =
        CardRewardCalcMode.entries.firstOrNull { it.name == value } ?: CardRewardCalcMode.PERCENTAGE

    @TypeConverter
    fun fromCardRewardThresholdMode(value: CardRewardThresholdMode): String = value.name

    @TypeConverter
    fun toCardRewardThresholdMode(value: String): CardRewardThresholdMode =
        CardRewardThresholdMode.entries.firstOrNull { it.name == value } ?: CardRewardThresholdMode.FULL_WHEN_MET

    @TypeConverter
    fun fromCardRewardBasis(value: CardRewardBasis): String = value.name

    @TypeConverter
    fun toCardRewardBasis(value: String): CardRewardBasis =
        CardRewardBasis.entries.firstOrNull { it.name == value } ?: CardRewardBasis.MONTHLY_TOTAL

    @TypeConverter
    fun fromCardRewardRounding(value: CardRewardRounding): String = value.name

    @TypeConverter
    fun toCardRewardRounding(value: String): CardRewardRounding =
        CardRewardRounding.entries.firstOrNull { it.name == value } ?: CardRewardRounding.ROUND

    @TypeConverter
    fun fromCategoryType(value: CategoryType): String = value.name

    @TypeConverter
    fun toCategoryType(value: String): CategoryType =
        CategoryType.entries.firstOrNull { it.name == value } ?: CategoryType.EXPENSE

    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType =
        TransactionType.entries.firstOrNull { it.name == value } ?: TransactionType.EXPENSE

    /** D16：以精確十進位純字串儲存股數與平均成本，避免 SQLite REAL 二進位浮點數誤差 */
    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String {
        if (value == null) return "0"
        return if (value.compareTo(BigDecimal.ZERO) == 0) {
            "0"
        } else {
            value.stripTrailingZeros().toPlainString()
        }
    }

    @TypeConverter
    fun toBigDecimal(raw: String?): BigDecimal {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return BigDecimal.ZERO
        return trimmed.toBigDecimalOrNull() ?: BigDecimal.ZERO
    }
}
