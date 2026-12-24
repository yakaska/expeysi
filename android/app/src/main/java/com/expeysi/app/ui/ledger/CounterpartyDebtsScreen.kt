package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.RuDates
import com.expeysi.app.ui.home.DebtRowAmount
import com.expeysi.app.ui.home.DebtsSummary
import com.expeysi.app.ui.home.HomeCard
import com.expeysi.app.ui.home.HomeCardDivider
import com.expeysi.app.ui.home.HomeListRow
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.DebtSide
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/** Экран одного контрагента: сводка, открытые долги новыми сверху, закрытые и новый долг. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CounterpartyDebtsScreen(
    party: PartySummary,
    debts: List<DebtSummary>,
    debtEvents: List<DebtEventSummary>,
    accounts: List<AccountSummary>,
    currency: String?,
    readOnly: Boolean,
    onBack: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onAddDebt: () -> Unit,
    onOffsetForParty: (UUID, UUID, UUID) -> Unit,
    initiallyClosedExpanded: Boolean = false,
    locale: Locale = Locale.getDefault(),
) {
    val overview = remember(debts, debtEvents, accounts, party.id, currency) {
        CounterpartyDebtsBuilder.build(
            partyId = party.id,
            debts = debts,
            events = debtEvents,
            accounts = accounts,
            currency = currency,
        )
    }
    val partyDebts = remember(debts, party.id) { debts.filter { it.partyId == party.id } }
    val hasDebts = partyDebts.isNotEmpty()
    val canEdit = !party.archived && !readOnly
    val canDelete = !party.archived && !hasDebts && !readOnly
    val canRestore = party.archived && !readOnly
    val hasActions = canEdit || canDelete || canRestore
    var menuOpen by remember { mutableStateOf(false) }
    var deleteAsk by remember { mutableStateOf(false) }
    var closedExpanded by rememberSaveable(currency) { mutableStateOf(initiallyClosedExpanded) }

    if (deleteAsk) {
        ConfirmDialog(
            title = stringResource(R.string.party_delete_title),
            text = stringResource(R.string.party_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteAsk = false
                onDelete()
            },
            onDismiss = { deleteAsk = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = party.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    if (hasActions) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.references_more_cd),
                                )
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (canRestore) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.common_restore)) },
                                        onClick = {
                                            menuOpen = false
                                            onRestore()
                                        },
                                    )
                                }
                                if (canEdit) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.common_edit)) },
                                        onClick = {
                                            menuOpen = false
                                            onEdit()
                                        },
                                    )
                                }
                                if (canDelete) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.common_delete)) },
                                        onClick = {
                                            menuOpen = false
                                            deleteAsk = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (!readOnly && !party.archived) {
                ExtendedFloatingActionButton(
                    onClick = onAddDebt,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.debts_add)) },
                )
            }
        },
    ) { innerPadding ->
        val openByCurrency = remember(overview.open) { overview.open.groupBy { it.debt.currency } }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (overview.open.isEmpty()) {
                item(key = "counterparty-empty") {
                    Text(
                        text = stringResource(R.string.parties_no_open_debts),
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
                item(key = "counterparty-summary") {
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
                openByCurrency.forEach { (rowCurrency, items) ->
                    item(key = "counterparty-open-$rowCurrency") {
                        HomeCard(
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 2.dp),
                        ) {
                            items.forEachIndexed { index, item ->
                                if (index > 0) HomeCardDivider()
                                CounterpartyDebtRow(
                                    item = item,
                                    currency = item.debt.currency,
                                    locale = locale,
                                    onClick = { onOpenDebt(item.debt.id) },
                                )
                            }
                            val offset = overview.offsets.firstOrNull { it.currency == rowCurrency }
                            if (offset != null) {
                                HomeCardDivider()
                                TextButton(
                                    onClick = {
                                        onOffsetForParty(
                                            party.id,
                                            offset.receivableId,
                                            offset.payableId,
                                        )
                                    },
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
                }
            }
            if (overview.closed.isNotEmpty()) {
                item(key = "counterparty-closed") {
                    HomeCard(
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 2.dp),
                    ) {
                        HomeListRow(
                            onClick = { closedExpanded = !closedExpanded },
                            height = 60.dp,
                        ) {
                            Text(
                                text = stringResource(R.string.debts_closed_summary, overview.closed.size),
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                if (closedExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (closedExpanded) {
                            overview.closed.forEach { item ->
                                HomeCardDivider()
                                CounterpartyDebtRow(
                                    item = item,
                                    currency = item.debt.currency,
                                    locale = locale,
                                    onClick = { onOpenDebt(item.debt.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectionAvatar(side: DebtSide) {
    val color = if (side == DebtSide.RECEIVABLE) {
        LocalFinanceColors.current.income
    } else {
        MaterialTheme.colorScheme.error
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .background(color.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (side == DebtSide.RECEIVABLE) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun CounterpartyDebtRow(
    item: CounterpartyDebtItem,
    currency: String,
    locale: Locale,
    onClick: () -> Unit,
) {
    val debt = item.debt
    val directionColor = if (item.side == DebtSide.RECEIVABLE) {
        LocalFinanceColors.current.income
    } else {
        MaterialTheme.colorScheme.error
    }
    val directionLabel = stringResource(
        if (item.side == DebtSide.RECEIVABLE) {
            R.string.debt_direction_receivable
        } else {
            R.string.debt_direction_payable
        },
    )
    val titleLabel = debt.title.ifBlank { stringResource(R.string.debt_card_title) }
    val dateLabel = item.date?.let { RuDates.dayMonthShort(it, locale) }
    val dueLabel = debt.dueDate?.let { RuDates.dayMonthShort(LocalDate.ofEpochDay(it), locale) }
    val dueText = when {
        dueLabel == null -> null
        debt.overdue -> stringResource(R.string.counterparty_debt_overdue, dueLabel)
        else -> stringResource(R.string.counterparty_debt_until, dueLabel)
    }
    val amountText = if (debt.closed) {
        stringResource(R.string.debt_closed_badge)
    } else {
        MoneyText.money(kotlin.math.abs(debt.balanceMinor), currency, locale)
    }
    val originalText = if (item.showOriginal && item.originalAmountMinor != null) {
        stringResource(
            R.string.debt_original_remaining,
            MoneyText.money(item.originalAmountMinor, currency, locale),
        )
    } else {
        null
    }
    val rowDescription = listOfNotNull(
        directionLabel,
        titleLabel,
        dateLabel,
        dueText,
        amountText,
        originalText,
    ).joinToString(stringResource(R.string.common_list_separator))
    val separator = stringResource(R.string.common_dot_separator)
    HomeListRow(
        onClick = onClick,
        height = 60.dp,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = rowDescription
        },
    ) {
        DirectionAvatar(item.side)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                text = titleLabel,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (dateLabel != null || dueText != null) {
                CounterpartySubtitleRow(
                    dateLabel = dateLabel,
                    dueText = dueText,
                    separator = separator,
                    dueColor = if (debt.overdue) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (debt.closed) {
            Text(
                text = stringResource(R.string.debt_closed_badge),
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        } else {
            Column(
                modifier = Modifier.widthIn(max = 100.dp),
                horizontalAlignment = Alignment.End,
            ) {
                DebtRowAmount(
                    text = MoneyText.money(kotlin.math.abs(debt.balanceMinor), currency, locale),
                    color = directionColor,
                    maxWidth = 120.dp,
                    minFontSize = 9f,
                )
                if (item.showOriginal && item.originalAmountMinor != null) {
                    Text(
                        text = stringResource(
                            R.string.debt_original_remaining,
                            MoneyText.money(item.originalAmountMinor, currency, locale),
                        ),
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CounterpartySubtitleText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(
        text = text,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Однострочный подзаголовок: дата сжимается первой, срок остаётся видимым, пока помещается. */
