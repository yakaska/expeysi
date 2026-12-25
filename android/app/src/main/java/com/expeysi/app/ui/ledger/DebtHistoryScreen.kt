package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.domain.PeriodBounds
import com.expeysi.app.ui.history.PeriodSelector
import com.expeysi.app.ui.history.rangeLabel
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** Что показывает самостоятельный экран истории: журнал событий или закрытые долги. */
internal enum class DebtHistoryMode { EVENTS, CLOSED }

private val DEBT_HISTORY_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Самостоятельная история долгов книги. Только чтение: реальные долговые
 * события и закрытые обязательства разделены переключателем, чтобы их нельзя
 * было перепутать. Период и контрагент применяются к обоим режимам, категория
 * события — только к журналу событий.
 */
@Composable
internal fun DebtHistoryScreen(
    catalog: BookCatalog,
    initialPartyId: UUID? = null,
    onBack: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    readOnly: Boolean = false,
) {
    DebtHistoryScreenContent(
        catalog = catalog,
        onBack = onBack,
        onOpenDebt = onOpenDebt,
        initialPartyId = initialPartyId,
        readOnly = readOnly,
    )
}

/**
 * Содержимое экрана истории с параметрами начального состояния. Начальные
 * значения нужны только предпросмотрам; боевой экран всегда открывает журнал
 * событий за всё время.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtHistoryScreenContent(
    catalog: BookCatalog,
    onBack: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    initialPartyId: UUID? = null,
    initialMode: DebtHistoryMode = DebtHistoryMode.EVENTS,
    initialPeriod: HistoryPeriod = HistoryPeriod.ALL,
    initialCategory: DebtHistoryCategory = DebtHistoryCategory.ALL,
    readOnly: Boolean = false,
) {
    val zone = ZoneId.systemDefault()
    val nowMillis = remember { System.currentTimeMillis() }
    val todayEpochDay = remember(nowMillis, zone) {
        Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toEpochDay()
    }
    var modeName by rememberSaveable { mutableStateOf(initialMode.name) }
    var periodName by rememberSaveable { mutableStateOf(initialPeriod.name) }
    var customStartMillis by rememberSaveable { mutableLongStateOf(0L) }
    var customEndMillis by rememberSaveable { mutableLongStateOf(0L) }
    var categoryName by rememberSaveable { mutableStateOf(initialCategory.name) }
    // UUID не храним в Bundle: состояние фильтра — строка.
    var partyIdText by rememberSaveable { mutableStateOf(initialPartyId?.toString().orEmpty()) }
    var partySheetOpen by remember { mutableStateOf(false) }

    val mode = DebtHistoryMode.entries.firstOrNull { it.name == modeName } ?: DebtHistoryMode.EVENTS
    val period = HistoryPeriod.entries.firstOrNull { it.name == periodName } ?: HistoryPeriod.ALL
    val category = DebtHistoryCategory.entries.firstOrNull { it.name == categoryName } ?: DebtHistoryCategory.ALL
    val selectedPartyId = partyIdText.takeIf { it.isNotEmpty() }?.let { value ->
        runCatching { UUID.fromString(value) }.getOrNull()
    }
    val customRange = if (customStartMillis > 0L && customEndMillis > customStartMillis) {
        DateRangeFilter(customStartMillis, customEndMillis)
    } else {
        null
    }
    // ALL без произвольного диапазона — без границ: показываем всю историю.
    val bounds: PeriodBounds? = remember(customRange, period.name, todayEpochDay, nowMillis) {
        when {
            customRange != null -> PeriodBounds(customRange.startMillis, customRange.endMillisExclusive)
            period == HistoryPeriod.ALL -> null
            else -> debtAnalyticsPeriodBounds(
                unit = period,
                anchorEpochDay = todayEpochDay,
                zone = zone,
                nowMillis = nowMillis,
            )
        }
    }
    val eventItems = remember(catalog.debtEvents, catalog.debts, catalog.parties, mode, category, selectedPartyId, bounds, zone) {
        if (mode != DebtHistoryMode.EVENTS) {
            emptyList()
        } else {
            buildDebtHistory(
                events = catalog.debtEvents,
                debts = catalog.debts,
                parties = catalog.parties,
                filter = DebtHistoryFilter(
                    category = category,
                    partyId = selectedPartyId,
                    startMillis = bounds?.startMillis,
                    endMillisExclusive = bounds?.endMillisExclusive,
                ),
                zone = zone,
            )
        }
    }
    val closedItems = remember(catalog.debts, catalog.debtEvents, catalog.parties, mode, selectedPartyId, bounds, zone) {
        if (mode != DebtHistoryMode.CLOSED) {
            emptyList()
        } else {
            buildClosedDebtHistory(
                debts = catalog.debts,
                events = catalog.debtEvents,
                parties = catalog.parties,
                filter = ClosedDebtHistoryFilter(partyId = selectedPartyId),
                zone = zone,
            ).filter { item ->
                // Период закрытых долгов — по дате последней реальной операции.
                // Без диапазона (ALL) записи без событий тоже остаются в списке.
                if (bounds == null) {
                    true
                } else {
                    val last = item.lastActivityMillis
                    last != null && last >= bounds.startMillis && last < bounds.endMillisExclusive
                }
            }
        }
    }
    val eventGroups = remember(eventItems, zone) { groupDebtHistoryByDate(eventItems, zone) }
    val closedGroups = remember(closedItems) {
        closedItems.groupBy { it.lastActivityDate }.entries.sortedWith(
            compareByDescending<Map.Entry<LocalDate?, List<ClosedDebtHistoryItem>>> { it.key ?: LocalDate.MIN },
        )
    }
    val hasFilters = if (mode == DebtHistoryMode.EVENTS) {
        category != DebtHistoryCategory.ALL || selectedPartyId != null || customRange != null ||
            period != HistoryPeriod.ALL
    } else {
        selectedPartyId != null || customRange != null || period != HistoryPeriod.ALL
    }
    val visibleCount = if (mode == DebtHistoryMode.EVENTS) eventItems.size else closedItems.size
    val selectedParty = catalog.parties.firstOrNull { it.id == selectedPartyId }
    val selectedPartyName = selectedParty?.name?.trim()?.takeIf { it.isNotEmpty() }
        ?: stringResource(R.string.party_unavailable_title)
    val partyChipLabel = if (selectedPartyId == null) {
        stringResource(R.string.debts_filter_all_counterparties)
    } else {
        selectedPartyName
    }
    val allCategoriesLabel = stringResource(R.string.history_filter_all)
    val periodLabel = when {
        customRange != null -> rangeLabel(customRange)
        period == HistoryPeriod.ALL -> stringResource(R.string.period_all)
        bounds != null -> rangeLabel(DateRangeFilter(bounds.startMillis, bounds.endMillisExclusive))
        else -> stringResource(R.string.period_all)
    }
    val resetFilters: () -> Unit = {
        partyIdText = ""
        categoryName = DebtHistoryCategory.ALL.name
        periodName = HistoryPeriod.ALL.name
        customStartMillis = 0L
        customEndMillis = 0L
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.debt_history_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "debt_history_mode") {
                DebtHistoryModeControl(mode = mode, onMode = { modeName = it.name })
            }
            item(key = "debt_history_period") {
                PeriodSelector(
                    period = period,
                    customRange = customRange,
                    onPeriodSelected = { value ->
                        periodName = value.name
                        customStartMillis = 0L
                        customEndMillis = 0L
                    },
                    onRangeSelected = { start, end ->
                        val range = DateRangeFilter.ofDays(start, end, zone)
                        customStartMillis = range.startMillis
                        customEndMillis = range.endMillisExclusive
                    },
                    label = periodLabel,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "debt_history_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FinancialFilterChip(
                        label = partyChipLabel,
                        selected = selectedPartyId != null,
                        onClick = { partySheetOpen = true },
                        trailingIcon = Icons.Filled.ArrowDropDown,
                        labelMaxWidth = 140.dp,
                    )
                    if (mode == DebtHistoryMode.EVENTS) {
                        DebtHistoryCategory.entries.forEach { value ->
                            val label = when (value) {
                                DebtHistoryCategory.ALL -> allCategoriesLabel
                                DebtHistoryCategory.REPAYMENT -> stringResource(R.string.debt_history_category_repayment)
                                DebtHistoryCategory.OFFSET -> stringResource(R.string.debt_history_category_offset)
                                DebtHistoryCategory.WRITE_OFF -> stringResource(R.string.debt_history_category_write_off)
                            }
                            FinancialFilterChip(
                                label = label,
                                selected = category == value,
                                onClick = { categoryName = value.name },
                            )
                        }
                    }
                }
            }
            if (visibleCount > 0) {
                item(key = "debt_history_count") {
                    Text(
                        text = if (mode == DebtHistoryMode.EVENTS) {
                            pluralStringResource(
                                R.plurals.debt_history_events_count,
                                visibleCount,
                                visibleCount,
                            )
                        } else {
                            pluralStringResource(R.plurals.debts_debt_count, visibleCount, visibleCount)
                        },
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            when (mode) {
                DebtHistoryMode.EVENTS -> {
                    if (eventGroups.isEmpty()) {
                        item(key = "debt_history_empty") {
                            DebtHistoryEmptyState(
                                message = stringResource(
                                    if (hasFilters) R.string.history_search_empty else R.string.debt_history_empty,
                                ),
                                onReset = if (hasFilters) resetFilters else null,
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = eventGroups,
                            key = { _, group -> "debt_history_day_${group.date.toEpochDay()}" },
                            contentType = { _, _ -> "debt_history_event_day" },
                        ) { _, group ->
                            DebtHistoryDateGroupCard(date = group.date, items = group.items)
                        }
                    }
                }
                DebtHistoryMode.CLOSED -> {
                    if (closedGroups.isEmpty()) {
                        item(key = "debt_history_closed_empty") {
                            DebtHistoryEmptyState(
                                message = stringResource(
                                    if (hasFilters) {
                                        R.string.history_search_empty
                                    } else {
                                        R.string.debt_history_closed_empty
                                    },
                                ),
                                onReset = if (hasFilters) resetFilters else null,
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = closedGroups,
                            key = { _, group -> "debt_history_closed_${group.key?.toEpochDay() ?: "unknown"}" },
                            contentType = { _, _ -> "debt_history_closed_day" },
                        ) { _, group ->
                            ClosedDebtHistoryDayGroup(
                                date = group.key,
                                items = group.value,
                                onOpenDebt = onOpenDebt,
                                readOnly = readOnly,
                            )
                        }
                    }
                }
            }
        }
    }

    if (partySheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { partySheetOpen = false },
            sheetState = sheetState,
        ) {
            DebtHistoryPartySheetContent(
                parties = catalog.parties,
                selectedPartyId = selectedPartyId,
                onSelect = { id ->
                    partyIdText = id?.toString().orEmpty()
                    partySheetOpen = false
                },
            )
        }
    }
}

/** Два чётко подписанных режима истории: закрытые долги и журнал событий. */
@Composable
private fun DebtHistoryModeControl(
    mode: DebtHistoryMode,
    onMode: (DebtHistoryMode) -> Unit,
) {
    val modes = DebtHistoryMode.entries
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        modes.forEach { value ->
            AnalysisTypePill(
                label = stringResource(
                    when (value) {
                        DebtHistoryMode.EVENTS -> R.string.debt_history_mode_events
                        DebtHistoryMode.CLOSED -> R.string.debt_history_mode_closed
                    },
                ),
                selected = mode == value,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                onClick = { onMode(value) },
                ensureTouchTarget = true,
            )
        }
    }
}

