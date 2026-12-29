package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

enum class DividendFrequency(
    val storageKey: String,
    val label: String
) {
    ANNUAL("ANNUAL", "年配"),
    SEMIANNUAL("SEMIANNUAL", "半年配"),
    QUARTERLY("QUARTERLY", "季配"),
    MONTHLY("MONTHLY", "月配");

    companion object {
        fun fromStorageKey(key: String?): DividendFrequency? =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) }
    }
}

data class AnnualDividendSummary(
    val year: Int,
    val receivedCount: Int = 0,
    val receivedGrossTwd: Long = 0L,
    val receivedRemittanceFeeTwd: Long = 0L,
    val receivedHealthInsuranceFeeTwd: Long = 0L,
    val receivedNetTwd: Long = 0L,
    val estimatedCount: Int = 0,
    val estimatedNetTwd: Long = 0L
) {
    val totalFeesTwd: Long
        get() = receivedRemittanceFeeTwd + receivedHealthInsuranceFeeTwd
}

enum class DividendReminderKind {
    EX_DIVIDEND_TOMORROW,
    EX_DIVIDEND_TODAY,
    PAYMENT_TODAY
}

data class StockDividendReminderItem(
    val dividend: StockDividendEntity,
    val kind: DividendReminderKind,
    val custodianBank: String? = null
)

/**
 * 除權息／配息試算引擎：
 * - 稅前股利總額採 BigDecimal 無條件捨去至新台幣整數元（對齊台灣股利發放慣例）。
 * - 支援跨行匯費判斷（保管銀行與入帳帳戶不同行時預設提示 NT$10）與二代健保 2.11% 快捷試算（單筆 ≥ NT$20,000）。
 * - 全程使用 Long 整數元，避免浮點誤差。
 */
object StockDividendCalculator {

    const val DEFAULT_CROSS_BANK_REMITTANCE_FEE_TWD = 10L
    const val HEALTH_INSURANCE_THRESHOLD_TWD = 20_000L
    private val HEALTH_INSURANCE_RATE_BD = BigDecimal("0.0211")

    fun estimateGrossDividendTwd(
        sharesHeldAtExDate: Long,
        dividendPerShare: Double
    ): Long {
        if (sharesHeldAtExDate <= 0L || !dividendPerShare.isFinite() || dividendPerShare <= 0.0) {
            return 0L
        }
        return BigDecimal.valueOf(sharesHeldAtExDate)
            .multiply(BigDecimal.valueOf(dividendPerShare))
            .setScale(0, RoundingMode.FLOOR)
            .toLong()
            .coerceAtLeast(0L)
    }

    /**
     * 台灣單筆股利給付達 NT$20,000（含）以上時，依現行費率 2.11% 估算二代健保補充保費。
     */
    fun estimateHealthInsuranceFeeTwd(grossAmountTwd: Long): Long {
        if (grossAmountTwd < HEALTH_INSURANCE_THRESHOLD_TWD) return 0L
        return BigDecimal.valueOf(grossAmountTwd)
            .multiply(HEALTH_INSURANCE_RATE_BD)
            .setScale(0, RoundingMode.FLOOR)
            .toLong()
            .coerceAtLeast(0L)
    }

    /**
     * 依持股「保管銀行」與入帳帳戶名稱推估跨行匯費：
     * - 未設定保管銀行或無指定入帳帳戶：預設 0 元。
     * - 保管銀行名稱與入帳帳戶名稱／銀行別吻合（如「中國信託」對應「中信」或「中國信託商業銀行」）：0 元。
     * - 明確不同銀行：建議跨行匯費 NT$10。
     */
    fun suggestRemittanceFeeTwd(
        custodianBank: String?,
        depositAccountName: String?,
        depositBankCode: String? = null
    ): Long {
        val custodian = custodianBank?.trim().orEmpty()
        val accountName = depositAccountName?.trim().orEmpty()
        if (custodian.isEmpty() || accountName.isEmpty()) return 0L
        val normalizedCustodian = normalizeBankToken(custodian)
        val normalizedAccount = normalizeBankToken(accountName)
        if (normalizedCustodian.isEmpty() || normalizedAccount.isEmpty()) return 0L
        if (
            normalizedAccount.contains(normalizedCustodian, ignoreCase = true) ||
            normalizedCustodian.contains(normalizedAccount, ignoreCase = true)
        ) {
            return 0L
        }
        if (!depositBankCode.isNullOrBlank() && custodian.contains(depositBankCode.trim())) {
            return 0L
        }
        return DEFAULT_CROSS_BANK_REMITTANCE_FEE_TWD
    }

    fun calculateNetDividendTwd(
        grossAmountTwd: Long,
        remittanceFeeTwd: Long = 0L,
        healthInsuranceFeeTwd: Long = 0L
    ): Long {
        val safeGross = grossAmountTwd.coerceAtLeast(0L)
        val safeRemittance = remittanceFeeTwd.coerceAtLeast(0L)
        val safeNhi = healthInsuranceFeeTwd.coerceAtLeast(0L)
        return (safeGross - safeRemittance - safeNhi).coerceAtLeast(0L)
    }

    /**
     * 依持股 ID 彙總所有「已入帳（RECEIVED）」配息的實領淨額，供 [StockValuationCalculator] 計算含息總報酬率。
     */
    fun sumReceivedNetDividendsByHolding(
        dividends: List<StockDividendEntity>
    ): Map<Long, Long> {
        val totals = LinkedHashMap<Long, Long>()
        dividends.forEach { div ->
            if (!div.isReceived) return@forEach
            val net = div.netAmount.coerceAtLeast(0L)
            if (net > 0L) {
                totals[div.holdingId] = (totals[div.holdingId] ?: 0L) + net
            }
        }
        return totals
    }

