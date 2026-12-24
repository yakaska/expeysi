package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.allocationTotals
import com.expeysi.app.data.ledger.historyEntryMatches
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.history.PeriodPickerSheet
import com.expeysi.app.ui.history.labelRes
import com.expeysi.app.ui.history.rangeLabel
import com.expeysi.core.ledger.EventType
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private enum class HistoryDialog { ACCOUNT, CATEGORY }

private val historyModes = listOf(
    R.string.history_mode_transactions,
    R.string.history_mode_categories,
    R.string.history_mode_accounts,
)

/**
 * История операций книги: общие выбранные фильтры, отдельная локальная валюта
 * и поиск только на вкладке операций.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun HistoryJournalScreen(
    book: UUID,
    catalog: BookCatalog,
    load: JournalLoader,
    initialAccountId: UUID?,
    initialPeriodDays: Int,
    initialCategoryId: UUID?,
    eventDetails: EventLoader,
    edit: (UUID) -> Unit,
    openDebt: (UUID) -> Unit,
    searchActive: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearchClose: () -> Unit,
    onSearchAvailable: (Boolean) -> Unit,
    currency: String,
    onGroupTitleChange: (String?) -> Unit,
) = key(book, initialAccountId, initialPeriodDays, initialCategoryId) {
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    var account by rememberSaveable {
        mutableStateOf(
            initialAccountId?.takeIf { id ->
                catalog.accounts.any { it.id == id && it.currency == currency }
            },
        )
    }
    var category by rememberSaveable { mutableStateOf(initialCategoryId) }
    LaunchedEffect(currency) {
        if (account != null && catalog.accounts.none { it.id == account && it.currency == currency }) {
            account = null
        }
    }
    var period by rememberSaveable { mutableStateOf(HistoryPeriod.ALL) }
    var custom by rememberSaveable { mutableStateOf(initialPeriodDays > 0) }
    var first by rememberSaveable {
        mutableStateOf(if (initialPeriodDays > 0) today.minusDays(initialPeriodDays - 1L) else null)
    }
    var last by rememberSaveable { mutableStateOf(today.takeIf { initialPeriodDays > 0 }) }
    var focused by rememberSaveable { mutableStateOf<UUID?>(null) }
    var group by rememberSaveable { mutableStateOf<UUID?>(null) }
    var dialog by remember { mutableStateOf<HistoryDialog?>(null) }
    var showPeriodPicker by remember { mutableStateOf(false) }
    val pager = rememberPagerState { historyModes.size }
    val scope = rememberCoroutineScope()
    val headerCollapsed = remember { mutableStateOf(false) }
    val collapseAllowed = remember { mutableStateOf(true) }
    val collapseAllowedNow = !searchActive && searchQuery.isBlank()
    SideEffect { collapseAllowed.value = collapseAllowedNow }
    LaunchedEffect(collapseAllowedNow) {
        if (!collapseAllowedNow) headerCollapsed.value = false
    }
    val headerScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f) headerCollapsed.value = false
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (collapseAllowed.value && consumed.y < 0f) headerCollapsed.value = true
                return Offset.Zero
            }
        }
    }
    val customRange = if (custom && first != null && last != null) {
        DateRangeFilter.ofDays(requireNotNull(first), requireNotNull(last), zone)
    } else {
        null
    }
    val periodLabel = customRange?.let { rangeLabel(it) } ?: stringResource(period.labelRes())
    val appliedAccount = account?.takeIf { id ->
        catalog.accounts.any { it.id == id && it.currency == currency }
    }
    val selectedAccount = catalog.accounts.find { it.id == appliedAccount }
    val selectedCategory = catalog.categories.find { it.id == category }
    val accountsChipLabel = historyChipLabel(
        defaultRes = R.string.home_accounts,
        selectedNames = listOfNotNull(selectedAccount?.name),
        countRes = R.string.history_accounts_count,
    )
    val categoriesChipLabel = historyChipLabel(
        defaultRes = R.string.history_mode_categories,
        selectedNames = listOfNotNull(selectedCategory?.name),
        countRes = R.string.history_categories_count,
    )
    val base = JournalFilter(
        book = book,
        first = first,
        last = last,
        account = appliedAccount,
        category = category,
        zone = zone,
        currency = currency.takeIf { it.isNotBlank() },
    )

    LaunchedEffect(base, pager.currentPage, group) {
        headerCollapsed.value = false
        val available = group == null && pager.currentPage == 0
        onSearchAvailable(available)
        if (!available && searchActive) onSearchClose()
    }
    LaunchedEffect(group, pager.currentPage, catalog.categories, catalog.accounts) {
        onGroupTitleChange(
            when {
                group == null -> null
                pager.currentPage == 2 -> catalog.accounts.firstOrNull { it.id == group }?.name
                else -> catalog.categories.firstOrNull { it.id == group }?.name
            },
        )
    }
    BackHandler(enabled = searchActive) { onSearchClose() }
    BackHandler(enabled = group != null) { group = null }

    focused?.let { HistoryDetails(book, it, catalog, eventDetails, { focused = null }, edit, openDebt) }
    when (dialog) {
        HistoryDialog.ACCOUNT -> {
            val all = stringResource(R.string.analysis_all_accounts)
            val options = catalog.accounts
                .filter { it.currency == currency }
                .map {
                    LedgerChoice(
                        it.id.toString(),
                        it.name,
                        if (it.archived) stringResource(R.string.account_archived_badge) else it.currency,
                    )
                }
            LedgerChoiceDialog(
                title = stringResource(R.string.home_accounts),
                choices = listOf(LedgerChoice("", all)) + options,
                selectedKey = appliedAccount?.toString().orEmpty(),
                onSelect = { value ->
                    account = value.takeIf { it.isNotEmpty() }?.let(UUID::fromString)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        HistoryDialog.CATEGORY -> {
            val all = stringResource(R.string.journal_all_categories)
            val options = catalog.categories.map { LedgerChoice(it.id.toString(), it.name) }
            LedgerChoiceDialog(
                title = stringResource(R.string.history_mode_categories),
                choices = listOf(LedgerChoice("", all)) + options,
                selectedKey = category?.toString().orEmpty(),
                onSelect = { value ->
                    category = value.takeIf { it.isNotEmpty() }?.let(UUID::fromString)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        null -> Unit
    }
    if (showPeriodPicker) {
        PeriodPickerSheet(
            period = period,
            customRange = customRange,
            onPeriodSelected = {
                period = it
                custom = false
                first = when (it) {
                    HistoryPeriod.DAY -> today
                    HistoryPeriod.WEEK -> today.minusDays(6)
                    HistoryPeriod.MONTH -> today.plusDays(1).minusMonths(1)
                    HistoryPeriod.QUARTER -> today.plusDays(1).minusMonths(3)
                    HistoryPeriod.HALF_YEAR -> today.plusDays(1).minusMonths(6)
                    HistoryPeriod.YEAR -> today.plusDays(1).minusYears(1)
                    HistoryPeriod.ALL -> null
                }
                last = today.takeIf { first != null }
            },
            onRangeSelected = { start, end ->
                custom = true
                first = start
                last = end
            },
            onDismiss = { showPeriodPicker = false },
        )
    }

    Column(Modifier.fillMaxSize().nestedScroll(headerScrollConnection)) {
        if (group != null) {
            Text(
                text = stringResource(R.string.history_detail_title_parts, periodLabel, currency),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        } else {
            AnimatedVisibility(visible = !headerCollapsed.value) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(40.dp),
                    ) {
                        historyModes.forEachIndexed { index, label ->
                            SegmentedButton(
                                selected = index == pager.currentPage,
                                onClick = { scope.launch { pager.animateScrollToPage(index) } },
                                shape = SegmentedButtonDefaults.itemShape(index, historyModes.size),
                                modifier = Modifier.height(40.dp),
                            ) { Text(stringResource(label), style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HistoryFilterChip(
                            label = periodLabel,
                            active = customRange != null || period != HistoryPeriod.ALL,
                            onClick = { showPeriodPicker = true },
                            modifier = Modifier.weight(1f),
                        )
                        if (pager.currentPage != 2) {
                            HistoryFilterChip(
                                label = accountsChipLabel,
                                active = selectedAccount != null,
                                onClick = { dialog = HistoryDialog.ACCOUNT },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pager.currentPage == 0) {
                            HistoryFilterChip(
                                label = categoriesChipLabel,
                                active = selectedCategory != null,
                                onClick = { dialog = HistoryDialog.CATEGORY },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        val holder = rememberSaveableStateHolder()
        if (group != null) {
            val groupId = requireNotNull(group)
            val accountsGroup = pager.currentPage == 2
            val groupFilter = if (accountsGroup) {
                base.copy(account = groupId, category = null)
            } else {
                base.copy(category = groupId)
            }
            holder.SaveableStateProvider(groupId) {
                HistoryOperationsFeed(
                    filter = groupFilter,
                    catalog = catalog,
                    load = load,
                    searchQuery = "",
                    currency = currency,
                    categoryDrilldown = !accountsGroup,
                    onOpen = { focused = it },
                )
            }
        } else {
            holder.SaveableStateProvider("pages") {
                HorizontalPager(pager, Modifier.weight(1f)) { index ->
                    when (index) {
                        0 -> HistoryOperationsFeed(
                            filter = base,
                            catalog = catalog,
                            load = load,
                            searchQuery = searchQuery,
                            currency = currency,
                            onOpen = { focused = it },
                        )
                        1 -> HistoryGroups(
                            filter = base.copy(category = null, summaryOnly = true),
                            catalog = catalog,
                            load = load,
                            select = { group = it },
                            contentTopPadding = 8.dp,
                        )
                        else -> HistoryGroups(
                            filter = base.copy(
                                account = null,
                                category = null,
                                summaryOnly = true,
                                groupAccounts = true,
                            ),
                            catalog = catalog,
                            load = load,
                            select = { group = it },
                            contentTopPadding = 8.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryFilterChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    BoxWithConstraints(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (active) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { selected = active }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val labelMaxWidth = maxWidth - 22.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = labelMaxWidth),
            )
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(18.dp),
            )
        }
    }
}

@Composable
private fun historyChipLabel(
    defaultRes: Int,
    selectedNames: List<String>,
    countRes: Int,
): String = when (selectedNames.size) {
    0 -> stringResource(defaultRes)
    1 -> selectedNames.single()
    else -> stringResource(countRes, selectedNames.size)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryOperationsFeed(
    filter: JournalFilter,
    catalog: BookCatalog,
    load: JournalLoader,
    searchQuery: String,
    currency: String,
    categoryDrilldown: Boolean = false,
    onOpen: (UUID) -> Unit,
) = key(filter) {
    val list = rememberLazyListState()
    val searching = searchQuery.trim().isNotEmpty()
    var previousQuery by rememberSaveable { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (previousQuery != searchQuery) {
            previousQuery = searchQuery
            list.scrollToItem(0)
        }
    }
    val pages = rememberJournalPages(filter, list, load, loadAll = searching)
    val page = pages.firstOrNull()
    if (page == null || searching && pages.lastOrNull()?.next != null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        val loaded = pages.flatMap { it.entries }.distinctBy { it.id }
        val entries = if (searching) loaded.filter { historyEntryMatches(it, catalog, searchQuery) } else loaded
        val days = entries.groupBy { millisToLocalDate(it.date) }
        val daily = if (searching) days.mapValues { (_, rows) -> rows.allocationTotals() } else emptyMap()
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (entries.isEmpty()) item {
                Text(stringResource(if (searching) R.string.history_search_empty else R.string.report_empty))
            }
            days.forEach { (date, rows) ->
                stickyHeader(key = date.toEpochDay()) {
                    val dayTotals = if (searching) {
                        daily[date].orEmpty()
                    } else {
                        pages.firstNotNullOfOrNull { it.daily[date] }.orEmpty()
                    }
                    LedgerDayHeader(date, dayTotals)
                }
                items(rows, key = { it.id }) { entry ->
                    HomeEntryRow(
                        entry,
                        catalog,
                        { onOpen(entry.id) },
                        categoryOnly = filter.category != null,
                        secondaryAmountText = if (categoryDrilldown) historySplitCaption(entry, currency) else null,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            if (!searching && pages.last().next != null) item {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun historySplitCaption(entry: DebtEventSummary, currency: String): String? {
    if (entry.type != EventType.INCOME && entry.type != EventType.EXPENSE) return null
    val part = entry.categoryAllocations.firstOrNull() ?: return null
    val rowAmount = entry.categoryAllocations.sumOf { it.amountMinor }
    val operationTotal = entry.allCategoryAllocations
        .filter { it.currency == currency && it.direction == part.direction }
        .sumOf { it.amountMinor }
    if (rowAmount >= operationTotal) return null
    return stringResource(R.string.history_split_of_total, homeMoney(operationTotal, currency))
}
