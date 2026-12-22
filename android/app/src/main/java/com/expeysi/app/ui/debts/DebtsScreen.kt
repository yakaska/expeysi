package com.expeysi.app.ui.debts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.domain.DebtCalculator
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.common.LocalizedDates
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.FinanceColors
import com.expeysi.app.ui.theme.LocalFinanceColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    onBack: () -> Unit,
    onCounterpartyClick: (String) -> Unit,
    onEditCounterpartyClick: (String) -> Unit,
    onAddOperationClick: (lend: Boolean) -> Unit,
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

/**
 * Название варианта фильтра стороны: подзаголовок, тупик фильтра и варианты
 * шторки. Внутреннее, чтобы использовать из файла шторки [DebtsFilterSheet].
 */
internal fun DebtsSideFilter.labelRes(): Int = when (this) {
    DebtsSideFilter.ALL -> R.string.common_all
    DebtsSideFilter.OWED_TO_ME -> R.string.debts_filter_extra_owed_to_me
    DebtsSideFilter.OWED_BY_ME -> R.string.debts_filter_extra_owed_by_me
}

/** Содержимое экрана без ViewModel: то же рисуется в превью. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtsContent(
    state: DebtsUiState,
    onBack: () -> Unit,
    onCounterpartyClick: (String) -> Unit,
    onEditCounterpartyClick: (String) -> Unit,
    onAddOperationClick: (lend: Boolean) -> Unit,
    onSelectSort: (DebtsSort) -> Unit,
    onSelectSideFilter: (DebtsSideFilter) -> Unit,
) {
    val financeColors = LocalFinanceColors.current
    // Секция «Закрытые» раскрыта по умолчанию; выбор сворачивания
    // сохраняется до конца процесса (rememberSaveable).
    var showSettled by rememberSaveable { mutableStateOf(true) }
    var sortMenuOpen by rememberSaveable { mutableStateOf(false) }
    // Фильтр сторон открывается модальной шторкой, а не выпадающим меню.
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    // Ни открытых, ни закрытых, ни архивных контрагентов: вместо сводки —
    // пустое состояние (или загрузка), чтобы не рисовать «Расчёты закрыты»
    // дважды — сводкой и пустым состоянием.
    val allEmpty = state.totals.owedToMe.isEmpty() && state.totals.owedByMe.isEmpty() && state.rows.isEmpty() && state.settled.isEmpty() && state.archived.isEmpty()
    val allSettled = !allEmpty && state.totals.owedToMe.isEmpty() && state.totals.owedByMe.isEmpty()
    val filterActive = state.sideFilter != DebtsSideFilter.ALL
    // Тупик фильтра: открытых строк под фильтр не нашлось. Секции закрытых и
    // архивных при этом остаются видимыми ниже — тупик показываем всё равно:
    // закрытые строки под фильтр не проходят, а сброс вернёт открытые.
    val filteredEmpty = filterActive && !allEmpty && !state.isLoading &&
        state.rows.isEmpty()

    // Круговой speed dial: состояние общее для кнопки-якоря в слоте Scaffold'а
    // и полноэкранного оверлея на корне экрана. Список действий поднят из
    // слота: его читают и якорь, и оверлей.
    val dialState = rememberDebtsDialState()
    val dialActions = listOf(
        // Круговой speed dial: ближний к кнопке пункт — «Дал в долг»,
        // дальше — «Взял в долг». Стрелки направления нейтральные: вверх —
        // дал в долг (деньги ушли), вниз — взял в долг (пришли); финансовые
        // тона остаются только у сумм. Направление уходит в форму операции.
        DebtDialAction(
            label = stringResource(R.string.debts_dial2_borrow),
            icon = Icons.Filled.ArrowDownward,
            accent = MaterialTheme.colorScheme.onSurface,
            onClick = { onAddOperationClick(false) },
        ),
        DebtDialAction(
            label = stringResource(R.string.debts_dial2_lend),
            icon = Icons.Filled.ArrowUpward,
            accent = MaterialTheme.colorScheme.onSurface,
            onClick = { onAddOperationClick(true) },
        ),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text = stringResource(R.string.debts_title))
                        // Активный фильтр сторон дублируется подзаголовком:
                        // статус виден и без раскрытия меню.
                        if (filterActive) {
                            Text(
                                text = stringResource(state.sideFilter.labelRes()),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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
                    // Воронка открывает модальную шторку; активный фильтр
                    // отмечен точкой-бейджем, а не тонировкой иконки.
                    IconButton(onClick = { showFilterSheet = true }) {
                        BadgedBox(
                            badge = {
                                if (filterActive) {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary)
                                }
                            },
                        ) {
                            Icon(
                                Icons.Filled.FilterList,
                                contentDescription = stringResource(R.string.analysis_filters),
                                // Явная тонировка: unspecified рисует вектор его
                                // собственным чёрным цветом — в тёмной теме его не видно.
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // Box — якорь выпадающего меню сортировки: иначе
                    // DropdownMenu позиционируется от всей строки actions.
                    Box {
                        // Вертикальные стрелки отличают сортировку от воронки
                        // фильтра; нестандартный порядок подсвечен основным цветом.
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(
                                Icons.Filled.SwapVert,
                                contentDescription = stringResource(R.string.debts_sort_cd),
                                tint = if (state.sort != DebtsSort.NAME) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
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
                                        if (option == state.sort) {
                                            // Выбранный вариант сортировки
                                            // помечен основным цветом выделения.
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            DebtsSpeedDial(state = dialState)
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                // Экранные инсеты долгового списка — общие токены DebtStyle:
                // 16dp по бокам и сверху; снизу — зазор под speed dial, чтобы
                // последняя карточка не уходила под кнопку.
                contentPadding = PaddingValues(
                    start = DebtStyle.inset,
                    top = DebtStyle.inset,
                    end = DebtStyle.inset,
                    bottom = 104.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(DebtStyle.gap),
            ) {
                if (allSettled) {
                    // Все долги закрыты: сводки с нулями не рисуем —
                    // компактная сводка с нейтральной галочкой.
                    item(key = "all-settled") { SettledOnlySummary() }
                } else if (!allEmpty) {
                    item(key = "summary") {
                        Column {
                            DebtsSummaryCard(
                                totals = state.totals,
                                currencySymbols = state.currencySymbols,
                                financeColors = financeColors,
                                modifier = Modifier
                                    .fillMaxWidth(),
                            )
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
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }

                if (filteredEmpty) {
                    item(key = "filter-empty") {
                        FilteredEmptyState(state.sideFilter) { onSelectSideFilter(DebtsSideFilter.ALL) }
                    }
                }

                state.rows.forEach { row ->
                    item(key = "open:" + row.counterparty.id) {
                        DebtsRowCard(
                            row = row,
                            currencySymbols = state.currencySymbols,
                            financeColors = financeColors,
                            muted = false,
                            hideSettledLabel = false,
                            onClick = { onCounterpartyClick(row.counterparty.id) },
                            onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                        )
                    }
                }

                // Холодный старт: до первой эмиссии из БД список грузится, а не «пуст».
                if (state.isLoading) {
                    item(key = "loading") { LoadingState() }
                }

                // Пустое состояние показываем только когда загрузка закончилась,
                // иначе на холодном старте «пусто» и «грузим» показываются вместе.
                if (allEmpty && !state.isLoading) {
                    item(key = "empty") { EmptyDebtsState() }
                }

                if (state.settled.isNotEmpty()) {
                    item(key = "settled") {
                        SettledSection(state, showSettled) { showSettled = !showSettled }
                    }
                    if (showSettled) {
                        state.settled.forEach { row ->
                            item(key = "settled:" + row.counterparty.id) {
                                DebtsRowCard(
                                    row = row,
                                    currencySymbols = state.currencySymbols,
                                    financeColors = financeColors,
                                    muted = false,
                                    hideSettledLabel = true,
                                    onClick = { onCounterpartyClick(row.counterparty.id) },
                                    onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                                )
                            }
                        }
                    }
                }
                if (state.archived.isNotEmpty()) {
                    item(key = "archive") {
                        Text(
                            stringResource(R.string.debts_section_archive),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                        )
                    }
                    state.archived.forEach { row ->
                        item(key = "arch:" + row.counterparty.id) {
                            DebtsRowCard(
                                row = row,
                                currencySymbols = state.currencySymbols,
                                financeColors = financeColors,
                                muted = true,
                                hideSettledLabel = false,
                                onClick = { onCounterpartyClick(row.counterparty.id) },
                                onEditClick = { onEditCounterpartyClick(row.counterparty.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Полноэкранный оверлей диал: рисуется в том же окне поверх Scaffold'а —
    // без сабокон, в тех же координатах, в которых измерена кнопка.
    DebtsSpeedDialOverlay(actions = dialActions, state = dialState)

    if (showFilterSheet) {
        DebtsFilterSheet(
            selected = state.sideFilter,
            counts = state.sideFilterCounts,
            onSelect = { option ->
                onSelectSideFilter(option)
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }
}

/**
 * Сводка: одна тонированная карточка на валюту за раз. Две равные стороны
 * «должны мне / должен я» со стрелками направления и нетто под чертой;
 * несколько валют — компактный пейджер с кодом валюты и стрелками.
 */
