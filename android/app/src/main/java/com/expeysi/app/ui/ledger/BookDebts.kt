package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.RuDates
import com.expeysi.app.ui.home.DebtInitialsCircle
import com.expeysi.app.ui.home.DebtRowAmount
import com.expeysi.app.ui.home.DebtsSummary
import com.expeysi.app.ui.home.HomeCard
import com.expeysi.app.ui.home.HomeCardDivider
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.app.ui.home.HomeListRow
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.time.LocalDate
import java.util.Locale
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
internal fun DebtsTab(
    parties: List<PartySummary>,
    debts: List<DebtSummary>,
    currency: String?,
    readOnly: Boolean,
    onAddDebt: () -> Unit,
    onAddParty: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onOpenCounterparty: (UUID) -> Unit,
    onOffsetForParty: (UUID, UUID, UUID) -> Unit,
    onEditParty: (UUID) -> Unit,
    onArchiveParty: (UUID) -> Unit,
    onRestoreParty: (UUID) -> Unit,
    onDeleteParty: (UUID) -> Unit,
    initiallyClosedExpanded: Boolean = false,
    initiallySection: Int = 0,
    locale: Locale = Locale.getDefault(),
) {
    var section by rememberSaveable { mutableIntStateOf(initiallySection) }
    var closedExpanded by rememberSaveable(currency) { mutableStateOf(initiallyClosedExpanded) }
    var deleteTarget by remember { mutableStateOf<PartySummary?>(null) }
    val overview = remember(debts, parties, currency) {
        DebtsOverviewBuilder.build(debts, parties, currency)
    }
    val partiesById = remember(parties) { parties.associateBy { it.id } }
    val debtsByParty = remember(debts) { debts.groupBy { it.partyId } }
    val sortedParties = remember(parties) {
        parties.sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, { it.id }))
    }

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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            DebtsTabs(selected = section, onSelect = { section = it })
            if (section == 0) {
                DebtsOverviewList(
                    overview = overview,
                    partiesById = partiesById,
                    readOnly = readOnly,
                    closedExpanded = closedExpanded,
                    onToggleClosed = { closedExpanded = !closedExpanded },
                    onOpenDebt = onOpenDebt,
                    onOpenCounterparty = onOpenCounterparty,
                    onOffsetForParty = onOffsetForParty,
                    locale = locale,
                )
            } else {
                DebtsPartiesList(
                    sortedParties = sortedParties,
                    debtsByParty = debtsByParty,
                    readOnly = readOnly,
                    onOpenParty = onOpenCounterparty,
                    onEditParty = onEditParty,
                    onArchiveParty = onArchiveParty,
                    onRestoreParty = onRestoreParty,
                    onDeleteParty = { deleteTarget = it },
                )
            }
        }
        if (!readOnly) {
            ExtendedFloatingActionButton(
                onClick = if (section == 0) onAddDebt else onAddParty,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = {
                    Text(
                        stringResource(
                            if (section == 0) R.string.debts_add else R.string.parties_add,
                        ),
                    )
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }
}

@Composable
private fun DebtsTabs(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf(R.string.debts_section_debts, R.string.debts_section_parties).forEachIndexed { index, labelRes ->
                val isSelected = selected == index
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(role = Role.Tab) { onSelect(index) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            ),
                    )
                }
            }
        }
        HomeCardDivider()
    }
}

