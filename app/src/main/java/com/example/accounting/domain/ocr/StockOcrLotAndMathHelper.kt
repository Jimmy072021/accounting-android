package com.example.accounting.domain.ocr

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

internal data class ParsedNumberBox(
    val box: OcrTextBox,
    val value: Double,
    val isPercent: Boolean,
    val hasDecimal: Boolean,
    val hasSign: Boolean,
    val hasComma: Boolean,
    val hasShareUnit: Boolean
)

internal data class MathInferredFields(
    val shares: Double? = null,
    val price: Double? = null,
    val marketValue: Long? = null,
    val totalCost: Long? = null,
    val pnl: Long? = null
)

/**
 * 股票截圖 OCR 的共用數值解析、金融數學推算與零股分批股數萃取輔助模組。
 */
internal object StockOcrLotAndMathHelper {

    private val LOT_SHARE_HEADER_KEYWORDS = listOf(
        "庫存股數", "持有股數", "剩餘股數", "成交股數", "可賣股數", "持股數", "股數", "數量"
    )

    private val SUMMARY_ROW_KEYWORDS = listOf(
        "合計", "總計", "小計", "總股數", "總庫存", "總市值", "總成本", "資產總覽", "庫存分析"
    )

    // 日期樣式（用於排除年份或偵測分批明細列）
    val DATE_REGEX = Regex("(?:20\\d{2}|1[01]\\d)[/.-](?:0?[1-9]|1[0-2])(?:[/.-](?:0?[1-9]|[12]\\d|3[01]))?")
    private val SHORT_DATE_REGEX = Regex("(?<!\\d)(?:0?[1-9]|1[0-2])/(?:0?[1-9]|[12]\\d|3[01])(?!\\d)")
    val TIME_REGEX = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$")
    private val SHARE_UNIT_REGEX = Regex("([0-9][0-9,]*(?:\\.\\d+)?)\\s*股")
    private val LABEL_SHARE_REGEX = Regex("(?:股數|數量|庫存|持股)\\s*[:：]?\\s*([0-9][0-9,]*(?:\\.\\d+)?)")

    fun inferFromMathRelations(numbers: List<ParsedNumberBox>): MathInferredFields {
        val positives = numbers.filter { it.value > 0.0 }
        var bestShares: Double? = null
        var bestPrice: Double? = null
        var bestMv: Long? = null
        var bestErrorRatio = Double.MAX_VALUE

        for (i in positives.indices) {
            for (j in positives.indices) {
                if (i == j) continue
                for (k in positives.indices) {
                    if (k == i || k == j) continue
                    val a = positives[i]
                    val b = positives[j]
                    val mv = positives[k]
                    if (mv.value < 10.0) continue
                    val product = a.value * b.value
                    val error = abs(product - mv.value)
                    val ratio = error / mv.value
                    if (ratio <= 0.025 && ratio < bestErrorRatio) {
                        // 判斷 a、b 哪個是股數（整數／無小數點較可能是股數，帶小數點較可能是股價）
                        val aLooksLikeShares = !a.hasDecimal && b.hasDecimal
                        val bLooksLikeShares = !b.hasDecimal && a.hasDecimal
                        bestShares = when {
                            aLooksLikeShares -> a.value
                            bLooksLikeShares -> b.value
                            a.value <= b.value -> a.value
                            else -> b.value
                        }
                        bestPrice = if (bestShares == a.value) b.value else a.value
                        bestMv = mv.value.roundToLong()
                        bestErrorRatio = ratio
                    }
                }
            }
        }

        // 若推得市值，再找 totalCost 與 pnl（marketValue - totalCost ≈ pnl）
        var bestCost: Long? = null
        var bestPnl: Long? = null
        if (bestMv != null) {
            val remaining = numbers.filter {
                abs(it.value - bestMv.toDouble()) > 0.5 &&
                    (bestShares == null || abs(it.value - bestShares) > 0.001) &&
                    (bestPrice == null || abs(it.value - bestPrice) > 0.001)
            }
            for (costCandidate in remaining) {
                if (costCandidate.value <= 0.0) continue
                for (pnlCandidate in remaining) {
                    if (pnlCandidate === costCandidate) continue
                    val expectedPnl = bestMv.toDouble() - costCandidate.value
                    val tolerance = max(30.0, bestMv.toDouble() * 0.015)
                    if (abs(expectedPnl - pnlCandidate.value) <= tolerance) {
                        bestCost = costCandidate.value.roundToLong()
                        bestPnl = pnlCandidate.value.roundToLong()
                        break
                    }
                }
                if (bestCost != null) break
            }
        }

        return MathInferredFields(
            shares = bestShares,
            price = bestPrice,
            marketValue = bestMv,
            totalCost = bestCost,
            pnl = bestPnl
        )
    }

