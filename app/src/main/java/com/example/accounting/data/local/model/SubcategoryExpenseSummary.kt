package com.example.accounting.data.local.model

/**
 * 單一小分類（或某大分類中未指定小分類項目）的當月支出彙總結果。
 */
data class SubcategoryExpenseSummary(
    val categoryId: Long,
    val categoryName: String,
    val subcategoryId: Long,
    val subcategoryName: String,
    val iconKey: String,
    val colorHex: Long,
    val totalAmount: Long
)
