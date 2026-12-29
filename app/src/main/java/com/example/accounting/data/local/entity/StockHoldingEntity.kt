package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal

/**
 * D16：`shares` 與 `averageCost` 於 DB v16 起改以十進位 [BigDecimal]（SQLite TEXT）精確儲存，
 * 避免零股、美股小數股與定期定額反推均價因二進位 Double 精度損失產生 1 元誤差。
 */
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
    val shares: BigDecimal,           // 持有股數（精確十進位，支援零股與美股小數股）
    val averageCost: BigDecimal = BigDecimal.ZERO, // 平均買入成本（精確十進位，原幣別）
    val lastPrice: Double = 0.0,      // 最新現價（原幣別）
    val previousClose: Double = 0.0,  // 昨收價（原幣別）
    val currency: String = "TWD",     // TWD 或 USD
    val exchangeRateToTwd: Double = 1.0, // 換算台幣匯率（台股為 1.0）
    val marketValueAdjustmentTwd: Long = 0L, // 券商市值校準微調（台幣，對齊定期定額／零股分筆捨去差額）
    val pnlAdjustmentTwd: Long = 0L,  // 券商損益校準微調（台幣，對齊零股／定期定額分批計算差額）
    val lotSharesSpec: String = "",   // 分批零股股數明細（如 "4,4,4,4,5,5"，啟用時比照券商逐筆無條件捨去）
    val lastUpdatedAt: Long = 0L,     // 最後抓價時間戳
    val createdAt: Long = System.currentTimeMillis(),
    val custodianBank: String? = null, // 保管銀行名稱（如 中國信託、彰化銀行，用於跨行匯費提醒）
    val dividendFrequency: String? = null, // 配息頻率（ANNUAL / SEMIANNUAL / QUARTERLY / MONTHLY）
    val assetClassOverride: String? = null // 資產分類手動覆寫（null 採自動規則，或 "ETF" / "TW_STOCK"）
) {
    /** 兼容既有 Double 介面的便利次建構子（自動正規化 NaN/Infinity 為 0） */
    constructor(
        id: Long = 0L,
        symbol: String,
        resolvedSymbol: String,
        name: String,
        shares: Double,
        averageCost: Double = 0.0,
        lastPrice: Double = 0.0,
        previousClose: Double = 0.0,
        currency: String = "TWD",
        exchangeRateToTwd: Double = 1.0,
        marketValueAdjustmentTwd: Long = 0L,
        pnlAdjustmentTwd: Long = 0L,
        lotSharesSpec: String = "",
        lastUpdatedAt: Long = 0L,
        createdAt: Long = System.currentTimeMillis(),
        custodianBank: String? = null,
        dividendFrequency: String? = null,
        assetClassOverride: String? = null
    ) : this(
        id = id,
        symbol = symbol,
        resolvedSymbol = resolvedSymbol,
        name = name,
        shares = doubleToSafeDecimal(shares),
        averageCost = doubleToSafeDecimal(averageCost),
        lastPrice = lastPrice,
        previousClose = previousClose,
        currency = currency,
        exchangeRateToTwd = exchangeRateToTwd,
        marketValueAdjustmentTwd = marketValueAdjustmentTwd,
        pnlAdjustmentTwd = pnlAdjustmentTwd,
        lotSharesSpec = lotSharesSpec,
        lastUpdatedAt = lastUpdatedAt,
        createdAt = createdAt,
        custodianBank = custodianBank,
        dividendFrequency = dividendFrequency,
        assetClassOverride = assetClassOverride
    )

    val sharesDouble: Double
        get() = shares.toDouble()

    val averageCostDouble: Double
        get() = averageCost.toDouble()

    companion object {
        fun doubleToSafeDecimal(value: Double): BigDecimal {
            if (!value.isFinite() || value <= 0.0) return BigDecimal.ZERO
            return BigDecimal.valueOf(value).stripTrailingZeros()
        }
    }
}
