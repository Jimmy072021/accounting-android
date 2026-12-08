package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "stock_holdings",
    indices = [Index(value = ["symbol"])]
)
data class StockHoldingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val symbol: String,               // 使用者輸入代碼（如 2330、0050、AAPL）
    val resolvedSymbol: String,       // 實際報價代碼（如 2330.TW、6488.TWO、AAPL）
    val name: String,                 // 股票名稱（如 台積電、元大台灣50）
    val shares: Double,               // 持有股數（支援零股與美股小數股）
    val averageCost: Double = 0.0,    // 平均買入成本（原幣別，選填）
    val lastPrice: Double = 0.0,      // 最新現價（原幣別）
    val previousClose: Double = 0.0,  // 昨收價（原幣別）
    val currency: String = "TWD",     // TWD 或 USD
    val exchangeRateToTwd: Double = 1.0, // 換算台幣匯率（台股為 1.0）
    val marketValueAdjustmentTwd: Long = 0L, // 券商市值校準微調（台幣，對齊定期定額／零股分筆捨去差額）
    val pnlAdjustmentTwd: Long = 0L,  // 券商損益校準微調（台幣，對齊零股／定期定額分批計算差額）
    val lotSharesSpec: String = "",   // 分批零股股數明細（如 "4,4,4,4,5,5"，啟用時比照券商逐筆無條件捨去）
    val lastUpdatedAt: Long = 0L,     // 最後抓價時間戳
    val createdAt: Long = System.currentTimeMillis()
)
