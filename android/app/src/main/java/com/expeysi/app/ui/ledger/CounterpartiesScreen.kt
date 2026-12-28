package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.motion.motionAnimateItem
import com.expeysi.app.ui.motion.rememberMotionItemsReady
import com.expeysi.app.ui.theme.ExpeysiSpacing
import java.util.UUID

/**
 * Список контрагентов без верхней панели, меню и FAB — их даёт родитель.
 * Один LazyColumn: постоянный поиск, тональные фильтры, счётчик и единый
 * скруглённый контейнер из ленивых строк, разделённых тонкими линиями.
 * Строка всегда открывает существующую карточку контрагента; архивная книга
 * остаётся доступной для просмотра.
 *
 * initialFilter/initialQuery нужны только предпросмотрам и тестовым сценариям;
 * в приложении используются значения по умолчанию.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun CounterpartiesScreen(
    parties: List<PartySummary>,
    debts: List<DebtSummary>,
    preferredCurrency: String?,
    readOnly: Boolean,
    onOpenCounterparty: (UUID) -> Unit,
    modifier: Modifier = Modifier,
    initialFilter: CounterpartyListFilter = CounterpartyListFilter.ALL,
    initialQuery: String = "",
    listState: LazyListState = rememberLazyListState(),
) {
    var filterName by rememberSaveable { mutableStateOf(initialFilter.name) }
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val filter = remember(filterName) {
        CounterpartyListFilter.entries.firstOrNull { it.name == filterName }
            ?: CounterpartyListFilter.ALL
    }
    val visibleItems = remember(parties, debts, filter, query, preferredCurrency) {
        buildCounterpartyList(
            parties = parties,
            debts = debts,
            filter = filter,
            query = query,
            preferredCurrency = preferredCurrency,
        )
    }
    val allLabel = stringResource(R.string.history_filter_all)
    val withDebtsLabel = stringResource(R.string.counterparties_filter_with_debts)
    val archivedLabel = stringResource(R.string.counterparties_filter_archived)
    val canReset = query.isNotBlank() || filter != CounterpartyListFilter.ALL
    val onlyArchived = parties.isNotEmpty() &&
        parties.all { it.archived } &&
        query.isBlank() &&
        filter == CounterpartyListFilter.ALL
    val itemsReady = rememberMotionItemsReady(
        contextKey = listOf(listState, filter, query.trim(), parties.isEmpty()),
        ready = parties.isNotEmpty(),
    )

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = ledgerListPadding(bottom = 128.dp),
    ) {
        item(key = "counterparties_search") {
            FinancialSearchField(
                query = query,
                onQueryChange = { value -> query = value },
                placeholder = stringResource(R.string.counterparties_search_placeholder),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        item(key = "counterparties_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FinancialFilterChip(
                    label = allLabel,
                    selected = filter == CounterpartyListFilter.ALL,
                    onClick = { filterName = CounterpartyListFilter.ALL.name },
                )
                FinancialFilterChip(
                    label = withDebtsLabel,
                    selected = filter == CounterpartyListFilter.WITH_DEBTS,
                    onClick = { filterName = CounterpartyListFilter.WITH_DEBTS.name },
                )
                FinancialFilterChip(
                    label = archivedLabel,
                    selected = filter == CounterpartyListFilter.ARCHIVED,
                    onClick = { filterName = CounterpartyListFilter.ARCHIVED.name },
                )
            }
        }
        if (visibleItems.isNotEmpty()) {
            item(key = "counterparties_count") {
                Text(
                    text = pluralStringResource(
                        R.plurals.counterparties_count,
                        visibleItems.size,
                        visibleItems.size,
                    ),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                )
            }
            itemsIndexed(
                items = visibleItems,
                key = { _, item -> "counterparty_${item.partyId}" },
                contentType = { _, _ -> "counterparty_row" },
            ) { index, item ->
                CounterpartyListRow(
                    item = item,
                    isFirst = index == 0,
                    isLast = index == visibleItems.lastIndex,
                    onClick = { onOpenCounterparty(item.partyId) },
                    modifier = motionAnimateItem(itemsReady),
                )
            }
        } else {
            item(key = "counterparties_empty") {
                CounterpartiesEmptyState(
                    noParties = parties.isEmpty(),
                    canReset = canReset,
                    onlyArchived = onlyArchived,
                    onShowArchive = { filterName = CounterpartyListFilter.ARCHIVED.name },
                    onReset = {
                        query = ""
                        filterName = CounterpartyListFilter.ALL.name
                    },
                )
            }
        }
    }
}

/**
 * Одна строка единого контейнера списка. Первая получает верхние скругления
 * 24dp, последняя — нижние; разделитель рисуется только между строками, а не
 * после последней. Аватар 42dp, имя в одну строку с многоточием, справа не
 * больше трёх валют отдельными подписанными суммами.
 */
