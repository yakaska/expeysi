package com.expeysi.app.ui.ledger

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.expeysi.app.R
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Калькулятор для поля суммы. Повторяет привычный карманный порядок действий
 * слева направо, но считает только BigDecimal в масштабе LedgerMoney и
 * округляет HALF_EVEN до четырёх знаков. Double/Float не используются.
 */
internal class LedgerCalculator {
    var display: String = "0"
        private set
    val expression: String get() = tokens.joinToString(" ")
    val isError: Boolean get() = display == ERROR

    private var accumulator: BigDecimal? = null
    private var pendingOp: Char? = null
    private var freshInput = true
    private val tokens = mutableListOf<String>()

    fun inputDigit(digit: Char) {
        require(digit in '0'..'9')
        if (isError) clear()
        if (freshInput) {
            resetIfFinished()
            display = digit.toString()
            freshInput = false
            return
        }
        val dot = display.indexOf('.')
        if (dot >= 0) {
            if (display.length - dot - 1 >= LEDGER_MONEY_DIGITS) return
            display += digit
        } else {
            val integerDigits = display.removePrefix("-").length
            if (integerDigits >= 15) return
            display = if (display == "0") digit.toString() else display + digit
        }
    }

    fun inputDot() {
        if (isError) clear()
        if (freshInput) {
            resetIfFinished()
            display = "0."
            freshInput = false
        } else if (!display.contains('.')) {
            display += "."
        }
    }

    fun inputOp(op: Char) {
        require(op in "+-*/")
        if (isError) return
        val glyph = opGlyph(op)
        when {
            accumulator == null -> {
                accumulator = parseDisplay(display) ?: return
                tokens.clear()
                tokens += numberToken()
                tokens += glyph
            }
            !freshInput -> {
                val operand = numberToken()
                if (!applyPending()) return
                tokens += operand
                tokens += glyph
            }
            tokens.lastOrNull() == RESULT -> {
                tokens.clear()
                val value = parseDisplay(display) ?: return
                tokens += numberToken()
                tokens += glyph
                accumulator = value
            }
            tokens.lastOrNull() in OP_GLYPHS -> tokens[tokens.lastIndex] = glyph
            else -> {
                tokens += numberToken()
                tokens += glyph
            }
        }
        pendingOp = op
        freshInput = true
    }

    fun equals() {
        if (isError || pendingOp == null) return
        val operand = numberToken()
        if (applyPending()) {
            tokens += operand
            tokens += RESULT
            pendingOp = null
            freshInput = true
        }
    }

    fun backspace() {
        if (isError || freshInput) return
        display = display.dropLast(1)
        if (display.isEmpty() || display == "-") display = "0"
    }

    fun clear() {
        display = "0"
        accumulator = null
        pendingOp = null
        freshInput = true
        tokens.clear()
    }

    /** Подставляет текущее значение поля; мусор игнорируется, значение остаётся редактируемым. */
    fun setValue(text: String) {
        val normalized = text.filterNot { it.isWhitespace() }.map { char ->
            if (char == decimalSeparator()) '.' else char
        }.joinToString("")
        val value = normalized.toBigDecimalOrNull() ?: return
        clear()
        display = format(value)
        freshInput = false
    }

    fun resultText(): String? = if (isError) null else display.trimEnd('.')

    private fun resetIfFinished() {
        if (tokens.lastOrNull() == RESULT) {
            tokens.clear()
            accumulator = null
            pendingOp = null
        }
    }

    private fun numberToken(): String = formatMoneyInput(display)

    private fun parseDisplay(text: String): BigDecimal? = text.toBigDecimalOrNull()

    private fun applyPending(): Boolean {
        val left = accumulator ?: return false
        val right = parseDisplay(display) ?: return false
        val raw = when (pendingOp) {
            '+' -> left + right
            '-' -> left - right
            '*' -> left * right
            '/' -> {
                if (right.signum() == 0) {
                    clear()
                    display = ERROR
                    return false
                }
                left.divide(right, LEDGER_MONEY_DIGITS, RoundingMode.HALF_EVEN)
            }
            else -> return false
        }
        val rounded = raw.setScale(LEDGER_MONEY_DIGITS, RoundingMode.HALF_EVEN)
        accumulator = rounded
        display = format(rounded)
        return true
    }

    private fun format(value: BigDecimal): String = value
        .setScale(LEDGER_MONEY_DIGITS, RoundingMode.HALF_EVEN)
        .stripTrailingZeros()
        .toPlainString()

    companion object {
        const val ERROR = "error"
        private const val RESULT = "="
        private val OP_GLYPHS = setOf("+", "−", "×", "÷")
        private const val LEDGER_MONEY_DIGITS = 4

        private fun opGlyph(op: Char): String = when (op) {
            '+' -> "+"
            '-' -> "−"
            '*' -> "×"
            else -> "÷"
        }
    }
}

@Composable
internal fun LedgerCalculatorDialog(
    initialValue: String,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
) {
    val calculator = remember { LedgerCalculator().apply { setValue(initialValue) } }
    var display by remember { mutableStateOf(calculator.display) }
    var expression by remember { mutableStateOf(calculator.expression) }

    fun update(action: LedgerCalculator.() -> Unit) {
        calculator.action()
        display = calculator.display
        expression = calculator.expression
    }

    val decimalKey = decimalSeparator().toString()

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.calc_title), modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.calc_close_cd))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (expression.isNotEmpty()) {
                    Text(
                        expression,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(),
                    )
                }
                Text(
                    if (calculator.isError) {
                        stringResource(R.string.calc_error)
                    } else {
                        formatMoneyInput(display)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    color = if (calculator.isError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                )
                val rows = listOf(
                    listOf("7", "8", "9", "÷"),
                    listOf("4", "5", "6", "×"),
                    listOf("1", "2", "3", "−"),
                    listOf(decimalKey, "0", "C", "+"),
                )
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { key ->
                            val isOp = key in listOf("÷", "×", "−", "+")
                            val content: @Composable () -> Unit = {
                                Text(key, style = MaterialTheme.typography.titleLarge)
                            }
                            val onClick: () -> Unit = {
                                when (key) {
                                    decimalKey -> update { inputDot() }
                                    "C" -> update { clear() }
                                    "÷" -> update { inputOp('/') }
                                    "×" -> update { inputOp('*') }
                                    "−" -> update { inputOp('-') }
                                    "+" -> update { inputOp('+') }
                                    else -> update { inputDigit(key[0]) }
                                }
                            }
                            val modifier = Modifier.weight(1f)
                            if (isOp) {
                                FilledTonalButton(onClick = onClick, modifier = modifier) { content() }
                            } else {
                                OutlinedButton(onClick = onClick, modifier = modifier) { content() }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { update { backspace() } },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = stringResource(R.string.calc_backspace_cd),
                        )
                    }
                    Button(
                        onClick = { update { equals() } },
                        modifier = Modifier.weight(3f),
                    ) {
                        Text("=", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    calculator.resultText()?.let(onApply)
                },
                enabled = !calculator.isError,
            ) { Text(stringResource(R.string.calc_done)) }
        },
    )
}