@Composable
private fun DebtsOverviewList(
    overview: DebtsOverview,
    partiesById: Map<UUID, PartySummary>,
    readOnly: Boolean,
    closedExpanded: Boolean,
    onToggleClosed: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onOpenCounterparty: (UUID) -> Unit,
    onOffsetForParty: (UUID, UUID, UUID) -> Unit,
    locale: Locale,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!overview.hasOpenDebts) {
            item(key = "debts-empty") {
                Text(
                    text = stringResource(R.string.home_debts_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 40.dp, start = 24.dp, end = 24.dp),
                )
            }
        } else {
            val totals = requireNotNull(overview.totals)
            item(key = "debts-summary") {
                HomeCard(
                    contentPadding = PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 16.dp),
                ) {
                    DebtsSummary(
                        receivable = totals.receivable,
                        payable = totals.payable,
                        locale = locale,
                    )
                }
            }
            if (overview.rows.isNotEmpty()) {
                item(key = "debts-single") {
                    HomeCard(
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 2.dp),
                    ) {
                        overview.rows.forEachIndexed { index, row ->
                            if (index > 0) HomeCardDivider()
                            SingleDirectionRow(
                                row = row,
                                currency = row.currency,
                                locale = locale,
                                onClick = if (readOnly) null else ({ onOpenCounterparty(row.partyId) }),
                            )
                        }
                    }
                }
            }
            items(overview.mutual, key = { "mutual-${it.partyId}-${it.currency}" }) { row ->
                MutualDebtsCard(
                    row = row,
                    currency = row.currency,
                    locale = locale,
                    readOnly = readOnly,
                    onOpenCounterparty = { onOpenCounterparty(row.partyId) },
                    onOffset = { onOffsetForParty(row.partyId, row.oldestReceivableId, row.oldestPayableId) },
                )
            }
        }
        if (overview.closed.isNotEmpty()) {
            item(key = "debts-closed-row") {
                DebtClosedRow(
                    count = overview.closed.size,
                    expanded = closedExpanded,
                    onClick = onToggleClosed,
                )
            }
            if (closedExpanded) {
                items(overview.closed, key = { "closed-${it.id}" }) { debt ->
                    DebtCard(
                        debt = debt,
                        partyName = partiesById[debt.partyId]?.name,
                        readOnly = readOnly,
                        onClick = { onOpenDebt(debt.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleDirectionRow(
    row: DebtGroupRow,
    currency: String,
    locale: Locale,
    onClick: (() -> Unit)?,
) {
    HomeListRow(onClick = onClick, height = 60.dp) {
        DebtInitialsCircle(row.initials)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                text = row.partyName ?: stringResource(R.string.debt_party_label),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val direction = stringResource(
                if (row.side == DebtSide.RECEIVABLE) {
                    R.string.home_debts_receivable_subtitle
                } else {
                    R.string.home_debts_payable_subtitle
                },
            )
            Text(
                text = row.oldestDate?.let { date ->
                    stringResource(R.string.common_day_header_total, direction, RuDates.dayMonthShort(date, locale))
                } ?: direction,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        DebtRowAmount(
            text = MoneyText.money(row.amountMinor, currency, locale),
            color = if (row.side == DebtSide.RECEIVABLE) {
                LocalFinanceColors.current.income
            } else {
                MaterialTheme.colorScheme.error
            },
            maxWidth = 120.dp,
            minFontSize = 9f,
        )
    }
}

@Composable
private fun MutualDebtsCard(
    row: MutualDebtRow,
    currency: String,
    locale: Locale,
    readOnly: Boolean,
    onOpenCounterparty: () -> Unit,
    onOffset: () -> Unit,
) {
    HomeCard(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 2.dp),
    ) {
        HomeListRow(
            onClick = if (readOnly) null else onOpenCounterparty,
            height = 60.dp,
        ) {
            DebtInitialsCircle(row.initials)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = row.partyName ?: stringResource(R.string.debt_party_label),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.debts_mutual_subtitle),
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                DebtRowAmount(
                    text = "+" + MoneyText.money(row.receivableMinor, currency, locale),
                    color = LocalFinanceColors.current.income,
                    maxWidth = 120.dp,
                    minFontSize = 9f,
                )
                DebtRowAmount(
                    text = MoneyText.money(-row.payableMinor, currency, locale),
                    color = MaterialTheme.colorScheme.error,
                    maxWidth = 120.dp,
                    minFontSize = 9f,
                )
            }
        }
        if (!readOnly) {
            HomeCardDivider()
            TextButton(
                onClick = onOffset,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text(
                    text = stringResource(R.string.debts_offset_apply),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun DebtClosedRow(
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    HomeCard(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 2.dp),
    ) {
        HomeListRow(onClick = onClick, height = 60.dp) {
            Text(
                text = stringResource(R.string.debts_closed_summary, count),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun DebtsPartiesList(
    sortedParties: List<PartySummary>,
    debtsByParty: Map<UUID, List<DebtSummary>>,
    readOnly: Boolean,
    onOpenParty: (UUID) -> Unit,
    onEditParty: (UUID) -> Unit,
    onArchiveParty: (UUID) -> Unit,
    onRestoreParty: (UUID) -> Unit,
    onDeleteParty: (PartySummary) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (sortedParties.isEmpty()) {
            item(key = "parties-empty") {
                Text(
                    text = stringResource(R.string.parties_empty_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 40.dp, start = 24.dp, end = 24.dp),
                )
            }
        } else {
            item(key = "parties-card") {
                HomeCard(
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 2.dp),
                ) {
                    sortedParties.forEachIndexed { index, party ->
                        if (index > 0) HomeCardDivider()
                        val partyDebts = debtsByParty[party.id].orEmpty()
                        PartyRow(
                            party = party,
                            openCount = partyDebts.count { !it.closed },
                            hasDebts = partyDebts.isNotEmpty(),
                            readOnly = readOnly,
                            onClick = if (readOnly) null else ({ onOpenParty(party.id) }),
                            onEdit = { onEditParty(party.id) },
                            onArchive = { onArchiveParty(party.id) },
                            onRestore = { onRestoreParty(party.id) },
                            onDelete = { onDeleteParty(party) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DebtCard(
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
internal fun PartyAvatar(
    party: PartySummary,
    size: Dp = 32.dp,
) {
    if (party.type == "ORGANIZATION") {
        Box(
            modifier = Modifier
                .size(size)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Apartment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(if (size >= 40.dp) 20.dp else 17.dp),
            )
        }
    } else {
        DebtInitialsCircle(HomeDebts.debtInitials(party.name), circleSize = size)
    }
}

@Composable
private fun PartyRow(
    party: PartySummary,
    openCount: Int,
    hasDebts: Boolean,
    readOnly: Boolean,
    onClick: (() -> Unit)?,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        HomeListRow(
            onClick = onClick,
            height = 60.dp,
            onLongClick = if (readOnly) null else ({ menuOpen = true }),
            onLongClickLabel = stringResource(R.string.references_more_cd),
        ) {
            PartyAvatar(party)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = party.name,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val openLabel = if (openCount > 0) {
                    stringResource(R.string.parties_open_debts, openCount)
                } else {
                    stringResource(R.string.parties_no_open_debts)
                }
                Text(
                    text = openLabel,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
