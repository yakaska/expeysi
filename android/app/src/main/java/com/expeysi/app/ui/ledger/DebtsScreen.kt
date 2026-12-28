package com.expeysi.app.ui.ledger

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.RuDates
import com.expeysi.app.ui.motion.AnimatedFinancialAmount
import com.expeysi.app.ui.motion.motionAnimateItem
import com.expeysi.app.ui.motion.rememberMotionItemsReady
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.LedgerMoney
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Место под chevron, чтобы суммы с ним и без него заканчивались на одной вертикали. */
private val TrailingChevronSlot = 22.dp

/**
 * Содержимое главного экрана «Долги» без верхней панели, меню и FAB —
 * их даёт родитель. Один вертикальный LazyColumn: глобальная сводка, быстрые
 * действия, фильтры, сгруппированный список и переход к истории закрытых
 * долгов. Все суммы, доступность действий и варианты зачёта считает
 * [buildDebtDashboard]; UI только форматирует и рисует.
 */
@Composable
internal fun DebtsScreen(
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    preferredCurrency: String?,
    busy: Boolean,
    readOnly: Boolean,
    onOpenCounterparty: (UUID) -> Unit,
    onRepayDebt: (UUID) -> Unit,
    onOpenGeneralOffset: () -> Unit,
    onOpenDebtHistory: () -> Unit,
    onConfirmOffset: (firstDebtId: UUID, firstAmount: LedgerMoney, secondDebtId: UUID, secondAmount: LedgerMoney, onSuccess: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    // Фильтр списка храним примитивами: data class не переживает back stack
    // сам по себе, а возврат с карточки не должен терять выбранные фильтры.
    var directionName by rememberSaveable { mutableStateOf(DebtDirectionFilter.ALL.name) }
    var filterCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    var filterCounterpartyId by rememberSaveable { mutableStateOf<String?>(null) }
    var filterMutualOnly by rememberSaveable { mutableStateOf(false) }
    var filterOverdueOnly by rememberSaveable { mutableStateOf(false) }
    var queryText by rememberSaveable { mutableStateOf("") }
    val filter = remember(
        directionName,
        filterCurrency,
        filterCounterpartyId,
        filterMutualOnly,
        filterOverdueOnly,
        queryText,
    ) {
        DebtListFilter(
            direction = DebtDirectionFilter.entries.firstOrNull { it.name == directionName }
                ?: DebtDirectionFilter.ALL,
            currency = filterCurrency,
            counterpartyId = filterCounterpartyId?.let { raw ->
                runCatching { UUID.fromString(raw) }.getOrNull()
            },
            mutualOnly = filterMutualOnly,
            overdueOnly = filterOverdueOnly,
            query = queryText,
        )
    }

    fun applyFilter(next: DebtListFilter) {
        directionName = next.direction.name
        filterCurrency = next.currency
        filterCounterpartyId = next.counterpartyId?.toString()
        filterMutualOnly = next.mutualOnly
        filterOverdueOnly = next.overdueOnly
        queryText = next.query
    }

    // Меняем набор строк в момент, когда предыдущие результаты уже погасли.
    var shownDirection by remember { mutableStateOf(filter.direction) }
    val resultsAlpha = remember { Animatable(1f) }
    LaunchedEffect(filter.direction) {
        if (shownDirection != filter.direction) {
            resultsAlpha.animateTo(0f, ExpeysiMotion.exit(90))
            shownDirection = filter.direction
        }
        if (resultsAlpha.value < 1f) {
            resultsAlpha.animateTo(1f, ExpeysiMotion.enter(ExpeysiMotion.FADE_THROUGH_MS - 90))
        }
    }
    val shownFilter = filter.copy(direction = shownDirection)
    val resultsMotion = Modifier.graphicsLayer { alpha = resultsAlpha.value }
    // Сводка всегда глобальная и не зависит от фильтра списка.
    val dashboard = remember(debts, parties, preferredCurrency, shownFilter) {
        buildDebtDashboard(
            debts = debts,
            parties = parties,
            preferredCurrency = preferredCurrency,
            filter = shownFilter,
            zone = ZoneId.systemDefault(),
        )
    }
    val openDebts = remember(debts) { debts.filter { it.isActiveDebt() } }
    val counterpartyOptions = remember(openDebts, parties) {
        val activePartyIds = openDebts.asSequence().map { it.partyId }.toSet()
        parties.sortedWith(
            compareBy<PartySummary> { if (it.id in activePartyIds) 0 else 1 }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.id.toString() },
        )
    }

    // Выбранная валюта сводки — только локальное состояние карточки; на
    // фильтр списка она не влияет. Пока пользователь не выбрал вручную,
    // действует preferredCurrency/dashboard.primaryCurrency.
    var chosenCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    val summaryCurrency = chosenCurrency?.takeIf { it in dashboard.availableCurrencies }
        ?: dashboard.primaryCurrency

    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var pendingSearchFocus by remember { mutableStateOf(false) }
    var filterSheetVisible by remember { mutableStateOf(false) }
    var currencySheetVisible by remember { mutableStateOf(false) }
    var selectionDirection by remember { mutableStateOf<DebtSide?>(null) }
    var offsetOptionsVisible by remember { mutableStateOf(false) }
    var activeOffsetOption by remember { mutableStateOf<DebtOffsetOption?>(null) }
    // Ошибка из ViewModel приходит после закрытия busy. Лист — отдельное окно,
    // поэтому закрываем его, чтобы snackbar родителя не остался под ним, а
    // повторное подтверждение не застряло в состоянии отправки.
    LaunchedEffect(errorText) {
        if (errorText != null) {
            offsetOptionsVisible = false
            activeOffsetOption = null
        }
    }

    fun resetFilters() {
        applyFilter(DebtListFilter())
        searchVisible = false
        pendingSearchFocus = false
    }

    fun toggleSearch() {
        if (searchVisible) {
            searchVisible = false
            pendingSearchFocus = false
            if (queryText.isNotEmpty()) applyFilter(filter.copy(query = ""))
        } else {
            searchVisible = true
            pendingSearchFocus = true
        }
    }

    fun selectDirection(next: DebtDirectionFilter) {
        // «Взаимные» требуют обеих сторон в секции, поэтому с одним
        // направлением несовместимы: при выборе направления снимаем mutualOnly.
        applyFilter(
            if (next == DebtDirectionFilter.ALL) {
                filter.copy(direction = next)
            } else {
                filter.copy(direction = next, mutualOnly = false)
            },
        )
    }

    fun quickRepay(direction: DebtSide) {
        val matching = openDebts.filter { it.currentSide == direction }
        if (matching.size == 1) {
            onRepayDebt(matching.single().id)
        } else {
            selectionDirection = direction
        }
    }

    val receiveLabel = stringResource(R.string.debts_action_receive)
    val returnLabel = stringResource(R.string.debts_action_return)
    val allLabel = stringResource(R.string.history_filter_all)
    val receivableLabel = stringResource(R.string.debt_direction_receivable)
    val payableLabel = stringResource(R.string.debt_direction_payable)
    val mutualFilterLabel = stringResource(R.string.debts_filter_mutual)
    val overdueFilterLabel = stringResource(R.string.debts_filter_overdue)
    val partyFallbackLabel = stringResource(R.string.debt_party_label)

    val extraFilterChips: List<Pair<String, () -> Unit>> = buildList {
        filterCurrency?.let { code ->
            add(code to { applyFilter(filter.copy(currency = null)) })
        }
        filterCounterpartyId?.let { id ->
            val name = parties.firstOrNull { it.id.toString() == id }?.name?.trim().orEmpty()
            add((name.ifEmpty { partyFallbackLabel }) to { applyFilter(filter.copy(counterpartyId = null)) })
        }
        if (filterMutualOnly) {
            add(mutualFilterLabel to { applyFilter(filter.copy(mutualOnly = false)) })
        }
        if (filterOverdueOnly) {
            add(overdueFilterLabel to { applyFilter(filter.copy(overdueOnly = false)) })
        }
    }
    val itemsReady = rememberMotionItemsReady(
        contextKey = Triple(listState, shownFilter, debts.isEmpty()),
        ready = debts.isNotEmpty(),
    )

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = ledgerListPadding(bottom = 128.dp),
    ) {
        item(key = "debt_summary") {
            DebtSummaryCard(
                balances = dashboard.balances,
                hasActiveDebts = dashboard.hasActiveDebts,
                availableCurrencies = dashboard.availableCurrencies,
                selectedCurrency = summaryCurrency,
                preferredCurrency = preferredCurrency,
                onSelectCurrency = { code -> chosenCurrency = code },
                onOpenCurrencySheet = { currencySheetVisible = true },
            )
        }
        item(key = "debt_quick_actions") {
            QuickActionRow(modifier = Modifier.padding(top = ExpeysiSpacing.BlockGap)) {
                QuickActionItem(
                    label = receiveLabel,
                    icon = Icons.Filled.SouthWest,
                    enabled = dashboard.actions.canReceive && !readOnly && !busy,
                    onClick = { quickRepay(DebtSide.RECEIVABLE) },
                )
                QuickActionItem(
                    label = returnLabel,
                    icon = Icons.Filled.NorthEast,
                    enabled = dashboard.actions.canReturn && !readOnly && !busy,
                    onClick = { quickRepay(DebtSide.PAYABLE) },
                )
                QuickActionItem(
                    label = stringResource(R.string.debt_event_offset),
                    icon = Icons.Filled.SwapHoriz,
                    enabled = dashboard.actions.canOffset && !readOnly && !busy,
                    onClick = { offsetOptionsVisible = true },
                )
            }
        }
        if (dashboard.hasActiveDebts) {
            item(key = "debt_list_header") {
                DebtsListHeader(
                    title = stringResource(R.string.debts_active_title),
                    searchVisible = searchVisible,
                    hasActiveExtraFilters = extraFilterChips.isNotEmpty(),
                    pendingSearchFocus = pendingSearchFocus,
                    onSearchFocusHandled = { pendingSearchFocus = false },
                    onToggleSearch = { toggleSearch() },
                    onOpenFilters = { filterSheetVisible = true },
                    query = queryText,
                    onQueryChange = { value -> applyFilter(filter.copy(query = value)) },
                    searchPlaceholder = stringResource(R.string.common_search),
                    modifier = Modifier.padding(top = ExpeysiSpacing.InnerGap),
                )
            }
            item(key = "debt_list_filters") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = if (searchVisible) ExpeysiSpacing.InnerGap else 0.dp,
                            bottom = ExpeysiSpacing.CompactGap,
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FinancialFilterChip(
                            label = allLabel,
                            animateSelection = true,
                            selected = filter.direction == DebtDirectionFilter.ALL,
                            onClick = { selectDirection(DebtDirectionFilter.ALL) },
                        )
                        FinancialFilterChip(
                            label = receivableLabel,
                            animateSelection = true,
                            selected = filter.direction == DebtDirectionFilter.RECEIVABLE,
                            onClick = { selectDirection(DebtDirectionFilter.RECEIVABLE) },
                        )
                        FinancialFilterChip(
                            label = payableLabel,
                            animateSelection = true,
                            selected = filter.direction == DebtDirectionFilter.PAYABLE,
                            onClick = { selectDirection(DebtDirectionFilter.PAYABLE) },
                        )
                    }
                    if (extraFilterChips.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            extraFilterChips.forEach { (label, remove) ->
                                RemovableFilterChip(label = label, onRemove = remove)
                            }
                        }
                    }
                }
            }
            if (dashboard.groups.isEmpty()) {
                item(key = "debt_list_filtered_empty") {
                    androidx.compose.foundation.layout.Box(resultsMotion) {
                        FilteredDebtsEmptyState(onReset = { resetFilters() })
                    }
                }
            } else {
                itemsIndexed(
                    items = dashboard.groups,
                    key = { _, group -> "debt_group_${group.partyId}" },
                    contentType = { _, _ -> "debt_group" },
                ) { index, group ->
                    DebtCounterpartyGroupCard(
                        group = group,
                        offsetOptions = dashboard.offsetOptions,
                        readOnly = readOnly,
                        busy = busy,
                        onOpenCounterparty = onOpenCounterparty,
                        onOffset = { option -> activeOffsetOption = option },
                        modifier = (
                            if (index == 0) {
                                Modifier
                            } else {
                                Modifier.padding(top = ExpeysiSpacing.CardGroupGap)
                            }
                            ).then(motionAnimateItem(itemsReady)).then(resultsMotion),
                    )
                }
            }
        } else {
            item(key = "debt_list_empty") { DebtsEmptyState() }
        }
        item(key = "debt_history_navigation") {
            DebtHistoryNavigation(
                onClick = onOpenDebtHistory,
                modifier = resultsMotion.padding(top = ExpeysiSpacing.BlockGap),
            )
        }
    }

    if (filterSheetVisible) {
        DebtFiltersSheet(
            filter = filter,
            availableCurrencies = dashboard.availableCurrencies,
            counterparties = counterpartyOptions,
            onFilterChange = { next -> applyFilter(next) },
            onDismiss = { filterSheetVisible = false },
        )
    }
    if (currencySheetVisible) {
        DebtCurrencySheet(
            balances = dashboard.balances,
            selectedCurrency = summaryCurrency,
            onSelect = { code ->
                chosenCurrency = code
                currencySheetVisible = false
            },
            onDismiss = { currencySheetVisible = false },
        )
    }
    selectionDirection?.let { direction ->
        DebtSelectionSheet(
            direction = direction,
            debts = openDebts,
            parties = parties,
            onSelect = { debtId ->
                selectionDirection = null
                onRepayDebt(debtId)
            },
            onDismiss = { selectionDirection = null },
        )
    }
    if (offsetOptionsVisible) {
        DebtOffsetOptionsSheet(
            options = dashboard.offsetOptions,
            onSelect = { option ->
                offsetOptionsVisible = false
                activeOffsetOption = option
            },
            onOpenGeneralOffset = {
                offsetOptionsVisible = false
                onOpenGeneralOffset()
            },
            onDismiss = { offsetOptionsVisible = false },
        )
    }
    activeOffsetOption?.let { option ->
        DebtOffsetSheet(
            option = option,
            busy = busy,
            onConfirmOffset = onConfirmOffset,
            onDismiss = { activeOffsetOption = null },
        )
    }
}

