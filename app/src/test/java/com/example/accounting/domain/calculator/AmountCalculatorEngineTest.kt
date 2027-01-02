package com.example.accounting.domain.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountCalculatorEngineTest {

    @Test
    fun fromInitialAmount_parsesPositiveAndIgnoresZeroOrBlank() {
        assertEquals("1250", AmountCalculatorEngine.fromInitialAmount("1250").rawExpression)
        assertEquals("", AmountCalculatorEngine.fromInitialAmount("0").rawExpression)
        assertEquals("", AmountCalculatorEngine.fromInitialAmount("").rawExpression)
        assertEquals("980", AmountCalculatorEngine.fromInitialAmount("NT$ 980").rawExpression)
    }

    @Test
    fun evaluate_respectsOperatorPrecedence() {
        val r1 = AmountCalculatorEngine.evaluate("120+85*2") as CalcEvaluationResult.Value
        assertEquals(290L, r1.roundedAmount)
        assertFalse(r1.isRounded)

        val r2 = AmountCalculatorEngine.evaluate("1000-120*3+50/2") as CalcEvaluationResult.Value
        assertEquals(665L, r2.roundedAmount)
        assertFalse(r2.isRounded)
    }

    @Test
    fun evaluate_handlesDecimalsAndHalfUpRoundingWithoutFloatDrift() {
        val discount = AmountCalculatorEngine.evaluate("350*0.9") as CalcEvaluationResult.Value
        assertEquals(315L, discount.roundedAmount)
        assertFalse(discount.isRounded)

        val splitThird = AmountCalculatorEngine.evaluate("100/3") as CalcEvaluationResult.Value
        assertEquals(33L, splitThird.roundedAmount)
        assertTrue(splitThird.isRounded)

        val halfUp = AmountCalculatorEngine.evaluate("5/2") as CalcEvaluationResult.Value
        assertEquals(3L, halfUp.roundedAmount)
        assertTrue(halfUp.isRounded)
    }

    @Test
    fun appendDigit_handlesLeadingZeroDoubleZeroAndDecimalLimit() {
        var state = CalculatorState()
        state = AmountCalculatorEngine.appendDigit(state, "00")
        assertEquals("0", state.rawExpression)

        state = AmountCalculatorEngine.appendDigit(state, "5")
        assertEquals("5", state.rawExpression)

        state = AmountCalculatorEngine.appendDigit(state, "00")
        assertEquals("500", state.rawExpression)

        state = AmountCalculatorEngine.appendDecimalPoint(state)
        state = AmountCalculatorEngine.appendDigit(state, "5")
        state = AmountCalculatorEngine.appendDigit(state, "00")
        assertEquals("500.50", state.rawExpression)
    }

    @Test
    fun appendOperator_replacesTrailingOperatorAndStripsTrailingDot() {
        var state = CalculatorState(rawExpression = "120")
        state = AmountCalculatorEngine.appendOperator(state, CalcOperator.ADD)
        assertEquals("120+", state.rawExpression)

        state = AmountCalculatorEngine.appendOperator(state, CalcOperator.MULTIPLY)
        assertEquals("120*", state.rawExpression)

        val dotState = AmountCalculatorEngine.appendOperator(
            CalculatorState(rawExpression = "120."),
            CalcOperator.SUBTRACT
        )
        assertEquals("120-", dotState.rawExpression)
    }

    @Test
    fun evaluate_ignoresTrailingOperatorForLivePreview() {
        val result = AmountCalculatorEngine.evaluate("120+80+") as CalcEvaluationResult.Value
        assertEquals(200L, result.roundedAmount)
    }

    @Test
    fun evaluate_guardsDivideByZeroNegativeAndOverflow() {
        val divZero = AmountCalculatorEngine.evaluate("100/0") as CalcEvaluationResult.Error
        assertEquals("無法除以 0", divZero.message)

        val negative = AmountCalculatorEngine.evaluate("100-150") as CalcEvaluationResult.Error
        assertEquals("結果不可為負數", negative.message)

        val overflow = AmountCalculatorEngine.evaluate("999999999+1") as CalcEvaluationResult.Error
        assertEquals("金額超出上限", overflow.message)
    }

    @Test
    fun pressEquals_supportsChainedCalculation() {
        var state = CalculatorState(rawExpression = "1280/4")
        state = AmountCalculatorEngine.pressEquals(state)
        assertEquals("320", state.rawExpression)
        assertNull(state.errorMessage)

        state = AmountCalculatorEngine.appendOperator(state, CalcOperator.ADD)
        state = AmountCalculatorEngine.appendDigit(state, "85")
        state = AmountCalculatorEngine.pressEquals(state)
        assertEquals("405", state.rawExpression)
    }

    @Test
    fun pressEquals_preservesExpressionAndSetsErrorOnInvalidCalculation() {
        val state = AmountCalculatorEngine.pressEquals(CalculatorState(rawExpression = "50/0"))
        assertEquals("50/0", state.rawExpression)
        assertEquals("無法除以 0", state.errorMessage)
    }

    @Test
    fun backspaceAndClear_updateExpressionCleanly() {
        var state = CalculatorState(rawExpression = "120+5")
        state = AmountCalculatorEngine.backspace(state)
        assertEquals("120+", state.rawExpression)

        state = AmountCalculatorEngine.clear()
        assertEquals("", state.rawExpression)
        assertEquals(CalcEvaluationResult.Empty, AmountCalculatorEngine.evaluate(state.rawExpression))
    }

    @Test
    fun formatDisplayExpression_formatsGroupingCommasAndSymbols() {
        assertEquals(
            "1,280 ÷ 4 + 50.5 × 2 − 10",
            AmountCalculatorEngine.formatDisplayExpression("1280/4+50.5*2-10")
        )
        assertTrue(AmountCalculatorEngine.hasOperator("1280/4"))
        assertFalse(AmountCalculatorEngine.hasOperator("1280"))
    }
}
