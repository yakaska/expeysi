package com.expeysi.app.ui.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.SouthWest
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.analysis.AnalysisPeriod
import com.expeysi.app.ui.analysis.AnalysisPeriodKind
import com.expeysi.app.ui.analysis.ErrorState
import com.expeysi.app.ui.analysis.centerLabel
import com.expeysi.app.ui.analysis.slidingDaysPeriod
import com.expeysi.app.ui.common.ContentLoadingIndicator
import com.expeysi.app.ui.history.PeriodSelector
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.motion.AnimatedFinancialAmountState
import com.expeysi.app.ui.motion.LocalMotionContentActive
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.MotionTabContent
import com.expeysi.app.ui.motion.fadeThrough
import com.expeysi.app.ui.motion.motionAnimateItem
import com.expeysi.app.ui.motion.rememberMotionItemsReady
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.app.ui.theme.TopCardShape
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

internal enum class TransferAnalyticsMode { FLOW, DYNAMICS }

private data class TransferReportSnapshot(
    val pages: List<JournalPage>,
    val period: AnalysisPeriod,
    val filter: JournalFilter,
)

private data class SankeyTopologyKey(
    val sources: List<UUID>,
    val targets: List<UUID>,
)

private data class SankeyRenderData(
    val layout: TransferSankeyLayout,
    val flowsById: Map<String, TransferDirectionAggregate>,
)

internal sealed interface TransferChartSelection {
    data class Flow(val sourceAccountId: UUID, val targetAccountId: UUID) : TransferChartSelection
    data class SourceNode(val accountId: UUID) : TransferChartSelection
    data class TargetNode(val accountId: UUID) : TransferChartSelection
}

