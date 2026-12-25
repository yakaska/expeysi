package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategoryKey
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.analysis.AnalysisDonut
import com.expeysi.app.ui.analysis.AnalysisPeriod
import com.expeysi.app.ui.analysis.AnalysisPeriodKind
import com.expeysi.app.ui.analysis.AnalysisSkeleton
import com.expeysi.app.ui.analysis.ErrorState
import com.expeysi.app.ui.analysis.centerLabel
import com.expeysi.app.ui.analysis.sinceLabel
import com.expeysi.app.ui.analysis.slidingDaysPeriod
import com.expeysi.app.ui.history.PeriodPickerSheet
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.theme.TopCardShape
import com.expeysi.core.ledger.Direction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

private const val ANALYSIS_VISIBLE_CATEGORIES = 4

private data class AnalysisCategory(
    val categoryId: UUID,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val amount: Long,
    val operations: Int?,
)

internal val AnalysisPeriodSaver = Saver<AnalysisPeriod, String>(
    save = { period ->
        listOf(
            period.kind.name,
            period.month.toString(),
            period.unit.name,
            period.anchor.toString(),
            period.sliding.name,
            period.slidingDays?.toString().orEmpty(),
            period.range?.startMillis?.toString().orEmpty(),
            period.range?.endMillisExclusive?.toString().orEmpty(),
        ).joinToString("|")
    },
    restore = { saved ->
        val parts = saved.split("|")
        AnalysisPeriod(
            kind = runCatching { AnalysisPeriodKind.valueOf(parts[0]) }.getOrDefault(AnalysisPeriodKind.MONTHS),
            month = runCatching { YearMonth.parse(parts[1]) }.getOrDefault(YearMonth.now()),
            unit = runCatching { HistoryPeriod.valueOf(parts[2]) }.getOrDefault(HistoryPeriod.DAY),
            anchor = runCatching { LocalDate.parse(parts[3]) }.getOrDefault(LocalDate.now()),
            sliding = runCatching { HistoryPeriod.valueOf(parts[4]) }.getOrDefault(HistoryPeriod.MONTH),
            slidingDays = parts.getOrNull(5)?.toIntOrNull(),
            range = parts.getOrNull(6)?.toLongOrNull()?.let { start ->
                parts.getOrNull(7)?.toLongOrNull()?.let { end -> DateRangeFilter(start, end) }
            },
        )
    },
)

private fun AnalysisPeriod.dateRange(now: ZonedDateTime, zone: ZoneId): Pair<LocalDate?, LocalDate?> {
    val (startMillis, endMillisExclusive) = bounds(now, zone)
    if (startMillis == null && endMillisExclusive == null) return null to null
    val today = now.toLocalDate()
    val first = startMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    val last = when {
        endMillisExclusive != null -> Instant.ofEpochMilli(endMillisExclusive - 1).atZone(zone).toLocalDate()
        else -> today
    }
    return first to last
}

private fun periodForPicker(value: HistoryPeriod, zone: ZoneId): AnalysisPeriod = when (value) {
    HistoryPeriod.MONTH -> AnalysisPeriod(month = YearMonth.now(zone))
    HistoryPeriod.ALL -> AnalysisPeriod(kind = AnalysisPeriodKind.SLIDING, sliding = value)
    else -> AnalysisPeriod(
        kind = AnalysisPeriodKind.CALENDAR,
        unit = value,
        anchor = LocalDate.now(zone),
    )
}

