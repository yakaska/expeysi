package com.expeysi.app.ui.debts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.domain.CounterpartyType
import com.expeysi.app.domain.DebtCalculator
import com.expeysi.app.ui.common.CashFlow
import com.expeysi.app.ui.common.SegmentedTabsRow
import com.expeysi.app.ui.common.SubtitleTopBar
import com.expeysi.app.ui.common.debtAmountText
import com.expeysi.app.ui.common.icon
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.toColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    onBack: () -> Unit,
    onCounterpartyClick: (String) -> Unit,
    onEditCounterpartyClick: (String) -> Unit,
    onAddOperationClick: (DebtDirection) -> Unit,
    viewModel: DebtsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DebtsContent(
        state = state,
        onBack = onBack,
        onCounterpartyClick = onCounterpartyClick,
        onEditCounterpartyClick = onEditCounterpartyClick,
        onAddOperationClick = onAddOperationClick,
        onSelectSort = viewModel::selectSort,
        onSelectSideFilter = viewModel::selectSideFilter,
    )
}

/** Название варианта сортировки в меню. */
private fun DebtsSort.labelRes(): Int = when (this) {
    DebtsSort.NAME -> R.string.debts_sort_name
    DebtsSort.BALANCE -> R.string.debts_sort_balance
    DebtsSort.OVERDUE -> R.string.debts_sort_overdue
}

/** Содержимое экрана без ViewModel: то же рисуется в превью. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun DebtsContent(
    state: DebtsUiState,
    onBack: () -> Unit,
    onCounterpartyClick: (String) -> Unit,
    onEditCounterpartyClick: (String) -> Unit,
    onAddOperationClick: (DebtDirection) -> Unit,
    onSelectSort: (DebtsSort) -> Unit,
    onSelectSideFilter: (DebtsSideFilter) -> Unit,
) {
    var sortMenuOpen by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    DebtScaffold(
        // Бар с подзаголовком, как на «Операциях»: заголовок «Долги»,
        // подзаголовок — текущая сортировка, тап открывает её меню.
        topBar = {
            SubtitleTopBar(
                title = stringResource(R.string.debts_title),
                subtitle = stringResource(state.sort.labelRes()),
                subtitleDescription = stringResource(
                    R.string.debts_sort_menu_cd,
                    stringResource(state.sort.labelRes()),
                ),
                onSubtitleClick = { sortMenuOpen = true },
                onBack = onBack,
                subtitleMenu = {
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        DebtsSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.labelRes())) },
                                onClick = {
                                    onSelectSort(option)
                                    sortMenuOpen = false
                                },
                                trailingIcon = {
                                    if (option == state.sort) {
                                        Icon(Icons.Filled.Check, contentDescription = null)
                                    }
                                },
                            )
                        }
                    }
                },
            )
        },
        onLendClick = { lend -> onAddOperationClick(if (lend) DebtDirection.OUT else DebtDirection.IN) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            // Блоки ограничены шириной 600dp и центрируются, как на «Главной»
            // и «Отчёте по категориям»: карточка, табы и строки на общих краях.
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Карточка итогов: 8dp от бара, края 16dp — как у табов и строк.
            DebtsSummaryCard(
                state = state,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .padding(horizontal = 16.dp),
            )
            // Таб-ряд как на «Операциях», без галочки: с ней длинные подписи
            // («Мне должны», «Owed to me») не влезают в треть ширины 360dp.
            SegmentedTabsRow(
                labels = DebtsSideFilter.entries.map { stringResource(it.filterLabelRes()) },
                selectedIndex = DebtsSideFilter.entries.indexOf(state.sideFilter),
                onSelect = { onSelectSideFilter(DebtsSideFilter.entries[it]) },
                showCheckmark = false,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .padding(horizontal = 16.dp),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                // Плоский список с линиями, как в ленте «Операций»: 16dp по краям,
                // снизу резерв 88dp, чтобы FAB не накрывал сумму последней строки.
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp),
            ) {
                // Пустое состояние: глобальное, когда нет
                // никаких строк, или его вариант для выбранного фильтра.
                if (state.rows.isEmpty()) {
                    item(key = "empty") {
                        val nothingAtAll = state.archived.isEmpty() &&
                            (state.sideFilter == DebtsSideFilter.ALL || state.sideCounts.all == 0)
                        when {
                            nothingAtAll -> EmptyDebtsState()
                            state.sideFilter == DebtsSideFilter.OWED_TO_ME ->
                                PerFilterEmptyState(stringResource(R.string.debts_empty_owed_to_me))
                            state.sideFilter == DebtsSideFilter.OWED_BY_ME ->
                                PerFilterEmptyState(stringResource(R.string.debts_empty_owed_by_me))
                            // Фильтр ALL: архивные строки дальше рисуют себя сами.
                            else -> Unit
                        }
                    }
                }

                itemsIndexed(
                    state.rows,
                    key = { _, row -> "open-${row.counterparty.id}" },
                ) { index, row ->
                    Column(modifier = Modifier.animateItem()) {
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = textInset),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                        DebtsRow(
                            row = row,
                            currencySymbols = state.currencySymbols,
                            muted = false,
                            onClick = { onCounterpartyClick(row.counterparty.id) },
                            onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                        )
                    }
                }

                if (state.archived.isNotEmpty()) {
                    item(key = "archive-header") {
                        Text(
                            stringResource(R.string.debts_section_archive),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        )
                    }
                    itemsIndexed(
                        state.archived,
                        key = { _, row -> "archived-${row.counterparty.id}" },
                    ) { index, row ->
                        Column(modifier = Modifier.animateItem()) {
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = textInset),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            DebtsRow(
                                row = row,
                                currencySymbols = state.currencySymbols,
                                muted = true,
                                onClick = { onCounterpartyClick(row.counterparty.id) },
                                onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ---------------------------------- Фильтры --------------------------------- */

