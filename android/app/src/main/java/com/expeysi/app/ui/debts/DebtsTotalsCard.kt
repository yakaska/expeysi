package com.expeysi.app.ui.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.common.CashFlow
import com.expeysi.app.ui.common.debtAmountText
import com.expeysi.app.ui.common.icon
import com.expeysi.app.ui.theme.toColors
import kotlin.math.abs

/**
 * Валюты ячейки в фиксированном порядке: по модулю суммы по убыванию, как
 * балансы внутри строк списка, — порядок не зависит от перебора контрагентов.
 */
private fun orderedTotals(totals: Map<String, Long>): List<Pair<String, Long>> = totals
    .entries
    .sortedByDescending { abs(it.value) }
    .map { it.key to it.value }

/**
 * Карточка итогов долгов: контейнер как на сводке контрагента и «Главной» —
 * стандартная Card с surfaceContainer и формой по умолчанию, без клика и с
 * постоянной тенью. Две ячейки сторон через линию-разделитель; пусто с обеих
 * сторон — галочка над подписью «Нет долгов».
 *
 * Экран долгов анимирует [toMeAlpha]/[byMeAlpha] — диммирование ячейки,
 * противоположной выбранному фильтру; по умолчанию (1f) ячейки рисуются
 * полностью.
 */
@Composable
fun DebtsTotalsCard(
    totals: DebtsTotals,
    currencySymbols: Map<String, String>,
    /** Итоги включают архивные контрагентов: пометка под ячейками. */
    hasArchived: Boolean,
    /** Диммирование ячейки «Мне должны» (0..1). */
    toMeAlpha: Float = 1f,
    /** Диммирование ячейки «Я должен» (0..1). */
    byMeAlpha: Float = 1f,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (totals.owedToMe.isEmpty() && totals.owedByMe.isEmpty()) {
                val statusColors = CashFlow.IN.toColors()
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = statusColors.icon,
                        modifier = Modifier
                            .size(56.dp)
                            .background(statusColors.container, CircleShape)
                            .padding(10.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.debts_no_debts),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                ) {
                    DebtsTotalsCell(
                        label = stringResource(R.string.debts_filter_to_me),
                        flow = CashFlow.IN,
                        entries = orderedTotals(totals.owedToMe),
                        currencySymbols = currencySymbols,
                        alpha = toMeAlpha,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    DebtsTotalsCell(
                        label = stringResource(R.string.debts_filter_by_me),
                        flow = CashFlow.OUT,
                        entries = orderedTotals(totals.owedByMe),
                        currencySymbols = currencySymbols,
                        alpha = byMeAlpha,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (hasArchived) {
                Text(
                    text = stringResource(R.string.debts_totals_include_archived),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp, bottom = 8.dp),
                )
            }
        }
    }
}

/**
 * Ячейка одной стороны: стрелка направления, подпись стороны, суммы (до двух
 * валют, дальше «+N») или прочерк — всё по центру. Пустая сторона показывает
 * прочерк. Семантика слита: ячейка читается как «<подпись>: <сумма1>, <сумма2>».
 */
@Composable
private fun DebtsTotalsCell(
    label: String,
    flow: CashFlow,
    entries: List<Pair<String, Long>>,
    currencySymbols: Map<String, String>,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    val shown = entries.take(2)
    val colors = flow.toColors(neutral = entries.isEmpty())
    val moreCount = entries.size - 2
    val description = buildString {
        append(label)
        append(": ")
        if (shown.isEmpty()) {
            append(stringResource(R.string.debts_total_none))
        } else {
            shown.joinTo(this, ", ") { (code, minor) ->
                AmountFormat.withCurrency(abs(minor), currencySymbols[code] ?: code)
            }
            if (moreCount > 0) {
                append(", ")
                append(stringResource(R.string.debts_more_count, moreCount))
            }
        }
    }
    Column(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .alpha(alpha)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = flow.icon,
                contentDescription = null,
                tint = colors.icon,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        if (shown.isEmpty()) {
            Text(
                text = stringResource(R.string.debts_total_none),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            shown.forEach { (code, minor) ->
                Text(
                    text = debtAmountText(null, minor, currencySymbols[code] ?: code),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.amount,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (moreCount > 0) {
                Text(
                    text = stringResource(R.string.debts_more_count, moreCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