/** Глобальная сводка по долгам: остаток в выбранной валюте, полоса и две стороны. */
@Composable
internal fun DebtSummaryCard(
    balances: List<DebtCurrencyBalance>,
    hasActiveDebts: Boolean,
    availableCurrencies: List<String>,
    selectedCurrency: String?,
    preferredCurrency: String?,
    onSelectCurrency: (String) -> Unit,
    onOpenCurrencySheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val financeColors = LocalFinanceColors.current
    val incomeAccent = financeColors.income.copy(alpha = 0.82f)
    val expenseAccent = financeColors.expense.copy(alpha = 0.82f)
    val selected = balances.firstOrNull { it.currency == selectedCurrency } ?: balances.firstOrNull()
    val netMinor = selected?.netMinor ?: 0L
    val displayCurrency = selected?.currency ?: preferredCurrency
    val netText = if (displayCurrency != null) {
        signedHomeMoney(netMinor, displayCurrency)
    } else {
        stringResource(R.string.debts_summary_zero_value)
    }
    val explanation = stringResource(
        when {
            !hasActiveDebts -> R.string.debts_summary_no_debts
            netMinor > 0L -> R.string.debts_summary_positive
            netMinor < 0L -> R.string.debts_summary_negative
            else -> R.string.debts_summary_balanced
        },
    )
    val receivableMinor = selected?.receivableMinor ?: 0L
    val payableMinor = selected?.payableMinor ?: 0L
    val currency = selected?.currency

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(
                start = ExpeysiSpacing.CardPadding,
                top = ExpeysiSpacing.CardPadding,
                end = ExpeysiSpacing.CardPadding,
                // 48dp touch-target строки валют уже даёт нижний воздух тексту.
                bottom = ExpeysiSpacing.InnerGap,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.debts_balance_title),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (availableCurrencies.size > 1 && selected != null) {
                ReportCurrencyChip(
                    currency = selected.currency,
                    currencies = availableCurrencies,
                    onCurrency = onSelectCurrency,
                )
            }
        }
        Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
        AnimatedFinancialAmount(text = netText) { value ->
            FinanceAutoSizeMoneyText(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 34.sp,
                minFontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeightRatio = 40f / 34f,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        Text(
            text = explanation,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
        SegmentedAmountIndicator(
            leadingFraction = selected?.receivableRatio ?: 0f,
            trailingFraction = selected?.payableRatio ?: 0f,
            leadingColor = incomeAccent,
            trailingColor = expenseAccent,
            height = 6.dp,
            minTrailingWidth = 0.dp,
            gap = 0.dp,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentDescription = if (selected != null) {
                stringResource(
                    R.string.debts_balance_bar_cd,
                    homeMoney(receivableMinor, selected.currency),
                    homeMoney(payableMinor, selected.currency),
                )
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (hasActiveDebts && selected != null) {
            Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SouthWest,
                            contentDescription = null,
                            tint = incomeAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.debt_direction_receivable),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            letterSpacing = 0.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
                    AnimatedFinancialAmount(text = homeMoney(receivableMinor, selected.currency)) { value ->
                        FinanceAutoSizeMoneyText(
                            text = value,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxFontSize = 21.sp,
                            minFontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeightRatio = 28f / 21f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = TrailingChevronSlot),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NorthEast,
                            contentDescription = null,
                            tint = expenseAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.debt_direction_payable),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            letterSpacing = 0.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
                    AnimatedFinancialAmount(text = homeMoney(payableMinor, selected.currency)) { value ->
                        FinanceAutoSizeMoneyText(
                            text = value,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxFontSize = 21.sp,
                            minFontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeightRatio = 28f / 21f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            if (availableCurrencies.size > 1) {
                val others = availableCurrencies.filter { it != selected.currency }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(ExpeysiSpacing.BlockGap))
                    HorizontalDivider(
                        modifier = Modifier
                            .fillMaxWidth(),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClick = onOpenCurrencySheet),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.debts_other_currencies),
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (others.size == 1) {
                                val other = balances.firstOrNull { it.currency == others.first() }
                                if (other != null) {
                                    Text(
                                        text = signedHomeMoney(other.netMinor, other.currency),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        style = tnumTextStyle(),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            } else {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.debts_other_currencies_count,
                                        others.size,
                                        others.size,
                                    ),
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    letterSpacing = 0.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Заголовок списка с иконками поиска и дополнительных фильтров. */
@Composable
private fun DebtsListHeader(
    title: String,
    searchVisible: Boolean,
    hasActiveExtraFilters: Boolean,
    pendingSearchFocus: Boolean,
    onSearchFocusHandled: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenFilters: () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    searchPlaceholder: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggleSearch) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(
                        if (searchVisible) R.string.debts_search_hide_cd else R.string.common_search,
                    ),
                    tint = if (searchVisible) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            IconButton(onClick = onOpenFilters) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = stringResource(R.string.debts_filters_cd),
                    tint = if (hasActiveExtraFilters) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        if (searchVisible) {
            FinancialSearchField(
                query = query,
                onQueryChange = onQueryChange,
                placeholder = searchPlaceholder,
                modifier = Modifier.padding(top = 4.dp),
                requestFocus = pendingSearchFocus,
                onFocusRequested = onSearchFocusHandled,
            )
        }
    }
}

/** Карточка одного контрагента: валю́ты не складываются между собой. */
@Composable
internal fun DebtCounterpartyGroupCard(
    group: DebtPartyGroup,
    offsetOptions: List<DebtOffsetOption>,
    readOnly: Boolean,
    busy: Boolean,
    onOpenCounterparty: (UUID) -> Unit,
    onOffset: (DebtOffsetOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val singleSection = group.currencySections.singleOrNull()
    val windowWidth = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val fontScale = LocalDensity.current.fontScale
    // В узкой ширине и при крупном шрифте сумма в шапке съедает имя.
    // Тогда она переносится в валютную секцию; на обычной ширине простая
    // односторонняя карточка остаётся максимально компактной.
    val showHeaderAmount = singleSection != null &&
        !singleSection.mutual &&
        windowWidth >= 393.dp &&
        fontScale <= 1.15f
    val headerSection = singleSection?.takeIf { showHeaderAmount }
    val headerNet = headerSection?.netMinor ?: 0L
    val locale = remember { Locale.getDefault() }
    val optionsByKey = remember(offsetOptions) {
        offsetOptions.associateBy { it.partyId to it.currency }
    }
    val fallbackParty = stringResource(R.string.debt_party_label)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(ExpeysiSpacing.CardPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { onOpenCounterparty(group.partyId) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CounterpartyAvatar(
                name = group.partyName.orEmpty(),
                type = group.partyType,
                size = 42.dp,
                seed = group.partyId,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.partyName ?: fallbackParty,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (singleSection == null) {
                        multiCurrencySubtitle(group)
                    } else if (singleSection.mutual) {
                        stringResource(R.string.counterparties_status_mutual)
                    } else {
                        singleDirectionSubtitle(singleSection)
                    },
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (headerSection != null) {
                FinanceAutoSizeMoneyText(
                    text = signedHomeMoney(headerNet, headerSection.currency),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 16.sp,
                    minFontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    maxWidth = 124.dp,
                    lineHeightRatio = 22f / 16f,
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }

        if (singleSection != null) {
            if (singleSection.mutual) {
                SectionNetHeader(
                    section = singleSection,
                    modifier = Modifier.padding(top = ExpeysiSpacing.BlockGap),
                )
                Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                MutualSectionBlock(
                    section = singleSection,
                    option = optionsByKey[group.partyId to singleSection.currency],
                    readOnly = readOnly,
                    busy = busy,
                    onOffset = onOffset,
                )
            } else {
                if (!showHeaderAmount) {
                    SectionNetHeader(
                        section = singleSection,
                        modifier = Modifier.padding(top = ExpeysiSpacing.BlockGap),
                    )
                }
                val overdue = remember(singleSection.debts) { debtOverdueSummary(singleSection.debts) }
                if (overdue.count > 0) {
                    DebtOverdueIndicator(
                        summary = overdue,
                        locale = locale,
                        modifier = Modifier.padding(top = ExpeysiSpacing.CardGroupGap),
                    )
                }
            }
        } else {
            group.currencySections.forEachIndexed { index, section ->
                if (index == 0) {
                    Spacer(Modifier.height(ExpeysiSpacing.BlockGap))
                } else {
                    HorizontalDivider(
                        modifier = Modifier.padding(
                            top = ExpeysiSpacing.InnerGap,
                            bottom = ExpeysiSpacing.CardGroupGap,
                        ),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                if (section.mutual) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SectionNetHeader(section = section)
                        Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                        MutualSectionBlock(
                            section = section,
                            option = optionsByKey[group.partyId to section.currency],
                            readOnly = readOnly,
                            busy = busy,
                            onOffset = onOffset,
                        )
                    }
                } else {
                    MultiCurrencySectionRow(
                        section = section,
                        onClick = { onOpenCounterparty(group.partyId) },
                    )
                }
            }
        }
    }
}

/** Строка «RUB · Чистый баланс — сумма»: валюта слева, сумма по общей правой линии. */
@Composable
private fun SectionNetHeader(
    section: DebtCurrencySection,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(
                R.string.common_day_header_total,
                section.currency,
                stringResource(R.string.debt_analytics_net_balance),
            ),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        FinanceAutoSizeMoneyText(
            text = signedHomeMoney(section.netMinor, section.currency),
            color = MaterialTheme.colorScheme.onSurface,
            maxFontSize = 16.sp,
            minFontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.9f),
            lineHeightRatio = 22f / 16f,
        )
        Spacer(Modifier.width(TrailingChevronSlot))
    }
}

@Composable
private fun multiCurrencySubtitle(group: DebtPartyGroup): String {
    val currencies = group.currencySections.size
    val debts = group.debtCount
    return stringResource(
        R.string.common_day_header_total,
        pluralStringResource(R.plurals.debts_currency_count, currencies, currencies),
        pluralStringResource(R.plurals.debts_debt_count, debts, debts),
    )
}

@Composable
private fun singleDirectionSubtitle(section: DebtCurrencySection): String {
    val separator = stringResource(R.string.common_dot_separator)
    val parts = buildList {
        add(
            stringResource(
                if (section.receivableMinor > 0L) {
                    R.string.debt_direction_receivable
                } else {
                    R.string.debt_direction_payable
                },
            ),
        )
        if (section.debtCount > 1) {
            add(pluralStringResource(R.plurals.debts_debt_count, section.debtCount, section.debtCount))
        }
        sectionDueLabel(section)?.let { add(it) }
    }
    return parts.joinToString(separator)
}

/** Ближайший будущий срок возврата; просрочка показывается отдельной строкой. */
@Composable
private fun sectionDueLabel(section: DebtCurrencySection): String? {
    if (section.overdue) return null
    val due = remember(section.debts) {
        section.debts.asSequence().mapNotNull { debtDueDate(it) }.minOrNull()
    } ?: return null
    return stringResource(
        R.string.counterparty_debt_until,
        RuDates.dayMonthShort(due, Locale.getDefault()),
    )
}

/** Строка секции другой валюты без взаимности: код, направление/срок и сумма. */
@Composable
private fun MultiCurrencySectionRow(
    section: DebtCurrencySection,
    onClick: () -> Unit,
) {
    val overdue = remember(section.debts) { debtOverdueSummary(section.debts) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = section.currency,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = singleDirectionSubtitle(section),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (overdue.count > 0) {
                DebtOverdueIndicator(
                    summary = overdue,
                    modifier = Modifier.padding(top = ExpeysiSpacing.CardGroupGap),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        FinanceAutoSizeMoneyText(
            text = signedHomeMoney(section.netMinor, section.currency),
            color = MaterialTheme.colorScheme.onSurface,
            maxFontSize = 16.sp,
            minFontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.85f),
            lineHeightRatio = 22f / 16f,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Взаимная секция: обе стороны видимы, зачёт — только в пределах maxOffset. */
@Composable
private fun MutualSectionBlock(
    section: DebtCurrencySection,
    option: DebtOffsetOption?,
    readOnly: Boolean,
    busy: Boolean,
    onOffset: (DebtOffsetOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val financeColors = LocalFinanceColors.current
    val overdue = remember(section.debts) { debtOverdueSummary(section.debts) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
    ) {
        DebtSectionAmountRow(
            label = stringResource(R.string.debt_direction_receivable),
            amountText = homeMoney(section.receivableMinor, section.currency),
            icon = Icons.Filled.SouthWest,
            accent = financeColors.income.copy(alpha = 0.82f),
        )
        DebtSectionAmountRow(
            label = stringResource(R.string.debt_direction_payable),
            amountText = homeMoney(section.payableMinor, section.currency),
            icon = Icons.Filled.NorthEast,
            accent = financeColors.expense.copy(alpha = 0.82f),
        )
        sectionDueLabel(section)?.let { due ->
            Text(
                text = due,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (overdue.count > 0) {
            DebtOverdueIndicator(summary = overdue, modifier = Modifier.padding(top = 2.dp))
        }
        if (option != null) {
            val enabled = !readOnly && !busy
            Row(
                modifier = Modifier
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                DebtOffsetButton(
                    text = stringResource(
                        R.string.debts_offset_action_amount,
                        homeMoney(option.maxOffsetMinor, option.currency),
                    ),
                    enabled = enabled,
                    onClick = { onOffset(option) },
                )
            }
        }
    }
}

@Composable
private fun DebtSectionAmountRow(
    label: String,
    amountText: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
) {
    val windowWidth = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val stacked = windowWidth < 360.dp || LocalDensity.current.fontScale > 1.15f
    if (stacked) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = TrailingChevronSlot),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
            FinanceAutoSizeMoneyText(
                text = amountText,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                maxFontSize = 16.sp,
                minFontSize = 10.sp,
                lineHeightRatio = 22f / 16f,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = TrailingChevronSlot),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Spacer(Modifier.width(12.dp))
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxFontSize = 16.sp,
            minFontSize = 10.sp,
            lineHeightRatio = 22f / 16f,
            modifier = Modifier.weight(0.9f),
        )
    }
}

@Composable
private fun DebtsEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.debts_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.debts_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FilteredDebtsEmptyState(onReset: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.history_search_empty),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onReset) {
            Text(stringResource(R.string.history_filter_reset))
        }
    }
}

/** Компактный переход к истории закрытых долгов внизу списка. */
@Composable
internal fun DebtHistoryNavigation(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.debts_history_nav),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Нижний лист «Баланс по валютам»: выбор валюты только для сводки. */
@Composable
internal fun DebtCurrencySheetContent(
    balances: List<DebtCurrencyBalance>,
    selectedCurrency: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.debts_currency_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        balances.forEach { balance ->
            val selected = balance.currency == selectedCurrency
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(balance.currency) },
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = balance.currency,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = CurrencyLabels.displayName(balance.currency),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = signedHomeMoney(balance.netMinor, balance.currency),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    style = tnumTextStyle(),
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.width(4.dp))
                RadioButton(selected = selected, onClick = null)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtCurrencySheet(
    balances: List<DebtCurrencyBalance>,
    selectedCurrency: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        DebtCurrencySheetContent(
            balances = balances,
            selectedCurrency = selectedCurrency,
            onSelect = onSelect,
        )
    }
}

/**
 * Нижний лист выбора долга для «Получить»/«Вернуть». Показывает открытые
 * долги нужного направления во всех валютах; выбор лишь открывает погашение,
 * деньги здесь не двигаются.
 */
@Composable
internal fun DebtSelectionSheetContent(
    direction: DebtSide,
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    onSelect: (UUID) -> Unit,
    modifier: Modifier = Modifier,
) {
    val partiesById = remember(parties) { parties.associateBy { it.id } }
    val fallbackParty = stringResource(R.string.debt_party_label)
    val separator = stringResource(R.string.common_dot_separator)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.debts_select_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(
                if (direction == DebtSide.RECEIVABLE) {
                    R.string.debts_select_receive_hint
                } else {
                    R.string.debts_select_return_hint
                },
            ),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        if (debts.isEmpty()) {
            Text(
                text = stringResource(R.string.debts_select_empty),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                debts.forEach { debt ->
                    val party = partiesById[debt.partyId]
                    val partyName = party?.name?.trim().orEmpty().ifEmpty { fallbackParty }
                    val amountMinor = if (debt.currentSide == DebtSide.RECEIVABLE) {
                        abs(debt.balanceMinor)
                    } else {
                        -abs(debt.balanceMinor)
                    }
                    val dueText = debtSelectionDueLabel(debt)
                    val subtitleParts = buildList {
                        if (debt.title.isNotBlank()) add(debt.title)
                        if (dueText != null) add(dueText)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(role = Role.Button) { onSelect(debt.id) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CounterpartyAvatar(
                            name = party?.name.orEmpty(),
                            type = party?.type,
                            size = 36.dp,
                            seed = debt.partyId,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = partyName,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitleParts.isNotEmpty()) {
                                Text(
                                    text = subtitleParts.joinToString(separator),
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = signedHomeMoney(amountMinor, debt.currency),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            style = tnumTextStyle(),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/** Подпись срока в строке выбора долга. */
@Composable
private fun debtSelectionDueLabel(debt: DebtSummary): String? {
    val due = debtDueDate(debt)
    return when {
        debt.overdue && due != null -> stringResource(
            R.string.counterparty_debt_overdue,
            formatOperationDate(due),
        )
        debt.overdue -> stringResource(R.string.debt_overdue_badge)
        due != null -> stringResource(R.string.counterparty_debt_until, formatOperationDate(due))
        else -> null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtSelectionSheet(
    direction: DebtSide,
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    onSelect: (UUID) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val partiesById = remember(parties) { parties.associateBy { it.id } }
    val matching = remember(debts, direction, partiesById) {
        debts.filter { it.isActiveDebt() && it.currentSide == direction }
            .sortedWith(
                compareBy<DebtSummary> { it.currency }
                    .thenBy { partiesById[it.partyId]?.name?.lowercase(Locale.ROOT).orEmpty() }
                    .thenBy { it.openingDate ?: Long.MAX_VALUE }
                    .thenBy { it.id.toString() },
            )
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        DebtSelectionSheetContent(
            direction = direction,
            debts = matching,
            parties = parties,
            onSelect = onSelect,
        )
    }
}

/** Выбор пары для быстрого зачёта «тот же контрагент + та же валюта». */
@Composable
internal fun DebtOffsetOptionsSheetContent(
    options: List<DebtOffsetOption>,
    onSelect: (DebtOffsetOption) -> Unit,
    onOpenGeneralOffset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fallbackParty = stringResource(R.string.debt_party_label)
    val receivableLabel = stringResource(R.string.debt_direction_receivable)
    val payableLabel = stringResource(R.string.debt_direction_payable)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.offset_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.debts_offset_choose_hint),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        if (options.isEmpty()) {
            Text(
                text = stringResource(R.string.debts_offset_choose_empty),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { option ->
                    val partyName = option.partyName?.trim().orEmpty().ifEmpty { fallbackParty }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(role = Role.Button) { onSelect(option) }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = partyName,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = option.currency,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DebtOptionAmountRow(
                            label = receivableLabel,
                            amountText = homeMoney(option.receivableMinor, option.currency),
                        )
                        DebtOptionAmountRow(
                            label = payableLabel,
                            amountText = homeMoney(option.payableMinor, option.currency),
                        )
                        Text(
                            text = stringResource(
                                R.string.debts_offset_up_to,
                                homeMoney(option.maxOffsetMinor, option.currency),
                            ),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onOpenGeneralOffset,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SwapHoriz,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.debts_offset_general),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DebtOptionAmountRow(
    label: String,
    amountText: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = MaterialTheme.colorScheme.onSurface,
            maxFontSize = 14.sp,
            minFontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.9f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtOffsetOptionsSheet(
    options: List<DebtOffsetOption>,
    onSelect: (DebtOffsetOption) -> Unit,
    onOpenGeneralOffset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        DebtOffsetOptionsSheetContent(
            options = options,
            onSelect = onSelect,
            onOpenGeneralOffset = onOpenGeneralOffset,
        )
    }
}

/**
 * Нижний лист зачёта выбранной пары. Сумма проверяется чистой моделью:
 * ноль, отрицательная и выше максимума не проходят. После успеха лист
 * закрывается; при ошибке общий snackbar показывает родитель, а локальная
 * блокировка кнопки снимается, когда busy снова становится false.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtOffsetSheet(
    option: DebtOffsetOption,
    busy: Boolean,
    onConfirmOffset: (firstDebtId: UUID, firstAmount: LedgerMoney, secondDebtId: UUID, secondAmount: LedgerMoney, onSuccess: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        DebtOffsetSheetContent(
            option = option,
            busy = busy,
            onConfirm = { amountMinor, onSuccess ->
                val money = LedgerMoney(amountMinor, option.currency)
                onConfirmOffset(
                    option.receivableDebtId,
                    money,
                    option.payableDebtId,
                    money,
                ) {
                    onSuccess()
                    onDismiss()
                }
            },
            modifier = Modifier.imePadding(),
        )
    }
}

/**
 * Содержимое листа зачёта без ModalBottomSheet — для предпросмотра.
 * [initialAmountMinor] позволяет показать частичный зачёт; по умолчанию
 * подставлена вся допустимая сумма.
 */
@Composable
internal fun DebtOffsetSheetContent(
    option: DebtOffsetOption,
    busy: Boolean,
    onConfirm: (amountMinor: Long, onSuccess: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    initialAmountMinor: Long = option.maxOffsetMinor,
) {
    val receivableLabel = stringResource(R.string.debt_direction_receivable)
    val payableLabel = stringResource(R.string.debt_direction_payable)
    val fallbackParty = stringResource(R.string.debt_party_label)
    val initialAmount = initialAmountMinor.coerceIn(1L, option.maxOffsetMinor)
    var amountText by rememberSaveable(
        option.receivableDebtId,
        option.payableDebtId,
        option.currency,
        initialAmount,
    ) {
        mutableStateOf(formatMoneyField(initialAmount))
    }
    var submitting by rememberSaveable(
        option.receivableDebtId,
        option.payableDebtId,
        option.currency,
    ) {
        mutableStateOf(false)
    }
    var sawBusy by remember { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) {
            sawBusy = true
        } else if (sawBusy) {
            // Операция завершилась без закрытия листа — значит, была ошибка.
            sawBusy = false
            submitting = false
        }
    }
    LaunchedEffect(option.receivableDebtId, option.payableDebtId, option.currency) {
        submitting = false
        sawBusy = false
    }

    val parsed = remember(amountText, option.currency) {
        parseOperationMoney(amountText, option.currency)
    }
    val parsedMinor = (parsed as? OperationParseResult.Value)?.minor
    val amountMinor = parsedMinor?.takeIf { option.allowsAmount(it) }
    val preview = amountMinor?.let { previewDebtOffset(option, it) }
    val errorText = when {
        amountText.isBlank() -> null
        parsed is OperationParseResult.Invalid -> stringResource(R.string.debts_offset_error_amount)
        parsedMinor != null && parsedMinor <= 0L -> stringResource(R.string.debts_offset_error_positive)
        parsedMinor != null && parsedMinor > option.maxOffsetMinor -> stringResource(R.string.offset_error_too_large)
        else -> null
    }
    val confirmEnabled = amountMinor != null && !busy && !submitting

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.offset_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(
                R.string.common_day_header_total,
                option.partyName?.trim().orEmpty().ifEmpty { fallbackParty },
                option.currency,
            ),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = receivableLabel,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                FinanceAutoSizeMoneyText(
                    text = homeMoney(option.receivableMinor, option.currency),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 18.sp,
                    minFontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = payableLabel,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                FinanceAutoSizeMoneyText(
                    text = homeMoney(option.payableMinor, option.currency),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 18.sp,
                    minFontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        LedgerMoneyTextField(
            value = amountText,
            onValueChange = { value -> amountText = value },
            label = { Text(stringResource(R.string.debts_offset_amount_label)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy && !submitting,
            isError = errorText != null,
            supportingText = if (errorText != null) {
                { Text(errorText) }
            } else {
                null
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.offset_hint),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { amountText = formatMoneyField(option.maxOffsetMinor) },
                enabled = !busy && !submitting,
            ) {
                Text(stringResource(R.string.debts_offset_full_amount), maxLines = 1)
            }
        }
        preview?.let { result ->
            OffsetPreviewCard(
                preview = result,
                currency = option.currency,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                val minor = amountMinor
                if (minor != null && !busy && !submitting) {
                    submitting = true
                    onConfirm(minor) {
                        submitting = false
                    }
                }
            },
            enabled = confirmEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
        ) {
            Text(
                text = stringResource(R.string.debts_offset_confirm),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Предпросмотр последствий частичного/полного зачёта: обе стороны остаются видимыми. */
@Composable
private fun OffsetPreviewCard(
    preview: DebtOffsetPreview,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val titleRes = when {
        preview.receivableAfterMinor > 0L && preview.payableAfterMinor > 0L ->
            R.string.debts_offset_preview_mutual
        preview.receivableAfterMinor > 0L -> R.string.debts_offset_preview_receivable
        preview.payableAfterMinor > 0L -> R.string.debts_offset_preview_payable
        else -> R.string.debts_offset_preview_closed
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(titleRes),
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (preview.receivableAfterMinor > 0L) {
            PreviewAmountRow(
                label = stringResource(R.string.debt_direction_receivable),
                amountText = homeMoney(preview.receivableAfterMinor, currency),
            )
        }
        if (preview.payableAfterMinor > 0L) {
            PreviewAmountRow(
                label = stringResource(R.string.debt_direction_payable),
                amountText = homeMoney(preview.payableAfterMinor, currency),
            )
        }
    }
}

@Composable
private fun PreviewAmountRow(
    label: String,
    amountText: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = MaterialTheme.colorScheme.onSurface,
            maxFontSize = 15.sp,
            minFontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.9f),
        )
    }
}

/** Нижний лист дополнительных фильтров: переключатели, валюта, контрагент. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtFiltersSheet(
    filter: DebtListFilter,
    availableCurrencies: List<String>,
    counterparties: List<PartySummary>,
    onFilterChange: (DebtListFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = ExpeysiSpacing.ScreenHorizontal, end = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.debts_filters_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { onFilterChange(DebtListFilter()) },
                    enabled = filter.isActive,
                ) {
                    Text(stringResource(R.string.history_filter_reset))
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.common_close),
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item(key = "filter_toggles") {
                    Column(modifier = Modifier.padding(horizontal = ExpeysiSpacing.ScreenHorizontal)) {
                        FilterToggleRow(
                            label = stringResource(R.string.debts_filter_mutual),
                            checked = filter.mutualOnly,
                            onCheckedChange = { checked ->
                                // Взаимность имеет смысл только при обоих направлениях.
                                onFilterChange(
                                    if (checked) {
                                        filter.copy(mutualOnly = true, direction = DebtDirectionFilter.ALL)
                                    } else {
                                        filter.copy(mutualOnly = false)
                                    },
                                )
                            },
                        )
                        FilterToggleRow(
                            label = stringResource(R.string.debts_filter_overdue),
                            checked = filter.overdueOnly,
                            onCheckedChange = { checked ->
                                onFilterChange(filter.copy(overdueOnly = checked))
                            },
                        )
                    }
                }
                item(key = "filter_currency") {
                    Column(modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                        Text(
                            text = stringResource(R.string.debts_filter_currency),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = ExpeysiSpacing.ScreenHorizontal, vertical = 4.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = ExpeysiSpacing.ScreenHorizontal, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FinancialFilterChip(
                                label = stringResource(R.string.debts_filter_all_currencies),
                                selected = filter.currency == null,
                                onClick = { onFilterChange(filter.copy(currency = null)) },
                            )
                            availableCurrencies.forEach { code ->
                                FinancialFilterChip(
                                    label = code,
                                    selected = filter.currency == code,
                                    onClick = { onFilterChange(filter.copy(currency = code)) },
                                    labelMaxWidth = 80.dp,
                                )
                            }
                        }
                    }
                }
                item(key = "filter_counterparty_header") {
                    Text(
                        text = stringResource(R.string.debts_filter_counterparty),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = ExpeysiSpacing.ScreenHorizontal, end = ExpeysiSpacing.ScreenHorizontal, top = 8.dp, bottom = 4.dp),
                    )
                }
                item(key = "filter_counterparty_all") {
                    FilterChoiceRow(
                        label = stringResource(R.string.debts_filter_all_counterparties),
                        selected = filter.counterpartyId == null,
                        onClick = { onFilterChange(filter.copy(counterpartyId = null)) },
                    )
                }
                items(counterparties, key = { party -> "filter_party_${party.id}" }) { party ->
                    FilterChoiceRow(
                        label = party.name,
                        selected = filter.counterpartyId == party.id,
                        onClick = { onFilterChange(filter.copy(counterpartyId = party.id)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun FilterChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = ExpeysiSpacing.ScreenHorizontal, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        RadioButton(selected = selected, onClick = null)
    }
}