@Composable
private fun DebtsSummaryCard(
    totals: DebtsTotals,
    currencySymbols: Map<String, String>,
    financeColors: FinanceColors,
    modifier: Modifier = Modifier,
) {
    val currencies = summaryCurrencyOrder(totals)
    val pagerState = rememberPagerState(pageCount = { currencies.size })
    val scope = rememberCoroutineScope()
    Card(
        modifier = modifier,
        shape = DebtStyle.cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(DebtStyle.inset),
            verticalArrangement = Arrangement.spacedBy(DebtStyle.gap),
        ) {
            // Код видимой валюты; стрелки перелистывания — только когда валют несколько.
            val visibleCode = currencies.getOrElse(pagerState.currentPage) { currencies.first() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (currencies.size > 1) {
                    IconButton(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        },
                        enabled = pagerState.currentPage > 0,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.analysis_prev_period_cd),
                        )
                    }
                }
                Text(
                    text = visibleCode,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = if (currencies.size > 1) Modifier.weight(1f) else Modifier.fillMaxWidth(),
                )
                if (currencies.size > 1) {
                    IconButton(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        },
                        enabled = pagerState.currentPage < currencies.lastIndex,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.analysis_next_period_cd),
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val code = currencies[page]
                val net = (totals.owedToMe[code] ?: 0L) - (totals.owedByMe[code] ?: 0L)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DebtStyle.gap),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        // Направление как во всём долговом интерфейсе: вверх —
                        // дал в долг («мне должны»), вниз — взял в долг
                        // («я должен»); стрелка тонирована стороной долга,
                        // подпись нейтральная, сумма того же финансового тона.
                        SummarySide(
                            labelRes = R.string.debts_total_owed_to_me,
                            icon = Icons.Filled.ArrowUpward,
                            minor = totals.owedToMe[code],
                            currencyCode = code,
                            currencySymbols = currencySymbols,
                            amountColor = financeColors.income,
                            modifier = Modifier.weight(1f),
                        )
                        SummarySide(
                            labelRes = R.string.debts_total_owed_by_me,
                            icon = Icons.Filled.ArrowDownward,
                            minor = totals.owedByMe[code],
                            currencyCode = code,
                            currencySymbols = currencySymbols,
                            amountColor = financeColors.expense,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider()
                    // Нетто по валюте: положительный — должны мне (зелёный),
                    // отрицательный — должен я (красный), ноль — прочерк.
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.debts_list_net),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // Нетто — та же строка баланса, что и стороны выше:
                            // финансовый тон и единый табличный стиль сумм.
                            Text(
                                text = when {
                                    net > 0L -> stringResource(
                                        R.string.debts_amount_in,
                                        AmountFormat.withCurrency(net, currencySymbols[code] ?: code),
                                    )
                                    net < 0L -> stringResource(
                                        R.string.debts_amount_out,
                                        AmountFormat.withCurrency(abs(net), currencySymbols[code] ?: code),
                                    )
                                    else -> stringResource(R.string.debts_total_none)
                                },
                                style = DebtStyle.amount,
                                color = when {
                                    net > 0L -> financeColors.income
                                    net < 0L -> financeColors.expense
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Одна сторона сводки: направление со стрелкой и подпись, сумма того же
 * финансового тона, что и остатки строк; долга в эту сторону нет —
 * серый прочерк вместо суммы. Стрелка тонирована стороной долга, как
 * у аватарных бейджей: зелёный — «мне должны», красный — «я должен».
 */
@Composable
private fun SummarySide(
    labelRes: Int,
    icon: ImageVector,
    minor: Long?,
    currencyCode: String,
    currencySymbols: Map<String, String>,
    amountColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                // Стрелка направления — стороной долга: зелёной или красной,
                // как бейдж направления на аватаре; подпись остаётся нейтральной.
                tint = amountColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = if (minor == null) {
                stringResource(R.string.debts_total_none)
            } else {
                AmountFormat.withCurrency(minor, currencySymbols[currencyCode] ?: currencyCode)
            },
            style = DebtStyle.amount,
            color = if (minor == null) MaterialTheme.colorScheme.onSurfaceVariant else amountColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Валюты сводки: сначала те, где суммарно по двум сторонам больше. */
private fun summaryCurrencyOrder(totals: DebtsTotals): List<String> = (totals.owedToMe.keys + totals.owedByMe.keys)
    .distinct()
    .sortedWith(
        compareByDescending<String> { code ->
            (totals.owedToMe[code] ?: 0L) + (totals.owedByMe[code] ?: 0L)
        }.thenBy { it },
    )

/**
 * Тупик активного фильтра: под «Мне должны»/«Я должен» не осталось открытых
 * строк, даже когда секции закрытых и архивных непусты. Название фильтра,
 * пояснение и кнопка сброса вместо немого пустого экрана.
 */
@Composable
private fun FilteredEmptyState(filter: DebtsSideFilter, onReset: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .widthIn(max = 320.dp),
    ) {
        Text(
            text = stringResource(filter.labelRes()),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.debts_filter_extra_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        TextButton(onClick = onReset) {
            Text(stringResource(R.string.analysis_reset))
        }
    }
}

/**
 * Только закрытые контрагенты: компактная сводка вместо большой пустотной
 * карточки — галочка, заголовок и подсказка в одной строке. Иконка
 * нейтральная: финансовые тона применяются только к суммам.
 */
@Composable
private fun SettledOnlySummary() {
    Card(
        shape = DebtStyle.cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(DebtStyle.inset),
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Column {
                Text(
                    text = stringResource(R.string.debts_list_all_settled_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.debts_list_all_settled_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Свёрнутая секция «Закрытые»: контрагенты с нулём во всех валютах. */
@Composable
private fun SettledSection(state: DebtsUiState, expanded: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "settledChevron",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                // Таргет раскрытия — стандартные 48dp: строка секции и так кликабельна.
                .heightIn(min = 48.dp)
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
    }
}

/**
 * Строка контрагента: общий аватар контрагента с бейджем направления
 * в углу (архив — приглушённый аватар без бейджа), нейтральное имя на всю
 * ширину колонки и одна опорная строка (просрочка, направление или последняя
 * активность) под ним; знаковые суммы справа собраны в группу, выровненную
 * по правому краю. На узкой ширине суммы
 * переносятся под имя, а не обрезаются. Карандаша нет: тап открывает
 * историю, долгий тап правит контрагента; подпись действия озвучивается,
 * а в меню действий специальных возможностей «Правка» тоже доступна
 * (semantics customActions).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DebtsRowCard(
    row: DebtsRow,
    currencySymbols: Map<String, String>,
    financeColors: FinanceColors,
    muted: Boolean,
    hideSettledLabel: Boolean,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
) {
    val display = debtsRowDisplay(row.balances)
    val editLabel = stringResource(R.string.common_edit)
    // Бейдж направления в углу аватара: архив приглушён и без бейджа.
    val tone = if (muted) DebtsTone.NEUTRAL else display.tone
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onEditClick,
                onLongClickLabel = editLabel,
            )
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(editLabel) {
                        onEditClick()
                        true
                    },
                )
            },
        shape = DebtStyle.cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // Узкая ширина (маленький телефон, сплит-скрин): суммы уходят
            // под имя, а не зажимают его; на обычной ширине — колонка справа.
            val stacked = maxWidth < 320.dp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DebtStyle.inset),
            ) {
                Box {
                    // Общий аватар контрагента: выбранные иконка и цвет —
                    // реактивно из локальных предпочтений устройства; архив
                    // приглушён нейтральным ключом палитры, без выбора цвета.
                    if (muted) {
                        CounterpartyAvatar(
                            id = row.counterparty.id,
                            name = row.counterparty.name,
                            pref = CounterpartyIconPref(colorKey = CategoryPalette.DEFAULT_KEY),
                        )
                    } else {
                        CounterpartyAvatar(
                            id = row.counterparty.id,
                            name = row.counterparty.name,
                        )
                    }
                    // Стрелка вверх — долг был выдан («контрагент должен»),
                    // вниз — взят («я должен»); тон стрелки — сторона долга:
                    // зелёный или красный, как у сумм.
                    when (tone) {
                        DebtsTone.POSITIVE -> DirectionBadge(
                            Icons.Filled.ArrowUpward,
                            tint = financeColors.income,
                            contentDescription = stringResource(R.string.debts_direction_they_owe),
                        )
                        DebtsTone.NEGATIVE -> DirectionBadge(
                            Icons.Filled.ArrowDownward,
                            tint = financeColors.expense,
                            contentDescription = stringResource(R.string.debts_direction_i_owe),
                        )
                        DebtsTone.NEUTRAL -> Unit
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = row.counterparty.name,
                        style = MaterialTheme.typography.bodyLarge,
                        // Нейтральное имя на всю ширину колонки: бейдж просрочки
                        // больше не зажимает его в одну строку.
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    RowSupportingLine(
                        display = display,
                        overdue = row.overdue,
                        muted = muted,
                        hideSettledLabel = hideSettledLabel,
                        lastActivity = row.lastActivity,
                        currencySymbols = currencySymbols,
                    )
                    if (stacked) {
                        RowAmounts(
                            display = display,
                            currencySymbols = currencySymbols,
                            financeColors = financeColors,
                            muted = muted,
                            endAligned = true,
                        )
                    }
                }
                if (!stacked && display.parts.isNotEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        RowAmounts(
                            display = display,
                            currencySymbols = currencySymbols,
                            financeColors = financeColors,
                            muted = muted,
                            endAligned = false,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Опорная строка под именем: просрочка — ошибочным цветом отдельной строкой,
 * закрытый остаток — дата и сумма последней активности (деньгами или
 * корректировкой) в её собственной валюте, одна сторона долга — направление
 * словами один раз («Вам должны» / «Вы должны») нейтральным цветом
 * метаданных: финансовый тон остаётся только у сумм. В смешанной строке
 * направление по каждой валюте словами не повторяется: его роль играют
 * знаки и цвет сумм, а для озвучки оно передаётся в описаниях доступности
 * [RowAmounts].
 */
@Composable
private fun RowSupportingLine(
    display: DebtsRowDisplay,
    overdue: Boolean,
    muted: Boolean,
    hideSettledLabel: Boolean,
    lastActivity: DebtsLastActivity?,
    currencySymbols: Map<String, String>,
) {
    val parts = display.parts
    when {
        // В секции «Закрытые» подпись дублировала бы заголовок секции:
        // вместо неё — последняя активность, если она известна (для строк
        // без долговых операций активности нет).
        display.settled && hideSettledLabel -> {
            if (lastActivity != null) {
                SettledLastActivityText(lastActivity, currencySymbols)
            }
        }
        display.settled -> Text(
            text = stringResource(R.string.debts_row_settled),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Просрочен срок возврата: пометка ошибочным цветом, имя остаётся
        // нейтральным и занимает всю ширину.
        overdue && !muted -> Text(
            text = stringResource(R.string.debts_overdue),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
        )
        // Одна сторона во всех валютах: направление словами один раз,
        // нейтральный цвет метаданных — вне сумм финансовые тона не применяются.
        parts.isNotEmpty() && parts.all { it.textRes == parts.first().textRes } -> {
            val owedToMe = parts.first().textRes == R.string.debts_row_owed_to_me
            Text(
                text = stringResource(
                    if (owedToMe) {
                        R.string.debts_detail_owed_to_me_label
                    } else {
                        R.string.debts_detail_owed_by_me_label
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Дата и сумма последней активности закрытого контрагента: локальная дата
 * телефона и исходная валюта самой записи — операция считается в валюте
 * счёта, корректировка несёт валюту сама; суммы разных валют не смешиваются.
 */
@Composable
private fun SettledLastActivityText(
    activity: DebtsLastActivity,
    currencySymbols: Map<String, String>,
) {
    // Локальная дата автора записи может прийти из другого часового пояса:
    // показываем по зоне телефона, как договорено для дней и месяцев.
    val zone = remember { ZoneId.systemDefault() }
    val dateText = LocalizedDates.mediumDate(
        Instant.ofEpochMilli(activity.dateMillis).atZone(zone).toLocalDate(),
    )
    val amountText = debtAmount(
        activity.amountMinor,
        debtDisplaySymbol(activity.currencyCode, currencySymbols[activity.currencyCode] ?: activity.currencyCode),
    )
    Text(
        text = stringResource(R.string.debts_list_extra_settled_last_activity, dateText, amountText),
        style = DebtStyle.amountSecondary,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Суммы строки по валютам: знаки прихода и ухода — строковые ресурсы с
 * форматированной суммой, цвет — сторона долга; в архиве — серый.
 * Направление видно и по знаку, и по цвету, дополнительные иконки рядом
 * не нужны; словами оно больше не дублируется, вместо этого каждая сумма
 * несёт его в описании доступности — озвучка не теряет информацию.
 */
@Composable
private fun RowAmounts(
    display: DebtsRowDisplay,
    currencySymbols: Map<String, String>,
    financeColors: FinanceColors,
    muted: Boolean,
    endAligned: Boolean,
) {
    display.parts.forEach { part ->
        val amount = debtAmount(
            part.amountMinor,
            debtDisplaySymbol(part.currencyCode, currencySymbols[part.currencyCode] ?: part.currencyCode),
        )
        val owedToMe = part.textRes == R.string.debts_row_owed_to_me
        val signed = if (owedToMe) {
            stringResource(R.string.debts_amount_in, amount)
        } else {
            stringResource(R.string.debts_amount_out, amount)
        }
        // Озвучка суммы полным предложением из ресурса стороны долга:
        // «Вам должны 1 000 ₽» / «Вы должны 1 000 ₽» без склейки строк.
        val description = stringResource(part.textRes, amount)
        Text(
            text = signed,
            // Единый табличный стиль сумм долгов: выравнивание цифр
            // не «прыгает» между строками и валютами.
            style = DebtStyle.amount,
            color = when {
                muted -> MaterialTheme.colorScheme.onSurfaceVariant
                owedToMe -> financeColors.income
                else -> financeColors.expense
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (endAligned) TextAlign.End else null,
            modifier = (if (endAligned) Modifier.fillMaxWidth() else Modifier)
                .semantics { contentDescription = description },
        )
    }
}

/**
 * Малый бейдж направления в углу аватара: стрелка стороной долга — зелёной
 * («должен контрагент») или красной («должен я») — на чистой поверхности;
 * фон выделяется на любом цвете аватара, стрелка читается и в светлой,
 * и в тёмной теме.
 */
@Composable
private fun BoxScope.DirectionBadge(
    icon: ImageVector,
    tint: Color,
    contentDescription: String,
) {
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(18.dp)
            .background(MaterialTheme.colorScheme.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
    }
}

/** Холодный старт: список грузится, а не «пуст». */
@Composable
private fun LoadingState() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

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

/* ----------------------------------- Previews ----------------------------------- */

private val PreviewSymbols = mapOf("RUB" to "₽", "VND" to "₫")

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

/** Состояние из трех секций строк; итоги считаются по всем, как в модели. */
private fun previewState(
    open: List<DebtsRow> = emptyList(),
    settled: List<DebtsRow> = emptyList(),
    archived: List<DebtsRow> = emptyList(),
): DebtsUiState {
    val all = open + settled + archived
    return DebtsUiState(
        rows = open,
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
    )
}

/**
 * Состояние с включённым фильтром стороны: открытых строк под фильтр нет, а
 * закрытая секция есть — тупик фильтра показывается и при закрытых строках.
 */
private fun previewFilteredState(filter: DebtsSideFilter): DebtsUiState =
    previewState(
        settled = listOf(previewRow("4", "Борис Смирнов", "RUB" to 0)),
    ).copy(sideFilter = filter)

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
@Composable
private fun PreviewMixedBalances() {
    val state = previewState(
        open = listOf(
            previewRow("1", "Аня Петрова", "RUB" to 100_000_00, "VND" to 500_000_00),
            previewRow("2", "ООО Ромашка", "RUB" to -30_000_00, overdue = true),
            previewRow("3", "Мария Соколова", "RUB" to 40_000_00, "VND" to -50_000_00),
        ),
        settled = listOf(previewRow("4", "Борис Смирнов", "RUB" to 0)),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

@Preview(name = "Всё закрыто / light", showBackground = true)
@Composable
private fun PreviewAllSettled() {
    val closedRecently = previewRow("1", "Аня Петрова", "RUB" to 0).copy(
        lastActivity = DebtsLastActivity(
            dateMillis = LocalDate.of(2026, 12, 15).atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli(),
            amountMinor = 100_000_00,
            currencyCode = "RUB",
        ),
    )
    val state = previewState(
        settled = listOf(
            closedRecently,
            previewRow("2", "ООО Ромашка", "VND" to 0),
        ),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

@Preview(name = "Архив и закрытые / light", showBackground = true)
@Composable
private fun PreviewWithArchive() {
    val state = previewState(
        open = listOf(previewRow("1", "Аня Петрова", "RUB" to 100_000_00)),
        settled = listOf(previewRow("3", "Борис Смирнов", "RUB" to 0)),
        archived = listOf(previewRow("4", "ООО Ромашка", "VND" to -70_000_00)),
    )
    ExpeysiTheme { PreviewDebtsContent(state) }
}

@Preview(name = "Пусто / light", showBackground = true)
@Composable
private fun PreviewEmptyState() {
    ExpeysiTheme { PreviewDebtsContent(state = previewState()) }
}

@Preview(name = "Тупик фильтра / light", showBackground = true)
@Composable
private fun PreviewFilteredEmpty() {
    // Все должны мне: под фильтр «должен я» строки не попадают.
    ExpeysiTheme { PreviewDebtsContent(state = previewFilteredState(DebtsSideFilter.OWED_BY_ME)) }
}