    fun parseLotSharesDetail(
        rawBoxes: List<OcrTextBox>,
        expectedTotalShares: Double? = null
    ): StockLotOcrResult {
        val boxes = normalizeBoxes(rawBoxes)
        if (boxes.isEmpty()) {
            return StockLotOcrResult(
                lotShares = emptyList(),
                totalShares = 0.0,
                strategyUsed = "none",
                warnings = listOf("截圖中未辨識到任何文字")
            )
        }

        val medianHeight = median(boxes.map { it.height }).coerceAtLeast(12f)
        val pageWidth = boxes.maxOf { it.right }.coerceAtLeast(1f)
        val rawLines = buildReadableLines(boxes, medianHeight)

        // 策略 1：找「股數／庫存股數／成交股數／數量」表頭，沿 X 軸垂直抓下所有明細列數值
        val headerLots = extractLotsByHeaderColumn(boxes, medianHeight, pageWidth)

        // 策略 2：找明確帶「股」單位或「股數 6」標籤的列
        val unitLots = extractLotsByShareUnitOrLabel(boxes, medianHeight)

        // 策略 3：依交易日期分列，從每列挑出符合股數特徵的整數欄
        val dateRowLots = extractLotsByDateRows(boxes, medianHeight, expectedTotalShares)

        val candidates = listOf(
            "表頭股數欄對齊" to headerLots,
            "股數單位／標籤辨識" to unitLots,
            "日期明細列推算" to dateRowLots
        ).map { pair ->
            pair.first to stripSummaryTotalIfPresent(pair.second, expectedTotalShares)
        }.filter { it.second.isNotEmpty() }

        if (candidates.isEmpty()) {
            return StockLotOcrResult(
                lotShares = emptyList(),
                totalShares = 0.0,
                strategyUsed = "none",
                matchesExpectedTotal = if (expectedTotalShares != null) false else null,
                rawLines = rawLines,
                warnings = listOf("未能從截圖中辨識到分批股數，請確認截圖包含每一筆成交或庫存的「股數」欄位")
            )
        }

        val best = candidates.maxBy { pair ->
            scoreLotCandidate(pair.second, expectedTotalShares)
        }
        val chosenLots = best.second
        val total = chosenLots.sum()
        val matchesExpected = expectedTotalShares?.let { expected ->
            abs(total - expected) <= 0.001
        }
        val warnings = mutableListOf<String>()
        if (expectedTotalShares != null && matchesExpected == false) {
            val formattedSum = formatNumberShort(total)
            val formattedExpected = formatNumberShort(expectedTotalShares)
            warnings.add(
                "辨識合計 $formattedSum 股與目前總股數 $formattedExpected 股不同；若明細超過一頁，可點「追加截圖」繼續辨識或直接手動微調"
            )
        }

        return StockLotOcrResult(
            lotShares = chosenLots,
            totalShares = total,
            strategyUsed = best.first,
            matchesExpectedTotal = matchesExpected,
            rawLines = rawLines,
            warnings = warnings
        )
    }

    private fun extractLotsByHeaderColumn(
        boxes: List<OcrTextBox>,
        medianHeight: Float,
        pageWidth: Float
    ): List<Double> {
        val headerBox = boxes.firstOrNull { box ->
            val cleaned = box.text.replace(Regex("[\\s▲▼△▽↑↓↕/:：()（）]"), "")
            cleaned.length <= 8 && LOT_SHARE_HEADER_KEYWORDS.any { kw -> cleaned == kw || cleaned.contains(kw) }
        } ?: return emptyList()

        val summaryYs = findSummaryRowYs(boxes, medianHeight)
        val colTolerance = max(headerBox.width * 1.1f, pageWidth * 0.10f)

        return boxes
            .filter { box ->
                box.top >= headerBox.bottom - medianHeight * 0.2f &&
                    abs(box.centerX - headerBox.centerX) <= colTolerance &&
                    summaryYs.none { sy -> abs(box.centerY - sy) <= medianHeight * 1.1f }
            }
            .sortedBy { it.centerY }
            .mapNotNull { box ->
                val parsed = parseNumberBox(box) ?: return@mapNotNull null
                if (parsed.isPercent || parsed.hasSign || parsed.value <= 0.0) return@mapNotNull null
                if (DATE_REGEX.containsMatchIn(box.text) || TIME_REGEX.matches(box.text.trim())) return@mapNotNull null
                if (parsed.value > 1_000_000.0) return@mapNotNull null
                parsed.value
            }
    }