/** Подпись стороны долга: таб фильтра и одноимённая ячейка карточки итогов. */
private fun DebtsSideFilter.filterLabelRes(): Int = when (this) {
    DebtsSideFilter.ALL -> R.string.common_all
    DebtsSideFilter.OWED_TO_ME -> R.string.debts_filter_to_me
    DebtsSideFilter.OWED_BY_ME -> R.string.debts_filter_by_me
}

/* --------------------------------- Итоги ------------------------------------ */

/** Насколько затемняется ячейка стороны, противоположной выбранному табу. */
private const val SUMMARY_DIM_ALPHA = 0.38f

/**
 * Карточка итогов над таб-рядом: рисует общую [DebtsTotalsCard]; ячейка
 * стороны, противоположной выбранному табу, затемняется ([SUMMARY_DIM_ALPHA]).
 */
@Composable
private fun DebtsSummaryCard(
    state: DebtsUiState,
    modifier: Modifier = Modifier,
) {
    val toMeAlpha by animateFloatAsState(
        targetValue = if (state.sideFilter == DebtsSideFilter.OWED_BY_ME) SUMMARY_DIM_ALPHA else 1f,
        label = "summaryToMeAlpha",
    )
    val byMeAlpha by animateFloatAsState(
        targetValue = if (state.sideFilter == DebtsSideFilter.OWED_TO_ME) SUMMARY_DIM_ALPHA else 1f,
        label = "summaryByMeAlpha",
    )
    DebtsTotalsCard(
        totals = state.totals,
        currencySymbols = state.currencySymbols,
        hasArchived = state.archived.isNotEmpty(),
        toMeAlpha = toMeAlpha,
        byMeAlpha = byMeAlpha,
        modifier = modifier,
    )
}

/* ------------------------------- Строки списка ------------------------------ */

