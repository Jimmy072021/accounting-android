package com.example.accounting.domain.calculator

import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate

/**
 * F3：台股證交稅減免有效期間規則。
 *
 * - [effectiveFrom]：生效起始日（含當日）
 * - [effectiveUntil]：生效截止日（含當日）；若為 `null` 代表無明文截止日
 * - [taxRate]：有效期間適用之證交稅率（停徵為 `BigDecimal.ZERO`）
 */
data class TaxExemptionWindow(
    val id: String,
    val label: String,
    val effectiveFrom: LocalDate,
    val effectiveUntil: LocalDate?,
    val taxRate: BigDecimal = BigDecimal.ZERO
) {
    fun isActiveOn(date: LocalDate): Boolean {
        if (date.isBefore(effectiveFrom)) return false
        if (effectiveUntil != null && date.isAfter(effectiveUntil)) return false
        return true
    }
}

/**
 * F3：資料驅動的台股證券交易稅規則組（支援生效日期、被動式／主動式債券 ETF、槓桿／反向 ETF 排除與遠端熱更新）。
 */
data class TaiwanStockTaxRuleSet(
    val schemaVersion: Int,
    val updatedAt: String,
    val updatedLabel: String,
    val isFromRemote: Boolean,
    val standardStockTaxRate: BigDecimal,
    val reducedSecurityTaxRate: BigDecimal,
    val passiveBondEtfExemption: TaxExemptionWindow,
    val activeBondEtfExemption: TaxExemptionWindow? = null,
    val passiveBondEtfSuffixes: Set<String> = setOf("B"),
    val activeBondEtfSuffixes: Set<String> = setOf("D"),
    val leveragedOrInverseSuffixes: Set<String> = setOf("L", "R"),
    val passiveBondEtfSymbols: Set<String> = emptySet(),
    val activeBondEtfSymbols: Set<String> = emptySet(),
    val taxableOverrideSymbols: Set<String> = emptySet(),
    val legalNotes: List<String> = emptyList()
)

object TaiwanStockTaxRules {

    const val MAX_RULES_JSON_BYTES = 256 * 1024
    private const val MAX_SYMBOL_SET_SIZE = 2_000
    private val MAX_TAX_RATE_BD = BigDecimal("0.05")
    private val SAFE_SYMBOL_REGEX = Regex("^[0-9A-Z]{2,12}$")

    val STANDARD_STOCK_TAX_RATE_BD: BigDecimal = BigDecimal("0.003")
    val REDUCED_SECURITY_TAX_RATE_BD: BigDecimal = BigDecimal("0.001")

    /**
     * 內建預設台股證交稅規則（依中華民國《證券交易稅條例》現行法定稅率與已公告期限）：
     * - 一般個股：0.3%
     * - ETF／ETN／TDR：0.1%
     * - 被動式債券 ETF（代碼 `00*B`，排除槓桿／反向 `L`/`R` 與顯式應稅清單）：依現行條例停徵至 2026-12-31；
     *   若立法院三讀通過延長至 2036-12-31 並納入主動式債券 ETF（`00*D`），可透過具 SHA-256 驗證之遠端規則檔即時更新，無需等待發版。
     * - 槓桿型與反向型債券 ETF（例如 `00680L`、`00681R`、`00688L`、`00689R`）：一律課徵 0.1%，不適用停徵。
     */
    val BUILT_IN_RULE_SET: TaiwanStockTaxRuleSet = TaiwanStockTaxRuleSet(
        schemaVersion = 1,
        updatedAt = "2026-12-09",
        updatedLabel = "內建台股證交稅規則（含生效日與債券／槓桿反向 ETF 區分）",
        isFromRemote = false,
        standardStockTaxRate = STANDARD_STOCK_TAX_RATE_BD,
        reducedSecurityTaxRate = REDUCED_SECURITY_TAX_RATE_BD,
        passiveBondEtfExemption = TaxExemptionWindow(
            id = "tw_passive_bond_etf_exemption",
            label = "被動式債券 ETF 停徵證交稅（現行法定期間至 2026-12-31）",
            effectiveFrom = LocalDate.of(2017, 1, 1),
            effectiveUntil = LocalDate.of(2026, 12, 31),
            taxRate = BigDecimal.ZERO
        ),
        activeBondEtfExemption = null,
        passiveBondEtfSuffixes = setOf("B"),
        activeBondEtfSuffixes = setOf("D"),
        leveragedOrInverseSuffixes = setOf("L", "R"),
        passiveBondEtfSymbols = emptySet(),
        activeBondEtfSymbols = emptySet(),
        taxableOverrideSymbols = setOf(
            "00680L", // 元大美債20正2
            "00681R", // 元大美債20反1
            "00688L", // 國泰20年美債正2
            "00689R"  // 國泰20年美債反1
        ),
        legalNotes = listOf(
            "一般上市櫃股票賣出證交稅 0.3%，ETF／ETN／TDR 為 0.1%。",
            "被動式債券 ETF 現行停徵證交稅至 2026-12-31；槓桿型（L）與反向型（R）債券 ETF 不適用停徵，維持 0.1%。",
            "主動式債券 ETF（D 結尾）與免稅期限延長以主管機關三讀公告為準，可由 SHA-256 驗證之規則檔更新。"
        )
    )