private fun AnalysisPeriod.dateRangeForTransfers(now: ZonedDateTime, zone: ZoneId): Pair<LocalDate?, LocalDate?> {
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

private fun transferPeriodForPicker(value: HistoryPeriod, zone: ZoneId): AnalysisPeriod = when (value) {
    HistoryPeriod.MONTH -> AnalysisPeriod(month = YearMonth.now(zone))
    HistoryPeriod.ALL -> AnalysisPeriod(kind = AnalysisPeriodKind.SLIDING, sliding = value)
    else -> AnalysisPeriod(kind = AnalysisPeriodKind.CALENDAR, unit = value, anchor = LocalDate.now(zone))
}

private fun transferFlowId(sourceAccountId: UUID, targetAccountId: UUID): String = "$sourceAccountId:$targetAccountId"

@Composable
private fun transferPeriodLabel(
    period: AnalysisPeriod,
    now: ZonedDateTime,
    zone: ZoneId,
): String {
    val base = period.centerLabel(zone)
    val startYear: Int?
    val endYear: Int?
    when (period.kind) {
        AnalysisPeriodKind.MONTHS -> {
            startYear = period.month.year
            endYear = startYear
        }
        AnalysisPeriodKind.CALENDAR -> {
            startYear = period.anchor.year
            endYear = startYear
        }
        AnalysisPeriodKind.RANGE -> {
            val range = period.range
            startYear = range?.let { Instant.ofEpochMilli(it.startMillis).atZone(zone).year }
            endYear = range?.let { Instant.ofEpochMilli(it.endMillisExclusive - 1).atZone(zone).year }
        }
        AnalysisPeriodKind.SLIDING -> {
            startYear = null
            endYear = null
        }
    }
    val start = startYear
    val end = endYear
    if (start == null || end == null) return base
    return when {
        start == end && start != now.year && !base.contains(start.toString()) ->
            stringResource(R.string.transfers_period_year, base, start)
        start != end &&
            (start != now.year || end != now.year) &&
            !base.contains(start.toString()) &&
            !base.contains(end.toString()) ->
            stringResource(R.string.transfers_period_year_range, base, start, end)
        else -> base
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransfersReportScreen(
    bookId: UUID,
    catalog: BookCatalog,
    load: JournalLoader,
    periodDays: Int,
    accountId: UUID?,
    currency: String?,
    onOpen: (UUID) -> Unit,
    onEdit: (UUID) -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onRetry: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    val contentActive = LocalMotionContentActive.current
    val selectedCurrency = currency?.takeIf { it.isNotBlank() } ?: catalog.currencies.firstOrNull().orEmpty()
    val accountsForCurrency = remember(catalog.accounts, selectedCurrency) {
        catalog.accounts.filter { it.currency == selectedCurrency }
    }
    val initialPeriod = remember(bookId, periodDays) {
        if (periodDays in setOf(1, 7, 30)) slidingDaysPeriod(periodDays) else AnalysisPeriod(month = YearMonth.now(zone))
    }
    var period by rememberSaveable(bookId, stateSaver = AnalysisPeriodSaver) { mutableStateOf(initialPeriod) }
    var account by rememberSaveable(bookId, selectedCurrency) {
        mutableStateOf(accountId?.takeIf { id -> accountsForCurrency.any { it.id == id } })
    }
    var accountPickerOpen by remember { mutableStateOf(false) }
    var analyticsMode by rememberSaveable(bookId) { mutableStateOf(TransferAnalyticsMode.FLOW) }
    var expandedAccounts by rememberSaveable(bookId) { mutableStateOf(false) }
    var chartSelection by remember(period, selectedCurrency, account) {
        mutableStateOf<TransferChartSelection?>(null)
    }
    var selectedBucketKey by remember(period, selectedCurrency, account) { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()
    val (first, last) = period.dateRangeForTransfers(now, zone)
    val filter = remember(bookId, selectedCurrency, first, last) {
        JournalFilter(
            book = bookId,
            first = first,
            last = last,
            transfers = true,
            currency = selectedCurrency.takeIf { it.isNotBlank() },
        )
    }
    val pages = rememberJournalPages(filter, listState, load, loadAll = true, active = contentActive)
    val complete = pages.isNotEmpty() && pages.first().filter == filter && pages.last().next == null
    var reportSnapshot by remember(bookId, selectedCurrency) {
        mutableStateOf<TransferReportSnapshot?>(null)
    }
    SideEffect {
        if (complete) reportSnapshot = TransferReportSnapshot(pages, period, filter)
    }
    val loadFailed = !complete && pages.isEmpty() && catalog.bookIssue != null
    val retained = reportSnapshot?.takeIf {
        it.filter.book == bookId && it.filter.currency == filter.currency
    }
    val stale = !complete && retained != null && !loadFailed
    val displayPages = if (complete) {
        pages
    } else if (stale) {
        requireNotNull(retained).pages
    } else {
        emptyList()
    }
    val displayPeriod = if (stale) requireNotNull(retained).period else period
    val displayFilter = if (stale) requireNotNull(retained).filter else filter
    val entries = remember(displayPages) { displayPages.flatMap { it.entries }.distinctBy { it.id } }
    val records = remember(entries) { entries.toTransferRecords() }
    val recordsByEntryId = remember(records) { records.associateBy { it.entryId } }
    val filteredRecords = remember(records, account) { records.filterByAccount(account) }
    val filteredEntries = remember(entries, filteredRecords, recordsByEntryId) {
        val included = filteredRecords.mapTo(mutableSetOf()) { it.entryId }
        entries.filter { it.id in included }
    }
    val analytics = remember(filteredRecords, selectedCurrency) {
        buildTransferAnalytics(filteredRecords, selectedCurrency)
    }
    val selectedAccount = accountsForCurrency.firstOrNull { it.id == account }
    val dotSeparator = stringResource(R.string.common_dot_separator)
    val allAccountsLabel = stringResource(R.string.analysis_all_accounts)
    val accountUnavailable = stringResource(R.string.account_unavailable_title)
    val accountChipLabel = selectedAccount?.name ?: allAccountsLabel
    val selectionLabel = when (val selection = chartSelection) {
        null -> null
        is TransferChartSelection.Flow -> stringResource(
            R.string.transfers_route,
            catalog.accounts.firstOrNull { it.id == selection.sourceAccountId }?.name ?: accountUnavailable,
            catalog.accounts.firstOrNull { it.id == selection.targetAccountId }?.name ?: accountUnavailable,
        )
        is TransferChartSelection.SourceNode -> {
            val name = catalog.accounts.firstOrNull { it.id == selection.accountId }?.name ?: accountUnavailable
            name + dotSeparator + stringResource(R.string.transfers_from)
        }
        is TransferChartSelection.TargetNode -> {
            val name = catalog.accounts.firstOrNull { it.id == selection.accountId }?.name ?: accountUnavailable
            name + dotSeparator + stringResource(R.string.transfers_to)
        }
    }
    val historyEntries = remember(filteredEntries, chartSelection, recordsByEntryId) {
        filteredEntries.filter { entry ->
            val record = recordsByEntryId[entry.id] ?: return@filter chartSelection == null
            when (val selection = chartSelection) {
                null -> true
                is TransferChartSelection.Flow ->
                    record.sourceAccountId == selection.sourceAccountId &&
                        record.targetAccountId == selection.targetAccountId
                is TransferChartSelection.SourceNode -> record.sourceAccountId == selection.accountId
                is TransferChartSelection.TargetNode -> record.targetAccountId == selection.accountId
            }
        }
    }
    val historyGroups = remember(historyEntries) { historyEntries.groupBy { millisToLocalDate(it.date) } }
    val historyItemsReady = rememberMotionItemsReady(
        contextKey = Triple(displayFilter, account, historyGroups.isEmpty()),
        ready = complete,
    )
    val visibleSourceAccounts = remember(analytics, expandedAccounts) {
        if (expandedAccounts) {
            analytics.sourceTotals.map { it.accountId }.toSet()
        } else {
            analytics.sourceTotals.take(TRANSFER_VISIBLE_ACCOUNTS).map { it.accountId }.toSet()
        }
    }
    val visibleTargetAccounts = remember(analytics, expandedAccounts) {
        if (expandedAccounts) {
            analytics.targetTotals.map { it.accountId }.toSet()
        } else {
            analytics.targetTotals.take(TRANSFER_VISIBLE_ACCOUNTS).map { it.accountId }.toSet()
        }
    }
    val chartFlows = remember(analytics.flows, visibleSourceAccounts, visibleTargetAccounts) {
        analytics.flows.filter {
            it.sourceAccountId in visibleSourceAccounts && it.targetAccountId in visibleTargetAccounts
        }
    }
    val hiddenNodeCount = remember(analytics, visibleSourceAccounts, visibleTargetAccounts) {
        (analytics.sourceTotals.size - visibleSourceAccounts.size) +
            (analytics.targetTotals.size - visibleTargetAccounts.size)
    }
    val displayFirst = displayFilter.first
    val displayLast = displayFilter.last
    val bucketSize = remember(displayFirst, displayLast, filteredRecords) {
        val recordDates = filteredRecords.map { Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate() }
        chooseTransferBucketSize(displayFirst ?: recordDates.minOrNull(), displayLast ?: recordDates.maxOrNull())
    }
    val dynamics = remember(filteredRecords, selectedCurrency, bucketSize, zone) {
        buildTransferDynamics(filteredRecords, selectedCurrency, bucketSize, zone)
    }
    val selectedBucket = selectedBucketKey?.let { key -> dynamics.firstOrNull { it.start.toEpochDay() == key } }

    if (accountPickerOpen) {
        val choices = listOf(LedgerChoice("", allAccountsLabel)) + accountsForCurrency.map {
            LedgerChoice(
                it.id.toString(),
                it.name,
                if (it.archived) stringResource(R.string.account_archived_badge) else it.currency,
                iconKey = it.iconKey,
                colorKey = it.colorKey,
            )
        }
        LedgerChoiceDialog(
            title = stringResource(R.string.home_accounts),
            choices = choices,
            selectedKey = account?.toString().orEmpty(),
            onSelect = { value ->
                account = value.takeIf { it.isNotEmpty() }?.let(UUID::fromString)
                accountPickerOpen = false
            },
            onDismiss = { accountPickerOpen = false },
        )
    }
    fun shiftPeriod(delta: Int) {
        val next = period.shiftedBy(delta) ?: return
        if (delta > 0 && !period.hasNext(now, zone)) return
        period = next
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            top = ExpeysiSpacing.InnerGap,
            bottom = ExpeysiSpacing.ScreenBottom,
        ),
    ) {
        item(key = "filters") {
            val pickerPeriod = when (displayPeriod.kind) {
                AnalysisPeriodKind.MONTHS -> HistoryPeriod.MONTH
                AnalysisPeriodKind.CALENDAR -> displayPeriod.unit
                AnalysisPeriodKind.SLIDING -> displayPeriod.sliding
                AnalysisPeriodKind.RANGE -> HistoryPeriod.ALL
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val maxAccountChipWidth = maxWidth * 0.42f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = ExpeysiSpacing.ScreenHorizontal,
                            end = ExpeysiSpacing.ScreenHorizontal,
                            top = ExpeysiSpacing.None,
                            bottom = ExpeysiSpacing.None,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PeriodSelector(
                        period = pickerPeriod,
                        customRange = if (displayPeriod.kind == AnalysisPeriodKind.RANGE) displayPeriod.range else null,
                        label = transferPeriodLabel(displayPeriod, now, zone),
                        onPeriodSelected = { value ->
                            period = transferPeriodForPicker(value, zone)
                        },
                        onRangeSelected = { start, end ->
                            period = AnalysisPeriod(
                                kind = AnalysisPeriodKind.RANGE,
                                range = DateRangeFilter.ofDays(start, end, zone),
                            )
                        },
                        onPrevious = { shiftPeriod(-1) },
                        onNext = { shiftPeriod(1) },
                        previousEnabled = displayPeriod.navigable,
                        nextEnabled = displayPeriod.navigable && displayPeriod.hasNext(now, zone),
                        modifier = Modifier.weight(1f),
                    )
                    if (accountsForCurrency.isNotEmpty()) {
                        FilterChip(
                            selected = account != null,
                            onClick = { accountPickerOpen = true },
                            label = {
                                Text(
                                    accountChipLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.AccountBalanceWallet,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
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
                            modifier = Modifier
                                .widthIn(max = maxAccountChipWidth)
                                .heightIn(min = 32.dp),
                        )
                    }
                }
            }
        }
        if (loadFailed) {
            item(key = "loading") {
                ErrorState(onRetry = onRetry)
            }
        } else if (!complete && !stale) {
            item(key = "loading") {
                ContentLoadingIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = ExpeysiSpacing.ScreenHorizontal,
                            end = ExpeysiSpacing.ScreenHorizontal,
                            top = ExpeysiSpacing.InnerGap,
                            bottom = ExpeysiSpacing.None,
                        ),
                )
            }
        }
        if (complete || stale) {
            if (analytics.summary.transferCount == 0 && filteredEntries.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.report_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = ExpeysiSpacing.ScreenHorizontal,
                                end = ExpeysiSpacing.ScreenHorizontal,
                                top = ExpeysiSpacing.EmptyVertical,
                                bottom = ExpeysiSpacing.None,
                            ),
                    )
                }
            } else {
                if (analytics.summary.transferCount > 0) {
                    item(key = "overview-card") {
                        TransfersOverviewCard(
                            summary = analytics.summary,
                            currency = selectedCurrency,
                            modifier = Modifier.padding(
                                start = ExpeysiSpacing.ScreenHorizontal,
                                end = ExpeysiSpacing.ScreenHorizontal,
                                top = ExpeysiSpacing.InnerGap,
                            ),
                        )
                    }
                }
                if (analytics.crossCurrencyCount > 0) {
                    item(key = "cross-currency") {
                        Text(
                            text = stringResource(R.string.transfers_cross_currency_excluded),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = ExpeysiSpacing.ScreenHorizontal,
                                end = ExpeysiSpacing.ScreenHorizontal,
                                top = ExpeysiSpacing.InnerGap,
                            ),
                        )
                    }
                }
                if (analytics.summary.transferCount > 0) {
                    item(key = "analytics-mode") {
                        AnalysisTypePillGroup(
                            labels = listOf(
                                stringResource(R.string.transfers_flow),
                                stringResource(R.string.transfers_dynamics),
                            ),
                            selectedIndex = if (analyticsMode == TransferAnalyticsMode.FLOW) 0 else 1,
                            onSelect = { index ->
                                analyticsMode = if (index == 0) {
                                    TransferAnalyticsMode.FLOW
                                } else {
                                    selectedBucketKey = null
                                    TransferAnalyticsMode.DYNAMICS
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = ExpeysiSpacing.ScreenHorizontal,
                                    end = ExpeysiSpacing.ScreenHorizontal,
                                    top = ExpeysiSpacing.BlockGap,
                                ),
                        )
                    }
                    item(key = "analytics") {
                        TransferAnalyticsCard(
                            mode = analyticsMode,
                            analytics = analytics,
                            chartFlows = chartFlows,
                            catalog = catalog,
                            selection = chartSelection,
                            selectionLabel = selectionLabel,
                            onClearSelection = { if (!stale) chartSelection = null },
                            onFlow = { flow ->
                                if (!stale) {
                                    chartSelection = if (
                                        chartSelection == TransferChartSelection.Flow(
                                            flow.sourceAccountId,
                                            flow.targetAccountId,
                                        )
                                    ) {
                                        null
                                    } else {
                                        TransferChartSelection.Flow(flow.sourceAccountId, flow.targetAccountId)
                                    }
                                }
                            },
                            onSourceNode = { accountId ->
                                if (!stale) {
                                    chartSelection = if (chartSelection == TransferChartSelection.SourceNode(accountId)) {
                                        null
                                    } else {
                                        TransferChartSelection.SourceNode(accountId)
                                    }
                                }
                            },
                            onTargetNode = { accountId ->
                                if (!stale) {
                                    chartSelection = if (chartSelection == TransferChartSelection.TargetNode(accountId)) {
                                        null
                                    } else {
                                        TransferChartSelection.TargetNode(accountId)
                                    }
                                }
                            },
                            expandedAccounts = expandedAccounts,
                            hiddenNodeCount = hiddenNodeCount,
                            onToggleExpanded = {
                                if (!stale) {
                                    expandedAccounts = !expandedAccounts
                                    if (!expandedAccounts) chartSelection = null
                                }
                            },
                            dynamics = dynamics,
                            bucketSize = bucketSize,
                            selectedBucket = selectedBucket,
                            onBucket = { if (!stale) selectedBucketKey = it.start.toEpochDay() },
                        )
                    }
                }
                item(key = "history-title") {
                    Text(
                        text = stringResource(R.string.home_transaction_history),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = ExpeysiSpacing.ScreenHorizontal,
                                end = ExpeysiSpacing.ScreenHorizontal,
                                top = ExpeysiSpacing.BlockGap,
                                bottom = ExpeysiSpacing.InnerGap,
                            ),
                    )
                }
                if (historyGroups.isEmpty()) {
                    item(key = "history-empty") {
                        Text(
                            text = stringResource(R.string.report_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = ExpeysiSpacing.ScreenHorizontal),
                        )
                    }
                } else {
                    val groups = historyGroups.entries.toList()
                    itemsIndexed(groups, key = { _, group -> group.key.toEpochDay() }) { index, (date, dayEntries) ->
                        TransferHistoryGroup(
                            date = date,
                            entries = dayEntries,
                            recordsByEntryId = recordsByEntryId,
                            catalog = catalog,
                            onOpen = { if (!stale) onOpen(it) },
                            bottomPadding = if (index == groups.lastIndex) {
                                ExpeysiSpacing.None
                            } else {
                                ExpeysiSpacing.BlockGap
                            },
                            modifier = motionAnimateItem(historyItemsReady),
                        )
                    }
                }
            }
        }
    }
}

