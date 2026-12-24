package com.expeysi.app.ui.ledger

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Форматирует денежный ввод: локализованный десятичный разделитель, пробелы
 * между разрядами целой части, один знак минус. Суммы новой модели имеют до
 * четырёх знаков после разделителя; лишние знаки не обрезаются здесь — их
 * отклоняет разбор LedgerMoney и показывает ошибку формы.
 */
internal fun formatMoneyInput(text: String): String {
    val separator = decimalSeparator()
    val other = if (separator == ',') '.' else ','
    val compact = text.filterNot { it.isWhitespace() }.replace(other, separator)
    val separatorIndex = compact.indexOf(separator)
    if (separatorIndex != compact.lastIndexOf(separator)) return text
    val integer = if (separatorIndex == -1) compact else compact.substring(0, separatorIndex)
    val fraction = if (separatorIndex == -1) "" else compact.substring(separatorIndex)
    val negative = integer.startsWith("-")
    val digitsOnly = integer.removePrefix("-")
    if (digitsOnly.any { !it.isDigit() }) return text
    val digits = if (digitsOnly.isEmpty()) "" else digitsOnly.trimStart('0').ifEmpty { "0" }
    val grouped = if (digits.isEmpty()) "" else digits.reversed().chunked(3).joinToString(" ").reversed()
    return (if (negative) "-" else "") + grouped + fraction
}

/** Подготовка суммы из модели к полю ввода: точные четыре знака, затем группировка. */
internal fun formatMoneyField(minor: Long): String = formatMoneyInput(formatExactMoney(minor))

/** Переносит позицию курсора на отформатированный текст, считая только значимые символы. */
internal fun mapMoneyCursorPosition(text: String, formatted: String, position: Int): Int {
    var charactersLeft = text.take(position).count {
        !it.isWhitespace() && !Character.isSpaceChar(it)
    }
    if (charactersLeft == 0) return 0
    formatted.forEachIndexed { index, character ->
        if (character != ' ') {
            charactersLeft--
            if (charactersLeft == 0) return index + 1
        }
    }
    return formatted.length
}

/** Поле денежной или курсовой суммы с локализованным разделителем и разрядами. */
@Composable
internal fun LedgerMoneyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingIcon: @Composable (() -> Unit)? = null,
    textStyle: TextStyle = LocalTextStyle.current,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    isError: Boolean = false,
    supportingText: @Composable (() -> Unit)? = null,
) {
    var fieldValue by remember { mutableStateOf(TextFieldValue(value, selection = TextRange(value.length))) }

    LaunchedEffect(value) {
        if (fieldValue.text != value) {
            fieldValue = TextFieldValue(value, selection = TextRange(value.length))
        }
    }

    OutlinedTextField(
        value = fieldValue,
        onValueChange = { newValue ->
            val formatted = formatMoneyInput(newValue.text)

            fieldValue = newValue.copy(
                text = formatted,
                selection = TextRange(
                    mapMoneyCursorPosition(newValue.text, formatted, newValue.selection.start),
                    mapMoneyCursorPosition(newValue.text, formatted, newValue.selection.end),
                ),
                composition = null,
            )
            onValueChange(formatted)
        },
        modifier = modifier,
        enabled = enabled,
        label = label,
        textStyle = textStyle,
        colors = colors,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        isError = isError,
        supportingText = supportingText,
        singleLine = true,
        trailingIcon = trailingIcon,
    )
}