    private val _activeRuleSet = MutableStateFlow(BUILT_IN_RULE_SET)
    val activeRuleSet: StateFlow<TaiwanStockTaxRuleSet> = _activeRuleSet.asStateFlow()

    fun todayTaipei(): LocalDate = DateAndCurrencyUtils.currentDate()

    fun applyRuleSet(ruleSet: TaiwanStockTaxRuleSet) {
        _activeRuleSet.value = ruleSet
    }

    fun resetToBuiltIn() {
        _activeRuleSet.value = BUILT_IN_RULE_SET
    }

    internal fun normalizeBaseSymbol(symbol: String): String =
        symbol.trim().uppercase().substringBefore(".")

    fun isTaiwanEtf(symbol: String): Boolean {
        val base = normalizeBaseSymbol(symbol)
        return base.startsWith("00") && base.length >= 4
    }

    fun isTaiwanEtn(symbol: String): Boolean {
        val base = normalizeBaseSymbol(symbol)
        return base.startsWith("02") && base.length >= 5 && base.all { it.isDigit() }
    }

    fun isTaiwanTdr(symbol: String): Boolean {
        val base = normalizeBaseSymbol(symbol)
        return base.startsWith("91") && base.length in 4..6 && base.all { it.isDigit() }
    }

    fun isTaiwanReducedTaxSecurity(symbol: String): Boolean =
        isTaiwanEtf(symbol) || isTaiwanEtn(symbol) || isTaiwanTdr(symbol)

    fun isLeveragedOrInverseEtf(
        symbol: String,
        ruleSet: TaiwanStockTaxRuleSet = _activeRuleSet.value
    ): Boolean {
        val base = normalizeBaseSymbol(symbol)
        if (base in ruleSet.taxableOverrideSymbols) return true
        return isTaiwanEtf(base) && ruleSet.leveragedOrInverseSuffixes.any { suffix ->
            suffix.isNotEmpty() && base.endsWith(suffix)
        }
    }

    fun isActiveBondEtf(
        symbol: String,
        ruleSet: TaiwanStockTaxRuleSet = _activeRuleSet.value
    ): Boolean {
        val base = normalizeBaseSymbol(symbol)
        if (base in ruleSet.taxableOverrideSymbols) return false
        if (base in ruleSet.activeBondEtfSymbols) return true
        return isTaiwanEtf(base) && ruleSet.activeBondEtfSuffixes.any { suffix ->
            suffix.isNotEmpty() && base.endsWith(suffix)
        }
    }

    fun isPassiveBondEtf(
        symbol: String,
        ruleSet: TaiwanStockTaxRuleSet = _activeRuleSet.value
    ): Boolean {
        val base = normalizeBaseSymbol(symbol)
        if (base in ruleSet.taxableOverrideSymbols) return false
        if (isLeveragedOrInverseEtf(base, ruleSet)) return false
        if (base in ruleSet.passiveBondEtfSymbols) return true
        return isTaiwanEtf(base) && ruleSet.passiveBondEtfSuffixes.any { suffix ->
            suffix.isNotEmpty() && base.endsWith(suffix)
        }
    }

    /**
     * 判斷該檔標的在指定日期 [asOfDate] 是否享有債券 ETF 證交稅停徵（0%）。
     */
    fun isBondEtfTaxExempt(
        symbol: String,
        asOfDate: LocalDate = todayTaipei(),
        ruleSet: TaiwanStockTaxRuleSet = _activeRuleSet.value
    ): Boolean = resolveTaxRate(symbol, asOfDate, ruleSet).compareTo(BigDecimal.ZERO) == 0

