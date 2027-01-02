package com.example.accounting.domain.calculator

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class CalcOperator(val internalChar: Char, val displaySymbol: String) {
    ADD('+', "+"),
    SUBTRACT('-', "−"),
    MULTIPLY('*', "×"),
    DIVIDE('/', "÷");

    companion object {
        fun fromChar(ch: Char): CalcOperator? = entries.firstOrNull { it.internalChar == ch }
    }
}

data class CalculatorState(
    val rawExpression: String = "",
    val errorMessage: String? = null
)

sealed interface CalcEvaluationResult {
    data object Empty : CalcEvaluationResult
    data class Value(
        val exact: BigDecimal,
        val roundedAmount: Long,
        val isRounded: Boolean
    ) : CalcEvaluationResult

    data class Error(val message: String) : CalcEvaluationResult
}

/**
 * 記帳內建計算機運算引擎。
 *
 * 全程以 [BigDecimal] 執行先乘除後加減之四則運算，避免浮點誤差；
 * 最終填入記帳欄位時以四捨五入（[RoundingMode.HALF_UP]）轉為新台幣整數元 [Long]。
 */
object AmountCalculatorEngine {

    const val MAX_AMOUNT: Long = 999_999_999L
    private const val MAX_INTEGER_DIGITS = 9
    private const val MAX_DECIMAL_DIGITS = 2
    private const val DIVISION_SCALE = 6

    private val MAX_AMOUNT_DECIMAL = BigDecimal.valueOf(MAX_AMOUNT)
    private val ZERO = BigDecimal.ZERO

    fun fromInitialAmount(initialAmountText: String): CalculatorState {
        val digits = initialAmountText.filter { it.isDigit() }.take(MAX_INTEGER_DIGITS)
        val parsed = digits.toLongOrNull() ?: 0L
        return if (parsed > 0L) {
            CalculatorState(rawExpression = parsed.toString())
        } else {
            CalculatorState()
        }
    }

    fun clear(): CalculatorState = CalculatorState()

    fun appendDigit(state: CalculatorState, digitInput: String): CalculatorState {
        if (digitInput.isEmpty() || digitInput.any { !it.isDigit() }) return state
        var expr = state.rawExpression
        for (ch in digitInput) {
            val segment = currentNumberSegment(expr)
            if (segment.contains('.')) {
                val decimalPart = segment.substringAfter('.')
                if (decimalPart.length >= MAX_DECIMAL_DIGITS) continue
                expr += ch
            } else {
                if (segment == "0") {
                    if (ch == '0') continue
                    expr = expr.dropLast(1) + ch
                } else {
                    if (segment.length >= MAX_INTEGER_DIGITS) continue
                    expr += ch
                }
            }
        }
        return CalculatorState(rawExpression = expr, errorMessage = null)
    }

    fun appendDecimalPoint(state: CalculatorState): CalculatorState {
        val expr = state.rawExpression
        val segment = currentNumberSegment(expr)
        if (segment.contains('.')) return state
        val next = if (segment.isEmpty()) {
            "${expr}0."
        } else {
            "$expr."
        }
        return CalculatorState(rawExpression = next, errorMessage = null)
    }

    fun appendOperator(state: CalculatorState, operator: CalcOperator): CalculatorState {
        val expr = state.rawExpression
        if (expr.isEmpty()) return state
        val last = expr.last()
        val next = when {
            CalcOperator.fromChar(last) != null -> expr.dropLast(1) + operator.internalChar
            last == '.' -> expr.dropLast(1) + operator.internalChar
            else -> expr + operator.internalChar
        }
        return CalculatorState(rawExpression = next, errorMessage = null)
    }

    fun backspace(state: CalculatorState): CalculatorState {
        if (state.rawExpression.isEmpty()) return CalculatorState()
        val trimmed = state.rawExpression.dropLast(1)
        val cleaned = if (trimmed == "-") "" else trimmed
        return CalculatorState(rawExpression = cleaned, errorMessage = null)
    }

    fun pressEquals(state: CalculatorState): CalculatorState {
        return when (val result = evaluate(state.rawExpression)) {
            CalcEvaluationResult.Empty -> CalculatorState()
            is CalcEvaluationResult.Error -> state.copy(errorMessage = result.message)
            is CalcEvaluationResult.Value -> {
                val normalized = formatPlainForInput(result.exact)
                CalculatorState(rawExpression = normalized, errorMessage = null)
            }
        }
    }

    fun hasOperator(rawExpression: String): Boolean {
        if (rawExpression.isEmpty()) return false
        return rawExpression.drop(1).any { CalcOperator.fromChar(it) != null }
    }

