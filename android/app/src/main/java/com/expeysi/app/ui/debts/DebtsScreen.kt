package com.expeysi.app.ui.debts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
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
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.common.SegmentedTabsRow
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.LocalFinanceColors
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
    val listState = rememberLazyListState()
    // Развёрнутые контакты: состояние по id, чтобы переживало сортировку и фильтр.
    var expandedIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val toggleExpanded: (String) -> Unit = { id ->
        expandedIds = if (id in expandedIds) expandedIds - id else expandedIds + id
    }

    DebtScaffold(
        topBar = {
            DebtsTopBar(
                sort = state.sort,
                onSelectSort = onSelectSort,
                onBack = onBack,
            )
        },
        onLendClick = { lend -> onAddOperationClick(if (lend) DebtDirection.OUT else DebtDirection.IN) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            // Блоки ограничены шириной 600dp и центрируются, как на «Главной»
            // и «Отчёте по категориям»: карточка, фильтр и строки на общих краях.
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Карточка итогов: 8dp от бара, края 16dp — как у фильтра и строк.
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
                // Плоский список без линий: 16dp по краям, снизу резерв 88dp,
                // чтобы FAB не накрывал сумму последней строки.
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
                ) { _, row ->
                    DebtsRow(
                        row = row,
                        currencySymbols = state.currencySymbols,
                        muted = false,
                        expanded = row.counterparty.id in expandedIds,
                        onToggleExpanded = { toggleExpanded(row.counterparty.id) },
                        onHistoryClick = { onCounterpartyClick(row.counterparty.id) },
                        onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                        modifier = Modifier.animateItem(),
                    )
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
                    ) { _, row ->
                        DebtsRow(
                            row = row,
                            currencySymbols = state.currencySymbols,
                            muted = true,
                            expanded = row.counterparty.id in expandedIds,
                            onToggleExpanded = { toggleExpanded(row.counterparty.id) },
                            onHistoryClick = { onCounterpartyClick(row.counterparty.id) },
                            onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

/* -------------------------------- Верхний бар ------------------------------- */

/**
 * Верхний бар с заголовком «Долги» одной строкой, по центру со стрелкой
 * «назад»; иконка сортировки в actions открывает те же варианты сортировки,
 * что раньше прятались в меню подзаголовка.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtsTopBar(
    sort: DebtsSort,
    onSelectSort: (DebtsSort) -> Unit,
    onBack: () -> Unit,
) {
    var sortMenuOpen by rememberSaveable { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.debts_title),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                )
            }
        },
        actions = {
            Box {
                IconButton(onClick = { sortMenuOpen = true }) {
                    Icon(
                        Icons.Filled.Sort,
                        contentDescription = stringResource(
                            R.string.debts_sort_menu_cd,
                            stringResource(sort.labelRes()),
                        ),
                    )
                }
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
                                if (option == sort) {
                                    Icon(Icons.Filled.Check, contentDescription = null)
                                }
                            },
                        )
                    }
                }
            }
        },
    )
}

/* ---------------------------------- Фильтры --------------------------------- */

/** Подпись стороны долга: сегмент фильтра и одноимённая колонка таблицы сводки. */
private fun DebtsSideFilter.filterLabelRes(): Int = when (this) {
    DebtsSideFilter.ALL -> R.string.common_all
    DebtsSideFilter.OWED_TO_ME -> R.string.debts_filter_to_me
    DebtsSideFilter.OWED_BY_ME -> R.string.debts_filter_by_me
}

/* --------------------------------- Итоги ------------------------------------ */

/** Карточка сводки над фильтром: таблица валют по направлениям. */
@Composable
private fun DebtsSummaryCard(
    state: DebtsUiState,
    modifier: Modifier = Modifier,
) {
    DebtsTotalsCard(
        totals = state.totals,
        currencySymbols = state.currencySymbols,
        sideFilter = state.sideFilter,
        hasArchived = state.archived.isNotEmpty(),
        modifier = modifier,
    )
}

/* ------------------------------- Строки списка ------------------------------ */

/** В свёрнутой строке направления — не больше двух валют, дальше «+N». */
private const val COLLAPSED_DIRECTION_CURRENCIES = 2

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DebtsRow(
    row: DebtsRow,
    currencySymbols: Map<String, String>,
    muted: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onHistoryClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val directions = debtsRowDirections(row.balances)
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "debtRowChevron",
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .combinedClickable(
                    onClick = onToggleExpanded,
                    onLongClick = onEditClick,
                    onLongClickLabel = stringResource(R.string.common_edit),
                )
                .padding(vertical = 10.dp),
        ) {
            CounterpartyAvatar(row.counterparty)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                ContactHeader(row = row, muted = muted)
                // Свёрнутая строка показывает только краткую сводку; в
                // развёрнутой её заменяет полный список в [ContactDetails].
                if (!expanded) {
                    Spacer(Modifier.size(2.dp))
                    if (directions.isEmpty) {
                        Text(
                            text = stringResource(R.string.debts_row_settled),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        CollapsedDirections(
                            directions = directions,
                            currencySymbols = currencySymbols,
                            muted = muted,
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 8.dp, top = 2.dp)
                    .size(24.dp)
                    .rotate(chevronRotation),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            ContactDetails(
                directions = directions,
                currencySymbols = currencySymbols,
                muted = muted,
                onHistoryClick = onHistoryClick,
            )
        }
    }
}

/** Имя контакта, значок компании и компактное предупреждение о просрочке. */
@Composable
private fun ContactHeader(row: DebtsRow, muted: Boolean) {
    val overdueDays = row.overdueDays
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
            modifier = Modifier.weight(1f, fill = false),
        )
        if (!muted && overdueDays != null && overdueDays > 0) {
            val overdueDescription = pluralStringResource(
                R.plurals.counterparty_overdue_days,
                overdueDays,
                overdueDays,
            )
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = overdueDescription,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 6.dp).size(16.dp),
            )
        }
    }
}