/** Шторка выбора контрагента: «Все контрагенты» и справочник книги. */
@Composable
private fun DebtHistoryPartySheetContent(
    parties: List<PartySummary>,
    selectedPartyId: UUID?,
    onSelect: (UUID?) -> Unit,
) {
    val sortedParties = remember(parties) {
        parties.sortedWith(compareBy<PartySummary> { it.name.lowercase(Locale.ROOT) }.thenBy { it.id.toString() })
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.debts_filter_counterparty),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        DebtHistoryPartyChoiceRow(
            label = stringResource(R.string.debts_filter_all_counterparties),
            selected = selectedPartyId == null,
            onClick = { onSelect(null) },
        )
        sortedParties.forEach { party ->
            val name = party.name.trim().takeIf { it.isNotEmpty() } ?: stringResource(R.string.party_unavailable_title)
            DebtHistoryPartyChoiceRow(
                label = name,
                selected = selectedPartyId == party.id,
                onClick = { onSelect(party.id) },
            )
        }
    }
}

@Composable
private fun DebtHistoryPartyChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                text = label,
                    color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            RadioButton(selected = selected, onClick = null)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick),
    )
}

@Composable
private fun DebtHistoryEmptyState(
    message: String,
    onReset: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        if (onReset != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onReset) {
                Text(stringResource(R.string.history_filter_reset))
            }
        }
    }
}

