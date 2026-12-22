package com.expeysi.app.ui.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.common.CashFlow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtCurrencySummary
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtPairDue
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.app.ui.theme.toColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val dueDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy")

/** Сроков больше трёх — список валют карточки сворачивается, как и раньше. */
private const val COLLAPSED_CURRENCIES = 3

/** Локальная дата в человеческом виде: «3 декабря 2026». */
internal fun dateText(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate().format(dueDateFormatter)

/** Срочность срока возврата: обычный, приближается (сегодня/завтра) или уже просрочен. */
internal enum class DueUrgency { Normal, Today, Tomorrow, Overdue }

/** Срочность срока относительно сегодняшнего дня. */
internal fun dueUrgency(dueDate: LocalDate, today: LocalDate): DueUrgency = when {
    dueDate.isBefore(today) -> DueUrgency.Overdue
    dueDate == today -> DueUrgency.Today
    dueDate == today.plusDays(1) -> DueUrgency.Tomorrow
    else -> DueUrgency.Normal
}

/**
 * Валюты одной карточки направления: открытые строки и полностью закрытые
 * расчёты, собранные в одну компактную строку внизу карточки.
 */
internal data class DebtSummaryGroup(
    val owedToMe: Boolean,
    val open: List<DebtCurrencySummary>,
    val settled: List<DebtCurrencySummary>,
)

/**
 * Делит сводку по направлениям: «Я должен» и «Мне должны». У закрытой пары
 * сторону подсказывает последняя обнулившая остаток операция: отрицательный
 * вклад закрывал положительный остаток («мне должны»), положительный —
 * отрицательный («я должен»). Карточки с открытым долгом идут первыми.
 */
internal fun debtSummaryGroups(summaries: List<DebtCurrencySummary>): List<DebtSummaryGroup> {
    val open = summaries.filterNot { it.isSettled }
    val settled = summaries.filter { it.isSettled }
    val owedByMe = DebtSummaryGroup(
        owedToMe = false,
        open = open.filter { it.balanceMinor < 0L },
        settled = settled.filterNot { it.closedAsOwedToMe() },
    )
    val owedToMe = DebtSummaryGroup(
        owedToMe = true,
        open = open.filter { it.balanceMinor > 0L },
        settled = settled.filter { it.closedAsOwedToMe() },
    )
    return listOf(owedByMe, owedToMe)
        .filter { it.open.isNotEmpty() || it.settled.isNotEmpty() }
        .sortedBy { if (it.open.isEmpty()) 1 else 0 }
}

/** Сторона, с которой пара закрылась: true — «мне должны», false — «я должен». */
private fun DebtCurrencySummary.closedAsOwedToMe(): Boolean = (closingOp?.deltaMinor ?: 0L) < 0L

/**
 * Сводка долгов контрагента: по одной карточке на направление, внутри —
 * валютные строки и отдельная строка закрытых расчётов.
 */
@Composable
internal fun CounterpartySummary(
    summaries: List<DebtCurrencySummary>,
    selectedCurrency: String,
    onSelectCurrency: (String) -> Unit,
    onRepay: (DebtCurrencySummary) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
) {
    val groups = debtSummaryGroups(summaries)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        groups.forEach { group ->
            DebtDirectionCard(
                group = group,
                selectedCurrency = selectedCurrency,
                filterable = summaries.size >= 2,
                onSelectCurrency = onSelectCurrency,
                onRepay = onRepay,
                today = today,
            )
        }
    }
}

/** Карточка направления: заголовок вторичен, суммы — главный акцент. */
@Composable
private fun DebtDirectionCard(
    group: DebtSummaryGroup,
    selectedCurrency: String,
    filterable: Boolean,
    onSelectCurrency: (String) -> Unit,
    onRepay: (DebtCurrencySummary) -> Unit,
    today: LocalDate,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(
                    if (group.owedToMe) R.string.debts_filter_to_me else R.string.debts_filter_by_me,
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (group.open.isNotEmpty()) {
                Spacer(Modifier.size(4.dp))
                CurrencyRows(
                    group = group,
                    selectedCurrency = selectedCurrency,
                    filterable = filterable,
                    onSelectCurrency = onSelectCurrency,
                    onRepay = onRepay,
                    today = today,
                )
            }
            if (group.settled.isNotEmpty()) {
                if (group.open.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.size(10.dp))
                } else {
                    Spacer(Modifier.size(4.dp))
                }
                SettledCurrencies(settled = group.settled)
            }
        }
    }
}