    fun evaluate(rawExpression: String): CalcEvaluationResult {
        if (rawExpression.isBlank()) return CalcEvaluationResult.Empty

        var trimmed = rawExpression.trim()
        while (trimmed.isNotEmpty() && (CalcOperator.fromChar(trimmed.last()) != null || trimmed.last() == '.')) {
            trimmed = trimmed.dropLast(1)
        }
        if (trimmed.isEmpty()) return CalcEvaluationResult.Empty

        val numbers = mutableListOf<BigDecimal>()
        val operators = mutableListOf<CalcOperator>()

        val token = StringBuilder()
        for (i in trimmed.indices) {
            val ch = trimmed[i]
            val op = CalcOperator.fromChar(ch)
            val isLeadingNegative = i == 0 && ch == '-'
            if (op != null && !isLeadingNegative) {
                val parsed = token.toString().toBigDecimalOrNull()
                    ?: return CalcEvaluationResult.Error("算式格式錯誤")
                numbers.add(parsed)
                operators.add(op)
                token.clear()
            } else {
                token.append(ch)
            }
        }
        if (token.isNotEmpty()) {
            val parsed = token.toString().toBigDecimalOrNull()
                ?: return CalcEvaluationResult.Error("算式格式錯誤")
            numbers.add(parsed)
        }

        if (numbers.isEmpty() || numbers.size != operators.size + 1) {
            return CalcEvaluationResult.Error("算式格式錯誤")
        }

        // 第一輪：先乘除（由左至右）
        val addSubNumbers = mutableListOf<BigDecimal>()
        val addSubOperators = mutableListOf<CalcOperator>()
        var acc = numbers[0]

        for (i in operators.indices) {
            val op = operators[i]
            val rhs = numbers[i + 1]
            when (op) {
                CalcOperator.MULTIPLY -> {
                    acc = acc.multiply(rhs)
                }

                CalcOperator.DIVIDE -> {
                    if (rhs.compareTo(ZERO) == 0) {
                        return CalcEvaluationResult.Error("無法除以 0")
                    }
                    acc = acc.divide(rhs, DIVISION_SCALE, RoundingMode.HALF_UP)
                }

                CalcOperator.ADD, CalcOperator.SUBTRACT -> {
                    addSubNumbers.add(acc)
                    addSubOperators.add(op)
                    acc = rhs
                }
            }
        }
        addSubNumbers.add(acc)

        // 第二輪：後加減（由左至右）
        var total = addSubNumbers[0]
        for (i in addSubOperators.indices) {
            val rhs = addSubNumbers[i + 1]
            total = when (addSubOperators[i]) {
                CalcOperator.ADD -> total.add(rhs)
                CalcOperator.SUBTRACT -> total.subtract(rhs)
                else -> total
            }
        }

        if (total.compareTo(ZERO) < 0) {
            return CalcEvaluationResult.Error("結果不可為負數")
        }

        val roundedDecimal = total.setScale(0, RoundingMode.HALF_UP)
        if (roundedDecimal.compareTo(MAX_AMOUNT_DECIMAL) > 0) {
            return CalcEvaluationResult.Error("金額超出上限")
        }

        val roundedLong = roundedDecimal.longValueExact()
        val isRounded = total.compareTo(roundedDecimal) != 0
        return CalcEvaluationResult.Value(
            exact = total,
            roundedAmount = roundedLong,
            isRounded = isRounded
        )
    }

    fun formatDisplayExpression(rawExpression: String): String {
        if (rawExpression.isEmpty()) return ""
        val out = StringBuilder()
        val numberBuf = StringBuilder()

        fun flushNumber() {
            if (numberBuf.isNotEmpty()) {
                out.append(formatNumberToken(numberBuf.toString()))
                numberBuf.clear()
            }
        }

        for (i in rawExpression.indices) {
            val ch = rawExpression[i]
            val op = CalcOperator.fromChar(ch)
            if (op != null && !(i == 0 && ch == '-')) {
                flushNumber()
                out.append(' ').append(op.displaySymbol).append(' ')
            } else {
                numberBuf.append(ch)
            }
        }
        flushNumber()
        return out.toString()
    }

    private fun currentNumberSegment(expr: String): String {
        if (expr.isEmpty()) return ""
        val lastOpIndex = expr.indexOfLast { CalcOperator.fromChar(it) != null }
        return if (lastOpIndex == -1) expr else expr.substring(lastOpIndex + 1)
    }

    private fun formatPlainForInput(value: BigDecimal): String {
        val scaled = value.setScale(MAX_DECIMAL_DIGITS, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (scaled.compareTo(ZERO) == 0) {
            "0"
        } else {
            scaled.toPlainString()
        }
    }

    private fun formatNumberToken(token: String): String {
        val hasDot = token.contains('.')
        val integerPart = if (hasDot) token.substringBefore('.') else token
        val decimalPart = if (hasDot) token.substringAfter('.') else ""
        val formattedInt = integerPart.toLongOrNull()?.let { number ->
            DecimalFormat("#,###", DecimalFormatSymbols(Locale.US)).format(number)
        } ?: integerPart
        return if (hasDot) "$formattedInt.$decimalPart" else formattedInt
    }
}
