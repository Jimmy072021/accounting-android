package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.accounting.data.local.CardRewardType
import com.example.accounting.data.local.entity.ManualRewardEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import kotlin.math.abs

private val DefaultPointNameSuggestions = listOf(
    "LINE POINTS",
    "小樹點",
    "玉山 e point",
    "OPENPOINT",
    "台新 Point",
    "街口幣",
    "P幣",
    "紅利點"
)

private val ManualRewardNotePresets = listOf(
    "原有餘額",
    "活動加碼",
    "首刷禮",
    "推薦獎勵",
    "點數兌換"
)

private val QuickManualAmounts = listOf(50L, 100L, 500L, 1_000L)

@Composable
fun ManualRewardRowCard(
    entry: ManualRewardEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val isPositive = entry.amount >= 0L
    val accentColor = if (isPositive) ext.income else ext.expense
    val badgeBg = if (isPositive) ext.sageLight else ext.expense.copy(alpha = 0.14f)

    val formattedAmount = when (entry.rewardType) {
        CardRewardType.CASHBACK -> DateAndCurrencyUtils.formatSignedAmount(entry.amount, showCurrency = true)
        else -> "${DateAndCurrencyUtils.formatSignedAmount(entry.amount, showCurrency = false)} 點"
    }

    val subtitle = buildList {
        add(DateAndCurrencyUtils.formatFullDate(entry.timestamp))
        if (entry.note.isNotBlank()) add(entry.note)
    }.joinToString(" · ")

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ext.contentCard,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onEdit)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPositive) Icons.Rounded.Add else Icons.Rounded.Remove,
                    contentDescription = if (isPositive) "增加回饋" else "扣減回饋",
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.effectiveRewardLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ext.sageLight)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (entry.rewardType == CardRewardType.CASHBACK) "現金回饋" else "點數",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.sageDark
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formattedAmount,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accentColor
            )

            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "編輯手動回饋",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "刪除手動回饋",
                    tint = ext.expense,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