    /**
     * 依現行啟用規則組與指定日期 [asOfDate] 解析台股賣出證券交易稅率：
     * 1. 非 ETF／ETN／TDR → 一般個股稅率（預設 0.3%）
     * 2. 顯式應稅清單或槓桿／反向 ETF（L／R）→ 優惠稅率（0.1%，絕不免稅）
     * 3. 主動式債券 ETF → 若已啟用主動式債券免稅視窗且在生效日區間內，套用該視窗稅率（0%），否則 0.1%
     * 4. 被動式債券 ETF → 若在停徵生效日區間內，套用停徵稅率（0%），屆期未延長則自動恢復 0.1%
     * 5. 其餘一般 ETF／ETN／TDR → 0.1%
     */
    fun resolveTaxRate(
        symbol: String,
        asOfDate: LocalDate = todayTaipei(),
        ruleSet: TaiwanStockTaxRuleSet = _activeRuleSet.value
    ): BigDecimal {
        val base = normalizeBaseSymbol(symbol)
        if (!isTaiwanReducedTaxSecurity(base)) {
            return ruleSet.standardStockTaxRate
        }
        if (base in ruleSet.taxableOverrideSymbols) {
            return ruleSet.reducedSecurityTaxRate
        }
        if (isLeveragedOrInverseEtf(base, ruleSet)) {
            return ruleSet.reducedSecurityTaxRate
        }
        if (isActiveBondEtf(base, ruleSet)) {
            val activeWindow = ruleSet.activeBondEtfExemption
            return if (activeWindow != null && activeWindow.isActiveOn(asOfDate)) {
                activeWindow.taxRate
            } else {
                ruleSet.reducedSecurityTaxRate
            }
        }
        if (isPassiveBondEtf(base, ruleSet)) {
            return if (ruleSet.passiveBondEtfExemption.isActiveOn(asOfDate)) {
                ruleSet.passiveBondEtfExemption.taxRate
            } else {
                ruleSet.reducedSecurityTaxRate
            }
        }
        return ruleSet.reducedSecurityTaxRate
    }

    /**
     * 解析並驗證遠端或本機快取之 `stock_tax_rules.json`。
     */
    fun parseRuleSetJson(
        rawJson: String,
        isFromRemote: Boolean
    ): Result<TaiwanStockTaxRuleSet> = runCatchingCancellable {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_RULES_JSON_BYTES) {
            "台股稅率規則檔超過 256 KB 安全上限"
        }
        val root = JSONObject(rawJson)
        val schemaVersion = root.optInt("schemaVersion", 1)
        require(schemaVersion >= 1) { "不支援的稅率規則檔版本：$schemaVersion" }

        val updatedAt = root.optString("updatedAt").trim().ifBlank { "未知日期" }
        val updatedLabel = root.optString("updatedLabel").trim().ifBlank {
            if (isFromRemote) "雲端同步台股稅率規則" else BUILT_IN_RULE_SET.updatedLabel
        }

        val standardRate = parseBoundedRate(
            root.opt("standardStockTaxRate"),
            fallback = STANDARD_STOCK_TAX_RATE_BD,
            fieldName = "standardStockTaxRate"
        )
        val reducedRate = parseBoundedRate(
            root.opt("reducedSecurityTaxRate"),
            fallback = REDUCED_SECURITY_TAX_RATE_BD,
            fieldName = "reducedSecurityTaxRate"
        )

        val passiveObj = root.optJSONObject("passiveBondEtfExemption")
            ?: throw IllegalArgumentException("缺少 passiveBondEtfExemption 欄位")
        val passiveWindow = parseExemptionWindow(
            obj = passiveObj,
            defaultId = "tw_passive_bond_etf_exemption",
            defaultLabel = "被動式債券 ETF 停徵證交稅"
        )

        val activeWindow = root.optJSONObject("activeBondEtfExemption")?.let { obj ->
            if (obj.optBoolean("enabled", true)) {
                parseExemptionWindow(
                    obj = obj,
                    defaultId = "tw_active_bond_etf_exemption",
                    defaultLabel = "主動式債券 ETF 停徵證交稅"
                )
            } else {
                null
            }
        }

        val passiveSuffixes = parseUpperStringSet(
            root.optJSONArray("passiveBondEtfSuffixes"),
            fallback = setOf("B"),
            allowEmpty = true
        )
        val activeSuffixes = parseUpperStringSet(
            root.optJSONArray("activeBondEtfSuffixes"),
            fallback = setOf("D"),
            allowEmpty = true
        )
        val leveragedSuffixes = parseUpperStringSet(
            root.optJSONArray("leveragedOrInverseSuffixes"),
            fallback = setOf("L", "R"),
            allowEmpty = false
        )
        val passiveSymbols = parseSymbolSet(root.optJSONArray("passiveBondEtfSymbols"))
        val activeSymbols = parseSymbolSet(root.optJSONArray("activeBondEtfSymbols"))
        val taxableOverrides = parseSymbolSet(root.optJSONArray("taxableOverrideSymbols"))

