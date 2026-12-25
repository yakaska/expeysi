package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategoryKey
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.data.ledger.allocationTotals
import com.expeysi.app.data.ledger.historyEntryMatches
import com.expeysi.app.domain.CategoryShares
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.common.operationsLabel
import com.expeysi.app.ui.history.PeriodPickerSheet
import com.expeysi.app.ui.history.labelRes
import com.expeysi.app.ui.history.rangeLabel
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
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
    val categoryTotal = categoryPage?.totals
        ?.filter { it.direction == categoryDirection && it.currency == currency }
        ?.sumOf { it.total }
        ?: 0L
    val operationsFilter = base.copy(direction = operationsDirection.direction)
    val operationsSummaryFilter = operationsFilter.copy(summaryOnly = true)
    val operationsLoaded by remember(operationsSummaryFilter) {
        load(operationsSummaryFilter, null)
    }.collectAsStateWithLifecycle(initialValue = null)
    val operationsTotal = operationsLoaded
        ?.takeIf { it.filter == operationsSummaryFilter }
        ?.totals
        ?.filter { it.currency == currency }
        ?.sumOf { it.total }
        ?: 0L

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
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HistoryFilterChip(
                            label = periodLabel,
                            active = customRange != null || period != HistoryPeriod.ALL,
                            onClick = { showPeriodPicker = true },
                        )
                        if (pager.currentPage != 2) {
                            HistoryFilterChip(
                                label = accountsChipLabel,
                                active = appliedAccounts.isNotEmpty(),
                                onClick = { sheet = HistoryFilterSheet.ACCOUNTS },
                                leadingIcon = Icons.Outlined.AccountBalanceWallet,
                            )
                        }
                        if (pager.currentPage == 0) {
                            HistoryFilterChip(
                                label = categoriesChipLabel,
                                active = appliedCategories.isNotEmpty(),
                                onClick = { sheet = HistoryFilterSheet.CATEGORIES },
                                leadingIcon = Icons.Outlined.Category,
                            )
                        }
                    }
                    if (pager.currentPage != 2) {
                        if (pager.currentPage == 0) {
                            HistoryDirectionHeader(
                                direction = operationsDirection.direction,
                                onDirection = { selected ->
                                    operationsDirection = when (selected) {
                                        null -> HistoryOperationsDirection.ALL
                                        Direction.EXPENSE -> HistoryOperationsDirection.EXPENSE
                                        Direction.INCOME -> HistoryOperationsDirection.INCOME
                                    }
                                },
                                totalMinor = operationsTotal.takeIf {
                                    operationsDirection != HistoryOperationsDirection.ALL
                                },
                                currency = currency,
                                showAll = true,
                            )
                        } else {
                            HistoryDirectionHeader(
                                direction = categoryDirection,
                                onDirection = { selected ->
                                    if (selected != null) categoryDirection = selected
                                },
                                totalMinor = categoryTotal,
                                currency = currency,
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
                            onOpen = { focused = it },
                        )
                        1 -> HistoryCategoriesTab(
                            filter = categoriesFilter,
                            page = categoryPage,
                            catalog = catalog,
                            direction = categoryDirection,
                            currency = currency,
                            onSelect = { group = it },
                        )
                        else -> HistoryGroups(
                            filter = base.copy(
                                account = null,
                                accounts = emptySet(),
                                category = null,
                                categories = emptySet(),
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
    leadingIcon: ImageVector? = null,
) {
    FilterChip(
        selected = active,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp),
            )
        },
        leadingIcon = leadingIcon?.let { icon ->
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        trailingIcon = {
            Icon(
                Icons.Outlined.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
        shape = CircleShape,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurface,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
            selectedTrailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.heightIn(min = 32.dp),
    )
}

/** Переключатель направления и итог для операций или категорий. */
@Composable
private fun HistoryDirectionHeader(
    direction: Direction?,
    onDirection: (Direction?) -> Unit,
    totalMinor: Long?,
    currency: String,
    showAll: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showAll) {
            HistoryCategoryDirectionTab(
                label = stringResource(R.string.history_filter_all),
                selected = direction == null,
                onClick = { onDirection(null) },
            )
            Spacer(Modifier.width(8.dp))
        }
        HistoryCategoryDirectionTab(
            label = stringResource(R.string.home_expenses),
            selected = direction == Direction.EXPENSE,
            onClick = { onDirection(Direction.EXPENSE) },
        )
        Spacer(Modifier.width(8.dp))
        HistoryCategoryDirectionTab(
            label = stringResource(R.string.home_income),
            selected = direction == Direction.INCOME,
            onClick = { onDirection(Direction.INCOME) },
        )
        if (totalMinor != null) {
            Spacer(Modifier.weight(1f))
            Text(
                text = homeMoney(totalMinor, currency),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                textAlign = TextAlign.End,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun HistoryCategoryDirectionTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .requiredHeight(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private data class HistoryCategoryItem(
    val id: UUID,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val amountMinor: Long,
    val operations: Int,
)

@Composable
private fun HistoryCategoriesTab(
    filter: JournalFilter,
    page: JournalPage?,
    catalog: BookCatalog,
    direction: Direction,
    currency: String,
    onSelect: (UUID) -> Unit,
) {
    if (page == null || page.filter != filter) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    val unavailable = stringResource(R.string.category_unavailable_title)
    val locale = Locale.getDefault()
    val rows = page.totals
        .filter { it.direction == direction && it.currency == currency }
        .map { total ->
            val category = catalog.categories.firstOrNull { it.id == total.categoryId }
            HistoryCategoryItem(
                id = total.categoryId,
                name = category?.name ?: unavailable,
                iconKey = category?.iconKey.orEmpty(),
                colorKey = category?.colorKey.orEmpty(),
                amountMinor = total.total,
                operations = page.counts[CategoryKey(total.categoryId, direction, currency)] ?: 0,
            )
        }
        .sortedWith(
            compareByDescending<HistoryCategoryItem> { it.amountMinor }
                .thenBy { it.name.lowercase(locale) },
        )
    if (rows.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            Text(
                text = stringResource(
                    if (direction == Direction.EXPENSE) {
                        R.string.history_no_expenses
                    } else {
                        R.string.history_no_income
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val total = rows.sumOf { it.amountMinor }
    val shares = CategoryShares.of(rows.map { it.amountMinor })
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(rows, key = { _, item -> item.id }) { index, item ->
            HistoryCategoryRow(
                item = item,
                fraction = shares[index],
                totalMinor = total,
                currency = currency,
                onClick = { onSelect(item.id) },
            )
        }
    }
}

@Composable
private fun HistoryCategoryRow(
    item: HistoryCategoryItem,
    fraction: Float,
    totalMinor: Long,
    currency: String,
    onClick: () -> Unit,
) {
    val lessThanOne = stringResource(R.string.history_share_less_than_one)
    val percent = remember(item.amountMinor, totalMinor, lessThanOne) {
        historyShareText(item.amountMinor, totalMinor, lessThanOne)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(
            iconKey = item.iconKey,
            colorKey = item.colorKey,
            size = 40.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.name,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = homeMoney(item.amountMinor, currency),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                text = stringResource(
                    R.string.history_category_meta,
                    operationsLabel(item.operations),
                    percent,
                ),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ShareBar(
                fraction = fraction,
                color = CategoryPalette.color(item.colorKey),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        }
    }
}

internal fun historyShareText(amountMinor: Long, totalMinor: Long, lessThanOne: String): String {
    val format = NumberFormat.getPercentInstance(Locale.getDefault()).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 0
        roundingMode = RoundingMode.HALF_UP
    }
    if (totalMinor <= 0L) return format.format(0)
    if (amountMinor <= 0L) return format.format(0)
    val whole = BigDecimal.valueOf(amountMinor)
        .multiply(BigDecimal.valueOf(100))
        .divide(BigDecimal.valueOf(totalMinor), 0, RoundingMode.HALF_UP)
    return if (whole.compareTo(BigDecimal.ZERO) == 0) {
        lessThanOne
    } else {
        format.format(whole.movePointLeft(2))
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
                val emptyRes = when {
                    searching -> R.string.history_search_empty
                    filter.direction == Direction.EXPENSE -> R.string.history_no_expenses
                    filter.direction == Direction.INCOME -> R.string.history_no_income
                    else -> R.string.report_empty
                }
                Text(stringResource(emptyRes))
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
                        categoryOnly = filter.categoryIds.isNotEmpty(),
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