private val avatarSize = 44.dp
private val textInset = avatarSize + 12.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DebtsRow(
    row: DebtsRow,
    currencySymbols: Map<String, String>,
    muted: Boolean,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
) {
    val display = debtsRowDisplay(row.balances)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onEditClick,
                onLongClickLabel = stringResource(R.string.common_edit),
            )
            .padding(vertical = 10.dp),
    ) {
        CounterpartyAvatar(row.counterparty)
        Spacer(Modifier.width(textInset - avatarSize))
        DebtRowDetails(
            details = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (CounterpartyType.fromWire(row.counterparty.type) == CounterpartyType.COMPANY) {
                            Icon(
                                Icons.Filled.Apartment,
                                contentDescription = stringResource(R.string.counterparty_type_company),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 6.dp).size(16.dp),
                            )
                        }
                        Text(
                            text = row.counterparty.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    DebtRowStatus(
                        status = stringResource(display.statusRes),
                        settled = display.settled,
                        overdueDays = if (muted) null else row.overdueDays,
                    )
                }
            },
            amounts = {
                Column(horizontalAlignment = Alignment.End) {
                    display.nonZeroBalances.forEach { balance ->
                        val flow = if (balance.balanceMinor > 0L) CashFlow.IN else CashFlow.OUT
                        val symbol = currencySymbols[balance.currencyCode] ?: balance.currencyCode
                        Text(
                            text = debtAmountText(flow, balance.balanceMinor, symbol),
                            color = flow.toColors(neutral = muted).amount,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun DebtRowStatus(status: String, settled: Boolean, overdueDays: Int?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (settled) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.padding(end = 4.dp).size(14.dp),
                tint = CashFlow.IN.toColors().icon,
            )
        }
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (!settled && overdueDays != null && overdueDays > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier.padding(end = 4.dp).size(14.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Text(
                text = pluralStringResource(R.plurals.counterparty_overdue_days, overdueDays, overdueDays),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Длинные суммы переходят под имя, если слева не хватает места для статуса. */
@Composable
private fun DebtRowDetails(details: @Composable () -> Unit, amounts: @Composable () -> Unit) {
    Layout(
        content = {
            Box { details() }
            Box { amounts() }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { children, constraints ->
        val available = constraints.copy(minWidth = 0, minHeight = 0)
        val amountsBox = children[1].measure(available)
        val gap = if (amountsBox.width > 0) 12.dp.roundToPx() else 0
        val remaining = constraints.maxWidth - amountsBox.width - gap
        val stacked = amountsBox.width > 0 && remaining < 112.dp.roundToPx()
        val detailsBox = children[0].measure(if (stacked) available else available.copy(maxWidth = remaining))
        val height = if (stacked) {
            detailsBox.height + 4.dp.roundToPx() + amountsBox.height
        } else {
            maxOf(detailsBox.height, amountsBox.height)
        }
        layout(constraints.maxWidth, height) {
            detailsBox.placeRelative(0, if (stacked) 0 else (height - detailsBox.height) / 2)
            amountsBox.placeRelative(
                constraints.maxWidth - amountsBox.width,
                if (stacked) height - amountsBox.height else (height - amountsBox.height) / 2,
            )
        }
    }
}

/* ------------------------------- Пустые состояния ----------------------------- */

/** Пустой список долгов: иконка, заголовок и подсказка по центру. */
@Composable
private fun EmptyDebtsState() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp)
            .widthIn(max = 320.dp),
    ) {
        Icon(
            Icons.Filled.Handshake,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = stringResource(R.string.debts_empty_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = stringResource(R.string.debts_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** Фильтр ничего не нашёл, но на другой стороне или в архиве строки есть. */
@Composable
private fun PerFilterEmptyState(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 32.dp),
    )
}

/* ----------------------------------- Previews ----------------------------------- */

private val PreviewSymbols = mapOf("RUB" to "₽", "VND" to "₫", "USD" to "$", "EUR" to "€")

private fun previewCounterparty(id: String, name: String): CounterpartyEntity = CounterpartyEntity(id = id, name = name, type = "person", updatedAt = 0L)

private fun previewRow(
    id: String,
    name: String,
    vararg balances: Pair<String, Long>,
    overdueDays: Int? = null,
): DebtsRow = DebtsRow(
    counterparty = previewCounterparty(id, name),
    balances = balances.map { (code, minor) -> DebtCalculator.Balance(id, code, minor) },
    overdueDays = overdueDays,
)

/** Состояние из трех секций строк; итоги и счётчики сторон — по всем, как в модели. */
private fun previewState(
    open: List<DebtsRow> = emptyList(),
    settled: List<DebtsRow> = emptyList(),
    archived: List<DebtsRow> = emptyList(),
    sideFilter: DebtsSideFilter = DebtsSideFilter.ALL,
): DebtsUiState {
    val active = open + settled
    val all = active + archived
    return DebtsUiState(
        rows = sortDebtsRows(filterDebtsRows(active, sideFilter), DebtsSort.NAME),
        archived = archived,
        totals = DebtsTotals(
            owedToMe = all.asSequence()
                .flatMap { it.balances }
                .filter { it.balanceMinor > 0 }
                .groupBy { it.currencyCode }
                .mapValues { (_, list) -> list.sumOf { it.balanceMinor } },
            owedByMe = all.asSequence()
                .flatMap { it.balances }
                .filter { it.balanceMinor < 0 }
                .groupBy { it.currencyCode }
                .mapValues { (_, list) -> list.sumOf { abs(it.balanceMinor) } },
        ),
        currencySymbols = PreviewSymbols,
        sideCounts = DebtsSideCounts(
            all = active.size,
            owedToMe = active.count { row -> row.balances.any { it.balanceMinor > 0L } },
            owedByMe = active.count { row -> row.balances.any { it.balanceMinor < 0L } },
        ),
        sideFilter = sideFilter,
    )
}

@Composable
private fun PreviewDebtsContent(state: DebtsUiState) {
    DebtsContent(
        state = state,
        onBack = {},
        onCounterpartyClick = {},
        onEditCounterpartyClick = {},
        onAddOperationClick = {},
        onSelectSort = {},
        onSelectSideFilter = {},
    )
}

@Preview(name = "Смешанные остатки / light", showBackground = true)
@Preview(name = "Смешанные остатки / ru", locale = "ru", showBackground = true)
@Composable
private fun PreviewMixedBalances() {
    val state = previewState(
        open = listOf(
            previewRow("1", "Аня Петрова", "RUB" to 100_000_00, "VND" to 500_000_00),
            previewRow("2", "ООО Ромашка", "RUB" to -30_000_00, overdueDays = 3),
        ),
        settled = listOf(previewRow("3", "Борис Смирнов", "RUB" to 0)),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

@Preview(name = "Всё закрыто / light", showBackground = true)
@Preview(name = "Всё закрыто / ru", locale = "ru", showBackground = true)
@Composable
private fun PreviewAllSettled() {
    val state = previewState(
        settled = listOf(
            previewRow("1", "Аня Петрова", "RUB" to 0),
            previewRow("2", "ООО Ромашка", "VND" to 0),
        ),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

@Preview(name = "Пусто / light", showBackground = true)
@Composable
private fun PreviewEmptyState() {
    ExpeysiTheme { PreviewDebtsContent(state = previewState()) }
}

/** Одна сторона пуста: в итогах остаётся строка только непустой стороны. */
@Preview(name = "Только должны мне / light", showBackground = true)
@Preview(name = "Только должны мне / ru", locale = "ru", showBackground = true)
@Composable
private fun PreviewOneSideEmpty() {
    val state = previewState(
        open = listOf(
            previewRow("1", "Аня Петрова", "RUB" to 100_000_00, "VND" to 500_000_00),
        ),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

/** Очень длинные суммы: строки ячеек сжимаются многоточием, не ломая соседнюю. */
@Preview(name = "Длинные суммы / light", showBackground = true)
@Preview(name = "Длинные суммы / ru", locale = "ru", showBackground = true)
@Composable
private fun PreviewLongAmounts() {
    val state = previewState(
        open = listOf(
            previewRow("1", "Аня Петрова", "VND" to 123_456_789_00, "USD" to 98_765_432_00),
            previewRow("2", "ООО Ромашка", "RUB" to -12_345_678_00),
        ),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

/** Выбран таб «должны мне»: противоположная ячейка затемнена. */
@Preview(name = "Выбран «должны мне» / light", showBackground = true)
@Preview(name = "Выбран «должны мне» / ru", locale = "ru", showBackground = true)
@Composable
private fun PreviewDimmedByTab() {
    val state = previewState(
        open = listOf(
            previewRow("1", "Аня Петрова", "RUB" to 100_000_00),
            previewRow("2", "ООО Ромашка", "RUB" to -30_000_00),
        ),
        sideFilter = DebtsSideFilter.OWED_TO_ME,
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

@Preview(name = "Больше двух валют / light", showBackground = true)
@Preview(name = "Больше двух валют / ru", locale = "ru", showBackground = true)
@Composable
private fun PreviewManyCurrencies() {
    val state = previewState(
        open = listOf(
            previewRow(
                "1",
                "Аня Петрова",
                "RUB" to 100_000_00,
                "VND" to 500_000_00,
                "USD" to 70_000_00,
                "EUR" to 25_000_00,
            ),
            previewRow("2", "123", "RUB" to -5_000_00),
        ),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

@Preview(name = "Фильтр без результатов / light", showBackground = true)
@Composable
private fun PreviewFilterNoResults() {
    val state = previewState(
        open = listOf(previewRow("1", "ООО Ромашка", "RUB" to -30_000_00)),
        settled = listOf(previewRow("2", "Борис Смирнов", "VND" to 0)),
        sideFilter = DebtsSideFilter.OWED_TO_ME,
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

@Preview(name = "Длинное имя / light", showBackground = true)
@Composable
private fun PreviewLongName() {
    val state = previewState(
        open = listOf(
            previewRow("1", "Илья Петрович Самозванов-Крутоярынский", "RUB" to 100_000_00, "USD" to 70_000_00),
        ),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}
