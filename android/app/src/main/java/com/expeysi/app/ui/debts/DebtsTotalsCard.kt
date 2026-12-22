package com.expeysi.app.ui.debts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.theme.LocalFinanceColors
import kotlin.math.abs

/** До трёх валют таблица показывает все строки; больше — две и кнопку «ещё N». */
private const val SUMMARY_COLLAPSED_CURRENCIES = 2
private const val SUMMARY_EXPANDED_LIMIT = 3

/** Доля колонки кода валюты в таблице; суммы делят оставшееся место. */
private const val CURRENCY_COLUMN_WEIGHT = 0.8f
private const val AMOUNT_COLUMN_WEIGHT_BOTH = 1.1f
private const val AMOUNT_COLUMN_WEIGHT_SINGLE = 1.6f

/**
 * Карточка сводки долгов: таблица «валюта — мне должны — я должен».
 * Заголовки и суммы сторон окрашены в смысловые цвета долга (синий и
 * янтарный), пустая ячейка показывает прочерк. Порядок валют задаёт
 * [summaryCurrencyCodes]; при фильтре стороны остаётся только её колонка,
 * а валюты без долга в этой стороне скрываются.
 *
 * Больше трёх валют: две строки и «ещё N валют»; нажатие плавно
 * разворачивает и сворачивает остальные строки.
 */
@Composable
fun DebtsTotalsCard(
    totals: DebtsTotals,
    currencySymbols: Map<String, String>,
    sideFilter: DebtsSideFilter,
    /** Итоги включают архивных контрагентов: пометка под таблицей. */
    hasArchived: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (totals.owedToMe.isEmpty() && totals.owedByMe.isEmpty()) {
                AllSettledRow()
            } else {
                TotalsTable(
                    totals = totals,
                    currencySymbols = currencySymbols,
                    sideFilter = sideFilter,
                )
                if (hasArchived) {
                    Text(
                        text = stringResource(R.string.debts_totals_include_archived),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** Обе стороны пусты: одна компактная строка с положительной галочкой. */
@Composable
private fun AllSettledRow() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = LocalFinanceColors.current.income,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.debts_all_settled),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Таблица сводки: шапка, строки валют и управляющее сворачивание. */
@Composable
private fun TotalsTable(
    totals: DebtsTotals,
    currencySymbols: Map<String, String>,
    sideFilter: DebtsSideFilter,
) {
    val codes = summaryCurrencyCodes(totals, sideFilter)
    val showToMe = sideFilter != DebtsSideFilter.OWED_BY_ME
    val showByMe = sideFilter != DebtsSideFilter.OWED_TO_ME
    val showBoth = showToMe && showByMe
    val currencyWeight = CURRENCY_COLUMN_WEIGHT
    val amountWeight = if (showBoth) AMOUNT_COLUMN_WEIGHT_BOTH else AMOUNT_COLUMN_WEIGHT_SINGLE
    val toMeColor = LocalFinanceColors.current.debtOwedToMe
    val byMeColor = LocalFinanceColors.current.debtOwedByMe
    var expanded by rememberSaveable(sideFilter) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SummaryHeader(
            showToMe = showToMe,
            showByMe = showByMe,
            toMeColor = toMeColor,
            byMeColor = byMeColor,
            currencyWeight = currencyWeight,
            amountWeight = amountWeight,
        )
        if (codes.isEmpty()) {
            // Фильтр стороны выбрал колонку, но в ней нет ни одной валюты.
            Text(
                text = stringResource(R.string.debts_total_none),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
            )
            return@Column
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val collapsible = codes.size > SUMMARY_EXPANDED_LIMIT
        val base = if (collapsible) codes.take(SUMMARY_COLLAPSED_CURRENCIES) else codes
        val extra = if (collapsible) codes.drop(SUMMARY_COLLAPSED_CURRENCIES) else emptyList()
        base.forEachIndexed { index, code ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            SummaryCurrencyRow(
                code = code,
                owedToMeMinor = totals.owedToMe[code],
                owedByMeMinor = totals.owedByMe[code],
                symbol = currencySymbols[code] ?: code,
                showToMe = showToMe,
                showByMe = showByMe,
                toMeColor = toMeColor,
                byMeColor = byMeColor,
                currencyWeight = currencyWeight,
                amountWeight = amountWeight,
            )
        }
        if (collapsible) {
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    extra.forEach { code ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SummaryCurrencyRow(
                            code = code,
                            owedToMeMinor = totals.owedToMe[code],
                            owedByMeMinor = totals.owedByMe[code],
                            symbol = currencySymbols[code] ?: code,
                            showToMe = showToMe,
                            showByMe = showByMe,
                            toMeColor = toMeColor,
                            byMeColor = byMeColor,
                            currencyWeight = currencyWeight,
                            amountWeight = amountWeight,
                        )
                    }
                }
            }
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    if (expanded) {
                        stringResource(R.string.counterparty_show_less)
                    } else {
                        pluralStringResource(
                            R.plurals.debts_more_currencies,
                            extra.size,
                            extra.size,
                        )
                    },
                )
            }
        }
    }
}

/** Шапка таблицы: пустая ячейка кода и подписи сторон в их цветах. */
@Composable
private fun SummaryHeader(
    showToMe: Boolean,
    showByMe: Boolean,
    toMeColor: Color,
    byMeColor: Color,
    currencyWeight: Float,
    amountWeight: Float,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        Spacer(Modifier.weight(currencyWeight))
        if (showToMe) {
            SummaryHeaderCell(
                text = stringResource(R.string.debts_filter_to_me),
                color = toMeColor,
                modifier = Modifier.weight(amountWeight),
            )
        }
        if (showByMe) {
            SummaryHeaderCell(
                text = stringResource(R.string.debts_filter_by_me),
                color = byMeColor,
                modifier = Modifier.weight(amountWeight),
            )
        }
    }
}

@Composable
private fun SummaryHeaderCell(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        textAlign = TextAlign.End,
        modifier = modifier,
    )
}

/** Одна строка таблицы: код валюты и суммы сторон (или прочерк). */
@Composable
private fun SummaryCurrencyRow(
    code: String,
    owedToMeMinor: Long?,
    owedByMeMinor: Long?,
    symbol: String,
    showToMe: Boolean,
    showByMe: Boolean,
    toMeColor: Color,
    byMeColor: Color,
    currencyWeight: Float,
    amountWeight: Float,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = code,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(currencyWeight),
        )
        if (showToMe) {
            SummaryAmountCell(
                minor = owedToMeMinor,
                symbol = symbol,
                color = toMeColor,
                modifier = Modifier.weight(amountWeight),
            )
        }
        if (showByMe) {
            SummaryAmountCell(
                minor = owedByMeMinor,
                symbol = symbol,
                color = byMeColor,
                modifier = Modifier.weight(amountWeight),
            )
        }
    }
}

/** Сумма стороны: полужирная с табличными цифрами; пусто — приглушённый прочерк. */
@Composable
private fun SummaryAmountCell(
    minor: Long?,
    symbol: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (minor == null || minor == 0L) {
        Text(
            text = stringResource(R.string.debts_total_none),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = modifier,
        )
        return
    }
    val amountStyle = MaterialTheme.typography.titleMedium
    BasicText(
        text = AmountFormat.withCurrency(abs(minor), symbol),
        style = amountStyle.copy(
            color = color,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
            textAlign = TextAlign.End,
        ),
        modifier = modifier,
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(
            minFontSize = MaterialTheme.typography.bodySmall.fontSize,
            maxFontSize = amountStyle.fontSize,
            stepSize = 0.5.sp,
        ),
    )
}
