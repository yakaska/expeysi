package com.expeysi.app.ui.ledger

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.data.ledger.amounts
import com.expeysi.app.domain.CategoryShares
import com.expeysi.app.domain.ComparisonPeriods
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.analysis.ErrorState
import com.expeysi.app.ui.common.ContentLoadingIndicator
import com.expeysi.app.ui.common.DateRangePickerDialog
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.history.PeriodPickerSheet
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.motion.AnimatedFinancialAmountState
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.Direction
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val fullMonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())
private val fullMonthNoYearFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())
private val shortMonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val shortMonthYearFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

private data class CategoryComparisonRow(
    val categoryId: UUID,
    val direction: Direction,
    val current: Long,
    val previous: Long,
    val hadPrevious: Boolean = false,
)

/**
 * Отчёт сравнения категорий с выбранным прошлым периодом. Обычный режим
 * листает текущий период и открывает операции категории. Режим выбора и
 * экран «Выбранные категории» — продолжения того же состояния [flow].
 */
@Composable
internal fun LedgerCategoryReportScreen(
    bookId: UUID,
    catalog: BookCatalog,
    load: JournalLoader,
    currency: String,
    onOpenCategory: (CategoryOperationsRequest) -> Unit,
    onEditOperation: ((UUID) -> Unit)?,
    onCurrency: (String) -> Unit,
    onRetry: () -> Unit,
    flow: CategoryReportFlowState,
    onFlowChange: (CategoryReportFlowState) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val comparisonList = rememberLazyListState()
    val selectionList = rememberLazyListState()
    val resultList = rememberLazyListState()
    val currentFilter = remember(bookId, flow.currentFirst, flow.currentLast, currency) {
        JournalFilter(
            book = bookId,
            first = flow.currentFirst,
            last = flow.currentLast,
            currency = currency,
            summaryOnly = true,
        )
    }
    val currentPage by remember(currentFilter) { load(currentFilter, null) }
        .collectAsStateWithLifecycle(initialValue = null)
    val selectionListKey = "${flow.listFilter.name}|${flow.query}"
    var handledSelectionEpoch by rememberSaveable(bookId) { mutableStateOf(-1) }
    var handledSelectionListKey by rememberSaveable(bookId) { mutableStateOf("") }
    LaunchedEffect(flow.mode, flow.selectionEpoch, selectionListKey) {
        if (flow.mode == CategoryReportMode.SELECTION &&
            (handledSelectionEpoch != flow.selectionEpoch || handledSelectionListKey != selectionListKey)
        ) {
            handledSelectionEpoch = flow.selectionEpoch
            handledSelectionListKey = selectionListKey
            selectionList.scrollToItem(0)
        }
    }
    when (flow.mode) {
        CategoryReportMode.REPORT -> {
            val compareFilter = remember(bookId, flow.compareFirst, flow.compareLast, currency) {
                JournalFilter(
                    book = bookId,
                    first = flow.compareFirst,
                    last = flow.compareLast,
                    currency = currency,
                    summaryOnly = true,
                )
            }
            val comparePage by remember(compareFilter) { load(compareFilter, null) }
                .collectAsStateWithLifecycle(initialValue = null)
            CategoryComparisonReport(
                flow = flow,
                catalog = catalog,
                currency = currency,
                today = today,
                currentPage = currentPage,
                comparePage = comparePage,
                listState = comparisonList,
                onOpenCategory = onOpenCategory,
                onCurrency = onCurrency,
                onRetry = onRetry,
                onFlowChange = onFlowChange,
            )
        }
        CategoryReportMode.SELECTION -> CategoryReportSelectionContent(
            flow = flow,
            catalog = catalog,
            currency = currency,
            totals = currentPage?.totals.orEmpty(),
            listState = selectionList,
            onFlowChange = onFlowChange,
        )
        CategoryReportMode.RESULT -> SelectedCategoriesResultContent(
            bookId = bookId,
            flow = flow,
            catalog = catalog,
            load = load,
            currency = currency,
            listState = resultList,
            onCurrency = onCurrency,
            onRetry = onRetry,
            onEditOperation = onEditOperation,
            onFlowChange = onFlowChange,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryComparisonReport(
    flow: CategoryReportFlowState,
    catalog: BookCatalog,
    currency: String,
    today: LocalDate,
    currentPage: JournalPage?,
    comparePage: JournalPage?,
    listState: LazyListState,
    onOpenCategory: (CategoryOperationsRequest) -> Unit,
    onCurrency: (String) -> Unit,
    onRetry: () -> Unit,
    onFlowChange: (CategoryReportFlowState) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val currentPreset = flow.presetOrNull
    val currentFirst = flow.currentFirst
    val currentLast = flow.currentLast
    val compareFirst = flow.compareFirst
    val compareLast = flow.compareLast
    val previousMode = flow.previousMode
    var periodSheetOpen by remember { mutableStateOf(false) }
    var previousDatePickerOpen by remember { mutableStateOf(false) }
    val loaded = currentPage != null && comparePage != null
    val rows = remember(currentPage, comparePage, catalog.categories) {
        val cur = currentPage
        val prev = comparePage
        if (cur != null && prev != null) comparisonRows(cur.totals, prev.totals, catalog) else emptyList()
    }
    val sharePercents = remember(rows) {
        rows.groupBy { it.direction }.flatMap { (_, section) ->
            val shares = CategoryShares.percentHundredths(section.map { it.current })
            section.mapIndexed { index, row ->
                (row.categoryId to row.direction) to shares[index]
            }
        }.toMap()
    }

    val currentCalendarYear = today.year
    val currentRangeText = rangeLabel(currentFirst, currentLast, currentCalendarYear)
        ?: stringResource(R.string.period_all)
    val previousRangeText = rangeLabel(compareFirst, compareLast, currentCalendarYear)
        ?: stringResource(R.string.period_all)
    val showArrows = currentPreset != null && currentPreset != HistoryPeriod.ALL
    val currentPresetStart = currentPreset?.let { ComparisonPeriods.periodFor(it, today, today)?.first }
    val currentStart = currentFirst
    val canGoForward = showArrows && currentStart != null && currentPresetStart != null && currentStart.isBefore(currentPresetStart)

    if (previousDatePickerOpen) {
        DateRangePickerDialog(
            initialStart = compareFirst,
            initialEnd = compareLast,
            onConfirm = { start, end ->
                previousDatePickerOpen = false
                onFlowChange(
                    flow.copy(
                        previousMode = CategoryReportPreviousMode.CUSTOM,
                        compareFirst = start,
                        compareLast = end,
                    ),
                )
            },
            onDismiss = { previousDatePickerOpen = false },
        )
    }
    if (periodSheetOpen) {
        PeriodPickerSheet(
            period = currentPreset ?: HistoryPeriod.ALL,
            customRange = if (currentPreset == null && currentFirst != null && currentLast != null) {
                DateRangeFilter.ofDays(currentFirst, currentLast, zone)
            } else {
                null
            },
            initialStart = currentFirst,
            initialEnd = currentLast,
            onPeriodSelected = { preset -> onFlowChange(flow.selectReportPreset(preset, today)) },
            onRangeSelected = { start, end -> onFlowChange(flow.selectReportRange(start, end)) },
            onDismiss = { periodSheetOpen = false },
        ) {
            SelectionSectionTitle(stringResource(R.string.categoryreport_compare_with))
            SelectionRow(
                label = stringResource(R.string.categoryreport_previous_option),
                selected = previousMode == CategoryReportPreviousMode.PREVIOUS,
                onClick = {
                    periodSheetOpen = false
                    onFlowChange(flow.chooseReportPreviousMode(CategoryReportPreviousMode.PREVIOUS))
                },
            )
            SelectionRow(
                label = stringResource(R.string.categoryreport_year_ago),
                selected = previousMode == CategoryReportPreviousMode.YEAR_AGO,
                onClick = {
                    periodSheetOpen = false
                    onFlowChange(flow.chooseReportPreviousMode(CategoryReportPreviousMode.YEAR_AGO))
                },
            )
            SelectionRow(
                label = stringResource(R.string.categoryreport_choose_dates),
                selected = previousMode == CategoryReportPreviousMode.CUSTOM,
                onClick = {
                    periodSheetOpen = false
                    previousDatePickerOpen = true
                },
            )
        }
    }

    Column(Modifier.fillMaxSize()) {
        PeriodSelectorBlock(
            currentText = currentRangeText,
            previousText = previousRangeText,
            showArrows = showArrows,
            canGoForward = canGoForward,
            onBack = { onFlowChange(flow.shiftReportPeriod(-1, today)) },
            onForward = { onFlowChange(flow.shiftReportPeriod(1, today)) },
            onClick = { periodSheetOpen = true },
        )
        when {
            !loaded && catalog.bookIssue != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ErrorState(onRetry = onRetry)
            }
            !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContentLoadingIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            else -> {
                val cur = requireNotNull(currentPage)
                val prev = requireNotNull(comparePage)
                val previousHasOperations = prev.totals.isNotEmpty()
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = ledgerListPadding(),
                ) {
                    item(key = "summary") {
                        ComparisonSummary(
                            currentTotals = cur.totals,
                            previousTotals = prev.totals,
                            currency = currency,
                            currencies = catalog.currencies,
                            onCurrency = onCurrency,
                            previousHasOperations = previousHasOperations,
                        )
                    }
                    if (rows.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = stringResource(R.string.report_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                    val sections = listOf(Direction.EXPENSE, Direction.INCOME)
                    sections.forEach { direction ->
                        val section = rows.filter { it.direction == direction }
                        if (section.isNotEmpty()) {
                            val sectionTotal = section.sumOf { it.current }
                            item(key = "header-${direction.name}") {
                                Text(
                                    text = stringResource(
                                        if (direction == Direction.EXPENSE) R.string.home_expenses else R.string.home_income,
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp, bottom = 12.dp),
                                )
                            }
                            items(section, key = { "${it.categoryId}-${it.direction}" }) { row ->
                                ComparisonCategoryRow(
                                    row = row,
                                    catalog = catalog,
                                    currency = currency,
                                    sectionTotal = sectionTotal,
                                    sharePercentHundredths = sharePercents[row.categoryId to row.direction] ?: 0,
                                    showPrevious = previousHasOperations,
                                    onClick = {
                                        val category = catalog.categories.firstOrNull { it.id == row.categoryId }
                                        if (category != null) {
                                            onOpenCategory(
                                                CategoryOperationsRequest(
                                                    categoryId = row.categoryId,
                                                    direction = row.direction,
                                                    first = currentFirst,
                                                    last = currentLast,
                                                    currency = currency,
                                                    account = null,
                                                ),
                                            )
                                        }
                                    },
                                    onLongClick = {
                                        val category = catalog.categories.firstOrNull { it.id == row.categoryId }
                                        if (category != null) {
                                            onFlowChange(flow.enterSelection(row.categoryId))
                                        }
                                    },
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
private fun PeriodSelectorBlock(
    currentText: String,
    previousText: String,
    showArrows: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showArrows) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.categoryreport_previous_option),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = currentText,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = stringResource(R.string.categoryreport_vs, previousText),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (showArrows) {
            IconButton(
                onClick = onForward,
                enabled = canGoForward,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = stringResource(R.string.categoryreport_next_period_cd),
                )
            }
        }
    }
}

@Composable
private fun SelectionSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun SelectionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private data class BalanceTotals(val income: Long, val expense: Long) {
    val balance: Long get() = income - expense
}

private data class ComparisonBalanceUi(val text: String, val fontSize: TextUnit)
private data class CurrentAmountUi(val text: String, val fontSize: TextUnit)

private fun balanceTotals(totals: List<CategoryTotal>, currency: String): BalanceTotals {
    val amounts = totals.amounts()
    return BalanceTotals(
        income = amounts[Direction.INCOME to currency] ?: 0L,
        expense = amounts[Direction.EXPENSE to currency] ?: 0L,
    )
}

@Composable
private fun ComparisonSummary(
    currentTotals: List<CategoryTotal>,
    previousTotals: List<CategoryTotal>,
    currency: String,
    currencies: List<String>,
    onCurrency: (String) -> Unit,
    previousHasOperations: Boolean,
) {
    val current = balanceTotals(currentTotals, currency)
    val previous = balanceTotals(previousTotals, currency)
    val balanceText = signedMoney(current.balance, currency)
    val fontScale = LocalDensity.current.fontScale
    val balanceUnits = balanceText.length * fontScale
    val balanceFontSize = when {
        balanceUnits <= 10f -> 32.sp
        balanceUnits <= 13f -> 27.sp
        balanceUnits <= 16f -> 23.sp
        balanceUnits <= 20f -> 20.sp
        else -> 18.sp
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.categoryreport_balance),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (currencies.size > 1) {
                    ReportCurrencyChip(
                        currency = currency,
                        currencies = currencies,
                        onCurrency = onCurrency,
                    )
                } else {
                    Box(
                        modifier = Modifier.height(48.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Text(
                            text = currency,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            AnimatedFinancialAmountState(
                state = ComparisonBalanceUi(balanceText, balanceFontSize),
                modifier = Modifier.fillMaxWidth(),
            ) { snapshot ->
                Text(
                    text = snapshot.text,
                    fontSize = snapshot.fontSize,
                    lineHeight = snapshot.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (previousHasOperations) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.categoryreport_was_balance,
                        signedMoney(previous.balance, currency),
                    ),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.categoryreport_no_comparison),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (previousHasOperations) {
                ComparisonTable(current, previous, currency)
            } else {
                CurrentTotalsColumns(current, currency)
            }
        }
    }
}

@Composable
private fun ComparisonTable(
    current: BalanceTotals,
    previous: BalanceTotals,
    currency: String,
) {
    val fontScale = LocalDensity.current.fontScale
    val rows = listOf(
        TableRowData(R.string.home_income, Direction.INCOME, current.income, previous.income),
        TableRowData(R.string.home_expenses, Direction.EXPENSE, current.expense, previous.expense),
    )
    val strings = buildList {
        rows.forEach { row ->
            add(reportMoney(row.current, currency))
            add(reportMoney(row.previous, currency))
            add(signedMoney(row.current - row.previous, currency))
        }
    }
    val maxUnits = (strings.maxOfOrNull { it.length } ?: 0) * fontScale
    val valueSize = when {
        maxUnits <= 8f -> 15.sp
        maxUnits <= 10f -> 13.sp
        maxUnits <= 12f -> 11.sp
        maxUnits <= 14f -> 10.sp
        maxUnits <= 16f -> 9.sp
        else -> 8.sp
    }
    val headerStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    val valueStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = valueSize,
        lineHeight = valueSize,
        fontFeatureSettings = "tnum",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(TABLE_LABEL_WEIGHT))
            TableHeaderCell(
                text = stringResource(R.string.categoryreport_table_now),
                modifier = Modifier.weight(TABLE_NUMBER_WEIGHT),
                style = headerStyle,
            )
            TableHeaderCell(
                text = stringResource(R.string.categoryreport_table_was),
                modifier = Modifier.weight(TABLE_NUMBER_WEIGHT),
                style = headerStyle,
            )
            TableHeaderCell(
                text = stringResource(R.string.categoryreport_table_diff),
                modifier = Modifier.weight(TABLE_DIFF_WEIGHT),
                style = headerStyle,
            )
        }
        rows.forEach { row ->
            val difference = row.current - row.previous
            val color = differenceColor(row.direction, difference)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(row.labelRes),
                    modifier = Modifier.weight(TABLE_LABEL_WEIGHT),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = reportMoney(row.current, currency),
                    modifier = Modifier.weight(TABLE_NUMBER_WEIGHT),
                    style = valueStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = reportMoney(row.previous, currency),
                    modifier = Modifier.weight(TABLE_NUMBER_WEIGHT),
                    style = valueStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = signedMoney(difference, currency),
                    modifier = Modifier.weight(TABLE_DIFF_WEIGHT),
                    style = valueStyle.copy(fontWeight = FontWeight.Medium),
                    color = color,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val TABLE_LABEL_WEIGHT = 1.05f
private const val TABLE_NUMBER_WEIGHT = 1.0f
private const val TABLE_DIFF_WEIGHT = 1.05f

private data class TableRowData(
    val labelRes: Int,
    val direction: Direction,
    val current: Long,
    val previous: Long,
)

@Composable
private fun TableHeaderCell(
    text: String,
    modifier: Modifier,
    style: androidx.compose.ui.text.TextStyle,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun CurrentTotalsColumns(
    current: BalanceTotals,
    currency: String,
) {
    val fontScale = LocalDensity.current.fontScale
    val incomeText = reportMoney(current.income, currency)
    val expenseText = reportMoney(current.expense, currency)
    val maxUnits = maxOf(incomeText.length, expenseText.length) * fontScale
    val amountSize = when {
        maxUnits <= 8f -> 20.sp
        maxUnits <= 10f -> 18.sp
        maxUnits <= 12f -> 16.sp
        maxUnits <= 15f -> 14.sp
        maxUnits <= 18f -> 12.sp
        else -> 10.sp
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CurrentTotalColumn(
            labelRes = R.string.home_income,
            amountText = incomeText,
            amountSize = amountSize,
            modifier = Modifier.weight(1f),
        )
        CurrentTotalColumn(
            labelRes = R.string.home_expenses,
            amountText = expenseText,
            amountSize = amountSize,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CurrentTotalColumn(
    labelRes: Int,
    amountText: String,
    amountSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(labelRes),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        AnimatedFinancialAmountState(
            state = CurrentAmountUi(amountText, amountSize),
        ) { snapshot ->
            Text(
                text = snapshot.text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = snapshot.fontSize,
                    lineHeight = snapshot.fontSize,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun differenceColor(direction: Direction, difference: Long): Color {
    val finance = LocalFinanceColors.current
    return when {
        difference == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
        direction == Direction.INCOME -> if (difference > 0L) finance.income else finance.expense
        else -> if (difference > 0L) finance.expense else finance.income
    }
}

/** Подпись диапазона: «1–23 декабря», «1 дек 2025 – 15 янв 2026». Год — только не текущий. */
internal fun rangeLabel(first: LocalDate?, last: LocalDate?, currentYear: Int): String? {
    if (first == null || last == null) return null
    val sameYear = first.year == last.year
    val sameMonth = sameYear && first.month == last.month
    return if (sameMonth) {
        val end = last.format(if (last.year != currentYear) fullMonthFormatter else fullMonthNoYearFormatter)
        if (first == last) end else "${first.dayOfMonth}–$end"
    } else {
        val firstText = shortDatePart(first, includeYear = !sameYear && first.year != currentYear)
        val lastText = shortDatePart(
            last,
            includeYear = if (sameYear) first.year != currentYear else last.year != currentYear,
        )
        "$firstText – $lastText"
    }
}

private fun shortDatePart(date: LocalDate, includeYear: Boolean): String = (if (includeYear) date.format(shortMonthYearFormatter) else date.format(shortMonthFormatter))
    .replace(".", "")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ComparisonCategoryRow(
    row: CategoryComparisonRow,
    catalog: BookCatalog,
    currency: String,
    sectionTotal: Long,
    sharePercentHundredths: Int,
    showPrevious: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val category = catalog.categories.firstOrNull { it.id == row.categoryId }
    val color = CategoryPalette.color(category?.colorKey.orEmpty())
    val clickable = category != null
    val share = if (sectionTotal > 0L) row.current.toFloat() / sectionTotal else 0f
    val shareText = percentFormat().format(BigDecimal.valueOf(sharePercentHundredths.toLong(), 4))
    val difference = row.current - row.previous
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (clickable) {
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                } else {
                    Modifier
                },
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(
            iconKey = category?.iconKey.orEmpty(),
            colorKey = category?.colorKey.orEmpty(),
            size = 40.dp,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = category?.name ?: stringResource(R.string.category_unavailable_title),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = reportMoney(row.current, currency),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    color = if (row.current > 0L) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShareBar(
                    fraction = share,
                    color = color,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = shareText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.width(64.dp),
                )
            }
            if (showPrevious) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (row.hadPrevious) {
                        Text(
                            text = stringResource(
                                R.string.categoryreport_was_balance,
                                reportMoney(row.previous, currency),
                            ),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = signedMoney(difference, currency),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = differenceColor(row.direction, difference),
                            maxLines = 1,
                            softWrap = false,
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.categoryreport_new_category),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShareBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val safe = fraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = safe,
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHART_MS),
        label = "shareBar",
    )
    Box(
        modifier = modifier
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(color.copy(alpha = 0.18f)),
    ) {
        if (animated > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .background(color),
            )
        }
    }
}

private fun comparisonRows(
    current: List<CategoryTotal>,
    previous: List<CategoryTotal>,
    catalog: BookCatalog,
): List<CategoryComparisonRow> {
    val currentByKey = current.associate { (it.categoryId to it.direction) to it.total }
    val previousByKey = previous.associate { (it.categoryId to it.direction) to it.total }
    val names = catalog.categories.associate { it.id to it.name }
    return (currentByKey.keys + previousByKey.keys)
        .distinct()
        .map { key ->
            CategoryComparisonRow(
                categoryId = key.first,
                direction = key.second,
                current = currentByKey[key] ?: 0L,
                previous = previousByKey[key] ?: 0L,
                hadPrevious = previousByKey.containsKey(key),
            )
        }
        .sortedWith(
            compareByDescending<CategoryComparisonRow> { it.current }
                .thenByDescending { it.current - it.previous }
                .thenBy { names[it.categoryId].orEmpty().lowercase(Locale.getDefault()) },
        )
}

private fun percentFormat(): NumberFormat = NumberFormat.getPercentInstance(Locale.getDefault()).apply {
    minimumFractionDigits = 0
    maximumFractionDigits = 4
    roundingMode = RoundingMode.HALF_UP
}

/** Число отчёта без символа валюты; правила — как у карточки баланса. */
private fun reportNumber(amountMinor: Long, currency: String): String = MoneyText.number(amountMinor, currency)

/** Деньги отчёта с символом валюты; правила — как у карточки баланса. */
private fun reportMoney(amountMinor: Long, currency: String): String = MoneyText.money(amountMinor, currency)

/** Прежняя знаковая подача отчёта: плюс у положительного, минус у отрицательного, ноль без знака. */
private fun signedNumber(amountMinor: Long, currency: String): String = when {
    amountMinor > 0L -> "+" + MoneyText.number(amountMinor, currency)
    amountMinor < 0L -> MoneyText.number(amountMinor, currency)
    else -> MoneyText.number(0L, currency)
}

internal fun signedMoney(amountMinor: Long, currency: String): String = when {
    amountMinor > 0L -> "+" + MoneyText.money(amountMinor, currency)
    else -> MoneyText.money(amountMinor, currency)
}