@Composable
private fun CounterpartySubtitleRow(
    dateLabel: String?,
    dueText: String?,
    separator: String,
    dueColor: Color,
) {
    val showSeparator = dateLabel != null && dueText != null
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            dateLabel?.let { CounterpartySubtitleText(it) }
            if (showSeparator) {
                CounterpartySubtitleText(separator)
            }
            dueText?.let { CounterpartySubtitleText(it, color = dueColor) }
        },
    ) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        var index = 0
        val dateMeasurable = if (dateLabel != null) measurables[index++] else null
        val separatorMeasurable = if (showSeparator) measurables[index++] else null
        val dueMeasurable = if (dueText != null) measurables[index++] else null

        val due = dueMeasurable?.measure(Constraints(maxWidth = maxWidth))
        val dueWidth = due?.width ?: 0
        val separatorLayout = separatorMeasurable?.measure(Constraints(maxWidth = maxWidth))
        val separatorWidth = separatorLayout?.width ?: 0
        val naturalDateWidth = dateMeasurable?.maxIntrinsicWidth(constraints.maxHeight) ?: 0
        val dueReserve = if (dueText != null) dueWidth + separatorWidth else 0
        val dateMaxWidth = minOf(naturalDateWidth, (maxWidth - dueReserve).coerceAtLeast(0))
        val date = dateMeasurable?.measure(Constraints(maxWidth = dateMaxWidth))
        val dateWidth = date?.width ?: 0
        val minVisibleWidth = 12.dp.roundToPx()
        val dateVisible = date != null && dateWidth >= minVisibleWidth
        val dueVisible = due != null && dueWidth >= minVisibleWidth
        val height = maxOf(
            date?.height ?: 0,
            separatorLayout?.height ?: 0,
            due?.height ?: 0,
        )
        layout(maxWidth, height) {
            var x = 0
            if (dateVisible) {
                date?.placeRelative(x, 0)
                x += dateWidth
            }
            if (dateVisible && dueVisible) {
                separatorLayout?.placeRelative(x, 0)
                x += separatorLayout?.width ?: 0
            }
            if (dueVisible) {
                due?.placeRelative(x, 0)
            }
        }
    }
}
