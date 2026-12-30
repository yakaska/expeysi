package com.expeysi.app.ui.ledger

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.JournalCursor
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.ui.common.ContentLoadingIndicator
import com.expeysi.app.ui.history.PeriodSelector
import com.expeysi.app.ui.home.HomeDestination
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.theme.ExpeysiTextStyles
import com.expeysi.core.ledger.Direction
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.util.UUID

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
    val filter = JournalFilter(
        book,
        first,
        last,
        account,
        category,
        transfers,
        currency = catalog.currency,
    )
    focused?.let { HistoryDetails(book, it, catalog, eventDetails, { focused = null }, edit, openDebt) }
    when (dialog) {
        "account", "category" -> {
            val accounts = dialog == "account"
            val all = stringResource(if (accounts) R.string.analysis_all_accounts else R.string.journal_all_categories)
            val options = if (accounts) {
                catalog.accounts.filter { it.currency == catalog.currency }.map {
                    LedgerChoice(
                        it.id.toString(),
                        it.name,
                        if (it.archived) stringResource(R.string.account_archived_badge) else it.currency,
                        iconKey = it.iconKey,
                        colorKey = it.colorKey,
                    )
                }
            } else {
                catalog.categories.map {
                    LedgerChoice(
                        it.id.toString(),
                        it.name,
                        iconKey = it.iconKey,
                        colorKey = it.colorKey,
                    )
                }
            }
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
            customRange = if (custom && first != null && last != null) {
                DateRangeFilter.ofDays(requireNotNull(first), requireNotNull(last), filter.zone)
            } else {
                null
            },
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
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(onClick = { dialog = "account" }, label = {
                Text(
                    when {
                        selected == null -> stringResource(R.string.analysis_all_accounts)
                        selected.archived -> stringResource(
                            R.string.history_detail_title_parts,
                            selected.name,
                            stringResource(R.string.account_archived_badge),
                        )
                        else -> selected.name
                    },
                    style = ExpeysiTextStyles.chipLabel,
                )
            })
            if (!transfers) {
                AssistChip(onClick = { dialog = "category" }, label = {
                    Text(
                        detail?.name ?: stringResource(R.string.journal_all_categories),
                        style = ExpeysiTextStyles.chipLabel,
                    )
                })
            }
        }
        HistoryFeed(
            filter = filter,
            catalog = catalog,
            load = load,
            overview = true,
            comparison = comparison,
            open = { focused = it },
        )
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
        ContentLoadingIndicator(Modifier.fillMaxWidth())
    } else {
        val entries = pages.flatMap { it.entries }.distinctBy { it.id }
        val days = entries.groupBy { millisToLocalDate(it.date) }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (overview) {
                item { JournalOverview(page, catalog, comparison, select) }
            } else {
                item { JournalTotals(page.totals) }
            }
            if (entries.isEmpty()) item { AppEmptyState(R.drawable.empty_operations, stringResource(R.string.report_empty)) }
            days.forEach { (date, rows) ->
                stickyHeader(key = date.toEpochDay()) {
                    LedgerDayHeader(date, pages.firstNotNullOfOrNull { it.daily[date] }.orEmpty())
                }
                items(rows, key = { it.id }) { entry ->
                    HomeEntryRow(entry, catalog, { open(entry.id) }, categoryOnly = filter.category != null)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            if (pages.last().next != null) item { ContentLoadingIndicator(Modifier.fillMaxWidth()) }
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
        ContentLoadingIndicator(Modifier.fillMaxWidth())
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = contentTopPadding),
        ) {
            if (filter.groupAccounts) {
                if (page.activity.isEmpty()) item { AppEmptyState(R.drawable.empty_reports, stringResource(R.string.report_empty), compact = true) }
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
                if (page.totals.isEmpty()) item { AppEmptyState(R.drawable.empty_reports, stringResource(R.string.report_empty), compact = true) }
                items(page.totals, key = { it.categoryId }) { row ->
                    val category = catalog.categories.find { it.id == row.categoryId }
                    ListItem(
                        modifier = Modifier.clickable { select(row.categoryId) },
                        headlineContent = { Text(category?.name ?: stringResource(R.string.category_unavailable_title)) },
                        supportingContent = {
                            Text(stringResource(if (row.direction == Direction.INCOME) R.string.home_income else R.string.home_expenses))
                        },
                        leadingContent = { if (category != null) CategoryIcon(category.iconKey, category.colorKey) },
                        trailingContent = { Text(homeMoney(row.total, row.currency)) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
