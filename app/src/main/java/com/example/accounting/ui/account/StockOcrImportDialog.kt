package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.repository.AccountingRepository
import com.example.accounting.domain.ocr.StockPortfolioOcrResult
import com.example.accounting.ui.theme.AccountingTheme
import java.util.Locale

private class EditableOcrStockItem(
    initialSelected: Boolean,
    initialSymbol: String,
    initialName: String,
    initialShares: String,
    initialPrice: Double?,
    initialAvgCost: Double?,
    initialTotalCost: String,
    initialMarketValue: String,
    initialPnl: String,
    val isExisting: Boolean,
    val note: String
) {
    var selected by mutableStateOf(initialSelected)
    var symbol by mutableStateOf(initialSymbol)
    var name by mutableStateOf(initialName)
    var sharesText by mutableStateOf(initialShares)
    val recognizedPrice: Double? = initialPrice
    val recognizedAvgCost: Double? = initialAvgCost
    var totalCostText by mutableStateOf(initialTotalCost)
    var marketValueText by mutableStateOf(initialMarketValue)
    var pnlText by mutableStateOf(initialPnl)
}

@Composable
fun StockOcrImportDialog(
    result: StockPortfolioOcrResult,
    existingHoldings: List<StockHoldingEntity>,
    onPickAnotherImage: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (
        requests: List<AccountingRepository.StockOcrImportRequest>,
        applyBrokerageCalibration: Boolean,
        onFinished: () -> Unit
    ) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val existingSymbols = remember(existingHoldings) {
        existingHoldings.map { it.symbol.uppercase() }.toSet()
    }

    val editableItems = remember(result) {
        mutableStateListOf<EditableOcrStockItem>().apply {
            result.items.forEach { item ->
                val isExisting = item.symbol.uppercase() in existingSymbols
                val existingName = existingHoldings.firstOrNull {
                    it.symbol.equals(item.symbol, ignoreCase = true)
                }?.name.orEmpty()
                add(
                    EditableOcrStockItem(
                        initialSelected = item.shares != null && item.shares > 0.0,
                        initialSymbol = item.symbol,
                        initialName = item.name.ifBlank { existingName },
                        initialShares = item.shares?.let { formatOcrDecimal(it) }.orEmpty(),
                        initialPrice = item.price,
                        initialAvgCost = item.averageCost,
                        initialTotalCost = item.totalCostTwd?.toString().orEmpty(),
                        initialMarketValue = item.marketValueTwd?.toString().orEmpty(),
                        initialPnl = item.unrealizedPnlTwd?.toString().orEmpty(),
                        isExisting = isExisting,
                        note = item.note
                    )
                )
            }
        }
    }

    val hasAnyCalibrationData = editableItems.any {
        it.marketValueText.isNotBlank() || it.pnlText.isNotBlank()
    }
    var applyCalibration by remember(result) { mutableStateOf(hasAnyCalibrationData) }
    var showRawText by remember { mutableStateOf(result.items.isEmpty()) }
    var isApplying by remember { mutableStateOf(false) }

    val validSelectedRequests = editableItems.mapNotNull { item ->
        if (!item.selected) return@mapNotNull null
        val code = item.symbol.trim().uppercase()
        val shares = item.sharesText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        if (code.isEmpty() || shares == null) return@mapNotNull null
        AccountingRepository.StockOcrImportRequest(
            symbol = code,
            name = item.name.trim(),
            shares = shares,
            price = item.recognizedPrice,
            averageCost = item.recognizedAvgCost,
            totalCostTwd = item.totalCostText.toLongOrNull()?.takeIf { it > 0L },
            marketValueTwd = item.marketValueText.toLongOrNull()?.takeIf { it > 0L },
            unrealizedPnlTwd = item.pnlText.toLongOrNull()
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = ext.sageDark,
                    modifier = Modifier.size(22.dp)
                )
                Text("截圖辨識結果")
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ext.expense.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "測試版",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.expense
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 本機隱私與測試版提醒
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.sageLight)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = ext.sageDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "測試版（全程手機本機離線辨識，不上傳截圖）：各家券商版面差異較大，辨識不一定會成功，套用前請務必核對各項數字。",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.sageDark
                    )
                }

                if (result.detectedHeaders.isNotEmpty()) {
                    Text(
                        text = "已偵測表頭欄位：${result.detectedHeaders.joinToString("、")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                result.warnings.forEach { warning ->
                    Text(
                        text = "提醒：$warning",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.expense
                    )
                }

                if (editableItems.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.contentCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "未能從這張截圖辨識出股票資料",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "建議擷取包含「股票代碼（如 0050、2330）」與「持有股數」的完整券商庫存畫面後再試一次。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onPickAnotherImage,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("改選其他截圖")
                            }
                        }
                    }
                } else {
                    if (hasAnyCalibrationData) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.contentCard)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "同步對齊券商市值與累積損益",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "自動依截圖上的市值與損益寫入校準微調",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = applyCalibration,
                                onCheckedChange = { applyCalibration = it },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = ext.headerBackground,
                                    checkedThumbColor = Color.White
                                )
                            )
                        }
                    }

                    editableItems.forEach { item ->
                        OcrStockPreviewCard(
                            item = item,
                            showCalibrationFields = applyCalibration
                        )
                    }

                    OutlinedButton(
                        onClick = onPickAnotherImage,
                        enabled = !isApplying,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("重新選擇截圖")
                    }
                }

                // 可展開檢視原始辨識文字，方便核對
                if (result.rawLines.isNotEmpty()) {
                    HorizontalDivider(color = ext.subtleDivider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showRawText = !showRawText }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "檢視 OCR 原始文字（${result.rawLines.size} 列）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (showRawText) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (showRawText) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ext.contentCard,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = result.rawLines.joinToString("\n"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isApplying || validSelectedRequests.isEmpty()) return@Button
                    isApplying = true
                    onConfirm(validSelectedRequests, applyCalibration) {
                        isApplying = false
                    }
                },
                enabled = !isApplying && validSelectedRequests.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                if (isApplying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("套用中...", color = Color.White)
                } else {
                    Text("套用所選 (${validSelectedRequests.size})", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isApplying) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun OcrStockPreviewCard(
    item: EditableOcrStockItem,
    showCalibrationFields: Boolean
) {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Checkbox(
                        checked = item.selected,
                        onCheckedChange = { item.selected = it },
                        colors = CheckboxDefaults.colors(checkedColor = ext.headerBackground)
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.symbol.ifBlank { "未命名代碼" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (item.isExisting) ext.sageLight else ext.headerBackground.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (item.isExisting) "更新既有" else "新增持股",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                            }
                        }
                        if (item.note.isNotBlank() || item.recognizedPrice != null) {
                            val priceNote = item.recognizedPrice?.let {
                                "截圖價 ${String.format(Locale.US, "%.2f", it)}"
                            }.orEmpty()
                            val combined = listOf(priceNote, item.note).filter { it.isNotBlank() }.joinToString(" · ")
                            Text(
                                text = combined,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = item.symbol,
                    onValueChange = { item.symbol = it.uppercase().take(20) },
                    label = { Text("代碼") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.9f),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )
                OutlinedTextField(
                    value = item.name,
                    onValueChange = { item.name = it.take(30) },
                    label = { Text("名稱") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.3f),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = item.sharesText,
                    onValueChange = { input ->
                        item.sharesText = filterOcrDecimal(input)
                    },
                    label = { Text("持有股數 *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )
                OutlinedTextField(
                    value = item.totalCostText,
                    onValueChange = { input ->
                        item.totalCostText = input.filter { it.isDigit() }.take(10)
                    },
                    label = { Text("總成本 NT$") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                )
            }

            if (showCalibrationFields) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = item.marketValueText,
                        onValueChange = { input ->
                            item.marketValueText = input.filter { it.isDigit() }.take(10)
                        },
                        label = { Text("券商市值") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                    )
                    OutlinedTextField(
                        value = item.pnlText,
                        onValueChange = { input ->
                            item.pnlText = filterOcrSignedInt(input)
                        },
                        label = { Text("累積損益") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                    )
                }
            }
        }
    }
}

private fun formatOcrDecimal(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }
}

private fun filterOcrDecimal(input: String): String {
    var dotSeen = false
    return buildString {
        input.forEach { ch ->
            if (length >= 12) return@forEach
            when {
                ch.isDigit() -> append(ch)
                ch == '.' && !dotSeen -> {
                    dotSeen = true
                    append(ch)
                }
            }
        }
    }
}

private fun filterOcrSignedInt(input: String): String {
    return buildString {
        input.forEachIndexed { idx, ch ->
            if (length >= 10) return@forEachIndexed
            when {
                ch == '-' && idx == 0 && isEmpty() -> append(ch)
                ch.isDigit() -> append(ch)
            }
        }
    }
}
