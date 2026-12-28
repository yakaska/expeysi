package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.amounts
import com.expeysi.app.ui.common.DayGroupHeader
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Алиасы для экранов главной; сама форматирующая логика — в [MoneyText]. */
internal fun homeNumber(value: Long, code: String): String = MoneyText.number(value, code)

internal fun homeMoney(value: Long, code: String): String = MoneyText.money(value, code)

@Composable
internal fun ledgerDayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> stringResource(R.string.home_today)
    today.minusDays(1) -> stringResource(R.string.home_yesterday)
    else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMMM" else "d MMMM yyyy"))
}

internal fun ledgerDayNetText(totals: List<CategoryTotal>): String? {
    val amounts = totals.amounts()
    val codes = totals.map { it.currency }.distinct().sorted()
    if (codes.isEmpty()) return null
    return codes.joinToString(" · ") { code ->
        val value = (amounts[Direction.INCOME to code] ?: 0L) - (amounts[Direction.EXPENSE to code] ?: 0L)
        if (value > 0L) "+" + homeMoney(value, code) else homeMoney(value, code)
    }
}

@Composable
internal fun LedgerDayHeader(date: LocalDate, totals: List<CategoryTotal>) {
    val label = ledgerDayLabel(date, LocalDate.now())
    val net = ledgerDayNetText(totals)
    DayGroupHeader(dateLabel = label, amountLabel = net, modifier = Modifier.padding(vertical = 8.dp))
}

/**
 * Направление денег в долговой операции: true — деньги пришли на счёт,
 * false — ушли, null — строка не про движение денег по долгу.
 */
internal fun debtCashIncoming(entry: DebtEventSummary): Boolean? = when (entry.type) {
    EventType.DEBT_BORROW -> true
    EventType.DEBT_LEND -> false
    EventType.DEBT_REPAYMENT -> entry.accountMovements.firstOrNull()?.let { it.amountMinor > 0 }
        ?: entry.debtMovements.firstOrNull()?.let { it.amountMinor < 0 }
    else -> null
}

/** Нейтральный круг со стрелкой направления денег для долговых операций. */
@Composable
internal fun DebtCashIcon(incoming: Boolean) {
    val color = CategoryPalette.color(CategoryPalette.DEFAULT_KEY)
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(color.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (incoming) Icons.Filled.SouthWest else Icons.Filled.NorthEast,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun HomeEntryRow(
    entry: DebtEventSummary,
    catalog: BookCatalog,
    onClick: (() -> Unit)?,
    categoryOnly: Boolean = false,
    secondaryAmountText: String? = null,
    modifier: Modifier = Modifier,
) {
    val transfer = entry.type == EventType.TRANSFER
    val debtIncoming = debtCashIncoming(entry)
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
    val fees = entry.categoryAllocations.filter { it.role != AllocationRole.REGULAR }
    val sourceAccountName = entry.accountMovements.firstOrNull { it.amountMinor < 0 }
        ?.let { move -> catalog.accounts.firstOrNull { it.id == move.accountId }?.name }
    val targetAccountName = entry.accountMovements.firstOrNull { it.amountMinor > 0 }
        ?.let { move -> catalog.accounts.firstOrNull { it.id == move.accountId }?.name }
    Row(
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (debtIncoming != null) {
            DebtCashIcon(debtIncoming)
        } else {
            CategoryIcon(
                if (transfer) IconCatalog.TRANSFER_KEY else category?.iconKey ?: accounts.firstOrNull()?.iconKey.orEmpty(),
                category?.colorKey ?: accounts.firstOrNull()?.colorKey.orEmpty(),
            )
        }
        Column(Modifier.weight(1f).padding(start = ExpeysiSpacing.TextGap, end = ExpeysiSpacing.InnerGap)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            // Комиссии показываем и в разрезе категории: строка выглядит одинаково на всех экранах.
            for (fee in fees) {
                val amount = homeMoney(fee.amountMinor, fee.currency)
                // Две комиссии перевода называем по счетам; одиночную оставляем общей.
                val named = if (fees.size > 1) {
                    when (fee.role) {
                        AllocationRole.SOURCE_FEE -> sourceAccountName?.let {
                            stringResource(R.string.journal_fee_from, it, amount)
                        }
                        AllocationRole.TARGET_FEE -> targetAccountName?.let {
                            stringResource(R.string.journal_fee_to, it, amount)
                        }
                        AllocationRole.REGULAR -> null
                    }
                } else {
                    null
                }
                Text(
                    named ?: stringResource(R.string.journal_fee, amount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                        // Приход по долгу — не доход: сумма всегда основным цветом.
                        color = if (income && debtIncoming == null) LocalFinanceColors.current.income else MaterialTheme.colorScheme.onSurface,
                    )
                    secondaryAmountText?.let { caption ->
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                for (move in entry.accountMovements) {
                    val amount = homeMoney(move.amountMinor, move.currency)
                    Text(
                        if (move.amountMinor > 0) stringResource(R.string.operations_amount_income, amount) else amount,
                        style = MaterialTheme.typography.titleMedium,
                        // Долги и переводы нейтральны: зелёный только у обычных приходов.
                        color = if (move.amountMinor > 0 && !transfer && debtIncoming == null) LocalFinanceColors.current.income else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (!categoryOnly && entry.accountMovements.isEmpty()) {
                val separator = stringResource(R.string.common_dot_separator)
                val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                val amountColor = MaterialTheme.colorScheme.onSurface
                entry.debtMovements.forEach { move ->
                    val direction = debtEventDirection(entry.type, move.amountMinor)
                    val label = stringResource(historicalDebtLabel(direction))
                    val amount = debtAmount(move.amountMinor, move.currency)
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = labelColor)) { append(label) }
                            append(separator)
                            withStyle(SpanStyle(color = amountColor)) { append(amount) }
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}