/**
 * Восстановленный экран анализа v0.2.0 на данных нового журнала книги:
 * выбранная валюта, одна валюта в отчёте, фильтр по одному счёту, кольцевая
 * диаграмма и рейтинг категорий с долями и переходом к операциям категории.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerAnalysisScreen(
    bookId: UUID,
    catalog: BookCatalog,
    load: JournalLoader,
    periodDays: Int,
    currency: String,
    onOpenCategory: (CategoryOperationsRequest) -> Unit,
    onCurrency: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    val today = now.toLocalDate()
    val accounts = remember(catalog.accounts, currency) {
        catalog.accounts.filter { it.currency == currency }
    }
    val initialPeriod = remember(bookId, currency) {
        if (periodDays in setOf(1, 7, 30)) {
            slidingDaysPeriod(periodDays)
        } else {
            AnalysisPeriod(month = YearMonth.now(zone))
        }
    }
    var period by rememberSaveable(bookId, stateSaver = AnalysisPeriodSaver) {
        mutableStateOf(initialPeriod)
    }
    var typeName by rememberSaveable(bookId) { mutableStateOf(Direction.EXPENSE.name) }
    val type = runCatching { Direction.valueOf(typeName) }.getOrDefault(Direction.EXPENSE)
    var selectedAccountId by rememberSaveable(bookId, currency) { mutableStateOf<UUID?>(null) }
    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    var filtersOpen by remember { mutableStateOf(false) }
    var draftAccountId by remember { mutableStateOf<UUID?>(null) }
    var periodPickerOpen by remember { mutableStateOf(false) }
    var expanded by rememberSaveable(bookId) { mutableStateOf(false) }

    val (first, last) = period.dateRange(now, zone)
    val filter = remember(bookId, currency, first, last, typeName, selectedAccountId) {
        JournalFilter(
            book = bookId,
            first = first,
            last = last,
            account = selectedAccountId,
            direction = type,
            currency = currency,
            summaryOnly = true,
        )
    }
    val page by remember(filter) { load(filter, null) }.collectAsStateWithLifecycle(initialValue = null)
    val loaded = page != null
    val stats = remember(page, type, currency, catalog.categories, selectedAccountId) {
        page?.let { p ->
            p.totals
                .filter { it.direction == type && it.currency == currency }
                .sortedByDescending { it.total }
                .map { row ->
                    val category = catalog.categories.firstOrNull { it.id == row.categoryId }
                    AnalysisCategory(
                        categoryId = row.categoryId,
                        name = category?.name ?: "",
                        iconKey = category?.iconKey.orEmpty(),
                        colorKey = category?.colorKey.orEmpty(),
                        amount = row.total,
                        operations = if (type == Direction.EXPENSE && selectedAccountId == null) {
                            p.counts[CategoryKey(row.categoryId, row.direction, row.currency)]
                        } else {
                            null
                        },
                    )
                }
        }
    }
    val total = stats?.sumOf { it.amount } ?: 0L
    val shares = if (total <= 0L) emptyList() else stats.orEmpty().map { it.amount.toFloat() / total }
    val colors = stats.orEmpty().map { CategoryPalette.color(it.colorKey) }
    val typeLabel = stringResource(if (type == Direction.EXPENSE) R.string.home_expenses else R.string.home_income)

    fun openCategory(categoryId: UUID) {
        if (catalog.categories.none { it.id == categoryId }) return
        onOpenCategory(
            CategoryOperationsRequest(
                categoryId = categoryId,
                direction = type,
                first = first,
                last = last,
                currency = currency,
                account = selectedAccountId,
            ),
        )
    }

    fun shiftPeriod(delta: Int) {
        val next = period.shiftedBy(delta) ?: return
        if (delta > 0 && !period.hasNext(now, zone)) return
        period = next
    }

    if (periodPickerOpen) {
        PeriodPickerSheet(
            period = when (period.kind) {
                AnalysisPeriodKind.MONTHS -> HistoryPeriod.MONTH
                AnalysisPeriodKind.CALENDAR -> period.unit
                AnalysisPeriodKind.SLIDING -> period.sliding
                AnalysisPeriodKind.RANGE -> HistoryPeriod.ALL
            },
            customRange = if (period.kind == AnalysisPeriodKind.RANGE) period.range else null,
            onPeriodSelected = { value ->
                period = periodForPicker(value, zone)
                periodPickerOpen = false
            },
            onRangeSelected = { start, end ->
                period = AnalysisPeriod(kind = AnalysisPeriodKind.RANGE, range = DateRangeFilter.ofDays(start, end, zone))
                periodPickerOpen = false
            },
            onDismiss = { periodPickerOpen = false },
        )
    }
    if (filtersOpen) {
        AnalysisAccountFilterSheet(
            accounts = accounts,
            draft = draftAccountId,
            onToggle = { id -> draftAccountId = if (draftAccountId == id) null else id },
            onAll = { draftAccountId = null },
            onReset = { draftAccountId = null },
            onApply = {
                selectedAccountId = draftAccountId
                filtersOpen = false
            },
            onDismiss = { filtersOpen = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
    ) {
        if (accounts.isEmpty()) {
            AnalysisNoAccounts()
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnalysisFilterButton(
                    active = selectedAccountId != null,
                    onClick = {
                        draftAccountId = selectedAccountId
                        filtersOpen = true
                    },
                )
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnalysisTypePill(
                        label = stringResource(R.string.home_expenses),
                        selected = type == Direction.EXPENSE,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            typeName = Direction.EXPENSE.name
                            expanded = false
                        },
                    )
                    AnalysisTypePill(
                        label = stringResource(R.string.home_income),
                        selected = type == Direction.INCOME,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            typeName = Direction.INCOME.name
                            expanded = false
                        },
                    )
                }
            }
            if (selectedAccount != null) {
                Text(
                    text = selectedAccount.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .heightIn(min = 40.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (!loaded) {
                    AnalysisSkeletonBar()
                } else {
                    ReportCurrencyAmount(
                        amount = total,
                        currency = currency,
                        currencies = catalog.currencies,
                        onCurrency = onCurrency,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }
            when {
                page == null && catalog.bookIssue != null -> ErrorState(onRetry = onRetry)
                page == null -> AnalysisSkeleton()
                stats == null -> AnalysisSkeleton()
                else -> {
                    val description = if (period.kind == AnalysisPeriodKind.MONTHS) {
                        stringResource(R.string.analysis_chart_cd, typeLabel, period.sinceLabel(), homeMoney(total, currency))
                    } else {
                        stringResource(R.string.analysis_chart_cd_any, typeLabel, period.sinceLabel(), homeMoney(total, currency))
                    }
                    AnalysisDonut(
                        shares = shares,
                        colors = colors,
                        centerLabel = period.centerLabel(zone),
                        description = description,
                        previousVisible = period.navigable,
                        nextVisible = period.hasNext(now, zone),
                        swipeEnabled = period.navigable,
                        onSegmentClick = { index ->
                            stats.getOrNull(index)?.let { openCategory(it.categoryId) }
                        },
                        onPrevious = { shiftPeriod(-1) },
                        onNext = { shiftPeriod(1) },
                        onCenterClick = { periodPickerOpen = true },
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 24.dp),
                    )
                    if (stats.isEmpty()) {
                        Text(
                            text = stringResource(
                                if (type == Direction.EXPENSE) R.string.analysis_empty_expense else R.string.analysis_empty_income,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 16.dp),
                        )
                    } else {
                        AnalysisCategoriesCard(
                            items = stats,
                            currency = currency,
                            total = total,
                            expanded = expanded,
                            onExpandToggle = { expanded = !expanded },
                            onClick = { openCategory(it.categoryId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisFilterButton(active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Tune,
            contentDescription = stringResource(R.string.analysis_filters),
            modifier = Modifier.size(20.dp),
        )
        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}

@Composable
internal fun AnalysisTypePill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    ensureTouchTarget: Boolean = false,
    dense: Boolean = false,
    singleLine: Boolean = false,
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.inverseSurface
    } else if (dense) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.inverseOnSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val labelStyle = if (dense) {
        MaterialTheme.typography.labelLarge.copy(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
        )
    } else {
        MaterialTheme.typography.labelLarge
    }
    val horizontalPadding = if (dense) 6.dp else 12.dp
    if (ensureTouchTarget) {
        Box(
            modifier = modifier
                .heightIn(min = 48.dp)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .heightIn(min = 40.dp)
                    .background(background, RoundedCornerShape(20.dp))
                    .padding(horizontal = horizontalPadding, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = labelStyle,
                    color = contentColor,
                    textAlign = TextAlign.Center,
                    maxLines = if (singleLine) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        Box(
            modifier = modifier
                .heightIn(min = 40.dp)
                .background(background, RoundedCornerShape(20.dp))
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .padding(horizontal = horizontalPadding, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = labelStyle,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = if (singleLine) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AnalysisSkeletonBar() {
    Box(
        modifier = Modifier
            .size(width = 180.dp, height = 36.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(6.dp)),
    )
}

@Composable
private fun AnalysisCategoriesCard(
    items: List<AnalysisCategory>,
    currency: String,
    total: Long,
    expanded: Boolean,
    onExpandToggle: () -> Unit,
    onClick: (AnalysisCategory) -> Unit,
) {
    val visible = if (expanded) items else items.take(ANALYSIS_VISIBLE_CATEGORIES)
    val rest = items.drop(ANALYSIS_VISIBLE_CATEGORIES)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        visible.forEachIndexed { index, item ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 72.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            AnalysisCategoryRow(
                item = item,
                currency = currency,
                share = if (total > 0L) item.amount.toFloat() / total else 0f,
                onClick = { onClick(item) },
            )
        }
        if (rest.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onExpandToggle),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (expanded) {
                        stringResource(R.string.analysis_collapse)
                    } else {
                        stringResource(
                            R.string.analysis_more_categories,
                            pluralStringResource(R.plurals.common_categories, rest.size, rest.size),
                            homeMoney(rest.sumOf { it.amount }, currency),
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun AnalysisCategoryRow(
    item: AnalysisCategory,
    currency: String,
    share: Float,
    onClick: () -> Unit,
) {
    val color = CategoryPalette.color(item.colorKey)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(iconKey = item.iconKey, colorKey = item.colorKey)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
        ) {
            Text(
                text = item.name.ifBlank { stringResource(R.string.category_unavailable_title) },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.operations?.let { count ->
                Text(
                    text = pluralStringResource(R.plurals.common_operations, count, count),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                progress = { share.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .height(4.dp),
                color = color,
                trackColor = color.copy(alpha = 0.18f),
                gapSize = 0.dp,
            )
        }
        Text(
            text = homeMoney(item.amount, currency),
            style = MaterialTheme.typography.titleMedium,
            softWrap = false,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun AnalysisNoAccounts() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.AccountBalanceWallet,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.analysis_no_balances),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.analysis_no_balances_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnalysisAccountFilterSheet(
    accounts: List<AccountSummary>,
    draft: UUID?,
    onToggle: (UUID) -> Unit,
    onAll: () -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.analysis_filters),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Text(
                text = stringResource(R.string.home_accounts),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            AnalysisFilterAccountRow(
                title = stringResource(R.string.analysis_all_accounts),
                iconContent = {
                    Icon(
                        Icons.Filled.AccountBalanceWallet,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                },
                selected = draft == null,
                onToggle = onAll,
            )
            accounts.forEach { account ->
                AnalysisFilterAccountRow(
                    title = if (account.archived) {
                        stringResource(R.string.common_day_header_total, account.name, stringResource(R.string.account_archived_badge))
                    } else {
                        account.name
                    },
                    iconContent = { CategoryIcon(iconKey = account.iconKey, colorKey = account.colorKey) },
                    selected = draft == account.id,
                    onToggle = { onToggle(account.id) },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onReset) {
                    Text(stringResource(R.string.analysis_reset))
                }
                Button(onClick = onApply) {
                    Text(stringResource(R.string.analysis_apply))
                }
            }
        }
    }
}

@Composable
private fun AnalysisFilterAccountRow(
    title: String,
    iconContent: @Composable () -> Unit,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) { iconContent() }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        )
        Checkbox(checked = selected, onCheckedChange = { onToggle() })
    }
}