    private fun extractLotsByShareUnitOrLabel(
        boxes: List<OcrTextBox>,
        medianHeight: Float
    ): List<Double> {
        val summaryYs = findSummaryRowYs(boxes, medianHeight)
        val results = mutableListOf<Double>()

        boxes.sortedBy { it.centerY }.forEach { box ->
            if (summaryYs.any { sy -> abs(box.centerY - sy) <= medianHeight * 1.1f }) return@forEach
            val text = box.text.trim()
            if (SUMMARY_ROW_KEYWORDS.any { text.contains(it) }) return@forEach

            val unitMatch = SHARE_UNIT_REGEX.find(text)
            if (unitMatch != null) {
                val value = unitMatch.groupValues[1].replace(",", "").toDoubleOrNull()
                if (value != null && value.isFinite() && value > 0.0 && value <= 1_000_000.0) {
                    results.add(value)
                    return@forEach
                }
            }

            val labelMatch = LABEL_SHARE_REGEX.find(text)
            if (labelMatch != null) {
                val value = labelMatch.groupValues[1].replace(",", "").toDoubleOrNull()
                if (value != null && value.isFinite() && value > 0.0 && value <= 1_000_000.0) {
                    results.add(value)
                }
            }
        }
        return results
    }

    private fun extractLotsByDateRows(
        boxes: List<OcrTextBox>,
        medianHeight: Float,
        expectedTotalShares: Double?
    ): List<Double> {
        val dateBoxes = boxes
            .filter { box ->
                DATE_REGEX.containsMatchIn(box.text) || SHORT_DATE_REGEX.containsMatchIn(box.text)
            }
            .sortedBy { it.centerY }
        if (dateBoxes.size < 2) return emptyList()

        val summaryYs = findSummaryRowYs(boxes, medianHeight)
        val rowNumbers = dateBoxes.mapNotNull { dateBox ->
            if (summaryYs.any { sy -> abs(dateBox.centerY - sy) <= medianHeight * 1.1f }) return@mapNotNull null
            val sameRowNums = boxes
                .filter { other ->
                    other !== dateBox &&
                        abs(other.centerY - dateBox.centerY) <= medianHeight * 1.35f &&
                        !DATE_REGEX.containsMatchIn(other.text) &&
                        !TIME_REGEX.matches(other.text.trim())
                }
                .mapNotNull { parseNumberBox(it) }
                .filter { !it.isPercent && !it.hasSign && it.value > 0.0 && it.value <= 1_000_000.0 }
                .sortedBy { it.box.centerX }
            if (sameRowNums.isEmpty()) null else sameRowNums
        }
        if (rowNumbers.size < 2) return emptyList()

        val maxCols = rowNumbers.maxOf { it.size }
        var bestLots: List<Double> = emptyList()
        var bestScore = Double.NEGATIVE_INFINITY

        for (colIdx in 0 until maxCols) {
            val colEntries = rowNumbers.mapNotNull { it.getOrNull(colIdx) }
            if (colEntries.size < 2) continue
            val values = colEntries.map { it.value }
            val allInteger = colEntries.all { !it.hasDecimal }
            val maxExpected = expectedTotalShares ?: Double.MAX_VALUE
            if (expectedTotalShares != null && values.any { it > maxExpected }) continue

            var score = colEntries.size * 10.0
            if (allInteger) score += 25.0
            if (expectedTotalShares != null) {
                val diff = abs(values.sum() - expectedTotalShares)
                score += if (diff <= 0.001) {
                    200.0
                } else if (values.sum() <= expectedTotalShares + 0.001) {
                    40.0 - (diff / expectedTotalShares) * 20.0
                } else {
                    -100.0
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestLots = values
            }
        }
        return bestLots
    }

    private fun findSummaryRowYs(boxes: List<OcrTextBox>, medianHeight: Float): List<Float> {
        return boxes
            .filter { box ->
                val t = box.text.trim()
                SUMMARY_ROW_KEYWORDS.any { kw -> t.contains(kw) }
            }
            .map { it.centerY }
            .distinctBy { (it / medianHeight).roundToLong() }
    }

    private fun stripSummaryTotalIfPresent(
        lots: List<Double>,
        expectedTotalShares: Double?
    ): List<Double> {
        if (lots.size < 3) return lots
        val first = lots.first()
        val restAfterFirst = lots.drop(1)
        if (abs(restAfterFirst.sum() - first) <= 0.001) {
            if (expectedTotalShares == null || abs(restAfterFirst.sum() - expectedTotalShares) <= 0.001) {
                return restAfterFirst
            }
        }
        val last = lots.last()
        val restBeforeLast = lots.dropLast(1)
        if (abs(restBeforeLast.sum() - last) <= 0.001) {
            if (expectedTotalShares == null || abs(restBeforeLast.sum() - expectedTotalShares) <= 0.001) {
                return restBeforeLast
            }
        }
        return lots
    }

    private fun scoreLotCandidate(lots: List<Double>, expectedTotalShares: Double?): Double {
        if (lots.isEmpty()) return Double.NEGATIVE_INFINITY
        var score = lots.size * 5.0
        if (lots.size >= 2) score += 20.0
        if (expectedTotalShares != null && expectedTotalShares > 0.0) {
            val diff = abs(lots.sum() - expectedTotalShares)
            score += when {
                diff <= 0.001 -> 300.0
                lots.sum() <= expectedTotalShares -> 60.0 - (diff / expectedTotalShares) * 30.0
                else -> -80.0
            }
        }
        return score
    }

    // ==================== Shared Utilities ====================

    fun normalizeBoxes(rawBoxes: List<OcrTextBox>): List<OcrTextBox> {
        return rawBoxes
            .mapNotNull { box ->
                val cleaned = box.text
                    .replace('－', '-')
                    .replace('−', '-')
                    .replace('—', '-')
                    .replace('＋', '+')
                    .replace('，', ',')
                    .replace('％', '%')
                    .trim()
                if (cleaned.isEmpty()) null else box.copy(text = cleaned)
            }
    }

    fun parseNumberBox(box: OcrTextBox): ParsedNumberBox? {
        var raw = box.text.trim()
        if (raw.isEmpty()) return null
        if (DATE_REGEX.containsMatchIn(raw) || TIME_REGEX.matches(raw)) return null

        val isPercent = raw.endsWith("%")
        if (isPercent) raw = raw.removeSuffix("%").trim()

        val hasShareUnit = raw.endsWith("股")
        if (hasShareUnit) raw = raw.removeSuffix("股").trim()

        raw = raw
            .removePrefix("NT$")
            .removePrefix("NTD")
            .removePrefix("TWD")
            .removePrefix("USD")
            .removePrefix("$")
            .replace("元", "")
            .replace(" ", "")
            .trim()

        if (raw.isEmpty()) return null

        val hasSign = raw.startsWith("-") || raw.startsWith("+")
        val hasComma = raw.contains(",")
        val hasDecimal = raw.contains(".")

        val numericStr = raw.replace(",", "")
        // 必須完全為合法數字，避免 "00981A"、"N1****717" 等被誤解析
        if (!numericStr.matches(Regex("^[+-]?\\d+(?:\\.\\d+)?$"))) return null

        // 若是 0 開頭且無小數點（例如 "0050"、"0056"），屬於股票代碼而非數值
        val unsignedDigits = numericStr.removePrefix("+").removePrefix("-")
        if (unsignedDigits.length >= 2 && unsignedDigits.startsWith("0") && !hasDecimal) {
            return null
        }

        val value = numericStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        return ParsedNumberBox(
            box = box,
            value = value,
            isPercent = isPercent,
            hasDecimal = hasDecimal,
            hasSign = hasSign,
            hasComma = hasComma,
            hasShareUnit = hasShareUnit
        )
    }

    fun buildReadableLines(boxes: List<OcrTextBox>, medianHeight: Float): List<String> {
        val sorted = boxes.sortedBy { it.centerY }
        val lines = mutableListOf<MutableList<OcrTextBox>>()
        sorted.forEach { box ->
            val targetLine = lines.lastOrNull { line ->
                abs(line.first().centerY - box.centerY) <= medianHeight * 0.7f
            }
            if (targetLine != null) {
                targetLine.add(box)
            } else {
                lines.add(mutableListOf(box))
            }
        }
        return lines.map { line ->
            line.sortedBy { it.left }.joinToString("  ") { it.text }
        }
    }

    fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2f
        } else {
            sorted[mid]
        }
    }

    fun formatNumberShort(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    fun Char.isCjk(): Boolean {
        val code = this.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }
}