fun ManualRewardEditorDialog(
    initialEntry: ManualRewardEntity?,
    suggestedPointNames: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (rewardType: CardRewardType, rewardName: String, signedAmount: Long, note: String) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val isEditing = initialEntry != null

    var isAddition by remember(initialEntry) {
        mutableStateOf((initialEntry?.amount ?: 1L) >= 0L)
    }
    var rewardType by remember(initialEntry) {
        mutableStateOf(
            initialEntry?.rewardType?.takeIf { it != CardRewardType.NONE } ?: CardRewardType.POINTS
        )
    }
    var rewardName by remember(initialEntry) {
        mutableStateOf(
            when {
                initialEntry != null -> initialEntry.rewardName
                suggestedPointNames.isNotEmpty() -> suggestedPointNames.first()
                else -> "LINE POINTS"
            }
        )
    }
    var amountInput by remember(initialEntry) {
        mutableStateOf(
            initialEntry?.amount?.let { abs(it).toString() } ?: ""
        )
    }
    var noteInput by remember(initialEntry) {
        mutableStateOf(initialEntry?.note ?: "")
    }

    val pointSuggestions = remember(suggestedPointNames) {
        (suggestedPointNames + DefaultPointNameSuggestions)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    val parsedAmount = amountInput.toLongOrNull() ?: 0L
    val signedAmount = if (isAddition) parsedAmount else -parsedAmount
    val effectiveLabel = rewardName.trim().ifBlank {
        if (rewardType == CardRewardType.CASHBACK) "現金回饋" else "點數"
    }
    val canConfirm = parsedAmount > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "編輯手動回饋" else "手動增加／調整回饋",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "可用於補登既有餘額、活動加碼、首刷禮或點數兌換扣減，會自動併入上方回饋總計。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 增減方向切換
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.contentCard)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val addSelected = isAddition
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (addSelected) ext.income else Color.Transparent)
                            .clickable { isAddition = true }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "增加回饋 (+)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (addSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (!addSelected) ext.expense else Color.Transparent)
                            .clickable { isAddition = false }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "扣減調整 (-)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (!addSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 回饋類型切換（點數 / 現金）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        CardRewardType.POINTS to "點數回饋",
                        CardRewardType.CASHBACK to "現金回饋"
                    ).forEach { (type, label) ->
                        val selected = rewardType == type
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) ext.sageLight else MaterialTheme.colorScheme.surface)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) ext.headerBackground else ext.subtleDivider,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    rewardType = type
                                    if (type == CardRewardType.POINTS && rewardName.isBlank()) {
                                        rewardName = pointSuggestions.firstOrNull() ?: "LINE POINTS"
                                    }
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (selected) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 點數名稱快選 + 輸入
                if (rewardType == CardRewardType.POINTS) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "點數名稱（相同名稱會自動加總在一起）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pointSuggestions.forEach { preset ->
                                val selected = rewardName.trim() == preset
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) ext.headerBackground else ext.sageLight)
                                        .clickable { rewardName = preset }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = preset,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else ext.sageDark
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = rewardName,
                            onValueChange = { if (it.length <= 24) rewardName = it },
                            label = { Text("點數名稱") },
                            placeholder = { Text("例如：LINE POINTS、小樹點、OPENPOINT") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ext.headerBackground,
                                unfocusedBorderColor = ext.subtleDivider
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = rewardName,
                        onValueChange = { if (it.length <= 24) rewardName = it },
                        label = { Text("項目名稱（選填）") },
                        placeholder = { Text("預設：現金回饋（可填如刷卡金、活動現金）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground,
                            unfocusedBorderColor = ext.subtleDivider
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 數量 / 金額輸入 + 快速增加
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(9)
                            amountInput = digits
                        },
                        label = {
                            Text(if (rewardType == CardRewardType.CASHBACK) "回饋金額 (NT$)" else "回饋點數 (點)")
                        },
                        placeholder = { Text("輸入大於 0 的整數") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground,
                            unfocusedBorderColor = ext.subtleDivider
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickManualAmounts.forEach { delta ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ext.contentCard)
                                    .border(1.dp, ext.subtleDivider, RoundedCornerShape(50))
                                    .clickable {
                                        val next = (parsedAmount + delta).coerceAtMost(999_999_999L)
                                        amountInput = next.toString()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "+${DateAndCurrencyUtils.formatAmount(delta, false)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = ext.sageDark
                                )
                            }
                        }
                    }
                }

                // 備註快選 + 輸入
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ManualRewardNotePresets.forEach { preset ->
                            val selected = noteInput == preset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) ext.sageLight else MaterialTheme.colorScheme.surface)
                                    .border(1.dp, ext.subtleDivider, RoundedCornerShape(50))
                                    .clickable { noteInput = preset }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { if (it.length <= 100) noteInput = it },
                        label = { Text("備註（選填）") },
                        placeholder = { Text("例如：原本就有的 LINE POINTS、滿額活動加碼") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground,
                            unfocusedBorderColor = ext.subtleDivider
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 即時預覽
                if (canConfirm) {
                    val previewText = when (rewardType) {
                        CardRewardType.CASHBACK ->
                            DateAndCurrencyUtils.formatSignedAmount(signedAmount, showCurrency = true)
                        else ->
                            "${DateAndCurrencyUtils.formatSignedAmount(signedAmount, showCurrency = false)} $effectiveLabel"
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isAddition) ext.sageLight else ext.expense.copy(alpha = 0.12f))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = if (isAddition) {
                                "將計入回饋總數：$previewText"
                            } else {
                                "將從回饋總數扣減：$previewText"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isAddition) ext.sageDark else ext.expense
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (canConfirm) {
                        onConfirm(rewardType, rewardName.trim(), signedAmount, noteInput.trim())
                    }
                },
                enabled = canConfirm,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text(if (isEditing) "儲存修改" else "加入回饋", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
