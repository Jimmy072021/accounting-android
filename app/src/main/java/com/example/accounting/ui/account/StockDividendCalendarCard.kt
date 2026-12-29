package com.example.accounting.ui.account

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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.entity.StockDividendEntity
import com.example.accounting.data.local.entity.StockHoldingEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.domain.calculator.AnnualDividendSummary
import com.example.accounting.domain.calculator.StockDividendCalculator
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

@Composable
internal fun StockDividendCalendarCard(
    dividends: List<StockDividendEntity>,
    holdingsById: Map<Long, StockHoldingEntity>,
    annualSummary: AnnualDividendSummary,
    hasHoldings: Boolean,
    onAddDividend: () -> Unit,
    onEditDividend: (StockDividendEntity) -> Unit,
    onDeleteDividend: (StockDividendEntity) -> Unit,
    onMarkReceived: (StockDividendEntity) -> Unit,
    onUnmarkReceived: (StockDividendEntity) -> Unit,
    onReinvestDividend: (StockDividendEntity) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var showAll by remember { mutableStateOf(false) }

    val sortedDividends = remember(dividends) {
        dividends.sortedWith(
            compareBy<StockDividendEntity> { it.isReceived }
                .thenByDescending { it.exDividendDate }
        )
    }
    val visibleDividends = if (showAll) sortedDividends else sortedDividends.take(4)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ext.sageLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Savings,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "除權息／配息日曆",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${annualSummary.year} 年度股利與跨行匯費追蹤",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (hasHoldings) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ext.sageLight)
                            .clickable(onClick = onAddDividend)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "新增配息",
                            tint = ext.sageDark,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "新增配息",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 年度配息摘要列
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${annualSummary.year}年實領淨額 (${annualSummary.receivedCount}筆)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(annualSummary.receivedNetTwd),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ext.income
                    )
                    if (annualSummary.totalFeesTwd > 0L) {
                        Text(
                            text = "已扣匯費/保費 ${DateAndCurrencyUtils.formatAmount(annualSummary.totalFeesTwd)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "預估待領 (${annualSummary.estimatedCount}筆)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = DateAndCurrencyUtils.formatAmount(annualSummary.estimatedNetTwd),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ext.sageDark
                    )
                }
            }

            if (sortedDividends.isEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "尚未登錄除權息紀錄。新增配息後可試算跨行匯費與二代健保、一鍵入帳，並自動計入持股含息總報酬率。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                visibleDividends.forEachIndexed { idx, div ->
                    val holding = holdingsById[div.holdingId]
                    StockDividendRowItem(
                        dividend = div,
                        holding = holding,
                        onEdit = { onEditDividend(div) },
                        onDelete = { onDeleteDividend(div) },
                        onMarkReceived = { onMarkReceived(div) },
                        onUnmarkReceived = { onUnmarkReceived(div) },
                        onReinvest = { onReinvestDividend(div) }
                    )
                    if (idx < visibleDividends.lastIndex) {
                        HorizontalDivider(
                            color = ext.subtleDivider,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }

                if (sortedDividends.size > 4) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (showAll) "收合清單" else "查看全部 ${sortedDividends.size} 筆配息紀錄",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAll = !showAll }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StockDividendRowItem(
    dividend: StockDividendEntity,
    holding: StockHoldingEntity?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMarkReceived: () -> Unit,
    onUnmarkReceived: () -> Unit,
    onReinvest: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val holdingTitle = holding?.name?.takeIf { it.isNotBlank() && it != dividend.symbol }
        ?.let { "${dividend.symbol} $it" }
        ?: dividend.symbol
    val exDateStr = DateAndCurrencyUtils.formatFullDate(dividend.exDividendDate)
    val payDateStr = dividend.paymentDate?.let { DateAndCurrencyUtils.formatFullDate(it) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = holdingTitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (dividend.isReceived) ext.income.copy(alpha = 0.14f) else ext.sageLight
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = when {
                                dividend.isReinvested -> "已再投入"
                                dividend.isReceived -> "已入帳"
                                else -> "預估"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (dividend.isReceived) ext.income else ext.sageDark
                        )
                    }
                }
                Text(
                    text = buildString {
                        append("除息 $exDateStr")
                        if (payDateStr != null) append(" · 發放 $payDateStr")
                        append(" · ${dividend.sharesHeldAtExDate}股 × ${String.format(Locale.US, "%.2f", dividend.dividendPerShare)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val feeAndBankLine = buildList {
                    if (dividend.remittanceFee > 0L) add("匯費 -${dividend.remittanceFee}")
                    if (dividend.healthInsuranceFee > 0L) add("二代健保 -${dividend.healthInsuranceFee}")
                    holding?.custodianBank?.takeIf { it.isNotBlank() }?.let { add("保管行：$it") }
                    if (dividend.isReinvested && dividend.reinvestedShares != null) {
                        add("再買進 +${dividend.reinvestedShares}股")
                    }
                }.joinToString(" · ")
                if (feeAndBankLine.isNotEmpty()) {
                    Text(
                        text = feeAndBankLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = DateAndCurrencyUtils.formatAmount(dividend.netAmount),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (dividend.isReceived) ext.income else MaterialTheme.colorScheme.onSurface
                )
                if (dividend.grossAmount != dividend.netAmount) {
                    Text(
                        text = "稅前 ${DateAndCurrencyUtils.formatAmount(dividend.grossAmount, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!dividend.isReceived) {
                    DividendActionChip(
                        label = "標記入帳",
                        icon = Icons.Rounded.CheckCircle,
                        containerColor = ext.headerBackground,
                        contentColor = Color.White,
                        onClick = onMarkReceived
                    )
                } else {
                    if (!dividend.isReinvested) {
                        DividendActionChip(
                            label = "股利再投入",
                            icon = Icons.Rounded.Replay,
                            containerColor = ext.sageLight,
                            contentColor = ext.sageDark,
                            onClick = onReinvest
                        )
                    }
                    DividendActionChip(
                        label = "取消入帳",
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        containerColor = ext.expense.copy(alpha = 0.12f),
                        contentColor = ext.expense,
                        onClick = onUnmarkReceived
                    )
                }
            }

            Row {
                if (!dividend.isReceived) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "編輯配息",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "刪除配息",
                        tint = ext.expense.copy(alpha = 0.85f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DividendActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StockDividendEditorDialog(
    holdings: List<StockHoldingEntity>,
    initialDividend: StockDividendEntity?,
    onDismiss: () -> Unit,
    onConfirm: (
        id: Long,
        holdingId: Long,
        exDividendDate: Long,
        paymentDate: Long?,
        sharesHeldAtExDate: Long,
        dividendPerShare: Double,
        remittanceFee: Long,
        healthInsuranceFee: Long,
        note: String
    ) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val initialHolding = remember(holdings, initialDividend) {
        holdings.firstOrNull { it.id == initialDividend?.holdingId } ?: holdings.firstOrNull()
    }
    var selectedHoldingId by remember(initialDividend?.id) {
        mutableLongStateOf(initialHolding?.id ?: 0L)
    }
    val selectedHolding = holdings.firstOrNull { it.id == selectedHoldingId }

    var exDividendDate by remember(initialDividend?.id) {
        mutableLongStateOf(
            initialDividend?.exDividendDate ?: DateAndCurrencyUtils.localDateToTimestamp(
                DateAndCurrencyUtils.currentDate()
            )
        )
    }
    var paymentDate by remember(initialDividend?.id) {
        mutableStateOf(initialDividend?.paymentDate)
    }
    var sharesText by remember(initialDividend?.id) {
        mutableStateOf(
            initialDividend?.sharesHeldAtExDate?.toString()
                ?: initialHolding?.shares?.toLong()?.takeIf { it > 0L }?.toString()
                ?: ""
        )
    }
    var divPerShareText by remember(initialDividend?.id) {
        mutableStateOf(
            initialDividend?.dividendPerShare?.takeIf { it > 0.0 }?.toString().orEmpty()
        )
    }
    var remittanceFeeText by remember(initialDividend?.id) {
        mutableStateOf((initialDividend?.remittanceFee ?: 10L).toString())
    }
    var nhiFeeText by remember(initialDividend?.id) {
        mutableStateOf((initialDividend?.healthInsuranceFee ?: 0L).toString())
    }
    var noteText by remember(initialDividend?.id) {
        mutableStateOf(initialDividend?.note.orEmpty())
    }

    var pickingExDate by remember { mutableStateOf(false) }
    var pickingPayDate by remember { mutableStateOf(false) }

    val parsedShares = sharesText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val parsedDivPerShare = divPerShareText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    val estimatedGross = StockDividendCalculator.estimateGrossDividendTwd(parsedShares, parsedDivPerShare)
    val suggestedNhi = StockDividendCalculator.estimateHealthInsuranceFeeTwd(estimatedGross)
    val parsedRemittance = remittanceFeeText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val parsedNhi = nhiFeeText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val previewNet = StockDividendCalculator.calculateNetDividendTwd(
        grossAmountTwd = estimatedGross,
        remittanceFeeTwd = parsedRemittance,
        healthInsuranceFeeTwd = parsedNhi
    )

    if (pickingExDate) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = exDividendDate)
        DatePickerDialog(
            onDismissRequest = { pickingExDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val local = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
                            exDividendDate = DateAndCurrencyUtils.localDateToTimestamp(local)
                        }
                        pickingExDate = false
                    }
                ) { Text("確定") }
            },
            dismissButton = {
                TextButton(onClick = { pickingExDate = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (pickingPayDate) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = paymentDate ?: exDividendDate
        )
        DatePickerDialog(
            onDismissRequest = { pickingPayDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val local = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
                            paymentDate = DateAndCurrencyUtils.localDateToTimestamp(local)
                        }
                        pickingPayDate = false
                    }
                ) { Text("確定") }
            },
            dismissButton = {
                TextButton(onClick = { pickingPayDate = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialDividend == null) "新增除權息紀錄" else "編輯除權息紀錄") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "選擇持股",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    holdings.forEach { h ->
                        val selected = h.id == selectedHoldingId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) ext.headerBackground else ext.sageLight)
                                .clickable {
                                    selectedHoldingId = h.id
                                    if (initialDividend == null) {
                                        sharesText = h.shares.toLong().takeIf { it > 0L }?.toString().orEmpty()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${h.symbol} ${h.name}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) Color.White else ext.sageDark
                            )
                        }
                    }
                }

                selectedHolding?.custodianBank?.takeIf { it.isNotBlank() }?.let { bank ->
                    Text(
                        text = "保管銀行：$bank（入帳若選同行帳戶可免 10 元跨行匯費）",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.sageDark
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.sageLight,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { pickingExDate = true }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "除息日",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.sageDark
                                )
                            }
                            Text(
                                text = DateAndCurrencyUtils.formatFullDate(exDividendDate),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { pickingPayDate = true }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "發放日（選填）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = paymentDate?.let { DateAndCurrencyUtils.formatFullDate(it) } ?: "未設定",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = sharesText,
                        onValueChange = { sharesText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("除息持有股數") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                    OutlinedTextField(
                        value = divPerShareText,
                        onValueChange = { raw ->
                            val filtered = raw.filter { ch -> ch.isDigit() || ch == '.' }
                            if (filtered.count { it == '.' } <= 1) divPerShareText = filtered
                        },
                        label = { Text("每股配息(元)") },
                        placeholder = { Text("例：1.07") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = remittanceFeeText,
                        onValueChange = { remittanceFeeText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("跨行匯費") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                    OutlinedTextField(
                        value = nhiFeeText,
                        onValueChange = { nhiFeeText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("二代健保") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0L to "同行免匯費 $0", 10L to "跨行 $10").forEach { (fee, label) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ext.sageLight)
                                .clickable { remittanceFeeText = fee.toString() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                    }
                    if (suggestedNhi > 0L) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ext.expense.copy(alpha = 0.14f))
                                .clickable { nhiFeeText = suggestedNhi.toString() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "套用 2.11% ($suggestedNhi)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.expense
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.sageLight.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "預估稅前 ${DateAndCurrencyUtils.formatAmount(estimatedGross)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "預估實領 ${DateAndCurrencyUtils.formatAmount(previewNet)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = ext.sageDark
                        )
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(120) },
                    label = { Text("備註（選填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        initialDividend?.id ?: 0L,
                        selectedHoldingId,
                        exDividendDate,
                        paymentDate,
                        parsedShares,
                        parsedDivPerShare,
                        parsedRemittance,
                        parsedNhi,
                        noteText
                    )
                },
                enabled = selectedHoldingId > 0L && parsedShares > 0L && parsedDivPerShare > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("儲存", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
internal fun MarkDividendReceivedDialog(
    dividend: StockDividendEntity,
    holding: StockHoldingEntity?,
    accounts: List<AccountWithBalance>,
    onDismiss: () -> Unit,
    onConfirm: (
        depositAccountId: Long?,
        remittanceFee: Long,
        healthInsuranceFee: Long,
        grossAmountOverride: Long?,
        createIncomeTransaction: Boolean
    ) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val eligibleAccounts = remember(accounts) {
        accounts.filter { !it.account.isLocked }
    }
    var selectedAccountId by remember(dividend.id, eligibleAccounts) {
        mutableStateOf(
            dividend.depositAccountId?.takeIf { id -> eligibleAccounts.any { it.account.id == id } }
                ?: eligibleAccounts.firstOrNull()?.account?.id
        )
    }
    var createIncomeTx by remember(dividend.id) { mutableStateOf(eligibleAccounts.isNotEmpty()) }
    var grossText by remember(dividend.id) { mutableStateOf(dividend.grossAmount.toString()) }
    var remittanceFeeText by remember(dividend.id) {
        val initAccount = eligibleAccounts.firstOrNull { it.account.id == selectedAccountId }?.account
        val suggested = if (!holding?.custodianBank.isNullOrBlank() && initAccount != null) {
            StockDividendCalculator.suggestRemittanceFeeTwd(
                custodianBank = holding.custodianBank,
                depositAccountName = initAccount.name,
                depositBankCode = initAccount.bankCode
            )
        } else {
            dividend.remittanceFee
        }
        mutableStateOf(suggested.toString())
    }
    var nhiFeeText by remember(dividend.id) {
        mutableStateOf(dividend.healthInsuranceFee.toString())
    }

    val parsedGross = grossText.toLongOrNull()?.coerceAtLeast(0L) ?: dividend.grossAmount
    val parsedRemittance = remittanceFeeText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val parsedNhi = nhiFeeText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val netPreview = StockDividendCalculator.calculateNetDividendTwd(parsedGross, parsedRemittance, parsedNhi)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("標記 ${dividend.symbol} 配息入帳") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!holding?.custodianBank.isNullOrBlank()) {
                    Text(
                        text = "此持股保管銀行：${holding?.custodianBank}（切換入帳帳戶會自動建議匯費）",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.sageDark
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (eligibleAccounts.isNotEmpty()) createIncomeTx = !createIncomeTx }
                ) {
                    Checkbox(
                        checked = createIncomeTx,
                        onCheckedChange = { if (eligibleAccounts.isNotEmpty()) createIncomeTx = it }
                    )
                    Text(
                        text = "自動建立股利收入交易並回補帳戶餘額",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (createIncomeTx && eligibleAccounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        eligibleAccounts.forEach { accItem ->
                            val selected = accItem.account.id == selectedAccountId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) ext.headerBackground else ext.sageLight)
                                    .clickable {
                                        selectedAccountId = accItem.account.id
                                        if (!holding?.custodianBank.isNullOrBlank()) {
                                            val autoFee = StockDividendCalculator.suggestRemittanceFeeTwd(
                                                custodianBank = holding.custodianBank,
                                                depositAccountName = accItem.account.name,
                                                depositBankCode = accItem.account.bankCode
                                            )
                                            remittanceFeeText = autoFee.toString()
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = accItem.account.name,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.White else ext.sageDark
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = grossText,
                    onValueChange = { grossText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("稅前股利總額 (NT$)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = remittanceFeeText,
                        onValueChange = { remittanceFeeText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("跨行匯費") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                    OutlinedTextField(
                        value = nhiFeeText,
                        onValueChange = { nhiFeeText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("二代健保") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.income.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "實際入帳淨額",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = DateAndCurrencyUtils.formatAmount(netPreview),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ext.income
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        selectedAccountId,
                        parsedRemittance,
                        parsedNhi,
                        parsedGross,
                        createIncomeTx
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("確認入帳", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
internal fun ReinvestDividendDialog(
    dividend: StockDividendEntity,
    holding: StockHoldingEntity?,
    onDismiss: () -> Unit,
    onConfirm: (reinvestedShares: Long, reinvestTotalCostOriginal: Double?) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val suggestedShares = remember(dividend, holding) {
        val price = holding?.lastPrice?.takeIf { it > 0.0 } ?: 0.0
        val rate = holding?.exchangeRateToTwd?.takeIf { it > 0.0 } ?: 1.0
        if (price > 0.0 && dividend.netAmount > 0L) {
            ((dividend.netAmount / rate) / price).toLong().coerceAtLeast(1L)
        } else {
            1L
        }
    }
    var sharesText by remember(dividend.id) { mutableStateOf(suggestedShares.toString()) }
    var totalCostText by remember(dividend.id) { mutableStateOf(dividend.netAmount.toString()) }

    val parsedShares = sharesText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val parsedCost = totalCostText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    val previewPair = remember(holding, parsedShares, parsedCost) {
        if (holding != null && parsedShares > 0L) {
            StockDividendCalculator.calculateReinvestedPosition(
                currentShares = holding.shares,
                currentAverageCost = holding.averageCost,
                reinvestedShares = parsedShares,
                reinvestTotalCostOriginal = BigDecimal.valueOf(parsedCost ?: dividend.netAmount.toDouble())
            )
        } else {
            null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("股利再投入（${dividend.symbol}）") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "將本次實領股利 ${DateAndCurrencyUtils.formatAmount(dividend.netAmount)} 再買進同標的，系統會自動累加股數並重算加權平均成本。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = sharesText,
                    onValueChange = { sharesText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("本次再投入買進股數") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                )
                OutlinedTextField(
                    value = totalCostText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { ch -> ch.isDigit() || ch == '.' }
                        if (filtered.count { it == '.' } <= 1) totalCostText = filtered
                    },
                    label = { Text("本次買進實際成本 (${holding?.currency ?: "TWD"})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.sageDark)
                )
                if (previewPair != null && holding != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.sageLight.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "更新後總股數：${previewPair.first.toPlainString()} 股（原 ${holding.shares.stripTrailingZeros().toPlainString()} 股）",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                            Text(
                                text = "更新後均價：${String.format(Locale.US, "%.2f", previewPair.second.toDouble())}（原 ${String.format(Locale.US, "%.2f", holding.averageCostDouble)}）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(parsedShares, parsedCost) },
                enabled = parsedShares > 0L,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("確認再投入", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
