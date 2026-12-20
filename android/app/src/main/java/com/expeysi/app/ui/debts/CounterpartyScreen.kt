package com.expeysi.app.ui.debts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.common.DayGroupHeader
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtCurrencySummary
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtDueStatus
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryRow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistorySign
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryTone
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.debtKindLabelRes
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.debtRowSemantics
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.fold
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.isRunningBalanceVisible
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.FinanceColors
import com.expeysi.app.ui.theme.LocalFinanceColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val dueDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy")
private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM")
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Локальная дата в человеческом виде: «3 декабря 2026». */
private fun dateText(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate().format(dueDateFormatter)

/** Детали контрагента: сводка по валютам, действия FAB и история операций. */
@Composable
fun CounterpartyScreen(
    onBack: () -> Unit,
    onOperationClick: (String) -> Unit,
    onAdjustmentClick: (String) -> Unit,
    onLendClick: (lend: Boolean, currency: String) -> Unit,
    onRepayClick: (direction: DebtDirection, currency: String, amount: Long, fullBalance: Long) -> Unit,
    viewModel: CounterpartyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val debtClosed by viewModel.debtClosed.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val debtClosedMessage = stringResource(R.string.counterparty_debt_closed)
    val undoLabel = stringResource(R.string.common_undo)

    LaunchedEffect(debtClosed) {
        val event = debtClosed ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = debtClosedMessage,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.undoDebtClose()
        }
        viewModel.consumeDebtClosed()
    }

    CounterpartyContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onOperationClick = onOperationClick,
        onAdjustmentClick = onAdjustmentClick,
        onLendClick = onLendClick,
        onRepayClick = onRepayClick,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CounterpartyContent(
    state: CounterpartyUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOperationClick: (String) -> Unit,
    onAdjustmentClick: (String) -> Unit,
    onLendClick: (lend: Boolean, currency: String) -> Unit,
    onRepayClick: (direction: DebtDirection, currency: String, amount: Long, fullBalance: Long) -> Unit,
    initialCurrencyFilter: String = "",
) {
    val financeColors = LocalFinanceColors.current
    val counterparty = state.counterparty
    val repay: (DebtCurrencySummary) -> Unit = { target ->
        onRepayClick(
            if (target.balanceMinor > 0L) DebtDirection.IN else DebtDirection.OUT,
            target.currencyCode,
            0L,
            abs(target.balanceMinor),
        )
    }
    // Фильтр истории по валюте: выбирается в карточке сводки; пустая строка — нет фильтра.
    var currencyFilter by rememberSaveable { mutableStateOf(initialCurrencyFilter) }

    DebtScaffold(
        state = state,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        actions = { dismiss ->
            DebtActions(
                currencyFilter = currencyFilter,
                onDismiss = dismiss,
                onLendClick = onLendClick,
            )
        },
    ) { innerPadding ->
        if (counterparty == null) {
            // Контрагент удалён на другом устройстве: экран пуст сразу после синка.
            Box(modifier = Modifier.padding(innerPadding))
            return@DebtScaffold
        }
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        // Строки истории с учётом фильтра.
        val rows = if (currencyFilter.isEmpty()) {
            state.history
        } else {
            state.history.filter { it.op.currencyCode == currencyFilter }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 600.dp),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp),
            ) {
                if (counterparty.archived) {
                    item(key = "archived") {
                        Text(
                            stringResource(R.string.counterparty_archived_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }

                if (state.summaries.isNotEmpty()) {
                    item(key = "summary") {
                        SummaryCard(
                            state = state,
                            financeColors = financeColors,
                            selectedCurrency = currencyFilter,
                            onSelectCurrency = { code -> currencyFilter = if (currencyFilter == code) "" else code },
                            onRepay = repay,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                }

                // Активный фильтр виден, пока выбрана валюта; крестик снимает.
                if (currencyFilter.isNotEmpty()) {
                    item(key = "filter") {
                        ActiveFilterChip(
                            currencyCode = currencyFilter,
                            currencySymbols = state.currencySymbols,
                            onClear = { currencyFilter = "" },
                        )
                    }
                }

                // Группировка по дню: стик-заголовки как в ленте «Операций»,
                // без дневных итогов — в дне могут быть смешаны валюты.
                rows.groupBy { row ->
                    Instant.ofEpochMilli(row.op.date).atZone(zone).toLocalDate()
                }.forEach { (date, dayRows) ->
                    stickyHeader(key = "date-$date") {
                        DayGroupHeader(
                            dateLabel = when (date) {
                                today -> stringResource(R.string.home_today)
                                today.minusDays(1) -> stringResource(R.string.home_yesterday)
                                else -> date.format(dayFormatter)
                            },
                            incomeMinor = 0L,
                            expenseMinor = 0L,
                            currencySymbol = "",
                            totalText = "",
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                    dayRows.forEachIndexed { index, row ->
                        item(key = row.op.id) {
                            Column(modifier = Modifier.animateItem()) {
                                // Плоские строки с разделителями, как в ленте «Операций».
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                HistoryRow(
                                    row = row,
                                    currencySymbols = state.currencySymbols,
                                    financeColors = financeColors,
                                    onClick = {
                                        if (row.op.isAdjustment) {
                                            onAdjustmentClick(row.op.id)
                                        } else {
                                            onOperationClick(row.op.id)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                if (rows.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.counterparty_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CounterpartyTopBar(
    state: CounterpartyUiState,
    onBack: () -> Unit,
) {
    val counterparty = state.counterparty
    TopAppBar(
        title = {
            Column {
                Text(
                    counterparty?.name.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Подсказка под именем: только когда операции уже есть;
                // долг закрыт — вместо «Долг с …» дата закрытия.
                val firstDate = state.firstDate
                if (firstDate != null) {
                    val closed = state.closingDate?.let(::dateText)
                    Text(
                        text = if (closed != null) {
                            stringResource(R.string.counterparty_settled_date, closed)
                        } else {
                            stringResource(R.string.counterparty_subtitle_since, dateText(firstDate))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
    )
}

/**
 * Карточка сводки: строка на каждую валюту пары, по убыванию модуля
 * остатка. Шапка-сторона — пока весь открытый долг на одной стороне;
 * стороны смешаны — подпись в каждой строке. Валют больше трёх —
 * список свёрнут. Всё закрыто — одна строка с датой закрытия.
 */
@Composable
private fun SummaryCard(
    state: CounterpartyUiState,
    financeColors: FinanceColors,
    selectedCurrency: String,
    onSelectCurrency: (String) -> Unit,
    onRepay: (DebtCurrencySummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            val open = state.summaries.filterNot { it.isSettled }
            if (open.isEmpty()) {
                // Все пары закрыты: карточка схлопывается в одну строку.
                Text(
                    stringResource(
                        R.string.counterparty_settled_date,
                        dateText(state.closingDate ?: 0L),
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // Шапка-сторона видна, пока весь открытый долг на одной стороне.
                val sameSide = open.all { it.balanceMinor > 0L } || open.all { it.balanceMinor < 0L }
                if (sameSide) {
                    Text(
                        stringResource(
                            if (open.first().balanceMinor > 0L) {
                                R.string.debts_filter_to_me
                            } else {
                                R.string.debts_filter_by_me
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                    )
                }
                var expanded by rememberSaveable { mutableStateOf(false) }
                val visibleCount = if (expanded) state.summaries.size else 3
                state.summaries.take(visibleCount).forEachIndexed { index, summary ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                    CurrencyRow(
                        summary = summary,
                        currencySymbols = state.currencySymbols,
                        financeColors = financeColors,
                        // Одна валюта — фильтра нет, строка не кликабельна.
                        selectable = state.summaries.size >= 2,
                        selected = selectedCurrency == summary.currencyCode,
                        showSideLabel = !sameSide,
                        onSelect = { onSelectCurrency(summary.currencyCode) },
                        onRepay = onRepay,
                    )
                }
                if (state.summaries.size > 3) {
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(
                            if (expanded) {
                                stringResource(R.string.counterparty_show_less)
                            } else {
                                stringResource(R.string.counterparty_more_currencies, state.summaries.size - 3)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Строка валюты в карточке: остаток с подписями хода и срока, справа компактное действие. */
@Composable
private fun CurrencyRow(
    summary: DebtCurrencySummary,
    currencySymbols: Map<String, String>,
    financeColors: FinanceColors,
    selectable: Boolean,
    selected: Boolean,
    showSideLabel: Boolean,
    onSelect: () -> Unit,
    onRepay: (DebtCurrencySummary) -> Unit,
) {
    val symbol = currencySymbols[summary.currencyCode] ?: summary.currencyCode
    val filterCd = stringResource(R.string.counterparty_filter_by_currency, summary.currencyCode)
    val owesYou = summary.balanceMinor > 0L
    val sideColor = if (owesYou) financeColors.income else financeColors.expense
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
            .then(
                if (selectable) {
                    Modifier
                        .semantics { contentDescription = filterCd }
                        .selectable(selected = selected, onClick = onSelect)
                } else {
                    Modifier
                },
            )
            .padding(start = 16.dp, end = 8.dp),
    ) {
        Text(
            text = summary.currencyCode,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(end = 12.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small)
                .widthIn(min = 44.dp)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
        Column(
            modifier = Modifier.weight(1f).padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (summary.isSettled) {
                // Закрытая валюта: без бара и действий.
                Text(
                    stringResource(R.string.debts_row_settled),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                summary.closingDate?.let { date ->
                    Text(
                        dateText(date),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                if (showSideLabel) {
                    Text(
                        stringResource(if (owesYou) R.string.debts_filter_to_me else R.string.debts_filter_by_me),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = AmountFormat.withCurrency(abs(summary.balanceMinor), symbol),
                    style = MaterialTheme.typography.titleMedium,
                    color = sideColor,
                )
                summary.pairDue?.let { due ->
                    // Срок пары: просрочен — красным, ещё не прошёл — приглушённо.
                    val overdue = due.overdueDays > 0
                    Text(
                        text = if (overdue) {
                            pluralStringResource(
                                R.plurals.counterparty_overdue_days,
                                due.overdueDays,
                                due.overdueDays,
                            )
                        } else {
                            stringResource(R.string.counterparty_due_date, dateText(due.dueDate))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (overdue) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                // Детали платежей доступны в истории по нажатию на валюту.
                val progress = summary.repaidProgress
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = sideColor,
                        trackColor = sideColor.copy(alpha = 0.18f),
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                    )
                }
            }
        }
        if (!summary.isSettled) {
            // Погашение по этой валюте: направление и остаток известны,
            // валюта предвыбрана, поле суммы пустое — чип «Весь остаток».
            TextButton(
                onClick = { onRepay(summary) },
                modifier = Modifier.padding(start = 4.dp).heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(
                        if (owesYou) R.string.counterparty_action_receive else R.string.debts_action_repay,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DebtScaffold(
    state: CounterpartyUiState,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    actions: @Composable (dismiss: () -> Boolean) -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    var expanded by rememberSaveable(state.counterparty?.id) { mutableStateOf(false) }
    val visibility = remember(state.counterparty?.id) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val menuActive = expanded || visibility.currentState || !visibility.isIdle
    val rotation by animateFloatAsState(if (expanded) 45f else 0f, label = "fabRotation")
    BackHandler(enabled = menuActive) { expanded = false }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = if (menuActive) Modifier.clearAndSetSemantics {} else Modifier,
            topBar = { CounterpartyTopBar(state = state, onBack = onBack) },
            // Резервируем место над кнопкой для Snackbar.
            floatingActionButton = { Spacer(Modifier.size(56.dp)) },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            content = content,
        )
        if (state.counterparty == null) return@Box
        if (menuActive) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clearAndSetSemantics {}
                    .clickable(interactionSource = null, indication = null) { expanded = false },
            )
        }
        Box(
            modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(16.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            AnimatedVisibility(
                visibleState = visibility,
                modifier = Modifier.padding(bottom = 68.dp),
                enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
            ) {
                actions {
                    val wasOpen = expanded
                    expanded = false
                    wasOpen
                }
            }
            FloatingActionButton(
                onClick = { if (expanded || visibility.isIdle) expanded = !expanded },
                shape = CircleShape,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = stringResource(if (expanded) R.string.debts_close_actions else R.string.debts_add_cd),
                    modifier = Modifier.rotate(rotation),
                )
            }
        }
    }
}

@Composable
private fun DebtActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        shape = CircleShape,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun DebtActions(
    currencyFilter: String,
    onDismiss: () -> Boolean,
    onLendClick: (lend: Boolean, currency: String) -> Unit,
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState(), reverseScrolling = true),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DebtActionButton(Icons.AutoMirrored.Filled.CallMade, stringResource(R.string.debts_action_lend)) {
            if (!onDismiss()) return@DebtActionButton
            onLendClick(true, currencyFilter)
        }
        DebtActionButton(Icons.Filled.CallReceived, stringResource(R.string.debts_action_borrow)) {
            if (!onDismiss()) return@DebtActionButton
            onLendClick(false, currencyFilter)
        }
    }
}

/** Чип активного фильтра валют: «Показано: ₽ ×»; крестик снимает фильтр. */
@Composable
private fun ActiveFilterChip(
    currencyCode: String,
    currencySymbols: Map<String, String>,
    onClear: () -> Unit,
) {
    FilterChip(
        selected = true,
        onClick = onClear,
        label = {
            Text(stringResource(R.string.counterparty_showing, currencySymbols[currencyCode] ?: currencyCode))
        },
        trailingIcon = {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.counterparty_filter_clear_cd),
            )
        },
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

/**
 * Строка истории: смысловая иконка по виду операции, под названием время,
 * заметка и отметка срока; справа знаковая сумма, а ниже — бегущий остаток,
 * когда он отличается от суммы строки. Знак и цвет — по вкладу в остаток.
 */
@Composable
private fun HistoryRow(
    row: DebtHistoryRow,
    currencySymbols: Map<String, String>,
    financeColors: FinanceColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val semantics = debtRowSemantics(row.op.kind, row.op.deltaMinor)
    val color = when (semantics.tone) {
        DebtHistoryTone.POSITIVE -> financeColors.income
        DebtHistoryTone.NEGATIVE -> financeColors.expense
        DebtHistoryTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        DebtIcon(icon = historyIcon(row.op.kind), tint = color)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(debtKindLabelRes(row.op.kind)),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = rowSubtitle(row),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            val symbol = currencySymbols[row.op.currencyCode] ?: row.op.currencyCode
            Text(
                text = amountText(semantics.sign, abs(row.op.deltaMinor), symbol),
                style = MaterialTheme.typography.titleMedium,
                color = color,
            )
            // Первая операция не повторяет себя: остаток равен её сумме.
            if (isRunningBalanceVisible(semantics.sign, row.op.deltaMinor, row.runningBalanceMinor)) {
                Text(
                    text = stringResource(
                        R.string.counterparty_row_balance,
                        balanceText(row.runningBalanceMinor, symbol),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Подпись строки: время · заметка · отметка срока (просрочка — цветом ошибки). */
@Composable
private fun rowSubtitle(row: DebtHistoryRow) = buildAnnotatedString {
    val timeText = Instant.ofEpochMilli(row.op.date)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(timeFormatter)
    // Только время: дата уже в стик-заголовке дня.
    append(listOfNotNull(timeText, row.op.note.trim().takeIf { it.isNotBlank() }).joinToString(" · "))
    when (val status = row.dueStatus) {
        is DebtDueStatus.Open -> if (status.overdueDays > 0) {
            append(" · ")
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) {
                append(
                    pluralStringResource(
                        R.plurals.counterparty_overdue_days,
                        status.overdueDays,
                        status.overdueDays,
                    ),
                )
            }
        }
        is DebtDueStatus.Closed -> {
            append(" · ")
            when {
                status.daysDelta == 0 -> append(stringResource(R.string.counterparty_closed_on_time))
                status.daysDelta < 0 -> {
                    val early = abs(status.daysDelta)
                    append(pluralStringResource(R.plurals.counterparty_closed_early, early, early))
                }
                else -> append(pluralStringResource(R.plurals.counterparty_closed_late, status.daysDelta, status.daysDelta))
            }
        }
        null -> Unit
    }
}

private fun historyIcon(kind: DebtOpKind): ImageVector = when (kind) {
    DebtOpKind.WRITE_OFF -> Icons.Filled.Block
    DebtOpKind.OPENING_BALANCE -> Icons.Filled.Flag
    DebtOpKind.REPAY_IN -> Icons.Filled.CallReceived
    DebtOpKind.REPAY_OUT -> Icons.AutoMirrored.Filled.CallMade
    DebtOpKind.LEND, DebtOpKind.BORROW -> Icons.Filled.Handshake
}

/** Знаковая сумма: «+», «−» или без знака, когда наличных нет. */
private fun amountText(sign: DebtHistorySign?, minor: Long, symbol: String): String = when (sign) {
    DebtHistorySign.PLUS -> "+"
    DebtHistorySign.MINUS -> "\u2212"
    null -> ""
} + AmountFormat.withCurrency(minor, symbol)

/** Бегущий остаток с символом валюты: минус у долга «я должен», плюс опускается. */
private fun balanceText(minor: Long, symbol: String): String = if (minor < 0) {
    "\u2212" + AmountFormat.withCurrency(abs(minor), symbol)
} else {
    AmountFormat.withCurrency(minor, symbol)
}

/* --------------------------------- Previews --------------------------------- */

private const val PREVIEW_CURRENCY = "RUB"
private val PREVIEW_SYMBOLS = mapOf("RUB" to "₽", "USD" to "$", "EUR" to "€", "VND" to "₫")

/** Момент превью: daysAgo дней назад (отрицательное — в будущем) в час:минуту. */
private fun previewInstant(
    daysAgo: Long,
    hour: Int,
    minute: Int,
): Long = LocalDate.now()
    .minusDays(daysAgo)
    .atTime(hour, minute)
    .atZone(ZoneId.systemDefault())
    .toInstant()
    .toEpochMilli()

/** Срок превью в полночь: daysAgo дней назад (отрицательное — в будущем). */
private fun previewDue(daysAgo: Long): Long = LocalDate.now()
    .minusDays(daysAgo)
    .atStartOfDay(ZoneId.systemDefault())
    .toInstant()
    .toEpochMilli()

private fun previewOp(
    id: String,
    date: Long,
    kind: DebtOpKind,
    deltaMinor: Long,
    note: String = "",
    dueDate: Long? = null,
    currency: String = PREVIEW_CURRENCY,
) = DebtOp(
    id = id,
    isAdjustment = kind == DebtOpKind.WRITE_OFF || kind == DebtOpKind.OPENING_BALANCE,
    date = date,
    updatedAt = date,
    currencyCode = currency,
    kind = kind,
    deltaMinor = deltaMinor,
    note = note,
    dueDate = dueDate,
)

private fun previewCounterparty(name: String): CounterpartyEntity = CounterpartyEntity(
    id = "preview",
    name = name,
    type = "person",
    updatedAt = 0L,
)

/** Состояние экрана из набора операций: свёртка считает сводки и остатки. */
private fun previewState(
    name: String,
    ops: List<DebtOp>,
    currencySymbols: Map<String, String> = PREVIEW_SYMBOLS,
): CounterpartyUiState {
    val foldResult = fold(ops, LocalDate.now(), ZoneId.systemDefault())
    return CounterpartyUiState(
        counterparty = previewCounterparty(name),
        summaries = foldResult.summaries,
        history = foldResult.rows,
        currencySymbols = currencySymbols,
        firstDate = foldResult.firstDate,
        closingDate = foldResult.closingDate,
    )
}

@Composable
private fun PreviewCounterpartyContent(
    state: CounterpartyUiState,
    initialCurrencyFilter: String = "",
) {
    CounterpartyContent(
        state = state,
        snackbarHostState = remember { SnackbarHostState() },
        onBack = {},
        onOperationClick = {},
        onAdjustmentClick = {},
        onLendClick = { _, _ -> },
        onRepayClick = { _, _, _, _ -> },
        initialCurrencyFilter = initialCurrencyFilter,
    )
}

@Preview(name = "Одна валюта открыта", showBackground = true)
@Preview(name = "Одна валюта открыта / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewOpenDebt() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(2, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
                note = "Заняла до зарплаты",
                dueDate = previewDue(-5),
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Две валюты одной стороны", showBackground = true)
@Preview(name = "Две валюты одной стороны / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewTwoSameSide() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend-rub",
                date = previewInstant(2, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
            ),
            previewOp(
                id = "lend-usd",
                date = previewInstant(1, 9, 15),
                kind = DebtOpKind.LEND,
                deltaMinor = 80_00,
                currency = "USD",
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Смешанные стороны", showBackground = true)
@Preview(name = "Смешанные стороны / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewMixedSides() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend-rub",
                date = previewInstant(4, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
            ),
            previewOp(
                id = "borrow-eur",
                date = previewInstant(1, 16, 45),
                kind = DebtOpKind.BORROW,
                deltaMinor = -30_00,
                currency = "EUR",
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Частично погашено", showBackground = true)
@Preview(name = "Частично погашено / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewPartlyRepaid() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(5, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
                dueDate = previewDue(-3),
            ),
            previewOp(
                id = "repay",
                date = previewInstant(1, 10, 12),
                kind = DebtOpKind.REPAY_IN,
                deltaMinor = -50_000_00,
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Просрочен", showBackground = true)
@Preview(name = "Просрочен / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewOverdueDebt() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(14, 11, 0),
                kind = DebtOpKind.LEND,
                deltaMinor = 250_000_00,
                note = "На ремонт машины",
                dueDate = previewDue(3),
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Все долги закрыты", showBackground = true)
@Preview(name = "Все долги закрыты / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewAllSettled() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(30, 18, 5),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
                dueDate = previewDue(10),
            ),
            previewOp(
                id = "repay",
                date = previewInstant(12, 9, 45),
                kind = DebtOpKind.REPAY_IN,
                deltaMinor = -100_000_00,
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Четыре валюты", showBackground = true)
@Preview(name = "Четыре валюты / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewFourCurrencies() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend-rub",
                date = previewInstant(4, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
            ),
            previewOp(
                id = "lend-usd",
                date = previewInstant(3, 9, 0),
                kind = DebtOpKind.LEND,
                deltaMinor = 8_000_00,
                currency = "USD",
            ),
            previewOp(
                id = "lend-eur",
                date = previewInstant(2, 15, 20),
                kind = DebtOpKind.LEND,
                deltaMinor = 3_000_00,
                currency = "EUR",
            ),
            previewOp(
                id = "lend-vnd",
                date = previewInstant(1, 14, 10),
                kind = DebtOpKind.LEND,
                deltaMinor = 2_000_00,
                currency = "VND",
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Длинная заметка", showBackground = true)
@Preview(name = "Длинная заметка / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewLongNote() {
    val state = previewState(
        name = "Илья Петрович Самозванов-Крутоярынский",
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(2, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
                note = "Вернуть часть долга за аренду гаража на улице Лермонтова",
                dueDate = previewDue(-1),
            ),
            previewOp(
                id = "repay",
                date = previewInstant(2, 12, 31),
                kind = DebtOpKind.REPAY_IN,
                deltaMinor = -50_000_00,
                note = "Перевод с карты Сбера",
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Фильтр по валюте", showBackground = true)
@Preview(name = "Фильтр по валюте / ru", showBackground = true, locale = "ru")
@Composable
private fun PreviewFiltered() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend-rub",
                date = previewInstant(3, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
            ),
            previewOp(
                id = "repay-usd",
                date = previewInstant(1, 10, 12),
                kind = DebtOpKind.REPAY_OUT,
                deltaMinor = 20_00,
                currency = "USD",
            ),
            previewOp(
                id = "borrow-usd",
                date = previewInstant(2, 9, 0),
                kind = DebtOpKind.BORROW,
                deltaMinor = -50_00,
                currency = "USD",
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state, initialCurrencyFilter = "USD") }
}
