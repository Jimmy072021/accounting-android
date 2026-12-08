package com.example.accounting.domain.ocr

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * OCR 辨識出的文字與其在圖片上的座標框（純 Kotlin，不依賴 Android Framework，便於單元測試）。
 */
data class OcrTextBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * 從「券商庫存總覽截圖」辨識出的單檔持股資訊。
 */
data class RecognizedStockItem(
    val symbol: String,
    val name: String = "",
    val shares: Double? = null,
    val price: Double? = null,
    val averageCost: Double? = null,
    val totalCostTwd: Long? = null,
    val marketValueTwd: Long? = null,
    val unrealizedPnlTwd: Long? = null,
    val note: String = ""
)

data class StockPortfolioOcrResult(
    val items: List<RecognizedStockItem>,
    val detectedHeaders: List<String> = emptyList(),
    val rawLines: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

data class StockLotOcrResult(
    val lotShares: List<Double>,
    val totalShares: Double,
    val strategyUsed: String,
    val matchesExpectedTotal: Boolean? = null,
    val rawLines: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

/**
 * 跨券商通用的股票截圖 OCR 解析器。
 * 結合「表頭 X 軸座標對齊（支援單列與上下雙列堆疊欄位）」、「標籤—數值配對（卡片式排版）」與「金融數學交叉驗證」，
 * 適用台灣各大主流券商（國泰、元大、永豐大戶投、富邦、凱基、玉山／富果、口袋、群益、台新等）。
 */
object StockScreenshotParser {

    private enum class ColumnRole(val displayName: String) {
        SYMBOL("股票"),
        PRICE("股價"),
        CHANGE_PERCENT("漲跌幅"),
        AVG_COST("均價"),
        SHARES("股數"),
        MARKET_VALUE("市值"),
        TOTAL_COST("總成本"),
        PNL("損益"),
        RETURN_PERCENT("報酬率")
    }

    private data class HeaderAnchor(
        val role: ColumnRole,
        val box: OcrTextBox
    )

    private data class ColumnCluster(
        val left: Float,
        val right: Float,
        val centerX: Float,
        val rolesTopToBottom: List<ColumnRole>
    )

    private data class ParsedNumberBox(
        val box: OcrTextBox,
        val value: Double,
        val isPercent: Boolean,
        val hasDecimal: Boolean,
        val hasSign: Boolean,
        val hasComma: Boolean,
        val hasShareUnit: Boolean
    )

    private val HEADER_KEYWORDS: List<Pair<ColumnRole, List<String>>> = listOf(
        ColumnRole.SYMBOL to listOf("庫存股", "股名", "股票名稱", "股票代碼", "標的", "商品"),
        ColumnRole.PRICE to listOf("最新價", "收盤價", "成交價", "即時價", "現價", "市價", "股價"),
        ColumnRole.CHANGE_PERCENT to listOf("漲跌幅", "漲跌"),
        ColumnRole.AVG_COST to listOf("成交均價", "成本均價", "平均成本", "買進均價", "持有均價", "均價"),
        ColumnRole.SHARES to listOf("持有股數", "庫存股數", "可賣股數", "剩餘股數", "成交股數", "持股數", "股數", "庫存"),
        ColumnRole.MARKET_VALUE to listOf("庫存市值", "股票市值", "參考市值", "現值", "市值"),
        ColumnRole.TOTAL_COST to listOf("付出成本", "投資成本", "持有成本", "買進成本", "總成本", "成本"),
        ColumnRole.PNL to listOf("累積損益", "未實現損益", "預估損益", "帳面損益", "參考損益", "總損益", "損益"),
        ColumnRole.RETURN_PERCENT to listOf("報酬率", "損益率", "獲利率")
    )

    private val LOT_SHARE_HEADER_KEYWORDS = listOf(
        "庫存股數", "持有股數", "剩餘股數", "成交股數", "可賣股數", "持股數", "股數", "數量"
    )

    private val SUMMARY_ROW_KEYWORDS = listOf(
        "合計", "總計", "小計", "總股數", "總庫存", "總市值", "總成本", "資產總覽", "庫存分析"
    )

    private val NOISE_WORDS = setOf(
        "現股", "零股", "融資", "融券", "現買", "現賣", "下單", "買進", "賣出",
        "明細", "詳情", "更多", "展開", "收合", "庫存", "整股", "盤中", "盤後",
        "定期定額", "現", "股", "個股", "ETF"
    )

    // 台股代碼：ETF (0050, 0056, 00878, 00981A, 00679B) 或 4 碼個股 (2330, 2317, 6488)
    private val TW_STOCK_CODE_REGEX = Regex("^(?:00\\d{2,4}[A-Z]?|[1-9]\\d{3}[A-Z]?)$")
    // 內嵌代碼（例如 "0050 元大台灣50" 或 "2330台積電"）
    private val EMBEDDED_TW_CODE_REGEX = Regex("(?<![\\d.,A-Z])(00\\d{2,4}[A-Z]?|[1-9]\\d{3}[A-Z]?)(?![\\d.,A-Z])")
    // 日期樣式（用於排除年份或偵測分批明細列）
    private val DATE_REGEX = Regex("(?:20\\d{2}|1[01]\\d)[/.-](?:0?[1-9]|1[0-2])(?:[/.-](?:0?[1-9]|[12]\\d|3[01]))?")
    private val SHORT_DATE_REGEX = Regex("(?<!\\d)(?:0?[1-9]|1[0-2])/(?:0?[1-9]|[12]\\d|3[01])(?!\\d)")
    private val TIME_REGEX = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$")
    private val SHARE_UNIT_REGEX = Regex("([0-9][0-9,]*(?:\\.\\d+)?)\\s*股")
    private val LABEL_SHARE_REGEX = Regex("(?:股數|數量|庫存|持股)\\s*[:：]?\\s*([0-9][0-9,]*(?:\\.\\d+)?)")

    /**
     * 解析「券商庫存總覽」截圖，回傳所有辨識到的持股。
     */
    fun parsePortfolioOverview(rawBoxes: List<OcrTextBox>): StockPortfolioOcrResult {
        val boxes = normalizeBoxes(rawBoxes)
        if (boxes.isEmpty()) {
            return StockPortfolioOcrResult(
                items = emptyList(),
                warnings = listOf("截圖中未辨識到任何文字，請確認截圖清晰且包含持股資訊")
            )
        }

        val pageWidth = boxes.maxOf { it.right }.coerceAtLeast(1f)
        val pageHeight = boxes.maxOf { it.bottom }.coerceAtLeast(1f)
        val medianHeight = median(boxes.map { it.height }).coerceAtLeast(12f)

        val rawLines = buildReadableLines(boxes, medianHeight)

        // Step 1: 偵測表頭欄位與 Y 軸邊界
        val headerDetection = detectTableHeader(boxes, medianHeight, pageWidth)
        var tableTopY = headerDetection?.headerBottomY ?: 0f
        var columns = headerDetection?.columns.orEmpty()
        val detectedHeaderNames = columns.flatMap { it.rolesTopToBottom.map { role -> role.displayName } }.distinct()

        // Step 2: 在表頭下方（若無表頭則全頁）尋找所有股票代碼作為每列起點
        var bodyBoxes = boxes.filter { it.centerY >= tableTopY - medianHeight * 0.35f }
        var symbolAnchors = findStockSymbolAnchors(
            boxes = bodyBoxes,
            columns = columns,
            pageWidth = pageWidth,
            medianHeight = medianHeight
        )

        // 若表頭下方找不到股票代碼（例如卡片式排版，代碼在標籤上方），改以全頁卡片 Key-Value 模式重新搜尋
        if (symbolAnchors.isEmpty() && tableTopY > 0f) {
            tableTopY = 0f
            columns = emptyList()
            bodyBoxes = boxes
            symbolAnchors = findStockSymbolAnchors(
                boxes = bodyBoxes,
                columns = emptyList(),
                pageWidth = pageWidth,
                medianHeight = medianHeight
            )
        }

        if (symbolAnchors.isEmpty()) {
            return StockPortfolioOcrResult(
                items = emptyList(),
                detectedHeaders = detectedHeaderNames,
                rawLines = rawLines,
                warnings = listOf("未在截圖中偵測到股票代碼（例如 0050、0056、2330），請確認截圖包含股票代碼欄位")
            )
        }

        // Step 3: 依股票代碼 Y 座標切分每一檔的列區間，並解析各欄位
        val sortedAnchors = symbolAnchors.sortedBy { it.box.top }
        val recognized = mutableListOf<RecognizedStockItem>()
        val seenSymbols = mutableSetOf<String>()

        sortedAnchors.forEachIndexed { index, anchor ->
            val bandTop = if (index == 0) {
                max(tableTopY - medianHeight * 0.2f, anchor.box.top - medianHeight * 1.4f)
            } else {
                val prev = sortedAnchors[index - 1]
                max(prev.box.bottom, anchor.box.top - medianHeight * 1.1f)
            }
            val bandBottom = if (index + 1 < sortedAnchors.size) {
                val next = sortedAnchors[index + 1]
                next.box.top - medianHeight * 0.35f
            } else {
                min(pageHeight + medianHeight, anchor.box.bottom + medianHeight * 9.5f)
            }

            val rowBoxes = bodyBoxes.filter { box ->
                box.centerY in bandTop..bandBottom
            }
            val parsed = parseSingleStockRow(
                symbol = anchor.symbol,
                symbolBox = anchor.box,
                rowBoxes = rowBoxes,
                columns = columns,
                pageWidth = pageWidth,
                medianHeight = medianHeight
            )
            if (parsed != null && seenSymbols.add(parsed.symbol)) {
                recognized.add(parsed)
            }
        }

        val warnings = mutableListOf<String>()
        if (recognized.isEmpty()) {
            warnings.add("偵測到股票代碼但無法解析數值欄位，請嘗試擷取完整的庫存清單畫面")
        } else if (recognized.any { it.shares == null }) {
            warnings.add("部分持股未能自動辨識股數，請於預覽畫面補充後再套用")
        }

        return StockPortfolioOcrResult(
            items = recognized,
            detectedHeaders = detectedHeaderNames,
            rawLines = rawLines,
            warnings = warnings
        )
    }

    /**
     * 解析「單檔股票庫存明細／零股分批成交紀錄」截圖，回傳每一筆零股股數。
     */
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

        val best = candidates.maxBy { (_, lots) ->
            scoreLotCandidate(lots, expectedTotalShares)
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

    // ==================== Portfolio Overview Internals ====================

    private data class TableHeaderDetection(
        val headerTopY: Float,
        val headerBottomY: Float,
        val columns: List<ColumnCluster>
    )

    private data class SymbolAnchor(
        val symbol: String,
        val box: OcrTextBox
    )

    private fun detectTableHeader(
        boxes: List<OcrTextBox>,
        medianHeight: Float,
        pageWidth: Float
    ): TableHeaderDetection? {
        val allNumbers = boxes.mapNotNull { parseNumberBox(it) }
        val anchors = mutableListOf<HeaderAnchor>()
        boxes.forEach { box ->
            val role = matchHeaderRole(box.text) ?: return@forEach
            // 若同列緊鄰右側就有數值（例：「持有股數 250股」「總成本 5,500」），代表這是卡片式 Key-Value 標籤而非表格表頭
            val hasInlineNumericValueToRight = allNumbers.any { num ->
                num.box !== box &&
                    abs(num.box.centerY - box.centerY) <= medianHeight * 0.9f &&
                    num.box.left >= box.right - medianHeight * 0.3f &&
                    num.box.left - box.right <= pageWidth * 0.25f
            }
            if (!hasInlineNumericValueToRight) {
                anchors.add(HeaderAnchor(role = role, box = box))
            }
        }
        if (anchors.size < 2) return null

        // 找出包含最多不同欄位角色、且 Y 軸聚集在 3.5 倍行高內的表頭區帶（相容雙列堆疊表頭）
        val bandTolerance = medianHeight * 3.8f
        var bestGroup: List<HeaderAnchor> = emptyList()
        var bestScore = -1

        anchors.forEach { seed ->
            val group = anchors.filter { candidate ->
                candidate.box.top >= seed.box.top - medianHeight * 0.6f &&
                    candidate.box.bottom <= seed.box.top + bandTolerance
            }
            val distinctRoles = group.map { it.role }.toSet()
            val hasCoreRole = ColumnRole.SHARES in distinctRoles ||
                ColumnRole.MARKET_VALUE in distinctRoles ||
                ColumnRole.PRICE in distinctRoles ||
                ColumnRole.PNL in distinctRoles
            val score = distinctRoles.size * 10 + (if (hasCoreRole) 20 else 0)
            if (distinctRoles.size >= 2 && score > bestScore) {
                bestScore = score
                bestGroup = group
            }
        }

        if (bestGroup.size < 2) return null

        val headerTopY = bestGroup.minOf { it.box.top }
        val headerBottomY = bestGroup.maxOf { it.box.bottom }

        // 依 X 座標重疊或接近程度將表頭聚類為垂直欄位（例如「成交均價」在「持有股數」正上方 → 同一個欄位的上下兩角色）
        val sortedByX = bestGroup.sortedBy { it.box.centerX }
        val clusterLists = mutableListOf<MutableList<HeaderAnchor>>()
        val maxClusterGap = pageWidth * 0.085f

        sortedByX.forEach { anchor ->
            val targetCluster = clusterLists.firstOrNull { cluster ->
                val cLeft = cluster.minOf { it.box.left }
                val cRight = cluster.maxOf { it.box.right }
                val cCenter = (cLeft + cRight) / 2f
                val overlapsX = min(cRight, anchor.box.right) - max(cLeft, anchor.box.left) >= -medianHeight * 0.5f
                val closeCenter = abs(anchor.box.centerX - cCenter) <= maxClusterGap
                overlapsX || closeCenter
            }
            if (targetCluster != null) {
                targetCluster.add(anchor)
            } else {
                clusterLists.add(mutableListOf(anchor))
            }
        }

        val columns = clusterLists.map { cluster ->
            val orderedRoles = cluster
                .sortedBy { it.box.centerY }
                .map { it.role }
                .distinct()
            val left = cluster.minOf { it.box.left }
            val right = cluster.maxOf { it.box.right }
            ColumnCluster(
                left = left,
                right = right,
                centerX = (left + right) / 2f,
                rolesTopToBottom = orderedRoles
            )
        }.sortedBy { it.centerX }

        return TableHeaderDetection(
            headerTopY = headerTopY,
            headerBottomY = headerBottomY,
            columns = columns
        )
    }

    private fun matchHeaderRole(rawText: String): ColumnRole? {
        val cleaned = rawText.replace(Regex("[\\s▲▼△▽↑↓↕/:：()（）]"), "")
        if (cleaned.isEmpty() || cleaned.length > 10) return null
        if (cleaned.any { it.isDigit() }) return null
        // 優先完全符合（避免「庫存市值」被較短的「庫存」誤判為股數）
        for ((role, keywords) in HEADER_KEYWORDS) {
            if (keywords.any { kw -> cleaned == kw }) {
                return role
            }
        }
        // 次選以最長關鍵字優先包含比對
        var bestRole: ColumnRole? = null
        var bestKwLength = -1
        for ((role, keywords) in HEADER_KEYWORDS) {
            keywords.forEach { kw ->
                if (cleaned.length <= kw.length + 2 && cleaned.contains(kw) && kw.length > bestKwLength) {
                    bestKwLength = kw.length
                    bestRole = role
                }
            }
        }
        return bestRole
    }

    private fun findStockSymbolAnchors(
        boxes: List<OcrTextBox>,
        columns: List<ColumnCluster>,
        pageWidth: Float,
        medianHeight: Float
    ): List<SymbolAnchor> {
        val symbolCol = columns.firstOrNull { ColumnRole.SYMBOL in it.rolesTopToBottom }
        val nonSymbolColMinX = columns
            .filter { ColumnRole.SYMBOL !in it.rolesTopToBottom }
            .minOfOrNull { it.left }

        val maxSymbolRightX = when {
            symbolCol != null && nonSymbolColMinX != null ->
                max(symbolCol.right + medianHeight * 2f, nonSymbolColMinX - medianHeight * 0.2f)
            symbolCol != null -> symbolCol.right + pageWidth * 0.18f
            nonSymbolColMinX != null -> nonSymbolColMinX
            else -> pageWidth * 0.45f
        }

        val candidates = mutableListOf<SymbolAnchor>()
        boxes.forEach { box ->
            val trimmed = box.text.trim().uppercase()
            if (trimmed.isEmpty()) return@forEach
            if (DATE_REGEX.containsMatchIn(trimmed) || TIME_REGEX.matches(trimmed)) return@forEach
            if (trimmed.contains("%") || trimmed.contains(",") || trimmed.contains(".")) return@forEach
            if (trimmed.startsWith("-") || trimmed.startsWith("+") || trimmed.startsWith("$") || trimmed.startsWith("NT")) {
                return@forEach
            }

            // 必須位於左側股票代碼區，避免把右側「總成本 4700」或「市值 1208」誤判成股票代碼
            if (box.left > maxSymbolRightX) return@forEach

            val exactCode = if (TW_STOCK_CODE_REGEX.matches(trimmed)) trimmed else null
            val embeddedCode = if (exactCode == null) {
                val match = EMBEDDED_TW_CODE_REGEX.find(trimmed)
                val code = match?.groupValues?.getOrNull(1)
                // 僅接受代碼開頭（例如 "0050 元大台灣50" 或 "2330台積電"）或緊鄰中文股名
                if (code != null && (trimmed.startsWith(code) || trimmed.any { it.isCjk() })) code else null
            } else {
                null
            }

            val code = exactCode ?: embeddedCode ?: return@forEach
            // 排除明顯年份（例如單獨出現的 2024~2029 且右邊有日期）
            if (code.length == 4 && code.startsWith("20") && !code.startsWith("00")) {
                val sameLineHasDateOrMonth = boxes.any { other ->
                    other !== box &&
                        abs(other.centerY - box.centerY) <= medianHeight * 0.8f &&
                        (other.text.contains("年") || other.text.contains("/"))
                }
                if (sameLineHasDateOrMonth) return@forEach
            }

            // 若同列左側已有數值標籤（如「成本 4700」），排除
            val leftLabel = boxes.firstOrNull { other ->
                other !== box &&
                    abs(other.centerY - box.centerY) <= medianHeight * 0.9f &&
                    other.right <= box.left + medianHeight * 0.5f &&
                    box.left - other.right <= pageWidth * 0.25f &&
                    matchHeaderRole(other.text) != null &&
                    matchHeaderRole(other.text) != ColumnRole.SYMBOL
            }
            if (leftLabel != null) return@forEach

            candidates.add(SymbolAnchor(symbol = code, box = box))
        }

        // 若同一列出現重複（例如同一個代碼拆兩次），依 Y 軸合併去重
        val deduped = mutableListOf<SymbolAnchor>()
        candidates.sortedBy { it.box.top }.forEach { candidate ->
            val duplicate = deduped.any { existing ->
                existing.symbol == candidate.symbol &&
                    abs(existing.box.centerY - candidate.box.centerY) <= medianHeight * 2.5f
            }
            if (!duplicate) deduped.add(candidate)
        }
        return deduped
    }

    private fun parseSingleStockRow(
        symbol: String,
        symbolBox: OcrTextBox,
        rowBoxes: List<OcrTextBox>,
        columns: List<ColumnCluster>,
        pageWidth: Float,
        medianHeight: Float
    ): RecognizedStockItem? {
        val numberBoxes = rowBoxes
            .filter { it !== symbolBox && it.text.trim().uppercase() != symbol }
            .mapNotNull { parseNumberBox(it) }

        val stockName = extractStockName(symbol, symbolBox, rowBoxes, columns, pageWidth, medianHeight)

        var price: Double? = null
        var avgCost: Double? = null
        var shares: Double? = null
        var marketValue: Long? = null
        var totalCost: Long? = null
        var pnl: Long? = null

        // 策略 A：若有偵測到表頭，依 X 座標將數值對齊各欄位（支援上下雙列堆疊欄位）
        if (columns.size >= 2) {
            val numericColumns = columns.filter { ColumnRole.SYMBOL !in it.rolesTopToBottom }
            val buckets = numericColumns.associateWith { mutableListOf<ParsedNumberBox>() }

            numberBoxes.forEach { numBox ->
                val targetCol = findNearestColumn(numBox.box, numericColumns, pageWidth)
                if (targetCol != null) {
                    buckets[targetCol]?.add(numBox)
                }
            }

            buckets.forEach { (col, itemsInCol) ->
                if (itemsInCol.isEmpty()) return@forEach
                val sorted = itemsInCol.sortedBy { it.box.centerY }
                val roles = col.rolesTopToBottom

                if (roles.size == 1) {
                    val role = roles.first()
                    val picked = pickBestForSingleRole(role, sorted)
                    if (picked != null) {
                        when (role) {
                            ColumnRole.PRICE -> price = picked.value
                            ColumnRole.AVG_COST -> avgCost = picked.value
                            ColumnRole.SHARES -> shares = picked.value
                            ColumnRole.MARKET_VALUE -> marketValue = picked.value.roundToLong()
                            ColumnRole.TOTAL_COST -> totalCost = picked.value.roundToLong()
                            ColumnRole.PNL -> pnl = picked.value.roundToLong()
                            ColumnRole.CHANGE_PERCENT, ColumnRole.RETURN_PERCENT, ColumnRole.SYMBOL -> Unit
                        }
                    }
                } else {
                    // 雙列堆疊欄位（例：上=股價/下=漲跌幅、上=成交均價/下=持有股數、上=市值/下=總成本、上=累積損益/下=報酬率）
                    val nonPercent = sorted.filter { !it.isPercent }
                    val nonPercentRoles = roles.filter {
                        it != ColumnRole.CHANGE_PERCENT && it != ColumnRole.RETURN_PERCENT
                    }
                    nonPercentRoles.forEachIndexed { roleIndex, role ->
                        val picked = nonPercent.getOrNull(roleIndex) ?: return@forEachIndexed
                        when (role) {
                            ColumnRole.PRICE -> price = picked.value
                            ColumnRole.AVG_COST -> avgCost = picked.value
                            ColumnRole.SHARES -> shares = picked.value
                            ColumnRole.MARKET_VALUE -> marketValue = picked.value.roundToLong()
                            ColumnRole.TOTAL_COST -> totalCost = picked.value.roundToLong()
                            ColumnRole.PNL -> pnl = picked.value.roundToLong()
                            ColumnRole.CHANGE_PERCENT, ColumnRole.RETURN_PERCENT, ColumnRole.SYMBOL -> Unit
                        }
                    }
                }
            }
        }

        // 策略 B：標籤—數值配對（卡片式券商排版，如「持有股數 51」「總成本 4,700」）
        val kvValues = extractKeyValueFields(rowBoxes, numberBoxes, medianHeight, pageWidth)
        if (shares == null) shares = kvValues[ColumnRole.SHARES]
        if (price == null) price = kvValues[ColumnRole.PRICE]
        if (avgCost == null) avgCost = kvValues[ColumnRole.AVG_COST]
        if (marketValue == null) marketValue = kvValues[ColumnRole.MARKET_VALUE]?.roundToLong()
        if (totalCost == null) totalCost = kvValues[ColumnRole.TOTAL_COST]?.roundToLong()
        if (pnl == null) pnl = kvValues[ColumnRole.PNL]?.roundToLong()

        // 策略 C：無表頭／缺漏欄位時，以金融數學關係交叉驗證與補齊
        val nonPercentNumbers = numberBoxes.filter { !it.isPercent }

        // 若表頭將「成交均價」與「持有股數」順序顛倒，透過 shares * price ≈ marketValue 自動校正
        val curShares = shares
        val curAvgCost = avgCost
        val curPrice = price
        val curMarketValue = marketValue
        if (curShares != null && curAvgCost != null && curPrice != null && curMarketValue != null && curPrice > 0.0 && curMarketValue > 0L) {
            val errCurrent = abs(curShares * curPrice - curMarketValue.toDouble())
            val errSwapped = abs(curAvgCost * curPrice - curMarketValue.toDouble())
            val tolerance = max(12.0, curMarketValue.toDouble() * 0.03)
            if (errCurrent > tolerance && errSwapped <= tolerance) {
                shares = curAvgCost
                avgCost = curShares
            }
        }

        // 若截圖沒有表頭也沒標籤，嘗試從列上數字用數學關係推出 (shares, price, marketValue, totalCost, pnl)
        if (shares == null && nonPercentNumbers.isNotEmpty()) {
            // 先找明確帶「股」字的數字
            val shareTagged = nonPercentNumbers.firstOrNull { it.hasShareUnit && it.value > 0.0 }
            val knownPrice = price
            val knownMarketValue = marketValue
            if (shareTagged != null) {
                shares = shareTagged.value
            } else if (knownPrice != null && knownMarketValue != null && knownPrice > 0.0 && knownMarketValue > 0L) {
                // 從候選數字找最接近 marketValue / price 的數
                val expectedShares = knownMarketValue.toDouble() / knownPrice
                val matched = nonPercentNumbers
                    .filter { it.value > 0.0 && abs(it.value - expectedShares) <= max(1.0, expectedShares * 0.03) }
                    .minByOrNull { abs(it.value - expectedShares) }
                if (matched != null) {
                    shares = matched.value
                }
            } else if (nonPercentNumbers.size >= 3) {
                val inferred = inferFromMathRelations(nonPercentNumbers)
                shares = inferred.shares
                if (price == null) price = inferred.price
                if (marketValue == null) marketValue = inferred.marketValue
                if (totalCost == null) totalCost = inferred.totalCost
                if (pnl == null) pnl = inferred.pnl
            }
        }

        // 若有總成本與股數但沒有均價，補算均價；若有均價與股數但沒有總成本，補算總成本
        if (avgCost == null && totalCost != null && totalCost!! > 0L && shares != null && shares!! > 0.0) {
            avgCost = totalCost!!.toDouble() / shares!!
        } else if (totalCost == null && avgCost != null && avgCost!! > 0.0 && shares != null && shares!! > 0.0) {
            totalCost = (avgCost!! * shares!!).roundToLong()
        }

        // 篩掉完全無有效數據的雜訊
        if (shares == null && marketValue == null && totalCost == null && price == null) {
            return null
        }

        val notes = mutableListOf<String>()
        if (shares != null && price != null && marketValue != null && marketValue!! > 0L) {
            val expectedMv = shares!! * price!!
            if (abs(expectedMv - marketValue!!.toDouble()) <= max(15.0, marketValue!!.toDouble() * 0.03)) {
                notes.add("數值驗證相符")
            }
        }

        return RecognizedStockItem(
            symbol = symbol,
            name = stockName,
            shares = shares?.takeIf { it.isFinite() && it > 0.0 },
            price = price?.takeIf { it.isFinite() && it > 0.0 },
            averageCost = avgCost?.takeIf { it.isFinite() && it > 0.0 },
            totalCostTwd = totalCost?.takeIf { it > 0L },
            marketValueTwd = marketValue?.takeIf { it > 0L },
            unrealizedPnlTwd = pnl,
            note = notes.joinToString(" · ")
        )
    }

    private fun extractStockName(
        symbol: String,
        symbolBox: OcrTextBox,
        rowBoxes: List<OcrTextBox>,
        columns: List<ColumnCluster>,
        pageWidth: Float,
        medianHeight: Float
    ): String {
        val nonSymbolColMinX = columns
            .filter { ColumnRole.SYMBOL !in it.rolesTopToBottom }
            .minOfOrNull { it.left }
            ?: (pageWidth * 0.42f)

        // 先檢查代碼盒本身是否就包含股名（例如 "0050 元大台灣50"）
        val inlineRemainder = symbolBox.text.trim()
            .replaceFirst(symbol, "", ignoreCase = true)
            .trim()
        if (inlineRemainder.any { it.isCjk() }) {
            return cleanStockName(inlineRemainder)
        }

        val nameParts = rowBoxes
            .filter { box ->
                box !== symbolBox &&
                    box.left < nonSymbolColMinX &&
                    box.centerY >= symbolBox.top - medianHeight * 0.5f &&
                    box.centerY <= symbolBox.bottom + medianHeight * 4.5f
            }
            .map { box -> box to box.text.trim() }
            .filter { (box, text) ->
                val isNumericValueBox = parseNumberBox(box)?.let { parsed ->
                    // 保留如「元大台灣」下方折行的純數字「50」，排除帶單位/逗號/小數/正負號或緊鄰標籤右側的數值
                    parsed.hasShareUnit || parsed.hasComma || parsed.hasDecimal || parsed.hasSign || parsed.isPercent ||
                        rowBoxes.any { other ->
                            other !== box &&
                                abs(other.centerY - box.centerY) <= medianHeight * 0.9f &&
                                other.right <= box.left + medianHeight * 0.4f &&
                                matchHeaderRole(other.text) != null
                        }
                } ?: false

                text.isNotEmpty() &&
                    text.uppercase() != symbol &&
                    text !in NOISE_WORDS &&
                    !text.contains("%") &&
                    !isNumericValueBox &&
                    matchHeaderRole(text) == null &&
                    (text.any { it.isCjk() } || text.matches(Regex("^\\d{1,3}$")) || text.matches(Regex("^[A-Za-z0-9\\s]+$")))
            }
            // 排除單獨位於最左邊的直式「現」「股」標籤
            .filter { (box, text) ->
                !(text.length <= 2 && text in NOISE_WORDS && box.right < symbolBox.left + medianHeight * 0.2f)
            }
            .sortedWith(compareBy<Pair<OcrTextBox, String>> { it.first.top }.thenBy { it.first.left })

        if (nameParts.isEmpty()) return ""
        // 合併名稱片段（例如「元大台灣」+「50」→「元大台灣50」）
        val merged = buildString {
            nameParts.forEach { (_, part) ->
                val cleanedPart = part.replace(" ", "")
                if (cleanedPart.isNotEmpty() && cleanedPart !in NOISE_WORDS) {
                    append(cleanedPart)
                }
            }
        }
        return cleanStockName(merged)
    }

    private fun cleanStockName(raw: String): String {
        var result = raw.trim()
        NOISE_WORDS.forEach { noise ->
            if (result.startsWith(noise) && result.length > noise.length) {
                result = result.removePrefix(noise).trim()
            }
            if (result.endsWith(noise) && result.length > noise.length) {
                result = result.removeSuffix(noise).trim()
            }
        }
        return result.take(30)
    }

    private fun findNearestColumn(
        box: OcrTextBox,
        columns: List<ColumnCluster>,
        pageWidth: Float
    ): ColumnCluster? {
        if (columns.isEmpty()) return null
        val maxAllowedDistance = pageWidth * 0.20f
        return columns.minByOrNull { col ->
            val overlap = min(col.right, box.right) - max(col.left, box.left)
            if (overlap > 0f) {
                abs(box.centerX - col.centerX) * 0.4f
            } else {
                abs(box.centerX - col.centerX)
            }
        }?.takeIf { col ->
            abs(box.centerX - col.centerX) <= maxAllowedDistance ||
                min(col.right, box.right) - max(col.left, box.left) > 0f
        }
    }

    private fun pickBestForSingleRole(
        role: ColumnRole,
        candidates: List<ParsedNumberBox>
    ): ParsedNumberBox? {
        return when (role) {
            ColumnRole.CHANGE_PERCENT, ColumnRole.RETURN_PERCENT ->
                candidates.firstOrNull { it.isPercent } ?: candidates.firstOrNull()
            ColumnRole.PNL ->
                candidates.firstOrNull { !it.isPercent && it.hasSign }
                    ?: candidates.firstOrNull { !it.isPercent }
            ColumnRole.SHARES ->
                candidates.firstOrNull { !it.isPercent && it.value > 0.0 }
            else ->
                candidates.firstOrNull { !it.isPercent && it.value >= 0.0 }
                    ?: candidates.firstOrNull { !it.isPercent }
        }
    }

    private fun extractKeyValueFields(
        rowBoxes: List<OcrTextBox>,
        numberBoxes: List<ParsedNumberBox>,
        medianHeight: Float,
        pageWidth: Float
    ): Map<ColumnRole, Double> {
        val result = mutableMapOf<ColumnRole, Double>()
        rowBoxes.forEach { box ->
            val role = matchHeaderRole(box.text) ?: return@forEach
            if (role == ColumnRole.SYMBOL || role == ColumnRole.CHANGE_PERCENT || role == ColumnRole.RETURN_PERCENT) {
                return@forEach
            }
            if (role in result) return@forEach

            // 找位於標籤右側同一列，或標籤正下方的最近數值
            val rightCandidate = numberBoxes
                .filter { !it.isPercent }
                .filter { num ->
                    abs(num.box.centerY - box.centerY) <= medianHeight * 1.1f &&
                        num.box.left >= box.right - medianHeight * 0.4f &&
                        num.box.left - box.right <= pageWidth * 0.35f
                }
                .minByOrNull { it.box.left - box.right }

            val belowCandidate = numberBoxes
                .filter { !it.isPercent }
                .filter { num ->
                    num.box.top >= box.bottom - medianHeight * 0.3f &&
                        num.box.top - box.bottom <= medianHeight * 2.2f &&
                        abs(num.box.centerX - box.centerX) <= max(box.width, pageWidth * 0.14f)
                }
                .minByOrNull { it.box.top - box.bottom }

            val matched = rightCandidate ?: belowCandidate
            if (matched != null) {
                result[role] = matched.value
            }
        }
        return result
    }

    private data class MathInferredFields(
        val shares: Double? = null,
        val price: Double? = null,
        val marketValue: Long? = null,
        val totalCost: Long? = null,
        val pnl: Long? = null
    )

    private fun inferFromMathRelations(numbers: List<ParsedNumberBox>): MathInferredFields {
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

    // ==================== Per-Lot Shares Detail Internals ====================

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

        // 依各列每個欄位索引（或僅整數欄位）候選，挑選最像「分批股數」的一欄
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

    /**
     * 若第一筆或最後一筆剛好等於其餘各筆之總和（代表誤抓到合計列），自動移除該合計值。
     */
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

    private fun normalizeBoxes(rawBoxes: List<OcrTextBox>): List<OcrTextBox> {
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

    private fun parseNumberBox(box: OcrTextBox): ParsedNumberBox? {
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

    private fun buildReadableLines(boxes: List<OcrTextBox>, medianHeight: Float): List<String> {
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

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2f
        } else {
            sorted[mid]
        }
    }

    private fun formatNumberShort(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    private fun Char.isCjk(): Boolean {
        val code = this.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }
}