private val TRANSFER_VISIBLE_ACCOUNTS = 4
private val TransferHistoryIconSize = 40.dp

@Composable
private fun TransfersOverviewCard(
    summary: TransferSummary,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val financeColors = LocalFinanceColors.current
    val amountStyle = MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    val feePercent = if (summary.feesReconcileWithDebits) {
        transferFeePercentOfDebited(summary.feesMinor, summary.debitsMinor)
    } else {
        null
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.padding(ExpeysiSpacing.CardPadding),
            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.transfers_volume),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = pluralStringResource(
                        R.plurals.history_transfer_group_count,
                        summary.transferCount,
                        summary.transferCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = homeMoney(summary.volumeMinor, currency),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.transfers_volume_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.BlockGap),
            ) {
                SummaryValue(
                    label = stringResource(R.string.transfers_debited),
                    value = homeMoney(summary.debitsMinor, currency),
                    icon = {
                        Icon(
                            Icons.Outlined.NorthEast,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    amountStyle = amountStyle,
                    amountColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                SummaryValue(
                    label = stringResource(R.string.transfers_credited),
                    value = homeMoney(summary.creditsMinor, currency),
                    icon = {
                        Icon(
                            Icons.Outlined.SouthWest,
                            contentDescription = null,
                            tint = financeColors.income,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    amountStyle = amountStyle,
                    amountColor = financeColors.income,
                    modifier = Modifier.weight(1f),
                )
            }
            if (summary.feesReconcileWithDebits) {
                TransferFeeIndicator(
                    feesMinor = summary.feesMinor,
                    debitsMinor = summary.debitsMinor,
                    currency = currency,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(financeColors.fee, CircleShape))
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                Text(
                    text = stringResource(R.string.transfers_fees),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (summary.feesMinor > 0L) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = homeMoney(summary.feesMinor, currency),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (feePercent != null) {
                            Text(
                                text = stringResource(R.string.transfers_fee_percent_base, feePercent),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.transfers_no_fees),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TransfersOverview(
    volumeMinor: Long,
    count: Int,
    currency: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ExpeysiSpacing.ScreenHorizontal, vertical = ExpeysiSpacing.TextGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.transfers_volume),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        Text(
            text = homeMoney(volumeMinor, currency),
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(ExpeysiSpacing.TinyGap))
        Text(
            text = pluralStringResource(R.plurals.history_transfer_group_count, count, count),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TransfersSummaryCard(
    summary: TransferSummary,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val financeColors = LocalFinanceColors.current
    val dotSeparator = stringResource(R.string.common_dot_separator)
    val amountStyle = MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )
    val feePercent = if (summary.feesReconcileWithDebits) {
        transferFeePercentOfDebited(summary.feesMinor, summary.debitsMinor)
    } else {
        null
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(ExpeysiSpacing.CardPadding)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.BlockGap),
            ) {
                SummaryValue(
                    label = stringResource(R.string.transfers_debited),
                    value = homeMoney(summary.debitsMinor, currency),
                    icon = {
                        Icon(
                            Icons.Outlined.NorthEast,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    amountStyle = amountStyle,
                    amountColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                SummaryValue(
                    label = stringResource(R.string.transfers_credited),
                    value = homeMoney(summary.creditsMinor, currency),
                    icon = {
                        Icon(
                            Icons.Outlined.SouthWest,
                            contentDescription = null,
                            tint = financeColors.income,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    amountStyle = amountStyle,
                    amountColor = financeColors.income,
                    modifier = Modifier.weight(1f),
                )
            }
            if (summary.feesReconcileWithDebits) {
                Spacer(Modifier.height(ExpeysiSpacing.TextGap))
                TransferFeeIndicator(
                    feesMinor = summary.feesMinor,
                    debitsMinor = summary.debitsMinor,
                    currency = currency,
                )
            }
            Spacer(Modifier.height(ExpeysiSpacing.TextGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(financeColors.fee, CircleShape))
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                Text(
                    text = stringResource(R.string.transfers_fees),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (summary.feesMinor > 0L) {
                    Text(
                        text = homeMoney(summary.feesMinor, currency),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (feePercent != null) {
                        Text(
                            text = dotSeparator + feePercent,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.transfers_no_fees),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private data class SummaryValueSnapshot(
    val value: String,
    val style: androidx.compose.ui.text.TextStyle,
    val color: Color,
)

@Composable
private fun SummaryValue(
    label: String,
    value: String,
    icon: @Composable () -> Unit,
    amountStyle: androidx.compose.ui.text.TextStyle,
    amountColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CompactGap)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
        ) {
            icon()
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedFinancialAmountState(
            state = SummaryValueSnapshot(value = value, style = amountStyle, color = amountColor),
        ) { snapshot ->
            Text(
                text = snapshot.value,
                style = snapshot.style,
                color = snapshot.color,
            )
        }
    }
}

@Composable
private fun TransferFeeIndicator(feesMinor: Long, debitsMinor: Long, currency: String) {
    val financeColors = LocalFinanceColors.current
    val target = if (debitsMinor > 0L) (feesMinor.toFloat() / debitsMinor.toFloat()).coerceIn(0f, 1f) else 0f
    val creditsMinor = (debitsMinor - feesMinor).coerceAtLeast(0L)
    val barDescription = stringResource(
        R.string.transfers_bar_cd,
        homeMoney(creditsMinor, currency),
        homeMoney(feesMinor, currency),
    )
    // Прежний вид полосы комиссий: доходная часть слева, комиссия справа с
    // минимальной видимой шириной 8dp, зазором 2dp и подложкой цвета комиссии.
    SegmentedAmountIndicator(
        leadingFraction = 1f - target,
        trailingFraction = target,
        leadingColor = financeColors.income,
        trailingColor = financeColors.fee,
        height = 6.dp,
        minTrailingWidth = 8.dp,
        gap = 2.dp,
        trackColor = financeColors.fee.copy(alpha = 0.16f),
        contentDescription = barDescription,
        animationLabel = "transferFeeShare",
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun TransferAnalyticsCard(
    mode: TransferAnalyticsMode,
    analytics: TransferAnalytics,
    chartFlows: List<TransferDirectionAggregate>,
    catalog: BookCatalog,
    selection: TransferChartSelection?,
    selectionLabel: String?,
    onClearSelection: () -> Unit,
    onFlow: (TransferDirectionAggregate) -> Unit,
    onSourceNode: (UUID) -> Unit,
    onTargetNode: (UUID) -> Unit,
    expandedAccounts: Boolean,
    hiddenNodeCount: Int,
    onToggleExpanded: () -> Unit,
    dynamics: List<TransferDynamicsBucket>,
    bucketSize: TransferBucketSize,
    selectedBucket: TransferDynamicsBucket?,
    onBucket: (TransferDynamicsBucket) -> Unit,
) {
    // Общая высота учитывает узлы, подписи столбцов и строку раскрытия списка счетов.
    val sankeyHeight = remember(chartFlows) {
        val sources = chartFlows.map { it.sourceAccountId }.distinct().size
        val targets = chartFlows.map { it.targetAccountId }.distinct().size
        val nodes = max(sources, targets).coerceAtLeast(1)
        maxOf((nodes * 44).dp, (chartFlows.size * 22).dp + SankeyNodeGap * (nodes - 1))
    }
    val labelHeight = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }
    val chartHeight = maxOf(sankeyHeight, 128.dp + labelHeight)
    val dynamicsHeight = chartHeight + if (hiddenNodeCount > 0) 48.dp else 0.dp
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = ExpeysiSpacing.ScreenHorizontal,
                end = ExpeysiSpacing.ScreenHorizontal,
                top = ExpeysiSpacing.InnerGap,
            ),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(ExpeysiSpacing.CardPadding)) {
            if (selectionLabel != null) {
                FilterChip(
                    selected = true,
                    onClick = onClearSelection,
                    label = {
                        Text(
                            text = selectionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.transfers_filter_clear_cd),
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    shape = CircleShape,
                    modifier = Modifier.padding(bottom = ExpeysiSpacing.InnerGap),
                )
            }
            MotionTabContent(
                targetState = mode,
                indexOf = { if (it == TransferAnalyticsMode.FLOW) 0 else 1 },
            ) { current ->
                when (current) {
                    TransferAnalyticsMode.FLOW -> {
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.transfers_from),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = stringResource(R.string.transfers_to),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                            if (chartFlows.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.report_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.heightIn(min = chartHeight).padding(vertical = ExpeysiSpacing.ScreenBottom),
                                )
                            } else {
                                TransferSankeyChart(
                                    chartHeight = chartHeight,
                                    flows = chartFlows,
                                    catalog = catalog,
                                    selection = selection,
                                    onFlow = onFlow,
                                    onSourceNode = onSourceNode,
                                    onTargetNode = onTargetNode,
                                )
                                val selectedFlow = when (selection) {
                                    is TransferChartSelection.Flow -> analytics.flows.firstOrNull {
                                        it.sourceAccountId == selection.sourceAccountId &&
                                            it.targetAccountId == selection.targetAccountId
                                    }
                                    else -> null
                                }
                                MotionExpandable(visible = selectedFlow != null) {
                                    selectedFlow?.let {
                                        TransferFlowDetails(
                                            flow = it,
                                            catalog = catalog,
                                            modifier = Modifier.padding(top = ExpeysiSpacing.InnerGap),
                                        )
                                    }
                                }
                            }
                            if (hiddenNodeCount > 0) {
                                TextButton(
                                    onClick = onToggleExpanded,
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                ) {
                                    Text(
                                        if (expandedAccounts) {
                                            stringResource(R.string.analysis_collapse)
                                        } else {
                                            stringResource(R.string.transfers_show_all_accounts)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    TransferAnalyticsMode.DYNAMICS -> {
                        Column(Modifier.fillMaxWidth()) {
                            TransferDynamicsLegend()
                            Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                            TransferDynamicsChart(
                                chartHeight = dynamicsHeight,
                                buckets = dynamics,
                                bucketSize = bucketSize,
                                selectedBucket = selectedBucket,
                                onBucket = onBucket,
                            )
                            MotionExpandable(visible = selectedBucket != null) {
                                selectedBucket?.let {
                                    TransferDynamicsDetails(
                                        bucket = it,
                                        modifier = Modifier.padding(top = ExpeysiSpacing.InnerGap),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferFlowDetails(
    flow: TransferDirectionAggregate,
    catalog: BookCatalog,
    modifier: Modifier = Modifier,
) {
    val sourceName = catalog.accounts.firstOrNull { it.id == flow.sourceAccountId }?.name
        ?: stringResource(R.string.account_unavailable_title)
    val targetName = catalog.accounts.firstOrNull { it.id == flow.targetAccountId }?.name
        ?: stringResource(R.string.account_unavailable_title)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap)) {
        Text(
            text = stringResource(R.string.transfers_route, sourceName, targetName),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
        TransferDetailLine(
            label = stringResource(R.string.transfers_volume),
            value = homeMoney(flow.volumeMinor, flow.currency),
        )
        Text(
            text = pluralStringResource(R.plurals.history_transfer_group_count, flow.transferCount, flow.transferCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TransferDetailLine(
            label = stringResource(R.string.transfers_fees),
            value = if (flow.feesMinor > 0L) {
                homeMoney(flow.feesMinor, flow.currency)
            } else {
                stringResource(R.string.transfers_no_fees)
            },
        )
    }
}

@Composable
private fun TransferDynamicsDetails(
    bucket: TransferDynamicsBucket,
    modifier: Modifier = Modifier,
) {
    val formatter = remember { DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap)) {
        Text(
            text = bucket.start.format(formatter),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
        TransferDetailLine(
            label = stringResource(R.string.transfers_debited),
            value = homeMoney(bucket.debitsMinor, bucket.currency),
        )
        TransferDetailLine(
            label = stringResource(R.string.transfers_credited),
            value = homeMoney(bucket.creditsMinor, bucket.currency),
        )
        TransferDetailLine(
            label = stringResource(R.string.transfers_fees),
            value = if (bucket.feesMinor > 0L) {
                homeMoney(bucket.feesMinor, bucket.currency)
            } else {
                stringResource(R.string.transfers_no_fees)
            },
        )
        Text(
            text = pluralStringResource(R.plurals.history_transfer_group_count, bucket.count, bucket.count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TransferDetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val SankeyNodeGap = 24.dp

@Composable
private fun TransferSankeyChart(
    chartHeight: Dp,
    flows: List<TransferDirectionAggregate>,
    catalog: BookCatalog,
    selection: TransferChartSelection?,
    onFlow: (TransferDirectionAggregate) -> Unit,
    onSourceNode: (UUID) -> Unit,
    onTargetNode: (UUID) -> Unit,
) {
    val density = LocalDensity.current
    val accounts = remember(catalog.accounts) { catalog.accounts.associateBy { it.id } }
    val flowInputs = remember(flows) {
        flows.map {
            TransferSankeyFlowInput(
                id = transferFlowId(it.sourceAccountId, it.targetAccountId),
                sourceAccountId = it.sourceAccountId,
                targetAccountId = it.targetAccountId,
                amountMinor = it.volumeMinor,
            )
        }
    }
    val flowsById = remember(flows) {
        flows.associateBy { transferFlowId(it.sourceAccountId, it.targetAccountId) }
    }
    val chartDescription = stringResource(R.string.transfers_chart_cd)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(chartHeight),
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val labelAreaDp = (maxWidth * 0.30f).coerceIn(64.dp, 104.dp)
        val nodeBarWidthDp = 5.dp
        val labelHeightDp = 24.dp
        val labelAreaPx = with(density) { labelAreaDp.toPx() }
        val nodeBarWidthPx = with(density) { nodeBarWidthDp.toPx() }
        val labelHeightPx = with(density) { labelHeightDp.toPx() }
        val labelWidthPx = with(density) { 96.dp.toPx() }
        val flowLabelHeightPx = with(density) { 22.dp.toPx() }
        val labelHorizontalPaddingPx = with(density) { 2.dp.toPx() }
        val flowLabelGapPx = with(density) { 2.dp.toPx() }
        val gapPx = with(density) { SankeyNodeGap.toPx() }
        val targetLayout = remember(
            flowInputs,
            widthPx,
            heightPx,
            labelAreaPx,
            nodeBarWidthPx,
            gapPx,
        ) {
            computeTransferSankeyLayout(
                flows = flowInputs,
                width = widthPx,
                height = heightPx,
                labelAreaWidth = labelAreaPx,
                nodeBarWidth = nodeBarWidthPx,
                gap = gapPx,
            )
        }
        val renderData = remember(targetLayout, flowsById) {
            SankeyRenderData(layout = targetLayout, flowsById = flowsById)
        }
        AnimatedContent(
            targetState = renderData,
            contentKey = { data ->
                SankeyTopologyKey(
                    sources = data.layout.sourceNodes.map { it.accountId },
                    targets = data.layout.targetNodes.map { it.accountId },
                )
            },
            transitionSpec = { fadeThrough() },
            modifier = Modifier.fillMaxSize(),
            label = "transferSankeyTopology",
        ) { planeData ->
            TransferSankeyPlane(
                data = planeData,
                isCurrent = planeData == renderData,
                accounts = accounts,
                selection = selection,
                density = density,
                labelAreaDp = labelAreaDp,
                labelHeightDp = labelHeightDp,
                labelWidthPx = labelWidthPx,
                labelHeightPx = labelHeightPx,
                flowLabelHeightPx = flowLabelHeightPx,
                labelHorizontalPaddingPx = labelHorizontalPaddingPx,
                flowLabelGapPx = flowLabelGapPx,
                chartDescription = chartDescription,
                onFlow = onFlow,
                onSourceNode = onSourceNode,
                onTargetNode = onTargetNode,
            )
        }
    }
}

@Composable
private fun TransferSankeyPlane(
    data: SankeyRenderData,
    isCurrent: Boolean,
    accounts: Map<UUID, AccountSummary>,
    selection: TransferChartSelection?,
    density: Density,
    labelAreaDp: Dp,
    labelHeightDp: Dp,
    labelWidthPx: Float,
    labelHeightPx: Float,
    flowLabelHeightPx: Float,
    labelHorizontalPaddingPx: Float,
    flowLabelGapPx: Float,
    chartDescription: String,
    onFlow: (TransferDirectionAggregate) -> Unit,
    onSourceNode: (UUID) -> Unit,
    onTargetNode: (UUID) -> Unit,
) {
    val targetLayout = data.layout
    val flowsById = data.flowsById
    val initialAlphas = remember(targetLayout) {
        targetLayout.flows.associate { it.id to 1f }
    }
    var fromLayout by remember { mutableStateOf(targetLayout) }
    var toLayout by remember { mutableStateOf(targetLayout) }
    var fromAlphas by remember { mutableStateOf(initialAlphas) }
    var toAlphas by remember { mutableStateOf(initialAlphas) }
    var blendPlan by remember {
        mutableStateOf(planTransferSankeyBlend(targetLayout, targetLayout))
    }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(targetLayout) {
        if (targetLayout == toLayout && progress.value == 1f) return@LaunchedEffect
        val currentGeometry = blendPlan?.let { currentPlan ->
            blendTransferSankeyLayout(currentPlan, progress.value)
        } ?: fromLayout
        val currentAlphas = interpolateTransferSankeyAlphas(
            fromAlphas,
            toAlphas,
            progress.value,
            currentGeometry.flows.map { it.id },
        )
        val visibleCurrent = currentGeometry.copy(
            flows = currentGeometry.flows.filter { (currentAlphas[it.id] ?: 0f) > 0.001f },
        )
        val nextPlan = planTransferSankeyBlend(visibleCurrent, targetLayout)
        if (nextPlan == null) {
            // Несовместимый порядок узлов обрабатывает внешний Fade Through.
            fromLayout = targetLayout
            toLayout = targetLayout
            fromAlphas = initialAlphas
            toAlphas = initialAlphas
            blendPlan = planTransferSankeyBlend(targetLayout, targetLayout)
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        fromLayout = visibleCurrent
        fromAlphas = currentAlphas
        toLayout = targetLayout
        toAlphas = targetLayout.flows.associate { it.id to 1f }
        blendPlan = nextPlan
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHART_MS),
        )
    }
    val selectedFlowId = (selection as? TransferChartSelection.Flow)?.let {
        transferFlowId(it.sourceAccountId, it.targetAccountId)
    }
    val flowLabelWidthPx = min(
        labelWidthPx,
        (
            targetLayout.targetBarX -
                (targetLayout.sourceBarX + targetLayout.nodeBarWidth) -
                labelHorizontalPaddingPx * 2f
            ).coerceAtLeast(0f),
    )
    val flowLabelPlacements = remember(
        targetLayout,
        flowLabelWidthPx,
        flowLabelHeightPx,
        labelHorizontalPaddingPx,
        flowLabelGapPx,
        selectedFlowId,
    ) {
        placeTransferSankeyLabels(
            layout = targetLayout,
            labelWidth = flowLabelWidthPx,
            labelHeight = flowLabelHeightPx,
            horizontalPadding = labelHorizontalPaddingPx,
            margin = flowLabelGapPx,
            selectedFlowId = selectedFlowId,
        )
    }
    val orderedFlowLabels = remember(flowLabelPlacements, selectedFlowId) {
        if (selectedFlowId == null) {
            flowLabelPlacements
        } else {
            flowLabelPlacements.sortedBy { it.flowId == selectedFlowId }
        }
    }
    val flowOrderIndices = remember(blendPlan, selectedFlowId) {
        val flowIds = blendPlan?.flows.orEmpty().map { it.id }
        flowIds.indices.filter { flowIds[it] != selectedFlowId } +
            flowIds.indices.filter { flowIds[it] == selectedFlowId }
    }
    val unselectedAlpha = animateFloatAsState(
        targetValue = if (selection == null) 0.42f else 0.10f,
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.FADE_THROUGH_MS),
        label = "sankeyUnselectedAlpha",
    )
    val selectedAlpha = animateFloatAsState(
        targetValue = if (selection == null) 0.42f else 0.86f,
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.FADE_THROUGH_MS),
        label = "sankeySelectedAlpha",
    )
    val currentOnFlow by rememberUpdatedState(onFlow)
    val currentOnSourceNode by rememberUpdatedState(onSourceNode)
    val currentOnTargetNode by rememberUpdatedState(onTargetNode)

    Box(Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = chartDescription }
                .then(
                    if (isCurrent) {
                        Modifier.pointerInput(flowsById, isCurrent) {
                            detectTapGestures { offset ->
                                val planNow = blendPlan ?: return@detectTapGestures
                                val layoutNow = blendTransferSankeyLayout(planNow, progress.value)
                                val alphas = interpolateTransferSankeyAlphas(
                                    fromAlphas,
                                    toAlphas,
                                    progress.value,
                                    layoutNow.flows.map { it.id },
                                )
                                val targetIds = flowsById.keys
                                val visibleLayout = layoutNow.copy(
                                    flows = layoutNow.flows.filter { flow ->
                                        (alphas[flow.id] ?: 0f) > 0.01f && flow.id in targetIds
                                    },
                                )
                                hitTestTransferSankeyFlow(
                                    layout = visibleLayout,
                                    x = offset.x,
                                    y = offset.y,
                                    slop = with(density) { 16.dp.toPx() },
                                )?.let { hit ->
                                    flowsById[hit.id]?.let(currentOnFlow)
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            val planNow = blendPlan ?: return@Canvas
            val frame = progress.value
            val layout = blendTransferSankeyLayout(planNow, frame)
            fun flowAlpha(id: String): Float {
                val start = fromAlphas[id] ?: 0f
                val end = toAlphas[id] ?: 0f
                return start + (end - start) * frame
            }
            flowOrderIndices.forEach { index ->
                val flow = layout.flows.getOrNull(index) ?: return@forEach
                val fade = flowAlpha(flow.id)
                if (fade <= 0.001f) return@forEach
                val source = accounts[flow.sourceAccountId]
                val color = CategoryPalette.color(source?.colorKey.orEmpty())
                val selected = when (val current = selection) {
                    null -> true
                    is TransferChartSelection.Flow ->
                        current.sourceAccountId == flow.sourceAccountId &&
                            current.targetAccountId == flow.targetAccountId
                    is TransferChartSelection.SourceNode -> current.accountId == flow.sourceAccountId
                    is TransferChartSelection.TargetNode -> current.accountId == flow.targetAccountId
                }
                val selectionAlpha = if (selection == null) {
                    unselectedAlpha.value
                } else if (selected) {
                    selectedAlpha.value
                } else {
                    unselectedAlpha.value
                }
                val alpha = selectionAlpha * fade
                val sourceCenter = (flow.sourceTop + flow.sourceBottom) / 2f
                val targetCenter = (flow.targetTop + flow.targetBottom) / 2f
                val sourceHalf = (flow.sourceBottom - flow.sourceTop) / 2f
                val targetHalf = (flow.targetBottom - flow.targetTop) / 2f
                val midX = (flow.sourceX + flow.targetX) / 2f
                val path = Path().apply {
                    moveTo(flow.sourceX, sourceCenter - sourceHalf)
                    cubicTo(
                        midX,
                        sourceCenter - sourceHalf,
                        midX,
                        targetCenter - targetHalf,
                        flow.targetX,
                        targetCenter - targetHalf,
                    )
                    lineTo(flow.targetX, targetCenter + targetHalf)
                    cubicTo(
                        midX,
                        targetCenter + targetHalf,
                        midX,
                        sourceCenter + sourceHalf,
                        flow.sourceX,
                        sourceCenter + sourceHalf,
                    )
                    close()
                }
                drawPath(path = path, color = color.copy(alpha = alpha))
            }
            val radius = layout.nodeBarWidth / 2f
            layout.sourceNodes.forEach { node ->
                val color = CategoryPalette.color(accounts[node.accountId]?.colorKey.orEmpty())
                drawRoundRect(
                    color = color,
                    topLeft = Offset(layout.sourceBarX, node.top),
                    size = androidx.compose.ui.geometry.Size(layout.nodeBarWidth, node.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                )
            }
            layout.targetNodes.forEach { node ->
                val color = CategoryPalette.color(accounts[node.accountId]?.colorKey.orEmpty())
                drawRoundRect(
                    color = color,
                    topLeft = Offset(layout.targetBarX, node.top),
                    size = androidx.compose.ui.geometry.Size(layout.nodeBarWidth, node.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                )
            }
        }
        val labelsHiddenModifier = Modifier.graphicsLayer {
            alpha = if (progress.value >= 0.999f) 1f else 0f
        }
        orderedFlowLabels.forEach { placement ->
            val aggregate = flowsById[placement.flowId] ?: return@forEach
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            placement.left.toInt(),
                            placement.top.toInt(),
                        )
                    }
                    .width(with(density) { placement.width.toDp() })
                    .height(with(density) { placement.height.toDp() })
                    .then(labelsHiddenModifier),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start,
                ) {
                    Text(
                        text = homeMoney(aggregate.volumeMinor, aggregate.currency),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(ExpeysiSpacing.TinyGap))
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        targetLayout.sourceNodes.forEach { node ->
            val account = accounts[node.accountId]
            SankeyNodeLabelRow(
                account = account,
                fallbackName = stringResource(R.string.account_unavailable_title),
                color = CategoryPalette.color(account?.colorKey.orEmpty()),
                xPx = 0f,
                centerYPx = node.top + node.height / 2f,
                widthDp = labelAreaDp,
                labelHeightDp = labelHeightDp,
                labelHeightPx = labelHeightPx,
                alignEnd = true,
                selected = when (val current = selection) {
                    null -> false
                    is TransferChartSelection.Flow ->
                        current.sourceAccountId == node.accountId || current.targetAccountId == node.accountId
                    is TransferChartSelection.SourceNode -> current.accountId == node.accountId
                    is TransferChartSelection.TargetNode -> false
                },
                dimmed = selection != null &&
                    when (selection) {
                        is TransferChartSelection.SourceNode -> selection.accountId != node.accountId
                        is TransferChartSelection.TargetNode -> true
                        is TransferChartSelection.Flow ->
                            selection.sourceAccountId != node.accountId && selection.targetAccountId != node.accountId
                    },
                onClick = {
                    if (isCurrent && progress.value >= 0.999f) currentOnSourceNode(node.accountId)
                },
                modifier = labelsHiddenModifier,
            )
        }
        targetLayout.targetNodes.forEach { node ->
            val account = accounts[node.accountId]
            SankeyNodeLabelRow(
                account = account,
                fallbackName = stringResource(R.string.account_unavailable_title),
                color = CategoryPalette.color(account?.colorKey.orEmpty()),
                xPx = targetLayout.width - with(density) { labelAreaDp.toPx() },
                centerYPx = node.top + node.height / 2f,
                widthDp = labelAreaDp,
                labelHeightDp = labelHeightDp,
                labelHeightPx = labelHeightPx,
                alignEnd = false,
                selected = when (val current = selection) {
                    null -> false
                    is TransferChartSelection.Flow ->
                        current.sourceAccountId == node.accountId || current.targetAccountId == node.accountId
                    is TransferChartSelection.TargetNode -> current.accountId == node.accountId
                    is TransferChartSelection.SourceNode -> false
                },
                dimmed = selection != null &&
                    when (selection) {
                        is TransferChartSelection.TargetNode -> selection.accountId != node.accountId
                        is TransferChartSelection.SourceNode -> true
                        is TransferChartSelection.Flow ->
                            selection.sourceAccountId != node.accountId && selection.targetAccountId != node.accountId
                    },
                onClick = {
                    if (isCurrent && progress.value >= 0.999f) currentOnTargetNode(node.accountId)
                },
                modifier = labelsHiddenModifier,
            )
        }
    }
}

@Composable
private fun SankeyNodeLabelRow(
    account: AccountSummary?,
    fallbackName: String,
    color: Color,
    xPx: Float,
    centerYPx: Float,
    widthDp: Dp,
    labelHeightDp: Dp,
    labelHeightPx: Float,
    alignEnd: Boolean,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = account?.name ?: fallbackName
    Row(
        modifier = modifier
            .offset { IntOffset(xPx.toInt(), (centerYPx - labelHeightPx / 2f).toInt()) }
            .width(widthDp)
            .height(labelHeightDp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) color.copy(alpha = 0.12f) else Color.Transparent)
            .alpha(if (dimmed) 0.45f else 1f)
            .clickable(onClick = onClick)
            .padding(horizontal = ExpeysiSpacing.CompactGap)
            .semantics { contentDescription = name },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
    ) {
        if (!alignEnd) {
            Icon(
                imageVector = if (account != null) IconCatalog.icon(account.iconKey) else IconCatalog.icon(""),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(ExpeysiSpacing.CompactGap))
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (alignEnd) {
            Spacer(Modifier.width(ExpeysiSpacing.CompactGap))
            Icon(
                imageVector = if (account != null) IconCatalog.icon(account.iconKey) else IconCatalog.icon(""),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun TransferDynamicsLegend() {
    val financeColors = LocalFinanceColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.TextGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DynamicsLegendItem(financeColors.income, stringResource(R.string.transfers_credited))
        DynamicsLegendItem(MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.transfers_debited))
        DynamicsLegendItem(financeColors.fee, stringResource(R.string.transfers_fees))
    }
}

@Composable
private fun DynamicsLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(ExpeysiSpacing.CompactGap))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TransferDynamicsChart(
    chartHeight: Dp,
    buckets: List<TransferDynamicsBucket>,
    bucketSize: TransferBucketSize,
    selectedBucket: TransferDynamicsBucket?,
    onBucket: (TransferDynamicsBucket) -> Unit,
) {
    if (buckets.isEmpty()) {
        Text(
            text = stringResource(R.string.report_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.heightIn(min = chartHeight).padding(vertical = ExpeysiSpacing.ScreenBottom),
        )
        return
    }
    val financeColors = LocalFinanceColors.current
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val debitColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxAmount = max(
        buckets.maxOfOrNull { max(it.debitsMinor, it.creditsMinor) } ?: 0L,
        1L,
    )
    if (buckets.size <= 4) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (buckets.size == 1) {
                Arrangement.Center
            } else {
                Arrangement.SpaceEvenly
            },
        ) {
            buckets.forEach { bucket ->
                key(bucket.start, bucketSize, bucket.currency) {
                    TransferDynamicsBucketColumn(
                        bucket = bucket,
                        modifier = Modifier.width(64.dp).height(chartHeight),
                        maxAmount = maxAmount,
                        selected = selectedBucket?.start == bucket.start,
                        bucketSize = bucketSize,
                        incomeColor = financeColors.income,
                        debitColor = debitColor,
                        axisColor = axisColor,
                        onClick = { onBucket(bucket) },
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CompactGap),
        ) {
            buckets.forEach { bucket ->
                key(bucket.start, bucketSize, bucket.currency) {
                    TransferDynamicsBucketColumn(
                        bucket = bucket,
                        modifier = Modifier.width(56.dp).height(chartHeight),
                        maxAmount = maxAmount,
                        selected = selectedBucket?.start == bucket.start,
                        bucketSize = bucketSize,
                        incomeColor = financeColors.income,
                        debitColor = debitColor,
                        axisColor = axisColor,
                        onClick = { onBucket(bucket) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferDynamicsBucketColumn(
    bucket: TransferDynamicsBucket,
    modifier: Modifier,
    maxAmount: Long,
    selected: Boolean,
    bucketSize: TransferBucketSize,
    incomeColor: Color,
    debitColor: Color,
    axisColor: Color,
    onClick: () -> Unit,
) {
    val formatter = remember(bucketSize) {
        DateTimeFormatter.ofPattern(
            if (bucketSize == TransferBucketSize.MONTH) "MMM yy" else "d MMM",
            Locale.getDefault(),
        )
    }
    val creditShare = animateFloatAsState(
        targetValue = (bucket.creditsMinor.toFloat() / maxAmount.toFloat()).coerceIn(0f, 1f),
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHART_MS),
        label = "transferDynamicsCredits",
    )
    val debitShare = animateFloatAsState(
        targetValue = (bucket.debitsMinor.toFloat() / maxAmount.toFloat()).coerceIn(0f, 1f),
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHART_MS),
        label = "transferDynamicsDebits",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(vertical = ExpeysiSpacing.CompactGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = ExpeysiSpacing.CompactGap),
        ) {
            val centerY = size.height / 2f
            val maxBarHeight = size.height / 2f - 8.dp.toPx()
            val creditHeight = creditShare.value * maxBarHeight
            val debitHeight = debitShare.value * maxBarHeight
            val barWidth = min(size.width * 0.58f, 24.dp.toPx())
            val barLeft = (size.width - barWidth) / 2f
            drawLine(
                color = axisColor,
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = 1.dp.toPx(),
            )
            if (creditHeight > 0f) {
                drawRoundRect(
                    color = incomeColor,
                    topLeft = Offset(barLeft, centerY - creditHeight),
                    size = androidx.compose.ui.geometry.Size(barWidth, creditHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
            if (debitHeight > 0f) {
                drawRoundRect(
                    color = debitColor,
                    topLeft = Offset(barLeft, centerY),
                    size = androidx.compose.ui.geometry.Size(barWidth, debitHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        }
        Spacer(Modifier.height(ExpeysiSpacing.TinyGap))
        Text(
            text = bucket.start.format(formatter),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        Box(
            Modifier
                .height(6.dp)
                .width(6.dp)
                .background(
                    if (bucket.feesMinor > 0L) LocalFinanceColors.current.fee else Color.Transparent,
                    CircleShape,
                ),
        )
    }
}

@Composable
private fun TransferHistoryGroup(
    date: LocalDate,
    entries: List<DebtEventSummary>,
    recordsByEntryId: Map<UUID, TransferRecord>,
    catalog: BookCatalog,
    onOpen: (UUID) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val dotSeparator = stringResource(R.string.common_dot_separator)
    val dailyFees = remember(entries, recordsByEntryId) {
        val totals = mutableMapOf<String, Long>()
        entries.forEach { entry ->
            val record = recordsByEntryId[entry.id] ?: entry.toTransferRecord() ?: return@forEach
            record.feesByCurrency().forEach { (currency, fee) ->
                totals[currency] = (totals[currency] ?: 0L) + fee
            }
        }
        totals
    }
    val dayLabel = transferDayLabel(date)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = ExpeysiSpacing.ScreenHorizontal,
                    end = ExpeysiSpacing.ScreenHorizontal,
                    bottom = ExpeysiSpacing.InnerGap,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = dayLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (dailyFees.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(
                        R.string.transfers_day_fees,
                        dailyFees.entries.joinToString(dotSeparator) { (currency, fee) ->
                            homeMoney(fee, currency)
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
            }
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ExpeysiSpacing.ScreenHorizontal),
            shape = TopCardShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column {
                entries.forEachIndexed { index, entry ->
                    val record = recordsByEntryId[entry.id] ?: entry.toTransferRecord()
                    TransferHistoryItem(
                        record = record,
                        catalog = catalog,
                        onClick = { onOpen(entry.id) },
                    )
                    if (index != entries.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(
                                start = ExpeysiSpacing.ScreenHorizontal +
                                    TransferHistoryIconSize +
                                    ExpeysiSpacing.TextGap,
                            ),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferHistoryItem(
    record: TransferRecord?,
    catalog: BookCatalog,
    onClick: () -> Unit,
) {
    if (record == null) return
    val source = catalog.accounts.firstOrNull { it.id == record.sourceAccountId }
    val target = catalog.accounts.firstOrNull { it.id == record.targetAccountId }
    val sourceName = source?.name ?: stringResource(R.string.account_unavailable_title)
    val targetName = target?.name ?: stringResource(R.string.account_unavailable_title)
    val sourceColor = CategoryPalette.color(source?.colorKey.orEmpty())
    val dotSeparator = stringResource(R.string.common_dot_separator)
    val time = Instant.ofEpochMilli(record.date)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
    val feesText = record.feesByCurrency().entries.joinToString(dotSeparator) { (currency, fee) ->
        homeMoney(fee, currency)
    }
    val secondary = buildList {
        add(time)
        if (feesText.isNotBlank()) add(stringResource(R.string.transfers_fee_amount, feesText))
    }.joinToString(dotSeparator)
    val amountStyle = MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(
                horizontal = ExpeysiSpacing.ScreenHorizontal,
                vertical = ExpeysiSpacing.InnerGap,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(TransferHistoryIconSize)
                .background(sourceColor.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = IconCatalog.icon(IconCatalog.TRANSFER_KEY),
                contentDescription = null,
                tint = sourceColor,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(ExpeysiSpacing.TextGap))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.transfers_route, sourceName, targetName),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(ExpeysiSpacing.TinyGap))
            Text(
                text = secondary,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(ExpeysiSpacing.TextGap))
        Column(horizontalAlignment = Alignment.End) {
            if (!record.isCrossCurrency && record.feesByCurrency().isEmpty()) {
                Text(
                    text = homeMoney(record.debitMinor, record.sourceCurrency),
                    style = amountStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                Text(
                    text = homeMoney(-record.debitMinor, record.sourceCurrency),
                    style = amountStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(
                        R.string.operations_amount_income,
                        homeMoney(record.creditMinor, record.targetCurrency),
                    ),
                    style = amountStyle,
                    color = LocalFinanceColors.current.income,
                )
            }
        }
    }
}

@Composable
private fun transferDayLabel(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> stringResource(R.string.home_today)
        today.minusDays(1) -> stringResource(R.string.home_yesterday)
        else -> date.format(
            DateTimeFormatter.ofPattern(
                if (date.year == today.year) "d MMMM" else "d MMMM yyyy",
                Locale.getDefault(),
            ),
        )
    }
}
