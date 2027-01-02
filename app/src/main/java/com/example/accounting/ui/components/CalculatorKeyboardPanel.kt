package com.example.accounting.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accounting.domain.calculator.AmountCalculatorEngine
import com.example.accounting.domain.calculator.CalcEvaluationResult
import com.example.accounting.domain.calculator.CalcOperator
import com.example.accounting.domain.calculator.CalculatorState
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.ui.theme.AccountingTheme

/**
 * 點擊即喚起內建計算機鍵盤的金額顯示框，外觀與表單 [androidx.compose.material3.OutlinedTextField] 一致。
 */
@Composable
fun CalculatorAmountInputBox(
    label: String,
    amountText: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cornerRadius: Dp = 16.dp,
    placeholder: String = "點擊輸入或計算"
) {
    val ext = AccountingTheme.extendedColors
    val parsedAmount = amountText.toLongOrNull()
    val formattedValue = when {
        parsedAmount != null && parsedAmount > 0L -> DateAndCurrencyUtils.formatAmount(parsedAmount, showCurrency = false)
        amountText.isNotBlank() -> amountText
        else -> ""
    }
    val borderColor = when {
        !enabled -> ext.subtleDivider.copy(alpha = 0.5f)
        isActive -> ext.headerBackground
        else -> ext.subtleDivider
    }
    val borderWidth = if (isActive && enabled) 2.dp else 1.dp
    val containerColor = when {
        !enabled -> ext.contentCard.copy(alpha = 0.6f)
        isActive -> ext.sageLight.copy(alpha = if (ext.isDark) 0.45f else 0.55f)
        else -> MaterialTheme.colorScheme.surface
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor)
            .border(width = borderWidth, color = borderColor, shape = RoundedCornerShape(cornerRadius))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics {
                contentDescription = "$label，目前金額 ${formattedValue.ifEmpty { "尚未輸入" }}，點擊開啟計算機鍵盤"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive && enabled) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (formattedValue.isNotEmpty()) formattedValue else placeholder,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (formattedValue.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    formattedValue.isNotEmpty() -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    when {
                        !enabled -> Color.Transparent
                        isActive -> ext.headerBackground
                        else -> ext.sageLight
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Calculate,
                contentDescription = "開啟計算機",
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    isActive -> Color.White
                    else -> ext.sageDark
                },
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * 記帳表單底部固定內建計算機鍵盤（緊湊 5×4 鍵盤比例）。
 * 左 3 欄為數字九宮格、第 4 欄為四則運算、第 5 欄為退格／清除／等於／填入。
 */
@Composable
fun CalculatorKeyboardPanel(
    targetLabel: String,
    state: CalculatorState,
    onStateChange: (CalculatorState) -> Unit,
    onApplyAmount: (Long?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    val haptic = LocalHapticFeedback.current
    val expressionScroll = rememberScrollState()

    val evaluation = remember(state.rawExpression) {
        AmountCalculatorEngine.evaluate(state.rawExpression)
    }
    val displayExpression = remember(state.rawExpression) {
        AmountCalculatorEngine.formatDisplayExpression(state.rawExpression)
    }
    val hasOperator = remember(state.rawExpression) {
        AmountCalculatorEngine.hasOperator(state.rawExpression)
    }

    LaunchedEffect(displayExpression) {
        expressionScroll.scrollTo(expressionScroll.maxValue)
    }

    val errorText = state.errorMessage ?: (evaluation as? CalcEvaluationResult.Error)?.message
    val canApply = errorText == null && evaluation !is CalcEvaluationResult.Error

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ext.contentCard,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = ext.subtleDivider, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 精簡單列算式與預覽欄
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.75.dp, ext.subtleDivider, RoundedCornerShape(10.dp))
                        .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (ext.isDark) Color.White else ext.sageDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ext.sageLight)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(expressionScroll),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = displayExpression.ifEmpty { "0" },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 18.sp
                                ),
                                color = if (displayExpression.isEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1
                            )
                        }

                        if (errorText != null) {
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.expense,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (evaluation is CalcEvaluationResult.Value && (hasOperator || evaluation.isRounded)) {
                            val prefix = if (evaluation.isRounded) "≈ " else "= "
                            Text(
                                text = "$prefix${DateAndCurrencyUtils.formatAmount(evaluation.roundedAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardHide,
                            contentDescription = "收起計算機鍵盤",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 緊湊 5 欄 × 4 列鍵盤格線
                val triggerHaptic = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }

                val digitBg = MaterialTheme.colorScheme.surface
                val digitFg = MaterialTheme.colorScheme.onSurface
                val funcBg = if (ext.isDark) ext.surface else ext.subtleDivider.copy(alpha = 0.34f)
                val clearFg = if (ext.isDark) Color(0xFFF29B8E) else ext.expense
                val opBg = ext.sageLight
                val opFg = if (ext.isDark) Color.White else ext.sageDark

                val keySpacing = 6.dp
                val digitWeight = 1f
                val opWeight = 0.88f
                val actionWeight = 1.16f

                // Row 1: 7  8  9  ÷  ⌫
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(keySpacing)
                ) {
                    listOf("7", "8", "9").forEach { digit ->
                        CalcKeyButton(
                            label = digit,
                            contentDesc = digit,
                            containerColor = digitBg,
                            contentColor = digitFg,
                            modifier = Modifier.weight(digitWeight),
                            onClick = {
                                triggerHaptic()
                                onStateChange(AmountCalculatorEngine.appendDigit(state, digit))
                            }
                        )
                    }
                    CalcKeyButton(
                        label = CalcOperator.DIVIDE.displaySymbol,
                        contentDesc = "除以",
                        containerColor = opBg,
                        contentColor = opFg,
                        modifier = Modifier.weight(opWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.appendOperator(state, CalcOperator.DIVIDE))
                        }
                    )
                    CalcKeyIconButton(
                        icon = Icons.AutoMirrored.Rounded.Backspace,
                        contentDesc = "刪除一碼",
                        containerColor = funcBg,
                        contentColor = digitFg,
                        modifier = Modifier.weight(actionWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.backspace(state))
                        }
                    )
                }

                // Row 2: 4  5  6  ×  C
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(keySpacing)
                ) {
                    listOf("4", "5", "6").forEach { digit ->
                        CalcKeyButton(
                            label = digit,
                            contentDesc = digit,
                            containerColor = digitBg,
                            contentColor = digitFg,
                            modifier = Modifier.weight(digitWeight),
                            onClick = {
                                triggerHaptic()
                                onStateChange(AmountCalculatorEngine.appendDigit(state, digit))
                            }
                        )
                    }
                    CalcKeyButton(
                        label = CalcOperator.MULTIPLY.displaySymbol,
                        contentDesc = "乘以",
                        containerColor = opBg,
                        contentColor = opFg,
                        modifier = Modifier.weight(opWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.appendOperator(state, CalcOperator.MULTIPLY))
                        }
                    )
                    CalcKeyButton(
                        label = "C",
                        contentDesc = "全部清除",
                        containerColor = funcBg,
                        contentColor = clearFg,
                        modifier = Modifier.weight(actionWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.clear())
                        }
                    )
                }

                // Row 3: 1  2  3  −  =
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(keySpacing)
                ) {
                    listOf("1", "2", "3").forEach { digit ->
                        CalcKeyButton(
                            label = digit,
                            contentDesc = digit,
                            containerColor = digitBg,
                            contentColor = digitFg,
                            modifier = Modifier.weight(digitWeight),
                            onClick = {
                                triggerHaptic()
                                onStateChange(AmountCalculatorEngine.appendDigit(state, digit))
                            }
                        )
                    }
                    CalcKeyButton(
                        label = CalcOperator.SUBTRACT.displaySymbol,
                        contentDesc = "減",
                        containerColor = opBg,
                        contentColor = opFg,
                        modifier = Modifier.weight(opWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.appendOperator(state, CalcOperator.SUBTRACT))
                        }
                    )
                    CalcKeyButton(
                        label = "=",
                        contentDesc = "計算結果",
                        containerColor = opBg,
                        contentColor = opFg,
                        modifier = Modifier.weight(actionWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.pressEquals(state))
                        }
                    )
                }

                // Row 4: 00  0  .  +  ✓ 填入
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(keySpacing)
                ) {
                    CalcKeyButton(
                        label = "00",
                        contentDesc = "00",
                        containerColor = digitBg,
                        contentColor = digitFg,
                        modifier = Modifier.weight(digitWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.appendDigit(state, "00"))
                        }
                    )
                    CalcKeyButton(
                        label = "0",
                        contentDesc = "0",
                        containerColor = digitBg,
                        contentColor = digitFg,
                        modifier = Modifier.weight(digitWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.appendDigit(state, "0"))
                        }
                    )
                    CalcKeyButton(
                        label = ".",
                        contentDesc = "小數點",
                        containerColor = digitBg,
                        contentColor = digitFg,
                        modifier = Modifier.weight(digitWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.appendDecimalPoint(state))
                        }
                    )
                    CalcKeyButton(
                        label = CalcOperator.ADD.displaySymbol,
                        contentDesc = "加",
                        containerColor = opBg,
                        contentColor = opFg,
                        modifier = Modifier.weight(opWeight),
                        onClick = {
                            triggerHaptic()
                            onStateChange(AmountCalculatorEngine.appendOperator(state, CalcOperator.ADD))
                        }
                    )
                    Surface(
                        onClick = {
                            triggerHaptic()
                            when (evaluation) {
                                CalcEvaluationResult.Empty -> onApplyAmount(null)
                                is CalcEvaluationResult.Value -> {
                                    onApplyAmount(evaluation.roundedAmount.takeIf { it > 0L })
                                }

                                is CalcEvaluationResult.Error -> {
                                    onStateChange(state.copy(errorMessage = evaluation.message))
                                }
                            }
                        },
                        enabled = canApply,
                        modifier = Modifier
                            .weight(actionWeight)
                            .heightIn(min = 44.dp)
                            .semantics { contentDescription = "套用計算結果並填入金額" },
                        shape = RoundedCornerShape(10.dp),
                        color = if (canApply) ext.headerBackground else ext.subtleDivider,
                        contentColor = if (canApply) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "填入",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalcKeyButton(
    label: String,
    contentDesc: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 44.dp)
            .semantics { contentDescription = contentDesc },
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(0.5.dp, ext.subtleDivider.copy(alpha = 0.55f))
    ) {
        Box(
            modifier = Modifier.padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CalcKeyIconButton(
    icon: ImageVector,
    contentDesc: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = AccountingTheme.extendedColors
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 44.dp)
            .semantics { contentDescription = contentDesc },
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(0.5.dp, ext.subtleDivider.copy(alpha = 0.55f))
    ) {
        Box(
            modifier = Modifier.padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Preview(name = "Calculator Keyboard (Light)")
@Composable
private fun CalculatorKeyboardLightPreview() {
    AccountingTheme(darkThemeMode = AppSecurityPreferences.DARK_MODE_LIGHT) {
        CalculatorKeyboardPanel(
            targetLabel = "金額",
            state = CalculatorState(rawExpression = "1280/4+85"),
            onStateChange = {},
            onApplyAmount = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Calculator Keyboard (Dark)")
@Composable
private fun CalculatorKeyboardDarkPreview() {
    AccountingTheme(darkThemeMode = AppSecurityPreferences.DARK_MODE_DARK) {
        CalculatorKeyboardPanel(
            targetLabel = "拆分 #1",
            state = CalculatorState(rawExpression = "350*0.9"),
            onStateChange = {},
            onApplyAmount = {},
            onDismiss = {}
        )
    }
}
