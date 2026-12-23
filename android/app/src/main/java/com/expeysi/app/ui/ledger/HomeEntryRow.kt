package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.amounts
import com.expeysi.app.ui.common.DayGroupHeader
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.math.BigDecimal
import java.math.RoundingMode
import com.expeysi.core.ledger.LedgerMoney
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

// Этап 9 хранит четыре знака. Округляем один раз при выводе, включая валюты без дробной части.
internal fun homeNumber(value: Long, code: String): String = NumberFormat.getNumberInstance().run {
    maximumFractionDigits = Currency.getInstance(code).defaultFractionDigits.coerceIn(0, LedgerMoney.DIGITS)
    // Минимум равен максимуму: копейки не пропадают — «90,50 ₽», «0,00 $»; у JPY знаков нет.
    minimumFractionDigits = maximumFractionDigits
    roundingMode = RoundingMode.HALF_EVEN
    format(BigDecimal.valueOf(value, LedgerMoney.DIGITS))
}

/** Символ валюты: USD всегда «$»; прочие — символ по локали, неоднозначные рисуем кодом. */
private fun homeCurrencySymbol(code: String): String = when (code) {
    "USD" -> "$"
    else -> {
        val symbol = Currency.getInstance(code).getSymbol(Locale.getDefault())
        // «¥», «£», «₩», «kr» совпадают у нескольких валют: вместо символа показываем код.
        if (symbol in setOf("¥", "£", "₩", "kr")) code else symbol
    }
}

internal fun homeMoney(value: Long, code: String): String = homeNumber(value, code) + "\u00a0" + homeCurrencySymbol(code)

@Composable
internal fun LedgerDayHeader(date: LocalDate, totals: List<CategoryTotal>) {
    val today = LocalDate.now()
    val label = when (date) {
        today -> stringResource(R.string.home_today)
        today.minusDays(1) -> stringResource(R.string.home_yesterday)
        else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMMM" else "d MMMM yyyy"))
    }
    val amounts = totals.amounts()
    val net = totals.map { it.currency }.distinct().sorted().joinToString(" · ") { code ->
        val value = (amounts[Direction.INCOME to code] ?: 0L) - (amounts[Direction.EXPENSE to code] ?: 0L)
        homeMoney(value, code)
    }
    DayGroupHeader(if (net.isEmpty()) label else stringResource(R.string.common_day_header_total, label, net), Modifier.padding(vertical = 8.dp))
}

@Composable
internal fun HomeEntryRow(entry: DebtEventSummary, catalog: BookCatalog, onClick: (() -> Unit)?, categoryOnly: Boolean = false) {
    val transfer = entry.type == EventType.TRANSFER
    val category = catalog.categories.firstOrNull { it.id == entry.categoryAllocations.firstOrNull()?.categoryId }
    val accounts = entry.accountMovements.mapNotNull { m -> catalog.accounts.find { it.id == m.accountId } }
    val debt = catalog.debts.find { it.id == entry.debtMovements.firstOrNull()?.debtId }
    val party = catalog.parties.find { it.id == debt?.partyId }
    val label = when (entry.type) {
        EventType.OPENING_BALANCE -> stringResource(R.string.account_opening_balance)
        EventType.TRANSFER -> stringResource(R.string.transfer_title)
        EventType.INCOME, EventType.EXPENSE -> category?.name ?: stringResource(R.string.report_uncategorized)
        else -> debtEventTypeLabel(entry.type)
    }
    val caption = buildList {
        if (party != null) add(party.name)
        if (transfer || catalog.accounts.size > 1) add(accounts.joinToString(" → ") { it.name })
        add(Instant.ofEpochMilli(entry.date).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")))
        add(entry.note)
    }.filter { it.isNotBlank() }.joinToString(" · ")
    Row(
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(
            if (transfer) IconCatalog.TRANSFER_KEY else category?.iconKey ?: accounts.firstOrNull()?.iconKey.orEmpty(),
            category?.colorKey ?: accounts.firstOrNull()?.colorKey.orEmpty(),
        )
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (!categoryOnly) for (fee in entry.categoryAllocations.filter { it.role != AllocationRole.REGULAR }) {
                Text(stringResource(R.string.journal_fee, homeMoney(fee.amountMinor, fee.currency)), style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(Modifier.widthIn(max = 144.dp), horizontalAlignment = Alignment.End) {
            if (categoryOnly) {
                val part = entry.categoryAllocations.firstOrNull()
                if (part != null) {
                    val amount = homeMoney(entry.categoryAllocations.sumOf { it.amountMinor }, part.currency)
                    val income = part.direction == Direction.INCOME
                    Text(
                        stringResource(if (income) R.string.operations_amount_income else R.string.operations_amount_expense, amount),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (income) LocalFinanceColors.current.income else MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else for (move in entry.accountMovements) {
                val amount = homeMoney(move.amountMinor, move.currency)
                Text(
                    if (move.amountMinor > 0) stringResource(R.string.operations_amount_income, amount) else amount,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (move.amountMinor > 0 && !transfer) LocalFinanceColors.current.income else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (!categoryOnly && entry.accountMovements.isEmpty()) {
                entry.debtMovements.forEach { Text(homeMoney(it.amountMinor, it.currency), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
