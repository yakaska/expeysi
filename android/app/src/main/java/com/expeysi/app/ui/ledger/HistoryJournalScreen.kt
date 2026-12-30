package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.data.ledger.allocationTotals
import com.expeysi.app.data.ledger.historyEntryMatches
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.ui.common.ContentLoadingIndicator
import com.expeysi.app.ui.history.PeriodPickerSheet
import com.expeysi.app.ui.history.labelRes
import com.expeysi.app.ui.history.rangeLabel
import com.expeysi.app.ui.motion.LocalMotionContentActive
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.MotionTabContent
import com.expeysi.app.ui.motion.motionAnimateItem
import com.expeysi.app.ui.motion.rememberMotionItemsReady
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.Direction
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private enum class HistoryFilterSheet { ACCOUNTS, CATEGORIES, CURRENCY }

private enum class HistoryOperationsDirection(val direction: Direction?) {
    ALL(null),
    EXPENSE(Direction.EXPENSE),
    INCOME(Direction.INCOME),
}

private data class HistoryFeedSnapshot(
    val filter: JournalFilter,
    val pages: List<JournalPage>,
    val searchQuery: String,
)

internal fun JournalFilter.sameBookAndCurrency(other: JournalFilter): Boolean = book == other.book && currency == other.currency

private fun Direction?.toOperationsDirectionOrAll(): HistoryOperationsDirection = when (this) {
    null -> HistoryOperationsDirection.ALL
    Direction.INCOME -> HistoryOperationsDirection.INCOME
    Direction.EXPENSE -> HistoryOperationsDirection.EXPENSE
}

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
    mode: HistoryView,
    filtersOpen: Boolean,
    onCollapse: () -> Unit,
    onCount: (Int) -> Unit,
    defaultCurrency: String,
    onCurrency: (String) -> Unit,
    currency: String,
    onGroupTitleChange: (String?) -> Unit,
    onCreate: (() -> Unit)? = null,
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
        mutableStateOf(initialDirection.toOperationsDirectionOrAll())
    }
    val focus = LocalFocusManager.current
    var query by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank() && searchQuery != query) delay(220)
        query = searchQuery
    }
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
    val contentActive = LocalMotionContentActive.current
    var categorySnapshot by remember(book, currency) { mutableStateOf<JournalPage?>(null) }
    var accountsSnapshot by remember(book, currency) { mutableStateOf<JournalPage?>(null) }
    val operationsFeedSnapshot = remember(book, currency) {
        mutableStateOf<HistoryFeedSnapshot?>(null)
    }
    val groupFeedSnapshot = remember(book, currency, group) {
        mutableStateOf<HistoryFeedSnapshot?>(null)
    }
    val categoriesLoaded by remember(categoriesFilter, contentActive) {
        if (contentActive) load(categoriesFilter, null) else emptyFlow<JournalPage?>()
    }.collectAsStateWithLifecycle(initialValue = null)
    val freshCategoryPage = categoriesLoaded?.takeIf { it.filter == categoriesFilter }
    val categoryRetained = categorySnapshot?.takeIf { it.filter.sameBookAndCurrency(categoriesFilter) }
    val categoriesStale = freshCategoryPage == null && categoryRetained != null
    val categoryPage = freshCategoryPage ?: categoryRetained
    SideEffect {
        if (freshCategoryPage != null) categorySnapshot = freshCategoryPage
    }
    val operationsFilter = base.copy(direction = operationsDirection.direction)
    val accountsFilter = base.copy(
        account = null,
        accounts = emptySet(),
        category = null,
        categories = emptySet(),
        summaryOnly = true,
        groupAccounts = true,
    )
    val accountsLoaded by remember(accountsFilter, contentActive) {
        if (contentActive) load(accountsFilter, null) else emptyFlow<JournalPage?>()
    }.collectAsStateWithLifecycle(initialValue = null)
    val freshAccountsPage = accountsLoaded?.takeIf { it.filter == accountsFilter }
    val accountsRetained = accountsSnapshot?.takeIf { it.filter.sameBookAndCurrency(accountsFilter) }
    val accountsStale = freshAccountsPage == null && accountsRetained != null
    val accountsPage = freshAccountsPage ?: accountsRetained
    SideEffect {
        if (freshAccountsPage != null) accountsSnapshot = freshAccountsPage
    }
    val count = listOf(
        periodActive,
        currency != defaultCurrency,
        mode != HistoryView.ACCOUNTS && appliedAccounts.isNotEmpty(),
        mode == HistoryView.OPERATIONS && appliedCategories.isNotEmpty(),
        mode == HistoryView.OPERATIONS && searchQuery.isNotBlank(),
        when (mode) {
            HistoryView.OPERATIONS -> operationsDirection != HistoryOperationsDirection.ALL
            HistoryView.CATEGORIES -> categoryDirection != Direction.EXPENSE
            HistoryView.ACCOUNTS -> false
        },
    ).count { it }
    LaunchedEffect(count, contentActive) { if (contentActive) onCount(count) }
    val reset: (() -> Unit)? = if (count == 0) {
        null
    } else {
        (
            {
                period = HistoryPeriod.ALL
                custom = false
                first = null
                last = null
                selectedAccountsValue = ""
                selectedCategoriesValue = ""
                categoryDirection = Direction.EXPENSE
                operationsDirection = HistoryOperationsDirection.ALL
                query = ""
                onSearchQueryChange("")
                onCurrency(defaultCurrency)
            }
            )
    }
    LaunchedEffect(group, mode, catalog.categories, catalog.accounts, contentActive) {
        if (!contentActive) return@LaunchedEffect
        onGroupTitleChange(
            when {
                group == null -> null
                mode == HistoryView.ACCOUNTS -> catalog.accounts.firstOrNull { it.id == group }?.name
                else -> catalog.categories.firstOrNull { it.id == group }?.name
            },
        )
    }
    BackHandler(enabled = contentActive && searchActive) { onSearchClose() }
    BackHandler(enabled = contentActive && group != null && !searchActive) { group = null }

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
            val usagePage by remember(usageFilter, contentActive) {
                if (contentActive) load(usageFilter, null) else emptyFlow<JournalPage?>()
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
        HistoryFilterSheet.CURRENCY -> LedgerCurrencyPickerDialog(
            selectedCode = currency,
            currencies = catalog.currencies,
            subtitle = stringResource(R.string.currency_picker_subtitle_report),
            onSelect = {
                onCurrency(it)
                sheet = null
            },
            onDismiss = { sheet = null },
        )
        null -> Unit
    }

    val expanded = searchActive && filtersOpen && group == null
    Column(Modifier.fillMaxSize().imePadding().collapseHistoryFilters(expanded, onCollapse)) {
        if (group != null) {
            Text(
                text = stringResource(R.string.history_detail_title_parts, periodLabel, currency),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        MotionExpandable(visible = expanded) {
            val options = buildList {
                add(
                    HistoryChoice(periodLabel, showPeriodPicker) {
                        focus.clearFocus()
                        showPeriodPicker = true
                    },
                )
                if (catalog.currencies.size > 1) {
                    add(
                        HistoryChoice(currency, sheet == HistoryFilterSheet.CURRENCY) {
                            focus.clearFocus()
                            sheet = HistoryFilterSheet.CURRENCY
                        },
                    )
                }
                if (mode != HistoryView.ACCOUNTS) {
                    add(
                        HistoryChoice(accountsChipLabel, sheet == HistoryFilterSheet.ACCOUNTS) {
                            focus.clearFocus()
                            sheet = HistoryFilterSheet.ACCOUNTS
                        },
                    )
                }
                if (mode == HistoryView.OPERATIONS) {
                    add(
                        HistoryChoice(categoriesChipLabel, sheet == HistoryFilterSheet.CATEGORIES) {
                            focus.clearFocus()
                            sheet = HistoryFilterSheet.CATEGORIES
                        },
                    )
                }
            }
            HistoryFilters(
                mode = mode,
                directionIndex = if (mode == HistoryView.OPERATIONS) {
                    operationsDirection.ordinal
                } else if (categoryDirection == Direction.EXPENSE) {
                    0
                } else {
                    1
                },
                onDirection = { index ->
                    if (mode == HistoryView.OPERATIONS) {
                        operationsDirection = HistoryOperationsDirection.entries[index]
                    } else {
                        categoryDirection = if (index == 0) Direction.EXPENSE else Direction.INCOME
                    }
                },
                choices = options,
                reset = reset,
            )
        }
        val holder = rememberSaveableStateHolder()
        if (group != null) {
            val groupId = requireNotNull(group)
            val accountsGroup = mode == HistoryView.ACCOUNTS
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
                    snapshotHolder = groupFeedSnapshot,
                )
            }
        } else {
            MotionTabContent(mode, { it.ordinal }, Modifier.weight(1f)) { view ->
                holder.SaveableStateProvider(view.name) {
                    when (view) {
                        HistoryView.OPERATIONS -> HistoryOperationsFeed(
                            filter = operationsFilter,
                            catalog = catalog,
                            load = load,
                            searchQuery = query,
                            currency = currency,
                            resetAction = reset,
                            onOpen = { focused = it },
                            snapshotHolder = operationsFeedSnapshot,
                            onCreate = onCreate,
                            clearSearch = { onSearchQueryChange("") },
                        )
                        HistoryView.CATEGORIES -> HistoryCategoriesTab(
                            filter = categoriesFilter,
                            page = categoryPage,
                            catalog = catalog,
                            direction = categoryDirection,
                            currency = currency,
                            onSelect = {
                                if (searchActive) onSearchClose()
                                group = it
                            },
                            resetAction = reset,
                            stale = categoriesStale,
                        )
                        HistoryView.ACCOUNTS -> HistoryAccountsTab(
                            page = accountsPage,
                            filter = accountsFilter,
                            catalog = catalog,
                            currency = currency,
                            onSelect = {
                                if (searchActive) onSearchClose()
                                group = it
                            },
                            resetAction = reset,
                            stale = accountsStale,
                        )
                    }
                }
            }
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
    resetAction: (() -> Unit)? = null,
    onOpen: (UUID) -> Unit,
    snapshotHolder: MutableState<HistoryFeedSnapshot?>,
    onCreate: (() -> Unit)? = null,
    clearSearch: (() -> Unit)? = null,
) = key(filter) {
    val list = rememberLazyListState()
    val screenActive = LocalMotionContentActive.current
    val searching = searchQuery.trim().isNotEmpty()
    var previousQuery by rememberSaveable { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (previousQuery != searchQuery) {
            previousQuery = searchQuery
            list.scrollToItem(0)
        }
    }
    val pages = rememberJournalPages(filter, list, load, loadAll = searching, active = screenActive)
    val page = pages.firstOrNull()
    val freshReady = page != null &&
        page.filter == filter &&
        (!searching || pages.lastOrNull()?.next == null)
    SideEffect {
        if (freshReady) snapshotHolder.value = HistoryFeedSnapshot(filter, pages, searchQuery)
    }
    val retained = snapshotHolder.value?.takeIf {
        it.filter.sameBookAndCurrency(filter)
    }
    val stale = !freshReady && retained != null
    if (!freshReady && !stale) {
        HistoryTabLoading()
    } else {
        val displayPages = if (freshReady) pages else requireNotNull(retained).pages
        val displayFilter = if (freshReady) filter else requireNotNull(retained).filter
        val itemsReady = rememberMotionItemsReady(
            contextKey = Triple(displayFilter, displayPages.size, searchQuery.trim()),
            ready = freshReady,
        )
        val loaded = remember(displayPages) { displayPages.flatMap { it.entries }.distinctBy { it.id } }
        val entries = remember(loaded, searching, searchQuery, catalog) {
            if (searching) loaded.filter { historyEntryMatches(it, catalog, searchQuery) } else loaded
        }
        val zone = ZoneId.systemDefault()
        val days = remember(entries, zone) { entries.groupBy { millisToLocalDate(it.date) } }
        val daily = remember(searching, days) {
            if (searching) days.mapValues { (_, rows) -> rows.allocationTotals() } else emptyMap()
        }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = ledgerListPadding(),
        ) {
            if (entries.isEmpty()) {
                item(key = "empty") {
                    val first = !searching &&
                        resetAction == null &&
                        onCreate != null &&
                        catalog.operations.isEmpty() &&
                        catalog.debtEvents.isEmpty()
                    val needsAccount = first && catalog.accounts.isEmpty()
                    val emptyRes = when {
                        needsAccount -> R.string.accounts_empty_title
                        first -> R.string.home_operations_empty
                        searching -> R.string.history_search_empty
                        resetAction != null -> R.string.history_empty_filtered
                        displayFilter.direction == Direction.EXPENSE -> R.string.history_no_expenses
                        displayFilter.direction == Direction.INCOME -> R.string.history_no_income
                        else -> R.string.report_empty
                    }
                    AppEmptyState(
                        illustration = when {
                            needsAccount -> R.drawable.empty_accounts
                            searching -> R.drawable.empty_search
                            resetAction != null -> R.drawable.empty_filters
                            else -> R.drawable.empty_operations
                        },
                        title = stringResource(emptyRes),
                        body = when {
                            needsAccount -> stringResource(R.string.accounts_empty_body)
                            first -> stringResource(R.string.home_operations_hint)
                            else -> null
                        },
                        actionLabel = when {
                            searching -> stringResource(R.string.common_search_clear)
                            needsAccount -> stringResource(R.string.account_create_action)
                            first -> stringResource(R.string.home_add_transaction)
                            else -> stringResource(R.string.history_filter_reset)
                        },
                        onAction = when {
                            searching -> clearSearch
                            first -> onCreate
                            else -> resetAction
                        },
                        addAction = first,
                    )
                }
            }
            days.entries.forEachIndexed { dayIndex, (date, rows) ->
                stickyHeader(key = "day-header-${date.toEpochDay()}") {
                    val dayTotals = if (searching) {
                        daily[date].orEmpty()
                    } else {
                        displayPages.firstNotNullOfOrNull { it.daily[date] }.orEmpty()
                    }
                    HistoryDayHeader(
                        date = date,
                        totalText = ledgerDayNetText(dayTotals),
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.background)
                            .padding(
                                top = if (dayIndex == 0) ExpeysiSpacing.CardGroupGap else ExpeysiSpacing.BlockGap,
                                bottom = ExpeysiSpacing.InnerGap,
                            ),
                    )
                }
                item(key = "day-card-${date.toEpochDay()}") {
                    HistoryDayCard(
                        entries = rows,
                        catalog = catalog,
                        currency = currency,
                        categoryOnly = displayFilter.categoryIds.isNotEmpty(),
                        categoryDrilldown = categoryDrilldown,
                        onOpen = { if (!stale) onOpen(it) },
                        modifier = motionAnimateItem(itemsReady),
                    )
                }
            }
            if (!searching && displayPages.last().next != null) {
                item(key = "loading-more") {
                    ContentLoadingIndicator(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                    )
                }
            }
        }
    }
}
