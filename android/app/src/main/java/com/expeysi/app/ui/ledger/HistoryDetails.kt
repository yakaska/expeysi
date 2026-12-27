package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.OperationSummary
import com.expeysi.app.ui.common.ContentLoadingIndicator
import com.expeysi.core.ledger.EventType
import kotlinx.coroutines.flow.Flow
import java.util.UUID

internal typealias EventLoader = (UUID, UUID) -> Flow<List<DebtEventSummary>?>

internal fun DebtEventSummary.asOperation() = OperationSummary(id, type, date, note, accountMovements, categoryAllocations, updatedAt)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryDetails(
    book: UUID,
    id: UUID,
    catalog: BookCatalog,
    load: EventLoader,
    dismiss: () -> Unit,
    edit: (UUID) -> Unit,
    openDebt: (UUID) -> Unit,
) {
    val rows by remember(book, id) { load(book, id) }.collectAsStateWithLifecycle(initialValue = null)
    ModalBottomSheet(onDismissRequest = dismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val entry = rows?.singleOrNull()
            when {
                rows == null -> ContentLoadingIndicator(Modifier.fillMaxWidth())
                entry == null -> Text(stringResource(R.string.operation_unavailable_body))
                else -> {
                    JournalEntry(entry, catalog)
                    val claim = entry.debtMovements.firstOrNull()
                    val reason = when {
                        catalog.active.none { it.id == book } -> R.string.book_archived_title
                        entry.accountMovements.any { m -> catalog.accounts.none { it.id == m.accountId } } -> R.string.account_unavailable_body
                        entry.categoryAllocations.any { p -> catalog.categories.none { it.id == p.categoryId } } -> R.string.category_unavailable_body
                        entry.accountMovements.any { m -> catalog.accounts.any { it.id == m.accountId && it.archived } } ||
                            entry.categoryAllocations.any { p -> catalog.categories.any { it.id == p.categoryId && it.archived } } -> R.string.operation_archived_hint
                        else -> null
                    }
                    if (reason != null) Text(stringResource(reason))
                    if (claim != null && catalog.debts.any { it.id == claim.debtId }) {
                        Button(onClick = {
                            dismiss()
                            openDebt(claim.debtId)
                        }) { Text(stringResource(R.string.debt_card_title)) }
                    } else if (reason == null &&
                        entry.type in setOf(EventType.INCOME, EventType.EXPENSE, EventType.TRANSFER) &&
                        operationEditable(entry.asOperation(), catalog.accounts, catalog.categories)
                    ) {
                        Button(onClick = {
                            dismiss()
                            edit(id)
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.common_edit))
                        }
                    }
                }
            }
        }
    }
}