@Composable
private fun CounterpartyListRow(
    item: CounterpartyListItem,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(
        topStart = if (isFirst) 24.dp else 0.dp,
        topEnd = if (isFirst) 24.dp else 0.dp,
        bottomStart = if (isLast) 24.dp else 0.dp,
        bottomEnd = if (isLast) 24.dp else 0.dp,
    )
    val archivedLabel = stringResource(R.string.counterparties_archived_badge)
    val direction = item.balances.map { debtDirectionLabel(it.netMinor) }.distinct().singleOrNull()
    val statusText = if (item.hasActiveDebts && direction != null) {
        stringResource(direction)
    } else {
        counterpartyStatusLabel(item.status)
    }
    val statusLine = if (item.archived) {
        stringResource(R.string.common_day_header_total, archivedLabel, statusText)
    } else {
        statusText
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = ExpeysiSpacing.CardPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CounterpartyAvatar(name = item.name, type = item.type, size = 42.dp, seed = item.partyId)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = statusLine,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (item.hasActiveDebts && item.balances.isNotEmpty()) {
                // Заполненная весовая колонка прижимает chevron к правому краю
                // независимо от того, одна валюта или три.
                Column(
                    modifier = Modifier.weight(0.72f),
                    horizontalAlignment = Alignment.End,
                ) {
                    item.balances.take(3).forEach { balance ->
                        FinanceAutoSizeMoneyText(
                            text = debtAmount(balance.netMinor, balance.currency),
                            color = debtBalanceColor(balance.netMinor),
                            maxFontSize = 14.5.sp,
                            minFontSize = 8.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                            lineHeightRatio = 18f / 14.5f,
                        )
                    }
                    if (item.balances.size > 3) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.counterparties_more_currencies,
                                item.balances.size - 3,
                                item.balances.size - 3,
                            ),
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
                thickness = 1.dp,
            )
        }
    }
}

/** Статус для разных направлений по валютам и отсутствующих долгов. */
@Composable
private fun counterpartyStatusLabel(status: CounterpartyDebtStatus): String = when (status) {
    CounterpartyDebtStatus.RECEIVABLE -> stringResource(R.string.debt_direction_receivable)
    CounterpartyDebtStatus.PAYABLE -> stringResource(R.string.debt_direction_payable)
    CounterpartyDebtStatus.MUTUAL -> stringResource(R.string.counterparties_status_mutual)
    CounterpartyDebtStatus.NONE -> stringResource(R.string.counterparties_status_none)
}

@Composable
private fun CounterpartiesEmptyState(
    noParties: Boolean,
    canReset: Boolean,
    onlyArchived: Boolean,
    onShowArchive: () -> Unit,
    onReset: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (onlyArchived) {
            Text(
                text = stringResource(R.string.counterparties_archived_only_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onShowArchive) {
                Text(stringResource(R.string.counterparties_filter_archived))
            }
        } else if (noParties) {
            Text(
                text = stringResource(R.string.parties_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.counterparties_empty_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = stringResource(R.string.history_search_empty),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            if (canReset) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onReset) {
                    Text(stringResource(R.string.history_filter_reset))
                }
            }
        }
    }
}
