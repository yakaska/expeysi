package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.time.LocalDate
import java.util.UUID

@Composable
internal fun debtSideLabel(side: DebtSide?): String = when (side) {
    DebtSide.RECEIVABLE -> stringResource(R.string.debt_direction_receivable)
    DebtSide.PAYABLE -> stringResource(R.string.debt_direction_payable)
    null -> stringResource(R.string.debt_closed_badge)
}

@Composable
internal fun partyTypeLabel(type: String): String = when (type) {
    "PERSON" -> stringResource(R.string.party_type_person)
    "ORGANIZATION" -> stringResource(R.string.party_type_org)
    else -> type
}

@Composable
internal fun debtEventTypeLabel(type: EventType): String = stringResource(
    when (type) {
        EventType.DEBT_OPENING -> R.string.debt_event_opening
        EventType.DEBT_LEND -> R.string.debt_event_lend
        EventType.DEBT_BORROW -> R.string.debt_event_borrow
        EventType.DEBT_REPAYMENT -> R.string.debt_event_repayment
        EventType.DEBT_WRITE_OFF -> R.string.debt_event_write_off
        EventType.DEBT_OFFSET -> R.string.debt_event_offset
        else -> R.string.debt_event_opening
    },
)

internal fun isInitialDebtEvent(type: EventType): Boolean = type == EventType.DEBT_OPENING || type == EventType.DEBT_LEND || type == EventType.DEBT_BORROW

@Composable
private fun DebtsSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 4.dp),
    )
}

@Composable
internal fun DebtsTab(
    parties: List<PartySummary>,
    debts: List<DebtSummary>,
    readOnly: Boolean,
    onAddDebt: () -> Unit,
    onAddParty: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onEditParty: (UUID) -> Unit,
    onArchiveParty: (UUID) -> Unit,
    onRestoreParty: (UUID) -> Unit,
    onDeleteParty: (UUID) -> Unit,
    onOffset: () -> Unit,
) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<PartySummary?>(null) }
    val partiesById = remember(parties) { parties.associateBy { it.id } }
    val debtsByParty = remember(debts) { debts.groupBy { it.partyId } }
    val hasOffsetPair = debts.any { !it.closed && it.currentSide == DebtSide.RECEIVABLE } &&
        debts.any { !it.closed && it.currentSide == DebtSide.PAYABLE }
    val sortedDebts = remember(debts) {
        debts.sortedWith(compareBy({ it.closed }, { it.partyId.toString() }, { it.title.lowercase() }, { it.id }))
    }
    val sortedParties = remember(parties) { parties.sortedWith(compareBy({ it.archived }, { it.name.lowercase() }, { it.id })) }
    deleteTarget?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.party_delete_title),
            text = stringResource(R.string.party_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteTarget = null
                onDeleteParty(target.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = section == 0,
                onClick = { section = 0 },
                label = { Text(stringResource(R.string.debts_section_debts)) },
            )
            FilterChip(
                selected = section == 1,
                onClick = { section = 1 },
                label = { Text(stringResource(R.string.debts_section_parties)) },
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (section == 0) {
                if (!readOnly) {
                    item(key = "debt-buttons") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(onClick = onAddDebt, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.debts_add), maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = onOffset,
                                enabled = hasOffsetPair,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.debts_offset_action), maxLines = 1)
                            }
                        }
                    }
                }
                if (debts.isEmpty()) {
                    item(key = "debts-empty") {
                        DebtsEmpty(
                            iconPeople = false,
                            title = stringResource(R.string.debts_empty_title),
                            body = stringResource(R.string.debts_empty_body),
                        )
                    }
                } else {
                    items(sortedDebts, key = { it.id }) { debt ->
                        DebtCard(
                            debt = debt,
                            partyName = partiesById[debt.partyId]?.name,
                            readOnly = readOnly,
                            onClick = { if (!readOnly) onOpenDebt(debt.id) },
                        )
                    }
                }
            } else {
                if (!readOnly) {
                    item(key = "party-button") {
                        FilledTonalButton(onClick = onAddParty, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.parties_add))
                        }
                    }
                }
                if (parties.isEmpty()) {
                    item(key = "parties-empty") {
                        DebtsEmpty(
                            iconPeople = true,
                            title = stringResource(R.string.parties_empty_title),
                            body = stringResource(R.string.parties_empty_body),
                        )
                    }
                } else {
                    items(sortedParties, key = { it.id }) { party ->
                        val partyDebts = debtsByParty[party.id].orEmpty()
                        PartyCard(
                            party = party,
                            openCount = partyDebts.count { !it.closed },
                            hasDebts = partyDebts.isNotEmpty(),
                            readOnly = readOnly,
                            onEdit = { onEditParty(party.id) },
                            onArchive = { onArchiveParty(party.id) },
                            onRestore = { onRestoreParty(party.id) },
                            onDelete = { deleteTarget = party },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtsEmpty(
    iconPeople: Boolean,
    title: String,
    body: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = if (iconPeople) Icons.Outlined.People else Icons.Outlined.Handshake,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun DebtCard(
    debt: DebtSummary,
    partyName: String?,
    readOnly: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !readOnly, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = partyName ?: stringResource(R.string.debt_party_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (debt.title.isNotBlank()) {
                        Text(
                            text = debt.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (debt.closed) {
                        Text(
                            text = stringResource(R.string.debt_closed_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = debtSideLabel(debt.currentSide),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (debt.currentSide == DebtSide.PAYABLE) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                        Text(
                            text = formatMoney(kotlin.math.abs(debt.balanceMinor), debt.currency),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (!debt.closed) {
                Text(
                    text = stringResource(R.string.accounts_balance_row, formatMoney(debt.balanceMinor, debt.currency), debt.currency),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (debt.partial) {
                    Text(
                        text = stringResource(R.string.debt_partial_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (debt.overdue) {
                    Text(
                        text = stringResource(R.string.debt_overdue_badge),
                        style = MaterialTheme.typography.labelSmall,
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
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PartyCard(
    party: PartySummary,
    openCount: Int,
    hasDebts: Boolean,
    readOnly: Boolean,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Outlined.People,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = party.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = partyTypeLabel(party.type),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (party.note.isNotBlank()) {
                    Text(
                        text = party.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (party.archived) {
                    Text(
                        text = stringResource(R.string.parties_archived_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (openCount > 0) {
                    Text(
                        text = stringResource(R.string.parties_open_debts, openCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!readOnly) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.references_more_cd),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (party.archived) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_restore)) },
                                onClick = {
                                    menuOpen = false
                                    onRestore()
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_edit)) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                            if (!hasDebts) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_delete)) },
                                    onClick = {
                                        menuOpen = false
                                        onDelete()
                                    },
                                )
                            }
                            if (openCount == 0) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_archive)) },
                                    onClick = {
                                        menuOpen = false
                                        onArchive()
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