/** Свёрнутая строка: по одной строке на каждое направление с открытым долгом. */
@Composable
private fun CollapsedDirections(
    directions: DebtsRowDirections,
    currencySymbols: Map<String, String>,
    muted: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (directions.owedToMe.isNotEmpty()) {
            CollapsedDirectionLine(
                label = stringResource(R.string.debts_filter_to_me),
                balances = directions.owedToMe,
                currencySymbols = currencySymbols,
                color = LocalFinanceColors.current.debtOwedToMe,
                muted = muted,
            )
        }
        if (directions.owedByMe.isNotEmpty()) {
            CollapsedDirectionLine(
                label = stringResource(R.string.debts_filter_by_me),
                balances = directions.owedByMe,
                currencySymbols = currencySymbols,
                color = LocalFinanceColors.current.debtOwedByMe,
                muted = muted,
            )
        }
    }
}

/** Строка направления: до двух валют и «+N» — направление не скрывается целиком. */
@Composable
private fun CollapsedDirectionLine(
    label: String,
    balances: List<DebtCalculator.Balance>,
    currencySymbols: Map<String, String>,
    color: Color,
    muted: Boolean,
) {
    val shown = balances.take(COLLAPSED_DIRECTION_CURRENCIES)
    val hiddenCount = balances.size - shown.size
    val moreText = if (hiddenCount > 0) stringResource(R.string.debts_more_count, hiddenCount) else null
    val amounts = buildString {
        shown.forEachIndexed { index, balance ->
            if (index > 0) append(" · ")
            append(currencyAmount(balance, currencySymbols))
        }
        if (moreText != null) {
            if (isNotEmpty()) append(" · ")
            append(moreText)
        }
    }
    Text(
        text = stringResource(R.string.debts_summary_line, label, amounts),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else color,
    )
}

/**
 * Развёрнутый контакт: мини-таблицы по направлениям в общем контейнере и
 * действие «История». Фон и скругление те же, что у карточки сводки, поэтому
 * раскрытая строка читается как часть экрана, а не как отдельный попап.
 */
@Composable
private fun ContactDetails(
    directions: DebtsRowDirections,
    currencySymbols: Map<String, String>,
    muted: Boolean,
    onHistoryClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 56.dp, top = 2.dp, bottom = 8.dp),
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (directions.isEmpty) {
                Text(
                    text = stringResource(R.string.debts_row_settled),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (directions.owedToMe.isNotEmpty()) {
                ExpandedDirection(
                    label = stringResource(R.string.debts_filter_to_me),
                    balances = directions.owedToMe,
                    currencySymbols = currencySymbols,
                    color = LocalFinanceColors.current.debtOwedToMe,
                    muted = muted,
                )
            }
            if (directions.owedToMe.isNotEmpty() && directions.owedByMe.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (directions.owedByMe.isNotEmpty()) {
                ExpandedDirection(
                    label = stringResource(R.string.debts_filter_by_me),
                    balances = directions.owedByMe,
                    currencySymbols = currencySymbols,
                    color = LocalFinanceColors.current.debtOwedByMe,
                    muted = muted,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Погашение по валютам уже есть на экране контрагента (History);
                // отдельного действия «Settle» в списке долгов нет — кнопку не рисуем.
                FilledTonalButton(
                    onClick = onHistoryClick,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(text = stringResource(R.string.debts_action_history))
                }
            }
        }
    }
}

/** Мини-таблица направления: цветная точка, заголовок и строки валют с разделителями. */
@Composable
private fun ExpandedDirection(
    label: String,
    balances: List<DebtCalculator.Balance>,
    currencySymbols: Map<String, String>,
    color: Color,
    muted: Boolean,
) {
    val tint = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else color
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(tint, CircleShape),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
            )
        }
        Spacer(Modifier.size(4.dp))
        balances.forEachIndexed { index, balance ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = balance.currencyCode,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = currencyAmount(balance, currencySymbols),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = tint,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** Сумма остатка без знака: направление задаёт заголовок строки или секции. */
private fun currencyAmount(
    balance: DebtCalculator.Balance,
    currencySymbols: Map<String, String>,
): String = AmountFormat.withCurrency(
    abs(balance.balanceMinor),
    currencySymbols[balance.currencyCode] ?: balance.currencyCode,
)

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

/* ---------------------------------- Превью ----------------------------------- */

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

/** Очень длинные суммы: ячейки сводки подстраивают размер, не ломая соседнюю колонку. */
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

/** Выбран фильтр «должны мне»: в сводке только эта колонка и непустые валюты. */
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
