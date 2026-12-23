package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.icons.BalanceIcon
import com.expeysi.core.ledger.LedgerException
import com.expeysi.core.ledger.LedgerMoney
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal data class LedgerChoice(
    val key: String,
    val title: String,
    val supporting: String? = null,
    val iconKey: String = "",
    val colorKey: String = "",
)

@Composable
internal fun LedgerChoiceDialog(
    title: String,
    choices: List<LedgerChoice>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp),
            ) {
                items(choices, key = { it.key }) { choice ->
                    ListItem(
                        headlineContent = { Text(choice.title, maxLines = 1) },
                        supportingContent = choice.supporting?.let { { Text(it) } },
                        leadingContent = if (choice.iconKey.isNotBlank() || choice.colorKey.isNotBlank()) {
                            { BalanceIcon(choice.title, choice.iconKey, choice.colorKey, size = 36.dp) }
                        } else {
                            null
                        },
                        trailingContent = if (choice.key == selectedKey) {
                            {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.clickable { onSelect(choice.key) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerDatePickerDialog(
    initial: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val picked = state.selectedDateMillis
                    if (picked != null) {
                        onSelect(Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
            ) {
                Text(stringResource(R.string.common_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

/** Дата операции — локальный календарный день; в событии хранится его локальная полночь. */
internal fun localDateToMillis(date: LocalDate): Long = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

internal fun millisToLocalDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun formatOperationDate(date: LocalDate): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)

internal fun decimalSeparator(): Char = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator

/** Точный ввод суммы: до 4 знаков после разделителя, без лишних нулей. */
internal fun formatExactMoney(minor: Long): String = BigDecimal.valueOf(minor, LedgerMoney.DIGITS)
    .stripTrailingZeros()
    .toPlainString()
    .replace('.', decimalSeparator())

/** Курс показываем с точностью до 8 знаков; сами суммы при этом не пересчитываются. */
internal fun formatRate(rate: BigDecimal): String = rate
    .setScale(8, RoundingMode.HALF_EVEN)
    .stripTrailingZeros()
    .toPlainString()
    .replace('.', decimalSeparator())

/** Сумма операции: положительная часть без знака плюс код валюты. */
internal fun formatOperationAmount(minor: Long, currency: String): String = formatMoney(minor, currency)

/** Ошибка разбора суммы для формы: null означает успех. */
internal fun parseOperationMoney(text: String, currency: String): OperationParseResult {
    if (text.isBlank()) return OperationParseResult.Empty
    return try {
        val money = LedgerMoney.parse(text.filterNot(Char::isWhitespace), currency)
        OperationParseResult.Value(money.amountMinor)
    } catch (e: LedgerException) {
        OperationParseResult.Invalid(e)
    }
}

internal sealed interface OperationParseResult {
    data object Empty : OperationParseResult
    data class Value(val minor: Long) : OperationParseResult
    data class Invalid(val error: LedgerException) : OperationParseResult
}
