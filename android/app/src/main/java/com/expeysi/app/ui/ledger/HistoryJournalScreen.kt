package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.allocationTotals
import com.expeysi.app.data.ledger.historyEntryMatches
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.history.PeriodPickerSheet
import com.expeysi.app.ui.history.labelRes
import com.expeysi.app.ui.history.rangeLabel
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.Direction
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private enum class HistoryFilterSheet { ACCOUNTS, CATEGORIES }

private enum class HistoryOperationsDirection(val direction: Direction?) {
    ALL(null),
    EXPENSE(Direction.EXPENSE),
    INCOME(Direction.INCOME),
}

private fun Direction?.toHistoryOperationsDirection(): HistoryOperationsDirection = when (this) {
    Direction.INCOME -> HistoryOperationsDirection.INCOME
    Direction.EXPENSE, null -> HistoryOperationsDirection.EXPENSE
}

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
    initialDirection: Direction? = null,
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
) = key(book, initialAccountId, initialPeriodDays, initialCategoryId, initialDirection) {
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val initialAccounts = initialAccountId
        ?.takeIf { id -> catalog.accounts.any { it.id == id && it.currency == currency } }
        ?.let { setOf(it) }
        .orEmpty()
    var selectedAccountsValue by rememberSaveable { mutableStateOf(encodeIds(initialAccounts)) }
    val selectedAccountIds = remember(selectedAccountsValue) { decodeIds(selectedAccountsValue) }
    var selectedCategoriesValue by rememberSaveable {
        mutableStateOf(initialCategoryId?.let { encodeIds(setOf(it)) }.orEmpty())
    }
    val selectedCategoryIds = remember(selectedCategoriesValue) { decodeIds(selectedCategoriesValue) }
    LaunchedEffect(currency) {
        val allowed = catalog.accounts.filter { it.currency == currency }.mapTo(mutableSetOf()) { it.id }
        val kept = selectedAccountIds.intersect(allowed)
        if (kept != selectedAccountIds) {
            selectedAccountsValue = encodeIds(kept)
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
    var sheet by remember { mutableStateOf<HistoryFilterSheet?>(null) }
    var showPeriodPicker by remember { mutableStateOf(false) }
    var categoryDirection by rememberSaveable { mutableStateOf(Direction.EXPENSE) }
    var operationsDirection by rememberSaveable {
        mutableStateOf(initialDirection.toHistoryOperationsDirection())
    }
    val pager = rememberPagerState { historyModes.size }
    val scope = rememberCoroutineScope()
    val customRange = if (custom && first != null && last != null) {
        DateRangeFilter.ofDays(requireNotNull(first), requireNotNull(last), zone)
    } else {
        null
    }
    val periodActive = customRange != null || period != HistoryPeriod.ALL
    val periodLabel = customRange?.let { rangeLabel(it) } ?: stringResource(period.labelRes())
    val appliedAccounts = selectedAccountIds.filterTo(mutableSetOf()) { id ->
        catalog.accounts.any { it.id == id && it.currency == currency }
    }
    val appliedCategories = selectedCategoryIds.filterTo(mutableSetOf()) { id ->
        catalog.categories.any { it.id == id }
    }
    val selectedAccountNames = catalog.accounts.filter { it.id in appliedAccounts }.map { it.name }
    val selectedCategoryNames = catalog.categories.filter { it.id in appliedCategories }.map { it.name }
    val accountsChipLabel = historyChipLabel(
        defaultRes = R.string.home_accounts,
        selectedNames = selectedAccountNames,
        countRes = R.string.history_accounts_count,
    )
    val categoriesChipLabel = historyChipLabel(
        defaultRes = R.string.history_mode_categories,
        selectedNames = selectedCategoryNames,
        countRes = R.string.history_categories_count,
    )
    val base = JournalFilter(
        book = book,
        first = first,
        last = last,
        accounts = appliedAccounts,
        categories = appliedCategories,
        zone = zone,
        currency = currency.takeIf { it.isNotBlank() },
    )
    val categoriesFilter = base.copy(
        category = null,
        categories = emptySet(),
        direction = null,
        summaryOnly = true,
    )
    val categoriesLoaded by remember(categoriesFilter) {
        load(categoriesFilter, null)
    }.collectAsStateWithLifecycle(initialValue = null)
    val categoryPage = categoriesLoaded?.takeIf { it.filter == categoriesFilter }
    val operationsFilter = base.copy(direction = operationsDirection.direction)
    val operationsSummaryFilter = operationsFilter.copy(summaryOnly = true)
    val accountsFilter = base.copy(
        account = null,
        accounts = emptySet(),
        category = null,
        categories = emptySet(),
        summaryOnly = true,
        groupAccounts = true,
    )
    val accountsLoaded by remember(accountsFilter) {
        load(accountsFilter, null)
    }.collectAsStateWithLifecycle(initialValue = null)
    val accountsPage = accountsLoaded?.takeIf { it.filter == accountsFilter }
    val operationsLoaded by remember(operationsSummaryFilter) {
        load(operationsSummaryFilter, null)
    }.collectAsStateWithLifecycle(initialValue = null)
    val operationTotals = operationsLoaded
        ?.takeIf { it.filter == operationsSummaryFilter }
        ?.totals
        ?.filter { it.currency == currency }
        .orEmpty()
    val operationsExpenseTotal = operationTotals.filter { it.direction == Direction.EXPENSE }.sumOf { it.total }
    val operationsIncomeTotal = operationTotals.filter { it.direction == Direction.INCOME }.sumOf { it.total }
    val operationsTotalText = operationsLoaded
        ?.takeIf { it.filter == operationsSummaryFilter }
        ?.let {
            when (operationsDirection) {
                HistoryOperationsDirection.ALL -> homeMoney(operationsIncomeTotal - operationsExpenseTotal, currency)
                HistoryOperationsDirection.EXPENSE -> homeMoney(operationsExpenseTotal, currency)
                HistoryOperationsDirection.INCOME -> homeMoney(operationsIncomeTotal, currency)
            }
        }
    val periodReset: () -> Unit = {
        period = HistoryPeriod.ALL
        custom = false
        first = null
        last = null
    }
    val resetOperationsFilters: () -> Unit = {
        selectedAccountsValue = ""
        selectedCategoriesValue = ""
        periodReset()
    }
    val resetCategoriesFilters: () -> Unit = {
        selectedAccountsValue = ""
        periodReset()
    }
    val resetAccountsFilters: () -> Unit = periodReset
    val operationsFiltersActive = periodActive || appliedAccounts.isNotEmpty() || appliedCategories.isNotEmpty()
    val categoriesFiltersActive = periodActive || appliedAccounts.isNotEmpty()

    LaunchedEffect(base, pager.currentPage, group) {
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
    when (sheet) {
        HistoryFilterSheet.ACCOUNTS -> HistoryAccountFilterSheet(
            accounts = catalog.accounts,
            currency = currency,
            initialSelection = appliedAccounts,
            onApply = {
                selectedAccountsValue = encodeIds(it)
                sheet = null
            },
            onDismiss = { sheet = null },
        )
        HistoryFilterSheet.CATEGORIES -> {
            val usageFilter = remember(book) { JournalFilter(book = book, summaryOnly = true) }
            val usagePage by remember(usageFilter) {
                load(usageFilter, null)
            }.collectAsStateWithLifecycle(initialValue = null)
            val popularity = remember(usagePage) {
                val result = mutableMapOf<UUID, Int>()
                usagePage?.counts.orEmpty().forEach { (key, count) ->
                    result[key.categoryId] = (result[key.categoryId] ?: 0) + count
                }
                result
            }
            HistoryCategoryFilterSheet(
                categories = catalog.categories,
                initialSelection = appliedCategories,
                onApply = {
                    selectedCategoriesValue = encodeIds(it)
                    sheet = null
                },
                onDismiss = { sheet = null },
                popularity = popularity,
            )
        }
        null -> Unit
    }

    Column(Modifier.fillMaxSize()) {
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
            HistoryModeSelector(
                selectedIndex = pager.currentPage,
                onSelect = { index ->
                    if (index != pager.currentPage) scope.launch { pager.animateScrollToPage(index) }
                },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
        val holder = rememberSaveableStateHolder()
        if (group != null) {
            val groupId = requireNotNull(group)
            val accountsGroup = pager.currentPage == 2
            val groupFilter = if (accountsGroup) {
                base.copy(
                    account = null,
                    accounts = setOf(groupId),
                    category = null,
                    categories = emptySet(),
                )
            } else {
                base.copy(category = null, categories = setOf(groupId))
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
                            filter = operationsFilter,
                            catalog = catalog,
                            load = load,
                            searchQuery = searchQuery,
                            currency = currency,
                            filterBar = {
                                HistoryFilterBar(
                                    mode = 0,
                                    periodLabel = periodLabel,
                                    periodActive = periodActive,
                                    onPeriod = { showPeriodPicker = true },
                                    accountsLabel = accountsChipLabel,
                                    accountsActive = appliedAccounts.isNotEmpty(),
                                    onAccounts = { sheet = HistoryFilterSheet.ACCOUNTS },
                                    categoriesLabel = categoriesChipLabel,
                                    categoriesActive = appliedCategories.isNotEmpty(),
                                    onCategories = { sheet = HistoryFilterSheet.CATEGORIES },
                                )
                            },
                            directionBar = {
                                HistoryDirectionTabs(
                                    direction = operationsDirection.direction,
                                    onDirection = { selected ->
                                        operationsDirection = when (selected) {
                                            null -> HistoryOperationsDirection.ALL
                                            Direction.EXPENSE -> HistoryOperationsDirection.EXPENSE
                                            Direction.INCOME -> HistoryOperationsDirection.INCOME
                                        }
                                    },
                                    showAll = true,
                                    totalText = operationsTotalText,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            },
                            resetAction = if (operationsFiltersActive) resetOperationsFilters else null,
                            onOpen = { focused = it },
                        )
                        1 -> HistoryCategoriesTab(
                            filter = categoriesFilter,
                            page = categoryPage,
                            catalog = catalog,
                            direction = categoryDirection,
                            currency = currency,
                            filterBar = {
                                HistoryFilterBar(
                                    mode = 1,
                                    periodLabel = periodLabel,
                                    periodActive = periodActive,
                                    onPeriod = { showPeriodPicker = true },
                                    accountsLabel = accountsChipLabel,
                                    accountsActive = appliedAccounts.isNotEmpty(),
                                    onAccounts = { sheet = HistoryFilterSheet.ACCOUNTS },
                                    categoriesLabel = categoriesChipLabel,
                                    categoriesActive = appliedCategories.isNotEmpty(),
                                    onCategories = {},
                                )
                            },
                            typeSelector = {
                                HistoryDirectionTabs(
                                    direction = categoryDirection,
                                    onDirection = { selected ->
                                        if (selected != null) categoryDirection = selected
                                    },
                                    showAll = false,
                                    totalText = null,
                                )
                            },
                            onSelect = { group = it },
                            resetAction = if (categoriesFiltersActive) resetCategoriesFilters else null,
                        )
                        else -> HistoryAccountsTab(
                            page = accountsPage,
                            filter = accountsFilter,
                            catalog = catalog,
                            currency = currency,
                            filterBar = {
                                HistoryFilterBar(
                                    mode = 2,
                                    periodLabel = periodLabel,
                                    periodActive = periodActive,
                                    onPeriod = { showPeriodPicker = true },
                                    accountsLabel = accountsChipLabel,
                                    accountsActive = appliedAccounts.isNotEmpty(),
                                    onAccounts = {},
                                    categoriesLabel = categoriesChipLabel,
                                    categoriesActive = appliedCategories.isNotEmpty(),
                                    onCategories = {},
                                )
                            },
                            onSelect = { group = it },
                            resetAction = if (periodActive) resetAccountsFilters else null,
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
    leadingIcon: ImageVector? = null,
) {
    // Внешний вид и семантика — у общего финансового чипа; у History прежняя
    // стрелка раскрытия остаётся хвостовой иконкой.
    FinancialFilterChip(
        label = label,
        selected = active,
        onClick = onClick,
        leadingIcon = leadingIcon,
        trailingIcon = Icons.Outlined.ExpandMore,
        labelMaxWidth = 1000.dp,
    )
}

/** Единая строка контекстных фильтров текущего режима. */
@Composable
internal fun HistoryFilterBar(
    mode: Int,
    periodLabel: String,
    periodActive: Boolean,
    onPeriod: () -> Unit,
    accountsLabel: String,
    accountsActive: Boolean,
    onAccounts: () -> Unit,
    categoriesLabel: String,
    categoriesActive: Boolean,
    onCategories: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
    ) {
        HistoryFilterChip(
            label = periodLabel,
            active = periodActive,
            onClick = onPeriod,
        )
        if (mode != 2) {
            HistoryFilterChip(
                label = accountsLabel,
                active = accountsActive,
                onClick = onAccounts,
                leadingIcon = Icons.Outlined.AccountBalanceWallet,
            )
        }
        if (mode == 0) {
            HistoryFilterChip(
                label = categoriesLabel,
                active = categoriesActive,
                onClick = onCategories,
                leadingIcon = Icons.Outlined.Category,
            )
        }
    }
}

private fun encodeIds(ids: Set<UUID>): String = ids.joinToString(",") { it.toString() }

private fun decodeIds(value: String): Set<UUID> = value
    .split(',')
    .mapNotNull { part ->
        part.takeIf { it.isNotBlank() }?.let { runCatching { UUID.fromString(it) }.getOrNull() }
    }
    .toSet()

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
    filterBar: (@Composable () -> Unit)? = null,
    directionBar: (@Composable () -> Unit)? = null,
    resetAction: (() -> Unit)? = null,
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
        if (filterBar != null) {
            HistoryTabLoading(filterBar = filterBar, secondary = directionBar)
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    } else {
        val loaded = pages.flatMap { it.entries }.distinctBy { it.id }
        val entries = if (searching) loaded.filter { historyEntryMatches(it, catalog, searchQuery) } else loaded
        val days = entries.groupBy { millisToLocalDate(it.date) }
        val daily = if (searching) days.mapValues { (_, rows) -> rows.allocationTotals() } else emptyMap()
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        ) {
            if (filterBar != null) item(key = "filters") { filterBar() }
            if (directionBar != null) item(key = "direction") { directionBar() }
            if (entries.isEmpty()) {
                item(key = "empty") {
                    val emptyRes = when {
                        searching -> R.string.history_search_empty
                        resetAction != null -> R.string.history_empty_filtered
                        filter.direction == Direction.EXPENSE -> R.string.history_no_expenses
                        filter.direction == Direction.INCOME -> R.string.history_no_income
                        else -> R.string.report_empty
                    }
                    HistoryEmptyState(
                        icon = if (searching) Icons.Outlined.Search else Icons.Outlined.Receipt,
                        title = stringResource(emptyRes),
                        actionLabel = if (resetAction != null && !searching) stringResource(R.string.history_filter_reset) else null,
                        onAction = resetAction,
                    )
                }
            }
            days.entries.forEachIndexed { dayIndex, (date, rows) ->
                stickyHeader(key = "day-header-${date.toEpochDay()}") {
                    val dayTotals = if (searching) {
                        daily[date].orEmpty()
                    } else {
                        pages.firstNotNullOfOrNull { it.daily[date] }.orEmpty()
                    }
                    HistoryDayHeader(
                        date = date,
                        operationCount = rows.size,
                        totalText = ledgerDayNetText(dayTotals),
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.background)
                            .padding(
                                top = if (dayIndex == 0) 16.dp else 20.dp,
                                bottom = 8.dp,
                            ),
                    )
                }
                item(key = "day-card-${date.toEpochDay()}") {
                    HistoryDayCard(
                        entries = rows,
                        catalog = catalog,
                        currency = currency,
                        categoryOnly = filter.categoryIds.isNotEmpty(),
                        categoryDrilldown = categoryDrilldown,
                        onOpen = onOpen,
                    )
                }
            }
            if (!searching && pages.last().next != null) item(key = "loading-more") {
                LinearProgressIndicator(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
        }
    }
}
