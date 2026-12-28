package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.data.ledger.amounts
import com.expeysi.app.data.ledger.comparisonRows
import com.expeysi.app.data.ledger.currentTotals
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.util.UUID

@Composable
private fun money(value: Long, currency: String) = homeMoney(value, currency)

@Composable
private fun AmountLine(label: String, value: String) {
    Text(stringResource(R.string.common_day_header_total, label, value))
}

@Composable
internal fun JournalTotals(rows: List<CategoryTotal>) {
    for ((key, amount) in rows.amounts()) {
        val label = if (key.first == Direction.EXPENSE) R.string.journal_expense else R.string.journal_income
        Text(stringResource(label, money(amount, key.second)), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun JournalOverview(page: JournalPage, catalog: BookCatalog, compare: Boolean, select: (UUID) -> Unit) {
    val f = page.filter
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (f.category == null && !f.transfers && !compare) {
                Text(stringResource(R.string.journal_current), style = MaterialTheme.typography.titleMedium)
                val balances = catalog.currentTotals(f.account)
                for ((currency, total) in balances.cash.filterKeys { it == f.currency }) {
                    Text(money(total, currency), style = MaterialTheme.typography.headlineSmall)
                }
                for ((currency, total) in balances.receivable) AmountLine(stringResource(R.string.journal_receivable), money(total, currency))
                for ((currency, total) in balances.payable) AmountLine(stringResource(R.string.journal_payable), money(total, currency))
            }
            Text(if (f.first == null || f.last == null) stringResource(R.string.period_all) else stringResource(R.string.journal_range, formatOperationDate(f.first), formatOperationDate(f.last)), style = MaterialTheme.typography.titleMedium)
            for (row in page.transfers) {
                AmountLine(stringResource(if (row.outgoing) R.string.journal_sent else R.string.journal_received), money(row.total, row.currency))
            }
            JournalTotals(page.totals)
            if (compare) {
                if (f.first == null) {
                    Text(stringResource(R.string.journal_compare_hint))
                } else {
                    Text(stringResource(R.string.journal_prior, stringResource(R.string.journal_range, formatOperationDate(millisToLocalDate(requireNotNull(f.previousStart))), formatOperationDate(f.first.minusDays(1)))))
                    JournalTotals(page.previous)
                }
            }
        }
    }
    if (f.category == null && !f.transfers) {
        val categories = catalog.categories.associateBy { it.id }
        val rows = page.comparisonRows(compare)
        for (direction in listOf(Direction.EXPENSE, Direction.INCOME)) {
            val section = rows.filter { it.key.direction == direction }
            if (section.isEmpty()) continue
            Text(stringResource(if (direction == Direction.EXPENSE) R.string.home_top_categories else R.string.home_income), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
            for (row in section) {
                val k = row.key
                Column(Modifier.fillMaxWidth().clickable { select(k.categoryId) }.padding(vertical = 10.dp)) {
                    AmountLine(categories[k.categoryId]?.name ?: stringResource(R.string.category_unavailable_title), money(row.current, k.currency))
                    if (compare && f.first != null) Text(stringResource(R.string.journal_prior, money(row.previous, k.currency)), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { row.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
        }
    }
    Text(stringResource(R.string.home_transaction_history), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
}

@Composable
internal fun JournalEntry(entry: DebtEventSummary, catalog: BookCatalog) {
    val title = when (entry.type) {
        EventType.OPENING_BALANCE -> stringResource(R.string.account_opening_balance)
        EventType.INCOME -> stringResource(R.string.home_income)
        EventType.EXPENSE -> stringResource(R.string.home_expenses)
        EventType.TRANSFER -> stringResource(R.string.transfer_title)
        else -> debtEventTypeLabel(entry.type)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.common_day_header_total, title, formatMoment(entry.date)), style = MaterialTheme.typography.titleSmall)
            run {
                for (m in entry.accountMovements) {
                    val name = catalog.accounts.find { it.id == m.accountId }?.name ?: stringResource(R.string.account_unavailable_title)
                    AmountLine(name, money(m.amountMinor, m.currency))
                }
            }
            for (part in entry.categoryAllocations) {
                val name = catalog.categories.find { it.id == part.categoryId }?.name ?: stringResource(R.string.category_unavailable_title)
                val value = money(part.amountMinor, part.currency)
                if (part.role != AllocationRole.REGULAR) {
                    AmountLine(stringResource(if (part.role == AllocationRole.SOURCE_FEE) R.string.history_source_fee else R.string.history_target_fee), value)
                } else if (entry.categoryAllocations.size == 1 && entry.type in setOf(EventType.INCOME, EventType.EXPENSE)) {
                    Text(name)
                } else {
                    AmountLine(name, value)
                }
            }
            run {
                for (claim in entry.debtMovements) {
                    val debt = catalog.debts.find { it.id == claim.debtId }
                    val person = catalog.parties.find { it.id == debt?.partyId }
                    val direction = debtEventDirection(entry.type, claim.amountMinor)
                    val label = stringResource(historicalDebtLabel(direction))
                    val separator = stringResource(R.string.common_dot_separator)
                    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    val amountColor = MaterialTheme.colorScheme.onSurface
                    val amount = debtAmount(claim.amountMinor, claim.currency)
                    Text(
                        text = buildAnnotatedString {
                            person?.let { party ->
                                withStyle(SpanStyle(color = labelColor)) { append(party.name) }
                                append(separator)
                            }
                            withStyle(SpanStyle(color = labelColor)) { append(label) }
                            append(separator)
                            withStyle(SpanStyle(color = amountColor)) { append(amount) }
                        },
                        color = amountColor,
                    )
                }
            }
            if (entry.note.isNotBlank()) Text(entry.note, style = MaterialTheme.typography.bodySmall)
        }
    }
}
