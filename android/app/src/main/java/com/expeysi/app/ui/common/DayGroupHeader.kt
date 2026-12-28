package com.expeysi.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Итог дня в стик-заголовке: нетто (доходы − расходы) со знаком; ноль — без знака. */
private fun dayNetTotal(incomeMinor: Long, expenseMinor: Long, currencySymbol: String): String {
    val net = incomeMinor - expenseMinor
    return when {
        net > 0L -> "+" + AmountFormat.withCurrency(net, currencySymbol)
        net < 0L -> "−" + AmountFormat.withCurrency(-net, currencySymbol)
        else -> AmountFormat.withCurrency(0L, currencySymbol)
    }
}

/** Стик-заголовок дня в списках операций: дата слева, нетто дня справа. */
@Composable
fun DayGroupHeader(
    dateLabel: String,
    incomeMinor: Long,
    expenseMinor: Long,
    currencySymbol: String,
    modifier: Modifier = Modifier,
) {
    DayGroupHeader(
        dateLabel = dateLabel,
        amountLabel = dayNetTotal(incomeMinor, expenseMinor, currencySymbol),
        modifier = modifier,
    )
}

/** Прежний однострочный заголовок дня для ленты главной. */
@Composable
fun DayGroupHeader(label: String, modifier: Modifier = Modifier) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        // Отступы (modifier) применяются после фона: плашка закрывает их,
        // иначе в стик-заголовке виден прозрачный зазор сверху.
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .then(modifier),
    )
}

/**
 * Общий заголовок дня: дата и сумма разнесены по краям, стоят на одной
 * baseline. Если обе подписи не помещаются в строку, сумма уходит на вторую
 * строку и при необходимости плавно уменьшается без обрезания.
 */
@Composable
fun DayGroupHeader(
    dateLabel: String,
    amountLabel: String?,
    modifier: Modifier = Modifier,
) {
    val dateStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
    val amountStyle = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .then(modifier),
    ) {
        if (amountLabel == null) {
            Text(
                text = dateLabel,
                style = dateStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            AdaptiveDayHeader(
                dateLabel = dateLabel,
                amountLabel = amountLabel,
                dateStyle = dateStyle,
                amountStyle = amountStyle,
            )
        }
    }
}

@Composable
private fun AdaptiveDayHeader(
    dateLabel: String,
    amountLabel: String,
    dateStyle: TextStyle,
    amountStyle: TextStyle,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gapPx = with(density) { 8.dp.roundToPx() }
        val dateWidth = remember(dateLabel, dateStyle, density, measurer) {
            measurer.measure(dateLabel, dateStyle, maxLines = 1, softWrap = false).size.width
        }
        val amountWidth = remember(amountLabel, amountStyle, density, measurer) {
            measurer.measure(amountLabel, amountStyle, maxLines = 1, softWrap = false).size.width
        }
        if (dateWidth + gapPx + amountWidth > constraints.maxWidth) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = dateLabel,
                    style = dateStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(2.dp))
                AutoSizeDayAmount(text = amountLabel, style = amountStyle)
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    text = dateLabel,
                    style = dateStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .alignByBaseline(),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = amountLabel,
                    style = amountStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
    }
}

@Composable
private fun AutoSizeDayAmount(
    text: String,
    style: TextStyle,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = constraints.maxWidth
        val fontSize = remember(text, available, style, density) {
            var probe = style.fontSize.value
            var fitted = false
            while (probe >= 8f) {
                val width = measurer.measure(
                    text = text,
                    style = style.copy(fontSize = probe.sp, lineHeight = (probe * 1.4f).sp),
                    maxLines = 1,
                    softWrap = false,
                ).size.width
                if (width <= available) {
                    fitted = true
                    break
                }
                probe -= 0.5f
            }
            if (fitted) probe else 8f
        }
        Text(
            text = text,
            style = style.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.4f).sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
