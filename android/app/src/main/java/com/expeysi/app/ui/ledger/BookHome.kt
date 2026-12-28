package com.expeysi.app.ui.ledger

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.BookSummary
import com.expeysi.app.data.ledger.CategoryKey
import com.expeysi.app.data.ledger.HomeExpanded
import com.expeysi.app.data.ledger.HomeVisibility
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.data.ledger.amounts
import com.expeysi.app.ui.common.ContentLoadingIndicator
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.home.BalanceCard
import com.expeysi.app.ui.home.BalanceHero
import com.expeysi.app.ui.home.HomeAccount
import com.expeysi.app.ui.home.HomeDebtsCard
import com.expeysi.app.ui.home.HomeExpense
import com.expeysi.app.ui.home.HomeSummaryCard
import com.expeysi.app.ui.home.HomeTotal
import com.expeysi.app.ui.motion.LocalMotionContentActive
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.motionAnimateItem
import com.expeysi.app.ui.motion.rememberMotionItemsReady
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.Direction
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookHome(
    book: BookSummary,
    catalog: BookCatalog,
    load: JournalLoader,
    list: LazyListState,
    days: Int,
    onPeriod: (Int) -> Unit,
    onCurrency: (String) -> Unit,
    selectedDebtCurrency: String?,
    onDebtCurrency: (String) -> Unit,
    onDebts: () -> Unit,
    onAccount: (UUID) -> Unit,
    onAddAccount: (() -> Unit)?,
    onSummary: (Boolean) -> Unit,
    onAnalysis: (UUID?) -> Unit,
    onHistory: () -> Unit,
    onAdd: (() -> Unit)?,
    onOperation: (UUID) -> Unit,
    onDebt: (UUID) -> Unit,
    visibility: HomeVisibility,
    onCustomize: () -> Unit,
    expanded: HomeExpanded = HomeExpanded(),
    onExpandedChange: (HomeExpanded) -> Unit = {},
) {
    val today = LocalDate.now()
    val code = catalog.currency
    val contentActive = LocalMotionContentActive.current
    val filter = JournalFilter(book.id, currency = code, feedOnly = true)
    val pages = rememberJournalPages(filter, list, load, active = contentActive && visibility.transactions)
    val next = pages.lastOrNull()?.next
    val range = JournalFilter(book.id, today.minusDays(days - 1L), today, currency = code, summaryOnly = true)
    // При смене периода сохраняем последний результат только в пределах этой книги, валюты и дня.
    val showSummary = visibility.summary && code != null
    val summaryActive = contentActive && showSummary
    val summary = key(book.id, code, today, range.zone) {
        remember(range, summaryActive) {
            if (summaryActive) load(range, null).filterNotNull() else emptyFlow<JournalPage>()
        }.collectAsStateWithLifecycle(initialValue = null).value
    }
    val debtBalances = remember(catalog.debts) { debtCurrencyBalances(catalog.debts) }
    val debtCurrencies = remember(debtBalances) { debtBalances.map { it.currency } }
    val effectiveDebtCurrency = selectedDebtCurrency?.takeIf { it in debtCurrencies }
        ?: code?.takeIf { it in debtCurrencies }
        ?: debtCurrencies.firstOrNull()
    // Запоминаем стартовую валюту долгов один раз: дальнейшая смена валюты
    // общего баланса не должна незаметно менять валютный контекст долгов.
    LaunchedEffect(debtCurrencies, code, selectedDebtCurrency, effectiveDebtCurrency) {
        if (selectedDebtCurrency.isNullOrBlank() && effectiveDebtCurrency != null) {
            onDebtCurrency(effectiveDebtCurrency)
        }
    }
    val context = LocalContext.current
    val archivedBadge = stringResource(R.string.account_archived_badge)
    val accounts = remember(catalog.accounts, code, context, archivedBadge) {
        code?.let { BalanceCard.accountsForCurrency(catalog.accounts, it) }.orEmpty().map {
            val label = if (it.archived) {
                context.getString(R.string.common_day_header_total, it.name, archivedBadge)
            } else {
                it.name
            }
            HomeAccount(it.id.toString(), label, it.iconKey, it.colorKey, MoneyText.money(it.balanceMinor, it.currency), it.balanceMinor < 0)
        }
    }
    val balanceMinor = remember(catalog.accounts, code) {
        code?.let { BalanceCard.totalMinor(catalog.accounts, it) } ?: 0L
    }
    val balances = remember(code, balanceMinor) {
        listOfNotNull(code?.let { HomeTotal(MoneyText.money(balanceMinor, it), balanceMinor < 0) })
    }
    val feed = pages.firstOrNull()
    val dayGroups = remember(pages) {
        pages.flatMap { it.entries }.distinctBy { it.id }.groupBy { millisToLocalDate(it.date) }
    }
    val itemsReady = rememberMotionItemsReady(
        contextKey = filter to pages.size,
        ready = feed != null,
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = list,
            modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
            contentPadding = ledgerListPadding(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Зазоры сворачиваются вместе с карточками. Лента ниже остаётся ленивой.
            item("home-cards") {
                Column {
                    val card = Modifier.padding(bottom = ExpeysiSpacing.CardGap)
                    MotionExpandable(visible = visibility.balance) {
                        BalanceHero(
                            name = null,
                            totals = balances,
                            accounts = accounts,
                            onAccountClick = { onAccount(UUID.fromString(it)) },
                            onAddAccountClick = onAddAccount.takeUnless { visibility.transactions && catalog.accounts.isEmpty() && feed?.entries?.isEmpty() == true },
                            onBalanceSwitcherClick = {},
                            switchLabel = stringResource(R.string.book_currency_title),
                            currencyCode = code,
                            currencies = catalog.currencies,
                            onCurrencySelect = onCurrency,
                            modifier = card,
                            expanded = expanded.balance,
                            onExpandedChange = { onExpandedChange(expanded.copy(balance = it)) },
                        )
                    }
                    if (code != null && catalog.currencies.size > 1) {
                        MotionExpandable(visible = !visibility.balance && (showSummary || visibility.transactions)) {
                            Box(card.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                ReportCurrencyChip(code, catalog.currencies, onCurrency)
                            }
                        }
                    }
                    MotionExpandable(visible = visibility.debts) {
                        HomeDebtsCard(
                            balances = debtBalances,
                            selectedCurrency = effectiveDebtCurrency,
                            onSelectCurrency = onDebtCurrency,
                            onOpenDebts = onDebts,
                            modifier = card,
                            expanded = expanded.debts,
                            onExpandedChange = { onExpandedChange(expanded.copy(debts = it)) },
                        )
                    }
                    MotionExpandable(visible = showSummary) {
                        if (summary == null) {
                            ContentLoadingIndicator(card.fillMaxWidth())
                        } else {
                            HomeStatistics(
                                page = summary,
                                updating = summary.filter != range,
                                catalog = catalog,
                                days = days,
                                onPeriod = onPeriod,
                                onSummary = onSummary,
                                onAnalysis = onAnalysis,
                                modifier = card,
                                expanded = expanded.summary,
                                onExpandedChange = { onExpandedChange(expanded.copy(summary = it)) },
                            )
                        }
                    }
                    MotionExpandable(visible = visibility.transactions) {
                        Text(
                            stringResource(R.string.home_transactions),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = ExpeysiSpacing.CardGap),
                        )
                    }
                    MotionExpandable(visible = !visibility.balance && !visibility.debts && !showSummary && !visibility.transactions) {
                        AppEmptyState(
                            illustration = R.drawable.empty_filters,
                            title = stringResource(R.string.home_cards_empty),
                            actionLabel = stringResource(R.string.home_cards_customize),
                            onAction = onCustomize,
                        )
                    }
                }
            }
            if (!visibility.transactions) return@LazyColumn
            if (feed == null) {
                item { ContentLoadingIndicator(Modifier.fillMaxWidth()) }
            } else if (feed.entries.isEmpty()) {
                item {
                    val needsAccount = catalog.accounts.isEmpty()
                    val firstOperation = catalog.operations.isEmpty() && catalog.debtEvents.isEmpty()
                    AppEmptyState(
                        illustration = if (needsAccount) R.drawable.empty_accounts else R.drawable.empty_operations,
                        title = stringResource(if (needsAccount) R.string.accounts_empty_title else R.string.home_operations_empty),
                        body = when {
                            needsAccount && onAddAccount != null -> stringResource(R.string.accounts_empty_body)
                            !needsAccount && firstOperation && onAdd != null -> stringResource(R.string.home_operations_hint)
                            else -> null
                        },
                        actionLabel = stringResource(if (needsAccount) R.string.account_create_action else R.string.home_add_transaction),
                        onAction = if (needsAccount) onAddAccount else onAdd,
                        addAction = true,
                        compact = visibility.balance || visibility.debts || showSummary,
                    )
                }
            } else {
                dayGroups.forEach { (date, rows) ->
                    stickyHeader(key = date.toEpochDay()) {
                        LedgerDayHeader(date, pages.firstNotNullOfOrNull { it.daily[date] }.orEmpty())
                    }
                    items(rows, key = { it.id }) { entry ->
                        val operation = entry.asOperation()
                        val claim = entry.debtMovements.firstOrNull()
                        val click: (() -> Unit)? = when {
                            claim != null -> ({ onDebt(claim.debtId) })
                            !book.archived && operationEditable(operation, catalog.accounts, catalog.categories) -> ({ onOperation(entry.id) })
                            else -> null
                        }
                        HomeEntryRow(
                            entry,
                            catalog,
                            click,
                            modifier = motionAnimateItem(itemsReady),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                if (next != null) {
                    item {
                        TextButton(onClick = onHistory) { Text(stringResource(R.string.home_transaction_history)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStatistics(
    updating: Boolean,
    page: JournalPage,
    catalog: BookCatalog,
    days: Int,
    onPeriod: (Int) -> Unit,
    onSummary: (Boolean) -> Unit,
    onAnalysis: (UUID?) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val amounts = page.totals.amounts()
    val currencies = listOfNotNull(page.filter.currency)
    val categories = catalog.categories.associateBy { it.id }
    currencies.forEachIndexed { index, code ->
        key(code) {
            val expenses = page.totals.filter { it.direction == Direction.EXPENSE && it.currency == code }.mapNotNull {
                val category = categories[it.categoryId] ?: return@mapNotNull null
                HomeExpense(
                    category.id.toString(),
                    category.name,
                    category.iconKey,
                    category.colorKey,
                    it.total,
                    page.counts[CategoryKey(category.id, Direction.EXPENSE, code)],
                )
            }
            HomeSummaryCard(
                incomeMinor = amounts[Direction.INCOME to code] ?: 0L,
                expenseMinor = amounts[Direction.EXPENSE to code] ?: 0L,
                periodDays = days,
                onSelectPeriod = onPeriod,
                currency = code,
                onSummary = onSummary,
                categories = expenses,
                updating = updating,
                onCategory = { onAnalysis(UUID.fromString(it)) },
                onAnalysisClick = { onAnalysis(null) },
                modifier = if (index == 0) modifier else Modifier,
                expanded = expanded,
                onExpandedChange = onExpandedChange,
            )
        }
    }
}

@Composable
internal fun rememberJournalPages(
    filter: JournalFilter,
    list: LazyListState,
    load: JournalLoader,
    loadAll: Boolean = false,
    active: Boolean = true,
): List<JournalPage> {
    var requested by rememberSaveable(filter) { mutableIntStateOf(1) }
    val restoreIndex = remember(filter) { list.firstVisibleItemIndex }
    val pages = mutableListOf<JournalPage>()
    for (index in 0 until requested) {
        val cursor = pages.lastOrNull()?.next
        if (index > 0 && cursor == null) break
        val page = key(filter, cursor) {
            val flow = remember(filter, cursor, active) {
                if (active) {
                    load(if (cursor == null) filter else filter.copy(feedOnly = true), cursor)
                } else {
                    emptyFlow<JournalPage?>()
                }
            }
            flow.collectAsStateWithLifecycle(null).value
        } ?: break
        pages.add(page)
    }
    val next = pages.lastOrNull()?.next
    LaunchedEffect(filter, next, requested, pages.size, loadAll, active) {
        if (active && next != null && pages.size == requested) {
            if (!loadAll) {
                snapshotFlow {
                    val layout = list.layoutInfo
                    layout.totalItemsCount > 0 && (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) >= layout.totalItemsCount - 5
                }.first { it }
            }
            requested++
        }
    }
    if (!filter.feedOnly && restoreIndex > 0 && pages.size < requested && next != null) return emptyList()
    return pages
}