    /**
     * 彙總指定年度的已入帳實領股利（含跨行匯費／二代健保合計）與預估未入帳股利。
     */
    fun summarizeAnnualDividends(
        dividends: List<StockDividendEntity>,
        year: Int = DateAndCurrencyUtils.currentDate().year
    ): AnnualDividendSummary {
        var receivedCount = 0
        var receivedGross = 0L
        var receivedRemittance = 0L
        var receivedNhi = 0L
        var receivedNet = 0L
        var estimatedCount = 0
        var estimatedNet = 0L

        dividends.forEach { div ->
            val effectiveDate = DateAndCurrencyUtils.timestampToLocalDate(
                div.paymentDate ?: div.exDividendDate
            )
            if (effectiveDate.year != year) return@forEach
            if (div.isReceived) {
                receivedCount++
                receivedGross += div.grossAmount.coerceAtLeast(0L)
                receivedRemittance += div.remittanceFee.coerceAtLeast(0L)
                receivedNhi += div.healthInsuranceFee.coerceAtLeast(0L)
                receivedNet += div.netAmount.coerceAtLeast(0L)
            } else {
                estimatedCount++
                estimatedNet += div.netAmount.coerceAtLeast(0L)
            }
        }

        return AnnualDividendSummary(
            year = year,
            receivedCount = receivedCount,
            receivedGrossTwd = receivedGross,
            receivedRemittanceFeeTwd = receivedRemittance,
            receivedHealthInsuranceFeeTwd = receivedNhi,
            receivedNetTwd = receivedNet,
            estimatedCount = estimatedCount,
            estimatedNetTwd = estimatedNet
        )
    }

    /**
     * 找出需要提醒的除息（明日／今日）或發放（今日）未入帳配息清單。
     */
    fun findUpcomingReminders(
        dividends: List<StockDividendEntity>,
        custodianByHoldingId: Map<Long, String?> = emptyMap(),
        today: LocalDate = DateAndCurrencyUtils.currentDate()
    ): List<StockDividendReminderItem> {
        val tomorrow = today.plusDays(1)
        val result = mutableListOf<StockDividendReminderItem>()
        dividends.forEach { div ->
            if (div.isReceived) return@forEach
            val exDate = DateAndCurrencyUtils.timestampToLocalDate(div.exDividendDate)
            val payDate = div.paymentDate?.let { DateAndCurrencyUtils.timestampToLocalDate(it) }
            val kind = when {
                payDate != null && payDate == today -> DividendReminderKind.PAYMENT_TODAY
                exDate == today -> DividendReminderKind.EX_DIVIDEND_TODAY
                exDate == tomorrow -> DividendReminderKind.EX_DIVIDEND_TOMORROW
                else -> null
            }
            if (kind != null) {
                result.add(
                    StockDividendReminderItem(
                        dividend = div,
                        kind = kind,
                        custodianBank = custodianByHoldingId[div.holdingId]
                    )
                )
            }
        }
        return result.sortedWith(compareBy<StockDividendReminderItem> { it.kind.ordinal }.thenBy { it.dividend.exDividendDate })
    }

    /**
     * 股利再投入更新持股股數與加權平均成本（BigDecimal 精確計算）。
     * - `reinvestCostOriginal`：本次再投入實際投入金額（原幣別），預設可使用實領淨股利或使用者輸入之買進總價。
     */
    fun calculateReinvestedPosition(
        currentShares: BigDecimal,
        currentAverageCost: BigDecimal,
        reinvestedShares: Long,
        reinvestTotalCostOriginal: BigDecimal
    ): Pair<BigDecimal, BigDecimal> {
        val safeShares = currentShares.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ZERO
        val safeAvg = currentAverageCost.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ZERO
        if (reinvestedShares <= 0L) return safeShares to safeAvg

        val addedSharesBd = BigDecimal.valueOf(reinvestedShares)
        val newShares = safeShares.add(addedSharesBd).stripTrailingZeros()
        val addedCost = reinvestTotalCostOriginal.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ZERO
        val newAvgCost = if (safeAvg > BigDecimal.ZERO || addedCost > BigDecimal.ZERO) {
            val totalCost = safeShares.multiply(safeAvg).add(addedCost)
            totalCost.divide(newShares, 6, RoundingMode.HALF_UP).stripTrailingZeros()
        } else {
            BigDecimal.ZERO
        }
        return newShares to newAvgCost
    }

    private fun normalizeBankToken(raw: String): String {
        val trimmed = raw.trim()
            .replace("商業銀行", "")
            .replace("商銀", "")
            .replace("銀行", "")
            .replace("郵局", "中華郵政")
            .replace("帳戶", "")
            .replace(" ", "")
        return when {
            trimmed.contains("中信") -> "中國信託"
            trimmed.contains("國泰") -> "國泰世華"
            trimmed.contains("富邦") -> "台北富邦"
            trimmed.contains("台新") -> "台新"
            trimmed.contains("玉山") -> "玉山"
            trimmed.contains("永豐") -> "永豐"
            trimmed.contains("元大") -> "元大"
            trimmed.contains("華南") -> "華南"
            trimmed.contains("兆豐") -> "兆豐"
            trimmed.contains("一銀") || trimmed.contains("第一") -> "第一"
            trimmed.contains("彰銀") || trimmed.contains("彰化") -> "彰化"
            trimmed.contains("合庫") || trimmed.contains("合作金庫") -> "合作金庫"
            trimmed.contains("土銀") || trimmed.contains("土地") -> "土地"
            trimmed.contains("臺銀") || trimmed.contains("台銀") || trimmed.contains("台灣") || trimmed.contains("臺灣") -> "臺灣"
            trimmed.contains("中華郵政") -> "中華郵政"
            else -> trimmed
        }
    }
}