        val notesArray = root.optJSONArray("legalNotes")
        val notes = buildList {
            if (notesArray != null) {
                for (i in 0 until notesArray.length().coerceAtMost(30)) {
                    val text = notesArray.optString(i).trim()
                    if (text.isNotEmpty()) add(text)
                }
            }
        }

        TaiwanStockTaxRuleSet(
            schemaVersion = schemaVersion,
            updatedAt = updatedAt,
            updatedLabel = updatedLabel,
            isFromRemote = isFromRemote,
            standardStockTaxRate = standardRate,
            reducedSecurityTaxRate = reducedRate,
            passiveBondEtfExemption = passiveWindow,
            activeBondEtfExemption = activeWindow,
            passiveBondEtfSuffixes = passiveSuffixes,
            activeBondEtfSuffixes = activeSuffixes,
            leveragedOrInverseSuffixes = leveragedSuffixes,
            passiveBondEtfSymbols = passiveSymbols,
            activeBondEtfSymbols = activeSymbols,
            taxableOverrideSymbols = taxableOverrides,
            legalNotes = notes
        )
    }

    private fun parseBoundedRate(raw: Any?, fallback: BigDecimal, fieldName: String): BigDecimal {
        if (raw == null || raw === JSONObject.NULL) return fallback
        val bd = when (raw) {
            is Number -> BigDecimal(raw.toString())
            is String -> raw.trim().toBigDecimalOrNull()
                ?: throw IllegalArgumentException("$fieldName 稅率格式錯誤")
            else -> throw IllegalArgumentException("$fieldName 稅率型別錯誤")
        }
        require(bd >= BigDecimal.ZERO && bd <= MAX_TAX_RATE_BD) {
            "$fieldName 稅率超出合理區間（0 ~ 5%）"
        }
        return bd
    }

    private fun parseExemptionWindow(
        obj: JSONObject,
        defaultId: String,
        defaultLabel: String
    ): TaxExemptionWindow {
        val fromStr = obj.optString("effectiveFrom").trim()
        require(fromStr.isNotEmpty()) { "稅率生效起始日 effectiveFrom 不可為空" }
        val effectiveFrom = LocalDate.parse(fromStr)

        val untilRaw = obj.opt("effectiveUntil")
        val effectiveUntil = if (untilRaw == null || untilRaw === JSONObject.NULL) {
            null
        } else {
            val s = untilRaw.toString().trim()
            if (s.isEmpty()) null else LocalDate.parse(s)
        }
        if (effectiveUntil != null) {
            require(!effectiveUntil.isBefore(effectiveFrom)) {
                "稅率截止日 effectiveUntil 不可早於 effectiveFrom"
            }
        }
        val taxRate = parseBoundedRate(
            obj.opt("taxRate"),
            fallback = BigDecimal.ZERO,
            fieldName = "taxRate"
        )
        return TaxExemptionWindow(
            id = obj.optString("id").trim().ifBlank { defaultId },
            label = obj.optString("label").trim().ifBlank { defaultLabel },
            effectiveFrom = effectiveFrom,
            effectiveUntil = effectiveUntil,
            taxRate = taxRate
        )
    }

    private fun parseUpperStringSet(
        arr: JSONArray?,
        fallback: Set<String>,
        allowEmpty: Boolean
    ): Set<String> {
        if (arr == null) return fallback
        val result = linkedSetOf<String>()
        for (i in 0 until arr.length().coerceAtMost(32)) {
            val item = arr.optString(i).trim().uppercase()
            if (item.isNotEmpty() && item.length <= 4 && item.all { it.isLetterOrDigit() }) {
                result.add(item)
            }
        }
        return if (result.isEmpty() && !allowEmpty) fallback else result
    }

    private fun parseSymbolSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        val result = linkedSetOf<String>()
        for (i in 0 until arr.length().coerceAtMost(MAX_SYMBOL_SET_SIZE)) {
            val sym = normalizeBaseSymbol(arr.optString(i))
            if (SAFE_SYMBOL_REGEX.matches(sym)) {
                result.add(sym)
            }
        }
        return result
    }
}
