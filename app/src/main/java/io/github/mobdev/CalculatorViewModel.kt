package lab1.svag.calculator

import androidx.lifecycle.ViewModel
import kotlin.math.floor

class CalculatorViewModel : ViewModel() {

    var displayValue: String = "0"
    var firstOperand: Double = 0.0
    var operator: String = ""
    var isNewInput: Boolean = true

    fun onNumber(value: String) {
        if (isNewInput) {
            displayValue = value
            isNewInput = false
        } else {
            if (displayValue == "0") displayValue = value
            else displayValue += value
        }
    }

    fun onDoubleZero() {
        if (!isNewInput && displayValue != "0") {
            displayValue += "00"
        }
    }

    fun onDot() {
        if (isNewInput) {
            displayValue = "0."
            isNewInput = false
        } else if (!displayValue.contains(".")) {
            displayValue += "."
        }
    }

    fun onOperator(op: String) {
        val current = displayValue.toDoubleOrNull() ?: return
        if (operator.isNotEmpty() && !isNewInput) {
            val result = calculate(firstOperand, current, operator)
            displayValue = formatResult(result)
            firstOperand = result
        } else {
            firstOperand = current
        }
        operator = op
        isNewInput = true
    }

    fun onPercent() {
        val current = displayValue.toDoubleOrNull() ?: return
        val result = if (operator.isNotEmpty()) {
            firstOperand * (current / 100.0)
        } else {
            current / 100.0
        }
        displayValue = formatResult(result)
    }

    fun onEquals() {
        if (operator.isEmpty()) return
        val secondOperand = displayValue.toDoubleOrNull() ?: run {
            operator = ""
            isNewInput = true
            return
        }
        val result = calculate(firstOperand, secondOperand, operator)
        displayValue = formatResult(result)
        operator = ""
        isNewInput = true
    }

    fun onClear() {
        displayValue = "0"
        firstOperand = 0.0
        operator = ""
        isNewInput = true
    }

    fun onBack() {
        if (isNewInput) return
        if (displayValue.length > 1) {
            displayValue = displayValue.dropLast(1)
        } else {
            displayValue = "0"
        }
    }

    private fun calculate(a: Double, b: Double, op: String): Double {
        return when (op) {
            "+" -> a + b
            "-" -> a - b
            "×" -> a * b
            "÷" -> if (b != 0.0) a / b else Double.NaN
            else -> b
        }
    }

    private fun formatResult(value: Double): String {
        if (value.isNaN()) return "Ошибка"
        return if (value == floor(value) && !value.isInfinite()) {
            value.toLong().toString()
        } else {
            value.toString()
        }
    }
}