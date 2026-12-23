package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtCardScreen(
    debt: DebtSummary,
    party: PartySummary?,
    events: List<DebtEventSummary>,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onEdit: () -> Unit,
    onRepay: () -> Unit,
    onWriteOff: () -> Unit,
    onDeleteDebt: () -> Unit,
    onDeleteEvent: (UUID) -> Unit,
) {
    var deleteDebtAsk by remember { mutableStateOf(false) }
    var deleteEventTarget by remember { mutableStateOf<DebtEventSummary?>(null) }
    val errorText = error?.asString()
    val partyArchived = party?.archived == true
    val history = remember(events, debt.id) {
        events.filter { event -> event.debtMovements.any { it.debtId == debt.id } }
            .sortedWith(compareByDescending<DebtEventSummary> { it.date }.thenByDescending { it.id })
    }
    deleteDebtAsk.takeIf { it }?.let {
        ConfirmDialog(
            title = stringResource(R.string.debt_delete_title),
            text = stringResource(R.string.debt_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteDebtAsk = false
                onDeleteDebt()
            },
            onDismiss = { deleteDebtAsk = false },
        )
    }
    deleteEventTarget?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.debt_event_delete_title),
            text = stringResource(R.string.debt_event_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteEventTarget = null
                onDeleteEvent(target.id)
            },
            onDismiss = { deleteEventTarget = null },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.debt_card_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        BackHandler(enabled = busy) { }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (errorText != null) {
                Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = party?.name ?: stringResource(R.string.debt_party_label),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (debt.title.isNotBlank()) {
                        Text(debt.title, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (debt.closed) {
                        Text(
                            text = stringResource(R.string.debt_closed_badge),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = stringResource(
                                R.string.common_day_header_total,
                                debtSideLabel(debt.currentSide),
                                formatMoney(kotlin.math.abs(debt.balanceMinor), debt.currency),
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (debt.currentSide == DebtSide.PAYABLE) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                    Text(
                        text = stringResource(R.string.accounts_balance_row, formatMoney(debt.balanceMinor, debt.currency), debt.currency),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.debt_original_label, debtSideLabel(debt.originalSide)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (debt.partial) {
                        Text(
                            text = stringResource(R.string.debt_partial_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (debt.overdue) {
                        Text(
                            text = stringResource(R.string.debt_overdue_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    debt.dueDate?.let { day ->
                        Text(
                            text = stringResource(
                                R.string.common_day_header_total,
                                stringResource(R.string.debt_due_date),
                                formatOperationDate(LocalDate.ofEpochDay(day)),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (debt.note.isNotBlank()) {
                        Text(
                            text = debt.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (partyArchived) {
                Text(
                    text = stringResource(R.string.party_archive_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!debt.closed) {
                        FilledTonalButton(onClick = onRepay, enabled = !busy, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.debt_repay_action), maxLines = 1)
                        }
                        FilledTonalButton(onClick = onWriteOff, enabled = !busy, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.debt_write_off_action), maxLines = 1)
                        }
                    }
                    OutlinedButton(onClick = onEdit, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.common_edit), maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { deleteDebtAsk = true },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            }
            Text(
                text = stringResource(R.string.debt_history_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (history.isEmpty()) {
                Text(
                    text = stringResource(R.string.debt_history_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                for (event in history) {
                    val movement = event.debtMovements.firstOrNull { it.debtId == debt.id }
                    val initial = isInitialDebtEvent(event.type)
                    var menuOpen by remember(event.id) { mutableStateOf(false) }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = debtEventTypeLabel(event.type),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = formatOperationDate(millisToLocalDate(event.date)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                movement?.let { row ->
                                    Text(
                                        text = stringResource(
                                            R.string.accounts_balance_row,
                                            formatMoney(row.amountMinor, row.currency),
                                            row.currency,
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                if (event.note.isNotBlank()) {
                                    Text(
                                        text = event.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (event.type == EventType.DEBT_OFFSET) {
                                    val other = event.debtMovements.firstOrNull { it.debtId != debt.id }
                                    other?.let { row ->
                                        Text(
                                            text = stringResource(
                                                R.string.accounts_balance_row,
                                                formatMoney(row.amountMinor, row.currency),
                                                row.currency,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (!initial && !partyArchived) {
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = stringResource(R.string.debt_event_delete_cd),
                                        )
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.common_delete)) },
                                            onClick = {
                                                menuOpen = false
                                                deleteEventTarget = event
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
