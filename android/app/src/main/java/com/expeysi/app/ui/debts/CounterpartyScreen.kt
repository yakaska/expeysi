package com.expeysi.app.ui.debts

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.ui.balances.currencySubtitle
import com.expeysi.app.ui.common.DayGroupHeader
import com.expeysi.app.ui.common.LocalizedDates
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtCurrencySummary
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtDueStatus
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryRow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistorySign
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.debtKindLabelRes
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.debtRowSemantics
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.fold
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.FinanceColors
import com.expeysi.app.ui.theme.LocalFinanceColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Деньги пришли на счёт: погашение получено или долг взят. */
private val cashInKinds = setOf(DebtOpKind.REPAY_IN, DebtOpKind.BORROW)

/** Деньги ушли со счёта: долг выдан или погашение отправлено. */
private val cashOutKinds = setOf(DebtOpKind.LEND, DebtOpKind.REPAY_OUT)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CounterpartyScreen(
    onBack: () -> Unit,
    onEditClick: (String) -> Unit,
    onOperationClick: (String) -> Unit,
    onAdjustmentClick: (String) -> Unit,
    onLendClick: (lend: Boolean) -> Unit,
    onRepayClick: (direction: DebtDirection, currency: String, amount: Long, targetId: String) -> Unit,
    /** Отмена закрывшего долг погашения: правка записи с открытым подтверждением. */
    onCancelRepaymentClick: (String) -> Unit,
    onWriteOffClick: (currency: String, remaining: Long) -> Unit,
    onOpeningBalanceClick: () -> Unit,
    viewModel: CounterpartyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deleteRequest by viewModel.deleteState.collectAsStateWithLifecycle()
    val debtEvent by viewModel.debtEvent.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    DebtsUndoSnackbarEffect(
        debtEvent = debtEvent,
        snackbarHostState = snackbarHostState,
        currencySymbols = state.currencySymbols,
        onUndo = viewModel::undoDebtEvent,
        onConsume = viewModel::consumeDebtEvent,
    )

    CounterpartyContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onEditClick = onEditClick,
        onOperationClick = onOperationClick,
        onAdjustmentClick = onAdjustmentClick,
        onLendClick = onLendClick,
        onRepayClick = onRepayClick,
        onCancelRepaymentClick = onCancelRepaymentClick,
        onWriteOffClick = onWriteOffClick,
        onOpeningBalanceClick = onOpeningBalanceClick,
        onToggleArchive = viewModel::toggleArchive,
        onRequestDelete = viewModel::requestDelete,
        onApplyToDebt = { repaymentId, loanId -> viewModel.applyToDebt(repaymentId, loanId) },
    )

    when (deleteRequest?.blocked) {
        // Удалить нельзя: остаётся архив — предлагаем сразу его.
        true -> AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            title = { Text(stringResource(R.string.counterparty_delete_title)) },
            text = { Text(stringResource(R.string.counterparty_delete_blocked_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissDelete()
                    viewModel.toggleArchive()
                }) { Text(stringResource(R.string.counterparty_menu_archive)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDelete) { Text(stringResource(R.string.common_cancel)) }
            },
        )
        false -> AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            title = { Text(stringResource(R.string.counterparty_delete_title)) },
            text = { Text(stringResource(R.string.counterparty_delete_text)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDelete) { Text(stringResource(R.string.common_cancel)) }
            },
        )
        null -> Unit
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CounterpartyContent(
    state: CounterpartyUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onEditClick: (String) -> Unit,
    onOperationClick: (String) -> Unit,
    onAdjustmentClick: (String) -> Unit,
    onLendClick: (lend: Boolean) -> Unit,
    onRepayClick: (direction: DebtDirection, currency: String, amount: Long, targetId: String) -> Unit,
    onCancelRepaymentClick: (String) -> Unit,
    onWriteOffClick: (currency: String, remaining: Long) -> Unit,
    onOpeningBalanceClick: () -> Unit,
    onToggleArchive: () -> Unit,
    onRequestDelete: () -> Unit,
    /** Применение излишка погашения выбранному долгу: напрямую [CounterpartyViewModel]. */
    onApplyToDebt: (repaymentId: String, loanId: String) -> Unit,
) {
    val financeColors = LocalFinanceColors.current
    val counterparty = state.counterparty
    var menuOpen by remember { mutableStateOf(false) }
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    var writeOffChooserOpen by rememberSaveable { mutableStateOf(false) }

    /** Валютный фильтр: запоминается на поворотах; null — все валюты. Выбор
     *  чипами под переключателем вида или в шторке деталей режет сводку и
     *  историю; строки карточки баланса фильтром больше не служат. */
    var selectedCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    val displayed = displayedSummary(state, selectedCurrency)
    // Вид истории по умолчанию — группировка; переключение возвращает
    // исходную хронологию со стик-заголовками дней.
    var groupedView by rememberSaveable { mutableStateOf(true) }
    // Фильтр валют: null — все валюты; иначе история только этой валюты,
    // закрытые пары тоже выбираются — их история остаётся видна.
    val filteredRows = selectedCurrency
        ?.let { code -> state.history.filter { it.op.currencyCode == code } }
        ?: state.history
    // Снекбар на экране: плюс остаётся на месте, а плашка встаёт над ним —
    // Scaffold поднимает снекбар выше видимого FAB; после отмены или
    // тайм-аута плашка уходит, и хвост списка сжимается под кнопку.
    val snackbarActive = snackbarHostState.currentSnackbarData != null
    // Измеренная высота снекбара (с отступом навигации): хвост списка
    // поднимается над плашкой, чтобы последняя карта уходила целиком.
    var snackbarHeightPx by remember { mutableIntStateOf(0) }
    val snackbarHeight = with(LocalDensity.current) { snackbarHeightPx.toDp() }
    // Состояния списков истории поднимаются сюда: на время прокрутки speed dial
    // прячется и не накрывает суммы строк, по остановке возвращается целиком.
    val chronologyListState = rememberLazyListState()
    val groupedHistoryState = rememberLazyListState()
    // Свёрнутая сводка: как только история уходит под прокрутку, карточка
    // целиком уходит со списка — тот же статус уже показан в подзаголовке
    // шапки, дубля нет. Возврат в начало списка разворачивает карточку
    // обратно; высота меняется плавно — прыжков нет.
    val summaryCollapsed by remember {
        derivedStateOf {
            if (groupedView) {
                groupedHistoryState.firstVisibleItemIndex > 0
            } else {
                chronologyListState.firstVisibleItemIndex > 0
            }
        }
    }
    val fabVisible = counterparty != null &&
        !chronologyListState.isScrollInProgress &&
        !groupedHistoryState.isScrollInProgress
    // Компактный хвост истории: не меньше 88dp в обоих видах (56dp FAB +
    // 16dp слота и запас над видимой кнопкой); показанный снекбар добавляет
    // измеренную высоту плашки и 8dp зазор, чтобы последняя карта уходила
    // целиком над ней. Хвост не зависит от fabVisible: кнопка на время
    // прокрутки прячется, а без ровного хвоста строки прыгали под пальцем
    // при каждом старте и остановке свайпа.
    val historyBottomPadding = if (snackbarActive) {
        88.dp + snackbarHeight + 8.dp
    } else {
        88.dp
    }

    // Круговой speed dial: состояние общее для кнопки-якоря в слоте Scaffold'а
    // и полноэкранного оверлея на корне экрана. Список действий поднят из
    // слота: его читают и якорь, и оверлей.
    val dialState = rememberDebtsDialState()
    // «Дал в долг» — исходящий красный, «Взял в долг» — входящий зелёный,
    // оба направления доступны всегда независимо от стороны долга. Для
    // активного долга контрагента ближним к кнопке становится пункт погашения
    // с синей монетой (цвет primary) — «Принять возврат» или «Погасить долг»
    // по стороне остатка; без остатка пункта нет, ближе всех — «Дал в долг».
    val summary = displayed
    val owesMe = summary != null && summary.balanceMinor > 0L
    val repayActions = if (summary != null && summary.balanceMinor != 0L) {
        listOf(
            DebtDialAction(
                label = stringResource(
                    if (owesMe) {
                        R.string.debts_detail_action_receive
                    } else {
                        R.string.debts_dial2_repay
                    },
                ),
                icon = Icons.Filled.Paid,
                accent = MaterialTheme.colorScheme.primary,
                onClick = {
                    onRepayClick(
                        if (owesMe) DebtDirection.IN else DebtDirection.OUT,
                        summary.currencyCode,
                        abs(summary.balanceMinor),
                        // Общий FIFO по долгу — тот же targetId, что у карточки.
                        "",
                    )
                },
            ),
        )
    } else {
        emptyList()
    }
    val dialActions = listOf(
        DebtDialAction(
            label = stringResource(R.string.debts_dial2_borrow),
            icon = Icons.Filled.ArrowDownward,
            accent = financeColors.income,
            onClick = { onLendClick(false) },
        ),
        DebtDialAction(
            label = stringResource(R.string.debts_dial2_lend),
            icon = Icons.Filled.ArrowUpward,
            accent = financeColors.expense,
            onClick = { onLendClick(true) },
        ),
    ) + repayActions

    Scaffold(
        topBar = {
            CounterpartyTopBar(
                state = state,
                menuOpen = menuOpen,
                onBack = onBack,
                onEditClick = onEditClick,
                onOpenDetails = { detailsOpen = true },
                onOpeningBalanceClick = onOpeningBalanceClick,
                onToggleArchive = onToggleArchive,
                onRequestDelete = onRequestDelete,
                onMenuOpen = { menuOpen = it },
                onWriteOffAction = {
                    // Валюта одна — списываем сразу; несколько — шторка выбора.
                    val nonZero = state.summaries.filter { it.balanceMinor != 0L }
                    val direct = nonZero.singleOrNull()
                    if (direct != null) {
                        onWriteOffClick(direct.currencyCode, abs(direct.balanceMinor))
                    } else {
                        writeOffChooserOpen = true
                    }
                },
            )
        },
        floatingActionButton = {
            if (fabVisible) {
                DebtsSpeedDial(state = dialState)
            }
        },
        // Единая верстка снекбара отмены: оформленная по теме плашка выше
        // навигации; измеритель высоты держит хвост списка над плашкой.
        snackbarHost = {
            DebtsUndoSnackbarHost(
                snackbarHostState,
                modifier = Modifier.onSizeChanged { snackbarHeightPx = it.height },
            )
        },
    ) { innerPadding ->
        if (counterparty == null) {
            // Контрагент удалён на другом устройстве: заглушка вместо пустого
            // экрана; кнопка «Назад» не нужна — есть системный back.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .padding(DebtStyle.inset),
            ) {
                Text(
                    text = stringResource(R.string.counterparty_deleted_title),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.counterparty_deleted_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            return@Scaffold
        }
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        // Ровно 600dp по ширине и по центру: на телефоне — весь экран,
        // на планшете — колонка по центру без растягивания (как главный экран).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
            ) {
                // Верхняя зона закреплена сверху: карточка баланса и переключатель
                // вида не листаются; история листается под ними, свайпы и тапы
                // строк не тронуты.
                Column(modifier = Modifier.padding(horizontal = DebtStyle.inset)) {
                    if (counterparty.archived) {
                        Text(
                            stringResource(R.string.counterparty_archived_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    BalanceCard(
                        state = state,
                        selectedCurrency = selectedCurrency,
                        collapsed = summaryCollapsed,
                        financeColors = financeColors,
                        onRepayClick = onRepayClick,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    // Переключатель вида: сегментный контрол с видимой
                    // дорожкой; при пустой истории переключать нечего.
                    if (state.history.isNotEmpty()) {
                        ViewModeToggle(
                            groupedView = groupedView,
                            onGroupedClick = { groupedView = true },
                            onTimelineClick = { groupedView = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = DebtStyle.gap, bottom = 4.dp),
                        )
                        // Чипы валют под переключателем: выбор фильтра рядом
                        // со сводкой; строки карточки фильтрами больше не служат.
                        CurrencyFilterChips(
                            state = state,
                            selectedCurrency = selectedCurrency,
                            onSelect = { code -> selectedCurrency = code },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        )
                    }
                }
                // Хвост экрана отдаётся списку; высоту делит поровну с шапкой
                // именно эта Box, а LazyColumn внутри — собственность списка.
                Box(modifier = Modifier.weight(1f)) {
                    when {
                        filteredRows.isEmpty() -> Text(
                            stringResource(R.string.counterparty_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                        )
                        groupedView -> GroupedDebtHistory(
                            rows = filteredRows,
                            currencySymbols = state.currencySymbols,
                            incomeColor = financeColors.income,
                            expenseColor = financeColors.expense,
                            // Ссылки «Отменить погашение» включаются после
                            // снекбара отмены: пока он активен, двойного
                            // пути к отмене одного платежа быть не должно.
                            actionsEnabled = !snackbarActive,
                            onOperationClick = onOperationClick,
                            onAdjustmentClick = onAdjustmentClick,
                            onRepayClick = onRepayClick,
                            onCancelRepaymentClick = onCancelRepaymentClick,
                            onApplyClick = onApplyToDebt,
                            listState = groupedHistoryState,
                            bottomPadding = historyBottomPadding,
                            // renderRow остался только строкам вне карточек:
                            // у карточек свайп и тап на самой карточке.
                            renderRow = { row ->
                                HistoryRow(
                                    row = row,
                                    currencySymbols = state.currencySymbols,
                                    timeline = false,
                                    onClick = {
                                        if (row.op.isAdjustment) {
                                            onAdjustmentClick(row.op.id)
                                        } else {
                                            onOperationClick(row.op.id)
                                        }
                                    },
                                    onRepayClick = onRepayClick,
                                )
                            },
                        )
                        else -> ChronologyHistory(
                            rows = filteredRows,
                            listState = chronologyListState,
                            bottomPadding = historyBottomPadding,
                            state = state,
                            financeColors = financeColors,
                            today = today,
                            zone = zone,
                            onOperationClick = onOperationClick,
                            onAdjustmentClick = onAdjustmentClick,
                            onRepayClick = onRepayClick,
                        )
                    }
                }
            }
        }
    }

    // Полноэкранный оверлей диал: рисуется в том же окне поверх Scaffold'а —
    // без сабокон, в тех же координатах, в которых измерена кнопка.
    DebtsSpeedDialOverlay(actions = dialActions, state = dialState)

    // Шторка деталей: все валюты с остатками, итогами и датами — на осмотр
    // и выбор фильтра.
    if (detailsOpen) {
        BalanceDetailsSheet(
            state = state,
            financeColors = financeColors,
            selectedCode = displayed?.currencyCode,
            onSelect = { code ->
                selectedCurrency = code
                detailsOpen = false
            },
            onDismiss = { detailsOpen = false },
        )
    }
    // Шторка списания: выбор валюты с остатком исполняет списание ею.
    if (writeOffChooserOpen) {
        CurrencyChooserSheet(
            state = state,
            summaries = state.summaries.filter { it.balanceMinor != 0L },
            onSelect = { summary ->
                onWriteOffClick(summary.currencyCode, abs(summary.balanceMinor))
                writeOffChooserOpen = false
            },
            onDismiss = { writeOffChooserOpen = false },
        )
    }
}

/**
 * Единственная компактная карточка баланса экрана (16dp скругление и
 * отступы): по строке на каждую активную валюту — приглушённая подпись
 * направления, крупный табличный остаток цвета стороны долга с маленьким
 * бейджем кода валюты рядом и текстовое действие справа одной ширины.
 * Единственная активная валюта становится героем карточки со своим
 * открытым сроком; две и больше — с подписью «валюты учитываются
 * раздельно», без сложения сумм между валютами и без выделения одной
 * валюты. Закрытые валюты — одна приглушённая строка перечня внизу, пустой
 * перечень не показывается. Иконки «info» в карточке нет: детали по всем
 * валютам открывает пункт меню «Ещё» — прежняя шторка [BalanceDetailsSheet].
 * На прокрутке истории карточка целиком уходит со списка: статус уже
 * показан в подзаголовке шапки — компактной строки-дубля нет; при возврате
 * в начало списка карточка разворачивается. Высота меняется плавно.
 */
@Composable
private fun BalanceCard(
    state: CounterpartyUiState,
    selectedCurrency: String?,
    collapsed: Boolean,
    financeColors: FinanceColors,
    onRepayClick: (DebtDirection, String, Long, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        // Плавная смена высоты при сворачивании на прокрутке и развороте.
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = DebtStyle.cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            // Свёрнутая на прокрутке карточка теряет и контент, и внутренние
            // отступы: высота плавно уходит в ноль — статус и так показан
            // в подзаголовке шапки, дубля нет.
            modifier = Modifier.padding(if (collapsed) 0.dp else DebtStyle.inset),
            verticalArrangement = Arrangement.spacedBy(DebtStyle.gap),
        ) {
            // Чипы и шторка деталей режут перечень: одна выбранная валюта или все.
            val display = selectedCurrency
                ?.let { code -> state.summaries.filter { it.currencyCode == code } }
                ?: state.summaries
            when {
                // Свёрнутая на прокрутке: содержимого нет — подзаголовок
                // шапки уже показывает тот же статус, дубля не делаем.
                collapsed -> {}
                // Операций нет вовсе: долга и нет, прежняя строка «Расчёты закрыты».
                display.isEmpty() -> SettledLine()
                else -> {
                    val active = display.filter { it.balanceMinor != 0L }
                    val settled = display.filter { it.balanceMinor == 0L }
                    // Строка на каждую активную валюту, суммы не смешиваются.
                    active.forEach { summary ->
                        CurrencySummaryRow(
                            state = state,
                            summary = summary,
                            financeColors = financeColors,
                            onRepayClick = onRepayClick,
                        )
                    }
                    // Герой: единственная активная валюта ведёт ближайший
                    // открытый срок — «Срок…» или просрочку красным.
                    active.singleOrNull()?.let { summary ->
                        summaryOpenDue(state.history, summary)?.let { due ->
                            DueSummaryLine(row = due)
                        }
                    }
                    if (active.size >= 2) {
                        Text(
                            stringResource(R.string.debts_overview_caption_multi),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Закрытые валюты: одна приглушённая строка внизу.
                    if (settled.isNotEmpty()) {
                        Text(
                            stringResource(
                                R.string.debts_overview_settled_list,
                                joinWithSeparator(settled.map { it.currencyCode }),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Приглушённая строка «Расчёты закрыты»: без счётчиков и лишних деталей. */
@Composable
private fun SettledLine(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.debts_row_settled),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * Строка активной валюты компактной карточки: слева приглушённая подпись
 * направления и под ней крупный табличный остаток цвета стороны долга
 * («должны мне» — зелёный, «должен я» — красный) с маленьким бейджем кода
 * валюты рядом; справа — текстовое действие выровненной ширины (доля строки,
 * высота от 48dp): «Погасить» со стрелкой вверх, когда должен я, «Принять»
 * со стрелкой вниз, когда должны мне — деньги уходят и приходят со счёта
 * так же, как в хронологии. Тап по действию открывает форму погашения с
 * префилом ровно этого остатка, валюты и направления.
 */
@Composable
private fun CurrencySummaryRow(
    state: CounterpartyUiState,
    summary: DebtCurrencySummary,
    financeColors: FinanceColors,
    onRepayClick: (DebtDirection, String, Long, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val owesMe = summary.balanceMinor > 0L
    val symbol = state.currencySymbols[summary.currencyCode] ?: summary.currencyCode
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                stringResource(
                    if (owesMe) {
                        R.string.debts_detail_owed_to_me_label
                    } else {
                        R.string.debts_detail_owed_by_me_label
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tabularAmount(abs(summary.balanceMinor), symbol),
                    // Табличный размер суммы задаёт DebtStyle; перенос
                    // разрешён — длинные суммы не режутся.
                    style = DebtStyle.amount,
                    color = if (owesMe) financeColors.income else financeColors.expense,
                )
                CurrencyBadge(
                    code = summary.currencyCode,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        TextButton(
            onClick = {
                onRepayClick(
                    if (owesMe) DebtDirection.IN else DebtDirection.OUT,
                    summary.currencyCode,
                    abs(summary.balanceMinor),
                    // Общий FIFO по долгу — тот же targetId, что у карточки.
                    "",
                )
            },
            // Одна доля ширины строки на все действия карточки: правые
            // края сумм выровнены между строками валют.
            modifier = Modifier
                .fillMaxWidth(0.44f)
                .defaultMinSize(minHeight = 48.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    if (owesMe) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(
                        if (owesMe) {
                            R.string.debts_overview_action_collect
                        } else {
                            R.string.debts_action_repay
                        },
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Маленький бейдж кода валюты рядом с суммой: нейтральный тон контейнера,
 * финансовую окраску несёт только сама сумма.
 */
@Composable
private fun CurrencyBadge(
    code: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = DebtStyle.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier,
    ) {
        Text(
            text = code,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** Склейка перечня общим разделителем статуса — конкатенации вручную нет. */
@Composable
private fun joinWithSeparator(parts: List<String>): String =
    parts.joinToString(separator = stringResource(R.string.debts_overview_subtitle_separator))

/**
 * Статус контрагента по валютам — фрагменты подзаголовка шапки: каждая
 * активная валюта отдельным фрагментом «вам должны…» / «вы должны…»,
 * суммы между валютами не складываются; все пары закрыты — одна строка
 * «Расчёты закрыты»; операций нет — пусто.
 */
@Composable
private fun counterpartyStatusFragments(state: CounterpartyUiState): List<String> {
    val active = state.summaries.filter { it.balanceMinor != 0L }
    if (active.isEmpty()) {
        return if (state.summaries.isEmpty()) {
            emptyList()
        } else {
            listOf(stringResource(R.string.debts_row_settled))
        }
    }
    return active.map { summary ->
        val symbol = state.currencySymbols[summary.currencyCode] ?: summary.currencyCode
        if (summary.balanceMinor > 0L) {
            stringResource(R.string.debts_row_owed_to_me, tabularAmount(summary.balanceMinor, symbol))
        } else {
            stringResource(
                R.string.debts_row_owed_by_me,
                tabularAmount(abs(summary.balanceMinor), symbol),
            )
        }
    }
}

/**
 * Чипы валют под переключателем вида: тихие маленькие контурные чипы —
 * единственное место выбора фильтра рядом со сводкой. Показываются только
 * когда валют две и больше; чип получает каждая валюта с записями истории,
 * включая закрытые: их историю фильтром видно после закрытия. Прячутся
 * только валюты без единой записи — сводки по ним не существует. По умолчанию
 * выбраны «Все» — без фильтра; выбор чипа режет сводку и историю одной
 * валютой, возврат на «Все» снимает фильтр. Строки самой карточки фильтром
 * больше не служат.
 */
@Composable
private fun CurrencyFilterChips(
    state: CounterpartyUiState,
    selectedCurrency: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Чип — у каждой валюты с историей, закрытой тоже: после неттинга
    // нулевой остаток не решает, закрытую валюту выбирают ради её истории.
    val codes = state.summaries.map { it.currencyCode }
    if (codes.size < 2) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = selectedCurrency == null,
            onClick = { onSelect(null) },
            label = { Text(stringResource(R.string.common_all)) },
            colors = FilterChipDefaults.filterChipColors(
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
        codes.forEach { code ->
            FilterChip(
                selected = selectedCurrency == code,
                onClick = { onSelect(code) },
                label = { Text(code) },
                colors = FilterChipDefaults.filterChipColors(
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

/**
 * Переключатель вида истории: две пилюли во всю ширину; дорожка вокруг
 * сегментов видна, как у стандартного сегментного контрола, без галочек;
 * выделенный сегмент красится темой. «История»-подписи больше нет —
 * одна карточка баланса, один переключатель, один список.
 */
@Composable
private fun ViewModeToggle(
    groupedView: Boolean,
    onGroupedClick: () -> Unit,
    onTimelineClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        SegmentedButton(
            selected = groupedView,
            onClick = onGroupedClick,
            shape = DebtStyle.pill,
            icon = {},
        ) {
            Text(
                stringResource(R.string.debts_top_mode_grouped),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SegmentedButton(
            selected = !groupedView,
            onClick = onTimelineClick,
            shape = DebtStyle.pill,
            icon = {},
        ) {
            Text(
                stringResource(R.string.debts_top_mode_timeline),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Исходная хронология: стик-заголовки дней как на главном экране. Итог дня —
 * поток наличных со знаком: одна валюта и один поток — нетто считается в
 * компоненте шапки; встречные потоки — обе суммы с описательными подписями;
 * нулевой нетто и мультивалютный день — суммы нет. Хронология ведёт тон
 * стороны долга: тональная плашка стрелки направления, сумма и остаток —
 * зелёные у выдачи «должны мне», красные у займа «должен я»; подписи и
 * погашения — под темой. Свайп к погашению и тап к правке ровно как раньше:
 * переход один на жест.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChronologyHistory(
    rows: List<DebtHistoryRow>,
    listState: LazyListState,
    bottomPadding: Dp,
    state: CounterpartyUiState,
    financeColors: FinanceColors,
    today: LocalDate,
    zone: ZoneId,
    onOperationClick: (String) -> Unit,
    onAdjustmentClick: (String) -> Unit,
    onRepayClick: (DebtDirection, String, Long, String) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        // Scaffold не резервирует высоту FAB, а сама кнопка прячется на время
        // прокрутки: хвост — ровно под видимой кнопкой и показанным снекбаром,
        // без двойного запаса.
        contentPadding = PaddingValues(
            start = DebtStyle.inset,
            end = DebtStyle.inset,
            bottom = bottomPadding,
        ),
    ) {
        // Группировка по дню: стик-заголовки как на главном экране.
        rows.groupBy { row ->
            Instant.ofEpochMilli(row.op.date).atZone(zone).toLocalDate()
        }.forEach { (date, dayRows) ->
            stickyHeader(key = "date-$date") {
                // Итог дня со знаком — только в одной валюте: суммы по
                // разным валютам складывать нельзя.
                val singleCurrency = dayRows
                    .map { it.op.currencyCode }
                    .distinct()
                    .singleOrNull()
                val cashIn = if (singleCurrency != null) {
                    dayRows.filter { it.op.kind in cashInKinds }.sumOf { abs(it.op.deltaMinor) }
                } else {
                    0L
                }
                val cashOut = if (singleCurrency != null) {
                    dayRows.filter { it.op.kind in cashOutKinds }.sumOf { abs(it.op.deltaMinor) }
                } else {
                    0L
                }
                val symbol = singleCurrency
                    ?.let { debtDisplaySymbol(it, state.currencySymbols[it] ?: it) }
                    .orEmpty()
                // Нулевой нетто — сумма скрыта; встречные потоки показываются
                // обеими суммами с описательными подписями, одинокий поток —
                // нетто со знаком из компонента шапки.
                val netMinor = cashIn - cashOut
                val totalText = when {
                    singleCurrency == null || netMinor == 0L -> ""
                    cashIn != 0L && cashOut != 0L -> stringResource(
                        R.string.debts_view_day_flow,
                        stringResource(R.string.debts_amount_in, tabularAmount(cashIn, symbol)),
                        stringResource(R.string.debts_amount_out, tabularAmount(cashOut, symbol)),
                    )
                    else -> null
                }
                DayGroupHeader(
                    dateLabel = when (date) {
                        today -> stringResource(R.string.home_today)
                        today.minusDays(1) -> stringResource(R.string.home_yesterday)
                        else -> LocalizedDates.mediumDate(date)
                    },
                    incomeMinor = cashIn,
                    expenseMinor = cashOut,
                    currencySymbol = symbol,
                    totalText = totalText,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            dayRows.forEachIndexed { index, row ->
                item(key = row.op.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HistoryRow(
                        row = row,
                        currencySymbols = state.currencySymbols,
                        timeline = true,
                        modifier = Modifier.padding(vertical = 8.dp),
                        onClick = {
                            if (row.op.isAdjustment) {
                                onAdjustmentClick(row.op.id)
                            } else {
                                onOperationClick(row.op.id)
                            }
                        },
                        onRepayClick = onRepayClick,
                    )
                }
            }
        }
    }
}

/**
 * Верхняя панель: имя с подзаголовком-статусом по валютам (каждая активная
 * валюта отдельным фрагментом, без сложения между валютами), аватар рядом —
 * тап открывает правку контакта, тот же переход, что у пункта меню
 * «Изменить контрагента»; меню «Ещё» с изменением контакта, архивом,
 * начальным остатком, деталями валют, списанием и полным удалением с
 * прежними охранами: списание — до остатка, удаление — через свой диалог.
 * Экспорта в меню нет.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CounterpartyTopBar(
    state: CounterpartyUiState,
    menuOpen: Boolean,
    onBack: () -> Unit,
    onEditClick: (String) -> Unit,
    onOpenDetails: () -> Unit,
    onOpeningBalanceClick: () -> Unit,
    onToggleArchive: () -> Unit,
    onRequestDelete: () -> Unit,
    onMenuOpen: (Boolean) -> Unit,
    onWriteOffAction: () -> Unit,
) {
    val counterparty = state.counterparty
    val editCounterpartyLabel = stringResource(R.string.counterparty_edit_title)
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (counterparty != null) {
                    // Аватар у имени: тап — правка контакта, тот же вызов,
                    // что у пункта меню «Изменить контрагента»; таргет 48dp
                    // IconButton, описание действия локализовано. Сам аватар
                    // декоративен и семантику внутри не дублирует.
                    IconButton(
                        onClick = { onEditClick(counterparty.id) },
                        modifier = Modifier.semantics {
                            contentDescription = editCounterpartyLabel
                        },
                    ) {
                        CounterpartyAvatar(
                            id = counterparty.id,
                            name = counterparty.name,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
                // Подзаголовок-статус: каждая активная валюта отдельным
                // фрагментом, без сложения сумм между валютами; закрытые —
                // одна строка «Расчёты закрыты».
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        counterparty?.name.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val status = counterpartyStatusFragments(state)
                    if (status.isNotEmpty()) {
                        Text(
                            text = joinWithSeparator(status),
                            // Суммы статуса — общая долговая из DebtFormat.kt
                            // с неразрывными пробелами; цифры табличные
                            // (`tnum`), подзаголовок не дёргается.
                            style = DebtStyle.amountSecondary,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
            if (counterparty != null) {
                Box {
                    IconButton(onClick = { onMenuOpen(true) }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.counterparty_menu_cd),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpen(false) }) {
                        // Изменение контрагента: тот же экран правки, где имя
                        // и иконка контрагента — главные поля; явный пункт
                        // делает редактор иконки обнаружимым.
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.counterparty_edit_title)) },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = {
                                onMenuOpen(false)
                                onEditClick(counterparty.id)
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (counterparty.archived) {
                                            R.string.counterparty_menu_unarchive
                                        } else {
                                            R.string.counterparty_menu_archive
                                        },
                                    ),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (counterparty.archived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                onMenuOpen(false)
                                onToggleArchive()
                            },
                        )
                        // Начальный остаток: из кнопок переехал в меню «Ещё».
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.debts_action_opening_balance)) },
                            leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                            onClick = {
                                onMenuOpen(false)
                                onOpeningBalanceClick()
                            },
                        )
                        // Детали валют: прежняя шторка — из меню «Ещё»;
                        // иконки «info» в карточке баланса больше нет.
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.debts_balance2_info_cd)) },
                            leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                            onClick = {
                                onMenuOpen(false)
                                onOpenDetails()
                            },
                        )
                        // Списание: переехало из кнопок в меню; есть что
                        // списывать — пункт есть, выбор валюты за экраном.
                        if (state.summaries.any { it.balanceMinor != 0L }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.debts_action_write_off)) },
                                leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                                onClick = {
                                    onMenuOpen(false)
                                    onWriteOffAction()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.counterparty_menu_delete)) },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = {
                                onMenuOpen(false)
                                onRequestDelete()
                            },
                        )
                    }
                }
            }
        },
    )
}

/**
 * Валюта сводки: выбранная фильтром вручную, иначе первая с открытым
 * просроченным долгом, затем первая открытая, затем первая сводка как есть;
 * null — операций нет вовсе. В режиме «Все» с несколькими валютами карточка
 * показывает перечень всех валют, а эта сводка остаётся валютой контекстного
 * пункта погашения speed dial — ровно одной и точной.
 */
private fun displayedSummary(
    state: CounterpartyUiState,
    selected: String?,
): DebtCurrencySummary? {
    val summaries = state.summaries
    return selected?.let { code -> summaries.firstOrNull { it.currencyCode == code } }
        ?: summaries.firstOrNull { summary -> overdueDisplay(state.history, summary) }
        ?: summaries.firstOrNull { it.balanceMinor != 0L }
        ?: summaries.firstOrNull()
}

/** У этой валюты открытый долг со сроком, уже прошедшим. */
private fun overdueDisplay(
    history: List<DebtHistoryRow>,
    summary: DebtCurrencySummary,
): Boolean {
    val row = summaryOpenDue(history, summary) ?: return false
    val status = row.dueStatus as? DebtDueStatus.Open ?: return false
    return status.overdueDays > 0
}

/**
 * Ближайший непогашенный срок открытого долга этой валюты: строки «долг
 * выдан» и «долг взят» со своим вкладом в остаток и ненулевым хвостом;
 * null — открытого долга со сроком нет.
 */
private fun summaryOpenDue(
    history: List<DebtHistoryRow>,
    summary: DebtCurrencySummary,
): DebtHistoryRow? {
    val owesPositive = summary.balanceMinor > 0L
    return history
        .filter { row -> row.op.currencyCode == summary.currencyCode }
        .filter { row -> row.op.kind == DebtOpKind.LEND || row.op.kind == DebtOpKind.BORROW }
        .filter { row -> if (owesPositive) row.op.deltaMinor > 0L else row.op.deltaMinor < 0L }
        .filter { row -> row.remainingMinor != null && row.remainingMinor > 0L }
        .filter { row -> row.dueStatus is DebtDueStatus.Open }
        .minByOrNull { row -> row.op.dueDate ?: Long.MAX_VALUE }
}

/** Срок в сводке: открытый долг — «Срок…» или просрочка множественной формой, красным. */
@Composable
private fun DueSummaryLine(row: DebtHistoryRow) {
    val status = row.dueStatus as? DebtDueStatus.Open ?: return
    val dueText = row.op.dueDate
        ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        ?.let { LocalizedDates.mediumDate(it) }
        ?: return
    val overdue = status.overdueDays > 0
    Text(
        text = if (overdue) {
            pluralStringResource(R.plurals.counterparty_overdue_days, status.overdueDays, status.overdueDays)
        } else {
            stringResource(R.string.debts_due_label, dueText)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (overdue) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

/** Итоги потоков сводки: «выдано/погашено», «взято/погашено» или «выдано/возвращено». */
@Composable
private fun summaryTotals(summary: DebtCurrencySummary, symbol: String): String? = when {
    summary.balanceMinor > 0L && (summary.lentMinor > 0 || summary.repaidInMinor > 0) ->
        stringResource(
            R.string.counterparty_summary_given_repaid,
            tabularAmount(summary.lentMinor, symbol),
            tabularAmount(summary.repaidInMinor, symbol),
        )
    summary.balanceMinor < 0L && (summary.borrowedMinor > 0 || summary.repaidOutMinor > 0) ->
        stringResource(
            R.string.counterparty_summary_taken_repaid,
            tabularAmount(summary.borrowedMinor, symbol),
            tabularAmount(summary.repaidOutMinor, symbol),
        )
    summary.isSettled && (summary.lentMinor > 0 || summary.repaidInMinor > 0) ->
        stringResource(
            R.string.counterparty_summary_given_returned,
            tabularAmount(summary.lentMinor, symbol),
            tabularAmount(summary.repaidInMinor, symbol),
        )
    summary.isSettled && (summary.borrowedMinor > 0 || summary.repaidOutMinor > 0) ->
        stringResource(
            R.string.counterparty_summary_taken_repaid,
            tabularAmount(summary.borrowedMinor, symbol),
            tabularAmount(summary.repaidOutMinor, symbol),
        )
    else -> null
}

/**
 * Шторка выбора валюты для списания: остаток напротив каждой. Выбор валюты
 * сразу исполняет списание её остатком.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyChooserSheet(
    state: CounterpartyUiState,
    summaries: List<DebtCurrencySummary>,
    onSelect: (DebtCurrencySummary) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Text(
            text = stringResource(R.string.balance_currency),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(horizontal = DebtStyle.inset)
                .padding(bottom = 8.dp),
        )
        summaries.forEach { summary ->
            val symbol = state.currencySymbols[summary.currencyCode] ?: summary.currencyCode
            ListItem(
                headlineContent = { Text(currencySubtitle(symbol, summary.currencyCode)) },
                supportingContent = {
                    Text(
                        stringResource(
                            R.string.debts_write_off_remaining,
                            tabularAmount(abs(summary.balanceMinor), symbol),
                        ),
                    )
                },
                modifier = Modifier.clickable {
                    onSelect(summary)
                },
            )
        }
    }
}

/**
 * Шторка деталей по всем валютам: остатки, итоги потоков и даты каждой
 * пары — на осмотр и выбор фильтра. Ленивый список: высота по
 * содержимому, длинный перечень скроллится. Выбор сразу закрывает шторку.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BalanceDetailsSheet(
    state: CounterpartyUiState,
    financeColors: FinanceColors,
    selectedCode: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Text(
            text = stringResource(R.string.balance_currency),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(horizontal = DebtStyle.inset)
                .padding(bottom = 8.dp),
        )
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            state.summaries.forEach { summary ->
                item(key = summary.currencyCode) {
                    CurrencyDetailRow(
                        state = state,
                        summary = summary,
                        financeColors = financeColors,
                        selected = summary.currencyCode == selectedCode,
                        onClick = { onSelect(summary.currencyCode) },
                    )
                }
            }
        }
    }
}

/** Строка валюты в шторке деталей: остаток словами, итоги потоков и даты пары. */
@Composable
private fun CurrencyDetailRow(
    state: CounterpartyUiState,
    summary: DebtCurrencySummary,
    financeColors: FinanceColors,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val symbol = state.currencySymbols[summary.currencyCode] ?: summary.currencyCode
    ListItem(
        headlineContent = { Text(currencySubtitle(symbol, summary.currencyCode)) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Остаток словами: «Вам должны …», «Вы должны …» или закрыто.
                when {
                    summary.balanceMinor > 0L -> Text(
                        text = stringResource(
                            R.string.debts_row_owed_to_me,
                            tabularAmount(summary.balanceMinor, symbol),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = financeColors.income,
                    )
                    summary.balanceMinor < 0L -> Text(
                        text = stringResource(
                            R.string.debts_row_owed_by_me,
                            tabularAmount(abs(summary.balanceMinor), symbol),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = financeColors.expense,
                    )
                    else -> Text(
                        stringResource(R.string.debts_row_settled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                summaryTotals(summary, symbol)?.let { totals ->
                    Text(
                        text = totals,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Даты пары: с какой операции тянется долг и когда закрыт.
                state.history
                    .filter { it.op.currencyCode == summary.currencyCode }
                    .minOfOrNull { it.op.date }
                    ?.let { since ->
                        Text(
                            text = stringResource(
                                R.string.counterparty_subtitle_since,
                                LocalizedDates.mediumDate(
                                    Instant.ofEpochMilli(since).atZone(ZoneId.systemDefault()).toLocalDate(),
                                ),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                if (summary.isSettled) {
                    summary.closingDate
                        ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
                        ?.let { LocalizedDates.mediumDate(it) }
                        ?.let { closed ->
                            Text(
                                text = stringResource(R.string.counterparty_settled_date, closed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                }
            }
        },
        trailingContent = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/**
 * Свайп-контейнер влево на один переход, общий и для строк хронологии,
 * и для целых карточек группировки: [content] скользит, при смещении справа
 * открывается круглый глиф направления — и больше ничего: на середине свайпа
 * подпись резалась краем элемента и наезжала на суммы справа. Глиф — 40dp
 * DebtIcon, нейтральный под темой: в обоих видах строки нейтральные, цвет
 * стороны направления больше не подкрашивает подножку; без текста и пилюли,
 * у хвоста с 8dp зазором; в RTL иконка зеркалится к открывающейся стороне сама.
 *
 * Навигация — ровно на один завершённый жест: SwipeToDismissBox зовёт
 * onDismiss только когда элемент осел у dismissed-якоря; переходов нет
 * ни в confirmValueChange, ни во время перетаскивания. Состояние свайпа
 * своё и без сохранения между композициями: вернувшись из любой формы,
 * элемент начинает из покоя — восстановленное «dismissed» никогда
 * не переигрывает навигацию. settle-переход сначала возвращает элемент
 * в покой — жесты снова активны, повторный свайп в любом месте работает,
 * — затем действие открывается лишь у действующего экрана: settle,
 * случившийся при выходе (например Back посреди анимации), вернёт элемент,
 * но ничего не откроет. Частичная отмена ничего не делает, свайп всегда
 * возвращается на место.
 *
 * Подножка показывается только когда элемент смещён от нуля: в покое
 * её нет вовсе; derivedStateOf — лишь на смену «видна/скрыта», без
 * пересборки на каждый кадр свайпа. Settled — и при ещё не
 * инициализированном смещении (NaN), поэтому подножка скрыта.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtSwipeBox(
    onSwipeAction: () -> Unit,
    receive: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val positionalThreshold = SwipeToDismissBoxDefaults.positionalThreshold
    // Без ключей: сеттер порога даёт новую лямбду на каждый вызов, а
    // recreate состояния посреди жеста рвал бы текущий свайп.
    val swipeState = remember {
        SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold)
    }
    val swipeScope = rememberCoroutineScope()
    val currentOnSwipeAction = rememberUpdatedState(onSwipeAction)
    val entryLifecycle = LocalLifecycleOwner.current
    // Лямбда стабильна: её ключом в SwipeToDismissBox служит сам onDismiss,
    // и неустойчивая лямбда перезапускала бы effect с повторным вызовом.
    val onSwipeSettled: (SwipeToDismissBoxValue) -> Unit = remember(swipeState, swipeScope) {
        { direction ->
            if (direction == SwipeToDismissBoxValue.EndToStart) {
                swipeScope.launch {
                    // Сначала сброс: settled вновь Settled, жесты снова
                    // активны, повторный свайп в любом месте работает.
                    swipeState.snapTo(SwipeToDismissBoxValue.Settled)
                    // Форма открывается лишь у действующего экрана: settle,
                    // случившийся при выходе (например Back посреди
                    // анимации), вернёт элемент, но ничего не откроет.
                    if (
                        entryLifecycle.lifecycle.currentState.isAtLeast(
                            Lifecycle.State.RESUMED,
                        )
                    ) {
                        currentOnSwipeAction.value()
                    }
                }
            }
        }
    }
    val actionVisible by remember(swipeState) {
        derivedStateOf { swipeState.dismissDirection != SwipeToDismissBoxValue.Settled }
    }
    // Нейтральная подножка: иконка направления без цветового акцента.
    val actionColor = MaterialTheme.colorScheme.onSurface
    SwipeToDismissBox(
        state = swipeState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        onDismiss = onSwipeSettled,
        modifier = modifier
            // Элемент выезжает в своих границах: без обрезки смещённый слой
            // рисуется в боковых полях списка за левым краем.
            .clipToBounds(),
        backgroundContent = {
            // Подножка при нулевом смещении не рисуется; во время свайпа
            // виден только открытое движением место справа.
            if (actionVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // Подножка вне дерева доступности: TalkBack работает
                        // элементом с равнозначным действием внутри.
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    DebtIcon(
                        icon = if (receive) {
                            Icons.Filled.CallReceived
                        } else {
                            Icons.AutoMirrored.Filled.CallMade
                        },
                        tint = actionColor,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
        },
    ) {
        content()
    }
}

/**
 * Строка истории: смысловая иконка, время с заметкой и знаковая сумма.
 * [timeline] — хронология: сумма со знаком и стрелка направления (выдача —
 * вверх, заём — вниз) в тональной плашке цвета стороны долга — выдача
 * зелёная «должны мне», заём красная «должен я», той же стороной окрашены
 * сумма и остаток; группировка — номинал операции без знака и нейтральные
 * иконки вида. У открытого долга
 * строка гасится свайпом влево: подножка открывает существующую форму
 * погашения с префилом именно её остатка и цели. Свайп сам ничего
 * не записывает: строка после свайпа возвращается на место, запись создаёт
 * экран погашения своим «Сохранить».
 *
 * Подножка повторяет строки погашения списка: та же круглая иконка — 40dp
 * DebtIcon нейтральным цветом, без текста и пилюли, у хвоста строки с 8dp
 * зазором. Она живёт только при смещении строки, показана обрезанной
 * границами строки: видна ровно незакрытая часть, а не вся сразу.
 *
 * Переход к форме ровно один на завершённый жест (settle у dismissed-якоря);
 * частичная отмена ничего не делает, строка всегда возвращается на место.
 * Та же ровно-один механика, общая с целыми карточками группировки, —
 * в [DebtSwipeBox], здесь остаётся только подготовка действия.
 */
@Composable
private fun HistoryRow(
    row: DebtHistoryRow,
    currencySymbols: Map<String, String>,
    timeline: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRepayClick: (DebtDirection, String, Long, String) -> Unit,
) {
    val remainingMinor = row.remainingMinor
    // Свайп только у открытого долга: у выдачи и займа есть ненулевой
    // остаток; погашения, списания и начальный остаток гасить нечем.
    if (
        remainingMinor == null ||
        remainingMinor <= 0L ||
        (row.op.kind != DebtOpKind.LEND && row.op.kind != DebtOpKind.BORROW)
    ) {
        HistoryRowContent(
            row = row,
            currencySymbols = currencySymbols,
            timeline = timeline,
            modifier = modifier,
            onClick = onClick,
            actionLabel = null,
            onSwipeAction = null,
        )
        return
    }
    // Выдача гасится деньгами контрагента — «Принять возврат»; заём —
    // моими деньгами, «Погасить».
    val receive = row.op.kind == DebtOpKind.LEND
    val actionLabel = stringResource(
        if (receive) R.string.debts_detail_action_receive else R.string.debts_action_repay,
    )
    val onSwipeAction = {
        onRepayClick(
            if (receive) DebtDirection.IN else DebtDirection.OUT,
            row.op.currencyCode,
            remainingMinor,
            row.op.id,
        )
    }
    // Состояние свайпа и ровно-один переход живут в [DebtSwipeBox]:
    // строка после каждого жеста возвращается в покой, повторные свайпы
    // работают, навигация у действующего экрана ровно одна.
    DebtSwipeBox(
        onSwipeAction = onSwipeAction,
        receive = receive,
        modifier = modifier.fillMaxWidth(),
    ) {
        HistoryRowContent(
            row = row,
            currencySymbols = currencySymbols,
            timeline = timeline,
            // Скользящий слой всей высоты строки непрозрачен и цвета подложки
            // экрана (Scaffold — colorScheme.background): прозрачная строка
            // сквозь себя показывает подножку с суммой даже в покое.
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            onClick = onClick,
            actionLabel = actionLabel,
            onSwipeAction = onSwipeAction,
        )
    }
}

/**
 * Содержимое строки истории без действий: иконка, подписи и сумма.
 * [actionLabel] с [onSwipeAction] не пусты — строка ещё и свайп-гасится,
 * поэтому TalkBack получает равнозначное действие вместо жеста.
 *
 * Цвет: подписи и время нейтральные под темой, «Погашено» приглушено.
 * В хронологии сторону долга ведёт тон — тональная плашка стрелки, сумма
 * и остаток: выдача — зелёная «должны мне», заём — красная «должен я»;
 * знак суммы продолжает нести поток наличных. Погашения, списания и строки
 * группировки нейтральны; тинтованных ссылок у строк нет, погашение — свайпом.
 */
@Composable
private fun HistoryRowContent(
    row: DebtHistoryRow,
    currencySymbols: Map<String, String>,
    timeline: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    actionLabel: String?,
    onSwipeAction: (() -> Unit)?,
) {
    val semantics = debtRowSemantics(row.op.kind, row.op.deltaMinor)
    val color = MaterialTheme.colorScheme.onSurface
    // Тон стороны долга в хронологии: тональная плашка стрелки, сумма и
    // остаток — зелёные у выдачи «должны мне», красные у займа «должен я»;
    // знак суммы продолжает нести поток наличных. Погашения, списания и
    // строки группировки нейтральны.
    val financeColors = LocalFinanceColors.current
    val isLoanKind = row.op.kind == DebtOpKind.LEND || row.op.kind == DebtOpKind.BORROW
    val directionColor = if (timeline && isLoanKind) {
        if (row.op.kind == DebtOpKind.LEND) financeColors.income else financeColors.expense
    } else {
        color
    }
    val symbol = debtDisplaySymbol(
        row.op.currencyCode,
        currencySymbols[row.op.currencyCode] ?: row.op.currencyCode,
    )
    // Длинный горизонтальный жест по не-свайпной строке доезжал до clickable:
    // тот перетаскивание не гасит и по отпускании пальца открывал правку
    // операции. No-op draggable съедает перетаскивание после спуска по
    // горизонтали (за тач-слоп); тапы — до спуска ничего не съедено — и
    // вертикальный скролл списка не задеты. У свайпных строк эту роль уже
    // играет сам SwipeToDismissBox, поэтому охрана только при пустом
    // [actionLabel].
    val horizontalSlopGuard = if (actionLabel == null) {
        Modifier.draggable(
            orientation = Orientation.Horizontal,
            state = rememberDraggableState { },
        )
    } else {
        Modifier
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .then(horizontalSlopGuard)
            .clickable(onClick = onClick)
            .then(
                if (actionLabel != null && onSwipeAction != null) {
                    Modifier.semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(actionLabel) {
                                onSwipeAction()
                                true
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        DebtIcon(
            icon = if (timeline) {
                timelineRowIcon(row.op.kind)
            } else {
                historyIcon(row.op.kind)
            },
            tint = directionColor,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                text = stringResource(debtKindLabelRes(row.op.kind)),
                style = MaterialTheme.typography.bodyLarge,
            )
            // Только время: дата уже в стик-заголовке дня; формат часов тот же,
            // что и в группировке, — настройка 12/24 и локаль ресурсов.
            val timeText = debtClockTime(row.op.date)
            val subtitle = row.op.note.trim().takeIf { it.isNotBlank() }?.let {
                stringResource(R.string.history_detail_title_parts, timeText, it)
            } ?: timeText
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Остаток операции: полностью погашен — пометка, частично — хвост.
            row.remainingMinor?.let { remaining ->
                if (remaining == 0L) {
                    Text(
                        text = stringResource(R.string.debts_op_repaid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (remaining < abs(row.op.deltaMinor)) {
                    Text(
                        text = stringResource(
                            R.string.debts_op_remaining,
                            tabularAmount(remaining, symbol),
                        ),
                        style = DebtStyle.amountSecondary,
                        color = directionColor,
                    )
                }
            }
            row.dueStatus?.let { status ->
                DueLine(status = status, dueDate = row.op.dueDate)
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            // Зазор 12dp между строкой истории и колонкой сумм справа:
            // длинная строка срока почти прилипала к суммам справа.
            modifier = Modifier.padding(start = 12.dp),
        ) {
            Text(
                text = if (timeline) {
                    // Хронология: сумма потока наличных со знаком.
                    amountText(semantics.sign, abs(row.op.deltaMinor), symbol)
                } else {
                    // Группировка: исходный номинал операции без знака.
                    tabularAmount(abs(row.op.deltaMinor), symbol)
                },
                // Табличные цифры: разряды выровнены между строками списка.
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = directionColor,
            )
        }
    }
}

/** Строки срока возврата: будущий — «Срок…», просроченный — только длительность, закрыт — оценка закрытия. */
@Composable
private fun DueLine(
    status: DebtDueStatus,
    dueDate: Long?,
) {
    val dateText = dueDate
        ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        ?.let { LocalizedDates.mediumDate(it) }
        ?: return
    when (status) {
        is DebtDueStatus.Open -> {
            val overdue = status.overdueDays > 0
            Text(
                text = if (overdue) {
                    // Просрочка — только длительность множественной формой
                    // (конкатенация строк интерфейса запрещена): длинная
                    // «Срок: дата · просрочка» наезжала на суммы справа.
                    // Дата не теряется — она остаётся в правке операции.
                    pluralStringResource(
                        R.plurals.counterparty_overdue_days,
                        status.overdueDays,
                        status.overdueDays,
                    )
                } else {
                    stringResource(R.string.debts_due_label, dateText)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        is DebtDueStatus.Closed -> {
            val early = abs(if (status.daysDelta < 0) status.daysDelta else 0)
            val late = abs(if (status.daysDelta > 0) status.daysDelta else 0)
            Text(
                text = when {
                    status.daysDelta == 0 -> stringResource(R.string.counterparty_closed_on_time)
                    status.daysDelta < 0 -> pluralStringResource(
                        R.plurals.counterparty_closed_early,
                        early,
                        early,
                    )
                    else -> pluralStringResource(
                        R.plurals.counterparty_closed_late,
                        late,
                        late,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun historyIcon(kind: DebtOpKind): ImageVector = when (kind) {
    DebtOpKind.WRITE_OFF -> Icons.Filled.Block
    DebtOpKind.OPENING_BALANCE -> Icons.Filled.Flag
    DebtOpKind.REPAY_IN -> Icons.Filled.CallReceived
    DebtOpKind.REPAY_OUT -> Icons.AutoMirrored.Filled.CallMade
    DebtOpKind.LEND, DebtOpKind.BORROW -> Icons.Filled.Handshake
}

/** Иконки хронологии: направление потока — стрелка вверх у выдачи, вниз у заёма. */
private fun timelineRowIcon(kind: DebtOpKind): ImageVector = when (kind) {
    DebtOpKind.LEND -> Icons.Filled.ArrowUpward
    DebtOpKind.BORROW -> Icons.Filled.ArrowDownward
    else -> historyIcon(kind)
}

/** Сумма с неразрывными разрядами и пробелом перед символом — общая долговая. */
private fun tabularAmount(minor: Long, symbol: String): String = debtAmount(minor, symbol)

/** Знаковая сумма: «+», «−» или без знака, когда наличных нет. */
@Composable
private fun amountText(sign: DebtHistorySign?, minor: Long, symbol: String): String {
    val amount = tabularAmount(minor, symbol)
    return when (sign) {
        DebtHistorySign.PLUS -> stringResource(R.string.debts_amount_in, amount)
        DebtHistorySign.MINUS -> stringResource(R.string.debts_amount_out, amount)
        null -> amount
    }
}

/* ----------------------------------- Previews ----------------------------------- */

private const val PREVIEW_CURRENCY = "RUB"
private const val PREVIEW_CURRENCY_SECOND = "USD"
private val PREVIEW_SYMBOLS = mapOf(PREVIEW_CURRENCY to "₽")

/** Момент превью: daysAgo дней назад (отрицательное — в будущем) в час:минуту. */
private fun previewInstant(daysAgo: Long, hour: Int, minute: Int): Long = LocalDate.now().minusDays(daysAgo).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun previewOp(
    id: String,
    date: Long,
    kind: DebtOpKind,
    deltaMinor: Long,
    note: String = "",
    dueDate: Long? = null,
    currencyCode: String = PREVIEW_CURRENCY,
) = DebtOp(
    id = id,
    isAdjustment = kind == DebtOpKind.WRITE_OFF || kind == DebtOpKind.OPENING_BALANCE,
    date = date,
    updatedAt = date,
    currencyCode = currencyCode,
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
    symbols: Map<String, String> = PREVIEW_SYMBOLS,
): CounterpartyUiState {
    val foldResult = fold(ops, LocalDate.now(), ZoneId.systemDefault())
    return CounterpartyUiState(
        counterparty = previewCounterparty(name),
        summaries = foldResult.summaries,
        history = foldResult.rows,
        currencySymbols = symbols,
        firstDate = foldResult.firstDate,
        closingDate = foldResult.closingDate,
    )
}

@Composable
private fun PreviewCounterpartyContent(state: CounterpartyUiState) {
    CounterpartyContent(
        state = state,
        snackbarHostState = remember { SnackbarHostState() },
        onBack = {},
        onEditClick = {},
        onOperationClick = {},
        onAdjustmentClick = {},
        onLendClick = {},
        onRepayClick = { _, _, _, _ -> },
        onCancelRepaymentClick = {},
        onWriteOffClick = { _, _ -> },
        onOpeningBalanceClick = {},
        onToggleArchive = {},
        onRequestDelete = {},
        onApplyToDebt = { _, _ -> },
    )
}

@Preview(name = "Долг открыт / light", showBackground = true)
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
                dueDate = previewInstant(-5, 0, 0),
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

@Preview(name = "Долг закрыт / light", showBackground = true)
@Composable
private fun PreviewSettledDebt() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(30, 18, 5),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
                dueDate = previewInstant(10, 0, 0),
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

@Preview(name = "Просрочен / light", showBackground = true)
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
                dueDate = previewInstant(3, 0, 0),
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Длинные названия / light", showBackground = true)
@Composable
private fun PreviewLongNames() {
    val state = previewState(
        name = "Илья Петрович Самозванов-Крутоярынский",
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(2, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
                note = "Вернуть часть долга за аренду гаража на улице Лермонтова",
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

/** Две валюты с разными направлениями: перечень-фильтр в карточке баланса. */
@Preview(name = "Смешанные валюты / light", showBackground = true)
@Composable
private fun PreviewMixedDebt() {
    val state = previewState(
        name = "Аня Петрова",
        symbols = mapOf(PREVIEW_CURRENCY to "₽", PREVIEW_CURRENCY_SECOND to "$"),
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(5, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 80_000_00,
                note = "Заняла до зарплаты",
                dueDate = previewInstant(2, 0, 0),
            ),
            previewOp(
                id = "repay",
                date = previewInstant(4, 10, 12),
                kind = DebtOpKind.REPAY_IN,
                deltaMinor = -50_000_00,
            ),
            previewOp(
                id = "borrow",
                date = previewInstant(3, 19, 40),
                kind = DebtOpKind.BORROW,
                deltaMinor = 50_00,
                currencyCode = PREVIEW_CURRENCY_SECOND,
            ),
            previewOp(
                id = "repay_out",
                date = previewInstant(3, 20, 5),
                kind = DebtOpKind.REPAY_OUT,
                deltaMinor = -10_00,
                currencyCode = PREVIEW_CURRENCY_SECOND,
            ),
        ),
    )
    ExpeysiTheme { PreviewCounterpartyContent(state) }
}

@Preview(name = "Долг открыт / крупный шрифт", showBackground = true, fontScale = 2f)
@Composable
private fun PreviewLargeFontScale() {
    val state = previewState(
        name = "Аня Петрова",
        ops = listOf(
            previewOp(
                id = "lend",
                date = previewInstant(2, 12, 30),
                kind = DebtOpKind.LEND,
                deltaMinor = 100_000_00,
                note = "Заняла до зарплаты",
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
