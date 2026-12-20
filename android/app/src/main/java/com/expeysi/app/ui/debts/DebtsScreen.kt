package com.expeysi.app.ui.debts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.common.SegmentedTabsRow
import com.expeysi.app.ui.common.SubtitleTopBar
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.FinanceColors
import com.expeysi.app.ui.theme.LocalFinanceColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    onBack: () -> Unit,
    onCounterpartyClick: (String) -> Unit,
    onEditCounterpartyClick: (String) -> Unit,
    onAddOperationClick: () -> Unit,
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
    onAddOperationClick: () -> Unit,
    onSelectSort: (DebtsSort) -> Unit,
    onSelectSideFilter: (DebtsSideFilter) -> Unit,
) {
    val financeColors = LocalFinanceColors.current
    var sortMenuOpen by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    Scaffold(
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
        floatingActionButton = {
            // Обычный круглый FAB, как на «Операциях».
            FloatingActionButton(onClick = onAddOperationClick) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = stringResource(R.string.debts_add_cd),
                )
            }
        },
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
                financeColors = financeColors,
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
                        val nothingAtAll = state.settled.isEmpty() &&
                            state.archived.isEmpty() &&
                            (state.sideFilter == DebtsSideFilter.ALL || state.sideCounts.all == 0)
                        when {
                            nothingAtAll -> EmptyDebtsState()
                            state.sideFilter == DebtsSideFilter.OWED_TO_ME ->
                                PerFilterEmptyState(stringResource(R.string.debts_empty_owed_to_me))
                            state.sideFilter == DebtsSideFilter.OWED_BY_ME ->
                                PerFilterEmptyState(stringResource(R.string.debts_empty_owed_by_me))
                            // Фильтр ALL: закрытые и архивные строки дальше рисуют себя сами.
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
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        DebtsRow(
                            row = row,
                            currencySymbols = state.currencySymbols,
                            financeColors = financeColors,
                            muted = false,
                            onClick = { onCounterpartyClick(row.counterparty.id) },
                            onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                        )
                    }
                }

                if (state.settled.isNotEmpty()) {
                    item(key = "settled") {
                        SettledSection(
                            state = state,
                            financeColors = financeColors,
                            onCounterpartyClick = onCounterpartyClick,
                            onEditCounterpartyClick = onEditCounterpartyClick,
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
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            DebtsRow(
                                row = row,
                                currencySymbols = state.currencySymbols,
                                financeColors = financeColors,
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
 * Карточка итогов над таб-рядом: контейнер как на сводке контрагента и
 * «Главной» — стандартная Card с surfaceContainer и формой по умолчанию,
 * без клика и с постоянной тенью. Две ячейки сторон через линию-разделитель;
 * ячейка стороны, противоположной выбранному табу, затемняется; пусто
 * с обеих сторон — одна строка «Расчёты закрыты».
 */
@Composable
private fun DebtsSummaryCard(
    state: DebtsUiState,
    financeColors: FinanceColors,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.totals.owedToMe.isEmpty() && state.totals.owedByMe.isEmpty()) {
                // Пусто с обеих сторон: одна строка на всю карточку.
                Text(
                    text = stringResource(R.string.debts_row_settled),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            } else {
                // Диммирование против выбранного таба: OWED_TO_ME — затемнена
                // правая ячейка («должен я»), OWED_BY_ME — левая.
                val toMeAlpha by animateFloatAsState(
                    targetValue = if (state.sideFilter == DebtsSideFilter.OWED_BY_ME) {
                        SUMMARY_DIM_ALPHA
                    } else {
                        1f
                    },
                    label = "summaryToMeAlpha",
                )
                val byMeAlpha by animateFloatAsState(
                    targetValue = if (state.sideFilter == DebtsSideFilter.OWED_TO_ME) {
                        SUMMARY_DIM_ALPHA
                    } else {
                        1f
                    },
                    label = "summaryByMeAlpha",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                ) {
                    SummaryCell(
                        label = stringResource(R.string.debts_filter_to_me),
                        arrow = Icons.Filled.ArrowDownward,
                        entries = orderedTotals(state.totals.owedToMe),
                        currencySymbols = state.currencySymbols,
                        amountColor = financeColors.income,
                        alpha = toMeAlpha,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    SummaryCell(
                        label = stringResource(R.string.debts_filter_by_me),
                        arrow = Icons.Filled.ArrowUpward,
                        entries = orderedTotals(state.totals.owedByMe),
                        currencySymbols = state.currencySymbols,
                        amountColor = financeColors.expense,
                        alpha = byMeAlpha,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            // Итоги считают закрытых и архивных тоже: секции их строк скрывают,
            // но сам долг никуда не исчезает — сводка показывает его целиком.
            // Подпись нужна, только когда такие строки реально есть.
            if (state.settled.isNotEmpty() || state.archived.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.debts_totals_include_archived),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp, bottom = 8.dp),
                )
            }
        }
    }
}

/**
 * Ячейка одной стороны: стрелка направления, подпись стороны, суммы (до двух
 * валют, дальше «+N») или прочерк — всё по центру. Пустая сторона показывает
 * прочерк. Семантика слита: ячейка читается как «<подпись>: <сумма1>, <сумма2>».
 */
@Composable
private fun SummaryCell(
    label: String,
    arrow: ImageVector,
    entries: List<Pair<String, Long>>,
    currencySymbols: Map<String, String>,
    amountColor: Color,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    val shown = entries.take(2)
    val moreCount = entries.size - 2
    val description = buildString {
        append(label)
        append(": ")
        if (shown.isEmpty()) {
            append(stringResource(R.string.debts_total_none))
        } else {
            shown.joinTo(this, ", ") { (code, minor) ->
                AmountFormat.withCurrency(minor, currencySymbols[code] ?: code)
            }
            if (moreCount > 0) {
                append(", ")
                append(stringResource(R.string.debts_more_count, moreCount))
            }
        }
    }
    Column(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .alpha(alpha)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = arrow,
                contentDescription = null,
                tint = amountColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        if (shown.isEmpty()) {
            Text(
                text = stringResource(R.string.debts_total_none),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            shown.forEach { (code, minor) ->
                Text(
                    text = AmountFormat.withCurrency(minor, currencySymbols[code] ?: code),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = amountColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (moreCount > 0) {
                Text(
                    text = stringResource(R.string.debts_more_count, moreCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/**
 * Валюты ячейки в фиксированном порядке: по модулю суммы по убыванию, как
 * балансы внутри строк списка, — порядок не зависит от перебора контрагентов.
 */
private fun orderedTotals(totals: Map<String, Long>): List<Pair<String, Long>> = totals
    .entries
    .sortedByDescending { abs(it.value) }
    .map { it.key to it.value }

/** Сумма листа валют: одна валюта — одна строка; цвета и суммы без пересчёта. */
private data class DebtCurrencyAmount(
    val amountMinor: Long,
    val symbol: String,
    val color: Color,
)

/** Лист с полным списком валют строки списка. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyAmountsSheet(
    title: String,
    amounts: List<DebtCurrencyAmount>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        )
        Column(modifier = Modifier.padding(bottom = 16.dp)) {
            amounts.forEach { amount ->
                Text(
                    text = AmountFormat.withCurrency(amount.amountMinor, amount.symbol),
                    style = MaterialTheme.typography.titleMedium,
                    color = amount.color,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/* ------------------------------- Строки списка ------------------------------ */

/** Свёрнутая секция «Закрытые»: контрагенты с нулём во всех валютах. */
@Composable
private fun SettledSection(
    state: DebtsUiState,
    financeColors: FinanceColors,
    onCounterpartyClick: (String) -> Unit,
    onEditCounterpartyClick: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "settledChevron",
    )
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.debts_section_settled, state.settled.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = stringResource(
                    if (expanded) R.string.analysis_collapse else R.string.history_expand_cd,
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(rotation),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                state.settled.forEachIndexed { index, row ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    DebtsRow(
                        row = row,
                        currencySymbols = state.currencySymbols,
                        financeColors = financeColors,
                        muted = false,
                        onClick = { onCounterpartyClick(row.counterparty.id) },
                        onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                    )
                }
            }
        }
    }
}

/**
 * Плоская строка контрагента с разделителем (как в ленте «Операций»):
 * аватар с инициалами, у компании — знак типа, под именем
 * пометка («Просрочено» / «Расчёты закрыты»); суммы справа по валютам, знак
 * и цвет показывают направление. Тап открывает детали, долгое нажатие — правку.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DebtsRow(
    row: DebtsRow,
    currencySymbols: Map<String, String>,
    financeColors: FinanceColors,
    muted: Boolean,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
) {
    val display = debtsRowDisplay(row.balances)
    val toneColor = when (display.tone) {
        DebtsTone.POSITIVE -> financeColors.income
        DebtsTone.NEGATIVE -> financeColors.expense
        DebtsTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    // Архивные строки остаются серыми: секция уже сообщает, что контрагент в архиве.
    val color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else toneColor
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val nonZeroBalances = row.balances.filter { it.balanceMinor != 0L }
    // Плоская строка с разделителем, как в ленте «Операций».
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                // Правка переехала в долгое нажатие: экран деталей
                // и так содержит пункт меню «Редактировать».
                onLongClick = onEditClick,
                onLongClickLabel = stringResource(R.string.common_edit),
            )
            .padding(vertical = 4.dp),
    ) {
        CounterpartyAvatar(name = row.counterparty.name, color = color)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
        ) {
            // Значок типа рисуется только для компаний: у человека он
            // ничего не добавляет к имени.
            val counterpartyType = CounterpartyType.fromWire(row.counterparty.type)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (counterpartyType == CounterpartyType.COMPANY) {
                    Icon(
                        Icons.Filled.Apartment,
                        contentDescription = stringResource(R.string.counterparty_type_company),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp),
                    )
                }
                Text(
                    text = row.counterparty.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            // Подпись под именем: дата срока в строке недоступна, поэтому
            // пометка либо просрочки, либо закрытого остатка.
            if (display.settled) {
                Text(
                    text = stringResource(R.string.debts_row_settled),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            } else if (row.overdue && !muted) {
                Text(
                    text = stringResource(R.string.debts_overdue),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        DebtAmountsColumn(
            balances = nonZeroBalances,
            currencySymbols = currencySymbols,
            financeColors = financeColors,
            muted = muted,
            onMoreClick = { sheetOpen = true },
        )
    }
    if (sheetOpen && nonZeroBalances.isNotEmpty()) {
        CurrencyAmountsSheet(
            title = row.counterparty.name,
            amounts = nonZeroBalances
                .map { balance ->
                    DebtCurrencyAmount(
                        amountMinor = abs(balance.balanceMinor),
                        symbol = currencySymbols[balance.currencyCode] ?: balance.currencyCode,
                        color = if (muted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else if (balance.balanceMinor > 0L) {
                            financeColors.income
                        } else {
                            financeColors.expense
                        },
                    )
                },
            onDismiss = { sheetOpen = false },
        )
    }
}

/** Суммы справа: непустые валюты столбиком, максимум две, дальше «+N». */
@Composable
private fun DebtAmountsColumn(
    balances: List<DebtCalculator.Balance>,
    currencySymbols: Map<String, String>,
    financeColors: FinanceColors,
    muted: Boolean,
    onMoreClick: () -> Unit,
) {
    if (balances.isEmpty()) return
    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier.padding(start = 12.dp),
    ) {
        balances.take(2).forEach { balance ->
            val amountColor = when {
                muted -> MaterialTheme.colorScheme.onSurfaceVariant
                balance.balanceMinor > 0L -> financeColors.income
                else -> financeColors.expense
            }
            Text(
                text = signedAmount(balance, currencySymbols),
                style = MaterialTheme.typography.titleMedium,
                color = amountColor,
                maxLines = 1,
            )
        }
        if (balances.size > 2) {
            Text(
                text = stringResource(R.string.debts_more_count, balances.size - 2),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clickable(onClick = onMoreClick),
            )
        }
    }
}

/** Знаковая сумма: «+1 000 ₽» — вам должны, «−1 500 ₽» — должны вы. */
private fun signedAmount(
    balance: DebtCalculator.Balance,
    currencySymbols: Map<String, String>,
): String {
    val sign = if (balance.balanceMinor > 0L) "+" else "\u2212"
    val symbol = currencySymbols[balance.currencyCode] ?: balance.currencyCode
    return sign + AmountFormat.withCurrency(abs(balance.balanceMinor), symbol)
}

/** Круглый аватар с инициалами; в имени без букв — иконка человека. */
@Composable
private fun CounterpartyAvatar(name: String, color: Color) {
    val initials = counterpartyInitials(name)
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(color.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (initials.isEmpty()) {
            Icon(
                Icons.Filled.Person,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelLarge,
                color = color,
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
    overdue: Boolean = false,
): DebtsRow = DebtsRow(
    counterparty = previewCounterparty(id, name),
    balances = balances.map { (code, minor) -> DebtCalculator.Balance(id, code, minor) },
    overdue = overdue,
)

/** Состояние из трех секций строк; итоги и счётчики сторон — по всем, как в модели. */
private fun previewState(
    open: List<DebtsRow> = emptyList(),
    settled: List<DebtsRow> = emptyList(),
    archived: List<DebtsRow> = emptyList(),
    sideFilter: DebtsSideFilter = DebtsSideFilter.ALL,
): DebtsUiState {
    val all = open + settled + archived
    return DebtsUiState(
        rows = sortDebtsRows(filterDebtsRows(open, sideFilter), DebtsSort.NAME),
        settled = settled,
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
            all = open.size,
            owedToMe = open.count { row -> row.balances.any { it.balanceMinor > 0L } },
            owedByMe = open.count { row -> row.balances.any { it.balanceMinor < 0L } },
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
            previewRow("2", "ООО Ромашка", "RUB" to -30_000_00, overdue = true),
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