/** Открытые валюты направления: строки через тонкий разделитель, при нехватке места — сворачиваются. */
@Composable
private fun CurrencyRows(
    group: DebtSummaryGroup,
    selectedCurrency: String,
    filterable: Boolean,
    onSelectCurrency: (String) -> Unit,
    onRepay: (DebtCurrencySummary) -> Unit,
    today: LocalDate,
) {
    var expanded by rememberSaveable(group.owedToMe) { mutableStateOf(false) }
    val visible = if (expanded) group.open else group.open.take(COLLAPSED_CURRENCIES)
    Column {
        visible.forEachIndexed { index, summary ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            CurrencyRow(
                summary = summary,
                selected = selectedCurrency == summary.currencyCode,
                filterable = filterable,
                onSelect = { onSelectCurrency(summary.currencyCode) },
                onRepay = onRepay,
                today = today,
            )
        }
        if (group.open.size > COLLAPSED_CURRENCIES) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    if (expanded) {
                        stringResource(R.string.counterparty_show_less)
                    } else {
                        pluralStringResource(
                            R.plurals.counterparty_more_currencies,
                            group.open.size - COLLAPSED_CURRENCIES,
                            group.open.size - COLLAPSED_CURRENCIES,
                        )
                    },
                )
            }
        }
    }
}

/**
 * Строка открытой валюты: сумма с кодом, срок под ней и погашение только
 * этой валюты. Сумма автоматически подбирает размер, чтобы длинное значение
 * не обрезалось на узком экране и при увеличенном системном шрифте.
 */
@Composable
private fun CurrencyRow(
    summary: DebtCurrencySummary,
    selected: Boolean,
    filterable: Boolean,
    onSelect: () -> Unit,
    onRepay: (DebtCurrencySummary) -> Unit,
    today: LocalDate,
) {
    val filterCd = stringResource(R.string.counterparty_filter_by_currency, summary.currencyCode)
    val rowShape = MaterialTheme.shapes.medium
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(rowShape)
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
            .then(
                if (filterable) {
                    Modifier
                        .semantics { contentDescription = filterCd }
                        .selectable(selected = selected, role = Role.Button, onClick = onSelect)
                } else {
                    Modifier
                },
            ),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AmountWithCurrency(summary)
            summary.pairDue?.let { due ->
                DueDateText(due = due, today = today)
            }
        }
        Spacer(Modifier.width(8.dp))
        // Погашение по этой валюте: направление и остаток известны,
        // валюта предвыбрана, поле суммы пустое — чип «Весь остаток».
        TextButton(
            onClick = { onRepay(summary) },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(
                stringResource(
                    if (summary.balanceMinor > 0L) {
                        R.string.counterparty_action_receive
                    } else {
                        R.string.debts_action_repay
                    },
                ),
            )
        }
    }
}

/**
 * Сумма — самый заметный элемент строки: headlineSmall SemiBold с
 * табличными цифрами. Код валюты — мелким вторичным текстом на той же
 * строке; при нехватке ширины сумма плавно уменьшается, а не обрезается.
 */
@Composable
private fun AmountWithCurrency(summary: DebtCurrencySummary) {
    val amountStyle = MaterialTheme.typography.headlineSmall
    val codeStyle = MaterialTheme.typography.labelMedium
    val amountColor = MaterialTheme.colorScheme.onSurface
    val codeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = amountColor)) {
            append(AmountFormat.amount(abs(summary.balanceMinor)))
        }
        append("\u00A0")
        withStyle(
            SpanStyle(
                color = codeColor,
                fontSize = codeStyle.fontSize,
                fontWeight = codeStyle.fontWeight,
            ),
        ) {
            append(summary.currencyCode)
        }
    }
    BasicText(
        text = text,
        style = amountStyle.copy(
            color = amountColor,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        ),
        modifier = Modifier.fillMaxWidth(),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        autoSize = TextAutoSize.StepBased(
            minFontSize = MaterialTheme.typography.bodySmall.fontSize,
            maxFontSize = amountStyle.fontSize,
            stepSize = 0.5.sp,
        ),
    )
}

/** Срок возврата: обычный — вторичным текстом, близкий — предупреждением, просроченный — ошибкой. */
@Composable
private fun DueDateText(
    due: DebtPairDue,
    today: LocalDate,
) {
    val dueDate = Instant.ofEpochMilli(due.dueDate).atZone(ZoneId.systemDefault()).toLocalDate()
    val urgency = dueUrgency(dueDate, today)
    val text = when (urgency) {
        DueUrgency.Overdue -> stringResource(R.string.counterparty_due_overdue)
        DueUrgency.Today -> stringResource(R.string.home_today)
        DueUrgency.Tomorrow -> stringResource(R.string.counterparty_due_tomorrow)
        DueUrgency.Normal -> stringResource(R.string.counterparty_due_date, dateText(due.dueDate))
    }
    val color = when (urgency) {
        DueUrgency.Overdue -> MaterialTheme.colorScheme.error
        DueUrgency.Today, DueUrgency.Tomorrow -> LocalFinanceColors.current.warning
        DueUrgency.Normal -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (urgency == DueUrgency.Normal) null else FontWeight.Medium,
        color = color,
    )
}

/** Закрытые валюты направления: одна приглушённая строка с маленькой положительной галочкой. */
@Composable
private fun SettledCurrencies(settled: List<DebtCurrencySummary>) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = CashFlow.IN.toColors().icon,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(
                R.string.counterparty_settled_currencies,
                settled.joinToString(", ") { it.currencyCode },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
