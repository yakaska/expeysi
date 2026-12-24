package com.expeysi.app.ui.ledger

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.*
import com.expeysi.core.ledger.EventType
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.history.PeriodSelector
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.home.HomeDestination
import com.expeysi.core.ledger.Direction
import kotlinx.coroutines.launch
import java.time.LocalDate

typealias JournalLoader = (JournalFilter, JournalCursor?) -> Flow<JournalPage?>

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun JournalScreen(
    book: UUID,
    catalog: BookCatalog,
    load: JournalLoader,
    destination: HomeDestination,
    accountId: UUID?,
    periodDays: Int,
    categoryId: UUID?,
    eventDetails: EventLoader,
    edit: (UUID) -> Unit,
    openDebt: (UUID) -> Unit,
) = key(book, destination, accountId, periodDays, categoryId) {
    val today = LocalDate.now()
    val direction = when (destination) {
        HomeDestination.EXPENSES -> Direction.EXPENSE
        HomeDestination.INCOMES -> Direction.INCOME
        else -> null
    }
    var account by rememberSaveable { mutableStateOf(accountId) }
    var category by rememberSaveable { mutableStateOf(categoryId) }
    var first by rememberSaveable { mutableStateOf(if (periodDays > 0) today.minusDays(periodDays - 1L) else null) }
    var last by rememberSaveable { mutableStateOf(today.takeIf { periodDays > 0 }) }
    val transfers = destination == HomeDestination.TRANSFERS
    val comparison = destination == HomeDestination.COMPARISON
    var dialog by remember { mutableStateOf("") }

    val selected = catalog.accounts.find { it.id == account && it.currency == catalog.currency }
    val detail = catalog.categories.find { it.id == category }
    var period by rememberSaveable { mutableStateOf(HistoryPeriod.ALL) }
    var custom by rememberSaveable { mutableStateOf(periodDays > 0) }
    var focused by rememberSaveable { mutableStateOf<UUID?>(null) }
    var group by rememberSaveable { mutableStateOf<UUID?>(null) }
    val grouped = destination in setOf(HomeDestination.HISTORY, HomeDestination.INCOMES, HomeDestination.EXPENSES)
    val modes = buildList {
        add(R.string.history_mode_transactions)
        if (grouped) add(R.string.history_mode_categories)
        if (grouped && account == null) add(R.string.history_mode_accounts)
    }
    val pager = rememberPagerState { modes.size }
    val scope = rememberCoroutineScope()
    val accountGroup = pager.currentPage == 2
    val filter = JournalFilter(
        book, first, last, if (accountGroup) group else account,
        if (pager.currentPage == 1) group else category, transfers, direction, currency = catalog.currency,
    )
    focused?.let { HistoryDetails(book, it, catalog, eventDetails, { focused = null }, edit, openDebt) }
    BackHandler(enabled = group != null) { group = null }
    when (dialog) {
        "account", "category" -> {
            val accounts = dialog == "account"
            val all = stringResource(if (accounts) R.string.analysis_all_accounts else R.string.journal_all_categories)
            val options = if (accounts) catalog.accounts.filter { it.currency == catalog.currency }.map { LedgerChoice(it.id.toString(), it.name, if (it.archived) stringResource(R.string.account_archived_badge) else it.currency) } else catalog.categories.filter { direction == null || it.direction == direction }.map { LedgerChoice(it.id.toString(), it.name) }
            LedgerChoiceDialog(
                title = stringResource(if (accounts) R.string.home_accounts else R.string.history_mode_categories),
                choices = listOf(LedgerChoice("", all)) + options,
                selectedKey = (if (accounts) account else category)?.toString().orEmpty(),
                onSelect = { value ->
                    val id = value.takeIf { it.isNotEmpty() }?.let(UUID::fromString)
                    if (accounts) account = id else category = id
                    dialog = ""
                },
                onDismiss = { dialog = "" },
            )
        }
    }
    Column(Modifier.fillMaxSize()) {
        PeriodSelector(
            period = period,
            customRange = if (custom && first != null && last != null) DateRangeFilter.ofDays(requireNotNull(first), requireNotNull(last), filter.zone) else null,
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
        )
        if (group != null) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                IconButton(onClick = { group = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.history_back_groups_cd))
                }
                Text(if (accountGroup) catalog.accounts.find { it.id == group }?.name.orEmpty()
                    else catalog.categories.find { it.id == group }?.name.orEmpty())
            }
        } else {
            if (modes.size > 1) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                modes.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = index == pager.currentPage,
                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                    ) { Text(stringResource(label), style = MaterialTheme.typography.labelMedium) }
                }
            }
            if (pager.currentPage == 0 || selected != null) {
                Row(Modifier.padding(horizontal = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { dialog = "account" }, label = {
                        Text(when {
                            selected == null -> stringResource(R.string.analysis_all_accounts)
                            selected.archived -> stringResource(R.string.history_detail_title_parts, selected.name, stringResource(R.string.account_archived_badge))
                            else -> selected.name
                        })
                    })
                    if (!transfers && pager.currentPage == 0) AssistChip(onClick = { dialog = "category" }, label = {
                        Text(detail?.name ?: stringResource(R.string.journal_all_categories))
                    })
                }
            }
        }
        val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        if (group != null) {
            holder.SaveableStateProvider(requireNotNull(group)) {
                HistoryFeed(filter, catalog, load, false, false) { focused = it }
            }
        } else holder.SaveableStateProvider("pages") {
            HorizontalPager(pager, Modifier.weight(1f)) { index ->
                val base = filter.copy(account = account, category = category)
                if (index == 0) {
                    HistoryFeed(base, catalog, load, !grouped, comparison, { category = it }) { focused = it }
                } else {
                    HistoryGroups(
                        base.copy(category = null, summaryOnly = true, groupAccounts = index == 2),
                        catalog,
                        load,
                        select = { group = it },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryFeed(
    filter: JournalFilter,
    catalog: BookCatalog,
    load: JournalLoader,
    overview: Boolean,
    comparison: Boolean,
    select: (UUID) -> Unit = {},
    open: (UUID) -> Unit,
) = key(filter) {
    val list = rememberLazyListState()
    val pages = rememberJournalPages(filter, list, load)
    val page = pages.firstOrNull()
    if (page == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        val entries = pages.flatMap { it.entries }.distinctBy { it.id }
        val days = entries.groupBy { millisToLocalDate(it.date) }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (overview) item { JournalOverview(page, catalog, comparison, select) }
            else item { JournalTotals(page.totals) }
            if (entries.isEmpty()) item { Text(stringResource(R.string.report_empty)) }
            days.forEach { (date, rows) ->
                stickyHeader(key = date.toEpochDay()) {
                    LedgerDayHeader(date, pages.firstNotNullOfOrNull { it.daily[date] }.orEmpty())
                }
                items(rows, key = { it.id }) { entry ->
                    HomeEntryRow(entry, catalog, { open(entry.id) }, categoryOnly = filter.category != null)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            if (pages.last().next != null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
internal fun HistoryGroups(
    filter: JournalFilter,
    catalog: BookCatalog,
    load: JournalLoader,
    select: (UUID) -> Unit,
    contentTopPadding: Dp = 0.dp,
) = key(filter) {
    val result by remember(filter) { load(filter, null) }.collectAsStateWithLifecycle(initialValue = null)
    val page = result
    if (page == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = contentTopPadding),
        ) {
            if (filter.groupAccounts) {
                if (page.activity.isEmpty()) item { Text(stringResource(R.string.report_empty), Modifier.padding(16.dp)) }
                items(page.activity, key = { it.accountId }) { row ->
                    val account = catalog.accounts.find { it.id == row.accountId }
                    ListItem(
                        modifier = Modifier.clickable { select(row.accountId) },
                        headlineContent = { Text(account?.name ?: stringResource(R.string.account_unavailable_title)) },
                        supportingContent = {
                            Text(stringResource(if (account?.archived == true) R.string.account_archived_badge else R.string.history_net))
                        },
                        leadingContent = { if (account != null) CategoryIcon(account.iconKey, account.colorKey) },
                        trailingContent = { Text(homeMoney(row.net, row.currency)) },
                    )
                    HorizontalDivider()
                }
            } else {
                if (page.totals.isEmpty()) item { Text(stringResource(R.string.report_empty), Modifier.padding(16.dp)) }
                items(page.totals, key = { it.categoryId }) { row ->
                    val category = catalog.categories.find { it.id == row.categoryId }
                    ListItem(
                        modifier = Modifier.clickable { select(row.categoryId) },
                        headlineContent = { Text(category?.name ?: stringResource(R.string.category_unavailable_title)) },
                        supportingContent = { Text(stringResource(if (row.direction == Direction.INCOME) R.string.home_income else R.string.home_expenses)) },
                        leadingContent = { if (category != null) CategoryIcon(category.iconKey, category.colorKey) },
                        trailingContent = { Text(homeMoney(row.total, row.currency)) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
