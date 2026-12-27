package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.ui.common.CurrencyLabels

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

/**
 * Inline-поле денежной суммы: число форматируется теми же правилами, что и
 * [LedgerMoneyTextField], а символ валюты рисуется сразу справа от числа.
 * Кегль уменьшается, чтобы число вместе с валютой помещалось в доступную ширину.
 */
@Composable
internal fun LedgerInlineMoneyField(
    value: String,
    onValueChange: (String) -> Unit,
    currency: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle = LocalTextStyle.current,
    maxFontSize: TextUnit = 36.sp,
    minFontSize: TextUnit = 18.sp,
    lineHeightRatio: Float = 44f / 36f,
    placeholder: String? = null,
    focusRequester: FocusRequester? = null,
    onFocusLost: (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.Decimal,
        imeAction = ImeAction.Done,
    ),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var fieldValue by remember { mutableStateOf(TextFieldValue(value, selection = TextRange(value.length))) }
    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (fieldValue.text != value) {
            fieldValue = TextFieldValue(value, selection = TextRange(value.length))
        }
    }
    val symbol = CurrencyLabels.symbolOrCode(currency)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val availableWidthPx = constraints.maxWidth
        val measureText = fieldValue.text.ifEmpty { placeholder.orEmpty() } + "\u00A0" + symbol
        val fontSize = remember(
            measureText,
            availableWidthPx,
            density,
            textStyle,
            maxFontSize,
            minFontSize,
            lineHeightRatio,
        ) {
            val reserve = with(density) { 8.dp.toPx() }
            var probe = maxFontSize.value
            while (probe > minFontSize.value) {
                val width = measurer.measure(
                    text = measureText,
                    style = textStyle.copy(
                        fontSize = probe.sp,
                        lineHeight = (probe * lineHeightRatio).sp,
                    ),
                    maxLines = 1,
                    softWrap = false,
                ).size.width
                if (width <= availableWidthPx - reserve) break
                probe -= 0.5f
            }
            probe.sp
        }
        val resolvedStyle = textStyle.copy(
            fontSize = fontSize,
            lineHeight = (fontSize.value * lineHeightRatio).sp,
        )
        val numberText = fieldValue.text.ifEmpty { placeholder.orEmpty() }
        val fieldWidthPx = remember(numberText, symbol, resolvedStyle, availableWidthPx, density, measurer) {
            val measured = measurer.measure(
                text = numberText.ifEmpty { " " },
                style = resolvedStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width.coerceAtLeast(with(density) { 24.dp.roundToPx() })
            val symbolWidth = measurer.measure(
                text = symbol,
                style = resolvedStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width
            val cursorReserve = with(density) { 2.dp.roundToPx() }
            val symbolGap = with(density) { 4.dp.roundToPx() }
            minOf(measured + cursorReserve, (availableWidthPx - symbolWidth - symbolGap).coerceAtLeast(0))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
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
                modifier = Modifier
                    .width(with(density) { fieldWidthPx.toDp() })
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            hadFocus = true
                        } else if (hadFocus) {
                            hadFocus = false
                            onFocusLost?.invoke()
                        }
                    },
                enabled = enabled,
                textStyle = resolvedStyle,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                singleLine = true,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (fieldValue.text.isEmpty() && placeholder != null) {
                            Text(
                                text = placeholder,
                                style = resolvedStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (symbol.isNotEmpty()) {
                Text(
                    text = symbol,
                    style = resolvedStyle,
                    color = if (fieldValue.text.isEmpty()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}
