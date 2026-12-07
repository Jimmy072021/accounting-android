package com.example.accounting.data.local

import androidx.room.TypeConverter

enum class AccountType(val displayName: String) {
    CASH("現金"),
    POST_OFFICE("郵局"),
    BANK("銀行"),
    E_WALLET("電子支付"),
    CREDIT_CARD("信用卡"),
    OTHER("其他");

    companion object {
        val regularTypes: List<AccountType> = listOf(CASH, POST_OFFICE, BANK, E_WALLET, OTHER)
    }
}

enum class CardType(val displayName: String) {
    DEBIT("簽帳金融卡"),
    CREDIT("信用卡")
}

enum class CardRewardType(val displayName: String) {
    NONE("無回饋"),
    CASHBACK("現金回饋"),
    POINTS("點數回饋")
}

enum class CardRewardCalcMode(val displayName: String) {
    PERCENTAGE("依百分比 (%)"),
    SPEND_PER_UNIT("滿額給點／元")
}

enum class CardRewardThresholdMode(val displayName: String) {
    FULL_WHEN_MET("達門檻全額計"),
    EXCESS_ONLY("僅超過部分計")
}

enum class CardRewardBasis(val displayName: String) {
    PER_TRANSACTION("單筆計算"),
    MONTHLY_TOTAL("整月計算")
}

enum class CardRewardRounding(val displayName: String) {
    ROUND("四捨五入"),
    FLOOR("無條件捨去")
}

enum class CategoryType(val displayName: String) {
    EXPENSE("支出"),
    INCOME("收入")
}

enum class TransactionType(val displayName: String) {
    EXPENSE("支出"),
    INCOME("收入"),
    TRANSFER("轉帳")
}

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
}
