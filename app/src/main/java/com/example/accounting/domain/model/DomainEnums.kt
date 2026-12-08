package com.example.accounting.domain.model

/**
 * A16：將領域列舉從 `data.local` 抽離至 `domain.model`，避免領域計算層反向相依於 Room 資料層。
 * `data.local` 保留同名 typealias 以維持既有資料層與介面層相容性。
 */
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