/** Локализованный заголовок дня: «Сегодня», «Вчера» или «12 декабря [2025]». */
@Composable
internal fun debtHistoryDayLabel(
    date: LocalDate,
    locale: Locale = Locale.getDefault(),
): String {
    val today = remember { LocalDate.now() }
    return when (date) {
        today -> stringResource(R.string.home_today)
        today.minusDays(1) -> stringResource(R.string.home_yesterday)
        else -> date.format(
            DateTimeFormatter.ofPattern(
                if (date.year == today.year) "d MMMM" else "d MMMM yyyy",
                locale,
            ),
        )
    }
}

/**
 * Карточка событий одного дня: заголовок даты и скруглённый контейнер с
 * реальными долговыми событиями. Переиспользуется на экране контрагента.
 */
@Composable
internal fun DebtHistoryDateGroupCard(
    date: LocalDate,
    items: List<DebtHistoryItem>,
    modifier: Modifier = Modifier,
    locale: Locale = Locale.getDefault(),
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = debtHistoryDayLabel(date = date, locale = locale),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            items.forEachIndexed { index, item ->
                DebtHistoryEventRow(item = item, locale = locale)
                if (index != items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DebtHistoryBadge(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * Одно реальное долговое событие: вид, участники и время, суммы по каждой
 * валюте отдельными строками. Никаких синтетических строк и сумм разных валют.
 */
@Composable
internal fun DebtHistoryEventRow(
    item: DebtHistoryItem,
    modifier: Modifier = Modifier,
    locale: Locale = Locale.getDefault(),
) {
    val financeColors = LocalFinanceColors.current
    val kindColor = when (item.kind) {
        DebtHistoryEventKind.REPAYMENT -> financeColors.income
        DebtHistoryEventKind.OFFSET -> MaterialTheme.colorScheme.primary
        DebtHistoryEventKind.WRITE_OFF -> financeColors.expense
        DebtHistoryEventKind.CREATION -> MaterialTheme.colorScheme.primary
        DebtHistoryEventKind.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = when (item.kind) {
        DebtHistoryEventKind.CREATION -> Icons.Filled.Add
        DebtHistoryEventKind.REPAYMENT -> Icons.Filled.ArrowDownward
        DebtHistoryEventKind.OFFSET -> Icons.Filled.SwapHoriz
        DebtHistoryEventKind.WRITE_OFF -> Icons.Filled.Block
        DebtHistoryEventKind.OTHER -> Icons.Filled.History
    }
    val listSeparator = stringResource(R.string.common_list_separator)
    val dotSeparator = stringResource(R.string.common_dot_separator)
    val subtitle = buildList {
        val names = item.partyNames.joinToString(listSeparator)
        if (names.isNotBlank()) add(names)
        add(item.time.format(DEBT_HISTORY_TIME_FORMATTER))
        val note = item.note.trim()
        if (note.isNotEmpty()) add(note)
    }.joinToString(dotSeparator)

    val windowWidth = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val stacked = windowWidth < 360.dp || LocalDensity.current.fontScale > 1.15f
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 60.dp)
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .semantics(mergeDescendants = true) {}
    val eventContent: @Composable (Modifier) -> Unit = { contentModifier ->
        Column(modifier = contentModifier) {
            Text(
                text = debtEventTypeLabel(item.type),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val amountsContent: @Composable (Modifier) -> Unit = { amountsModifier ->
        Column(modifier = amountsModifier, horizontalAlignment = Alignment.End) {
            item.totalAmountsByCurrency.forEach { amount ->
                FinanceAutoSizeMoneyText(
                    text = homeMoney(amount.amountMinor, amount.currency),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 15.sp,
                    minFontSize = 8.sp,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
    if (stacked) {
        Column(modifier = modifier.then(rowModifier)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DebtHistoryBadge(icon = icon, tint = kindColor)
                Spacer(Modifier.width(10.dp))
                eventContent(Modifier.weight(1f))
            }
            Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
            amountsContent(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = modifier.then(rowModifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DebtHistoryBadge(icon = icon, tint = kindColor)
            Spacer(Modifier.width(10.dp))
            eventContent(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            amountsContent(Modifier.weight(0.55f))
        }
    }
}

/** Карточка закрытых обязательств одного дня последней реальной активности. */
@Composable
private fun ClosedDebtHistoryDayGroup(
    date: LocalDate?,
    items: List<ClosedDebtHistoryItem>,
    onOpenDebt: (UUID) -> Unit,
    readOnly: Boolean,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (date != null) {
                debtHistoryDayLabel(date = date)
            } else {
                stringResource(R.string.debt_history_unknown_date)
            },
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            items.forEachIndexed { index, item ->
                ClosedDebtHistoryRow(
                    item = item,
                    enabled = !readOnly,
                    onClick = { onOpenDebt(item.debt.id) },
                )
                if (index != items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

/**
 * Закрытый долг: факт закрытия, контрагент, валюта и название. Исходная сумма
 * показывается только если она реально восстановлена из события открытия;
 * нулевая заглушка вместо отсутствующей суммы не рисуется.
 */
@Composable
private fun ClosedDebtHistoryRow(
    item: ClosedDebtHistoryItem,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val dotSeparator = stringResource(R.string.common_dot_separator)
    val meta = buildList {
        item.partyName?.let { add(it) }
        add(item.currency)
        item.debt.title.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
    }.joinToString(dotSeparator)
    val windowWidth = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val stacked = windowWidth < 360.dp || LocalDensity.current.fontScale > 1.15f
    val originalText = item.originalAmountMinor?.let { originalMinor ->
        stringResource(
            R.string.debt_history_original_amount,
            homeMoney(originalMinor, item.currency),
        )
    }
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 10.dp)
    val content: @Composable (Modifier) -> Unit = { contentModifier ->
        Column(modifier = contentModifier) {
            Text(
                text = stringResource(R.string.debt_history_closed_item_title),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            item.lastActivityDate?.let { lastDate ->
                Text(
                    text = stringResource(R.string.debt_history_last_activity, formatOperationDate(lastDate)),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    if (stacked) {
        Column(modifier = Modifier.then(rowModifier)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DebtHistoryBadge(icon = Icons.Filled.Check, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                content(Modifier.weight(1f))
            }
            if (originalText != null) {
                Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                FinanceAutoSizeMoneyText(
                    text = originalText,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 15.sp,
                    minFontSize = 8.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                    lineHeightRatio = 22f / 15f,
                )
            }
        }
    } else {
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DebtHistoryBadge(icon = Icons.Filled.Check, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            content(Modifier.weight(1f))
            if (originalText != null) {
                Spacer(Modifier.width(8.dp))
                FinanceAutoSizeMoneyText(
                    text = originalText,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 15.sp,
                    minFontSize = 8.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.7f),
                    lineHeightRatio = 22f / 15f,
                )
            }
        }
    }
}
