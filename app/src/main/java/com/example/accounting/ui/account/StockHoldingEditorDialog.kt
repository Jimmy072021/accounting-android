package com.example.accounting.ui.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.ocr.StockScreenshotOcrEngine
import com.example.accounting.data.remote.StockQuote
import com.example.accounting.domain.calculator.AssetAllocationClass
import com.example.accounting.domain.calculator.DividendFrequency
import com.example.accounting.domain.calculator.StockValuationCalculator
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private val QuickStockSymbols = listOf("2330", "0050", "0056", "00878", "00919", "006208", "AAPL", "NVDA")
private val QuickCustodianBanks = listOf("中國信託", "華南銀行", "永豐銀行", "元大銀行", "台灣銀行", "兆豐銀行", "台北富邦")

internal enum class StockCostInputMode(val label: String) {
    TOTAL_COST("輸入總成本"),
    AVERAGE_COST("輸入每股均價")
}

@Composable
fun StockHoldingEditorDialog(
    initialHolding: StockHoldingEntity?,
    valuationConfig: StockValuationConfig = StockValuationConfig.DEFAULT,
    showScreenshotOcr: Boolean = false,
    onLookupQuote: (String, (Result<StockQuote>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (
        symbolInput: String,
        customName: String,
        shares: Double,
        averageCost: Double,
        marketValueAdjustmentTwd: Long,
        pnlAdjustmentTwd: Long,
        lotSharesSpec: String,
        custodianBank: String?,
        dividendFrequency: String?,
        assetClassOverride: String?,
        prefetchedQuote: StockQuote?,
        onFinished: () -> Unit
    ) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var symbolInput by remember(initialHolding?.id) {
        mutableStateOf(initialHolding?.symbol.orEmpty())
    }
    var customName by remember(initialHolding?.id) {
        mutableStateOf(initialHolding?.name.orEmpty())
    }
    var sharesText by remember(initialHolding?.id) {
        mutableStateOf(
            initialHolding?.shares?.takeIf { it > java.math.BigDecimal.ZERO }
                ?.stripTrailingZeros()?.toPlainString()
                .orEmpty()
        )
    }
    var lotSharesText by remember(initialHolding?.id) {
        mutableStateOf(initialHolding?.lotSharesSpec.orEmpty())
    }
    var custodianBankText by remember(initialHolding?.id) {
        mutableStateOf(initialHolding?.custodianBank.orEmpty())
    }
    var dividendFrequencyKey by remember(initialHolding?.id) {
        mutableStateOf(initialHolding?.dividendFrequency)
    }
    var assetClassOverrideKey by remember(initialHolding?.id) {
        mutableStateOf(initialHolding?.assetClassOverride)
    }
    var isScanningLotOcr by remember { mutableStateOf(false) }
    var appendNextLotScan by remember { mutableStateOf(false) }
    var lotOcrStatusMessage by remember { mutableStateOf<String?>(null) }
    var lotOcrIsError by remember { mutableStateOf(false) }

    // 預設採用「輸入總成本」，直接對照券商 App 的「總成本」填入並自動反推每股成本
    var costInputMode by remember(initialHolding?.id) {
        mutableStateOf(StockCostInputMode.TOTAL_COST)
    }
    var totalCostText by remember(initialHolding?.id) {
        mutableStateOf(
            initialHolding
                ?.takeIf { it.averageCostDouble > 0.0 && it.sharesDouble > 0.0 }
                ?.let {
                    val total = StockValuationCalculator.calculateTotalCostFromAverageCost(
                        it.averageCostDouble,
                        it.sharesDouble
                    )
                    formatTotalCostInput(total, isTwd = it.currency == "TWD")
                }
                .orEmpty()
        )
    }
    var avgCostText by remember(initialHolding?.id) {
        mutableStateOf(
            initialHolding?.averageCostDouble?.takeIf { it > 0.0 }?.let { formatNumberInput(it) }.orEmpty()
        )
    }
    var savedMarketValueAdjustmentTwd by remember(initialHolding?.id) {
        mutableStateOf(initialHolding?.marketValueAdjustmentTwd ?: 0L)
    }
    var savedPnlAdjustmentTwd by remember(initialHolding?.id) {
        mutableStateOf(initialHolding?.pnlAdjustmentTwd ?: 0L)
    }
    var brokerageTargetMarketValueText by remember(initialHolding?.id) {
        mutableStateOf("")
    }
    var brokerageTargetPnlText by remember(initialHolding?.id) {
        mutableStateOf("")
    }
    var fetchedQuote by remember(initialHolding?.id) {
        mutableStateOf(
            initialHolding?.takeIf { it.lastPrice > 0.0 }?.let {
                StockQuote(
                    inputSymbol = it.symbol,
                    resolvedSymbol = it.resolvedSymbol,
                    name = it.name,
                    price = it.lastPrice,
                    previousClose = it.previousClose,
                    currency = it.currency,
                    exchangeRateToTwd = it.exchangeRateToTwd,
                    fetchedAt = it.lastUpdatedAt
                )
            }
        )
    }
    var isLookingUp by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var lookupRequestId by remember { mutableIntStateOf(0) }
    var lookupError by remember { mutableStateOf<String?>(null) }

    val triggerLookup: (String) -> Unit = { code ->
        val trimmed = code.trim()
        if (trimmed.isEmpty()) {
            lookupError = "請先輸入股票代碼"
        } else {
            val requestId = ++lookupRequestId
            isLookingUp = true
            lookupError = null
            onLookupQuote(trimmed) { result ->
                if (requestId != lookupRequestId) return@onLookupQuote
                isLookingUp = false
                result.onSuccess { quote ->
                    fetchedQuote = quote
                    customName = quote.name
                    lookupError = null
                }.onFailure { err ->
                    lookupError = err.message ?: "查詢失敗，請確認代碼與網路"
                }
            }
        }
    }

    val parsedShares = sharesText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    val parsedLotShares = remember(lotSharesText) {
        StockValuationCalculator.parseLotSharesSpec(lotSharesText)
    }
    val parsedLotSum = remember(parsedLotShares) { parsedLotShares.sum() }
    val isPerLotActive = parsedLotShares.size >= 2 &&
        parsedShares > 0.0 &&
        abs(parsedLotSum - parsedShares) <= 0.001

    val lotImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isScanningLotOcr = true
        lotOcrStatusMessage = null
        lotOcrIsError = false
        val shouldAppend = appendNextLotScan
        val existingLots = if (shouldAppend) StockValuationCalculator.parseLotSharesSpec(lotSharesText) else emptyList()
        val expectedRemaining = parsedShares.takeIf { it > 0.0 }?.let { total ->
            if (shouldAppend) (total - existingLots.sum()).takeIf { it > 0.0 } else total
        }
        coroutineScope.launch {
            StockScreenshotOcrEngine.recognizeLotSharesDetail(
                context = context,
                imageUri = uri,
                expectedTotalShares = expectedRemaining
            ).onSuccess { result ->
                isScanningLotOcr = false
                if (result.lotShares.isEmpty()) {
                    lotOcrIsError = true
                    lotOcrStatusMessage = result.warnings.firstOrNull()
                        ?: "未辨識到分批股數，請確認截圖包含各筆零股的「股數」欄"
                } else {
                    val merged = existingLots + result.lotShares
                    lotSharesText = StockValuationCalculator.formatLotSharesSpec(merged)
                    val mergedSum = merged.sum()
                    if (sharesText.isBlank()) {
                        sharesText = formatNumberInput(mergedSum)
                    }
                    // 啟用分批精算後，若原先有固定市值校準微調且合計相符，避免重複扣減
                    if (merged.size >= 2 && parsedShares > 0.0 && abs(mergedSum - parsedShares) <= 0.001) {
                        savedMarketValueAdjustmentTwd = 0L
                    }
                    lotOcrIsError = false
                    lotOcrStatusMessage = buildString {
                        append(if (shouldAppend) "已追加辨識 " else "已辨識 ")
                        append("${result.lotShares.size} 筆（共 ${merged.size} 筆，合計 ${formatNumberInput(mergedSum)} 股）")
                        if (parsedShares > 0.0 && abs(mergedSum - parsedShares) <= 0.001) {
                            append(" ✓ 與總股數完全相符")
                        } else if (parsedShares > 0.0) {
                            append(" · 尚差 ${formatNumberInput(abs(parsedShares - mergedSum))} 股，可點「追加截圖」")
                        }
                    }
                }
            }.onFailure { err ->
                isScanningLotOcr = false
                lotOcrIsError = true
                lotOcrStatusMessage = "本機 OCR 辨識失敗：${err.message ?: "請稍後重試"}"
            }
        }
    }

    val parsedTotalCost = totalCostText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    val parsedAvgCostInput = avgCostText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0

    // 保留完整 Double 精度以確保反算總成本精準一致
    val effectiveAvgCost = when (costInputMode) {
        StockCostInputMode.TOTAL_COST -> StockValuationCalculator.calculateAverageCostFromTotalCost(
            totalCost = parsedTotalCost,
            shares = parsedShares
        )
        StockCostInputMode.AVERAGE_COST -> parsedAvgCostInput
    }
    val effectiveTotalCost = when (costInputMode) {
        StockCostInputMode.TOTAL_COST -> parsedTotalCost
        StockCostInputMode.AVERAGE_COST -> StockValuationCalculator.calculateTotalCostFromAverageCost(
            averageCost = parsedAvgCostInput,
            shares = parsedShares
        )
    }

    val activeCurrency = fetchedQuote?.currency ?: initialHolding?.currency ?: "TWD"
    val activeRate = fetchedQuote?.exchangeRateToTwd ?: initialHolding?.exchangeRateToTwd ?: 1.0

    val baseEntity = fetchedQuote?.let { q ->
        if (parsedShares > 0.0 && q.price > 0.0) {
            StockHoldingEntity(
                symbol = symbolInput.trim().ifBlank { q.inputSymbol },
                resolvedSymbol = q.resolvedSymbol,
                name = customName.ifBlank { q.name },
                shares = parsedShares,
                averageCost = effectiveAvgCost,
                lastPrice = q.price,
                previousClose = q.previousClose,
                currency = q.currency,
                exchangeRateToTwd = q.exchangeRateToTwd,
                marketValueAdjustmentTwd = 0L,
                pnlAdjustmentTwd = 0L,
                lotSharesSpec = lotSharesText
            )
        } else {
            null
        }
    }
    val rawPreviewValuation = baseEntity?.let { StockValuationCalculator.evaluate(it, valuationConfig) }
    val parsedBrokerageTargetMarketValue = brokerageTargetMarketValueText.toLongOrNull()?.takeIf { it >= 0L }
    val effectiveMarketValueAdjustmentTwd = if (
        parsedBrokerageTargetMarketValue != null &&
        rawPreviewValuation != null &&
        rawPreviewValuation.marketValueTwd > 0L
    ) {
        StockValuationCalculator.calculateMarketValueAdjustment(
            targetBrokerageMarketValueTwd = parsedBrokerageTargetMarketValue,
            rawMarketValueTwd = rawPreviewValuation.marketValueTwd
        )
    } else {
        savedMarketValueAdjustmentTwd
    }

    // 先套用市值校準，再計算損益微調，避免市值差額在損益中被重複扣減
    val mvCalibratedValuation = baseEntity?.let {
        StockValuationCalculator.evaluate(
            it.copy(
                marketValueAdjustmentTwd = effectiveMarketValueAdjustmentTwd,
                pnlAdjustmentTwd = 0L
            ),
            valuationConfig
        )
    }
    val savedDisplayValuation = baseEntity?.let {
        StockValuationCalculator.evaluate(
            it.copy(
                marketValueAdjustmentTwd = savedMarketValueAdjustmentTwd,
                pnlAdjustmentTwd = savedPnlAdjustmentTwd
            ),
            valuationConfig
        )
    }
    val parsedBrokerageTargetPnl = brokerageTargetPnlText.toLongOrNull()
    val effectivePnlAdjustmentTwd = when {
        parsedBrokerageTargetPnl != null &&
            mvCalibratedValuation != null &&
            mvCalibratedValuation.hasCostBasis -> {
            StockValuationCalculator.calculatePnlAdjustment(
                targetBrokeragePnlTwd = parsedBrokerageTargetPnl,
                rawUnrealizedPnlTwd = mvCalibratedValuation.unrealizedPnlTwd
            )
        }
        // 若原本已校準過損益、這次只補填「券商市值」，自動重算損益微調以保持原本已對齊的累積損益
        parsedBrokerageTargetMarketValue != null &&
            savedPnlAdjustmentTwd != 0L &&
            savedDisplayValuation != null &&
            mvCalibratedValuation != null &&
            mvCalibratedValuation.hasCostBasis -> {
            StockValuationCalculator.calculatePnlAdjustment(
                targetBrokeragePnlTwd = savedDisplayValuation.unrealizedPnlTwd,
                rawUnrealizedPnlTwd = mvCalibratedValuation.unrealizedPnlTwd
            )
        }
        else -> savedPnlAdjustmentTwd
    }
    val previewValuation = baseEntity?.let {
        StockValuationCalculator.evaluate(
            it.copy(
                marketValueAdjustmentTwd = effectiveMarketValueAdjustmentTwd,
                pnlAdjustmentTwd = effectivePnlAdjustmentTwd
            ),
            valuationConfig
        )
    }
    val previewMarketValueTwd = previewValuation?.marketValueTwd

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialHolding == null) "新增股票持股" else "編輯股票持股") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "支援台股上市/上櫃（例：2330、0050、0056）與美股（例：AAPL、NVDA）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 常用代碼快速填入
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickStockSymbols.forEach { code ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ext.sageLight)
                                .clickable {
                                    symbolInput = code
                                    triggerLookup(code)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = code,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = ext.sageDark
                            )
                        }
                    }
                }

                // 代碼輸入 + 查詢現價按鈕
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = symbolInput,
                        onValueChange = {
                            val sanitized = it.uppercase().take(20)
                            symbolInput = sanitized
                            if (fetchedQuote?.inputSymbol != sanitized.trim()) {
                                fetchedQuote = null
                            }
                            lookupError = null
                        },
                        label = { Text("股票代碼") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground
                        )
                    )

                    OutlinedButton(
                        onClick = { triggerLookup(symbolInput) },
                        enabled = !isLookingUp && !isSubmitting && symbolInput.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(54.dp)
                    ) {
                        if (isLookingUp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ext.sageDark
                            )
                        } else {
                            Text("查現價", color = ext.sageDark)
                        }
                    }
                }

                if (lookupError != null) {
                    Text(
                        text = lookupError.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.expense
                    )
                }

                // 即時報價預覽卡
                fetchedQuote?.let { quote ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ext.sageLight)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${quote.inputSymbol} ${quote.name}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${quote.currency} ${String.format(Locale.US, "%.2f", quote.price)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ext.sageDark
                            )
                        }
                        if (quote.currency != "TWD") {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "匯率參考：1 ${quote.currency} ≈ ${String.format(Locale.US, "%.2f", quote.exchangeRateToTwd)} TWD",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (previewMarketValueTwd != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "試算現值：${DateAndCurrencyUtils.formatAmount(previewMarketValueTwd)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it.take(40) },
                    label = { Text("股票名稱（查詢後自動帶入，可自訂）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )

                OutlinedTextField(
                    value = sharesText,
                    onValueChange = { input ->
                        sharesText = filterDecimalInput(input)
                    },
                    label = { Text("持有股數（1 張 = 1000 股，支援零股）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )

                // 分批零股明細（選填，支援截圖本機 OCR 自動辨識，完全貼齊券商逐筆無條件捨去算法）
                if (activeCurrency.equals("TWD", ignoreCase = true)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.contentCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "分批零股明細（選填・防差1元）",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (showScreenshotOcr) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(ext.sageLight)
                                            .clickable(enabled = !isScanningLotOcr && !isSubmitting) {
                                                appendNextLotScan = false
                                                lotImagePickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                            .padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isScanningLotOcr) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(13.dp),
                                                strokeWidth = 2.dp,
                                                color = ext.sageDark
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.DocumentScanner,
                                                contentDescription = "截圖辨識分批股數（測試版）",
                                                tint = ext.sageDark,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isScanningLotOcr) "辨識中..." else "截圖辨識(測試)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = ext.sageDark
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = lotSharesText,
                                onValueChange = { input ->
                                    lotSharesText = input.take(500)
                                    lotOcrStatusMessage = null
                                },
                                label = { Text("各筆股數（逗號或空白分隔，如 4, 4, 4, 4, 5, 5）") },
                                singleLine = false,
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ext.headerBackground
                                )
                            )

                            if (lotOcrStatusMessage != null) {
                                Text(
                                    text = lotOcrStatusMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = if (lotOcrIsError) ext.expense else ext.sageDark
                                )
                            }

                            if (parsedLotShares.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = when {
                                            isPerLotActive ->
                                                "已啟用分批精算：共 ${parsedLotShares.size} 筆（合計 ${formatNumberInput(parsedLotSum)} 股）"
                                            parsedLotShares.size < 2 ->
                                                "至少需 2 筆分批才啟用逐筆計算（目前 ${parsedLotShares.size} 筆）"
                                            else ->
                                                "分批合計 ${formatNumberInput(parsedLotSum)} 股 ≠ 總股數 ${formatNumberInput(parsedShares)} 股"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPerLotActive) ext.sageDark else ext.expense,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (parsedShares <= 0.0 || abs(parsedLotSum - parsedShares) > 0.001) {
                                        Text(
                                            text = "套用總股數 (${formatNumberInput(parsedLotSum)})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = ext.sageDark,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(ext.sageLight)
                                                .clickable {
                                                    sharesText = formatNumberInput(parsedLotSum)
                                                    if (parsedLotShares.size >= 2) {
                                                        savedMarketValueAdjustmentTwd = 0L
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (showScreenshotOcr) {
                                        Text(
                                            text = "+ 追加下一張截圖",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = ext.sageDark,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(ext.sageLight)
                                                .clickable(enabled = !isScanningLotOcr) {
                                                    appendNextLotScan = true
                                                    lotImagePickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Text(
                                        text = "清除",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ext.expense,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                lotSharesText = ""
                                                lotOcrStatusMessage = null
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = if (showScreenshotOcr) {
                                        "可手動輸入或上傳券商「單檔庫存明細」截圖自動辨識（測試版，辨識不一定成功，套用前請核對）。"
                                    } else {
                                        "定期定額／零股分批買進時，填入各筆股數即可比照券商逐筆無條件捨去，不再差 1 元。"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 成本輸入模式切換、即時損益試算與券商市值／損益校準
                StockHoldingCostAndCalibrationSection(
                    costInputMode = costInputMode,
                    totalCostText = totalCostText,
                    avgCostText = avgCostText,
                    activeCurrency = activeCurrency,
                    activeRate = activeRate,
                    parsedShares = parsedShares,
                    effectiveAvgCost = effectiveAvgCost,
                    effectiveTotalCost = effectiveTotalCost,
                    previewValuation = previewValuation,
                    rawPreviewValuation = rawPreviewValuation,
                    valuationConfig = valuationConfig,
                    effectiveMarketValueAdjustmentTwd = effectiveMarketValueAdjustmentTwd,
                    effectivePnlAdjustmentTwd = effectivePnlAdjustmentTwd,
                    savedMarketValueAdjustmentTwd = savedMarketValueAdjustmentTwd,
                    savedPnlAdjustmentTwd = savedPnlAdjustmentTwd,
                    brokerageTargetMarketValueText = brokerageTargetMarketValueText,
                    brokerageTargetPnlText = brokerageTargetPnlText,
                    onSwitchCostInputMode = { mode ->
                        if (costInputMode != mode) {
                            if (mode == StockCostInputMode.AVERAGE_COST) {
                                if (effectiveAvgCost > 0.0) {
                                    avgCostText = formatNumberInput(effectiveAvgCost)
                                }
                            } else {
                                if (effectiveTotalCost > 0.0) {
                                    totalCostText = formatTotalCostInput(
                                        effectiveTotalCost,
                                        isTwd = activeCurrency == "TWD"
                                    )
                                }
                            }
                            costInputMode = mode
                        }
                    },
                    onTotalCostChange = { totalCostText = it },
                    onAvgCostChange = { avgCostText = it },
                    onBrokerageTargetMarketValueChange = { brokerageTargetMarketValueText = it },
                    onBrokerageTargetPnlChange = { brokerageTargetPnlText = it },
                    onClearSavedCalibration = {
                        savedMarketValueAdjustmentTwd = 0L
                        savedPnlAdjustmentTwd = 0L
                    }
                )

                // 配息與資產配置進階設定（選填）
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.contentCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "配息與資產配置設定（選填）",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = custodianBankText,
                            onValueChange = { custodianBankText = it.take(40) },
                            label = { Text("保管銀行（跨行匯費判斷用）") },
                            placeholder = { Text("例：中國信託、華南銀行") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QuickCustodianBanks.forEach { bank ->
                                val selected = custodianBankText.trim() == bank
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) ext.headerBackground else ext.sageLight)
                                        .clickable {
                                            custodianBankText = if (selected) "" else bank
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = bank,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (selected) Color.White else ext.sageDark
                                    )
                                }
                            }
                        }

                        Text(
                            text = "配息頻率",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val freqOptions = listOf<Pair<String?, String>>(null to "未設定") +
                                DividendFrequency.entries.map { it.storageKey to it.label }
                            freqOptions.forEach { option ->
                                val selected = dividendFrequencyKey == option.first
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) ext.headerBackground else ext.sageLight)
                                        .clickable { dividendFrequencyKey = option.first }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = option.second,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else ext.sageDark
                                    )
                                }
                            }
                        }

                        Text(
                            text = "資產配置分類（預設依代碼自動辨識 ETF / 個股）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val classOptions = listOf<Pair<String?, String>>(
                                null to "自動判斷",
                                AssetAllocationClass.ETF.storageKey to "ETF",
                                AssetAllocationClass.TW_STOCK.storageKey to "個股"
                            )
                            classOptions.forEach { option ->
                                val selected = assetClassOverrideKey == option.first
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) ext.headerBackground else ext.sageLight)
                                        .clickable { assetClassOverrideKey = option.first }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = option.second,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else ext.sageDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    isSubmitting = true
                    onConfirm(
                        symbolInput,
                        customName,
                        parsedShares,
                        effectiveAvgCost,
                        effectiveMarketValueAdjustmentTwd,
                        effectivePnlAdjustmentTwd,
                        lotSharesText,
                        custodianBankText.trim().ifEmpty { null },
                        dividendFrequencyKey,
                        assetClassOverrideKey,
                        fetchedQuote
                    ) {
                        isSubmitting = false
                    }
                },
                enabled = symbolInput.isNotBlank() && parsedShares > 0.0 && !isLookingUp && !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text(if (isSubmitting) "儲存中..." else "儲存並抓現值", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("取消")
            }
        }
    )
}
